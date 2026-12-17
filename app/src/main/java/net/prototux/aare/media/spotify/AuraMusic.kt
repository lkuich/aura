package net.prototux.aare.media.spotify

import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import net.prototux.aare.media.DefaultMediaHub
import net.prototux.aare.media.PlaybackInfo
import net.prototux.aare.media.PlaybackSource
import net.prototux.aare.ui.car.CarUiState
import org.json.JSONArray
import org.json.JSONObject

// One controller per projected runtime. Moving a pane cannot restart playback or a request.
internal class AuraMusic(parent: CoroutineScope, val hub: DefaultMediaHub, private val ui: CarUiState) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    private val history = mutableStateListOf<Shelf>()
    val shelf get() = history.lastOrNull()
    var items by mutableStateOf(emptyList<Record>())
        private set
    var more by mutableStateOf<Int?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var track by mutableStateOf<Record?>(null)
        private set
    var queue by mutableStateOf(emptyList<Record>())
        private set
    var liked by mutableStateOf<Boolean?>(null)
        private set
    var sending by mutableStateOf(false)
        private set
    private var browse: Job? = null
    private var command: Job? = null
    private val parked get() = !ui.drivingRestricted && ui.vehicle.value.drivingStatus?.value == 0

    init {
        // Follow the media session even with Music hidden. No polling of Spotify or the vehicle.
        scope.launch {
            combine(hub.playback, snapshotFlow { track }, Spotify.connected) { info, identified, linked ->
                if (linked && info != null && info.durationMs > 0)
                    info.episode(identified)?.let { info to it } else null
            }.distinctUntilChanged().collectLatest { sample ->
                val (info, episode) = sample ?: return@collectLatest
                fun save() = Spotify.remember(EpisodeProgress(episode,
                    info.positionAt(SystemClock.elapsedRealtime()), info.durationMs))
                try {
                    while (info.playing) {
                        delay(10_000)
                        save()
                    }
                } finally {
                    // Pause, seek, source change or runtime teardown.
                    save()
                }
            }
        }
        scope.launch {
            val allowed = combine(ui.vehicle.map { it.drivingStatus?.value == 0 }.distinctUntilChanged(),
                snapshotFlow { ui.drivingRestricted }, Spotify.connected, Spotify.device) { ready, restricted, linked, device ->
                if (ready && !restricted && linked) device.orEmpty() else null
            }
            allowed.distinctUntilChanged().collectLatest { device ->
                clear()
                if (device == null) return@collectLatest
                hub.playback.map { it?.takeIf { p -> p.packageName == SPOTIFY } }
                    .distinctUntilChangedBy { listOf(it?.mediaId, it?.title, it?.artist, it?.album) }
                    .collectLatest { p ->
                        track = null
                        queue = emptyList()
                        liked = null
                        if (p != null) identify(p, device)
                    }
            }
        }
    }

    private suspend fun identify(p: PlaybackInfo, device: String) {
        p.episode()?.let {
            track = it
            return
        }
        try {
            val id = trackId(p.mediaId)
            val current = if (id != null) JSONObject(Spotify.api("tracks/$id")).record() else {
                if (device.isBlank()) return
                // Connect can lag the local session on a skip. Bind writes only to a matching track.
                var match: Record? = null
                for (wait in listOf(550L, 1500L)) {
                    delay(wait)
                    val response = Spotify.api("me/player?additional_types=track,episode")
                    if (response.isBlank()) continue
                    val player = JSONObject(response)
                    if (player.optJSONObject("device")?.optString("id") != device) continue
                    val item = player.optJSONObject("item")?.record() ?: continue
                    if (!item.name.equals(p.title, true) || item.artist?.let { !p.artist.contains(it.name, true) } == true) continue
                    match = item
                    break
                }
                match
            }
            if (current == null || !current.name.equals(p.title, true)) return
            if (current.type != "track" && current.type != "episode") return
            track = current
            if (current.type == "episode") return
            liked = JSONArray(Spotify.api("me/library/contains?uris=${encoded(current.uri)}")).getBoolean(0)
            if (device.isNotBlank()) {
                val response = JSONObject(Spotify.api("me/player/queue").ifBlank { return })
                if (response.optJSONObject("currently_playing")?.optString("id") == current.id)
                    queue = response.optJSONArray("queue").objects().mapIndexedNotNull { index, row ->
                        row.record(index)?.takeIf { it.type == "track" }
                    }
            }
        } catch (e: Exception) {
            error = e.musicMessage()
        }
    }

    fun callChanged(active: Boolean) {
        if (active) command?.cancel()
        hub.interruption.call(active, hub.current.value, parked)
    }

    fun stop() {
        scope.cancel()
        hub.interruption.reset()
    }

    private fun clear() {
        command?.cancel()
        browse?.cancel()
        history.clear()
        items = emptyList()
        more = null
        liked = null
        track = null
        queue = emptyList()
        error = null
        loading = false
    }

    fun open(page: Shelf) {
        history.openShelf(page)
        load()
    }

    fun back() {
        if (history.isNotEmpty()) history.removeAt(history.lastIndex)
        load()
    }

    fun player() {
        history.clear()
        load()
    }

    fun load(offset: Int = 0) {
        browse?.cancel()
        loading = false
        error = null
        if (offset == 0) {
            items = emptyList()
            more = null
        }
        val page = shelf ?: return
        val pins = Spotify.pins.value
        if (!parked || !Spotify.connected.value ||
            (page.kind == ShelfKind.Search && page.query.isBlank()) || (page.kind == ShelfKind.Pins && pins.isEmpty())) return
        loading = true
        browse = scope.launch {
            try {
                if (page.kind == ShelfKind.Search && offset == 0) delay(350)
                val result = withContext(Dispatchers.IO) {
                    parseShelf(page, JSONObject(Spotify.api(page.path(offset, pins))), offset, pins.size)
                }
                items = items + result.items
                more = result.more
            } catch (e: Exception) {
                error = e.musicMessage()
            } finally {
                if (isActive) loading = false
            }
        }
    }

    fun pin(artist: Record) {
        if (!parked || !Spotify.connected.value || artist.type != "artist") return
        Spotify.pin(artist.id)
        if (shelf?.kind == ShelfKind.Pins) load()
    }

    fun choose(item: Record) {
        when (item.type) {
            "artist" -> open(Shelf(ShelfKind.Artist, item))
            "playlist" -> open(Shelf(ShelfKind.Playlist, item))
            "album" -> open(Shelf(ShelfKind.Album, item))
            "show" -> open(Shelf(ShelfKind.Show, item))
            "track", "episode" -> play(item, shelf ?: return, items)
        }
    }

    fun resume(id: String) {
        val episode = Spotify.episodes.value.firstOrNull { it.episode.id == id }?.episode ?: return
        play(episode, null, listOf(episode))
    }

    fun playQueued(source: PlaybackSource, index: Int, song: QueueSong) {
        if (!parked || ui.call != null || sending || source !== hub.current.value || source.packageName != SPOTIFY) return
        val state = source.state.value
        val songs = queueSongs(state.queue, track, queue, state.canSkipTo)
        if (songs.getOrNull(index) != song || !song.canPlay(state.canSkipTo, Spotify.connected.value)) return
        if (song.entry != null && state.canSkipTo) {
            hub.interruption.cancelResume()
            source.skipTo(song.entry)
        } else {
            play(song.track ?: return, null, songs.drop(index).mapNotNull { it.track })
        }
    }

    private fun play(item: Record, page: Shelf?, tracks: List<Record>) {
        if (!item.playable || item !in tracks) return
        val device = Spotify.device.value
        if (!Spotify.installed) {
            error = "Install Spotify on your phone to play music."
            return
        }
        if (device == null || !hub.sessionAccess.value) {
            error = "Choose this phone and allow notification access in Aura."
            return
        }
        val body = playBody(item, page, tracks, Spotify.episodes.value)
        send {
            startPlayback(device, body)
            if (page != null && shelf == page) player()
        }
    }

    suspend fun searchPlayable(query: String): List<Record> {
        val page = Shelf(ShelfKind.Search, query = query)
        val json = JSONObject(Spotify.api(page.path(0, emptySet())))
        return parseShelf(page, json, 0, 0).items
            .filter { it.playable && (it.type == "track" || it.type == "episode") }.take(3)
    }

    suspend fun playVoiceMatch(track: Record) {
        val device = Spotify.device.value
        if (device == null || !Spotify.installed || !hub.sessionAccess.value || ui.call != null || sending)
            throw SpotifyError("Spotify playback unavailable.")
        startPlayback(device, playBody(track, null, listOf(track), Spotify.episodes.value))
    }

    private suspend fun startPlayback(device: String, body: String) {
        hub.interruption.cancelResume()
        Spotify.api("me/player/play?device_id=${encoded(device)}", "PUT", body)
    }

    fun like() {
        val item = track ?: return
        val saved = liked ?: return
        send {
            Spotify.api("me/library?uris=${encoded(item.uri)}", if (saved) "DELETE" else "PUT")
            if (track?.id == item.id) liked = !saved
        }
    }

    private fun send(action: suspend () -> Unit) {
        if (!parked || sending || ui.call != null || !Spotify.connected.value) return
        sending = true
        error = null
        command = scope.launch {
            try {
                action()
            } catch (e: Exception) {
                error = e.musicMessage()
            } finally {
                sending = false
            }
        }
    }
}

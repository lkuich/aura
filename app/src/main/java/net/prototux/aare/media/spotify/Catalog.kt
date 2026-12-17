package net.prototux.aare.media.spotify

import net.prototux.aare.media.QueueEntry
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

// Aura Music, 2026-12-16. Keep Spotify IDs and playlist offsets even when entries are unavailable.
internal enum class ShelfKind(val title: String) {
    Liked("Liked Songs"), Recent("Recently played"), Playlists("Playlists"),
    Pins("Pinned artists"), Search("Search"), Playlist("Playlist"), Album("Album"), Artist("Artist"), Show("Podcast")
}

internal val librarySections = listOf(ShelfKind.Liked, ShelfKind.Recent, ShelfKind.Playlists, ShelfKind.Pins)

// Library sections share one level. Back from a nested album, playlist or search returns to that section.
internal fun MutableList<Shelf>.openShelf(page: Shelf) {
    val current = lastOrNull()?.kind
    if (page.kind in librarySections && current in librarySections ||
        page.kind == ShelfKind.Search && current == ShelfKind.Search) this[lastIndex] = page
    else add(page)
}

internal data class Record(
    val type: String, val id: String, val name: String, val subtitle: String,
    val image: String?, val artist: Record? = null, val playable: Boolean = true, val position: Int = 0,
) {
    val uri get() = "spotify:$type:$id"
}

internal data class Shelf(val kind: ShelfKind, val parent: Record? = null, val query: String = "") {
    val title get() = parent?.name ?: kind.title
    fun path(offset: Int, pins: Set<String>): String {
        val page = "limit=30&offset=$offset"
        return when (kind) {
            ShelfKind.Playlists -> "me/playlists?$page"
            ShelfKind.Liked -> "me/tracks?$page"
            ShelfKind.Recent -> "me/player/recently-played?limit=50"
            ShelfKind.Pins -> "artists?ids=" + pins.drop(offset).take(30).joinToString(",")
            ShelfKind.Playlist -> "playlists/${parent!!.id}/items?$page"
            ShelfKind.Album -> "albums/${parent!!.id}/tracks?$page"
            ShelfKind.Artist -> "artists/${parent!!.id}/albums?$page"
            ShelfKind.Show -> "shows/${parent!!.id}/episodes?$page"
            ShelfKind.Search -> "search?q=${encoded(query.trim())}&type=track,show,episode,album,playlist&limit=10&offset=$offset"
        }
    }
}

internal fun encoded(value: String): String = URLEncoder.encode(value, "UTF-8")
internal fun JSONArray?.objects() = (0 until (this?.length() ?: 0)).mapNotNull { this?.optJSONObject(it) }
private val idPattern = Regex("[a-zA-Z0-9]{1,64}")

internal fun JSONObject.record(position: Int = 0, parent: Record? = null): Record? {
    val type = optString("type")
    if (type !in listOf("artist", "album", "playlist", "track", "show", "episode")) return null
    val id = optString("id")
    if (!idPattern.matches(id) || isNull("id")) return null
    val artists = optJSONArray("artists").objects()
    val cover = (optJSONObject("album") ?: this).optJSONArray("images").objects()
        .firstOrNull()?.optString("url")?.takeIf { it.startsWith("https://") } ?: parent?.image
    val artist = artists.firstOrNull()?.takeIf { it.optString("type") == "artist" && type != "artist" }?.record()
    val label = when (type) {
        "artist" -> "Artist"
        "playlist" -> "Playlist"
        "show" -> listOf("Podcast", optString("publisher")).filter { it.isNotBlank() }.joinToString(" · ")
        "episode" -> listOf("Episode", optString("release_date")).filter { it.isNotBlank() }.joinToString(" · ")
        "album" -> "Album · " + artists.joinToString { it.optString("name") }
        else -> artists.joinToString { it.optString("name") }
    }
    return Record(type, id, optString("name"), label, cover, artist,
        !optBoolean("is_local") && optBoolean("is_playable", true) && isNull("restrictions"), position)
}

internal data class Results(val items: List<Record>, val more: Int?)

internal fun parseShelf(shelf: Shelf, json: JSONObject, offset: Int, pinCount: Int): Results {
    if (shelf.kind == ShelfKind.Pins) return Results(json.optJSONArray("artists").objects().mapNotNull { it.record() },
        (offset + 30).takeIf { it < pinCount })
    val pages = if (shelf.kind == ShelfKind.Search) listOf("tracks", "shows", "episodes", "albums", "playlists")
        .mapNotNull { json.optJSONObject(it) } else listOf(json)
    var next: Int? = null
    val records = pages.flatMap { page ->
        val entries = page.optJSONArray("items") ?: return@flatMap emptyList()
        if (shelf.kind != ShelfKind.Recent && !page.isNull("next") && entries.length() > 0)
            next = offset + page.optInt("limit", entries.length()).coerceAtLeast(1)
        (0 until entries.length()).mapNotNull { i ->
            val row = entries.optJSONObject(i) ?: return@mapNotNull null
            val item = row.optJSONObject("item") ?: row.optJSONObject("track") ?: row
            item.record(offset + i, shelf.parent.takeIf { shelf.kind == ShelfKind.Album || shelf.kind == ShelfKind.Show })
        }
    }
    // Spotify ranks each search category separately. Show each first match before the second matches.
    return Results(if (shelf.kind == ShelfKind.Search) records.sortedBy { it.position } else records, next)
}

internal fun trackId(uri: String?): String? = uri?.takeIf { it.startsWith("spotify:track:") }
    ?.removePrefix("spotify:track:")?.takeIf(idPattern::matches)

internal fun episodeId(uri: String?): String? = uri?.takeIf { it.startsWith("spotify:episode:") }
    ?.removePrefix("spotify:episode:")?.takeIf(idPattern::matches)

internal data class QueueSong(val entry: QueueEntry?, val track: Record?) {
    val current get() = entry?.current == true
    fun canPlay(canSkipTo: Boolean, canStart: Boolean) =
        !current && ((entry != null && canSkipTo) || (canStart && track?.playable == true))
}

// The session can include past songs. Connect returns upcoming songs only, so never join by index.
internal fun queueSongs(entries: List<QueueEntry>, current: Record?, upcoming: List<Record>, canSkipTo: Boolean): List<QueueSong> {
    if (entries.isEmpty() || (!canSkipTo && upcoming.isNotEmpty() && entries.none { !it.current && trackId(it.mediaId) != null })) {
        return upcoming.map { QueueSong(null, it) }
    }
    return entries.mapIndexed { index, entry ->
        val id = trackId(entry.mediaId)
        val track = when {
            entry.current -> current
            id != null -> upcoming.find { it.id == id } ?: Record("track", id, entry.title, entry.subtitle, null, position = index)
            entry.subtitle.isBlank() || entry.mediaId?.startsWith("spotify:") == true -> null
            else -> upcoming.singleOrNull { it.name == entry.title && it.subtitle == entry.subtitle }
        }
        QueueSong(entry, track)
    }
}

internal fun playBody(track: Record, shelf: Shelf?, items: List<Record>, saved: List<EpisodeProgress> = emptyList()): String {
    require(track.playable)
    if (track.type == "episode") return JSONObject().apply {
        put("uris", JSONArray().put(track.uri))
        saved.firstOrNull { it.episode.id == track.id }?.let { put("position_ms", it.positionMs) }
    }.toString()
    require(track.type == "track")
    val context = shelf?.parent
    return JSONObject().apply {
        if (context != null && context.type in setOf("album", "playlist")) {
            put("context_uri", context.uri)
            put("offset", JSONObject().put("position", track.position))
        } else {
            val queue = items.dropWhile { it != track }.filter { it.type == "track" && it.playable }.take(100)
            require(queue.isNotEmpty())
            put("uris", JSONArray(queue.map { it.uri }))
        }
    }.toString()
}

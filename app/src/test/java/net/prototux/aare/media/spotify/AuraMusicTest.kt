package net.prototux.aare.media.spotify

import kotlinx.coroutines.flow.MutableStateFlow
import net.prototux.aare.media.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AuraMusicTest {
    @Test fun librarySectionsShareOneBackStepAndKeepDetailsNested() {
        val pages = mutableListOf<Shelf>()
        for (kind in librarySections) {
            pages.openShelf(Shelf(kind))
            assertEquals(listOf(Shelf(kind)), pages)
        }
        pages.openShelf(Shelf(ShelfKind.Search))
        pages.openShelf(Shelf(ShelfKind.Search, query = "jazz"))
        assertEquals("jazz", pages.last().query)
        pages.openShelf(Shelf(ShelfKind.Album))
        assertEquals(listOf(ShelfKind.Pins, ShelfKind.Search, ShelfKind.Album), pages.map { it.kind })
    }

    @Test fun callbackAllowsOnlyTheRegisteredAddressAndOptionalRootSlash() {
        for (address in listOf(CALLBACK, "$CALLBACK/")) {
            assertEquals(SignIn.Exchanging, validateReturn(address, "abc", "abc", 600_000))
            assertEquals(SignIn.Expired, validateReturn(address, "abc", "abc", 600_001))
            assertEquals(SignIn.Expired, validateReturn(address, null, null, 0))
            assertEquals(SignIn.Mismatch, validateReturn(address, "abc", null, 0))
            assertEquals(SignIn.Mismatch, validateReturn(address, "abc", "old", 0))
        }
        for (suffix in listOf("//", "/other", ":443", "@other", ".example", "%2F")) {
            assertEquals(SignIn.WrongAddress, validateReturn(CALLBACK + suffix, "abc", "abc", 1))
        }
    }

    private val city = """{"id":"city","name":"Still City","type":"track","album":{"images":[{"url":"https://i.scdn.co/cover"}]},"artists":[{"type":"artist","id":"grey","name":"Noah Grey"}]}"""
    private val afterglow = """{"id":"glow","type":"track","name":"Afterglow"}"""

    @Test fun playlistOffsetsSurviveUnavailableEntriesAndPagination() {
        val list = Shelf(ShelfKind.Playlist, Record("playlist", "night", "Night Drive", "", null))
        val results = parseShelf(list, JSONObject("""{"limit":3,"next":"ignored","items":[{"item":null},{"item":$city},{"track":$afterglow}]}"""), 30, 0)
        assertEquals(33, results.more)
        assertEquals(listOf("Still City", "Afterglow"), results.items.map { it.name })
        val city = results.items.first()
        assertEquals("grey", city.artist?.id)
        assertEquals("https://i.scdn.co/cover", city.image)
        val play = JSONObject(playBody(city, list, results.items))
        assertEquals("spotify:playlist:night", play.getString("context_uri"))
        assertEquals(31, play.getJSONObject("offset").getInt("position"))
    }

    @Test fun likedAndRecentUseSameIdsAndSkipUnplayableTracks() {
        val tracks = JSONObject("""{"items":[{"track":$city},{"track":{"id":"off","type":"track","is_playable":false}},{"track":$afterglow}]}""")
        val liked = Shelf(ShelfKind.Liked)
        val results = parseShelf(liked, tracks, 0, 0)
        assertEquals(results, parseShelf(Shelf(ShelfKind.Recent), tracks, 0, 0))
        assertEquals("""["spotify:track:city","spotify:track:glow"]""",
            JSONObject(playBody(results.items.first(), liked, results.items)).getJSONArray("uris").toString())
        assertTrue(parseShelf(liked, JSONObject("""{"items":[]}"""), 0, 0).items.isEmpty())
    }

    @Test fun queueUsesSessionOrderAndMatchesCoversWithoutGuessingByPosition() {
        val playing = JSONObject(afterglow).record()!!
        val next = JSONObject(city).record()!!
        val entries = listOf(
            QueueEntry(41, "Earlier", "", false),
            QueueEntry(42, "Afterglow", "", true),
            QueueEntry(43, "Still City", "Noah Grey", false, next.uri),
            QueueEntry(44, "Another", "", false, "spotify:track:other")
        )
        val songs = queueSongs(entries, playing, listOf(next), true)
        assertEquals(entries, songs.map { it.entry })
        assertNull(songs.first().track)
        assertTrue(songs.first().canPlay(true, false))
        assertFalse(songs.first().canPlay(false, true))
        assertFalse(songs[1].canPlay(true, false))
        assertEquals(next.image, songs[2].track?.image)
        assertTrue(songs[2].canPlay(false, true))
        assertEquals("other", songs[3].track?.id)
        assertFalse(songs[2].canPlay(false, false))
        val opaque = entries[2].copy(mediaId = null)
        assertNull(queueSongs(listOf(opaque), playing, listOf(next), false).single().entry)
        assertEquals(next, queueSongs(listOf(opaque), playing, listOf(next), true).single().track)
        assertNull(queueSongs(listOf(opaque), playing, listOf(next, next.copy(id = "other")), true).single().track)
    }

    @Test fun webQueueStartsAtTheSelectedOccurrenceAndSkipsUnavailableTracks() {
        val first = JSONObject(city).record()!!
        val second = JSONObject(afterglow).record(1)!!
        val items = listOf(first, second, first.copy(position = 2), second.copy(position = 3, playable = false))
        val songs = queueSongs(emptyList(), null, items, false)
        assertFalse(songs.last().canPlay(false, true))
        val body = JSONObject(playBody(songs[2].track!!, null, items))
        assertEquals("""["spotify:track:city"]""", body.getJSONArray("uris").toString())
    }

    @Test fun searchSurfacesShowsAndEpisodesAlongsideSongs() {
        val search = Shelf(ShelfKind.Search, query = "News")
        val show = """{"type":"show","id":"news","name":"The News","publisher":"Radio","images":[{"url":"https://i.scdn.co/show"}]}"""
        val episode = """{"type":"episode","id":"ep1","name":"Today","release_date":"2026-12-16"}"""
        val response = JSONObject("""{"tracks":{"items":[$city,$afterglow]},"shows":{"items":[$show,null]},"episodes":{"items":[$episode]}}""")
        val results = parseShelf(search, response, 0, 0).items
        assertEquals(listOf("city", "news", "ep1", "glow"), results.map { it.id })
        val page = Shelf(ShelfKind.Show, results[1])
        assertEquals("Podcast · Radio", page.parent!!.subtitle)
        assertEquals("shows/news/episodes?limit=30&offset=0", page.path(0, emptySet()))
        val episodes = parseShelf(page, JSONObject("""{"items":[$episode],"limit":30,"next":"more"}"""), 0, 0)
        assertEquals(30, episodes.more)
        assertEquals("https://i.scdn.co/show", episodes.items.single().image)
        assertEquals("Episode · 2026-12-16", episodes.items.single().subtitle)
        assertEquals("""["spotify:episode:ep1"]""", JSONObject(playBody(results[2], search, results)).getJSONArray("uris").toString())
        assertEquals("""["spotify:track:city","spotify:track:glow"]""", JSONObject(playBody(results[0], search, results)).getJSONArray("uris").toString())
    }

    @Test fun episodeIdentityRequiresSpotifyAndAnEpisodeIdOrMatchingConnectResult() {
        val session = PlaybackInfo(SPOTIFY, "Today", "The News", "", null, true,
            30_000, 3_600_000, 0, "spotify:episode:ep1")
        val episode = session.episode()!!
        assertEquals("spotify:episode:ep1", episode.uri)
        assertEquals("The News", episode.subtitle)
        assertEquals(episode, session.copy(mediaId = null).episode(episode))
        assertNull(session.copy(mediaId = "opaque", title = "Yesterday").episode(episode))
        assertNull(session.copy(mediaId = "spotify:track:ep1").episode(episode))
        assertNull(session.copy(mediaId = "spotify:episode:bad/id").episode())
        assertNull(session.copy(packageName = "another.player").episode(episode))
    }

    @Test fun savedEpisodeResumesByIdAfterReloadEvenFromAnotherShelf() {
        val episode = Record("episode", "ep1", "Today", "The News", null)
        val saved = decodeEpisodes(listOf(EpisodeProgress(episode, 1_234_567, 3_600_000)).encodeEpisodes())
        assertEquals(episode, saved.single().episode)
        val search = episode.copy(subtitle = "Episode · 2026-12-16", position = 2)
        val play = JSONObject(playBody(search, null, listOf(search), saved))
        assertEquals(1_234_567L, play.getLong("position_ms"))
        assertEquals("""["spotify:episode:ep1"]""", play.getJSONArray("uris").toString())
        for (other in listOf(episode.copy(id = "ep2"), episode.copy(type = "track"))) {
            assertFalse(JSONObject(playBody(other, null, listOf(other), saved)).has("position_ms"))
        }
        assertTrue(decodeEpisodes("invalid").isEmpty())
        assertTrue(decodeEpisodes("""[{"id":"../other","name":"x","position":1,"duration":10}]""").isEmpty())
    }

    @Test fun progressKeepsFiveRecentUnfinishedEpisodesAndAllowsBackwardSeeks() {
        val progress = EpisodeProgress(Record("episode", "ep1", "Today", "The News", null), 40_000, 100_000)
        var saved = emptyList<EpisodeProgress>()
        for (i in 0..5) saved = saved.updated(progress.copy(episode = progress.episode.copy(id = "ep$i")))
        assertEquals(listOf("ep5", "ep4", "ep3", "ep2", "ep1"), saved.map { it.episode.id })
        val rewound = progress.copy(positionMs = 15_000)
        saved = saved.updated(rewound)
        assertEquals(5, saved.size)
        assertEquals(rewound, saved.first())
        assertEquals(saved, saved.updated(progress.copy(positionMs = 0)))
        assertEquals(saved, saved.updated(progress.copy(durationMs = 0)))
        assertEquals(saved.drop(1), saved.updated(progress.copy(positionMs = 99_000)))
    }

    @Test fun searchAndPins() {
        val search = Shelf(ShelfKind.Search, query = "Mira Vale & 鄧")
        assertTrue(search.path(0, emptySet()).startsWith("search?q=Mira+Vale+%26+%E9%84%A7&type=track,show,episode,album,playlist&"))
        val result = parseShelf(search, JSONObject("""{"tracks":{"items":[$afterglow]},"artists":{"items":[null,{"type":"artist","id":"mira","name":"Mira Vale"}]}}"""), 0, 0)
        assertEquals(listOf("glow"), result.items.map { it.id })
        assertEquals("artists?ids=mira", Shelf(ShelfKind.Pins).path(0, setOf("mira")))
    }

    private class Source(playing: Boolean) : PlaybackSource {
        override val packageName = SPOTIFY
        override val key = "session"
        override val isConnection = false
        override val state = MutableStateFlow(SourceState(info = PlaybackInfo(SPOTIFY, "", "", "", null, playing, 0, 0, 0)))
        val commands = mutableListOf<String>()
        override fun play() { commands += "play" }
        override fun pause() {
            commands += "pause"
            state.value = SourceState(info = state.value.info!!.copy(playing = false))
        }
        override fun playPause() = error("no toggles")
        override fun next() { commands += "next" }
        override fun previous() { commands += "previous" }
        override fun seekTo(positionMs: Long) { commands += "seek $positionMs" }
        override fun skipTo(entry: QueueEntry) = Unit
    }

    @Test fun wheelRestartsSongsAtThreeSecondsAndSkipsEarlierOrWhenUnseekable() {
        val source = Source(true)
        val song = source.state.value.info!!.copy(title = "Today", durationMs = 180_000, mediaId = "spotify:track:abc")
        source.state.value = SourceState(info = song, canSeek = true, canNext = true, canPrevious = true)
        source.wheelSkip(true, null, 40_000)
        source.wheelSkip(false, null, 2_999)
        source.wheelSkip(false, null, 3_000)
        source.state.value = SourceState(info = song, canSeek = false)
        source.wheelSkip(false, null, 40_000)
        assertEquals(listOf("next", "previous", "seek 0", "previous"), source.commands)
    }

    @Test fun wheelSeeksTenSecondsEvenWhenEpisodeSkippingIsAvailable() {
        val source = Source(true)
        val info = source.state.value.info!!.copy(title = "Today", mediaId = "spotify:episode:ep1",
            durationMs = 60_000, speed = 1.5f)
        val state = SourceState(info = info, canSeek = true, canNext = true, canPrevious = true)
        source.state.value = state
        source.wheelSkip(true, null, 10_000)
        source.wheelSkip(false, null, 10_000)
        source.state.value = state.copy(info = info.copy(mediaId = null))
        source.wheelSkip(true, info.episode(), 38_000)
        source.state.value = state.copy(info = info.copy(packageName = "other", mediaId = null), isPodcast = true)
        source.wheelSkip(false, null, 2_000)
        source.state.value = state.copy(info = info.copy(mediaId = null), canNext = false, canPrevious = false)
        source.wheelSkip(true, null, 2_000)
        source.state.value = state.copy(canSeek = false)
        source.wheelSkip(true, null, 10_000)
        assertEquals(listOf("seek 25000", "seek 5000", "seek 60000", "seek 0", "seek 13000"), source.commands)
    }

    @Test fun relativeSeeksRequireSupportAndStayInsideTheEpisode() {
        val source = Source(true)
        val info = source.state.value.info!!.copy(durationMs = 7_200_000L, speed = 1.5f)
        assertFalse(source.seekBy(30_000, 0))
        source.state.value = SourceState(info = info, canSeek = false)
        assertFalse(source.seekBy(30_000, 0))
        source.state.value = SourceState(info = info, canSeek = true)
        assertTrue(source.seekBy(-10_000, 500))
        assertTrue(source.seekBy(30_000, 2_400_000L))
        assertTrue(source.seekBy(30_000, 4_799_000L))
        assertEquals(listOf("seek 0", "seek 3630000", "seek 7200000"), source.commands)
    }

    @Test fun overlappingFocusAndCallPauseAndResumeOnce() {
        val source = Source(true)
        val guard = SpotifyPause()
        guard.call(true, source, true)
        guard.loseFocus(source, true)
        guard.call(false, source, true)
        assertEquals(listOf("pause"), source.commands)
        guard.gainFocus(source, true)
        guard.gainFocus(source, true)
        assertEquals(listOf("pause","play"), source.commands)
    }

    @Test fun neverResumeManualPauseSourceChangeOrRestriction() {
        for (case in listOf("paused", "manual", "change", "restricted", "lost", "stop")) {
            val source = Source(case != "paused")
            val guard = SpotifyPause()
            guard.call(true, source, true)
            when (case) {
                "manual" -> guard.cancelResume()
                "change" -> guard.sourceChanged(Source(false))
                "lost" -> guard.loseFocus(source, false)
                "stop" -> guard.reset()
            }
            guard.call(false, source, case != "restricted")
            guard.gainFocus(source, true)
            assertEquals(case, if (case == "paused") emptyList() else listOf("pause"), source.commands)
        }
    }
}

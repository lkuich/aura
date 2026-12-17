package net.prototux.aare.media.youtube

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class YouTubeTest {
    private val channel = channels.keys.first()
    private val item = Upload("123456789_a", "A & B", channel, "2026-12-16")
    private val xml = """
        <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015"><title>Uploads</title>
        <entry><yt:channelId>${channels[channel]}</yt:channelId><yt:videoId>${item.id}</yt:videoId>
        <title>A &amp; B</title><published>${item.published}</published></entry></feed>
    """.trimIndent()

    @Test fun onlyRegularVideosFromTheRequestedChannel() {
        assertEquals(listOf(item), parseUploads(xml, channel))
        assertTrue(parseUploads(xml, channels.keys.last()).isEmpty())
        assertTrue(parseUploads(xml.replace(item.id, "bad/path"), channel).isEmpty())
        assertTrue(parseUploads(xml.replace("<entry>", """<entry><link href="https://www.youtube.com/shorts/123"/>"""), channel).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { parseUploads("<!DOCTYPE feed>$xml", channel) }
    }

    private val values = mutableMapOf<String, Any?>()
    private val prefs = Proxy.newProxyInstance(javaClass.classLoader,
        arrayOf(SharedPreferences::class.java, SharedPreferences.Editor::class.java)) { proxy, method, args ->
        when (method.name) {
            "getStringSet" -> values[args[0]]
            "edit" -> proxy
            "putStringSet" -> { values[args[0] as String] = args[1]; proxy }
            "apply" -> null
            else -> error(method.name)
        }
    } as SharedPreferences
    private var parked = true
    private var useApp = false
    private fun session() = YouTube(CoroutineScope(Dispatchers.Unconfined), prefs, { useApp }) { parked }

    @Test fun phoneAppNeedsLocalConsentAndParkingThroughLaunch() {
        val video = session()
        video.openPhoneApp()
        assertNull(video.page)
        useApp = true
        assertFalse(video.mayLaunchPhoneApp())
        video.openPhoneApp()
        assertEquals(VideoPage.PhoneApp, video.page)
        assertTrue(video.mayLaunchPhoneApp())
        useApp = false
        assertFalse(video.mayLaunchPhoneApp())
        useApp = true
        parked = false
        assertFalse(video.mayLaunchPhoneApp())
        var releases = 0
        video.release = { releases++ }
        video.interrupt()
        video.openPhoneApp()
        assertNull(video.page)
        parked = true
        assertFalse(video.mayLaunchPhoneApp())
        assertEquals(1, releases)
    }

    @Test fun bookmarksAndFollowsAreLocalAndSearchable() {
        session().apply { follow(channel); save(item) }
        session().apply {
            assertEquals(setOf(channel), following)
            tab = VideoTab.Library
            assertEquals(listOf(item), results())
            query = "a & b"
            assertEquals(listOf(item), results())
            query = "missing"
            assertTrue(results().isEmpty())
            follow(channel)
            save(item)
        }
        assertTrue(session().saved.isEmpty())
        assertTrue(session().following.isEmpty())
    }

    @Test fun switchingToPublicPlaybackClosesThePhoneDisplay() {
        val video = session()
        useApp = true
        video.openPhoneApp()
        var releases = 0
        video.release = { releases++ }
        video.play(item)
        assertEquals(1, releases)
        assertFalse(video.mayLaunchPhoneApp())
        assertEquals(VideoPage.Web(item.id), video.page)
    }

    @Test fun lossOfParkingReleasesPlayerOnceAndBlocksLateActions() {
        val video = session()
        var releases = 0
        video.query = "A & B"
        video.searchOnline()
        assertEquals(VideoPage.Web("https://m.youtube.com/results?search_query=A+%26+B"), video.page)
        video.close()
        video.play(item.copy(id = "invalid"))
        assertNull(video.page)
        video.play(item)
        assertEquals(VideoPage.Web(item.id), video.page)
        video.release = { releases++ }
        parked = false
        video.interrupt()
        video.interrupt()
        assertNull(video.query)
        video.play(item)
        video.query = "blocked"
        video.searchOnline()
        assertNull(video.page)
        assertEquals(1, releases)
    }
}

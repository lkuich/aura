package net.prototux.aare.media.youtube

import android.content.SharedPreferences
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory

// Aura, 2026-12-16. Public Atom uploads. Follows and bookmarks belong to this device.
internal val channels = linkedMapOf(
    "Top Gear" to "UCjOl2AUblVmg2rA_cRgZkFg",
    "NPR Music" to "UC4eYXhJI4-7wSWc8UNRwD4A",
    "National Geographic" to "UCpVm7bg6pXKo1Pr6k5kxG9A",
    "Veritasium" to "UCHnyfMqiRRG1u-2MsSQLbXA",
    "Marques Brownlee" to "UCBJycsmduvYEL83R_U4JriQ",
    "TED-Ed" to "UCsooa4yRKGN_zEE8iknghZA",
)

internal data class Upload(val id: String, val title: String, val channel: String, val published: String)
internal enum class VideoTab { Home, Subscriptions, Library }
private val videoId = Regex("[A-Za-z0-9_-]{11}")

internal fun parseUploads(xml: String, channel: String): List<Upload> {
    require(!xml.contains("<!DOCTYPE", ignoreCase = true))
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(xml)))
    val entries = doc.getElementsByTagName("entry")
    return (0 until entries.length).mapNotNull { i ->
        val entry = entries.item(i) as Element
        fun field(name: String) = entry.getElementsByTagName(name).item(0)?.textContent.orEmpty().trim()
        val id = field("yt:videoId")
        val title = field("title")
        val link = entry.getElementsByTagName("link").item(0) as? Element
        if (link?.getAttribute("href")?.contains("/shorts/") == true) return@mapNotNull null
        if (field("yt:channelId") != channels.getValue(channel) || !videoId.matches(id) || title.isBlank()) null
        else Upload(id, title, channel, field("published"))
    }
}

private fun uploads(channel: String): List<Upload> {
    val connection = URL("https://www.youtube.com/feeds/videos.xml?channel_id=${channels.getValue(channel)}")
        .openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 7000
        connection.readTimeout = 7000
        connection.instanceFollowRedirects = false
        check(connection.responseCode == 200)
        val xml = connection.inputStream.bufferedReader().use { input ->
            val content = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                content.append(buffer, 0, count)
                require(content.length <= 512 * 1024)
            }
            content.toString()
        }
        parseUploads(xml, channel)
    } finally {
        connection.disconnect()
    }
}

// Aura, 2026-12-16. Account data stays inside the installed YouTube app.
internal const val YOUTUBE_PACKAGE = "com.google.android.youtube"

internal sealed interface VideoPage {
    data object PhoneApp : VideoPage
    data class Web(val target: String) : VideoPage
}

internal class YouTube(
    private val scope: CoroutineScope,
    private val prefs: SharedPreferences,
    private val usePhoneApp: () -> Boolean,
    private val allowed: () -> Boolean,
) {
    var tab by mutableStateOf(VideoTab.Home)
    var query by mutableStateOf<String?>(null)
    var browse by mutableStateOf(false)
    var following by mutableStateOf(prefs.getStringSet("following", null).orEmpty().intersect(channels.keys))
        private set
    var saved by mutableStateOf(prefs.getStringSet("saved", null).orEmpty().mapNotNull { row ->
        runCatching {
            val a = JSONArray(row)
            Upload(a.getString(0), a.getString(1), a.getString(2), a.getString(3))
                .takeIf { videoId.matches(it.id) && it.channel in channels }
        }.getOrNull()
    }.sortedByDescending { it.published })
        private set
    private var feed by mutableStateOf(emptyList<Upload>())
    private var fetch: Job? = null
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var page by mutableStateOf<VideoPage?>(null)
        private set
    var release: (() -> Unit)? = null

    fun load(refresh: Boolean = false) {
        if (!allowed() || loading || (!refresh && (feed.isNotEmpty() || failed))) return
        loading = true
        failed = false
        fetch = scope.launch {
            val groups = channels.keys.map { channel ->
                async(Dispatchers.IO) {
                    try {
                        uploads(channel)
                    } catch (e: Exception) {
                        ensureActive()
                        null
                    }
                }
            }.awaitAll()
            if (allowed()) {
                failed = groups.any { it == null }
                feed = groups.filterNotNull().flatten().distinctBy { it.id }.sortedByDescending { it.published }
                    .ifEmpty { feed }
            }
            loading = false
        }
    }

    fun results(): List<Upload> {
        val term = query?.trim()
        if (term != null) return (feed + saved).distinctBy { it.id }.filter {
            it.title.contains(term, true) || it.channel.contains(term, true)
        }
        return when (tab) {
            VideoTab.Home -> feed
            VideoTab.Subscriptions -> feed.filter { it.channel in following }
            VideoTab.Library -> saved
        }
    }

    fun follow(channel: String) {
        if (!allowed() || channel !in channels) return
        following = if (channel in following) following - channel else following + channel
        prefs.edit().putStringSet("following", following).apply()
    }

    fun save(item: Upload) {
        if (!allowed() || !videoId.matches(item.id) || item.channel !in channels) return
        saved = if (saved.any { it.id == item.id }) saved.filterNot { it.id == item.id } else listOf(item) + saved
        prefs.edit().putStringSet("saved", saved.map {
            JSONArray(listOf(it.id, it.title, it.channel, it.published)).toString()
        }.toSet()).apply()
    }

    fun openPhoneApp() {
        if (allowed() && usePhoneApp()) open(VideoPage.PhoneApp)
    }

    fun mayLaunchPhoneApp() = page == VideoPage.PhoneApp && usePhoneApp() && allowed()

    fun play(item: Upload) {
        if (allowed() && videoId.matches(item.id)) open(VideoPage.Web(item.id))
    }

    fun searchOnline() {
        val term = query?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (allowed()) open(VideoPage.Web("https://m.youtube.com/results?search_query=" + URLEncoder.encode(term, "UTF-8")))
    }

    private fun open(next: VideoPage) {
        if (page == next) return
        close()
        page = next
    }

    fun close() {
        page = null
        release?.invoke()
        release = null
    }

    fun interrupt() {
        close()
        fetch?.cancel()
        loading = false
        query = null
    }
}

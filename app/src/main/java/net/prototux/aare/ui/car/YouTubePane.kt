package net.prototux.aare.ui.car

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.prototux.aare.R
import net.prototux.aare.media.ArtLoader
import net.prototux.aare.media.rememberArt
import net.prototux.aare.media.spotify.AuraMusic
import net.prototux.aare.media.youtube.*

// Aura, 2026-12-16. Phone audio stays with the original media session.
@Composable
internal fun YouTubePane(video: YouTube?, music: AuraMusic?, inCall: Boolean) {
    if (video == null || inCall) {
        Column(Modifier.fillMaxSize().background(Color(0xFF101216)).padding(16.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(R.drawable.aura_youtube), "YouTube", Modifier.size(48.dp), Color.White)
            Text(if (inCall) "Video unavailable during calls" else "Connect to a parked car to watch YouTube",
                Modifier.padding(top = 12.dp), Color.LightGray)
        }
        return
    }
    val source = music?.hub?.current?.collectAsState()?.value
    val service = when (source?.packageName) {
        YOUTUBE_PACKAGE -> "YouTube"
        "com.google.android.apps.youtube.music" -> "YouTube Music"
        else -> null
    }
    val state = if (service != null) source?.state?.collectAsState()?.value else null
    val player = music != null && source != null && service != null && state?.info != null
    val query = video.query
    BackHandler(player && video.browse && query == null) { video.browse = false }
    BackHandler(query != null) { video.query = null }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF101216)).padding(horizontal = 16.dp)) {
        val wide = maxWidth >= 490.dp
        val inline = maxWidth >= 590.dp
        Column {
            if (player && !video.browse) {
                Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                    DemoLabel("$service · Audio", Modifier.weight(1f))
                    DemoButton("Videos") { video.browse = true }
                }
                SessionPlayer(music, source, state, Modifier.weight(1f).fillMaxWidth())
                return@Column
            }
            LaunchedEffect(video) { video.load() }
            if (query == null) {
                Row(Modifier.height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.aura_youtube), null, Modifier.size(33.dp), Color.White)
                    Text("YouTube", Modifier.padding(start = 8.dp), Color.White,
                        fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.9).sp)
                    Spacer(Modifier.weight(1f))
                    if (inline) Tabs(video)
                    Spacer(Modifier.weight(1f))
                    if (player) MediaAction(Icons.Rounded.Headphones, "Phone audio") { video.browse = false }
                    val voice = LocalVoice.current
                    MediaAction(Icons.Rounded.Search, "Search YouTube", active = true) {
                        video.query = ""
                        voice?.input(VoiceInput.YouTube, automatic = true)
                    }
                }
                if (!inline) Tabs(video)
                if (video.tab == VideoTab.Subscriptions) Channels(video)
            } else {
                Search(video, query)
            }
            val results by remember(video) { derivedStateOf { video.results() } }
            val empty = when {
                query != null && !video.loading -> "No matching uploads"
                video.tab == VideoTab.Library -> "Bookmark a video to save it here"
                video.tab == VideoTab.Subscriptions && video.following.isEmpty() -> "Choose channels to follow on this device"
                video.loading -> "Loading videos…"
                else -> "Couldn’t load videos"
            }
            if (results.isEmpty()) {
                Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    if (video.loading && video.tab != VideoTab.Library) CircularProgressIndicator(color = demoGold, modifier = Modifier.size(28.dp))
                    Text(empty, Modifier.padding(12.dp), Color.White, fontSize = 17.sp)
                    if (video.failed && !video.loading && video.tab != VideoTab.Library) {
                        DemoButton("Retry") { video.load(true) }
                    }
                }
            } else key(video.tab, query) {
                LazyVerticalGrid(GridCells.Fixed(if (wide) 2 else 1), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 14.dp)) {
                    if (video.failed && video.tab != VideoTab.Library) item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DemoLabel("Some channels unavailable", Modifier.weight(1f), small = true)
                            DemoButton("Retry") { video.load(true) }
                        }
                    }
                    items(results, key = { it.id }) { upload ->
                        VideoCard(upload, music?.hub?.art, video, wide)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tabs(video: YouTube) {
    DemoTabs(VideoTab.entries.map { it.name }, video.tab.name) { video.tab = VideoTab.valueOf(it) }
}

@Composable
private fun Channels(video: YouTube) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (channel in channels.keys) {
            val followed = channel in video.following
            Row(Modifier.height(48.dp).background(if (followed) demoGold else demoGlass, CircleShape)
                .semantics { selected = followed }.carClickable(CircleShape) { video.follow(channel) }
                .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (followed) Color.Black else Color.White
                Icon(if (followed) Icons.Rounded.Check else Icons.Rounded.Add, null, Modifier.size(20.dp), ink)
                DemoLabel(channel, Modifier.padding(start = 6.dp), small = true, color = ink)
            }
        }
    }
}

@Composable
private fun VideoCard(item: Upload, art: ArtLoader?, video: YouTube, wide: Boolean) {
    val thumbnail = Uri.parse("https://i.ytimg.com/vi/${item.id}/hqdefault.jpg")
    val image = art?.let { rememberArt(it, thumbnail, null, null, 480) }
    val saved = video.saved.any { it.id == item.id }
    val shape = RoundedCornerShape(12.dp)
    val cover = @Composable {
        Box((if (wide) Modifier.fillMaxWidth() else Modifier.fillMaxWidth(.38f))
            .aspectRatio(16f / 9).clip(shape).background(demoGlass), contentAlignment = Alignment.Center) {
            if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Rounded.PlayArrow, null, Modifier.size(34.dp), demoGold)
        }
    }
    val metadata = @Composable { modifier: Modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.title, color = Color.White, fontSize = if (wide) 18.sp else 16.sp,
                    fontWeight = FontWeight.Medium, lineHeight = if (wide) 22.sp else 20.sp,
                    minLines = if (wide) 2 else 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
                DemoLabel(item.channel, Modifier.padding(top = 4.dp), small = true)
            }
            MediaAction(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                if (saved) "Remove from Library" else "Save to Library", active = saved) { video.save(item) }
        }
    }
    val card = Modifier.fillMaxWidth().carClickable(shape) { video.play(item) }
    if (wide) Column(card) {
        cover()
        metadata(Modifier.padding(top = 8.dp))
    } else Row(card, verticalAlignment = Alignment.CenterVertically) {
        cover()
        metadata(Modifier.weight(1f).padding(start = 12.dp))
    }
}

@Composable
private fun Search(video: YouTube, query: String) {
    Row(Modifier.height(62.dp), verticalAlignment = Alignment.CenterVertically) {
        MediaAction(Icons.AutoMirrored.Rounded.ArrowBack, "Close search") { video.query = null }
        VoiceSearch(VoiceInput.YouTube, "Search YouTube", query) { video.query = "" }
        MediaAction(Icons.Rounded.Search, "Search all YouTube", enabled = query.isNotBlank(), active = true, click = video::searchOnline)
    }
    if (query.isEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        channels.keys.forEach { channel ->
            DemoButton(channel, compact = true) { video.query = channel }
        }
    }
}

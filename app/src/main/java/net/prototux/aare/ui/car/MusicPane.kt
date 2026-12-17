package net.prototux.aare.ui.car

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalContext
import net.prototux.aare.ui.startSafely
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.prototux.aare.R
import net.prototux.aare.media.*
import net.prototux.aare.media.spotify.*
import net.prototux.aare.media.spotify.Record

// Aura, 2026-12-16. The prototype player shares the same session as Home and car keys.
private val cream = Color(0xFFEFD5AA)
private val secondary = Color(0xFFB7C5CB)
private val soft = Color.White.copy(alpha = .08f)
private val rounded = RoundedCornerShape(14.dp)

@Composable
internal fun MediaAction(icon: ImageVector, description: String, enabled: Boolean = true, active: Boolean = false, click: () -> Unit) {
    val foreground = MaterialTheme.colorScheme.onSurface
    Icon(icon, description, Modifier.size(48.dp).clip(CircleShape)
        .carClickable(CircleShape, enabled, onClick = click).padding(11.dp),
        tint = if (!enabled) foreground.copy(alpha = .3f) else if (active) cream else foreground)
}

@Composable
private fun Mark(item: Record?, homeUnit: Dp? = null) {
    val context = LocalContext.current
    val target = item?.let { "https://open.spotify.com/${it.type}/${it.id}" } ?: "https://open.spotify.com/"
    Box(Modifier.size(48.dp).carClickable(CircleShape) {
        context.applicationContext.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(target))
            .setPackage(SPOTIFY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }, contentAlignment = if (homeUnit == null) Alignment.Center else Alignment.CenterStart) {
        Image(painterResource(R.drawable.spotify_white), "Open in Spotify on phone", Modifier.size(homeUnit?.times(29) ?: 32.dp))
    }
}

@Composable
private fun Cover(
    music: AuraMusic, record: Record?, modifier: Modifier, local: Bitmap? = null,
    large: Boolean = false, entry: QueueEntry? = null,
) {
    val uri = record?.image?.let(Uri::parse) ?: entry?.artUri
    val art = local ?: entry?.art ?: key(uri, entry?.artData) {
        rememberArt(music.hub.art, uri, entry?.artData, if (entry != null) SPOTIFY else null, if (large) 512 else 144)
    }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(soft), contentAlignment = Alignment.Center) {
        if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize())
        else Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(.47f), tint = secondary)
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier, small: Boolean = false, color: Color = if (small) secondary else Color.White) {
    Text(text, modifier, fontSize = if (small) 14.sp else 18.sp, fontWeight = if (small) FontWeight.Normal else FontWeight.Medium,
        maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
}

@Composable
internal fun SessionTransport(music: AuraMusic, source: PlaybackSource, state: SourceState, homeUnit: Dp? = null) {
    val seeking = state.canSeek && (state.info?.durationMs ?: 0) > 0
    val pause = state.showPause
    val backLabel = if (seeking && !state.canPrevious) "Back 10 seconds" else "Previous"
    val toggleLabel = if (pause) "Pause" else "Play"
    val nextLabel = if (seeking && !state.canNext) "Forward 30 seconds" else "Next"
    val back = {
        if (music.hub.current.value === source) {
            if (seeking && !state.canPrevious) source.seekBy(-10_000, SystemClock.elapsedRealtime())
            else music.hub.previous()
        }
    }
    val toggle = { if (music.hub.current.value === source) music.hub.playPause() }
    val next = {
        if (music.hub.current.value === source) {
            if (seeking && !state.canNext) source.seekBy(30_000, SystemClock.elapsedRealtime())
            else music.hub.next()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(homeUnit?.times(42) ?: 10.dp)) {
        if (homeUnit == null) {
            MediaAction(if (seeking && !state.canPrevious) Icons.Rounded.Replay10 else Icons.Rounded.SkipPrevious,
                backLabel, seeking || state.canPrevious, click = back)
            Icon(if (pause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, toggleLabel,
                Modifier.size(54.dp).clip(CircleShape).background(cream).carClickable(CircleShape, onClick = toggle)
                    .padding(10.dp), tint = Color(0xFF12191B))
            MediaAction(if (seeking && !state.canNext) Icons.Rounded.Forward30 else Icons.Rounded.SkipNext,
                nextLabel, seeking || state.canNext, click = next)
        } else {
            val button = Modifier.size((homeUnit * 92).coerceAtLeast(48.dp))
            val side = Modifier.size((homeUnit * 31).coerceAtLeast(21.dp))
            Box(button.carClickable(CircleShape, enabled = seeking || state.canPrevious, onClick = back),
                contentAlignment = Alignment.Center) {
                if (seeking && !state.canPrevious) Icon(Icons.Rounded.Replay10, backLabel, side, Color.White)
                else Icon(painterResource(R.drawable.aura_skip_back), backLabel, side, Color.White.copy(if (state.canPrevious) .9f else .35f))
            }
            Box(button.carClickable(CircleShape, onClick = toggle), contentAlignment = Alignment.Center) {
                Icon(painterResource(if (pause) R.drawable.aura_pause else R.drawable.aura_play), toggleLabel,
                    Modifier.size((homeUnit * 43).coerceAtLeast(28.dp)), cream)
            }
            Box(button.carClickable(CircleShape, enabled = seeking || state.canNext, onClick = next),
                contentAlignment = Alignment.Center) {
                if (seeking && !state.canNext) Icon(Icons.Rounded.Forward30, nextLabel, side, Color.White)
                else Icon(painterResource(R.drawable.aura_skip_forward), nextLabel, side, Color.White.copy(if (state.canNext) .9f else .35f))
            }
        }
    }
}

@Composable
internal fun BoxScope.MusicHome(music: AuraMusic, focused: Boolean, modifier: Modifier, open: () -> Unit) {
    val current = music.hub.current.collectAsState().value ?: return
    val spotify = current.packageName == SPOTIFY
    val state by current.state.collectAsState()
    val p = state.info ?: return
    AnimatedVisibility(focused && p.playing, Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = 54.dp),
        enter = fadeIn(tween(350, 220)), exit = fadeOut(tween(180))) {
        PlaybackBars(true)
    }
    AnimatedVisibility(!focused, modifier, enter = fadeIn(tween(320)) + slideInHorizontally(tween(520)) { it / 5 },
        exit = fadeOut(tween(320)) + slideOutHorizontally(tween(520)) { it / 5 }) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val unit = maxWidth / 522
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().height((unit * 70).coerceAtLeast(48.dp)),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (spotify) Mark(music.track, unit)
                    Text(if (spotify) "SPOTIFY" else "NOW PLAYING", color = cream,
                        fontSize = (unit.value * 17).coerceAtLeast(12f).sp,
                        letterSpacing = (unit.value * 3).sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    PlaybackBars(state.showPause, unit)
                }
                Row(Modifier.fillMaxWidth().carClickable(rounded, onClick = open),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 28)) {
                    Cover(music, if (spotify) music.track else null, Modifier.size(unit * 128).clip(RoundedCornerShape(unit * 9)), p.art)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(unit * 10)) {
                        Text(p.title, color = Color.White, fontWeight = FontWeight.Medium,
                            fontSize = (unit.value * 40).sp, letterSpacing = (-.8f * unit.value).sp,
                            lineHeight = (unit.value * 44).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.artist.ifBlank { p.album }, color = Color(0xDEFFFBF4), fontSize = (unit.value * 28).sp,
                            lineHeight = (unit.value * 34).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (p.durationMs > 0) Progress(music, current, state, p, homeUnit = unit)
                SessionTransport(music, current, state, unit)
            }
        }
    }
}

@Composable
internal fun PlaybackBars(playing: Boolean, unit: Dp = .72.dp) {
    val phase = if (playing) rememberInfiniteTransition(label = "Playback").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Bars"
    ) else null
    val offsets = remember { floatArrayOf(0f, .35f, .75f, .18f, .52f) }
    Canvas(Modifier.size(unit * 35, unit * 27)) {
        val width = size.width * 3 / 35
        offsets.forEachIndexed { i, offset ->
            val fraction = if (phase == null) .23f else .6f + .4f * kotlin.math.cos((phase.value + offset / 1.1f) * 6.283185f)
            val height = size.height * fraction
            drawRoundRect(cream, androidx.compose.ui.geometry.Offset(i * size.width * 8 / 35, (size.height - height) / 2),
                androidx.compose.ui.geometry.Size(width, height), androidx.compose.ui.geometry.CornerRadius(width / 2))
        }
    }
}

@Composable
internal fun MusicPane(music: AuraMusic) {
    val voice = LocalVoice.current
    fun openSearch() {
        music.open(Shelf(ShelfKind.Search))
        voice?.input(VoiceInput.Music, automatic = true)
    }
    val page = music.shelf
    val library = page?.kind in librarySections
    BackHandler(page != null) { music.back() }
    val linked by Spotify.connected.collectAsState()
    val source = music.hub.current.collectAsState().value
    val spotify = source == null || source.packageName == SPOTIFY
    val state = source?.state?.collectAsState()?.value
    val episode = state?.info?.episode(music.track)
    val access by music.hub.sessionAccess.collectAsState()
    val device by Spotify.device.collectAsState()
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.radialGradient(
        if (library) listOf(Color(0xFF233239), Color(0xFF101416)) else listOf(Color(0xFF28414B), Color(0xFF111618)),
        center = androidx.compose.ui.geometry.Offset.Zero,
        radius = with(androidx.compose.ui.platform.LocalDensity.current) { 490.dp.toPx() }))) {
        val wide = maxWidth >= 525.dp
        val compact = maxWidth < 290.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (compact) 8.dp else if (library && wide) 30.dp else 18.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (page == null || !linked) {
                    if (spotify) Mark(music.track)
                    if (!spotify || (wide && state?.info != null)) Label("Now playing", color = cream)
                    Spacer(Modifier.weight(1f))
                    if (!linked) {
                        if (spotify) Label("Music", small = true)
                    } else if (!compact) Row(Modifier.height(48.dp).carClickable(rounded) { music.open(Shelf(ShelfKind.Liked)) }
                        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LibraryMusic, null, tint = Color.White)
                        Label("Library", Modifier.padding(start = 6.dp))
                    } else MediaAction(Icons.Rounded.LibraryMusic, "Library") { music.open(Shelf(ShelfKind.Liked)) }
                    if (linked) {
                        if (spotify && episode == null) {
                            val liked = music.liked
                            MediaAction(if (liked == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                if (liked == true) "Remove from Liked Songs" else "Like song", liked != null && !music.sending, liked == true) { music.like() }
                        }
                        MediaAction(Icons.Rounded.Search, "Search Spotify", click = ::openSearch)
                    }
                } else {
                    MediaAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { music.back() }
                    if (library) {
                        Text("Library", Modifier.weight(1f).padding(start = 4.dp), fontSize = if (wide) 28.sp else 23.sp,
                            fontWeight = FontWeight.Medium, color = Color.White)
                        MediaAction(Icons.Rounded.Search, "Search Spotify", click = ::openSearch)
                    } else if (page.kind == ShelfKind.Search) {
                        VoiceSearch(VoiceInput.Music, "Search Spotify", page.query) { music.open(Shelf(ShelfKind.Search)) }
                    } else {
                        Label(page.title, Modifier.weight(1f))
                        if (page.kind == ShelfKind.Artist) Pin(music, page.parent!!)
                    }
                    Mark(page.parent)
                }
            }
            if (page != null && linked && library) LibraryTabs(music, page.kind)
            if (page == null && linked) {
                ResumeEpisodes(music, episode?.id?.takeIf { state.info.playing })
            }
            if (spotify || page != null || linked) music.error?.let { message ->
                Text(message, Modifier.fillMaxWidth().padding(8.dp), color = cream, fontSize = 14.sp)
            }
            if (page != null && linked) {
                Browser(music, page, covers = wide && library && page.kind != ShelfKind.Pins, openSearch = ::openSearch)
            } else if (page != null || source == null || state?.info == null) {
                val prompt = when {
                    !linked -> "Start a podcast on your phone and allow notification access, or connect Spotify in Aura."
                    !access -> "Allow notification access in Aura on your phone."
                    device == null -> "Select this phone in Aura’s Spotify settings."
                    else -> "Choose a song from your library or search for music and podcasts."
                }
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.GraphicEq, null, Modifier.size(48.dp), tint = cream)
                    Spacer(Modifier.height(12.dp))
                    Text(if (linked) "Play music" else "Music and podcasts", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = Color.White)
                    Text(prompt, Modifier.padding(top = 6.dp).widthIn(max = 300.dp), textAlign = TextAlign.Center,
                        color = secondary, fontSize = 16.sp)
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    val split = wide && spotify && episode == null
                    SessionPlayer(music, source, state, if (split) Modifier.widthIn(min = 190.dp).fillMaxWidth(.37f) else Modifier.weight(1f))
                    if (split) {
                        Spacer(Modifier.width(1.dp).fillMaxHeight().background(soft))
                        MusicQueue(music, source, state, linked && device != null && access)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResumeEpisodes(music: AuraMusic, playingId: String?) {
    val saved by Spotify.episodes.collectAsState()
    val episodes = saved.filterNot { it.episode.id == playingId }
    if (episodes.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val width = if (episodes.size == 1) maxWidth else minOf(maxWidth * .9f, 350.dp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(episodes, key = { _, item -> item.episode.id }) { _, item ->
                Row(Modifier.width(width).clip(rounded).background(soft)
                    .carClickable(rounded, enabled = !music.sending) { music.resume(item.episode.id) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = cream)
                    Column(Modifier.weight(1f)) {
                        Label(item.episode.name)
                        val show = item.episode.subtitle
                        Label("Resume at ${formatTime(item.positionMs)}" + if (show.isBlank()) "" else " · $show",
                            small = true, color = cream)
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicQueue(music: AuraMusic, source: PlaybackSource, state: SourceState, canStart: Boolean) {
    val songs = remember(state.queue, music.track, music.queue, state.canSkipTo) {
        queueSongs(state.queue, music.track, music.queue, state.canSkipTo)
    }
    Column(Modifier.fillMaxSize().padding(start = 14.dp)) {
        Label("Your queue", Modifier.padding(start = 10.dp, bottom = 8.dp), color = cream)
        if (songs.isEmpty()) Label("No queue shared by Spotify", Modifier.padding(10.dp), small = true)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(songs) { index, song ->
                val entry = song.entry
                val available = song.canPlay(state.canSkipTo, canStart)
                Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).clip(rounded)
                    .background(if (song.current) cream.copy(alpha = .13f) else Color.White.copy(alpha = .04f))
                    .carClickable(rounded, enabled = available && !music.sending) { music.playQueued(source, index, song) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Cover(music, song.track, Modifier.size(60.dp), state.info?.art.takeIf { song.current }, entry = entry)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Label(entry?.title ?: song.track!!.name, color = if (song.current) cream else Color.White)
                        Label(entry?.subtitle ?: song.track!!.subtitle, small = true)
                    }
                    when {
                        song.current -> Box(Modifier.semantics { contentDescription = "Current song" }) { PlaybackBars(state.showPause) }
                        available -> Icon(Icons.Rounded.PlayArrow, null, tint = secondary)
                        else -> Icon(Icons.Rounded.Block, "Unavailable", tint = secondary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SessionPlayer(music: AuraMusic, source: PlaybackSource, state: SourceState, modifier: Modifier) {
    val info = state.info ?: return
    val track = if (source.packageName == SPOTIFY) music.track else null
    val cover = if (source.packageName == SPOTIFY) Modifier.sizeIn(maxWidth = 192.dp, maxHeight = 192.dp) else Modifier
    Column(modifier.fillMaxHeight().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Box(Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Cover(music, track, cover.aspectRatio(1f), info.art, true)
        }
        Label(info.title)
        val artist = track?.artist
        val artistTarget = if (artist == null) Modifier else Modifier.carClickable(rounded) { music.choose(artist) }
        Label(info.artist.ifBlank { info.album }, artistTarget.padding(horizontal = 12.dp, vertical = 8.dp), small = true)
        Progress(music, source, state, info)
        SessionTransport(music, source, state)
    }
}

@Composable
private fun Progress(music: AuraMusic, source: PlaybackSource, state: SourceState, info: PlaybackInfo, homeUnit: Dp? = null) {
    var now by remember(info) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(info) {
        while (info.playing) { delay(1000); now = SystemClock.elapsedRealtime() }
    }
    val progress = info.progressAt(now)
    val elapsed = info.positionAt(now)
    fun seek(fraction: Float) {
        if (source === music.hub.current.value && source.state.value.canSeek)
            source.seekTo((fraction.coerceIn(0f, 1f) * info.durationMs).toLong())
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (homeUnit == null) Label(formatTime(elapsed), small = true)
        val seek = if (state.canSeek && info.durationMs > 0) Modifier
            .semantics { contentDescription = "Seek" }
            .carAdjustable(rounded) { seek(progress + it * 10000f / info.durationMs) }
            .pointerInput(source, info.durationMs) { detectTapGestures { seek(it.x / size.width) } } else Modifier
        if (homeUnit != null) {
            Canvas(Modifier.weight(1f).padding(top = homeUnit * 17)
                .height((homeUnit * 46).coerceAtLeast(48.dp)).then(seek)) {
                val stroke = (homeUnit * 3).toPx()
                val start = center.copy(x = 0f)
                val knob = center.copy(x = size.width * progress)
                drawLine(Color.White.copy(.2f), start, center.copy(x = size.width), stroke)
                drawLine(cream, start, knob, stroke)
                drawCircle(cream, (homeUnit * 4).toPx(), knob)
            }
        } else Box(Modifier.weight(1f).padding(horizontal = 9.dp).height(36.dp).then(seek), contentAlignment = Alignment.CenterStart) {
            Spacer(Modifier.fillMaxWidth().height(4.dp).background(soft, rounded))
            Spacer(Modifier.fillMaxWidth(progress).height(4.dp).background(cream, rounded))
        }
        if (homeUnit == null) Label(formatTime(info.durationMs), small = true)
    }
}

@Composable
private fun Pin(music: AuraMusic, artist: Record) {
    val pins by Spotify.pins.collectAsState()
    val pinned = artist.id in pins
    MediaAction(Icons.Rounded.PushPin, (if (pinned) "Unpin " else "Pin ") + artist.name, active = pinned) { music.pin(artist) }
}

@Composable
private fun LibraryTabs(music: AuraMusic, current: ShelfKind) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val iconsOnly = maxWidth < 340.dp
        val full = maxWidth >= 510.dp
        val icons = maxWidth >= 650.dp || iconsOnly
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(soft))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (section in librarySections) {
                val active = current == section
                val tint = if (active) cream else secondary
                val icon = when (section) {
                    ShelfKind.Liked -> Icons.Rounded.Favorite
                    ShelfKind.Recent -> Icons.Rounded.History
                    ShelfKind.Playlists -> Icons.AutoMirrored.Rounded.QueueMusic
                    else -> Icons.Rounded.PushPin
                }
                val title = if (full) section.title else when (section) {
                    ShelfKind.Liked -> "Liked"
                    ShelfKind.Recent -> "Recent"
                    ShelfKind.Playlists -> "Playlists"
                    else -> "Artists"
                }
                Column(Modifier.height(56.dp).widthIn(min = 50.dp).semantics {
                    selected = active
                    role = Role.Tab
                    if (!full) contentDescription = section.title
                }.carClickable(rounded) { if (!active) music.open(Shelf(section)) },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.weight(1f).padding(horizontal = if (icons) 10.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (icons) Icon(icon, null, Modifier.size(21.dp), tint = tint)
                        if (!iconsOnly) Text(title, color = tint, fontSize = if (full) 18.sp else 16.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
                    }
                    Spacer(Modifier.width(36.dp).height(3.dp).background(if (active) cream else Color.Transparent, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun Browser(music: AuraMusic, page: Shelf, covers: Boolean, openSearch: () -> Unit) {
    if (page.kind in librarySections && music.items.isEmpty() && music.error == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (music.loading) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(32.dp), color = cream, strokeWidth = 2.dp)
            } else {
                val message = when (page.kind) {
                    ShelfKind.Liked -> "Tap the heart on a song to save it here."
                    ShelfKind.Pins -> "Open an artist from Now Playing to pin them here."
                    ShelfKind.Playlists -> "Playlists you save in Spotify will appear here."
                    else -> "Songs you play on Spotify will appear here."
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(message, Modifier.widthIn(max = 340.dp), fontSize = 18.sp, textAlign = TextAlign.Center, color = secondary)
                    Row(Modifier.clip(CircleShape).background(cream).carClickable(CircleShape, onClick = openSearch)
                        .padding(horizontal = 22.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Search, null, tint = Color.Black)
                        Text("Search Spotify", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Color.Black)
                    }
                }
            }
        }
        return
    }
    key(page.kind, page.parent?.id) {
        LazyVerticalGrid(columns = if (covers) GridCells.Adaptive(164.dp) else GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = if (covers) 16.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalArrangement = Arrangement.spacedBy(if (covers) 14.dp else 4.dp)) {
            items(music.items) { item ->
                val current = music.track?.uri == item.uri
                val target = Modifier.fillMaxWidth().clip(rounded)
                    .carClickable(rounded, enabled = item.playable) { music.choose(item) }
                if (covers) {
                    Column(target.padding(3.dp)) {
                        Cover(music, item, Modifier.fillMaxWidth().aspectRatio(1f), large = true)
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(item.name, Modifier.weight(1f), fontSize = 18.sp, lineHeight = 22.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                                color = if (current) cream else Color.White)
                            if (current) Icon(Icons.Rounded.GraphicEq, "Current song", Modifier.size(19.dp), tint = cream)
                        }
                        if (item.type != "playlist" || !item.playable) {
                            Text(if (item.playable) item.subtitle else "Unavailable", Modifier.padding(top = 2.dp),
                                color = secondary, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Row(target.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Cover(music, item, Modifier.size(60.dp))
                        Column(Modifier.weight(1f)) {
                            Label(item.name, color = if (current) cream else Color.White)
                            Label(if (item.playable) item.subtitle else "Unavailable", small = true)
                        }
                        if (item.type == "artist") Pin(music, item)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val message = when {
                    music.loading || music.sending -> "Loading…"
                    music.error != null -> "Retry"
                    music.more != null -> "Load more"
                    music.items.isNotEmpty() -> null
                    page.kind == ShelfKind.Search && page.query.isBlank() -> "Search for songs, podcasts, albums or playlists"
                    page.kind == ShelfKind.Search -> "No results"
                    else -> "Nothing here yet"
                }
                if (message != null) {
                    val action = !music.loading && (music.error != null || music.more != null)
                    Text(message, Modifier.fillMaxWidth().carClickable(rounded, enabled = action) { music.load(music.more ?: 0) }
                        .padding(14.dp), fontSize = 16.sp, color = if (action) cream else secondary)
                }
            }
        }
    }
}

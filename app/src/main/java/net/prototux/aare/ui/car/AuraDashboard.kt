package net.prototux.aare.ui.car

import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import net.prototux.aare.host.AuraVoice
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.prototux.aare.R
import net.prototux.aare.media.youtube.VideoPage
import net.prototux.aare.media.youtube.YOUTUBE_PACKAGE
import net.prototux.aare.Settings
import net.prototux.aare.ui.rememberPhotoPicker
import net.prototux.aare.ui.theme.CarTheme
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.rounded.Wifi

// Aura projection shell, 2026-12-16. Eligibility and system overlays belong to CarShell.
private val gold = Color(0xFFEFD5AA)
private val move = CubicBezierEasing(.24f, .69f, .2f, 1f)
private val ink = Color(0xFF090C0F)
private val panel = Color(0xFF14191E)
private val tile = RoundedCornerShape(18.dp)
internal typealias NavigationPane = @Composable (onTap: (() -> Unit)?) -> Unit

private data class ReturnTo(val page: Page, val pair: AuraWorkspace)

private enum class Page {
    Home, Focus, Apps, Background, Gallery, Album, Layout;
    val menu get() = this == Background || this == Gallery || this == Album || this == Layout
}

private val AuraApp.icon: Int get() = when (this) {
    AuraApp.Navigation -> R.drawable.aura_navigation
    AuraApp.Music -> R.drawable.aura_audio_lines
    AuraApp.Messages -> R.drawable.aura_message_circle_more
    AuraApp.Phone -> R.drawable.aura_phone
    AuraApp.YouTube -> R.drawable.aura_youtube
}

internal val LocalVoice = staticCompositionLocalOf<AuraVoice?> { null }

@Composable
internal fun AuraDashboard(state: CarUiState, actions: CarActions?) = CarTheme(night = true) {
    CompositionLocalProvider(LocalVoice provides state.voice) { DashboardContent(state, actions) }
}

@Composable
private fun DashboardContent(state: CarUiState, actions: CarActions?) {
    val context = LocalContext.current
    val settings = remember(context) { Settings(context) }
    val navigation = rememberNavigationPane(settings, preview = actions == null)
    val entry = remember { FocusRequester() }
    var pair by remember { mutableStateOf(AuraWorkspace.restore(settings.auraWorkspace)) }
    var page by remember { mutableStateOf(Page.Home) }
    var beforeMenu by remember { mutableStateOf(Page.Home) }
    var revealed by remember { mutableStateOf(false) }
    val photos = rememberDashboardPhotos(settings)
    val wallpaper = dashboardPhoto(photos.images)
    val expanded = page == Page.Apps && pair.expanded
    val video = state.youtube
    val watching = video?.page != null
    DisposableEffect(video) { onDispose { video?.interrupt() } }
    val phoneApp = video?.page == VideoPage.PhoneApp
    var webPlaying by remember(video?.page) { mutableStateOf<Boolean?>(null) }
    var phoneReady by remember(video?.page) { mutableStateOf(false) }
    val playing = if (phoneApp) {
        phoneReady && state.nowPlaying?.playback?.let { it.packageName == YOUTUBE_PACKAGE && it.playing } == true
    } else webPlaying
    var lastTouch by remember(video?.page) { mutableStateOf<Long?>(0L) }
    var videoHidden by remember(video?.page) { mutableStateOf(false) }
    val accessibility = LocalAccessibilityManager.current
    val keyInput = CarFocusVisibility.keyInput
    LaunchedEffect(playing, keyInput) {
        if (playing != true || keyInput) videoHidden = false
    }
    LaunchedEffect(playing, keyInput, lastTouch) {
        if (playing == true && !keyInput && lastTouch != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(3000L, containsControls = true) ?: 3000L)
            videoHidden = true
        }
    }
    val inCall = state.call != null
    val pending = actions?.let { timedNotice(state, it, inDock = true) }
    val arriving = pending?.message?.let { state.inbox?.notificationThread(it.packageName, it.key) }
    val notice = pending?.takeIf { !inCall && (it.message == null || arriving != null) }
    LaunchedEffect(inCall, pending) {
        if (inCall && pending?.message != null) actions.dismissNotice(pending)
    }
    val talking = state.voice?.active == true
    val hideDock = if (watching) videoHidden else expanded && !revealed
    var previous by remember { mutableStateOf<ReturnTo?>(null) }

    fun restore() {
        val target = previous ?: return
        previous = null
        pair = target.pair
        page = target.page
        revealed = false
    }
    fun openCall() {
        video?.close()
        if (previous == null) previous = ReturnTo(page, pair)
        pair = pair.select(AuraApp.Phone).copy(large = AuraApp.Phone)
        page = Page.Apps
        revealed = false
    }
    LaunchedEffect(inCall, notice?.key) {
        if (inCall || notice != null) {
            if (page == Page.Focus) page = Page.Home
            if (inCall && page.menu) page = beforeMenu
        }
    }
    LaunchedEffect(inCall) {
        if (!inCall) restore()
    }
    LaunchedEffect(watching) { revealed = false }
    LaunchedEffect(page, watching) { entry.requestFocus() }
    fun show(next: Page) {
        video?.close()
        if (previous != null) restore()
        if (next == Page.Background && !page.menu) beforeMenu = page
        page = next
        revealed = false
    }
    fun change(next: AuraWorkspace) {
        if (pair != next) {
            pair = next
            if (previous == null) settings.auraWorkspace = next.encode()
        }
        revealed = false
    }
    fun openApp(app: AuraApp, focus: Boolean = false) {
        restore()
        val next = pair.select(app)
        change(if (focus) next.copy(large = app) else next)
        show(Page.Apps)
    }
    LaunchedEffect(state.openApp) {
        val name = state.openApp ?: return@LaunchedEffect
        state.openApp = null
        if (!inCall) {
            if (watching) video?.close()
            if (name == "Home") show(Page.Home)
            else openApp(AuraApp.valueOf(name), focus = true)
        }
    }
    fun openMessage(thread: InboxThread) {
        val inbox = state.inbox ?: return
        if (inbox.threads.none { it === thread }) return
        if (notice != null && thread === arriving) actions.dismissNotice(notice)
        inbox.open(thread.id)
        openApp(AuraApp.Messages, focus = true)
    }
    fun back() {
        when {
            previous != null -> restore()
            page == Page.Album -> show(Page.Gallery)
            page == Page.Gallery || page == Page.Layout -> show(Page.Background)
            page == Page.Background -> show(beforeMenu)
            expanded -> change(pair.copy(expanded = false))
            else -> show(Page.Home)
        }
    }
    val pickPhoto = if (actions == null) rememberPhotoPicker(settings) { show(beforeMenu) } else null
    BackHandler(enabled = page != Page.Home) { back() }
    LaunchedEffect(page, pair) {
        Log.d("Aura", "page=$page left=${pair.left} right=${pair.right} large=${pair.large} expanded=$expanded")
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(ink)
            .pointerInput(watching) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    Log.d("Aura", "touch dispatchMs=${SystemClock.uptimeMillis() - down.uptimeMillis}")
                    if (watching) {
                        // Leave taps and scrubbing to the WebView. Resize only after the gesture ends.
                        lastTouch = null
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                        lastTouch = down.uptimeMillis
                    }
                }
            }
            .onPreviewKeyEvent {
                val key = it.nativeKeyEvent
                if (key.action == KeyEvent.ACTION_DOWN) {
                    Log.d("Aura", "key dispatchMs=${SystemClock.uptimeMillis() - key.eventTime}")
                }
                false
            }.focusRequester(entry).focusGroup(),
    ) {
        val dockHeight = minOf(maxWidth * (116f / 1920), maxHeight * (116f / 768)).coerceAtLeast(58.dp)
        val dockVisible = talking || inCall || notice != null || (!hideDock && page != Page.Focus)
        val fraction by animateFloatAsState(if (dockVisible) 1f else 0f, tween(520, easing = move), label = "Dock")
        val inset = dockHeight * fraction
        if (page != Page.Apps) {
            Image(wallpaper?.painter ?: painterResource(R.drawable.aura_silk), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (!page.menu && photos.images.isEmpty()) SilkWallpaper()
            Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(
                .33f to Color.Transparent, 1f to Color(0xC907080B))))
        }
        if (page.menu) {
            Box(Modifier.fillMaxSize().background(Color(0x99050810)).padding(vertical = 16.dp),
                contentAlignment = Alignment.Center) {
                if (page == Page.Layout) LayoutMenu(pair, ::change, ::back)
                else PhotoMenu(photos, wallpaper?.uri, page == Page.Gallery, page == Page.Album,
                    pickPhoto = pickPhoto, layout = { show(Page.Layout) }, openGallery = { show(Page.Gallery) },
                    editAlbum = { show(Page.Album) }, close = ::back,
                    save = {
                        settings.dashboardAlbum = it
                        show(Page.Background)
                    },
                    select = {
                        settings.chooseDashboardPhoto(it)
                        show(beforeMenu)
                    })
            }
        } else {
            val home = page != Page.Apps
            val handleInset = if (expanded) 20.dp * (1f - fraction) else 0.dp
            if (watching) key(video.page) {
                if (phoneApp) PhoneYouTube(video, inset, fraction, onReady = { phoneReady = it }) {
                    videoHidden = !videoHidden
                } else FullVideo(video, inset, fraction, onPlaying = { webPlaying = it }) {
                    if (playing != null) videoHidden = !videoHidden
                }
            } else Box(Modifier.fillMaxSize().padding(bottom = inset + handleInset)
                .pointerInput(home) {
                    var distance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { distance = 0f },
                        onDragEnd = {
                            if (home && distance < -64.dp.toPx()) show(Page.Apps)
                            if (!home && distance > 64.dp.toPx()) show(Page.Home)
                        },
                    ) { _, dx -> distance += dx }
                }
            ) {
                AnimatedContent(home, transitionSpec = {
                    val direction = if (targetState) -1 else 1
                    slideInHorizontally(tween(520, easing = move)) { direction * it } togetherWith
                        slideOutHorizontally(tween(520, easing = move)) { -direction * it }
                }, label = "Workspace") { onHome ->
                    if (onHome) {
                        AuraHome(state, page == Page.Focus,
                            { if (!inCall) show(if (page == Page.Focus) Page.Home else Page.Focus) },
                            { if (!inCall) show(Page.Background) }, settings.dndWhileDriving,
                            arriving.takeIf { notice != null }, ::openMessage) {
                            state.music?.player()
                            openApp(AuraApp.Music)
                        }
                    } else {
                        Panes(pair, navigation, state, actions, ::change)
                    }
                }
            }
            if (fraction > 0f) {
                AuraDock(
                    if (home) null else pair, state, actions, notice, arriving, ::openMessage,
                    ::openCall, { show(Page.Home) }, {
                        openApp(it)
                        if (it == AuraApp.YouTube && !phoneApp) video?.openPhoneApp()
                    },
                    Modifier.align(Alignment.BottomCenter).offset(y = dockHeight - inset)
                        .height(dockHeight).fillMaxWidth()
                        .dockSwipe(!watching && expanded && revealed, up = false) { revealed = false },
                )
            }
            if (hideDock && !watching && !dockVisible) {
                Box(
                    Modifier.align(Alignment.BottomCenter).size(160.dp, 48.dp)
                        .semantics { contentDescription = "Show dock" }
                        .dockSwipe(true, up = true) { revealed = true }
                        .carClickable(tile) { revealed = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.padding(top = 20.dp).size(62.dp, 4.dp).background(Color.White, tile))
                }
            }
        }
    }
}

private fun Modifier.dockSwipe(enabled: Boolean, up: Boolean, action: () -> Unit): Modifier {
    if (!enabled) return this
    return pointerInput(up) {
        var distance = 0f
        detectVerticalDragGestures(
            onDragStart = { distance = 0f },
            onDragEnd = { if ((if (up) -distance else distance) > 20.dp.toPx()) action() },
        ) { _, dy -> distance += dy }
    }
}

@Composable
private fun AuraHome(state: CarUiState, focused: Boolean,
                     toggle: () -> Unit, background: () -> Unit, dnd: Boolean,
                     arriving: InboxThread?, message: (InboxThread) -> Unit, player: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()
        .semantics { contentDescription = if (focused) "Show dashboard" else "Focus wallpaper" }
        .carClickable(tile, onLongClick = background, onLongClickLabel = "Dashboard background", onClick = toggle)) {
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to Color(0x91040812), .43f to Color.Transparent, .51f to Color.Transparent, 1f to Color(0xA6080911))))
        val unit = minOf(maxWidth / 1920, maxHeight / 652)
        val margin = maxWidth * (107f / 1920)
        val stacked = maxWidth < 650.dp
        val shift by animateFloatAsState(if (focused) 1f else 0f, tween(520, if (focused) 120 else 0, move), label = "Clock")
        val top = (maxHeight - unit * 652) / 2 + unit * (93 + shift * 232)
        val leftWidth = if (stacked) maxWidth - margin * 2 else maxWidth * .46f
        Column(Modifier.padding(start = margin - unit * 23, top = top).width(leftWidth + unit * 23).verticalScroll(rememberScrollState())) {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(60_000 - now % 60_000)
                }
            }
            val clock24 = DateFormat.is24HourFormat(LocalContext.current)
            val size = (unit.value * 172).sp
            Row(Modifier.padding(start = unit * 23).offset(y = -unit * 7).height(unit * 172), verticalAlignment = Alignment.CenterVertically) {
                Text(DateFormat.format(if (clock24) "HH:mm" else "h:mm", now).toString(), fontSize = size, lineHeight = size,
                    letterSpacing = (-4 * unit.value).sp, fontWeight = FontWeight.ExtraLight, color = Color.White, maxLines = 1)
                if (!clock24) Text(DateFormat.format("a", now).toString(), Modifier.align(Alignment.Bottom).padding(start = unit * 13, bottom = unit * 7),
                    color = Color.White, fontSize = (30 * unit.value).coerceAtLeast(13f).sp)
            }
            Text(DateFormat.format("EEEE, MMMM d", now).toString(), Modifier.padding(start = unit * 23, top = unit * 16), color = Color.White,
                fontSize = (34 * unit.value).coerceAtLeast(15f).sp, maxLines = 1)
            if (state.weatherInBar) state.weather?.let { weather ->
                Row(Modifier.padding(start = unit * 23, top = unit * 32), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(unit * 17)) {
                    if (weather.day && weather.code in 1..2)
                        Icon(painterResource(R.drawable.aura_cloud_sun), null, Modifier.size(unit * 55), tint = gold)
                    else Icon(weatherIcon(weather), null, Modifier.size(unit * 55), tint = gold)
                    Text("${weather.temperature}${weather.unit}", color = Color.White, fontSize = (38 * unit.value).sp)
                    weather.city?.let {
                        Spacer(Modifier.padding(horizontal = unit * 13).size(1.dp, unit * 36).background(Color(0x75FFFFFF)))
                        Text(it, color = Color.White, fontSize = (28 * unit.value).coerceAtLeast(14f).sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            val threads = state.inbox?.homeIcons(dnd).orEmpty()
            AnimatedVisibility(!focused && threads.isNotEmpty(),
                enter = fadeIn(tween(300)) + slideInVertically(tween(520, easing = move)) { it / 5 },
                exit = fadeOut(tween(300)) + slideOutVertically(tween(520, easing = move)) { it / 5 }) {
                Row(Modifier.padding(top = unit * 40).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(unit * 7)) {
                    for (thread in threads) key(thread.app) {
                        val target = arriving?.takeIf { it.app == thread.app } ?: thread
                        Box(Modifier.size((unit * 88).coerceAtLeast(48.dp))
                            .carClickable(CircleShape) { message(target) }, contentAlignment = Alignment.Center) {
                            SignalIcon(thread.app, unit, target === arriving,
                                "${thread.app.label} from ${target.title}")
                        }
                    }
                }
            }
            if (stacked) state.music?.let {
                Box(Modifier.padding(top = unit * 34)) { MusicHome(it, focused, Modifier.fillMaxWidth(), player) }
            }
        }
        if (!stacked) state.music?.let { music ->
            val width = (unit * 522).coerceIn(262.dp, maxWidth * .415f)
            MusicHome(music, focused, Modifier.align(Alignment.CenterEnd)
                .padding(end = maxWidth * (110f / 1920)).width(width), player)
        }
    }
}

@Composable
private fun Panes(pair: AuraWorkspace, navigation: NavigationPane, state: CarUiState, actions: CarActions?,
                  change: (AuraWorkspace) -> Unit) {
    val music = state.music
    val video = state.youtube
    val inbox = state.inbox
    val largeFraction = if (pair.expanded) .9f else 2f / 3f
    val leftFraction by animateFloatAsState(
        if (pair.large == pair.left) largeFraction else 1f - largeFraction, tween(520, easing = move), label = "Split",
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Scale the prototype's 1920-wide grid independently of the divider's touch area.
        val unit = maxWidth / 1920
        val edge = unit * 20
        val gap = unit * 24
        val space = maxWidth - edge * 2 - gap
        val shape = RoundedCornerShape(unit * 28)
        Row(Modifier.fillMaxSize().padding(horizontal = edge, vertical = unit * 17)) {
            @Composable fun Pane(app: AuraApp, weight: Float) {
                val strip = pair.expanded && app == pair.small
                val onTap = pair.tapPane(app)?.let { next -> { change(next) } }
                val label = when {
                    strip -> "Restore split with ${app.name}"
                    app == pair.small -> "Enlarge ${app.name}"
                    onTap == null -> app.name
                    else -> "Expand ${app.name}"
                }
                Box(Modifier.weight(weight).fillMaxHeight().clip(shape)
                    .semantics { contentDescription = label }
                    .carClickable(shape, onClick = onTap)) {
                    AnimatedContent(app, transitionSpec = {
                        (fadeIn(tween(290, 35)) + slideInVertically(tween(290, 35)) { it / 30 }) togetherWith
                            (fadeOut(tween(260)) + slideOutVertically(tween(260)) { -it / 38 })
                    }, label = "App") { destination ->
                        // The same map viewport cannot be hosted by both sides during a swap.
                        when {
                            strip || destination != app -> AppPlaceholder(destination, strip)
                            app == AuraApp.Navigation -> navigation(onTap)
                            app == AuraApp.Music && music != null -> MusicPane(music)
                            app == AuraApp.Messages && inbox != null -> ConversationPane(inbox)
                            app == AuraApp.Phone -> PhonePane(state, actions)
                            app == AuraApp.YouTube -> YouTubePane(video, music, state.call != null)
                            else -> AppPlaceholder(destination, strip)
                        }
                    }
                }
            }
            Pane(pair.left, leftFraction)
            Spacer(Modifier.width(gap))
            Pane(pair.right, 1f - leftFraction)
        }
        val hitWidth = (unit * 58).coerceAtLeast(48.dp)
        Box(Modifier.align(Alignment.CenterStart)
            .offset(x = edge + space * leftFraction + (gap - hitWidth) / 2)
            .size(hitWidth, unit * 260).semantics { contentDescription = "Swap sides" }
            .carClickable(tile) { change(pair.swap()) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(unit * 5, unit * 90).background(Color(0xFF8D9091), tile))
        }
    }
}

@Composable
private fun AppPlaceholder(app: AuraApp, strip: Boolean) {
    val tint = when (app) {
        AuraApp.Navigation -> Color(0xFF153D42)
        AuraApp.Music -> Color(0xFF27354C)
        AuraApp.Messages -> Color(0xFF323348)
        AuraApp.Phone -> Color(0xFF231F1A)
        AuraApp.YouTube -> Color(0xFF442832)
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint, panel))),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(painterResource(app.icon), null, Modifier.size(if (strip) 30.dp else 52.dp), tint = gold)
        if (!strip) {
            Spacer(Modifier.height(14.dp))
            Text(app.name, style = MaterialTheme.typography.titleLarge, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DockShortcut(icon: Int, label: String, width: Dp, active: Boolean,
                         secondary: Boolean = false, click: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val bright = active || hovered || (focused && CarFocusVisibility.keyInput)
    val glow by animateFloatAsState(if (bright) 1f else if (secondary) .48f else 0f, tween(240), label = "Glow")
    val color by animateColorAsState(when {
        bright -> gold
        secondary -> Color(0xFFEBDBC4)
        else -> Color(0xFFE1E1DF)
    }, tween(180), label = "Dock icon")
    Box(Modifier.width(width).fillMaxHeight().semantics { contentDescription = label }
        .onFocusChanged { focused = it.isFocused }.hoverable(interaction)
        .drawWithCache {
            val top = Offset(size.width / 2, 0f)
            val light = Brush.radialGradient(listOf(Color(0x28C89347), Color(0x00C89347)), top, size.width * .55f)
            onDrawBehind {
                if (glow > 0f) scale(1f, 2f * size.height / size.width, top) {
                    drawRect(light, alpha = glow)
                }
            }
        }
        .carClickable(tile, onClick = click), contentAlignment = Alignment.Center) {
        if (active || secondary) {
            Box(Modifier.align(Alignment.TopCenter).width(width * if (active) .375f else .236f)
                .height((width / 48).coerceAtLeast(2.dp)).background(gold.copy(alpha = if (active) 1f else .55f)))
        }
        Icon(painterResource(icon), null, Modifier.size((width * .3f).coerceIn(26.dp, 42.dp)), tint = color)
    }
}

@Composable
private fun AuraDock(pair: AuraWorkspace?, state: CarUiState, actions: CarActions?, notice: CarNotice?, thread: InboxThread?,
                     message: (InboxThread) -> Unit, phone: () -> Unit, home: () -> Unit,
                     open: (AuraApp) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.background(Color(0xF70A0C0F))) {
        val unit = maxWidth / 1920
        val item = (unit * 134).coerceAtLeast(48.dp)
        val homeWidth = (unit * 126).coerceAtLeast(48.dp)
        val start = unit * 32
        val phoneVisible = pair?.let { it.large == AuraApp.Phone || (!it.expanded && it.small == AuraApp.Phone) } == true
        val event = notice != null || !phoneVisible && state.call != null
        val slot = (unit * 432).coerceAtLeast(244.dp)
        val shortcuts = item * AuraApp.entries.size
        val eventLeft = start + homeWidth * 2 + unit * 16
        val center = (maxWidth - shortcuts) / 2
        val shortcutLeft = if (event) maxOf(center, eventLeft + slot).coerceAtMost(maxWidth - item) else maxOf(center, eventLeft)
        val remaining = maxWidth - shortcutLeft - shortcuts
        val eventWidth = (shortcutLeft - eventLeft).coerceIn(0.dp, slot)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1CFFEBC9)))
        Box(Modifier.padding(start = start)) {
            DockShortcut(R.drawable.aura_house, "Home", homeWidth, pair == null, click = home)
        }
        val voice = state.voice
        val active = voice?.active == true
        Box(Modifier.padding(start = start + homeWidth)) {
            DockShortcut(R.drawable.aura_chatgpt, if (active) "End ChatGPT" else "Start ChatGPT",
                homeWidth, active) { voice?.toggle() }
        }
        if (event) Box(Modifier.padding(start = eventLeft).width(eventWidth).fillMaxHeight()) {
            DockEvent(state, actions, notice, thread, message, phone)
        }
        if (voice != null && active) {
            VoiceWave(voice, Modifier.padding(start = shortcutLeft).width(shortcuts).fillMaxHeight())
        } else Row(Modifier.padding(start = shortcutLeft).horizontalScroll(rememberScrollState())) {
            for (app in AuraApp.entries) {
                val unread = if (app == AuraApp.Messages) state.inbox?.unread ?: 0 else 0
                val label = if (unread > 0) "Messages, $unread unread" else app.name
                Box {
                    DockShortcut(app.icon, label, item, pair?.large == app, pair?.small == app && !pair.expanded) { open(app) }
                    if (unread > 0) Box(Modifier.align(Alignment.Center).offset(x = item * .15f, y = item * -.14f)
                        .size((unit * 11).coerceAtLeast(6.dp)).background(gold, CircleShape))
                }
            }
        }
        if (remaining >= 72.dp) Row(Modifier.align(Alignment.CenterEnd)
            .widthIn(max = remaining).padding(end = minOf(unit * 72, remaining * .14f)),
            horizontalArrangement = Arrangement.spacedBy(unit * 20), verticalAlignment = Alignment.CenterVertically) {
            if (remaining >= 170.dp) DockStatus(state, unit, remaining)
            Clock((unit.value * 32).coerceAtLeast(18f).sp)
        }
    }
}

@Composable
private fun DockStatus(state: CarUiState, unit: Dp, available: Dp) {
    val parked by remember(state) { state.vehicle.map { it.gear?.value == 101 } }.collectAsState(false)
    val status = rememberPhoneStatus()
    val size = (unit * 26).coerceAtLeast(16.dp)
    val color = Color(0xDDFFFFFF)
    val dim = color.copy(alpha = .27f)
    if (parked && available >= maxOf(300.dp, unit * 391)) {
        Icon(Icons.Outlined.LocalParking, null, Modifier.size(size).border(1.dp, gold, RoundedCornerShape(3.dp)).padding(3.dp), gold)
        Text("Parked", color = gold, fontSize = (unit.value * 24).coerceAtLeast(14f).sp, maxLines = 1)
    }
    if (status != null) {
        SignalBars(status.signal, color, dim, size)
        if (status.wifi) Icon(Icons.Rounded.Wifi, stringResource(R.string.phone_status_wifi), Modifier.size(size), color)
        BatteryGauge(status.battery, status.charging, color, dim, size / 16)
    }
}

@Composable
private fun VoiceWave(voice: AuraVoice, modifier: Modifier) {
    val muted = voice.muted
    val control = modifier.semantics { contentDescription = if (muted) "Unmute ChatGPT" else "Mute ChatGPT" }
        .carClickable(tile) { voice.muted = !muted }
    if (voice.status != "Listening" || muted) {
        Box(control, contentAlignment = Alignment.Center) {
            Text(if (muted) "Muted" else voice.status, color = gold, fontSize = 18.sp, maxLines = 1)
        }
        return
    }
    val history = remember { FloatArray(40) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        history.fill(0f)
        while (true) {
            history.copyInto(history, 1, 0, history.lastIndex)
            history[0] = voice.level
            tick++
            kotlinx.coroutines.delay(40)
        }
    }
    Canvas(control) {
        val step = size.width / (2 * history.size)
        val phase = tick * .18f
        for (i in -history.lastIndex..history.lastIndex) {
            val j = kotlin.math.abs(i)
            val x = center.x + i * step
            val level = history[j] * (1f - j / 40f) * (.85f + .15f * kotlin.math.sin(phase + i))
            val h = step * .2f + center.y * .76f * level
            drawLine(gold, Offset(x, center.y - h), Offset(x, center.y + h),
                step * .48f, StrokeCap.Round)
        }
    }
}

@Composable
private fun LayoutMenu(pair: AuraWorkspace, change: (AuraWorkspace) -> Unit, back: () -> Unit) {
    Column(Modifier.widthIn(max = 980.dp).fillMaxWidth(.85f).background(Color(0xFC12161A), tile)
        .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Preferred app", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Choice(stringResource(R.string.common_back), false, back)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (app in AuraApp.entries) {
                Column(Modifier.weight(1f).background(if (app == pair.preferred) gold else panel, tile)
                    .carClickable(tile) { change(pair.prefer(app)) }.padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val color = if (app == pair.preferred) ink else Color.White
                    Icon(painterResource(app.icon), null, Modifier.size(36.dp), tint = color)
                    Text(app.name, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Keep ${pair.preferred.name} on the", Modifier.align(Alignment.CenterVertically), color = Color.White)
            Choice("Left", !pair.preferredRight) { change(pair.copy(preferredRight = false)) }
            Choice("Right", pair.preferredRight) { change(pair.copy(preferredRight = true)) }
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.background(if (selected) gold else panel, tile).carClickable(tile, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 14.dp), color = if (selected) ink else Color.White, maxLines = 1)
}

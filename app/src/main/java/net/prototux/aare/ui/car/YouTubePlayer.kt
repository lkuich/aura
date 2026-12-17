package net.prototux.aare.ui.car

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ContextThemeWrapper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import net.prototux.aare.launch.AppLauncher
import net.prototux.aare.media.youtube.VideoPage
import net.prototux.aare.media.youtube.YOUTUBE_PACKAGE
import net.prototux.aare.media.youtube.YouTube

// Aura, 2026-12-16. The installed app owns the account, consent screens and media session.
@Composable
internal fun PhoneYouTube(
    video: YouTube, dockHeight: Dp, controlsFraction: Float,
    onReady: (Boolean) -> Unit, onVideoTap: () -> Unit,
) {
    val context = LocalContext.current
    val dpi = (LocalDensity.current.density * 160).toInt()
    val launcher = remember { AppLauncher(context, shizukuOnly = true) }
    var started by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(launcher) {
        val release = launcher::release
        video.release = release
        onDispose {
            if (video.release === release) {
                video.release = null
                release()
            }
        }
    }
    BackHandler { video.close() }
    fun back() {
        if (started != true || !launcher.connected) return video.close()
        val time = SystemClock.uptimeMillis()
        launcher.key(time, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
        launcher.key(time, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)
    }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(bottom = dockHeight)) {
        VideoHeader(controlsFraction, started == false, ::back, video::close)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (started == false) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DemoLabel("Check YouTube and Shizuku on your phone.")
                    DemoButton("Browse public videos", action = video::close)
                }
            } else {
                LaunchedAppSurface(launcher, YOUTUBE_PACKAGE, dpi, Modifier.fillMaxSize(),
                    start = { surface, width, height ->
                        if (video.mayLaunchPhoneApp()) launcher.start(surface, width, height, dpi, YOUTUBE_PACKAGE, false)
                        else -1
                    },
                    onStarted = {
                        started = it
                        onReady(it)
                        if (!it) launcher.release()
                    },
                    onTap = { if (started == true) onVideoTap() })
                if (started == null) DemoLabel("Opening YouTube…")
            }
        }
    }
}

@Composable
private fun VideoHeader(
    controlsFraction: Float, failed: Boolean, back: () -> Unit, close: () -> Unit, refresh: (() -> Unit)? = null,
) {
    if (controlsFraction > 0f) Row(
        Modifier.fillMaxWidth().height(50.dp * controlsFraction).clipToBounds()
            .wrapContentHeight(Alignment.Bottom, unbounded = true)
            .height(50.dp).alpha(controlsFraction).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        MediaAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back", click = back)
        DemoLabel(if (failed) "YouTube unavailable" else "YouTube", Modifier.weight(1f))
        if (refresh != null) MediaAction(Icons.Rounded.Refresh, "Retry", click = refresh)
        MediaAction(Icons.Rounded.Close, "Close video", click = close)
    }
}

// Aura, 2026-12-16. The provider controls playback, ads, captions and availability.
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun FullVideo(
    video: YouTube, dockHeight: Dp, controlsFraction: Float,
    onPlaying: (Boolean?) -> Unit, onVideoTap: () -> Unit,
) {
    val page = (video.page as? VideoPage.Web)?.target ?: return
    val search = page.startsWith("https://")
    val available = remember { Build.VERSION.SDK_INT < 26 || WebView.getCurrentWebViewPackage() != null }
    var web by remember { mutableStateOf<WebView?>(null) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    // The embed is cross-origin. Read its public API, or the HTML video on YouTube's own site.
    LaunchedEffect(web, loading, failed) {
        onPlaying(null)
        val view = web ?: return@LaunchedEffect
        if (loading || failed) return@LaunchedEffect
        val playback = """
            window.auraPlayer?.getPlayerState?.() === 1 ||
                Array.from(document.querySelectorAll("video")).some(v => !v.paused && !v.ended && v.readyState >= 2)
        """.trimIndent()
        while (isActive) {
            view.evaluateJavascript(playback) { result ->
                // Search and consent pages share this view. Only toggle there during playback.
                if (isActive) onPlaying(when {
                    result == "true" -> true
                    search -> null
                    else -> false
                })
            }
            delay(750)
        }
    }
    fun back() {
        val view = web
        if (view?.canGoBack() == true) view.goBack() else video.close()
    }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(bottom = dockHeight)) {
        VideoHeader(controlsFraction, failed, ::back, video::close, if (available) ({ web?.reload() }) else null)
        if (!available) {
            DemoLabel("Enable Android System WebView on the phone to watch videos.", Modifier.align(Alignment.CenterHorizontally))
            return@Column
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = demoGold)
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
            WebView(ContextThemeWrapper(context, android.R.style.Theme_Material_NoActionBar)).apply {
                // Without a hardware layer the projected player can show controls over black frames.
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                // Observe taps without consuming YouTube's clicks, seeks or long presses.
                val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
                    override fun onSingleTapUp(e: MotionEvent): Boolean {
                        onVideoTap()
                        return false
                    }
                })
                @SuppressLint("ClickableViewAccessibility")
                setOnTouchListener { _, event ->
                    taps.onTouchEvent(event)
                    false
                }
                webChromeClient = WebChromeClient()
                web = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setBackgroundColor(android.graphics.Color.BLACK)
                webViewClient = object : WebViewClient() {
                    @Deprecated("Android 6 calls the string overload")
                    override fun shouldOverrideUrlLoading(view: WebView, url: String) = blocked(Uri.parse(url))

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                        request.isForMainFrame && blocked(request.url)

                    private fun blocked(uri: Uri) = uri.scheme != "https" ||
                        uri.host !in setOf("www.youtube.com", "m.youtube.com", "youtube.com", "consent.youtube.com")

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        if (web === view) {
                            video.release = null
                            video.close()
                        }
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                        failed = false
                        loading = true
                    }

                    override fun onPageFinished(view: WebView, url: String?) { loading = false }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) failed = true
                    }
                }
                video.release = {
                    stopLoading()
                    onPause()
                    loadUrl("about:blank")
                }
                if (search) loadUrl(page)
                else loadDataWithBaseURL("https://${context.packageName}/", """
                    <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                    <style>body { margin:0; background:black } iframe { position:fixed; inset:0; width:100%; height:100%; border:0 }</style></head>
                    <body><iframe id="player" title="YouTube"
                        src="https://www.youtube.com/embed/$page?playsinline=1&fs=0&enablejsapi=1&origin=https://${context.packageName}"
                        allow="encrypted-media"></iframe>
                    <script>
                        function onYouTubeIframeAPIReady() { window.auraPlayer = new YT.Player('player'); }
                    </script>
                    <script src="https://www.youtube.com/iframe_api"></script></body></html>
                """.trimIndent(), "text/html", "UTF-8", null)
            }
        }, onRelease = {
            video.release = null
            web = null
            it.destroy()
        })
    }
}

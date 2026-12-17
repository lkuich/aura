package net.prototux.aare.ui

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import net.prototux.aare.BuildConfig
import net.prototux.aare.Settings
import net.prototux.aare.car.CarData
import net.prototux.aare.audio.MicRouter
import net.prototux.aare.host.CarRuntime
import net.prototux.aare.media.MediaHub
import net.prototux.aare.service.ProjectionService
import net.prototux.aare.ui.car.AuraDashboard
import net.prototux.aare.ui.car.CarScreen
import net.prototux.aare.ui.car.NoticeOverlay

internal val ProjectionService.State.canPreviewDashboard: Boolean
    get() = !connected && !projecting && !connectingWireless && pendingTrust == null

// Aura, 2026-12-16. Only the preview sees Park. Never publish simulated readings to the car session.
internal fun previewVehicle(now: Long) = CarData.State(
    drivingStatus = CarData.Timed(0, now),
    gear = CarData.Timed(101, now),
)

/**
 * The car screen on the phone itself, without a car: to try apps, check the layout, or use
 * the phone as a car display. Hosted apps get the phone's microphone.
 */
class CarPreviewActivity : ComponentActivity() {
    private lateinit var runtime: CarRuntime
    private val mic = MicRouter({ null }, {})

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runtime = CarRuntime(this, lifecycleScope, Settings(this), MediaHub(this, lifecycleScope), primary = false)
        val dm = resources.displayMetrics
        runtime.densityDpi = dm.densityDpi
        runtime.screenWidthDp = (dm.widthPixels / dm.density).toInt()
        runtime.screenHeightDp = (dm.heightPixels / dm.density).toInt()
        runtime.microphone = { sink, stopped -> mic.open(sink, stopped) }
        if (BuildConfig.AURA_DASHBOARD) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            previewDashboard()
            return
        }
        runtime.start()
        setContent { runtime.Root(Modifier.fillMaxSize().systemBarsPadding()) }
        // Through the dispatcher: with predictive back (targetSdk 36+ on Android 16) onBackPressed
        // is no longer called. Back walks the car screen back to the dashboard, then leaves.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (runtime.ui.screen == CarScreen.Dashboard) finish() else runtime.back()
            }
        })
    }

    // Aura, 2026-12-16. Use the phone mic and inbox without hosting car apps or publishing car tools.
    private fun previewDashboard() {
        lifecycleScope.launch {
            ProjectionService.state.first { !it.canPreviewDashboard }
            runtime.pausePreview()
            if (!isFinishing) finish()
        }
        setContent {
            Box(Modifier.fillMaxSize().displayCutoutPadding()) {
                AuraDashboard(runtime.ui, actions = null)
                runtime.voice.Overlay(Modifier.align(Alignment.BottomCenter))
                NoticeOverlay(runtime.ui, runtime.actions, Modifier.align(Alignment.TopCenter))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (BuildConfig.AURA_DASHBOARD && !isFinishing) runtime.resumePreview()
    }

    override fun onPause() {
        if (BuildConfig.AURA_DASHBOARD) runtime.pausePreview()
        super.onPause()
    }

    override fun onDestroy() {
        if (::runtime.isInitialized) runtime.stop()
        mic.shutdown()
        super.onDestroy()
    }
}

package net.prototux.aare.host

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Suppress("UNUSED_PARAMETER")
internal class AuraVoice(runtime: CarRuntime) {
    val status = ""
    val active = false
    var muted = false
    val level = 0f
    fun toggle() {}
    fun input(target: net.prototux.aare.ui.car.VoiceInput, automatic: Boolean = false) {}
    fun draftFor(thread: net.prototux.aare.ui.car.InboxThread): String? = null
    fun compose(app: net.prototux.aare.ui.car.ChatApp? = null, thread: net.prototux.aare.ui.car.InboxThread? = null) {}
    var projected = false
    fun press() = false
    fun close() = false
    @Composable fun Overlay(modifier: Modifier) {}
}

package net.prototux.aare.media.spotify

import net.prototux.aare.media.PlaybackSource

// Aura, 2026-12-16. A call and a car focus loss can describe the same interruption.
internal class SpotifyPause {
    private var paused: PlaybackSource? = null
    private var focusLost = false
    private var calling = false

    fun cancelResume() { paused = null }

    fun sourceChanged(source: PlaybackSource?) {
        if (source !== paused) cancelResume()
    }

    fun call(active: Boolean, source: PlaybackSource?, mayResume: Boolean) {
        if (calling == active) return
        calling = active
        if (active) pause(source) else resume(source, mayResume)
    }

    fun loseFocus(source: PlaybackSource?, transient: Boolean): Boolean {
        if (source?.packageName != SPOTIFY || (source.state.value.info?.playing != true && paused == null)) return false
        focusLost = true
        pause(source)
        if (!transient) cancelResume()
        return true
    }

    fun gainFocus(source: PlaybackSource?, mayResume: Boolean) {
        if (!focusLost) return
        focusLost = false
        resume(source, mayResume)
    }

    fun reset() {
        calling = false
        focusLost = false
        cancelResume()
    }

    private fun pause(source: PlaybackSource?) {
        if (source?.packageName != SPOTIFY || paused != null || source.state.value.info?.playing != true) return
        paused = source
        source.pause()
    }

    private fun resume(source: PlaybackSource?, allowed: Boolean) {
        if (!allowed) cancelResume()
        if (focusLost || calling) return
        val target = paused ?: return
        cancelResume()
        if (target === source && !target.state.value.showPause && target.state.value.info?.playing == false) target.play()
    }
}

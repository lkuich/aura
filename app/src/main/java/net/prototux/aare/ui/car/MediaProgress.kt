package net.prototux.aare.ui.car

import net.prototux.aare.media.PlaybackInfo

internal fun PlaybackInfo.progressAt(nowMs: Long): Float =
    if (durationMs <= 0) 0f else positionAt(nowMs).toFloat() / durationMs

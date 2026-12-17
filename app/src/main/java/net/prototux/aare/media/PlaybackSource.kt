package net.prototux.aare.media

import android.app.PendingIntent
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.flow.StateFlow
import net.prototux.aare.media.spotify.Record
import net.prototux.aare.media.spotify.episode

/**
 * Something that plays and can be controlled: our media3 connection ([MediaConnection]) or another
 * app's session seen through MediaSessionManager ([SessionTracker]). Main thread only.
 */
internal interface PlaybackSource {
    /** Stable identity, for [pickSource]. */
    val key: String
    val packageName: String
    val isConnection: Boolean
    val state: StateFlow<SourceState>

    fun play()
    fun playPause()
    fun pause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun skipTo(entry: QueueEntry)
}

internal fun PlaybackSource.seekBy(deltaMs: Long, nowMs: Long): Boolean {
    val current = state.value
    val info = current.info ?: return false
    if (!current.canSeek || info.durationMs <= 0) return false
    val position = info.positionAt(nowMs)
    seekTo(position + deltaMs.coerceIn(-position, info.durationMs - position))
    return true
}

// Aura, 2026-12-16. A wheel press should never skip a whole episode when seeking is unavailable.
internal fun PlaybackSource.wheelSkip(forward: Boolean, identified: Record?, nowMs: Long) {
    val current = state.value
    val info = current.info
    val seekOnly = current.canSeek && !current.canNext && !current.canPrevious
    when {
        current.isPodcast || info?.episode(identified) != null || seekOnly ->
            seekBy(if (forward) 10_000 else -10_000, nowMs)
        forward -> next()
        current.canSeek && info != null && info.positionAt(nowMs) >= 3_000 -> seekTo(0)
        else -> previous()
    }
}

/** Everything the now-playing view shows for one source. */
internal data class SourceState(
    /** Null when nothing is loaded. */
    val info: PlaybackInfo? = null,
    /** Show "pause" rather than "play": also true while buffering with play requested. */
    val showPause: Boolean = false,
    val canPrevious: Boolean = false,
    val canNext: Boolean = false,
    /** The app keeps the skip buttons' slots even while they can't be used (see [transportRow]). */
    val reservePrevious: Boolean = false,
    val reserveNext: Boolean = false,
    val canSeek: Boolean = false,
    val isPodcast: Boolean = false,
    val actions: List<CustomAction> = emptyList(),
    val queue: List<QueueEntry> = emptyList(),
    val canSkipTo: Boolean = false,
    val error: MediaError? = null,
)

/** An app-defined transport button (media3 media button preferences, legacy custom actions). */
internal class CustomAction(val id: String, val label: String, val icon: IconRef?, val run: () -> Unit) {
    override fun equals(other: Any?) = other is CustomAction && other.id == id && other.label == label && other.icon == icon
    override fun hashCode() = id.hashCode()
}

/** Where an icon comes from: a drawable of [packageName] (ours when null), or a URI that [packageName] supplied. */
internal data class IconRef(val packageName: String?, val resId: Int, val uri: Uri? = null)

internal data class QueueEntry(
    val id: Long, val title: String, val subtitle: String, val current: Boolean,
    val mediaId: String? = null, val art: Bitmap? = null, val artUri: Uri? = null, val artData: ByteArray? = null,
)

/** An error to show in a card, with the app's optional fix-it action (e.g. "Sign in"). */
internal data class MediaError(val message: String, val actionLabel: String? = null, val action: PendingIntent? = null)

internal fun SourceState.candidate(source: PlaybackSource) = SourceCandidate(
    key = source.key,
    packageName = source.packageName,
    connected = source.isConnection,
    playing = info?.playing == true,
    hasMedia = info != null,
)

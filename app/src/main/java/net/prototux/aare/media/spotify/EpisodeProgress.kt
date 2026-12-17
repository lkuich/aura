package net.prototux.aare.media.spotify

import net.prototux.aare.media.PlaybackInfo
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Aura, 2026-12-16. Local listening positions belong to the linked Spotify session.
internal data class EpisodeProgress(val episode: Record, val positionMs: Long, val durationMs: Long)

private const val MAX_EPISODES = 5

internal fun PlaybackInfo.episode(identified: Record? = null): Record? {
    if (packageName != SPOTIFY || title.isBlank()) return null
    val id = episodeId(mediaId) ?: identified?.takeIf {
        it.type == "episode" && it.name.equals(title, true) && mediaId?.startsWith("spotify:") != true
    }?.id ?: return null
    return Record("episode", id, title, artist.ifBlank { album }, null)
}

internal fun List<EpisodeProgress>.updated(progress: EpisodeProgress): List<EpisodeProgress> {
    // A stopped or buffering session can report zero before it restores the real position.
    if (progress.positionMs <= 0 || progress.durationMs <= 0) return this
    val others = filterNot { it.episode.id == progress.episode.id }
    if (progress.durationMs - progress.positionMs <= 5_000) return others
    return (listOf(progress) + others).take(MAX_EPISODES)
}

internal fun List<EpisodeProgress>.encodeEpisodes(): String = JSONArray(map {
    JSONObject().put("id", it.episode.id).put("name", it.episode.name).put("show", it.episode.subtitle)
        .put("position", it.positionMs).put("duration", it.durationMs)
}).toString()

internal fun decodeEpisodes(raw: String?): List<EpisodeProgress> {
    if (raw == null) return emptyList()
    val rows = try { JSONArray(raw) } catch (_: JSONException) { return emptyList() }
    return rows.objects().mapNotNull { row ->
        val id = episodeId("spotify:episode:" + row.optString("id")) ?: return@mapNotNull null
        val name = row.optString("name")
        val position = row.optLong("position")
        val duration = row.optLong("duration")
        if (name.isBlank() || position <= 0 || position >= duration) return@mapNotNull null
        EpisodeProgress(Record("episode", id, name, row.optString("show"), null), position, duration)
    }.distinctBy { it.episode.id }.take(MAX_EPISODES)
}

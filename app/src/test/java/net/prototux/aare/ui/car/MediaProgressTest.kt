package net.prototux.aare.ui.car

import net.prototux.aare.media.PlaybackInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaProgressTest {
    private val sample = PlaybackInfo("podcast", "", "", "", null, true, 60_000, 240_000, 1_000)

    @Test fun pausedStaysAtTheReportedPosition() {
        assertEquals(0.25f, sample.copy(playing = false).progressAt(31_000), 0.0001f)
    }

    @Test fun playingAdvancesWithTheTimeSinceTheSample() {
        assertEquals(0.375f, sample.progressAt(31_000), 0.0001f)
    }

    @Test fun stopsAtTheEndOfTheTrack() {
        assertEquals(1f, sample.copy(positionMs = 230_000).progressAt(60_000), 0.0001f)
    }

    @Test fun unknownLengthGivesZero() {
        assertEquals(0f, sample.copy(durationMs = 0).progressAt(1_000), 0.0001f)
    }

    @Test fun sampleLaterThanNowStaysAtTheReportedPosition() {
        assertEquals(0.25f, sample.progressAt(0), 0.0001f)
    }

    @Test fun longEpisodeUsesSessionSpeedAcrossScreenChanges() {
        val episode = sample.copy(durationMs = 7_200_000, positionMs = 0, speed = 1.5f)
        assertEquals(0.5f, episode.progressAt(2_401_000), 0.0001f)
        assertEquals(7_200_000, episode.positionAt(4_801_000))
        assertEquals(1_000, episode.copy(speed = Float.NaN).positionAt(2_000))
    }
}

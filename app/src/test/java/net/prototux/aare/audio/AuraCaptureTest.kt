package net.prototux.aare.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuraCaptureTest {
    @Test fun onlyShizukuAndOnlyMixWithConsent() {
        val failed = setOf(CaptureMethod.SHIZUKU_POLICY)
        assertEquals(CaptureMethod.SHIZUKU_POLICY, auraCapture(true, true, emptySet()))
        assertNull(auraCapture(true, false, failed))
        assertEquals(CaptureMethod.SHIZUKU, auraCapture(true, true, failed))
        assertNull(auraCapture(true, true, failed + CaptureMethod.SHIZUKU))
        assertNull(auraCapture(false, true, emptySet()))
        assertNull(auraCapture(false, true, failed))
    }
}

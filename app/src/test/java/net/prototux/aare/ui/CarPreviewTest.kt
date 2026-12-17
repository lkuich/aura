package net.prototux.aare.ui

import net.prototux.aare.aap.PinRefusal
import net.prototux.aare.service.ProjectionService
import net.prototux.aare.car.CarData
import net.prototux.aare.ui.car.CarUiState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPreviewTest {
    @Test fun onlyTheResumedPreviewSeesPark() {
        val real = CarUiState()
        val before = CarData.state.value
        val simulated = MutableStateFlow(CarData.State())
        val preview = CarUiState(simulated)
        simulated.value = previewVehicle(42L)
        assertEquals(0, preview.vehicle.value.drivingStatus?.value)
        assertEquals("park", preview.vehicle.value.gearName)
        assertFalse(preview.vehicle.value.connected)
        assertSame(before, real.vehicle.value)
        simulated.value = CarData.State()
        assertNull(preview.vehicle.value.drivingStatus)
        assertNull(preview.vehicle.value.gear)
    }

    @Test fun previewIsAvailableWhileIdleButYieldsToCarSetupAndProjection() {
        val idle = ProjectionService.State(running = true)
        assertTrue(idle.canPreviewDashboard)
        assertFalse(idle.copy(connectingWireless = true).canPreviewDashboard)
        assertFalse(idle.copy(connected = true).canPreviewDashboard)
        assertFalse(idle.copy(projecting = true).canPreviewDashboard)
        assertFalse(idle.copy(pendingTrust = PinRefusal("car", "pin", false)).canPreviewDashboard)
    }
}

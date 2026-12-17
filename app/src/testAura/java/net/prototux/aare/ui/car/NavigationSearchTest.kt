package net.prototux.aare.ui.car

import com.mapbox.navigation.base.route.RouterOrigin
import org.junit.Assert.*
import org.junit.Test

class NavigationSearchTest {
    @Test fun emptyRouteResponseDoesNotEnableStartOrAffectAnotherPreview() {
        val first = RoutePreview(NavPlace("Pier", "", -123.1, 49.28))
        val next = RoutePreview(NavPlace("Airport", "", -123.18, 49.19))
        first.request = 12L
        first.onRoutesReady(emptyList(), RouterOrigin.ONLINE)
        assertNull(first.request)
        assertNull(first.route)
        assertEquals(NavStatus.NoRoute, first.error)
        assertNull(next.error)
        assertNull(next.route)
    }

    @Test fun tripSummaryRoundsUpAndKeepsLongDrivesCompact() {
        assertEquals("1 min", tripDuration(12.0))
        assertEquals("37 min", tripDuration(2161.0))
        assertEquals("1 hr", tripDuration(3599.5))
        assertEquals("1 hr 1 min", tripDuration(3601.0))
    }

    @Test fun rejectsMissingOrInvalidDestinationsAndPreservesCoordinateOrder() {
        val places = parsePlaces("""{"features":[
            {"properties":{"name":"Pier","place_formatted":"Vancouver"},"geometry":{"type":"Point","coordinates":[-123.1,49.28]}},
            {"properties":{"name":"Invalid"},"geometry":{"type":"Point","coordinates":[49.28,-123.1]}},
            {"properties":{"name":"Missing"},"geometry":{"type":"Point","coordinates":[]}},
            {"geometry":{"type":"Point","coordinates":[1,2]}}
        ]}""")
        assertEquals(listOf(NavPlace("Pier", "Vancouver", -123.1, 49.28)), places)
        assertTrue(parsePlaces("""{"features":[]}""").isEmpty())
    }

    @Test fun onlyRecentFixesCanStartRouting() {
        assertEquals(NavStatus.Locating, fixStatus(null, 20_000))
        assertEquals(NavStatus.SignalLost, fixStatus(20_001, 20_000))
        assertEquals(NavStatus.SignalLost, fixStatus(4_999, 20_000))
        assertNull(fixStatus(5_000, 20_000))
    }
}

package net.prototux.aare.ui.car

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.location.LocationManagerCompat
import com.mapbox.api.directions.v5.models.RouteOptions
import com.mapbox.common.LogConfiguration
import com.mapbox.common.LoggingLevel
import com.mapbox.common.location.Location
import com.mapbox.geojson.Point
import com.mapbox.navigation.base.extensions.applyDefaultNavigationOptions
import com.mapbox.navigation.base.options.NavigationOptions
import com.mapbox.navigation.base.route.*
import com.mapbox.navigation.base.trip.model.RouteProgress
import com.mapbox.navigation.base.trip.model.RouteProgressState
import com.mapbox.navigation.base.utils.DecodeUtils.completeGeometryToPoints
import com.mapbox.navigation.core.MapboxNavigation
import com.mapbox.navigation.core.MapboxNavigationProvider
import com.mapbox.navigation.core.reroute.RerouteState
import com.mapbox.navigation.core.trip.session.LocationMatcherResult
import com.mapbox.navigation.core.trip.session.LocationObserver
import net.prototux.aare.Settings

internal enum class NavStatus(val message: String) {
    Locating("Finding your location…"),
    SignalLost("GPS signal lost. Showing your last known location."),
    Disabled("Enable navigation on your phone"),
    Permission("Allow precise location on your phone"),
    LocationOff("Turn on phone location"),
    Unavailable("Navigation unavailable"),
    Offline("Check your internet connection."),
    Rerouting("Rerouting…"),
    Routing("Finding route…"),
    Checking("Checking position…"),
    NoRoute("No online route found. Try another destination."),
    RerouteFailed("Reroute failed"),
    RouteUnavailable("Route unavailable"),
    Canceled("Route canceled"),
    MapUnavailable("Map unavailable. Check your connection."),
}

// Late callbacks only update the request they belong to. Only Start can affect the active trip.
internal class RoutePreview(val place: NavPlace) : NavigationRouterCallback {
    var route by mutableStateOf<NavigationRoute?>(null)
        private set
    var path = emptyList<Point>()
        private set
    var error by mutableStateOf<NavStatus?>(null)
        private set
    var request: Long? = null

    override fun onRoutesReady(routes: List<NavigationRoute>, routerOrigin: String) {
        request = null
        val first = routes.firstOrNull()?.takeIf { routerOrigin == RouterOrigin.ONLINE }
        path = first?.directionsRoute?.completeGeometryToPoints().orEmpty()
        if (path.size < 2) error = NavStatus.NoRoute else route = first
    }

    override fun onFailure(reasons: List<RouterFailure>, routeOptions: RouteOptions) {
        request = null
        error = if (reasons.any { it.type == RouterFailureType.NETWORK_ERROR })
            NavStatus.Offline else NavStatus.NoRoute
    }

    override fun onCanceled(routeOptions: RouteOptions, routerOrigin: String) {
        request = null
        error = NavStatus.Canceled
    }
}

// Aura, 2026-12-16. One parked dashboard owns the SDK, including any automatic reroutes.
internal class NavigationSession(private val context: Context, private val settings: Settings) {
    private var engine: MapboxNavigation? = null
    private var generation = 0
    var preview by mutableStateOf<RoutePreview?>(null)
        private set
    private var pendingRouteId: String? = null
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var online by mutableStateOf(true)
    private var failedToStart = false
    private var lastFix: Long? = null
    var route by mutableStateOf<NavigationRoute?>(null)
        private set
    private var rerouting by mutableStateOf(false)
    private var error by mutableStateOf<NavStatus?>(null)
    private var locationStatus by mutableStateOf<NavStatus?>(NavStatus.Locating)
    var searching by mutableStateOf(false)
    var voiceQuery by mutableStateOf("")
    var voicePlaces by mutableStateOf(emptyList<NavPlace>())
    var position by mutableStateOf<Point?>(null)
        private set
    var bearing by mutableStateOf(0.0)
        private set
    var destination by mutableStateOf<NavPlace?>(null)
        private set
    var progress by mutableStateOf<RouteProgress?>(null)
        private set
    var following by mutableStateOf(true)
    val canRoute get() = position != null && locationStatus == null && online
    val active get() = destination != null && !arrived && (error == null || route != null)
    val arrived get() = progress?.currentState == RouteProgressState.COMPLETE
    val status get() = when {
        locationStatus != null -> locationStatus
        !online -> NavStatus.Offline
        error != null -> error
        rerouting || progress?.currentState == RouteProgressState.OFF_ROUTE -> NavStatus.Rerouting
        destination != null && route == null -> NavStatus.Routing
        destination != null && (progress == null || progress?.stale == true ||
            progress?.currentState == RouteProgressState.UNCERTAIN) -> NavStatus.Checking
        else -> null
    }

    fun updateAccess(visible: Boolean) {
        val blocked = when {
            !settings.auraNavigation -> NavStatus.Disabled
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ->
                NavStatus.Permission
            !LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java)) ->
                NavStatus.LocationOff
            else -> null
        }
        if (blocked != null || (!visible && !active)) {
            close()
            failedToStart = false
            locationStatus = blocked ?: NavStatus.Locating
            return
        }
        online = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        if (failedToStart) return
        if (engine == null) {
            try {
                start()
            } catch (_: RuntimeException) {
                close()
                failedToStart = true
                locationStatus = NavStatus.Unavailable
                return
            }
        }
        locationStatus = fixStatus(lastFix, SystemClock.elapsedRealtime())
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun start() {
        // Mapbox info logs include request coordinates.
        LogConfiguration.setLoggingLevel(LoggingLevel.ERROR)
        val nav = MapboxNavigationProvider.create(NavigationOptions.Builder(context).build())
        engine = nav
        nav.registerLocationObserver(object : LocationObserver {
            override fun onNewRawLocation(rawLocation: Location) {
                if (engine !== nav) return
                val now = SystemClock.elapsedRealtime()
                val time = rawLocation.monotonicTimestamp?.div(1_000_000)
                    ?: (now - (System.currentTimeMillis() - rawLocation.timestamp))
                if (fixStatus(time, now) != null || time < (lastFix ?: 0) ||
                    (rawLocation.horizontalAccuracy ?: return) !in 0.0..100.0) return
                lastFix = time
                position = Point.fromLngLat(rawLocation.longitude, rawLocation.latitude)
                rawLocation.bearing?.let { bearing = it }
                locationStatus = null
            }

            override fun onNewLocationMatcherResult(locationMatcherResult: LocationMatcherResult) {
                if (engine !== nav || !canRoute) return
                val fix = locationMatcherResult.enhancedLocation
                position = Point.fromLngLat(fix.longitude, fix.latitude)
                fix.bearing?.let { bearing = it }
            }
        })
        nav.registerRoutesObserver { result ->
            if (engine !== nav || destination == null) return@registerRoutesObserver
            val updated = result.navigationRoutes.firstOrNull() ?: return@registerRoutesObserver
            // Old reroutes and refreshes can finish while a replacement is being requested.
            if (route == null && updated.id != pendingRouteId) return@registerRoutesObserver
            if (updated.origin == RouterOrigin.OFFLINE) {
                error = NavStatus.NoRoute
                return@registerRoutesObserver
            }
            pendingRouteId = null
            if (updated.id != route?.id) progress = null
            route = updated
            rerouting = false
            error = null
        }
        nav.registerRouteProgressObserver { update ->
            if (engine === nav && update.navigationRoute.id == route?.id && canRoute) {
                progress = update
                if (update.currentState == RouteProgressState.TRACKING) error = null
            }
        }
        nav.setRerouteEnabled(true)
        nav.getRerouteController()?.registerRerouteStateObserver { state ->
            if (engine !== nav || route == null) return@registerRerouteStateObserver
            rerouting = state is RerouteState.FetchingRoute
            if (rerouting) error = null
            if (state is RerouteState.Failed) error = NavStatus.RerouteFailed
        }
        // ProjectionService already owns the foreground service and location type.
        nav.startTripSession(withForegroundService = false)
    }

    fun previewRoute(place: NavPlace) {
        val nav = engine ?: return
        val origin = position ?: return
        if (!canRoute) return
        dismissPreview()
        val candidate = RoutePreview(place)
        preview = candidate
        val options = RouteOptions.builder().applyDefaultNavigationOptions()
            .coordinatesList(listOf(origin, Point.fromLngLat(place.longitude, place.latitude)))
            .language("en").alternatives(false).build()
        candidate.request = nav.requestRoutes(options, candidate)
    }

    fun dismissPreview() {
        val request = preview?.request
        preview = null
        if (request != null) engine?.cancelRouteRequest(request)
    }

    fun startPreview() {
        val nav = engine ?: return
        val candidate = preview ?: return
        val selected = candidate.route ?: return
        if (!canRoute) return
        cancel()
        val ticket = generation
        destination = candidate.place
        following = true
        pendingRouteId = selected.id
        nav.setNavigationRoutes(listOf(selected)) { result ->
            if (ticket == generation && result.isError) error = NavStatus.RouteUnavailable
        }
    }

    fun cancel() {
        generation++
        dismissPreview()
        pendingRouteId = null
        if (destination != null) engine?.setNavigationRoutes(emptyList())
        destination = null
        progress = null
        route = null
        rerouting = false
        error = null
    }

    fun close() {
        searching = false
        voiceQuery = ""
        voicePlaces = emptyList()
        val nav = engine ?: return
        cancel()
        engine = null
        position = null
        bearing = 0.0
        following = true
        lastFix = null
        nav.stopTripSession()
        MapboxNavigationProvider.destroy()
    }
}

internal fun fixStatus(fixMillis: Long?, nowMillis: Long): NavStatus? = when {
    fixMillis == null -> NavStatus.Locating
    nowMillis - fixMillis !in 0..15_000 -> NavStatus.SignalLost
    else -> null
}

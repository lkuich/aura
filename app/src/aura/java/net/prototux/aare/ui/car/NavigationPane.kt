package net.prototux.aare.ui.car

import android.text.format.DateFormat
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapbox.geojson.Point
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.dsl.cameraOptions
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.gestures.generated.GesturesSettings
import com.mapbox.maps.MapLoadingErrorType
import com.mapbox.maps.MapboxExperimental
import com.mapbox.maps.extension.compose.*
import com.mapbox.maps.extension.compose.animation.viewport.MapViewportState
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.annotation.generated.*
import com.mapbox.maps.extension.compose.annotation.rememberIconImage
import com.mapbox.maps.extension.compose.style.BooleanValue
import com.mapbox.maps.extension.compose.style.ColorValue
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.standard.BackgroundPointOfInterestLabelsValue
import com.mapbox.maps.extension.compose.style.standard.ColorModePointOfInterestLabelsValue
import com.mapbox.maps.extension.compose.style.standard.LightPresetValue
import com.mapbox.maps.extension.compose.style.standard.ThemeValue
import com.mapbox.maps.extension.compose.style.standard.MapboxStandardStyle
import com.mapbox.maps.extension.compose.style.standard.rememberStandardStyleState
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.layers.properties.generated.LineCap
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.navigation.base.utils.DecodeUtils.completeGeometryToPoints
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import net.prototux.aare.R
import java.util.Locale

// Aura, 2026-12-16. Keep the trip and camera across pane changes, dispose the renderer when hidden.
@Composable
internal fun rememberNavigationPane(settings: net.prototux.aare.Settings, preview: Boolean): NavigationPane {
    val context = LocalContext.current.applicationContext
    val token = stringResource(R.string.mapbox_access_token)
    val trip = remember { NavigationSession(context, settings) }
    val voice = LocalVoice.current
    DisposableEffect(voice, trip) {
        voice?.navigation = trip
        onDispose { if (voice?.navigation === trip) voice.navigation = null }
    }
    var perspective by remember { mutableStateOf(true) }
    val viewport = rememberMapViewportState {
        setCameraOptions { center(Point.fromLngLat(-123.12, 49.28)); zoom(streetZoom); pitch(streetPitch) }
    }
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(trip) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            if (!settings.auraNavigation) trip.updateAccess(false)
        }
        settings.registerListener(listener)
        onDispose {
            settings.unregisterListener(listener)
            trip.close()
        }
    }
    LaunchedEffect(visible, trip.active) {
        // A phone preview can render the map but must never own the projection's trip session.
        if (preview || token.isBlank()) return@LaunchedEffect
        do {
            trip.updateAccess(visible)
            delay(1000)
        } while (visible || trip.active)
    }
    return { onTap ->
        DisposableEffect(Unit) {
            visible = true
            onDispose { visible = false }
        }
        LaunchedEffect(trip.canRoute) { if (!trip.canRoute) trip.searching = false }
        BoxWithConstraints(Modifier.fillMaxSize().background(ink), contentAlignment = Alignment.Center) {
            if (token.isBlank()) {
                Label("Mapbox token missing")
                return@BoxWithConstraints
            }
            val pan = { if (trip.preview == null) trip.following = false }
            var mapFailed by remember { mutableStateOf(false) }
            StreetMap(trip, viewport, perspective, constraints.maxWidth, constraints.maxHeight, onTap, pan) { mapFailed = it }
            if (trip.searching && trip.canRoute) {
                Destinations(trip) { trip.searching = false }
                return@BoxWithConstraints
            }
            val inset = if (maxWidth < 450.dp || maxHeight < 380.dp) 12.dp else 18.dp
            val cardWidth = (maxWidth - inset * 2).coerceIn(0.dp, 276.dp)
            val open = {
                trip.voiceQuery = ""
                trip.voicePlaces = emptyList()
                trip.searching = true
                voice?.input(VoiceInput.Navigation, automatic = true)
                Unit
            }
            Column(Modifier.align(Alignment.TopEnd).padding(inset), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundControl("Search destinations", Icons.Rounded.Search, trip.canRoute, open)
                RoundControl("Recenter", Icons.Rounded.MyLocation, trip.position != null) {
                    val position = trip.position ?: return@RoundControl
                    trip.following = true
                    viewport.setCameraOptions { center(position); zoom(streetZoom) }
                }
                RoundControl(if (perspective) "Show overhead map" else "Show 3D buildings",
                    if (perspective) Icons.Outlined.Layers else Icons.Outlined.ViewInAr) {
                    perspective = !perspective
                }
            }
            val status = trip.status.takeUnless { preview }
            Guidance(trip, cardWidth, inset, maxWidth < cardWidth + inset + 124.dp, open)
            if (status != null || mapFailed) {
                val warning = status ?: NavStatus.MapUnavailable
                val align = if (status == null && trip.destination != null) Alignment.CenterStart else Alignment.TopStart
                MapStatus(warning, Modifier.align(align).padding(start = inset, top = inset, end = inset + 64.dp))
            }
            if (CarFocusVisibility.keyInput) {
                Row(Modifier.align(Alignment.CenterEnd).padding(end = inset + 60.dp).background(ink, shape)) {
                    @Composable fun Step(icon: ImageVector, label: String, east: Int, north: Int) {
                        Box(Modifier.size(48.dp).carClickable(shape) {
                            val previous = viewport.cameraState?.center ?: return@carClickable
                            pan()
                            viewport.setCameraOptions {
                                center(Point.fromLngLat(previous.longitude() + east * .002,
                                    previous.latitude() + north * .0013))
                            }
                        }, contentAlignment = Alignment.Center) {
                            Icon(icon, label, tint = accent)
                        }
                    }
                    Step(Icons.Rounded.West, "Pan west", -1, 0)
                    Step(Icons.Rounded.North, "Pan north", 0, 1)
                    Step(Icons.Rounded.South, "Pan south", 0, -1)
                    Step(Icons.Rounded.East, "Pan east", 1, 0)
                }
            }
        }
    }
}

private const val streetZoom = 15.66
private const val streetPitch = 42.0
private val ink = Color(0xFF12171B)
private val accent = Color(0xFF90EDD8)
private val muted = Color(0xFFC7CDD1)
private val gold = Color(0xFFF2D7A5)
private val shape = RoundedCornerShape(16.dp)

private fun Modifier.panel(color: Color) =
    clip(shape).background(color).border(1.dp, Color(0x25FFFFFF), shape)

@Composable
private fun RoundControl(label: String, icon: ImageVector, enabled: Boolean = true, click: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xF2151B21))
        .border(1.dp, Color(0x24FFFFFF), CircleShape).carClickable(CircleShape, enabled, onClick = click),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(26.dp), tint = if (enabled) Color.White else Color(0xFF858B91))
    }
}

@Composable
private fun MapStatus(status: NavStatus, modifier: Modifier) {
    val icon = when (status) {
        NavStatus.Locating, NavStatus.Checking -> Icons.Rounded.GpsNotFixed
        NavStatus.SignalLost, NavStatus.LocationOff -> Icons.Rounded.GpsOff
        NavStatus.Disabled, NavStatus.Permission -> Icons.Rounded.PhonelinkSetup
        NavStatus.Routing, NavStatus.Rerouting -> Icons.Rounded.Route
        NavStatus.Offline, NavStatus.MapUnavailable -> Icons.Rounded.CloudOff
        NavStatus.Unavailable -> Icons.Rounded.ErrorOutline
        NavStatus.NoRoute, NavStatus.RerouteFailed, NavStatus.RouteUnavailable, NavStatus.Canceled -> Icons.Rounded.WrongLocation
    }
    val pending = status == NavStatus.Locating || status == NavStatus.Checking ||
        status == NavStatus.Routing || status == NavStatus.Rerouting
    var expanded by remember(status) { mutableStateOf(false) }
    if (expanded) {
        BackHandler { expanded = false }
        LaunchedEffect(status) { delay(6000); expanded = false }
    }
    val outline = if (expanded) shape else CircleShape
    Row(modifier.widthIn(max = 292.dp).clip(outline).background(Color(0xF2151B21))
        .border(1.dp, Color(0x24FFFFFF), outline)
        .carClickable(outline) { expanded = !expanded },
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Icon(icon, if (expanded) null else status.message, Modifier.size(25.dp), tint = if (pending) accent else gold)
        }
        if (expanded) Label(status.message, Modifier.padding(end = 14.dp, top = 10.dp, bottom = 10.dp),
            size = 16, lines = 4, weight = FontWeight.Medium)
    }
}

@OptIn(MapboxExperimental::class)
@Composable
private fun StreetMap(
    trip: NavigationSession, viewport: MapViewportState, perspective: Boolean, widthPx: Int, heightPx: Int,
    tap: (() -> Unit)?, pan: () -> Unit, failed: (Boolean) -> Unit,
) {
    val map = rememberMapState {
        gesturesState.gesturesSettings = GesturesSettings {
            rotateEnabled = false
            pitchEnabled = false
        }
    }
    val density = LocalDensity.current.density
    val options = remember(density) { ComposeMapInitOptions(density, textureView = true) }
    val point = trip.position
    val marker = rememberIconImage(R.drawable.aura_vehicle)
    val pin = rememberIconImage(R.drawable.aura_destination)
    val vehicle = remember { PointAnnotationState() }
    val latestTap by rememberUpdatedState(tap)
    val latestPan by rememberUpdatedState(pan)
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(map) {
        map.mapLoadingErrorEvents.collect {
            // The SDK also emits source errors while removing route annotations.
            if (it.type == MapLoadingErrorType.STYLE || it.type == MapLoadingErrorType.TILE) {
                loading = false
                failed(true)
            }
        }
    }
    LaunchedEffect(map) {
        map.mapLoadedEvents.collect {
            loading = false
            failed(false)
        }
    }
    LaunchedEffect(map) {
        map.gesturesState.gestureInput { detectMoveGestures(onMoveBegin = { latestPan() }) }
    }
    val preview = trip.preview
    val previewing = preview?.route != null
    val path = if (previewing) preview.path else remember(trip.route) {
        trip.route?.directionsRoute?.completeGeometryToPoints().orEmpty()
    }
    // Apply tilt and tracking together so a position update cannot interrupt a view change.
    val tilt by animateFloatAsState(if (perspective && !previewing) 1f else 0f, tween(420), label = "Map tilt")
    val followPoint = point.takeIf { trip.following }
    if (previewing) {
        DisposableEffect(viewport) {
            val previous = viewport.cameraState
            onDispose {
                viewport.setCameraOptions {
                    if (previous != null) center(previous.center)
                    zoom(previous?.zoom ?: streetZoom)
                    padding(EdgeInsets(0.0, 0.0, 0.0, 0.0))
                }
            }
        }
        // Reserve space for Back, the summary and Mapbox attribution in both pane sizes.
        LaunchedEffect(path, widthPx, heightPx, density) {
            val fit = viewport.cameraForCoordinates(path, cameraOptions {
                pitch(0.0)
                bearing(0.0)
                padding(EdgeInsets(80.0 * density, 36.0 * density, 158.0 * density, 36.0 * density))
            }, maxZoom = streetZoom)
            coroutineContext.ensureActive()
            viewport.easeTo(fit)
        }
    } else LaunchedEffect(tilt, heightPx, followPoint) {
        viewport.setCameraOptions {
            if (followPoint != null) center(followPoint)
            pitch(streetPitch * tilt)
            padding(EdgeInsets(heightPx * .16 * tilt, 0.0, 0.0, 0.0))
        }
    }
    SideEffect {
        vehicle.iconEmissiveStrength = 1.0
        vehicle.iconOcclusionOpacity = 1.0
        vehicle.iconImage = marker
        vehicle.iconRotate = trip.bearing
        vehicle.iconOpacity = if (trip.canRoute) 1.0 else 0.5
    }
    val index = if (previewing) 0 else trip.progress?.currentRouteGeometryIndex ?: 0
    MapboxMap(
        modifier = Modifier.fillMaxSize(), composeMapInitOptions = options,
        mapViewportState = viewport, mapState = map,
        ornaments = {
            logo { Logo(alignment = Alignment.BottomEnd, contentPadding = PaddingValues(end = 12.dp, bottom = 12.dp)) }
            attribution {
                Attribution(alignment = Alignment.BottomEnd, contentPadding = PaddingValues(end = 100.dp, bottom = 12.dp),
                    iconColor = Color.White)
            }
        },
        onMapClickListener = { latestTap?.invoke() != null },
        style = {
            MapboxStandardStyle(standardStyleState = rememberStandardStyleState {
                configurationsState.apply {
                    lightPreset = LightPresetValue.NIGHT
                    theme = ThemeValue.FADED
                    show3dObjects = BooleanValue(tilt > 0f)
                    showTransitLabels = BooleanValue(false)
                    show3dTrees = BooleanValue(false)
                    show3dFacades = BooleanValue(false)
                    colorBuildings = ColorValue(Color(0xFFC3DEDB))
                    colorWater = ColorValue(Color(0xFF478FB2))
                    colorGreenspace = ColorValue(Color(0xFF79BCA0))
                    colorRoads = ColorValue(Color(0xFFACBFC1))
                    colorLand = ColorValue(Color(0xFF6D858B))
                    colorRoadLabels = ColorValue(Color(0xFFBAC6C9))
                    colorModePointOfInterestLabels = ColorModePointOfInterestLabelsValue.SINGLE
                    colorPointOfInterestLabels = ColorValue(gold)
                    backgroundPointOfInterestLabels = BackgroundPointOfInterestLabelsValue.NONE
                    densityPointOfInterestLabels = DoubleValue(0.25)
                }
            })
        },
    ) {
        MapEffect(Unit) { view ->
            // Give the MapView the drag before the workspace recognizes a swipe to Home.
            view.setOnTouchListener { mapView, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    mapView.parent.requestDisallowInterceptTouchEvent(true)
                }
                false
            }
        }
        if (path.size >= 2 && (previewing || !trip.arrived)) {
            val stops = remember(path, index) { path.subList(index.coerceIn(0, path.size - 2), path.size) }
            val route = remember(stops) { listOf(PolylineAnnotationOptions().withPoints(stops)) }
            PolylineAnnotationGroup(route) {
                lineCap = LineCap.ROUND
                lineEmissiveStrength = 1.0
                lineOcclusionOpacity = 0.9
                lineWidth = if (previewing) 6.5 else 10.5
                lineJoin = LineJoin.ROUND
                lineColor = Color(0xFF68E9DA)
                lineBorderWidth = 1.0
                lineBorderColor = Color(0xFF11443F)
            }
            if (previewing) {
                val origin = remember(path) { listOf(CircleAnnotationOptions().withPoint(path.first())) }
                CircleAnnotationGroup(origin) {
                    circleEmissiveStrength = 1.0
                    circleRadius = 6.0
                    circleColor = ink
                    circleStrokeWidth = 3.0
                    circleStrokeColor = Color.White
                }
            }
            PointAnnotation(stops.last()) {
                iconImage = pin
                iconAnchor = IconAnchor.BOTTOM
                iconEmissiveStrength = 1.0
            }
        }
        if (!previewing && point != null) PointAnnotation(point, pointAnnotationState = vehicle)
    }
    if (loading) CircularProgressIndicator(Modifier.size(26.dp), color = accent, strokeWidth = 2.dp)
}

@Composable
private fun BoxScope.Guidance(trip: NavigationSession, width: Dp, inset: Dp, aboveLogo: Boolean, open: () -> Unit) {
    val destination = trip.destination
    val progress = trip.progress
    val status = trip.status
    val top = Modifier.align(Alignment.TopStart).padding(start = inset, end = inset + 64.dp, top = inset).width(width)
        .panel(Color(0xF7092F2E)).carClickable(shape, trip.canRoute, onClick = open)
    if (status == null && destination != null && progress != null && !trip.arrived) {
        val leg = progress.currentLegProgress
        val step = leg?.upcomingStep
        val turn = step?.maneuver()
        val instruction = turn?.instruction()?.takeIf { it.isNotBlank() } ?: destination.name
        val icon = when {
            turn?.type() == "arrive" || step == null -> Icons.Rounded.Flag
            turn?.modifier()?.contains("uturn") == true -> Icons.Rounded.UTurnLeft
            turn?.modifier()?.contains("left") == true -> Icons.Rounded.TurnLeft
            turn?.modifier()?.contains("right") == true -> Icons.Rounded.TurnRight
            else -> Icons.Rounded.Straight
        }
        val street = step?.name()?.takeIf {
            it.isNotBlank() && turn?.type() == "turn" && (turn.modifier() == "left" || turn.modifier() == "right")
        }
        Row(top.heightIn(min = 78.dp).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, instruction, Modifier.size(42.dp), tint = accent)
            Column {
                leg?.currentStepProgress?.let { Label(distance(it.distanceRemaining), size = 27) }
                Label(street ?: instruction, color = Color(0xFFB9E4D8), size = 17, lines = 2, weight = FontWeight.Medium)
            }
        }
    }
    if (destination == null) return
    Row(Modifier.align(Alignment.BottomStart).padding(start = inset, bottom = if (aboveLogo) 44.dp else inset)
        .width(width).panel(Color(0xF710181F)).heightIn(min = 68.dp).padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 64.dp).carClickable(shape, trip.canRoute, onClick = open)
            .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                trip.arrived -> Label("Arrived · ${destination.name}", color = accent, lines = 2)
                progress == null || status != null -> Label(destination.name, lines = 2)
                else -> {
                    val duration = tripDuration(progress.durationRemaining)
                    Label(duration, color = accent, size = if (duration.length <= 6) 24 else 19)
                    Spacer(Modifier.size(1.dp, 44.dp).background(Color(0x33FFFFFF)))
                    Column {
                        Label(distance(progress.distanceRemaining), color = muted, size = 16)
                        Label(arrivalTime(progress.durationRemaining), color = muted, size = 16)
                    }
                }
            }
        }
        Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x12FFFFFF))
            .carClickable(CircleShape, onClick = trip::cancel), contentAlignment = Alignment.Center) {
            Icon(if (trip.arrived) Icons.Rounded.Check else Icons.Rounded.Close,
                if (trip.arrived) "Done" else "End route", Modifier.size(26.dp), tint = if (trip.arrived) accent else gold)
        }
    }
}

internal fun tripDuration(seconds: Double): String {
    val minutes = kotlin.math.ceil(seconds / 60).toInt().coerceAtLeast(1)
    if (minutes < 60) return "$minutes min"
    val hours = "${minutes / 60} hr"
    return if (minutes % 60 == 0) hours else "$hours ${minutes % 60} min"
}

@Composable
private fun arrivalTime(seconds: Double) = DateFormat.getTimeFormat(LocalContext.current)
    .format(System.currentTimeMillis() + (seconds * 1000).toLong())

private fun distance(meters: Float) = if (meters < 1000) "${meters.toInt()} m" else
    String.format(Locale.ROOT, "%.1f km", meters / 1000)

@Composable
private fun BoxScope.PreviewCard(preview: RoutePreview, start: () -> Unit) {
    val route = preview.route?.directionsRoute
    Row(Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 44.dp)
        .widthIn(max = 456.dp).fillMaxWidth().panel(Color(0xFA10181F)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(preview.place.name, size = 18, lines = 2)
            if (route != null) {
                val seconds = route.duration()
                Label("${tripDuration(seconds)}  ·  ${distance(route.distance().toFloat())}  ·  ${arrivalTime(seconds)}",
                    color = muted, size = 15, lines = 2, weight = FontWeight.Medium)
            } else Label((preview.error ?: NavStatus.Routing).message, color = muted, size = 16, lines = 2)
        }
        if (route != null) {
            Row(Modifier.height(52.dp).clip(CircleShape).background(accent)
                .carClickable(CircleShape, onClick = start).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Navigation, null, Modifier.size(22.dp), tint = ink)
                Label("Start", color = ink, size = 18)
            }
        } else if (preview.error == null) CircularProgressIndicator(Modifier.size(26.dp), color = accent)
    }
}

@Composable
private fun BoxScope.Destinations(trip: NavigationSession, close: () -> Unit) {
    DisposableEffect(trip) { onDispose(trip::dismissPreview) }
    val preview = trip.preview
    if (preview != null) {
        BackHandler(onBack = trip::dismissPreview)
        Box(Modifier.align(Alignment.TopStart).padding(12.dp)) {
            RoundControl("Back to search results", Icons.AutoMirrored.Rounded.ArrowBack, click = trip::dismissPreview)
        }
        PreviewCard(preview) {
            trip.startPreview()
            close()
        }
        return
    }
    BackHandler(onBack = close)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0x9906090F))
        .pointerInput(Unit) { detectTapGestures { close() } },
        contentAlignment = Alignment.Center) {
        val compact = maxHeight < 400.dp
        val margin = if (compact || maxWidth < 460.dp) 8.dp else 24.dp
        Column(Modifier.sizeIn(maxWidth = 610.dp, maxHeight = 416.dp).fillMaxSize().panel(ink)
            .pointerInput(Unit) { detectTapGestures {} }.padding(horizontal = margin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.LocationOn, null, tint = gold)
                    Label("Destinations", Modifier.weight(1f), size = 27)
                    RoundControl("Close destinations", Icons.Rounded.Close, click = close)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceSearch(VoiceInput.Navigation, "Search destinations", trip.voiceQuery) {
                    trip.voiceQuery = ""
                    trip.voicePlaces = emptyList()
                }
                if (compact) RoundControl("Close destinations", Icons.Rounded.Close, click = close)
            }
            key(trip.voicePlaces) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    if (trip.voicePlaces.isEmpty()) {
                        Label(if (trip.voiceQuery.isEmpty()) "Say a place or address" else "No matching destinations",
                            Modifier.padding(12.dp), color = muted, lines = 2)
                    }
                    trip.voicePlaces.forEach { place ->
                        val selected = place == trip.destination
                        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape)
                            .background(if (selected) Color(0xFF222629) else Color.Transparent)
                            .carClickable(shape) { trip.previewRoute(place) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.Route, null, tint = muted)
                            Column {
                                Label(place.name, color = if (selected) gold else Color.White, size = 20)
                                if (place.address.isNotBlank()) Label(place.address, color = muted, size = 16, weight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            Label("Search by Mapbox", Modifier.align(Alignment.End), muted, 14)
        }
    }
}

@Composable
private fun Label(
    text: String, modifier: Modifier = Modifier, color: Color = Color.White, size: Int = 18,
    lines: Int = 1, weight: FontWeight = FontWeight.SemiBold,
) {
    Text(text, modifier, color = color, fontWeight = weight, fontSize = size.sp, lineHeight = (size + 5).sp,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

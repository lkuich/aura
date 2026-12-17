package net.prototux.aare.ui

import android.Manifest
import net.prototux.aare.ui.car.phoneAccess
import net.prototux.aare.ui.car.phonePermissions
import androidx.compose.material.icons.outlined.MusicNote
import net.prototux.aare.media.spotify.Spotify
import net.prototux.aare.media.youtube.YOUTUBE_PACKAGE
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.prototux.aare.DiagAapLog
import net.prototux.aare.PinnedHeadUnits
import net.prototux.aare.R
import net.prototux.aare.Settings
import net.prototux.aare.audio.CaptureMethods
import net.prototux.aare.car.CarSession.AudioRoute
import net.prototux.aare.cert.CertificateUpdates
import net.prototux.aare.service.ProjectionService
import net.prototux.aare.transport.wireless.CarCompanion
import net.prototux.aare.transport.wireless.WirelessConnector
import net.prototux.aare.ui.car.DashboardPhotos
import net.prototux.aare.ui.car.rememberDashboardPhotos
import rikka.shizuku.Shizuku

private enum class Panel(val title: String) {
    MUSIC("Spotify"), AUDIO("Car audio"), CONNECTION("Connection"), DASHBOARD("Dashboard"),
    ABOUT("About me"), TRUST("Review certificate")
}

private val ink = Color(0xFF0B0E11)
private val gold = Color(0xFFEAD6B1)
private val muted = Color(0xFFB0B6BC)
private val palette = darkColorScheme(
    primary = gold, onPrimary = ink, surface = ink, onSurface = Color(0xFFF6F6F4),
    surfaceContainer = Color(0xFF171B1F), onSurfaceVariant = muted,
    secondaryContainer = gold, onSecondaryContainer = ink,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AuraCompanion() {
    val context = LocalContext.current
    val settings = remember { Settings(context) }
    val state by ProjectionService.state.collectAsState()
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val resume = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val selected = settings.featuredPhotos
                if (selected.isNotEmpty()) {
                    val grants = context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }
                    val remaining = selected.intersect(grants.map { it.uri.toString() }.toSet())
                    if (remaining != selected) settings.featuredPhotos = remaining
                }
                refresh++
            }
        }
        lifecycle.addObserver(resume)
        val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh++ }
        settings.registerListener(changes)
        val ready = Shizuku.OnBinderReceivedListener { refresh++ }
        val stopped = Shizuku.OnBinderDeadListener { refresh++ }
        val permission = Shizuku.OnRequestPermissionResultListener { request, result ->
            refresh++
            if (request == SHIZUKU_REQUEST && result == android.content.pm.PackageManager.PERMISSION_GRANTED &&
                panel == Panel.AUDIO) panel = null
        }
        if (Build.VERSION.SDK_INT >= 31) {
            Shizuku.addBinderReceivedListener(ready)
            Shizuku.addBinderDeadListener(stopped)
            Shizuku.addRequestPermissionResultListener(permission)
        }
        onDispose {
            lifecycle.removeObserver(resume)
            settings.unregisterListener(changes)
            if (Build.VERSION.SDK_INT >= 31) {
                Shizuku.removeBinderReceivedListener(ready)
                Shizuku.removeBinderDeadListener(stopped)
                Shizuku.removeRequestPermissionResultListener(permission)
            }
        }
    }
    LaunchedEffect(Unit) {
        ProjectionService.startIdleIfEnabled(context)
        ProjectionService.probeUsb(context)
        ProjectionService.probeWireless(context)
        CertificateUpdates.refresh(context)
    }
    val audio = remember(refresh, state.audioRoute) { audioStatus(context, settings, state.audioRoute) }
    val photos = rememberDashboardPhotos(settings)
    val wireless = settings.wireless
    val allowMix = settings.allowShizukuMix
    val lastCar = settings.knownCars.maxByOrNull { it.value }?.key
    val pending = state.pendingTrust
    val connecting = state.connected || state.connectingWireless
    val issue = pending != null && !state.projecting
    LaunchedEffect(pending?.peerKey, pending?.fingerprint, state.projecting) {
        if ((issue || state.projecting) && panel == Panel.CONNECTION) panel = null
    }
    val authError = state.authenticationError
    val setup = !connecting && !issue && authError == null && audio.needsSetup
    val title = when {
        issue -> if (pending.changed) "Car certificate changed" else "Trust this car?"
        state.projecting -> "Projecting to " + state.headUnit.ifBlank { "your car" }
        connecting -> "Connecting…"
        authError != null -> "Car rejected phone authentication"
        setup -> "Set up car audio"
        else -> "Ready to connect"
    }
    val detail = when {
        issue -> headUnitLabel(context, pending.peerKey)
        state.projecting -> state.link + "  ·  " + when (audio) {
            Audio.READY -> if (state.audioRoute == AudioRoute.READY) "Car audio ready" else "Waiting for car audio"
            Audio.MIXED -> "Shared audio volume"
            else -> "Car audio unavailable"
        }
        connecting -> if (state.connectingWireless) "Wireless" else state.link
        authError != null -> authError
        setup -> "Shizuku sends music and navigation directions to your car."
        wireless -> "Connect over Bluetooth or plug in a USB cable."
        else -> "Plug into your car’s Android Auto USB port or set up wireless."
    }
    val action = when {
        issue -> "Review certificate"
        connecting -> "Disconnect"
        authError != null -> "Check connection"
        setup -> "Set up Shizuku"
        else -> "Connect your car"
    }
    MaterialTheme(colorScheme = palette) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(248.dp)) {
                    Image(painterResource(R.drawable.aura_silk), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ink, Color.Transparent, Color.Transparent, ink))))
                    Text("AURA", Modifier.statusBarsPadding().padding(start = 26.dp, top = 24.dp),
                        letterSpacing = 6.sp, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 26.dp)) {
                    Text(title, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Normal)
                    Text(detail, Modifier.padding(top = 10.dp), color = muted, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = {
                        when {
                            issue -> panel = Panel.TRUST
                            connecting -> ProjectionService.stop(context)
                            setup -> panel = Panel.AUDIO
                            else -> panel = Panel.CONNECTION
                        }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                        Text(action, style = MaterialTheme.typography.titleMedium)
                    }
                    if (state.canPreviewDashboard) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(context, CarPreviewActivity::class.java))
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                            Text("Preview dashboard", style = MaterialTheme.typography.titleMedium)
                        }
                        if (settings.auraMessages || settings.auraVoiceInputs) {
                            Text("Preview uses your live message and ChatGPT settings. Confirmed replies are sent.",
                                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                    Spacer(Modifier.height(44.dp))
                    Column(Modifier.background(palette.surfaceContainer, RoundedCornerShape(24.dp))) {
                        Option(Icons.Rounded.GraphicEq, Panel.AUDIO, audio.label) { panel = it }
                        DividerLine()
                        val linked by Spotify.connected.collectAsState()
                        val device by Spotify.device.collectAsState()
                        val signIn by Spotify.status.collectAsState()
                        Option(Icons.Outlined.MusicNote, Panel.MUSIC, when {
                            !linked -> signIn.summary
                            device == null -> "Linked · choose phone"
                            else -> "Connected"
                        }) { panel = it }
                        DividerLine()
                        Option(Icons.Outlined.DirectionsCar, Panel.CONNECTION, when {
                            state.connected -> state.link
                            wireless -> "Wireless"
                            lastCar == null -> "Add car"
                            else -> "Saved"
                        }) { panel = it }
                        DividerLine()
                        Option(Icons.Outlined.PhotoLibrary, Panel.DASHBOARD, when (photos.grants.size) {
                            0 -> "Add photos"
                            1 -> "1 photo"
                            else -> "${photos.grants.size} photos"
                        }) { panel = it }
                        DividerLine()
                        Option(Icons.Rounded.Person, Panel.ABOUT,
                            if (settings.auraVoiceContext.isBlank()) "Add context" else "Edit context") { panel = it }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
        panel?.let { page ->
            ModalBottomSheet(
                onDismissRequest = { panel = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = palette.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(page.title, style = MaterialTheme.typography.headlineSmall)
                    when (page) {
                        Panel.MUSIC -> SpotifySetup(refresh)
                        Panel.AUDIO -> AudioSetup(audio, settings, allowMix)
                        Panel.CONNECTION -> ConnectionSetup(settings, state, lastCar, refresh)
                        Panel.DASHBOARD -> DashboardSetup(settings, photos, refresh)
                        Panel.ABOUT -> AboutMe(settings) { panel = null }
                        Panel.TRUST -> if (pending == null) {
                            LaunchedEffect(Unit) { panel = null }
                        } else {
                            Text(headUnitLabel(context, pending.peerKey), color = gold)
                            Text(if (pending.changed) "The certificate changed. Only trust it if you expected an update and verified this fingerprint."
                                else "Only trust the car you’re connected to right now. Verify its fingerprint before continuing.")
                            Text("SHA-256\n" + pending.fingerprint.chunked(8).joinToString(" "), fontFamily = FontFamily.Monospace)
                            Text("Reconnect after trusting this car.", color = muted)
                            Row {
                                Button(onClick = {
                                    ProjectionService.trust(context, pending.peerKey, pending.fingerprint)
                                    panel = null
                                }) { Text("Trust") }
                                TextButton(onClick = { panel = null }) { Text("Cancel") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutMe(settings: Settings, close: () -> Unit) {
    val saved = remember { settings.auraVoiceContext }
    var note by rememberSaveable { mutableStateOf(saved) }
    Text("Tell Aura who you mean when you say “call my wife” or “text my brother.” Use names as they appear in Contacts or Messages.")
    OutlinedTextField(
        value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(),
        label = { Text("Personal context") },
        placeholder = { Text("My wife is Maya Chen. We usually text on WhatsApp.") },
        minLines = 4, maxLines = 8, isError = note.length > 2000,
        supportingText = { Text("${note.length} / 2000") },
    )
    Text("Aura sends this note to OpenAI with every parked voice session, including automatic starts. Leave out passwords and other secrets. Saving ends any active voice session.", color = muted)
    Button(onClick = {
        settings.auraVoiceContext = note
        close()
    }, enabled = note.length <= 2000 && note.trim() != saved, modifier = Modifier.fillMaxWidth()) {
        Text(if (note.isBlank() && saved.isNotEmpty()) "Remove note" else "Save note")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { note = "" }, enabled = note.isNotEmpty()) { Text("Clear text") }
        TextButton(onClick = close) { Text("Cancel") }
    }
}

@Composable
private fun DividerLine() = HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Color.White.copy(alpha = 0.09f))

@Composable
private fun Option(icon: ImageVector, page: Panel, value: String, open: (Panel) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { open(page) }.padding(horizontal = 18.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = gold)
        if (LocalDensity.current.fontScale > 1.2f) {
            Column(Modifier.weight(1f)) {
                Text(page.title, style = MaterialTheme.typography.titleMedium)
                Text(value, color = muted, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Text(page.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(value, Modifier.widthIn(max = 112.dp), color = muted, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = muted)
    }
}

private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

private enum class Audio(val label: String, val needsSetup: Boolean = false) {
    UNSUPPORTED("Android 12+"), OFF("Off", true), INSTALL("Set up", true), START("Start", true),
    AUTHORIZE("Allow Aura", true), READY("Shizuku"), MIXED("Shared volume"),
    CONSENT("Review"), FAILED("Reconnect")
}

private fun audioStatus(context: Context, settings: Settings, route: AudioRoute): Audio = when {
    Build.VERSION.SDK_INT < 31 -> Audio.UNSUPPORTED
    !settings.carAudio -> Audio.OFF
    CaptureMethods.shizukuNeedsPermission() -> Audio.AUTHORIZE
    !CaptureMethods.shizukuAvailable() ->
        if (context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) == null) Audio.INSTALL else Audio.START
    route == AudioRoute.UNAVAILABLE -> Audio.FAILED
    route == AudioRoute.NEEDS_CONSENT -> if (settings.allowShizukuMix) Audio.FAILED else Audio.CONSENT
    route == AudioRoute.MIXED -> Audio.MIXED
    else -> Audio.READY
}

@Composable
private fun AudioSetup(audio: Audio, settings: Settings, allowMix: Boolean) {
    val context = LocalContext.current
    fun openShizuku() = context.startSafely(context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
    when (audio) {
        Audio.UNSUPPORTED -> Text("Car audio requires Android 12 or later. You can still connect your car.")
        Audio.OFF -> {
            Text("Car audio is turned off. Enable it for your next connection.")
            Button(onClick = { settings.carAudio = true }) { Text("Enable car audio") }
        }
        Audio.INSTALL, Audio.START, Audio.AUTHORIZE -> {
            Text("Aura needs Shizuku’s privileged access to route music and directions. Install Shizuku, start it, then return here to allow Aura.")
            if (audio == Audio.AUTHORIZE) {
                Button(onClick = {
                    runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }.onFailure { openShizuku() }
                }) { Text("Allow Aura") }
                Text("If no prompt appears, open Shizuku and allow Aura under Authorized applications.", color = muted)
            } else if (audio == Audio.START) {
                Text("If you use wireless debugging, start Shizuku again after each phone restart.", color = muted)
            }
            Button(onClick = ::openShizuku) { Text(if (audio == Audio.INSTALL) "Get Shizuku" else "Open Shizuku") }
        }
        Audio.READY -> Text("Shizuku is authorized. Music and directions use separate volume controls when supported by your car.")
        Audio.FAILED -> Text("Reconnect your car to try audio again. If it still fails, restart Shizuku first.")
        Audio.CONSENT -> {
            Text("Separate audio channels failed. Shizuku can capture all phone audio instead. Other sounds may be heard in the car, and directions will share the music volume.")
            Button(onClick = { settings.allowShizukuMix = true }) { Text("Allow on future connections") }
        }
        Audio.MIXED -> Text("Shizuku is capturing all phone audio. Directions share the music volume.")
    }
    if (allowMix) {
        Text("Whole-device audio is allowed if separate channels fail. Disconnect to stop an active stream.", color = muted)
        TextButton(onClick = { settings.allowShizukuMix = false }) { Text("Remove permission for future drives") }
    }
}

@Composable
private fun ConnectionSetup(settings: Settings, state: ProjectionService.State, last: String?, refresh: Int) {
    val context = LocalContext.current
    val wireless = remember { WirelessConnector(context, DiagAapLog) }
    var missing by remember(refresh) { mutableStateOf(wireless.missingPermissions()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    fun enableWireless() {
        settings.wireless = true
        ProjectionService.probeWireless(context)
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        missing = wireless.missingPermissions()
        denied = missing.isNotEmpty()
        if (!denied) enableWireless()
    }
    if (state.authenticationError != null) Text("Car rejected phone authentication\n${state.authenticationError}", color = gold)
    else if (state.projecting) Text(state.headUnit + " · " + state.link, color = gold)
    else if (last != null) Text("Last connected to $last", color = gold)
    Text("Plug into your car’s Android Auto USB port and follow the prompts on your phone.")
    AndroidAutoCard(refresh)
    Text("Wireless", style = MaterialTheme.typography.titleMedium)
    Text("Pair your car in Bluetooth settings, then confirm its Wi-Fi connection when Android asks. Aura reconnects automatically when Bluetooth connects.")
    if (!settings.wireless || missing.isNotEmpty()) {
        if (Manifest.permission.ACCESS_FINE_LOCATION in missing) {
            Text("Android requires precise location for wireless discovery on this phone.", color = muted)
        }
        Button(onClick = {
            if (missing.isEmpty()) enableWireless()
            else {
                val requested = if (Manifest.permission.ACCESS_FINE_LOCATION in missing)
                    missing + Manifest.permission.ACCESS_COARSE_LOCATION else missing
                permissions.launch(requested.toTypedArray())
            }
        }) { Text("Set up wireless") }
        if (denied && missing.isNotEmpty()) {
            Text("USB still works. To use wireless, allow the requested permissions in Android settings.")
            TextButton(onClick = { context.startSafely(appDetails(context)) }) { Text("Open permissions") }
        }
    }
    val bluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        ProjectionService.probeWireless(context)
    }
    if (settings.wireless) {
        if (missing.isEmpty() && !state.connected && !state.connectingWireless && last != null) {
            TextButton(onClick = { ProjectionService.probeWireless(context) }) { Text("Reconnect over Bluetooth") }
        }
        Button(onClick = {
            runCatching { bluetooth.launch(Intent(AndroidSettings.ACTION_BLUETOOTH_SETTINGS)) }
                .onFailure { context.startSafely(Intent(AndroidSettings.ACTION_SETTINGS)) }
        }) { Text("Open Bluetooth settings") }
        if (state.connected && state.link == "Wireless") Text("Turning off wireless ends this session.", color = muted)
        TextButton(onClick = { settings.wireless = false }) { Text("Turn off wireless") }
    }
    val pins = remember { PinnedHeadUnits(context) }
    var trusted by remember { mutableStateOf(pins.all) }
    DisposableEffect(pins) {
        val unsubscribe = pins.listen { trusted = pins.all }
        onDispose { unsubscribe() }
    }
    if (settings.wireless && CarCompanion.supported(context) &&
        (trusted.keys.any(android.bluetooth.BluetoothAdapter::checkBluetoothAddress) || CarCompanion.cars(context).isNotEmpty())) {
        CompanionCars(settings, trusted.keys)
    }
    var forget by rememberSaveable { mutableStateOf<String?>(null) }
    if (trusted.isNotEmpty()) Text("Trusted cars", style = MaterialTheme.typography.titleMedium)
    trusted.forEach { (key, fingerprints) ->
        Text(headUnitLabel(context, key), color = gold)
        Text(fingerprints.joinToString("\n") { it.chunked(8).joinToString(" ") }, fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall, color = muted)
        TextButton(onClick = { forget = key }) { Text("Remove trust") }
    }
    forget?.let { key ->
        AlertDialog(onDismissRequest = { forget = null }, title = { Text("Remove trust for " + headUnitLabel(context, key) + "?") },
            text = { Text("This removes saved certificates. Bluetooth pairing stays intact. A paired wireless car is trusted again on first connection.") },
            confirmButton = { TextButton(onClick = { pins.forget(key); forget = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { forget = null }) { Text("Cancel") } })
    }
}

@Composable
internal fun rememberPhotoPicker(settings: Settings, onChosen: (() -> Unit)? = null): () -> Unit {
    val context = LocalContext.current
    val resolver = context.contentResolver
    fun add(selected: List<Uri>) {
        val current = settings.featuredPhotos
        val additions = selected.distinct().filterNot { it.toString() in current }
        val kept = additions.filter { uri ->
            uri.scheme == "content" && runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
        }
        if (kept.isNotEmpty()) settings.featuredPhotos = current + kept.map { it.toString() }
        val single = selected.singleOrNull()?.toString()
        if (single != null && single in settings.featuredPhotos) {
            settings.chooseDashboardPhoto(single)
            onChosen?.invoke()
        }
        val message = when {
            kept.size < additions.size -> "Some photos couldn’t be added."
            single != null -> "Wallpaper updated."
            selected.isNotEmpty() && additions.isEmpty() -> "Already in your gallery."
            else -> null
        }
        if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val launch: (PickVisualMediaRequest) -> Unit = if (onChosen == null) {
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(), ::add)
        picker::launch
    } else {
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { add(listOfNotNull(it)) }
        picker::launch
    }
    return {
        runCatching { launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            .onFailure { Toast.makeText(context, R.string.setup_nothing_to_open, Toast.LENGTH_SHORT).show() }
    }
}

@Composable
private fun FeaturedPhotos(settings: Settings, photos: DashboardPhotos) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val shared = photos.grants
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    val pickPhotos = rememberPhotoPicker(settings)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Featured photos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (shared.isNotEmpty()) Text("${photos.album.size} of ${shared.size} featured", color = gold,
            style = MaterialTheme.typography.labelLarge)
    }
    if (shared.isEmpty()) {
        Text("Pick one photo to set your wallpaper or several to add to Featured.", color = muted)
    } else {
        val album = remember(photos) { photos.album.toSet() }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(photos.gallery, key = { _, uri -> uri }) { index, uri ->
                val featured = uri in album
                val label = "Photo ${index + 1} of ${shared.size}, " + if (featured) "featured" else "not featured"
                Box(Modifier.size(112.dp).clip(RoundedCornerShape(16.dp)).background(ink)
                    .clickable(onClickLabel = "View photo") { preview = uri }, contentAlignment = Alignment.Center) {
                    SharedPhoto(uri, label, thumbnail = true)
                    if (featured) Icon(Icons.Outlined.Check, null, Modifier.align(Alignment.TopEnd)
                        .padding(7.dp).size(24.dp).background(gold, CircleShape).padding(4.dp), tint = ink)
                }
            }
        }
        Text("Pick one photo to set your wallpaper or several to add to Featured. Tap a thumbnail to preview or remove it.",
            color = muted, style = MaterialTheme.typography.bodyMedium)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = pickPhotos) { Text("Add photos") }
        if (shared.isNotEmpty()) TextButton(onClick = { clearing = true }) { Text("Clear all") }
    }

    val photo = preview
    if (clearing || photo in shared) {
        fun dismiss() {
            preview = null
            clearing = false
        }
        val removed = if (photo == null) shared else setOf(photo)
        AlertDialog(onDismissRequest = ::dismiss,
            title = { Text(if (clearing) "Clear all photos?" else "Photo ${photos.gallery.indexOf(photo) + 1} of ${shared.size}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (photo != null) Box(Modifier.fillMaxWidth().heightIn(max = 320.dp).aspectRatio(1f),
                        contentAlignment = Alignment.Center) { SharedPhoto(photo, "Photo preview", thumbnail = false) }
                    if (photo != null) Button(onClick = {
                        settings.chooseDashboardPhoto(photo)
                        dismiss()
                    }) { Text("Use as wallpaper") }
                    Text(if (clearing) "The default wallpaper will return. Your photos will stay in your library."
                        else "Removing this photo from Aura keeps it in your library.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.featuredPhotos = shared - removed
                    removed.forEach {
                        runCatching { resolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    }
                    dismiss()
                }) { Text(if (clearing) "Clear all" else "Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = ::dismiss) { Text("Cancel") } })
    }
}

@Composable
private fun SharedPhoto(uri: String, label: String, thumbnail: Boolean) {
    val context = LocalContext.current
    val image by produceState<Result<Bitmap>?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { decodeWallpaper(context, Uri.parse(uri), if (thumbnail) 384 else 1280) }
        }
    }
    val bitmap = image?.getOrNull()
    when {
        bitmap != null -> Image(bitmap.asImageBitmap(), label, Modifier.fillMaxSize(),
            contentScale = if (thumbnail) ContentScale.Crop else ContentScale.Fit)
        image == null -> CircularProgressIndicator(Modifier.size(24.dp))
        else -> Text("Unavailable", color = muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun DashboardSetup(settings: Settings, photos: DashboardPhotos, refresh: Int) {
    val context = LocalContext.current
    FeaturedPhotos(settings, photos)
    HorizontalDivider()
    val fine = Manifest.permission.ACCESS_FINE_LOCATION
    var precise by remember(refresh) {
        mutableStateOf(context.checkSelfPermission(fine) == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    var enabled by remember { mutableStateOf(settings.auraNavigation) }
    fun enableNavigation(allowed: Boolean) {
        enabled = allowed
        settings.auraNavigation = allowed
    }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        precise = it[fine] == true
        enableNavigation(precise)
        if (!precise) Toast.makeText(context, "Allow precise location for navigation.", Toast.LENGTH_LONG).show()
    }
    Text("Mapbox navigation", style = MaterialTheme.typography.titleMedium)
    Text("Use precise location for online guidance. Mapbox receives your position, searches and destination. " +
        "Active guidance continues across panes while parked.", color = muted)
    Button(onClick = {
        when {
            enabled && precise -> enableNavigation(false)
            precise -> enableNavigation(true)
            else -> location.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, fine))
        }
    }) { Text(if (enabled && precise) "Turn off navigation" else "Enable navigation") }
    if (!precise) TextButton(onClick = { context.startSafely(appDetails(context)) }) {
        Text("Open location permissions")
    }
    val youtube = remember(refresh) { context.packageManager.getLaunchIntentForPackage(YOUTUBE_PACKAGE) }
    var useApp by remember { mutableStateOf(settings.auraYouTubeApp) }
    Toggle("Use YouTube app while parked",
        "Open the phone’s YouTube app from the dock. Anyone in the car can see your profile and history and use your account.", useApp) {
        settings.auraYouTubeApp = it
        useApp = it
    }
    if (useApp) {
        if (!CaptureMethods.shizukuAvailable()) Text("Set up Shizuku in Car audio to show YouTube in the car.", color = gold)
        if (youtube == null) Text("Install or enable YouTube on this phone.", color = gold)
        else {
            Text("Sign in or switch profiles in YouTube on this phone before connecting.", color = muted)
            TextButton(onClick = { context.startSafely(youtube) }) { Text("Open YouTube on phone") }
        }
    }
    PhoneSetup(refresh)
    val access = remember(refresh) { context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context) }
    Text("Notification access · " + (if (access) "On" else "Off"), style = MaterialTheme.typography.titleMedium)
    Text("Android lets Aura read notification contents, including private messages, for Now Playing, directions and messages. You can turn access off at any time.")
    var auto by remember { mutableStateOf(settings.auraVoiceInputs) }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        settings.auraVoiceInputs = granted
        auto = granted
    }
    Toggle("Start ChatGPT on search or keypad",
        "While parked, opening a search or keypad starts the microphone. Voice shares audio, your About me note and requested app data including contact names, recent calls, messages, routes and vehicle readings with OpenAI. Requires Aura Voice setup. API charges apply.", auto) {
        if (it) microphone.launch(Manifest.permission.RECORD_AUDIO)
        else {
            settings.auraVoiceInputs = false
            auto = false
        }
    }
    var messages by remember { mutableStateOf(settings.auraMessages) }
    var appMessages by remember { mutableStateOf(settings.auraAppMessages) }
    var history by remember { mutableStateOf(settings.auraSmsHistory) }
    var smsDenied by remember { mutableStateOf(false) }
    val requestSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        history = granted && settings.auraMessages
        settings.auraSmsHistory = history
        smsDenied = !granted
    }
    Toggle("Live messages while parked",
        "Replace samples with active Google Messages, WhatsApp, Facebook Messenger and Slack notifications. " +
            "Names and text can appear on the dashboard. Dictate replies and confirm after the voice readback.", messages) {
        settings.auraMessages = it
        messages = it
        if (!it) {
            settings.auraAppMessages = false
            appMessages = false
            settings.auraSmsHistory = false
            history = false
            smsDenied = false
        }
    }
    if (messages) {
        Toggle("Conversations from car apps",
            "Ask supported apps for chats while parked on the car display. This can show previous messages even without a notification. " +
                "Some apps only allow Android Auto and may share nothing.", appMessages) {
            settings.auraAppMessages = it
            appMessages = it
        }
        Toggle("Recent SMS history",
            "Show the last five SMS texts while parked, including sensitive codes. Allow Contacts in Phone to show saved names. " +
                "Aura requests read access only, even if Android mentions sending. Excludes RCS, MMS and other chat apps.", history) {
            if (it) requestSms.launch(Manifest.permission.READ_SMS)
            else {
                settings.auraSmsHistory = false
                history = false
            }
        }
        if ((history || smsDenied) && !context.phoneAccess(Manifest.permission.READ_SMS)) {
            Text("SMS access is unavailable. You can still use live notifications.", color = gold)
            TextButton(onClick = { context.startSafely(appDetails(context)) }) { Text("Manage SMS permission") }
        }
    }
    TextButton(onClick = {
        context.startSafely(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS), appDetails(context))
    }) { Text("Manage notification access") }
}

@Composable
private fun PhoneSetup(refresh: Int) {
    val context = LocalContext.current
    fun missing() = phonePermissions.filterNot { context.phoneAccess(it) }
    var denied by remember(refresh) { mutableStateOf(missing()) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        denied = missing()
    }
    Text("Phone", style = MaterialTheme.typography.titleMedium)
    Text("Show contacts and recent calls while parked. Phone access lets Aura place and manage calls through Android.", color = muted)
    val unavailable = listOfNotNull(
        "Contacts".takeIf { Manifest.permission.READ_CONTACTS in denied },
        "Call history".takeIf { Manifest.permission.READ_CALL_LOG in denied },
        "Calls".takeIf { denied.any { it != Manifest.permission.READ_CONTACTS && it != Manifest.permission.READ_CALL_LOG } },
    )
    if (unavailable.isEmpty()) Text("Contacts, call history and calls enabled", color = gold)
    else {
        Text(unavailable.joinToString(" · ") + " unavailable", color = gold)
        Button(onClick = { request.launch(denied.toTypedArray()) }) { Text("Allow phone access") }
    }
    TextButton(onClick = { context.startSafely(appDetails(context)) }) { Text("Manage phone permissions") }
}

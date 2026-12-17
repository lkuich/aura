package net.prototux.aare.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import net.prototux.aare.BuildConfig
import net.prototux.aare.media.spotify.*
import org.json.JSONObject

// Aura Music, 2026-12-16. The phone owns sign-in and explicit Connect device selection.
@Composable
internal fun SpotifySetup(refresh: Int) {
    val context = LocalContext.current
    val linked by Spotify.connected.collectAsState()
    val device by Spotify.device.collectAsState()
    val status by Spotify.status.collectAsState()
    val player = context.packageManager.getLaunchIntentForPackage(SPOTIFY)
    Text(if (linked) "Spotify account connected" else if (status == SignIn.Failed) Spotify.failure ?: status.message else status.message,
        style = MaterialTheme.typography.titleMedium)
    if (player == null) Text("Install Spotify and sign in on this phone to play music.")
    if (!linked) {
        var id by androidx.compose.runtime.saveable.rememberSaveable {
            mutableStateOf(BuildConfig.SPOTIFY_CLIENT_ID.ifEmpty { Spotify.client })
        }
        if (BuildConfig.SPOTIFY_CLIENT_ID.isEmpty()) {
            Text("Create a personal Web API app in Spotify for Developers and register this redirect URI. Enter the public client ID only.")
            SelectionContainer { Text(CALLBACK) }
            TextButton(onClick = {
                context.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard")))
            }) { Text("Open Spotify for Developers") }
            OutlinedTextField(id, { id = it.trim() }, label = { Text("Client ID") }, singleLine = true)
        }
        Text("Connect your Spotify Premium account. Aura reads playlists, listening history and playback, saves likes and plays music on the phone you select. Artist pins and podcast progress stay on this phone.")
        Button(enabled = id.matches(Regex("[a-zA-Z0-9]{32}")) && status != SignIn.Exchanging, onClick = {
            context.startSafely(Intent(Intent.ACTION_VIEW, Spotify.authorize(id)))
        }) { Text(when (status) {
            SignIn.Idle -> "Connect Spotify"
            SignIn.Exchanging -> "Connecting…"
            else -> "Retry sign-in"
        }) }
    } else {
        var reload by remember { mutableIntStateOf(0) }
        var devices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var message by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(reload, refresh) {
            message = "Looking for phones…"
            try {
                devices = JSONObject(Spotify.api("me/player/devices")).optJSONArray("devices").objects()
                    .filter { it.optString("type").equals("smartphone", true) && !it.optBoolean("is_restricted") && !it.isNull("id") }
                    .map { it.getString("id") to it.getString("name") }
                message = if (devices.isEmpty()) "No phones available. Start Spotify here, then refresh." else null
            } catch (e: Exception) {
                devices = emptyList()
                message = e.musicMessage()
            }
        }
        Text("Choose this phone. New songs will play on the selected Spotify Connect device.")
        message?.let { Text(it) }
        devices.forEach { (id, label) ->
            OutlinedButton(onClick = { Spotify.select(id) }) {
                Text(if (id == device) "Selected · $label" else label)
            }
        }
        if (player != null) TextButton(onClick = { context.startSafely(player) }) { Text("Open Spotify") }
        TextButton(onClick = { reload++ }) { Text("Refresh phones") }
        TextButton(onClick = Spotify::disconnect) { Text("Disconnect and clear pins and podcast progress") }
    }
    val listener = remember(refresh) { context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context) }
    if (!listener) {
        Text("For local playback controls and artwork, allow notification access. Android also gives Aura access to private notifications.")
        TextButton(onClick = { context.startSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text("Manage notification access")
        }
    }
    var phone by remember(refresh) { mutableStateOf(context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { phone = it }
    if (!phone) {
        Text("Allow phone state so Aura can pause Spotify when a call comes in.")
        TextButton(onClick = { permission.launch(Manifest.permission.READ_PHONE_STATE) }) { Text("Allow phone state") }
    }
}

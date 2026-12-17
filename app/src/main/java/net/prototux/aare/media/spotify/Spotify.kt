package net.prototux.aare.media.spotify

import android.net.Uri
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.prototux.aare.AareApp
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Aura, 2026-12-16. Private phone storage, separate from settings and their export.
internal const val SPOTIFY = "com.spotify.music"
internal const val CALLBACK = "net.prototux.aare.spotify://callback"
internal enum class SignIn(val summary: String, val message: String) {
    Idle("Connect", "Spotify is not connected."),
    Waiting("Waiting", "Waiting for Spotify to return. If you already approved access, try again."),
    Exchanging("Connecting…", "Spotify returned. Finishing sign-in…"),
    WrongAddress("Retry", "Spotify returned to an unexpected address. Start sign-in again."),
    Expired("Retry", "This sign-in expired. Start again from Aura."),
    Mismatch("Retry", "Spotify’s reply didn’t match the latest sign-in. Try again from Aura."),
    Denied("Retry", "Spotify access was declined. Your account is not connected."),
    NoCode("Retry", "Spotify returned without a usable authorization code. Try again."),
    Failed("Retry", "Spotify sign-in failed.")
}

// Browsers can insert a root slash. Keep the registered URI unchanged for the token request.
internal fun validateReturn(address: String, expected: String?, received: String?, ageMs: Long): SignIn = when {
    address != CALLBACK && address != "$CALLBACK/" -> SignIn.WrongAddress
    expected.isNullOrEmpty() || ageMs !in 0L..600_000L -> SignIn.Expired
    received != expected -> SignIn.Mismatch
    else -> SignIn.Exchanging
}
internal class SpotifyError(val hint: String) : IOException(hint)
internal fun Exception.musicMessage(): String = when (this) {
    is CancellationException -> throw this
    is SpotifyError -> hint
    is IOException -> "Spotify is unavailable. Check your connection."
    else -> "Couldn’t read Spotify data. Try reconnecting on your phone."
}

internal object Spotify {
    private val prefs = AareApp.instance.getSharedPreferences("aura-spotify", 0)
    val installed get() = AareApp.instance.packageManager.getLaunchIntentForPackage(SPOTIFY) != null
    val client get() = prefs.getString("client", "").orEmpty()
    val connected = MutableStateFlow(prefs.contains("refresh"))
    val device = MutableStateFlow(prefs.getString("device", null))
    val episodes = MutableStateFlow(decodeEpisodes(prefs.getString("episodes", null)))
    val pins = MutableStateFlow(prefs.getStringSet("pins", null).orEmpty())
    val status = MutableStateFlow(if (prefs.contains("state")) SignIn.Waiting else SignIn.Idle)
    var failure: String? = null
        private set
    private val signInScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var access = ""
    @Volatile private var expires = 0L
    @Volatile private var generation = 0
    @Volatile private var retryAt = 0L
    private const val alias = "aura.spotify"
    private const val scopes = "playlist-read-private playlist-read-collaborative user-library-read " +
        "user-library-modify user-read-recently-played user-read-playback-state user-modify-playback-state"

    fun select(id: String) {
        prefs.edit { putString("device", id) }
        device.value = id
    }

    @Synchronized fun remember(progress: EpisodeProgress) {
        if (!connected.value) return
        val next = episodes.value.updated(progress)
        if (next == episodes.value) return
        prefs.edit { putString("episodes", next.encodeEpisodes()) }
        episodes.value = next
    }

    fun pin(id: String) {
        val next = if (id in pins.value) pins.value - id else pins.value + id
        prefs.edit { putStringSet("pins", next) }
        pins.value = next
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
    private fun random() = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })

    fun authorize(id: String): Uri {
        require(id.matches(Regex("[a-zA-Z0-9]{32}")))
        val state = random()
        val verifier = random()
        prefs.edit {
            putString("client", id)
            putString("state", state)
            putString("verifier", verifier)
            putLong("started", System.currentTimeMillis())
        }
        failure = null
        status.value = SignIn.Waiting
        return Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("response_type", "code").appendQueryParameter("client_id", id)
            .appendQueryParameter("redirect_uri", CALLBACK).appendQueryParameter("scope", scopes)
            .appendQueryParameter("state", state).appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())))
            .build()
    }

    fun callback(uri: Uri) {
        if (connected.value || status.value == SignIn.Exchanging) return
        val verifier = prefs.getString("verifier", null)
        val address = uri.toString().substringBefore('#').substringBefore('?')
        val result = validateReturn(address, prefs.getString("state", null),
            uri.getQueryParameters("state").singleOrNull(), System.currentTimeMillis() - prefs.getLong("started", 0))
        if (result != SignIn.Exchanging || verifier == null) {
            status.value = if (verifier == null) SignIn.Expired else result
            return
        }
        prefs.edit { remove("state"); remove("verifier"); remove("started") }
        val code = uri.getQueryParameters("code").singleOrNull()
        val error = uri.getQueryParameter("error")
        if (error != null || code.isNullOrBlank()) {
            status.value = if (error == "access_denied") SignIn.Denied else SignIn.NoCode
            return
        }
        status.value = SignIn.Exchanging
        val session = generation
        // The browser can recreate MainActivity while the one-use code is being redeemed.
        signInScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    lock.withLock {
                        exchange("authorization_code&code=${Uri.encode(code)}&redirect_uri=${Uri.encode(CALLBACK)}&code_verifier=$verifier", session)
                    }
                }
                if (session == generation) status.value = SignIn.Idle
            } catch (e: Exception) {
                if (session == generation) {
                    failure = e.musicMessage()
                    status.value = SignIn.Failed
                }
            }
        }
    }

    @Synchronized fun disconnect() {
        generation++
        access = ""
        expires = 0
        prefs.edit { clear() }
        connected.value = false
        device.value = null
        pins.value = emptySet()
        episodes.value = emptyList()
        failure = null
        status.value = SignIn.Idle
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }

    private fun refresh(): String {
        val bytes = Base64.decode(prefs.getString("refresh", ""), Base64.URL_SAFE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    private suspend fun exchange(grant: String, session: Int) {
        val result = JSONObject(request("https://accounts.spotify.com/api/token", "POST",
            "client_id=$client&grant_type=$grant", null))
        val encrypted = result.optString("refresh_token").takeIf { it.isNotBlank() }?.let {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            encode(cipher.iv + cipher.doFinal(it.toByteArray()))
        }
        synchronized(this) {
            if (session != generation) throw CancellationException()
            if (encrypted != null) prefs.edit { putString("refresh", encrypted) }
            if (!prefs.contains("refresh")) throw SpotifyError("Reconnect Spotify on your phone.")
            access = result.getString("access_token")
            expires = SystemClock.elapsedRealtime() + (result.getLong("expires_in") - 60) * 1000
            connected.value = true
        }
    }

    suspend fun api(path: String, method: String = "GET", body: String? = null): String {
        val session = generation
        return withContext(Dispatchers.IO) {
            val token = lock.withLock {
                if (!connected.value || session != generation) throw SpotifyError("Connect Spotify on your phone.")
                if (SystemClock.elapsedRealtime() >= expires) exchange("refresh_token&refresh_token=${Uri.encode(refresh())}", session)
                access
            }
            if (session != generation) throw CancellationException()
            request("https://api.spotify.com/v1/$path", method, body, token).also {
                if (session != generation) throw CancellationException()
            }
        }
    }

    private suspend fun request(url: String, verb: String, body: String?, token: String?): String {
        currentCoroutineContext().ensureActive()
        if (retryAt > SystemClock.elapsedRealtime()) throw SpotifyError("Spotify request limit reached. Try later.")
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.requestMethod = verb
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.setRequestProperty("Content-Type", if (token == null) "application/x-www-form-urlencoded" else "application/json")
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            return when (val code = c.responseCode) {
                204 -> ""
                in 200..299 -> c.inputStream.bufferedReader().use { it.readText() }
                401 -> {
                    expires = 0
                    throw SpotifyError("Session expired. Retry or reconnect Spotify on your phone.")
                }
                403 -> throw SpotifyError("Spotify denied access. Check Premium and app permissions.")
                404 -> throw SpotifyError("Unavailable. Open Spotify and check your selected phone.")
                429 -> {
                    retryAt = SystemClock.elapsedRealtime() + (c.getHeaderField("Retry-After")?.toLongOrNull() ?: 30) * 1000
                    throw SpotifyError("Spotify request limit reached. Try later.")
                }
                else -> throw SpotifyError(if (token == null) "Sign-in expired. Reconnect Spotify on your phone." else "Spotify request failed ($code).")
            }
        } finally {
            c.disconnect()
        }
    }
}

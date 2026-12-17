package net.prototux.aare.host

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import net.prototux.aare.audio.MicRouter
import net.prototux.aare.car.CarData
import net.prototux.aare.media.PlaybackSource
import net.prototux.aare.media.seekBy
import net.prototux.aare.ui.car.CarLayout
import net.prototux.aare.ui.car.CarScreen
import net.prototux.aare.ui.car.PhoneTab
import net.prototux.aare.ui.car.VoiceInput
import net.prototux.aare.ui.car.ChatApp
import net.prototux.aare.ui.car.carClickable
import net.prototux.aare.ui.car.glint
import net.prototux.aare.ui.car.openPreviewDialer
import net.prototux.aare.ui.car.phoneList
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.json.JSONArray
import net.prototux.aare.R
import net.prototux.aare.ui.car.InboxThread
import net.prototux.aare.ui.car.AuraApp
import net.prototux.aare.ui.car.NavigationSession
import net.prototux.aare.ui.car.dialNumber
import net.prototux.aare.ui.car.findPlaces
import net.prototux.aare.media.spotify.Shelf
import net.prototux.aare.media.spotify.SPOTIFY
import net.prototux.aare.media.spotify.Record
import net.prototux.aare.media.spotify.musicMessage
import net.prototux.aare.media.spotify.ShelfKind
import net.prototux.aare.media.spotify.librarySections

internal fun File.voiceKey(consume: Boolean): String? = runCatching {
    val file = JSONObject(readText())
    if (file.has("personal_key")) {
        return@runCatching file.getString("personal_key").takeIf { it.matches(Regex("sk-[A-Za-z0-9_-]+")) }
    }
    val keys = file.optJSONArray("keys") ?: JSONArray().put(file)
    val secret = keys.getJSONObject(0)
    require(secret.getLong("expires_at") > System.currentTimeMillis() / 1000)
    val value = secret.getString("value")
    require(value.startsWith("ek_"))
    if (consume) {
        keys.remove(0)
        writeText(JSONObject().put("keys", keys).toString())
    }
    value
}.getOrNull()

/** Main-thread owner. Only the mic sink sends from a worker thread. */
internal class AuraVoice(private val rt: CarRuntime) {
    private val main = Handler(Looper.getMainLooper())
    private val credential get() = File(rt.context.noBackupFilesDir, "aura-voice.json")
    private var label by mutableStateOf<String?>(null)
    private var session by mutableStateOf<Session?>(null)
    val status get() = label.orEmpty()
    val active get() = session != null
    var muted by mutableStateOf(false)
    @Volatile var level = 0f
        private set
    var navigation: NavigationSession? = null
    private var field: VoiceInput? = null
    private var recipient: InboxThread? = null
    private var messageApp: ChatApp? = null

    private fun request(key: String) = Request.Builder().url("wss://api.openai.com/v1/realtime?model=gpt-realtime-2.1")
        .header("Authorization", "Bearer $key").build()

    fun toggle() {
        if (!press()) {
            fail(if (credential.voiceKey(consume = false) == null) "Set up ChatGPT access while parked."
                else "Voice unavailable. Try again when parked.")
        }
    }

    fun input(target: VoiceInput, automatic: Boolean = false) {
        if (rt.ui.drivingRestricted || active && field == target) return
        if (automatic && (!rt.settings.auraVoiceInputs || label != null && !active)) return
        field = target
        recipient = null
        messageApp = null
        if (Build.VERSION.SDK_INT >= 26 && active) session?.focusInput() else toggle()
    }

    fun draftFor(thread: InboxThread): String? =
        if (Build.VERSION.SDK_INT >= 26) session?.messages?.draftFor(thread) else null

    fun compose(app: ChatApp? = null, thread: InboxThread? = null) {
        val inbox = rt.ui.inbox ?: return
        if (rt.ui.drivingRestricted || thread != null && !inbox.currentTarget(thread)) return
        if (active && thread != null && recipient === thread) return
        if (thread == null) inbox.back()
        field = VoiceInput.Messages
        recipient = thread
        messageApp = app
        if (Build.VERSION.SDK_INT >= 26 && active) session?.focusInput() else toggle()
    }
    var projected = false
        set(value) {
            field = value
            if (!value) close()
        }

    // A driving turn is bound to the player present at consent. It cannot acquire parked tools.
    private var drivingPlayer: PlaybackSource? = null
    private val player get() = rt.ui.music?.hub?.current?.value

    private fun available(mediaOnly: Boolean) = if (projected) {
        CarRuntime.active === rt && rt.ui.vehicle.value.let {
            it.connected && voiceStatusMatches(it.drivingStatus?.value, mediaOnly)
        }
    } else rt.previewActive && !mediaOnly

    private fun allowed() = rt.microphone != null && available(drivingPlayer != null) &&
        (drivingPlayer?.let { it === player && it.state.value.info != null } ?: !rt.ui.drivingRestricted) &&
        with(rt.ui) {
            screen == CarScreen.Dashboard && layout != CarLayout.CLASSIC &&
                secondaryAppId == null && assistantAppId == null && assistantStandalonePkg == null &&
                call == null && !listening
        }

    private val expire = Runnable { close() }

    fun press(): Boolean {
        if (session != null) return close()
        if (Build.VERSION.SDK_INT < 26 || !credential.isFile) return close()
        if (label == null && rt.ui.vehicle.value.drivingStatus?.value?.let { it != 0 } == true) {
            drivingPlayer = player
        }
        if (!allowed()) return close()
        if (label == null && (drivingPlayer != null || !rt.settings.auraVoiceInputs)) {
            if (credential.voiceKey(consume = false) == null) return close()
            label = if (drivingPlayer?.packageName == SPOTIFY) "Share mic audio and Spotify matches with OpenAI for search and playback?  •  Press again"
                else if (drivingPlayer != null) "Share mic audio with OpenAI for playback controls?  •  Press again"
                else "Share mic, About me and requested vehicle, contact, call, route and chat data with OpenAI?  •  Press again"
            main.postDelayed(expire, 12_000)
            return true
        }
        main.removeCallbacks(expire)
        if (rt.context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return fail("Allow microphone access on the phone.")
        }
        recipient?.let { thread ->
            val inbox = rt.ui.inbox
            if (inbox?.currentTarget(thread) != true)
                return fail("Conversation changed. Open it again.")
        }
        val token = credential.voiceKey(consume = true) ?: return fail("Set up ChatGPT access while parked.")
        label = "Connecting"
        runCatching {
            val next = Session(drivingPlayer != null)
            session = next
            next.connect(token)
        }.onFailure { fail("Couldn’t start voice.") }
        return true
    }

    private fun fail(message: String): Boolean {
        close()
        rt.notice("Aura Voice", message)
        return true
    }

    fun close(): Boolean {
        drivingPlayer = null
        field = null
        recipient = null
        messageApp = null
        muted = false
        level = 0f
        if (label == null) return false
        main.removeCallbacks(expire)
        label = null
        val old = session
        session = null
        if (Build.VERSION.SDK_INT >= 26) old?.release()
        return true
    }

    @Composable
    fun Overlay(modifier: Modifier) {
        val text = label ?: return
        BackHandler { close() }
        if (Build.VERSION.SDK_INT >= 26) {
            val active = session
            val review = active?.phone?.pending
            if (review != null) {
                val cancel = remember(review) { FocusRequester() }
                val shape = RoundedCornerShape(26.dp)
                Surface(modifier.padding(12.dp).widthIn(max = 560.dp), shape = shape,
                    color = Color(0xF5090C0F), border = BorderStroke(1.dp, glint.copy(alpha = .32f))) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(review.name.ifBlank { "Unknown caller" }, color = Color.White, fontSize = 19.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(review.number, color = glint, fontSize = 16.sp)
                        }
                        Text("Cancel", Modifier.focusRequester(cancel).carClickable(shape) { close() }
                            .padding(14.dp, 15.dp), color = Color.White, fontSize = 16.sp)
                        Text("Call", Modifier.background(glint, shape).carClickable(shape) { active.confirm(review) }
                            .padding(22.dp, 15.dp), color = Color.Black, fontSize = 16.sp)
                    }
                }
                LaunchedEffect(review) { cancel.requestFocus() }
                return
            }
        }
        if (active && drivingPlayer == null) return
        val shape = RoundedCornerShape(24.dp)
        Surface(modifier.padding(12.dp).widthIn(max = 780.dp).carClickable(shape) { press() }, shape = shape,
            color = Color(0xFA090C0F), border = BorderStroke(1.dp, glint.copy(alpha = .32f))) {
            Text(if (session == null) text else "Aura  •  $text  •  Stop", Modifier.padding(20.dp, 14.dp),
                color = glint, fontSize = 17.sp, textAlign = TextAlign.Center)
        }
    }

    @RequiresApi(26)
    private inner class Session(private val mediaOnly: Boolean) : WebSocketListener(), Runnable {
        private val preview = rt.previewActive
        private val protocol = Realtime(mediaOnly, if (mediaOnly) "" else rt.settings.auraVoiceContext, preview,
            drivingSpotify = drivingPlayer?.packageName == SPOTIFY)
        private var matches = emptyList<Record>()
        private val work = CoroutineScope(Dispatchers.Main.immediate)
        val phone = VoicePhone(SystemClock::elapsedRealtime) { tab ->
            val rows = withContext(Dispatchers.IO) { phoneList(rt.context, tab) }
            if (session !== this || !allowed()) throw CancellationException()
            rows
        }

        private var turn: String? = null
        val messages = VoiceMessages(SystemClock::elapsedRealtime).apply { focus(recipient, messageApp) }

        private fun inputContext(thread: InboxThread?) = when {
            mediaOnly -> ""
            thread != null -> thread.replyContext()
            field == VoiceInput.Messages -> "Compose a new message. Ask for missing recipient or text. " +
                (messageApp?.let { "Use only ${if (it == ChatApp.Sms) "SMS via compose_sms" else it.label}." }
                    ?: "Ask which app if unclear.")
            else -> when (field) {
                VoiceInput.Navigation -> "Use dashboard route_search for a spoken place or address."
                VoiceInput.Music -> "Use dashboard music_search for a spoken Spotify query."
                VoiceInput.YouTube -> "Use dashboard youtube_search for a spoken video query."
                VoiceInput.Contacts -> "The user requested contact search. Use phone_contacts for a spoken name."
                VoiceInput.Keypad -> "Use dashboard digits to enter a spoken number without calling."
                else -> ""
            }
        }

        private var configured = false

        private fun configureVoice() {
            val update = protocol.configure(inputContext(recipient), replyOnly = recipient != null)
            if (configured) update.getJSONObject("session").remove("audio")
            configured = true
            if (!socket.send(update.toString())) disconnected()
        }

        fun focusInput() {
            if (mediaOnly || !allowed()) return
            // Never let an in-flight turn from the previous field act on a new recipient.
            if (turn != null || !audioTurn.listening) {
                fail("Voice input changed. Tap GPT again.")
                return
            }
            phone.cancel()
            messages.focus(recipient, messageApp)
            if (configured) configureVoice()
        }

        private fun showPhone(tab: PhoneTab, number: String? = null) {
            rt.ui.dialInput = number
            rt.ui.openPhone = tab
            rt.ui.openApp = AuraApp.Phone.name
        }

        private fun error(reason: String) = JSONObject().put("error", reason)

        // The driving session owns its choices. They never open or reuse a parked shelf.
        private suspend fun spotify(name: String, argument: String): JSONObject {
            val music = rt.ui.music ?: return error("Music unavailable")
            if (!mediaOnly || session !== this || !allowed() || drivingPlayer?.packageName != SPOTIFY)
                return error("Spotify unavailable")
            val previous = matches
            matches = emptyList()
            return try {
                if (name == "spotify_search") {
                    val results = music.searchPlayable(argument)
                    if (session !== this || !allowed()) return error("Player changed")
                    matches = results
                    JSONObject().put("matches", JSONArray(results.mapIndexed { i, t -> "${i + 1}. ${t.name} · ${t.subtitle}" }))
                } else {
                    val track = previous.getOrNull(argument.toInt() - 1) ?: return error("Search first")
                    music.playVoiceMatch(track)
                    JSONObject().put("requested", track.name)
                }
            } catch (e: Exception) {
                error(e.musicMessage())
            }
        }

        private suspend fun appTool(name: String, argument: String): JSONObject = when (name) {
            "spotify_search", "spotify_play" -> spotify(name, argument)
            "end_session" -> { close(); JSONObject() }
            "phone_open" -> {
                phone.cancel()
                showPhone(PhoneTab.valueOf(argument.uppercase()))
                JSONObject().put("opened", argument)
            }
            "phone_contacts" -> phone.lookup(PhoneTab.CONTACTS, argument)
            "phone_recents" -> phone.lookup(PhoneTab.RECENTS, argument)
            "phone_review" -> phone.review(argument).also {
                phone.pending?.let { showPhone(it.tab) }
            }
            else -> dashboard(name, argument)
        }

        private suspend fun dashboard(action: String, value: String): JSONObject {
            if (mediaOnly || !allowed() || session !== this) return error("Unavailable")
            val ui = rt.ui
            val index = (value.toIntOrNull() ?: 0) - 1
            val result = JSONObject()
            when (action) {
                "open" -> {
                    if (value != "Home" && AuraApp.entries.none { it.name == value }) return error("Unknown app")
                    ui.openApp = value
                }
                "digits" -> {
                    phone.cancel()
                    showPhone(PhoneTab.KEYPAD, dialNumber(value) ?: return error("Invalid number"))
                }
                "compose_whatsapp", "compose_sms", "compose_google", "compose_messenger", "compose_slack" -> {
                    val inbox = ui.inbox ?: return error("No inbox")
                    val app = when (action) {
                        "compose_whatsapp" -> ChatApp.WhatsApp
                        "compose_sms" -> ChatApp.Sms
                        "compose_google" -> ChatApp.GoogleMessages
                        "compose_messenger" -> ChatApp.Messenger
                        else -> ChatApp.Slack
                    }
                    ui.openApp = "Messages"
                    return messages.compose(inbox, app, phone.messageContact(value))
                }
                "conversation", "dictate", "draft", "send", "cancel_draft", "clarify" -> {
                    val inbox = ui.inbox ?: return error("No inbox")
                    if (action == "conversation") ui.openApp = "Messages"
                    if (action == "send") messages.contact?.let { contact ->
                        if (!phone.stillSaved(contact) || messages.contact !== contact || ui.inbox !== inbox) {
                            messages.select(null)
                            return error("Contact changed. Look up again.")
                        }
                    }
                    return messages.action(inbox, action, value)
                }
                "music_search", "music_library", "music_choose", "music_like" -> {
                    val music = ui.music ?: return error("Connect Spotify first")
                    ui.openApp = "Music"
                    when (action) {
                        "music_choose" -> music.choose(music.items.getOrNull(index) ?: return error("Choose a current result"))
                        "music_like" -> {
                            if (music.liked == null || music.sending) return error("Save unavailable")
                            music.like()
                        }
                        else -> {
                            val page = if (action == "music_library") {
                                Shelf(librarySections.find { it.name == value } ?: return error("Unknown library"))
                            } else {
                                if (value.isBlank()) return error("Missing query")
                                Shelf(ShelfKind.Search, query = value.take(120))
                            }
                            music.open(page)
                            withTimeoutOrNull(7000) { while (music.loading) delay(100) }
                            if (music.shelf != page || music.loading || music.error != null) return error("Search unavailable")
                            result.put("results", JSONArray(music.items.take(8).map { "${it.name} · ${it.subtitle}" }))
                        }
                    }
                }
                "youtube_search", "youtube_play", "youtube_online", "youtube_close" -> {
                    val video = ui.youtube ?: return error("YouTube unavailable")
                    when (action) {
                        "youtube_close" -> video.close()
                        "youtube_play" -> video.play(video.results().getOrNull(index) ?: return error("Choose a current result"))
                        "youtube_online" -> {
                            if (video.query.isNullOrBlank()) return error("Search first")
                            video.searchOnline()
                        }
                        else -> {
                            if (value.isBlank()) return error("Missing query")
                            ui.openApp = "YouTube"
                            video.browse = true
                            video.query = value.take(200)
                            video.load()
                            withTimeoutOrNull(7000) { while (video.loading) delay(100) }
                            result.put("results", JSONArray(video.results().take(8).map { it.title }))
                        }
                    }
                }
                "eta", "route_search", "route_preview", "route_start", "route_cancel" -> {
                    val trip = navigation ?: return error("Navigation unavailable")
                    if (!rt.settings.auraNavigation) return error("Enable navigation first")
                    when (action) {
                        "eta" -> {
                            val seconds = trip.progress?.durationRemaining?.takeIf {
                                trip.active && trip.status == null && it.isFinite() && it >= 0
                            } ?: return error("No live ETA")
                            val arrival = java.util.Date(System.currentTimeMillis() + (seconds * 1000).toLong())
                            return result.put("minutes", kotlin.math.ceil(seconds / 60).toInt())
                                .put("arrival", android.text.format.DateFormat.getTimeFormat(rt.context).format(arrival))
                        }
                        "route_cancel" -> {
                            trip.dismissPreview()
                            trip.searching = false
                            trip.cancel()
                        }
                        "route_search" -> {
                            if (value.isBlank()) return error("Missing destination")
                            ui.openApp = "Navigation"
                            withTimeoutOrNull(5000) { while (!trip.canRoute) delay(100) }
                            val point = trip.position?.takeIf { trip.canRoute } ?: return error("Location unavailable")
                            val places = try {
                                findPlaces(value.take(100), "${point.longitude()},${point.latitude()}",
                                    rt.context.getString(R.string.mapbox_access_token))
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { return error("Search unavailable") }
                            if (navigation !== trip || !allowed() || !trip.canRoute) return error("Navigation unavailable")
                            trip.dismissPreview()
                            trip.voiceQuery = value.take(100)
                            trip.voicePlaces = places
                            trip.searching = true
                            result.put("results", JSONArray(places.map { "${it.name}, ${it.address}" }))
                        }
                        "route_preview" -> {
                            val place = trip.voicePlaces.getOrNull(index)?.takeIf { trip.searching && trip.canRoute }
                                ?: return error("Search first")
                            trip.previewRoute(place)
                            result.put("confirm_destination", place.name)
                        }
                        "route_start" -> {
                            if (trip.preview?.route == null || !trip.canRoute) return error("Preview a route first")
                            trip.startPreview()
                            trip.searching = false
                        }
                    }
                }
                else -> return error("Unsupported request")
            }
            return result.put("requested", action)
        }

        fun confirm(review: VoicePhone.Review) {
            if (session !== this || phone.pending !== review || !allowed()) return
            work.launch {
                label = "Checking number"
                val number = phone.confirm(review)
                if (number == null) {
                    fail("Caller changed or unavailable. Look up the caller again.")
                    return@launch
                }
                close()
                if (rt.previewActive) {
                    if (!rt.context.openPreviewDialer(number)) rt.notice("Phone", "Couldn’t open the dialer.")
                } else if (!rt.actions.placeCall(number)) rt.notice("Phone", "Couldn’t call. Check phone permissions or use your phone.")
            }
        }

        private val manager = rt.context.getSystemService(AudioManager::class.java)
        private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).setOnAudioFocusChangeListener({ change ->
                if (change < 0 && session === this) close()
            }, main).build()
        private var mic: MicHandle? = null
        private var track: AudioTrack? = null
        private lateinit var socket: WebSocket
        private val pending = ArrayDeque<ByteArray>()
        private var offset = 0
        private val audioTurn = VoiceTurn()
        private var frames = 0
        private var finished = false
        private var responseHasAudio = false
        private var readBack = false
        private val start = SystemClock.elapsedRealtime()
        private var deadline = start + 12_000
        @Volatile private var live = false

        fun connect(key: String) {
            socket = client.newWebSocket(request(key), this)
            main.post(this)
        }

        private fun ready() {
            if (mic != null) return
            if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                fail("Audio focus unavailable.")
                return
            }
            val format = AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            track = AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(9600, AudioTrack.getMinBufferSize(24000, format.channelMask, format.encoding))).build()
            track!!.play()
            live = true
            mic = rt.microphone?.invoke({ bytes, from, length ->
                if (live && audioTurn.listening && (if (preview) rt.previewActive
                    else voiceStatusMatches(rt.ui.vehicle.value.drivingStatus?.value, mediaOnly))) {
                    val pcm = MicRouter.downmixResample(bytes, from, length, 16000, 1, 24000)
                    if (muted) pcm.fill(0)
                    level = microphoneLevel(pcm)
                    val delta = Base64.getEncoder().encodeToString(pcm)
                    if (socket.queueSize() > 128_000 || !socket.send(event("input_audio_buffer.append").put("audio", delta).toString())) {
                        disconnected()
                    }
                }
            }, ::disconnected)
            if (mic == null) fail("Microphone unavailable.") else listen()
        }

        private fun listen() {
            deadline = SystemClock.elapsedRealtime() + 15_000
            label = "Listening"
        }

        private fun disconnected(message: String = "Voice disconnected.") {
            live = false
            main.post { if (session === this) fail(message) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            when (response?.code) {
                401, 403 -> disconnected("Check your OpenAI key and access.")
                429 -> disconnected("OpenAI usage limit reached.")
                else -> disconnected()
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) = disconnected()
        override fun onOpen(webSocket: WebSocket, response: Response) {
            main.post {
                if (session !== this) return@post
                if (!allowed()) close()
                else configureVoice()
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            main.post {
                if (session !== this) return@post
                if (!allowed()) { close(); return@post }
                runCatching { receive(JSONObject(text)) }.onFailure { fail("Voice response unavailable.") }
            }
        }

        private fun receive(e: JSONObject) {
            when (e.getString("type")) {
                "session.updated" -> ready()
                "input_audio_buffer.speech_started" -> {
                    if (!audioTurn.listening) return
                    turn = e.getString("item_id")
                    messages.spoken("")
                    work.coroutineContext.cancelChildren()
                    phone.cancel()
                    listen()
                }
                "input_audio_buffer.speech_stopped" -> {
                    if (turn != e.getString("item_id") || !audioTurn.listening) return
                    audioTurn.stopListening()
                    level = 0f
                    label = "Thinking"
                }
                "input_audio_buffer.committed" -> {
                    if (!mediaOnly || turn != e.getString("item_id")) return
                    turn = null
                    check(socket.send(event("response.create").toString()))
                }
                "conversation.item.input_audio_transcription.completed",
                "conversation.item.input_audio_transcription.failed" -> {
                    if (mediaOnly || turn != e.optString("item_id")) return
                    turn = null
                    val transcript = e.optString("transcript")
                    if (isFarewell(transcript)) { close(); return }
                    messages.spoken(transcript)
                    check(socket.send(protocol.userResponse().toString()))
                }
                "response.created" -> {
                    responseHasAudio = false
                    finished = false
                    protocol.begin(e.getJSONObject("response").getString("id"))
                }
                "response.output_audio.delta" -> if (protocol.accepts(e.getString("response_id"))) {
                    val bytes = Base64.getDecoder().decode(e.getString("delta"))
                    require(bytes.isNotEmpty() && bytes.size % 2 == 0 && frames + bytes.size / 2 <= 24000 * 60)
                    responseHasAudio = true
                    deadline = SystemClock.elapsedRealtime() + 15_000
                    frames += bytes.size / 2
                    pending.addLast(bytes)
                    label = "Speaking"
                }
                "response.done" -> {
                    val result = e.getJSONObject("response")
                    if (!protocol.accepts(result.getString("id"))) return
                    if (result.optString("status") == "failed") { fail("Voice request failed."); return }
                    if (!live) return
                    work.launch {
                        try {
                            val replies = protocol.complete(result, {
                                if (preview) null else VehicleStatus.json(CarData.state.value)?.apply {
                                    remove("model")
                                    remove("passenger")
                                    remove("toll_card_inserted")
                                }?.takeIf { it.length() > 0 }
                            }, ::appTool) { action ->
                                val source = player
                                if (source?.state?.value?.info == null) JSONObject().put("error", "No active player")
                                else if (action == "back_10" || action == "forward_30") {
                                    val delta = if (action == "back_10") -10_000L else 30_000L
                                    if (source.seekBy(delta, SystemClock.elapsedRealtime())) JSONObject().put("requested", action)
                                    else JSONObject().put("error", "Seeking unavailable")
                                } else CarTools.run(rt, "car_media", JSONObject().put("action", action))
                            }
                            if (session !== this@Session || !allowed()) return@launch
                            replies.forEach { check(socket.send(it.toString())) }
                            // A tool preamble and its answer share one turn, including any queued audio.
                            finished = replies.isEmpty()
                            if (finished) {
                                readBack = responseHasAudio && result.optString("status") == "completed"
                                if (frames == 0) audioTurn.playbackEnded(SystemClock.elapsedRealtime())
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            fail("Voice response unavailable.")
                        }
                    }
                }
                "error" -> fail("Realtime request rejected. Check the voice key and account.")
            }
        }

        // Never block input, Back or interruption on a full playback buffer.
        override fun run() {
            if (session !== this) return
            val now = SystemClock.elapsedRealtime()
            if (recipient != null && messages.target?.let { rt.ui.inbox?.currentTarget(it) != true } == true) {
                fail("Conversation changed. Tap GPT in the chat to reply.")
                return
            }
            if (!allowed() || now >= start + 90_000 || now >= deadline || phone.pending?.let { now >= it.expires } == true) {
                if (mic == null && allowed()) fail("Voice connection timed out.") else close()
                return
            }
            messages.expireDraft()
            val out = track
            if (out != null && frames > 0) {
                val bytes = pending.firstOrNull()
                if (bytes != null) {
                    val n = out.write(bytes, offset, bytes.size - offset, AudioTrack.WRITE_NON_BLOCKING)
                    if (n < 0) { fail("Audio playback failed."); return }
                    if (n > 0) deadline = now + 15_000
                    offset += n
                    if (offset == bytes.size) { pending.removeFirst(); offset = 0 }
                } else if (finished && out.playbackHeadPosition >= frames) {
                    if (readBack) messages.readBackFinished()
                    out.pause()
                    out.flush()
                    out.play()
                    frames = 0
                    audioTurn.playbackEnded(now)
                }
            }
            if (audioTurn.resume(now)) {
                if (recipient != null && messages.target == null) {
                    close()
                    return
                }
                listen()
            }
            main.postDelayed(this, if (pending.isEmpty()) 50 else 10)
        }

        fun release() {
            live = false
            work.cancel()
            phone.cancel()
            rt.ui.openPhone = null
            rt.ui.dialInput = null
            rt.ui.openApp = null
            main.removeCallbacks(this)
            if (::socket.isInitialized) socket.cancel()
            mic?.close()
            track?.release()
            manager.abandonAudioFocusRequest(focus)
        }
    }

    private companion object {
        val client by lazy { OkHttpClient.Builder().pingInterval(5, TimeUnit.SECONDS).build() }
    }
}

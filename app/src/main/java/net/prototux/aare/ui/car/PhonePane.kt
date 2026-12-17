package net.prototux.aare.ui.car

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.prototux.aare.R

// Aura, 2026-12-16. Directory snapshots only live while the parked Phone pane is visible.
private val secondaryText = Color(0xFFB5B8BD)
private val hairline = Color(0x16FFFFFF)
private val phoneBackground = Brush.linearGradient(listOf(Color(0xFF191C20), Color(0xFF101317), Color(0xFF111113)))
private val keypadLetters = listOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", "")

internal fun Context.openPreviewDialer(number: String) = runCatching {
    startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
}.isSuccess

@Composable
internal fun PhonePane(state: CarUiState, actions: CarActions?) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(PhoneTab.RECENTS) }
    val call = state.call
    var digits by remember(call) { mutableStateOf("") }
    var selection by remember(call) { mutableStateOf<Callee?>(null) }
    var feedback by remember(call) { mutableStateOf("") }
    var submitting by remember(call) { mutableStateOf(false) }
    LaunchedEffect(feedback) {
        if (feedback.isNotEmpty()) {
            delay(3000)
            feedback = ""
            submitting = false
        }
    }
    fun edit(number: String) {
        digits = number
        selection = null
    }
    LaunchedEffect(state.dialInput, state.openPhone) {
        val number = state.dialInput
        tab = if (number != null) PhoneTab.KEYPAD else state.openPhone ?: return@LaunchedEffect
        state.dialInput = null
        state.openPhone = null
        edit(number.orEmpty())
    }
    fun dial() {
        val number = dialNumber(digits) ?: return
        if (submitting || state.call != null) return
        if (actions == null) {
            // Preview has no projection session. Leave confirmation and call ownership to the dialer.
            if (!context.openPreviewDialer(number)) feedback = "No phone app available"
        } else if (!context.phoneAccess(Manifest.permission.CALL_PHONE) ||
            !context.phoneAccess(Manifest.permission.READ_PHONE_STATE)) {
            feedback = "Allow calls in Aura’s Dashboard settings"
        } else if (actions.placeCall(number)) {
            submitting = true
            feedback = "Calling…"
            edit("")
        } else feedback = "Couldn’t call. Use your phone."
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(phoneBackground)) {
        val wide = maxWidth >= 540.dp
        val scale = minOf(maxWidth / (if (wide) 810 else 375), maxHeight / 550).coerceIn(.8.dp, 1.65.dp)
        if (call != null) {
            ActiveCall(state, actions, call, scale)
            return@BoxWithConstraints
        }
        // Keep the selected directory tab when a compact pane shows its keypad.
        val current = when {
            digits.isNotEmpty() && !wide -> PhoneTab.KEYPAD
            wide && tab == PhoneTab.KEYPAD -> PhoneTab.RECENTS
            else -> tab
        }
        fun back() {
            edit("")
            if (tab == PhoneTab.KEYPAD) tab = PhoneTab.RECENTS
        }
        BackHandler(digits.isNotEmpty() || current == PhoneTab.KEYPAD, onBack = ::back)
        if (current == PhoneTab.KEYPAD) {
            DialPad(selection, digits, feedback, submitting, scale, ::edit, ::dial, ::back)
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxSize().padding(horizontal = scale * 19, vertical = scale * 8)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(scale * 18)) {
                        for (item in PhoneTab.entries) {
                            if (wide && item == PhoneTab.KEYPAD) continue
                            val active = current == item
                            val color by animateColorAsState(if (active) glint else secondaryText, label = "Phone tab")
                            val indicator by animateDpAsState(if (active) scale * 32 else 0.dp, tween(250), label = "Selected")
                            Box(Modifier.height((scale * 62).coerceAtLeast(48.dp)).widthIn(min = 48.dp)
                                .carClickable(demoCard) { tab = item; edit(""); if (item == PhoneTab.KEYPAD) state.voice?.input(VoiceInput.Keypad, automatic = true) }, contentAlignment = Alignment.Center) {
                                Text(stringResource(item.labelRes), color = color, fontSize = (scale.value * 20).sp,
                                    fontWeight = FontWeight.Medium)
                                Spacer(Modifier.align(Alignment.BottomCenter).width(indicator).height(2.dp).background(glint))
                            }
                        }
                    }
                    VoiceButton("Search contacts by voice") { state.voice?.input(VoiceInput.Contacts) }
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(hairline))
                key(current) {
                    PhoneList(current, selection, scale) {
                        selection = it
                        digits = it.number
                    }
                }
            }
            if (wide) Spacer(Modifier.padding(horizontal = scale * 18, vertical = scale * 22)
                .fillMaxHeight().width(1.dp).background(hairline))
            if (wide) Box(Modifier.fillMaxHeight().fillMaxWidth(.42f)) {
                DialPad(selection, digits, feedback, submitting, scale, ::edit, ::dial)
            }
        }
    }
}

@Composable
private fun PhoneList(tab: PhoneTab, selected: Callee?, unit: Dp, choose: (Callee) -> Unit) {
    val context = LocalContext.current
    val history = tab == PhoneTab.RECENTS
    val permission = if (history) Manifest.permission.READ_CALL_LOG else Manifest.permission.READ_CONTACTS
    val permitted = context.phoneAccess(permission)
    var version by remember { mutableIntStateOf(0) }
    if (permitted) DisposableEffect(context, tab) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { version++ }
        }
        if (history) runCatching { resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer) }
        if (context.phoneAccess(Manifest.permission.READ_CONTACTS)) runCatching {
            resolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer)
        }
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    var loading by remember(permitted) { mutableStateOf(permitted) }
    val entries by produceState<List<Callee>?>(null, version, permitted) {
        value = if (!permitted) null else withContext(Dispatchers.IO) {
            phoneList(context, tab)
        }
        loading = false
    }
    val rows = entries.takeIf { permitted }
    if (rows.isNullOrEmpty()) {
        val title = when {
            loading -> "Loading…"
            rows == null -> if (history) "Call history unavailable" else "Contacts unavailable"
            history -> "No recent calls"
            else -> "No phone numbers"
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Icon(if (history) Icons.Rounded.History else Icons.Rounded.Contacts, null, Modifier.size(unit * 38), glint)
            Text(title, color = Color.White, fontSize = (unit.value * 21).sp, textAlign = TextAlign.Center)
            if (!loading && rows == null) Text("On your phone, open Aura › Dashboard › Phone",
                color = secondaryText, textAlign = TextAlign.Center, fontSize = (unit.value * 17).sp)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { row ->
            val name = row.name.ifBlank { row.number }
            val available = dialNumber(row.number) != null
            val missed = row.type == CallLog.Calls.MISSED_TYPE
            val ink = if (missed) coral else Color.White
            val bg by animateColorAsState(if (selected === row) glint.copy(.08f) else Color.Transparent, label = "Number")
            Row(Modifier.fillMaxWidth().heightIn(min = unit * 82).background(bg, demoCard)
                .carClickable(demoCard, enabled = available) { choose(row) }.padding(horizontal = 4.dp, vertical = unit * 10),
                verticalAlignment = Alignment.CenterVertically) {
                key(row.photoId) { Portrait(row, unit) }
                Spacer(Modifier.width(unit * 14))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(unit * 4)) {
                    Text(name, color = ink, fontSize = (unit.value * 21).sp, lineHeight = (unit.value * 26).sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 6)) {
                        if (history) Icon(when (row.type) {
                            CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Rounded.CallMade
                            CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Rounded.CallReceived
                            else -> Icons.AutoMirrored.Rounded.CallMissed
                        }, null, Modifier.size(unit * 16), if (missed) coral else glint)
                        Text(if (history) callDirection(row.type) else row.detail,
                            color = if (missed) coral else secondaryText, fontSize = (unit.value * 16).sp, lineHeight = (unit.value * 20).sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (history) Text(row.detail, Modifier.widthIn(max = unit * 102).padding(start = 4.dp),
                    color = secondaryText, fontSize = (unit.value * 16).sp, lineHeight = (unit.value * 20).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (available) Icon(painterResource(R.drawable.aura_phone), "Review number",
                    Modifier.padding(start = unit * 15).size(unit * 23), glint)
            }
            Spacer(Modifier.padding(start = unit * 65).fillMaxWidth().height(1.dp).background(hairline))
        }
    }
}

@Composable
private fun Portrait(row: Callee, unit: Dp) {
    val context = LocalContext.current
    val photo by produceState<android.graphics.Bitmap?>(null, row.photoId) {
        if (row.photoId > 0) value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, row.photoId)
                context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Photo.PHOTO), null, null, null)
                    ?.use { c ->
                        if (!c.moveToFirst()) return@use null
                        val bytes = c.getBlob(0) ?: return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
            }.getOrNull()
        }
    }
    Box(Modifier.size(unit * 48).clip(CircleShape).background(glint.copy(.1f)), contentAlignment = Alignment.Center) {
        val image = photo
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (row.name.isBlank() || row.number.isBlank()) Icon(Icons.Rounded.Person, null, Modifier.size(unit * 24), glint)
        else Text(initials(row.name), color = glint, fontSize = (unit.value * 17).sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DialPad(selected: Callee?, digits: String, feedback: String, submitting: Boolean, unit: Dp,
                    edit: (String) -> Unit, dial: () -> Unit, back: (() -> Unit)? = null) {
    val voice = LocalVoice.current
    val valid = dialNumber(digits) != null
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val header = minOf(unit * 90, maxHeight - 244.dp).coerceAtLeast(52.dp)
        val height = ((maxHeight - header - 3.dp) / 5).coerceIn(48.dp, unit * 82)
        Column(Modifier.widthIn(max = unit * 350).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().heightIn(min = header), contentAlignment = Alignment.Center) {
                if (back != null) Box(Modifier.align(Alignment.CenterStart).size(48.dp).carClickable(CircleShape, onClick = back),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to list", tint = glint)
                }
                Column(Modifier.padding(horizontal = if (back == null) 0.dp else 46.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val title = when {
                        feedback.isNotEmpty() -> feedback
                        digits.isNotEmpty() && !valid && digits != "+" -> "Use your phone for service codes"
                        else -> selected?.name.orEmpty()
                    }
                    if (title.isNotBlank()) Text(title, color = glint, fontSize = (unit.value * 18).sp,
                        lineHeight = (unit.value * 23).sp, textAlign = TextAlign.Center,
                        maxLines = if (feedback.isEmpty()) 1 else 2, overflow = TextOverflow.Ellipsis)
                    Text(digits.ifBlank { "Keypad" }, Modifier.padding(8.dp), color = Color.White, textAlign = TextAlign.Center,
                        fontSize = (unit.value * (if (digits.length > 14) 19 else 27)).sp,
                        lineHeight = (unit.value * 32).sp, fontWeight = FontWeight.Light)
                }
            }
            for (r in 0..3) Row {
                for (i in r * 3 until (r + 1) * 3) {
                    val symbol = "123456789*0#"[i].toString()
                    val letters = keypadLetters[i]
                    Column(Modifier.weight(1f).height(height).carClickable(CircleShape,
                        onLongClick = if (symbol == "0" && digits.isEmpty()) ({ edit("+") }) else null,
                        onLongClickLabel = "International prefix") {
                        if (digits.length < 21) edit(digits + symbol)
                    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(symbol, color = Color.White, fontSize = (unit.value * 29).sp, lineHeight = (unit.value * 33).sp, fontWeight = FontWeight.Light)
                        Text(letters, color = glint, fontSize = (unit.value * 12).sp, lineHeight = (unit.value * 15).sp,
                            letterSpacing = 2.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    VoiceButton("Enter number by voice") { voice?.input(VoiceInput.Keypad) }
                }
                Box(Modifier.weight(1f).fillMaxHeight()
                    .semantics { contentDescription = "Call $digits" }
                    .carClickable(CircleShape, enabled = valid && !submitting, onClick = dial)
                    .padding(vertical = 3.dp).background(glint.copy(if (valid) .16f else .045f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.aura_phone), null, Modifier.size(unit * 32),
                        if (valid) glint else secondaryText.copy(.5f))
                }
                Box(Modifier.weight(1f).fillMaxHeight().carClickable(CircleShape, enabled = digits.isNotEmpty(),
                    onLongClick = { edit("") }, onLongClickLabel = "Clear number") { edit(digits.dropLast(1)) },
                    contentAlignment = Alignment.Center) {
                    if (digits.isNotEmpty()) Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete", Modifier.size(unit * 25), glint)
                }
            }
        }
    }
}

@Composable
private fun ActiveCall(state: CarUiState, actions: CarActions?, call: CarCall, unit: Dp) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(unit * 14, Alignment.CenterVertically)) {
        CallerAvatar(call, Modifier.size(unit * 110))
        Text(call.name, color = Color.White, fontSize = (unit.value * 34).sp)
        val status = callStatus(call)
        if (status.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!call.ringing) PlaybackBars(!call.muted, unit)
            Text(status, color = glint, fontSize = (unit.value * 20).sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(unit * 20)) { CallControls(state, actions, unit) }
        if (!LocalContext.current.phoneAccess(Manifest.permission.ANSWER_PHONE_CALLS))
            Text("Manage calls on your phone", color = secondaryText)
    }
}

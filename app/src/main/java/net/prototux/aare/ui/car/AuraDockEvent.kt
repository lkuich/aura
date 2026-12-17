package net.prototux.aare.ui.car

import android.os.SystemClock
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.prototux.aare.R
import net.prototux.aare.car.Calls
import net.prototux.aare.media.formatTime

// Aura, 2026-12-16. The dock and Phone share call controls while parked.
internal val glint = Color(0xFFF4D6A5)
internal val coral = Color(0xFFFFA693)

@Composable
private fun Modifier.pulse(enabled: Boolean): Modifier {
    if (!enabled) return this
    val phase = rememberInfiniteTransition(label = "Arrival").animateFloat(0f, 1f,
        infiniteRepeatable(tween(2300, easing = LinearOutSlowInEasing)), label = "Ripple")
    return drawBehind {
        drawCircle(glint, size.minDimension * (.51f + phase.value * .39f),
            alpha = .62f * (1 - phase.value), style = Stroke(1.dp.toPx()))
    }
}

@Composable
internal fun SignalIcon(app: ChatApp?, unit: Dp, arriving: Boolean, description: String?) {
    val icon = when (app) {
        ChatApp.WhatsApp -> R.drawable.aura_whatsapp
        ChatApp.GoogleMessages -> R.drawable.aura_message_square
        ChatApp.Messenger -> R.drawable.aura_messenger
        ChatApp.Slack -> R.drawable.aura_slack
        ChatApp.Sms, null -> R.drawable.aura_message_circle_more
    }
    Icon(painterResource(icon), description, Modifier.size((unit * 42).coerceAtLeast(24.dp)).pulse(arriving), tint = glint)
}

@Composable
internal fun DockEvent(state: CarUiState, actions: CarActions?, notice: CarNotice?, thread: InboxThread?,
                       message: (InboxThread) -> Unit, phone: () -> Unit) {
    val call = state.call
    val inCall = call != null
    val ringing = call?.ringing == true
    val source = notice?.message
    var details by remember(notice?.key, inCall) { mutableStateOf(false) }
    BackHandler(details) { details = false }
    val title = call?.name ?: notice?.title ?: return
    val arrival = remember(inCall, ringing, notice?.key) { Animatable(0f) }
    LaunchedEffect(arrival) { arrival.animateTo(1f, tween(450, easing = LinearOutSlowInEasing)) }
    val trace = remember { Brush.horizontalGradient(0f to Color.Transparent, .23f to glint.copy(.74f), 1f to Color.Transparent) }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
        alpha = arrival.value
        translationY = (1 - arrival.value) * size.height * .1f
    }.drawBehind { drawRect(trace, size = Size(size.width * arrival.value, 1.dp.toPx())) }) {
        val unit = minOf(maxWidth / 432, maxHeight / 116).coerceAtLeast(.53.dp)
        val tap = (unit * 80).coerceAtLeast(48.dp)
        val glyph = (unit * 28).coerceAtLeast(20.dp)
        val target = Modifier.size(tap, (unit * 90).coerceAtLeast(48.dp))
        val caption = (unit.value * 22).coerceAtLeast(13f).sp
        val heading = (unit.value * 28).coerceAtLeast(16f).sp
        val primary: () -> Unit = when {
            inCall -> phone
            thread != null -> ({ message(thread) })
            else -> ({ details = !details })
        }
        Row(Modifier.fillMaxSize().padding(end = if (source != null) unit * 52 else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            if (details && notice != null) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (source == null || notice.actions.isEmpty()) {
                        Text(notice.text.ifBlank { title }, Modifier.widthIn(max = this@BoxWithConstraints.maxWidth.minus(tap).coerceAtLeast(0.dp))
                            .carClickable(CircleShape) { details = false }, color = Color.White,
                            fontSize = caption, lineHeight = caption * 1.2f, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    for ((label, run) in notice.actions) {
                        Box(Modifier.heightIn(min = 48.dp).carClickable(CircleShape) {
                            run()
                            actions?.dismissNotice(notice)
                        }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = glint, fontSize = caption, maxLines = 1)
                        }
                    }
                }
            } else Row(Modifier.weight(1f).fillMaxHeight()
                .carClickable(CircleShape, onClick = primary,
                    onLongClick = if (!inCall && thread != null) ({ details = true }) else null,
                    onLongClickLabel = "Message actions")
                .padding(start = unit * 18), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(unit * 17)) {
                when {
                    ringing -> CallerAvatar(call, Modifier.size(unit * 52).pulse(true))
                    inCall -> Box(Modifier.size(unit * 42), contentAlignment = Alignment.Center) { PlaybackBars(!call.muted, unit) }
                    source != null -> SignalIcon(messagingApps[source.packageName], unit, false, null)
                    notice?.icon != null -> Image(notice.icon.asImageBitmap(), null, Modifier.size(glyph).clip(CircleShape))
                }
                Column(verticalArrangement = Arrangement.spacedBy(unit * 4)) {
                    Text(title, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color.White,
                        fontWeight = FontWeight.Medium, fontSize = heading, lineHeight = heading * 1.12f,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subtitle = if (inCall) callStatus(call) else thread?.app?.label ?: notice?.text.orEmpty()
                    if (subtitle.isNotBlank()) Text(subtitle, color = glint, fontSize = caption,
                        lineHeight = caption * 1.15f, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (inCall) CallControls(state, actions, unit)
            else if (notice != null) Box(target.carClickable(CircleShape) { actions?.dismissNotice(notice) },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, stringResource(R.string.common_dismiss), Modifier.size(glyph), Color(0xAAFFFFFF))
            }
        }
    }
}

@Composable
internal fun CallerAvatar(call: CarCall, modifier: Modifier) {
    val avatar = modifier.clip(CircleShape)
    if (call.photo != null) Image(call.photo.asImageBitmap(), null, avatar, contentScale = ContentScale.Crop)
    else Box(avatar.background(Color(0x22EFD5AA)), contentAlignment = Alignment.Center) {
        if (call.name == stringResource(R.string.phone_incoming_call) || call.name == stringResource(R.string.phone_call_fallback_name))
            Icon(painterResource(R.drawable.aura_phone), null, Modifier.fillMaxSize(.46f), glint)
        else BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(initials(call.name), fontSize = (maxHeight.value * .36f).sp, color = glint, maxLines = 1)
        }
    }
}

@Composable
internal fun callStatus(call: CarCall): String {
    if (call.ringing) return stringResource(R.string.phone_incoming_call).takeUnless { it == call.name }.orEmpty()
    val started = call.sinceMs
    val elapsed by produceState(0L, started) {
        while (true) {
            value = SystemClock.elapsedRealtime() - started
            delay(1000 - value % 1000)
        }
    }
    return (if (call.muted) "Muted · " else "") + formatTime(elapsed)
}

@Composable
internal fun CallControls(state: CarUiState, actions: CarActions?, unit: Dp) {
    val call = state.call ?: return
    val ringing = call.ringing
    val muted = call.muted
    val canManage = LocalContext.current.phoneAccess(android.Manifest.permission.ANSWER_PHONE_CALLS)
    val target = Modifier.size((unit * 80).coerceAtLeast(48.dp), (unit * 90).coerceAtLeast(48.dp))
    val glyph = (unit * 36).coerceAtLeast(23.dp)
    if (ringing && canManage) {
        Box(target.carClickable(CircleShape) {
            if (state.call === call) actions?.answerCall()
        }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.aura_phone), stringResource(R.string.phone_action_answer), Modifier.size(glyph), glint)
        }
    } else if (call.mute != null) {
        Box(target.carClickable(CircleShape) {
            actions?.toggleCallMute(call)
        }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.aura_mic), if (muted) "Unmute" else "Mute", Modifier.size(glyph),
                if (muted) glint else Color.White)
            if (muted) Spacer(Modifier.rotate(-45f).size(2.dp, glyph).background(glint))
        }
    }
    if (canManage && Calls.canEnd) Box(target.carClickable(CircleShape) {
        if (state.call === call) actions?.endCall()
    }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.aura_phone),
            stringResource(if (ringing) R.string.phone_action_decline else R.string.phone_action_hang_up),
            Modifier.size(glyph).rotate(135f), coral)
    }
}

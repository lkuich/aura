package net.prototux.aare.ui.car

import android.graphics.BitmapFactory
import net.prototux.aare.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Aura, 2026-12-16. Shared parked demo controls and local prototype artwork.
internal val demoGold = Color(0xFFEFD5AA)
internal val demoCard = RoundedCornerShape(16.dp)
internal val demoGlass = Color(0x16FFFFFF)

@Composable
internal fun DemoLabel(value: String, modifier: Modifier = Modifier, small: Boolean = false,
                       color: Color = if (small) Color(0xFFBDC3CA) else Color.White) {
    Text(value, modifier, color, fontSize = if (small) 14.sp else 18.sp, maxLines = 1,
        fontWeight = if (small) FontWeight.Normal else FontWeight.Medium, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun DemoImage(name: String, modifier: Modifier) {
    val assets = LocalContext.current.assets
    val bitmap by produceState<android.graphics.Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            runCatching { assets.open("$name.jpg").use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    Box(modifier.background(demoGlass)) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
internal fun DemoButton(text: String, accent: Color = demoGold, compact: Boolean = false, action: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).background(demoGlass, CircleShape).carClickable(CircleShape, onClick = action)
        .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        if (compact) Text(text, color = accent, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
        else DemoLabel(text, color = accent)
    }
}

@Composable
internal fun DemoTabs(options: List<String>, active: String, select: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        options.forEach { tab ->
            Column(Modifier.carClickable(demoCard) { select(tab) }.height(48.dp),
                verticalArrangement = Arrangement.Center) {
                DemoLabel(tab, color = if (tab == active) demoGold else Color.LightGray)
                Spacer(Modifier.padding(top = 5.dp).size(36.dp, 2.dp)
                    .background(if (tab == active) demoGold else Color.Transparent))
            }
        }
    }
}

@Composable
internal fun MessagePreview(thread: InboxThread, selected: Boolean = false, open: () -> Unit) {
    val surface = when {
        selected -> Modifier.background(demoGold.copy(alpha = .10f), demoCard)
            .border(1.dp, demoGold.copy(alpha = .24f), demoCard)
        else -> Modifier
    }
    val last = thread.messages.last()
    Row(surface.fillMaxWidth().carClickable(demoCard, onClick = open)
        .semantics { if (thread.unread) stateDescription = "Unread" }
        .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val icon = painterResource(thread.app.icon)
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (thread.photo.isEmpty()) {
                Image(icon, null, Modifier.size(44.dp))
            } else {
                DemoImage(thread.photo, Modifier.fillMaxSize().clip(CircleShape))
                Image(icon, null, Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp)
                    .size(28.dp).background(Color(0xFF141820), CircleShape).padding(2.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DemoLabel(thread.title, Modifier.weight(1f))
                if (thread.unread) Spacer(Modifier.padding(end = 6.dp).size(7.dp).background(demoGold, CircleShape))
                DemoLabel(last.time, small = true)
            }
            DemoLabel(thread.source, small = true, color = demoGold)
            DemoLabel(last.preview, small = true)
        }
    }
}

@Composable
private fun EmptyInbox(inbox: AuraInbox) {
    val (title, detail) = when {
        inbox.smsStatus == InboxStatus.Unavailable -> "SMS history unavailable" to
            "Check Aura’s SMS permission on your phone, then try again."
        inbox.status == InboxStatus.Connecting || inbox.smsStatus == InboxStatus.Connecting ->
            "Checking messages…" to ""
        inbox.status == InboxStatus.Connected -> "No new messages" to
            if (inbox.smsStatus == null) "New messages appear while notifications are active. For older texts, turn on Recent SMS history in Aura’s Dashboard."
            else "No recent SMS texts or active message notifications on your phone."
        inbox.status == InboxStatus.AccessRequired -> "Allow notification access" to
            "On your phone, open Aura’s Dashboard and select Manage notification access. Then turn on Aura."
        else -> "Messages unavailable" to
            "Aura couldn’t read your phone’s notifications. Check notification access on your phone."
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            messagingApps.values.forEach { app ->
                Image(painterResource(app.icon), app.label, Modifier.size(40.dp))
            }
        }
        Text(title, Modifier.padding(top = 18.dp), color = Color.White, fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp, lineHeight = 29.sp, textAlign = TextAlign.Center)
        if (detail.isNotEmpty()) Text(detail, Modifier.widthIn(max = 380.dp).padding(top = 8.dp),
            color = Color(0xFFBDC3CA), fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
        if (inbox.status == InboxStatus.Unavailable || inbox.smsStatus == InboxStatus.Unavailable) {
            Spacer(Modifier.height(12.dp))
            DemoButton("Try again", action = inbox.retry)
        }
    }
}

@Composable
internal fun ConversationPane(inbox: AuraInbox) {
    val items = remember(inbox) { derivedStateOf { inbox.recent } }.value
    val thread = (inbox.threads + inbox.history).find { it.id == inbox.selected }
    val voice = LocalVoice.current
    var showApps by remember(inbox, inbox.selected) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF141820)).padding(horizontal = 12.dp, vertical = 6.dp)) {
        val wide = maxWidth >= 670.dp
        if (showApps) {
            MessageApps(inbox) { showApps = false }
            return@BoxWithConstraints
        }
        BackHandler(enabled = thread != null, onBack = inbox::back)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (wide || thread == null) {
                Column(Modifier.then(if (wide && thread != null) Modifier.width(294.dp) else Modifier.fillMaxWidth())) {
                    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoLabel(if (inbox.live) "Inbox" else "Samples", Modifier.weight(1f))
                        if (thread == null) {
                            Box(Modifier.size(48.dp).background(demoGlass, CircleShape)
                                .carClickable(CircleShape) { showApps = true }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Apps, "Messaging apps", tint = Color.White)
                            }
                            ComposeButton { voice?.compose() }
                        }
                    }
                    HorizontalDivider(color = demoGlass)
                    if (items.isEmpty()) EmptyInbox(inbox)
                    else Column(Modifier.verticalScroll(rememberScrollState())) {
                        items.forEach { item ->
                            MessagePreview(item, item.id == thread?.id) { inbox.open(item.id) }
                        }
                    }
                }
            }
            if (thread != null) key(thread.id) {
                if (wide) VerticalDivider(color = demoGlass)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).carClickable(CircleShape, onClick = inbox::back),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Messages", tint = Color.White)
                        }
                        Image(painterResource(thread.app.icon), null, Modifier.size(28.dp))
                        DemoLabel(thread.title, Modifier.weight(1f, fill = false).padding(horizontal = 8.dp))
                        DemoLabel(thread.source, Modifier.widthIn(max = 140.dp), small = true, color = demoGold)
                        if (!inbox.live) DemoLabel(" · Demo", small = true, color = demoGold)
                    }
                    HorizontalDivider(color = demoGlass)
                    val scroll = rememberScrollState()
                    val canReply = inbox.currentTarget(thread)
                    val draft = if (canReply) voice?.draftFor(thread) else null
                    LaunchedEffect(thread.messages, draft) { scroll.scrollTo(scroll.maxValue) }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            thread.messages.forEachIndexed { index, line ->
                                MessageBubble(line, besideReply = canReply && draft == null && index == thread.messages.lastIndex)
                            }
                            if (draft != null) MessageBubble(InboxLine(draft, "Draft", mine = true), besideReply = true)
                        }
                        if (canReply) {
                            VoiceButton(if (thread.app == ChatApp.Sms) "Dictate SMS" else "Reply by voice",
                                Modifier.align(Alignment.BottomEnd)) { voice?.compose(thread = thread) }
                        }
                    }
                    if (!canReply && !thread.messages.last().submitted) {
                        DemoLabel("Replies unavailable",
                            Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp), small = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.MessageBubble(line: InboxLine, besideReply: Boolean) {
    val ink = if (line.mine) Color(0xFF191713) else Color.White
    Column(Modifier.align(if (line.mine) Alignment.End else Alignment.Start)
        .padding(start = if (line.mine) 28.dp else 0.dp, end = when {
            besideReply -> 56.dp
            line.mine -> 0.dp
            else -> 28.dp
        })
        .background(if (line.mine) Color(0xFFD9C4A2) else Color(0xFF272D33), demoCard)
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        line.sender?.let {
            Text(it, color = demoGold, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(line.text, color = ink, fontSize = 18.sp, lineHeight = 24.sp)
        Text(line.time, Modifier.align(Alignment.End), color = ink.copy(alpha = .72f), fontSize = 14.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun ComposeButton(action: () -> Unit) {
    Row(Modifier.height(48.dp).background(demoGold, CircleShape).carClickable(CircleShape, onClick = action)
        .padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        val ink = Color(0xFF201B14)
        Icon(painterResource(R.drawable.aura_mic), null, Modifier.size(22.dp), tint = ink)
        Text("Compose", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1)
    }
}

@Composable
private fun MessageApps(inbox: AuraInbox, back: () -> Unit) {
    val voice = LocalVoice.current
    var failed by remember { mutableStateOf<ChatApp?>(null) }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(48.dp).carClickable(CircleShape, onClick = back), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Messages", tint = Color.White)
            }
            DemoLabel("Messaging apps")
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (app in ChatApp.entries) {
                if (app == ChatApp.Sms && !inbox.live) continue
                val name = if (app == ChatApp.Sms) "SMS" else app.label
                Row(Modifier.fillMaxWidth().background(demoGlass, demoCard),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).carClickable(demoCard) {
                        back()
                        voice?.compose(app)
                    }.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(app.icon), null, Modifier.size(34.dp))
                        Column(Modifier.weight(1f)) {
                            DemoLabel(name)
                            DemoLabel(when {
                                failed == app -> "App unavailable"
                                !inbox.live -> "Sample"
                                app == ChatApp.Sms -> "Finish on phone"
                                else -> inbox.appStatus(app)
                            }, small = true)
                        }
                        Icon(painterResource(R.drawable.aura_mic), "Compose with $name by voice",
                            Modifier.size(24.dp), tint = demoGold)
                    }
                    if (inbox.live && app != ChatApp.Sms) {
                        VerticalDivider(Modifier.height(28.dp), color = demoGlass)
                        Box(Modifier.size(56.dp).carClickable(CircleShape) {
                            failed = if (inbox.openOnPhone(app)) null else app
                        }, contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open $name on phone", tint = Color.LightGray)
                        }
                    }
                }
            }
        }
    }
}

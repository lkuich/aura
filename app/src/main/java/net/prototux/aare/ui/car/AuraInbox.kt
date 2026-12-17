package net.prototux.aare.ui.car

import androidx.annotation.DrawableRes
import androidx.car.app.messaging.model.ConversationItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.prototux.aare.R
import net.prototux.aare.notify.Conversation

// Aura, 2026-12-16. Keep source identities separate even when message previews overlap.
internal enum class ChatApp(val packageName: String, val label: String, @DrawableRes val icon: Int) {
    GoogleMessages("com.google.android.apps.messaging", "Google Messages", R.drawable.ic_chat_google_messages),
    WhatsApp("com.whatsapp", "WhatsApp", R.drawable.ic_chat_whatsapp),
    Messenger("com.facebook.orca", "Facebook Messenger", R.drawable.ic_chat_messenger),
    Slack("com.Slack", "Slack", R.drawable.ic_chat_slack),
    Sms("", "SMS history", R.drawable.aura_message_circle_more),
}

internal const val RECENT_MESSAGES = 5
internal val messagingApps = (ChatApp.entries - ChatApp.Sms).associateBy { it.packageName }
internal fun validReply(text: String) =
    text.isNotBlank() && text.length <= 500 && !text.any(Char::isISOControl)


internal data class InboxLine(val text: String, val time: String, val mine: Boolean = false, val sender: String? = null, val timeMs: Long = 0,
    val submitted: Boolean = false) {
    val preview: String get() = if (sender == null) text else "$sender: $text"
}

internal data class InboxThread(
    val id: String,
    val title: String,
    val app: ChatApp,
    val messages: List<InboxLine>,
    val photo: String = "",
    val transport: String? = null,
    val unread: Boolean = true,
    val notification: Conversation? = null,
    val conversation: ConversationItem? = null,
    val canReply: Boolean = notification?.canQuickReply ?: true,
    val address: String? = null,
    val group: Boolean = notification?.group == true,
) {
    val sourceMessages get() = messages.filterNot { it.submitted }
    val source get() = when {
        conversation != null -> "${app.label} · App"
        transport != null -> "${app.label} · $transport"
        else -> app.label
    }
}

internal enum class InboxStatus { Connecting, AccessRequired, Unavailable, Connected }

internal class AuraInbox(
    val live: Boolean,
    smsEnabled: Boolean = false,
    val retry: () -> Unit = {},
    private val openApp: (ChatApp) -> Boolean = { false },
    private val handoff: (ChatApp, String?, String) -> Boolean = { _, _, _ -> false },
    private val deliver: (InboxThread, String) -> Boolean,
) {
    private var alerts by mutableStateOf(if (live) emptyList() else samples())
    private var direct by mutableStateOf<List<InboxThread>>(emptyList(), androidx.compose.runtime.referentialEqualityPolicy())
    val threads get() = alerts + direct
    fun appStatus(app: ChatApp) = when {
        direct.any { it.app == app } -> "App conversations"
        alerts.any { it.app == app && it.notification != null } -> "Notifications only"
        else -> "No shared conversations"
    }
    val replyTargets get() = threads.filter { thread ->
        thread.canReply && (thread.conversation != null || direct.none { thread.overlaps(it) })
    }
    var status by mutableStateOf(if (live) InboxStatus.Connecting else InboxStatus.Connected)
        private set
    var smsStatus by mutableStateOf(if (smsEnabled && live) InboxStatus.Connecting else null)
        private set
    var history by mutableStateOf(emptyList<InboxThread>())
        private set
    private var closed = false
    val access get() = !closed && (status == InboxStatus.Connected || direct.isNotEmpty())

    fun openOnPhone(app: ChatApp) = live && !closed && app != ChatApp.Sms && openApp(app)

    fun openDraft(app: ChatApp, address: String?, text: String): Boolean =
        live && !closed && validReply(text) && (address == null || dialNumber(address) != null) && handoff(app, address, text)

    var selected by mutableStateOf<String?>(null)
        private set
    var previews by mutableStateOf(true)
    val unread get() = threads.count { it.unread }

    // One preview per provider thread. Display names alone cannot identify a recipient.
    val recent: List<InboxThread> get() {
        if (!live) return threads
        val google = threads.filter { it.app == ChatApp.GoogleMessages }
        return (threads + history).filterNot { thread ->
            when {
                thread.app == ChatApp.Sms -> google.any { thread.overlaps(it) }
                thread.notification != null -> direct.any { thread.overlaps(it) }
                else -> false
            }
        }.groupBy { it.app }.values.flatMap { source ->
            source.sortedByDescending { it.messages.last().timeMs }.take(RECENT_MESSAGES)
        }.sortedByDescending { it.messages.last().timeMs }
    }

    fun currentTarget(thread: InboxThread): Boolean = !closed && selected == thread.id && when (thread.app) {
        ChatApp.Sms -> dialNumber(thread.address.orEmpty()) != null && history.any { it === thread }
        else -> access && thread.canReply && threads.any { it === thread }
    }

    private fun InboxThread.overlaps(other: InboxThread) =
        (app == other.app || app == ChatApp.Sms && other.app == ChatApp.GoogleMessages) &&
            (title == other.title || address == other.title) && messages.any { a ->
                other.messages.any { b -> a.timeMs == b.timeMs && a.text == b.text && a.mine == b.mine }
            }

    // Newest unread conversation per source. Opening one leaves the next unread thread discoverable.
    fun homeIcons(dnd: Boolean): List<InboxThread> =
        if (!access || !previews || dnd) emptyList() else threads.filter { it.unread }.distinctBy { it.app }

    fun notificationThread(packageName: String, key: String): InboxThread? =
        if (!live || !access || !previews) null else threads.firstOrNull {
            it.unread && it.notification?.key == key && it.app.packageName == packageName
        }

    // Keep local handoffs separate from app history. An outgoing echo replaces its receipt.
    private fun InboxThread.withRepliesFrom(old: InboxThread?): InboxThread {
        if (old == null || old.title != title || old.app != app || old.messages.none { it.submitted }) return this
        val previous = old.sourceMessages
        val echoes = messages.filter { it.mine && it !in previous }.toMutableList()
        val pending = old.messages.filter { line ->
            if (!line.submitted) return@filter false
            val match = echoes.indexOfFirst { it.text == line.text }
            if (match >= 0) echoes.removeAt(match)
            match < 0
        }
        if (pending.isEmpty()) return this
        val unchanged = messages == previous || previous.isEmpty() && messages.last().timeMs < pending.last().timeMs
        return copy(messages = (messages + pending).sortedBy { it.timeMs },
            canReply = canReply && !unchanged, unread = unread && !unchanged)
    }

    fun updateDirect(items: List<InboxThread>) {
        if (!live || closed) return
        direct = items.map { item ->
            val old = direct.find { it.id == item.id }
            if (old != null && old.title == item.title && old.sourceMessages == item.messages &&
                old.conversation === item.conversation) old else item.withRepliesFrom(old)
        }
        checkSelection()
    }

    fun update(posts: List<Conversation>, groups: Boolean, time: (Long) -> String,
               names: Map<String, String> = emptyMap()) {
        if (!live || closed) return
        val previous = alerts.associateBy { it.id }
        val current = posts.sortedByDescending { it.timeMs }.mapNotNull { post ->
            val app = messagingApps[post.packageName] ?: return@mapNotNull null
            if (post.group && !groups || post.messages.isEmpty()) return@mapNotNull null
            val id = "${post.packageName}:${post.key}"
            val old = previous[id]
            val title = names[post.title] ?: post.title.ifBlank { app.label }
            if (old?.notification?.samePost(post) == true && old.title == title) return@mapNotNull old
            val lines = post.messages.map { line ->
                InboxLine(line.text, time(line.timeMs.takeIf { it > 0 } ?: post.timeMs), line.fromUser,
                    line.sender.takeIf { post.group && !line.fromUser && it.isNotBlank() },
                    line.timeMs.takeIf { it > 0 } ?: post.timeMs)
            }.sortedBy { it.timeMs }
            val duplicate = old?.sourceMessages?.lastOrNull() == lines.last() && old.notification?.timeMs == post.timeMs
            InboxThread(id, title, app, lines, notification = post,
                unread = !lines.last().mine && (!duplicate || old.unread)).withRepliesFrom(old)
        }.distinctBy { it.id }
        // Some providers withdraw the notification immediately. Keep only our own submitted text.
        val receipts = alerts.mapNotNull { old ->
            if (old.group && !groups || current.any { it.id == old.id }) return@mapNotNull null
            val mine = old.messages.filter { it.submitted }
            if (mine.isEmpty()) null else old.copy(messages = mine, notification = null, canReply = false, unread = false)
        }.sortedByDescending { it.messages.last().timeMs }.groupBy { it.app }.values.flatMap { it.take(RECENT_MESSAGES) }
        alerts = current + receipts
        status = InboxStatus.Connected
        checkSelection()
    }

    fun updateSms(items: List<InboxThread>?) {
        if (smsStatus == null || closed) return
        history = items.orEmpty()
        smsStatus = if (items == null) InboxStatus.Unavailable else InboxStatus.Connected
        checkSelection()
    }

    private fun checkSelection() {
        if (threads.none { it.id == selected } && history.none { it.id == selected }) selected = null
    }

    fun open(id: String): Boolean {
        val thread = threads.find { it.id == id } ?: history.find { it.id == id } ?: return false
        selected = id
        if (thread.unread) replaceThread(thread, thread.copy(unread = false))
        return true
    }

    private fun replaceThread(old: InboxThread, new: InboxThread) {
        if (direct.any { it === old }) direct = direct.map { if (it === old) new else it }
        else alerts = alerts.map { if (it === old) new else it }
    }

    fun back() { selected = null }

    fun reviewedReply(thread: InboxThread, text: String): Boolean {
        if (!thread.canReply || !currentTarget(thread) ||
            !validReply(text) || !deliver(thread, text)) return false
        if (live) {
            val line = InboxLine(text, "Submitted", mine = true, timeMs = System.currentTimeMillis(), submitted = true)
            replaceThread(thread, thread.copy(messages = thread.messages + line, canReply = false, unread = false))
        } else {
            val updated = thread.copy(messages = thread.messages + InboxLine(text, "Now", true), unread = false)
            alerts = listOf(updated) + alerts.filterNot { it === thread }
        }
        return true
    }

    fun clearNotifications(reason: InboxStatus) {
        status = reason
        alerts = emptyList()
        checkSelection()
    }

    fun revoke() {
        direct = emptyList()
        updateSms(null)
        clearNotifications(InboxStatus.Unavailable)
    }

    fun close() {
        revoke()
        closed = true
    }
}

private fun samples() = listOf(
    InboxThread("demo:whatsapp:maya", "Maya Chen", ChatApp.WhatsApp, listOf(
        InboxLine("We just arrived at the restaurant.", "7:35"),
        InboxLine("I’ll see you in a few minutes.", "7:38", true),
        InboxLine("The table is by the window.", "7:42")), "maya"),
    InboxThread("demo:google:rivera", "Alex Rivera", ChatApp.GoogleMessages, listOf(
        InboxLine("How did the photos turn out?", "7:32"),
        InboxLine("I’ll send them.", "7:35", true),
        InboxLine("I saved a spot on the terrace.", "7:40")), "alex", transport = "RCS"),
    InboxThread("demo:slack:design", "#design", ChatApp.Slack, listOf(
        InboxLine("The new icons are ready.", "7:29", sender = "Maya Chen"),
        InboxLine("I’ll take a look.", "7:31", true),
        InboxLine("Let’s review them at ten.", "7:33", sender = "Alex Rivera"))),
    InboxThread("demo:messenger:sophie", "Sophie Park", ChatApp.Messenger, listOf(
        InboxLine("Are you around this weekend?", "7:15"),
        InboxLine("Sunday works.", "7:20", true),
        InboxLine("Coffee at ten?", "7:26")), "sophie"),
    InboxThread("demo:google:west", "Elliot West", ChatApp.GoogleMessages, listOf(
        InboxLine("Made it to Vancouver!", "6:30"),
        InboxLine("How was the drive?", "6:37", true),
        InboxLine("We took the scenic route.", "6:51")), "elliot", transport = "SMS"),
    InboxThread("demo:google:updates", "Parcel updates", ChatApp.GoogleMessages,
        listOf(InboxLine("Your parcel is ready to collect.", "6:45")), transport = "SMS", unread = false, canReply = false),
)

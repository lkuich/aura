package net.prototux.aare.host

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.car.app.messaging.model.ConversationItem
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.TabTemplate
import androidx.car.app.model.Template
import net.prototux.aare.ui.car.ChatApp
import net.prototux.aare.ui.car.InboxLine
import net.prototux.aare.ui.car.InboxThread
import net.prototux.aare.ui.car.RECENT_MESSAGES
import net.prototux.aare.ui.car.messagingApps

// Aura, 2026-12-16. Only consume conversations the app supplies. Never invoke mark-as-read.
private fun Template?.conversations(): List<ConversationItem> = when (this) {
    is TabTemplate -> tabContents.template.conversations()
    is ListTemplate -> (singleList?.items ?: sectionedLists.flatMap { it.itemList.items })
        .filterIsInstance<ConversationItem>()
    else -> emptyList()
}

internal fun CarAppConnection.conversations(groups: Boolean): List<ConversationItem> {
    if (status != CarAppConnection.Status.READY) return emptyList()
    return runCatching {
        template.conversations().filter { it.id.isNotBlank() && (groups || !it.isGroupConversation) }
    }.getOrDefault(emptyList())
}

internal fun CarAppConnection.inboxThreads(groups: Boolean, time: (Long) -> String): List<InboxThread> {
    val app = messagingApps[info.packageName] ?: return emptyList()
    return conversations(groups).mapNotNull { chat ->
        runCatching {
            val title = chat.title.toString().ifBlank { return@mapNotNull null }
            val lines = chat.messages.mapNotNull line@{ message ->
                val body = message.body?.toString()?.takeIf { it.isNotBlank() } ?: return@line null
                val sender = message.sender
                val mine = sender == null || (sender.key != null && sender.key == chat.self.key)
                val stamp = message.receivedTimeEpochMillis
                InboxLine(body, if (stamp > 0) time(stamp) else "", mine,
                    sender?.name?.toString()?.takeIf { chat.isGroupConversation && !mine }, stamp)
            }.sortedBy { it.timeMs }.takeLast(RECENT_MESSAGES)
            if (lines.isEmpty()) return@mapNotNull null
            InboxThread("${CarRuntime.carId(info)}:${chat.id}", title, app, lines, unread = false, conversation = chat)
        }.getOrNull()
    }.distinctBy { it.id }
}

// Always pin private text to the chosen app. Only the user can send from its editor.
internal fun Context.openMessageDraft(app: ChatApp, address: String?, text: String): Boolean = runCatching {
    val pkg = if (app == ChatApp.Sms) Telephony.Sms.getDefaultSmsPackage(this) ?: return false else app.packageName
    val intent = when {
        app == ChatApp.Sms || app == ChatApp.GoogleMessages ->
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", address.orEmpty(), null)).putExtra("sms_body", text)
        app == ChatApp.WhatsApp && address != null -> {
            val region = getSystemService(TelephonyManager::class.java)?.networkCountryIso.orEmpty().uppercase()
            val phone = PhoneNumberUtils.formatNumberToE164(address, region) ?: return false
            val uri = Uri.parse("whatsapp://send").buildUpon().appendQueryParameter("phone", phone.removePrefix("+"))
                .appendQueryParameter("text", text).build()
            Intent(Intent.ACTION_VIEW, uri)
        }
        address == null -> Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        else -> return false
    }
    startActivity(intent.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

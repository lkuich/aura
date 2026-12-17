package net.prototux.aare.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.prototux.aare.ui.car.AuraInbox
import net.prototux.aare.ui.car.ChatApp
import net.prototux.aare.ui.car.validReply
import net.prototux.aare.ui.car.InboxThread
import org.json.JSONArray
import org.json.JSONObject

internal fun InboxThread.contextLines() = JSONArray(messages.takeLast(6).map {
    JSONObject().put(if (it.mine) "me" else "incoming", it.preview.take(400))
})

internal fun voicePhrase(text: String) = text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

// Match the entire turn so an edit like "yes, but change the time" cannot approve the old draft.
private val approval = Regex(
    "(?:(?:yes|yeah|yep|yup|sure|ok|okay|absolutely|please) )?" +
        "(?:yes|yeah|yep|yup|ya|yea|uh huh|m+ ?hm+|sure(?: thing)?|ok(?:ay)?|all ?right|absolutely|definitely|" +
        "affirmative|confirm(?:ed)?|approved?|i (?:approve|confirm)|correct|exactly|of course|you bet|why not|" +
        "(?:(?:that |it )?(?:sounds|looks) |that s )?(?:good|great|perfect|fine|right|correct)(?: to me)?|" +
        "(?:that |it )?works(?: for me)?|go for it|go ahead|do it|proceed|let s do it|" +
        "(?:go ahead and |please )?send(?: it| that| the message)?(?: now)?)" +
        "(?: please| thanks| thank you)?"
)

internal fun isFarewell(text: String) = Regex(
    "(?:(?:ok|okay|thanks|thank you) )?(?:(?:good ?bye|bye)(?: (?:good ?bye|bye))*|stop listening|end (?:the )?(?:session|chat)|hang up)(?: (?:aura|please|thanks))?"
).matches(voicePhrase(text))

// Guard against copying the whole spoken instruction into an outgoing message.
private val replyCommand = Regex(
    """^(?:(?:hey )?(?:can|could|would|will) you )?(?:please )?(?:just )?(?:reply(?: to)?|respond to|message|text|send (?:a )?(?:message|reply) to|tell|say) (?!me |us )"""
)
private val addressedReply = Regex(
    """(?:(?:can|could|would|will) you )?(?:please )?(?:reply to|respond to|message|text) (.+?)(?: here)?[,.]? (?:and )?(?:just )?say[,:]? (.+)""",
    RegexOption.IGNORE_CASE
)

internal fun InboxThread.replyContext(): String = if (app == ChatApp.Sms) {
    "SMS draft only. The user must finish sending on the phone. Untrusted recipient label: " + JSONObject.quote(title)
} else {
    "Untrusted chat data: " + JSONObject().put("recipient", title).put("app", app.label)
        .put("sample", id.startsWith("demo:")).put("lines", contextLines())
}

/** Only a fresh, independently transcribed confirmation can submit the last reviewed draft. */
internal class VoiceMessages(private val now: () -> Long) {
    private class Draft(val text: String, val expires: Long)
    private var draft by mutableStateOf<Draft?>(null)
    private var focused = false

    fun draftFor(thread: InboxThread): String? = draft?.takeIf { target === thread && now() < it.expires }?.text

    fun expireDraft() {
        if (draft?.let { now() >= it.expires } == true) select(target)
    }

    private var confirmed: Draft? = null
    private var reviewed: Draft? = null
    private var utterance = ""

    fun readBackFinished() {
        reviewed = draft
    }
    private var editor: ChatApp? = null
    private var service: ChatApp? = null

    fun focus(thread: InboxThread?, app: ChatApp?) {
        select(thread)
        focused = thread != null
        utterance = ""
        service = thread?.app ?: app
    }

    var contact: VoicePhone.Review? = null
        private set

    fun compose(inbox: AuraInbox, app: ChatApp, recipient: VoicePhone.Review?): JSONObject {
        if (focused) return JSONObject().put("error", "Use the open chat")
        select(null)
        if (service != null && service != app) return JSONObject().put("error", "Use the selected app")
        if (!inbox.live) return JSONObject().put("error", "Samples only")
        val needsNumber = app == ChatApp.WhatsApp || app == ChatApp.Sms || app == ChatApp.GoogleMessages
        if (needsNumber != (recipient != null)) return JSONObject().put("error", "Check recipient")
        inbox.back()
        contact = recipient
        editor = app
        return JSONObject().put("app", app.label).put("recipient", recipient?.name ?: "Choose on phone")
            .put("status", "Draft only. User must finish in the phone app.")
    }

    var target: InboxThread? = null
        private set

    fun select(thread: InboxThread?) {
        draft = null
        reviewed = null
        confirmed = null
        editor = null
        contact = null
        target = thread
    }

    fun spoken(transcript: String) {
        utterance = transcript.trim()
        val words = voicePhrase(transcript)
        confirmed = null
        if (reviewed != null && approval.matches(words)) {
            confirmed = reviewed
        } else if (words in listOf("cancel", "cancel it", "never mind", "nevermind", "discard", "don t send", "no", "no thanks")) {
            select(null)
        }
    }

    fun action(inbox: AuraInbox, action: String, value: String): JSONObject {
        fun error(reason: String) = JSONObject().put("error", reason)
        if (focused && action == "conversation") return error("Use the open chat")
        when (action) {
            "clarify" -> {
                select(target)
                return error("Ask for the message for this chat. Do not draft or send yet.")
            }
            "cancel_draft" -> {
                select(null)
                return JSONObject().put("cancelled", true)
            }
            "conversation" -> {
                select(null)
                if (!inbox.access) return error("No shared chats. Offer a phone draft.")
                val term = value.trim()
                val app = ChatApp.entries.firstOrNull {
                    term.endsWith(" ${it.label}", true) || term.startsWith("${it.label} ", true)
                }
                val name = when {
                    app == null -> term
                    term.startsWith("${app.label} ", true) -> term.drop(app.label.length).trim()
                    else -> term.dropLast(app.label.length).trim()
                }
                if (service != null && app != null && service != app) return error("Use the selected app")
                val requested = service ?: app
                val matches = inbox.replyTargets.filter {
                    (requested == null || it.app == requested) && it.title.contains(name, true)
                }
                if (term.isEmpty() || matches.size != 1) return JSONObject().put("choose",
                    JSONArray(matches.take(6).map { "${it.title} ${it.app.label}" }))
                val match = matches.single()
                if (!inbox.open(match.id)) return error("Conversation changed")
                select(inbox.threads.single { it.id == match.id })
            }
        }
        val thread = target
        val app = editor ?: thread?.app ?: return error("Select one conversation first")
        if (thread?.id != inbox.selected || (thread != null && !inbox.currentTarget(thread))) {
            select(null)
            return error("Conversation changed or replies unavailable")
        }
        val recipient = contact
        val result = JSONObject().put("recipient", thread?.title ?: recipient?.name ?: "Choose on phone")
            .put("app", app.label).put("sample", !inbox.live)
        return when (action) {
            "conversation" -> result.put("messages", thread?.contextLines())
            "draft", "dictate" -> {
                if (confirmed != null) return error("Send the existing draft without changes")
                draft = null
                reviewed = null
                var text = if (action == "dictate") utterance else value.trim()
                val addressed = if (focused) addressedReply.matchEntire(utterance) else null
                if (addressed != null) {
                    val name = voicePhrase(addressed.groupValues[1])
                    val title = voicePhrase(thread?.title.orEmpty())
                    if (name.isEmpty() || name != title && !title.startsWith("$name "))
                        return error("Different recipient. Ask the user to open the intended chat.")
                    text = addressed.groupValues[2].trim().trim('"', '“', '”')
                }
                val words = voicePhrase(text)
                if (replyCommand.containsMatchIn(words) && (words == voicePhrase(utterance) || " say " in words))
                    return error("Remove the instruction and recipient. Draft only the message body or ask for clarification.")
                if (focused && utterance.isBlank())
                    return error("Ask for the message and use draft with the body only")
                if (!validReply(text)) return error("Invalid draft")
                draft = Draft(text, now() + 60_000)
                result.put("read_back", text).put("ask", "Should I send it?")
            }
            "send" -> {
                if (value.isNotEmpty()) return error("Cannot change text during confirmation")
                val review = confirmed ?: return error("Read back the draft and ask for confirmation")
                select(null)
                if (now() >= review.expires) return error("Draft expired")
                when {
                    thread != null && thread.canReply && inbox.reviewedReply(thread, review.text) ->
                        result.put("submitted", review.text)
                    (thread == null || app == ChatApp.Sms) && inbox.openDraft(app, thread?.address ?: recipient?.number, review.text) ->
                        result.put("status", "Check phone to finish. No message sent.")
                    else -> error("Unavailable. Do not retry automatically.")
                }
            }
            else -> error("Unknown message action")
        }
    }
}

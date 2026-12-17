package net.prototux.aare.host

import net.prototux.aare.ui.car.AuraInbox
import net.prototux.aare.ui.car.InboxLine
import net.prototux.aare.ui.car.InboxThread
import net.prototux.aare.ui.car.ChatApp
import net.prototux.aare.ui.car.PhoneTab
import org.junit.Assert.*
import org.junit.Test

class VoiceMessagesTest {
    private val delivered = mutableListOf<String>()
    private val inbox = AuraInbox(false) { thread, text -> delivered.add("${thread.title}: $text") }
    private var time = 0L
    private val messages = VoiceMessages { time }
    private fun action(name: String, value: String = "") = messages.action(inbox, name, value)

    @Test fun providerAndPartialNameAreBothRequiredWhenSpecified() {
        assertEquals("Maya Chen", action("conversation", "WhatsApp Maya").getString("recipient"))
        assertTrue(action("conversation", "Maya Slack").has("choose"))
        assertTrue(action("draft", "Wrong service").has("error"))
        assertEquals("WhatsApp", action("conversation", "Maya WhatsApp").getString("app"))
    }

    @Test fun newContactDraftOnlyOpensChosenAppOnceAfterReadback() {
        val live = AuraInbox(true, handoff = { app, number, text -> delivered.add("$app $number $text") }) { _, _ ->
            error("Never send a new draft as a reply")
        }
        val contact = VoicePhone.Review("Taylor", "+16045550100", PhoneTab.CONTACTS, 60000)
        assertTrue(messages.compose(inbox, ChatApp.WhatsApp, contact).has("error"))
        assertTrue(messages.compose(live, ChatApp.WhatsApp, null).has("error"))
        assertTrue(messages.compose(live, ChatApp.WhatsApp, contact).has("status"))
        messages.action(live, "draft", "Hello")
        assertTrue(messages.action(live, "send", "").has("error"))
        messages.readBackFinished()
        messages.spoken("Send it")
        assertFalse(messages.action(live, "send", "").has("submitted"))
        assertTrue(messages.action(live, "send", "").has("error"))
        assertEquals(listOf("WhatsApp +16045550100 Hello"), delivered)
    }

    @Test fun clearAffirmativesApproveOnlyAfterPlaybackAndOnlyOnce() {
        val responses = listOf("Yes", "Yeah!", "Yep", "Yup, please", "OK", "Sure thing", "Absolutely", "Go ahead",
            "Sounds good to me.", "Looks great", "Perfect", "Uh-huh", "Do it", "Go for it", "Yes, please!",
            "Yeah, that's right", "Go ahead and send it", "Send it please", "Yes, send it.")
        for (answer in responses) {
            action("conversation", "Maya")
            action("draft", "See you soon")
            messages.spoken(answer)
            assertTrue(answer, action("send").has("error"))
            messages.readBackFinished()
            messages.spoken(answer)
            assertTrue(answer, action("send").has("submitted"))
            assertTrue(answer, action("send").has("error"))
        }
        assertEquals(responses.size, delivered.size)
    }

    @Test fun editsNegativesAndUncertainAnswersNeverAuthorizeSending() {
        for (answer in listOf("", "No", "Don't send it", "Maybe", "I guess", "Not yet", "Yeah, but change it",
            "Yes, wait", "Sounds good except for the time", "Say yes", "Can you send it later?", "Okay, cancel")) {
            action("conversation", "Maya")
            action("draft", "See you soon")
            messages.readBackFinished()
            messages.spoken(answer)
            assertTrue(answer, action("send").has("error"))
        }
        assertTrue(delivered.isEmpty())
    }

    @Test fun editsRequireANewConfirmationAndSendOnce() {
        action("conversation", "Maya")
        action("draft", "Goodbye")
        assertTrue(action("send").has("error"))
        messages.readBackFinished()
        messages.spoken("Make it goodbye, see you soon!")
        action("draft", "Goodbye, see you soon!")
        assertTrue(action("send").has("error"))
        messages.spoken("Yes, send it.")
        assertTrue(action("send").has("error"))
        messages.readBackFinished()
        messages.spoken("Yes, send it.")
        assertTrue(action("send").has("submitted"))
        messages.spoken("Send it")
        assertTrue(action("send").has("error"))
        assertEquals(listOf("Maya Chen: Goodbye, see you soon!"), delivered)
    }

    @Test fun focusedReplyKeepsTheRecipientAndShowsOnlyTheBodyBeforeAndAfterConfirmation() {
        val live = AuraInbox(true) { thread, text -> delivered.add("${thread.title}: $text") }
        val antonio = InboxThread("chat", "Antonio", ChatApp.WhatsApp,
            listOf(InboxLine("Look at this", "now", timeMs = 1)), unread = false)
        live.updateDirect(listOf(antonio))
        live.open(antonio.id)
        messages.focus(antonio, null)
        assertTrue(antonio.replyContext().contains("Antonio"))
        assertTrue(antonio.replyContext().contains("Look at this"))
        assertTrue(messages.action(live, "conversation", "Someone else").has("error"))
        assertTrue(messages.compose(live, ChatApp.Slack, null).has("error"))
        val command = "Can you reply to Antonio here and just say that's tight."
        messages.spoken("Reply to someone else and say hi")
        assertTrue(messages.action(live, "draft", "hi").has("error"))
        messages.spoken("Message Antonio")
        assertTrue(messages.action(live, "dictate", "").has("error"))
        assertNull(messages.draftFor(antonio))
        messages.spoken(command)
        val text = "that's tight."
        assertEquals(text, messages.action(live, "draft", command).getString("read_back"))
        assertEquals(text, messages.draftFor(antonio))
        assertNull(messages.draftFor(antonio.copy()))
        assertTrue(delivered.isEmpty())
        messages.readBackFinished()
        messages.spoken("Sounds good!")
        assertTrue(messages.action(live, "send", "").has("submitted"))
        assertNull(messages.draftFor(antonio))
        assertEquals(listOf("Antonio: that's tight."), delivered)
        val updated = live.recent.single()
        assertEquals(text, updated.messages.last().text)
        assertTrue(updated.messages.last().mine && updated.messages.last().submitted)
        assertFalse(updated.canReply)
        live.updateDirect(listOf(antonio))
        assertEquals(updated, live.recent.single())
        live.updateDirect(listOf(antonio.copy(messages = antonio.messages + InboxLine(text, "now", true, timeMs = 3))))
        assertEquals(2, live.recent.single().messages.size)
        assertFalse(live.recent.single().messages.last().submitted)
        assertTrue(live.recent.single().canReply)
    }

    @Test fun focusedQuestionIsADraftAndSmsDoesNotShareHistory() {
        inbox.open(inbox.threads.first().id)
        val thread = inbox.threads.first()
        messages.focus(thread, null)
        messages.spoken("Are you coming?")
        assertEquals("Are you coming?", action("draft", "Are you coming?").getString("read_back"))
        assertFalse(thread.copy(app = ChatApp.Sms).replyContext().contains(thread.messages.last().text))
        time += 60001
        messages.expireDraft()
        assertNull(messages.draftFor(thread))
    }

    @Test fun bareDictationPreservesTheTranscriptAndIgnoresModelRewrites() {
        inbox.open(inbox.threads.first().id)
        messages.select(inbox.threads.first())
        messages.spoken("I will be there in ten minutes.")
        val result = action("dictate", "I'll be there in 10 minutes.")
        assertEquals("I will be there in ten minutes.", result.getString("read_back"))
        messages.readBackFinished()
        messages.spoken("Send it.")
        assertTrue(action("send", "changed").has("error"))
        assertTrue(action("send").has("submitted"))
        assertEquals("Maya Chen: I will be there in ten minutes.", delivered.single())
    }

    @Test fun cancellationExpiryAndSelectionChangesInvalidateDrafts() {
        for (reason in listOf("cancel", "expire", "switch", "replace", "ambiguous", "revoke")) {
            action("conversation", "Maya")
            action("draft", "Hi")
            messages.readBackFinished()
            when (reason) {
                "cancel" -> messages.spoken("Never mind.")
                "expire" -> time += 60_001
                "switch" -> inbox.back()
                "replace" -> assertTrue(inbox.reviewedReply(messages.target!!, "Manual reply"))
                "ambiguous" -> action("conversation", "")
                "revoke" -> inbox.revoke()
            }
            messages.spoken("send it")
            assertTrue(reason, action("send").has("error"))
        }
        assertEquals(listOf("Maya Chen: Manual reply"), delivered)
    }

    @Test fun focusedAppScopesLookupAndPreventsDraftingOnAnotherService() {
        messages.focus(null, ChatApp.WhatsApp)
        assertTrue(action("conversation", "Alex").has("choose"))
        assertTrue(action("conversation", "Alex Google Messages").has("error"))
        assertEquals("Maya Chen", action("conversation", "Maya").getString("recipient"))
        assertTrue(messages.compose(inbox, ChatApp.Slack, null).has("error"))
    }

    @Test fun smsDictationUsesSelectedAddressAndRejectsReplacedHistory() {
        val live = AuraInbox(true, smsEnabled = true, handoff = { _, address, text ->
            delivered.add("$address $text")
        }) { _, _ -> error("SMS history cannot send") }
        val sms = InboxThread("sms:1", "Taylor", ChatApp.Sms, listOf(InboxLine("Hi", "now")),
            canReply = false, address = "+16045550111")
        live.updateSms(listOf(sms))
        live.open(sms.id)
        repeat(2) { index ->
            messages.focus(sms, null)
            messages.spoken("See you soon")
            assertTrue(messages.action(live, "dictate", "").has("read_back"))
            messages.readBackFinished()
            messages.spoken("Send it")
            if (index == 1) live.updateSms(listOf(sms.copy(address = "+16045550112")))
            val result = messages.action(live, "send", "")
            assertEquals(index == 1, result.has("error"))
        }
        assertEquals(listOf("+16045550111 See you soon"), delivered)
    }

    @Test fun voiceContextIsBounded() {
        val thread = inbox.threads.first().copy(messages = (1..8).map { InboxLine("line$it", "now", it == 7) })
        val data = thread.contextLines().toString()
        assertTrue("line8" in data && "me" in data)
        assertFalse("line2" in data || thread.title in data)
    }

    @Test fun onlyStandaloneFarewellsEndListening() {
        for (text in listOf("Bye.", "Bye, bye!", "Okay, goodbye", "Good bye!", "Stop listening."))
            assertTrue(text, isFarewell(text))
        for (text in listOf("Tell Maya goodbye", "Play Bye Bye Bye", "Wait, don't hang up"))
            assertFalse(text, isFarewell(text))
    }

    @Test fun waveformMeasuresSignedPcm() {
        assertEquals(0f, microphoneLevel(ByteArray(60)))
        assertEquals(1f, microphoneLevel(byteArrayOf(0, -128, -1, 127)))
        assertTrue(microphoneLevel(byteArrayOf(0, 4)) in .2f.. .21f)
    }
}

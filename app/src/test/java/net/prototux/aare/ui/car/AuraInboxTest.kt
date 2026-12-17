package net.prototux.aare.ui.car

import net.prototux.aare.notify.Conversation
import org.junit.Assert.*
import org.junit.Test

class AuraInboxTest {
    @Test fun newestFiveMessagesPerServiceMixByTimeAndKeepThreadAndAddress() {
        val inbox = AuraInbox(true, smsEnabled = true) { _, _ -> false }
        val sms = smsThreads((6L downTo 1).map {
            SmsRow(it % 2, if (it % 2 == 0L) "123" else "456", InboxLine("text $it", "now", timeMs = it * 10))
        }) { if (it == "123") "Taylor" else null }
        inbox.updateSms(sms)
        inbox.update((1L..7L).map { post("com.whatsapp", it * 10 + 1, key = it.toString()) } +
            post("com.Slack", 37), true, Long::toString)
        assertEquals(listOf(71L, 61L, 60L, 51L, 50L, 41L, 37L, 31L),
            inbox.recent.map { it.messages.last().timeMs })
        assertEquals("Taylor", inbox.recent[2].title)
        assertEquals("123", inbox.recent[2].address)
        assertEquals("456", inbox.recent[4].title)
        assertTrue(inbox.open(inbox.recent[2].id))
        assertEquals(3, inbox.history.single { it.id == inbox.selected }.messages.size)
        assertTrue(inbox.replyTargets.isEmpty())
    }

    @Test fun multipleLinesInOneNotificationShowOnePreviewAndOpenTheWholeChat() {
        val inbox = AuraInbox(true) { _, _ -> false }
        val post = Conversation("key", "com.whatsapp", "Taylor", (1L..6).map {
            Conversation.Line("Taylor", "line $it", it)
        }, null, 6, null, null)
        inbox.update(listOf(post), true, Long::toString)
        val row = inbox.recent.single()
        assertEquals("line 6", row.messages.last().text)
        assertTrue(inbox.open(row.id))
        assertEquals(6, inbox.threads.single { it.id == inbox.selected }.messages.size)
    }

    @Test fun handoffRequiresLiveInboxValidTextAndCurrentConsent() {
        val attempts = mutableListOf<String>()
        fun create(live: Boolean) = AuraInbox(live, handoff = { app, address, body ->
            attempts.add("$app $address $body")
        }) { _, _ -> false }
        val live = create(true)
        assertFalse(create(false).openDraft(ChatApp.Slack, null, "Hi"))
        assertFalse(live.openDraft(ChatApp.Sms, "123;456", "Hi"))
        assertFalse(live.openDraft(ChatApp.Messenger, null, " "))
        assertTrue(live.openDraft(ChatApp.WhatsApp, "+16045550123", "Hi"))
        live.close()
        assertFalse(live.openDraft(ChatApp.Slack, null, "Hi"))
        assertEquals(listOf("WhatsApp +16045550123 Hi"), attempts)
    }

    @Test fun exactGoogleDuplicateOnlyAppearsOnceAndRevocationRestoresSms() {
        val inbox = AuraInbox(true, smsEnabled = true) { _, _ -> false }
        inbox.updateSms(smsThreads(listOf(SmsRow(1, "123", InboxLine("Hello", "Today", timeMs = 60)))) { "Same title" })
        inbox.update(listOf(post(ChatApp.GoogleMessages.packageName, 60)), true, Long::toString)
        assertEquals(ChatApp.GoogleMessages, inbox.recent.single().app)
        inbox.clearNotifications(InboxStatus.AccessRequired)
        assertEquals(ChatApp.Sms, inbox.recent.single().app)
    }

    @Test fun historyIsSeparateFromLivePostsAndClearsOnRestriction() {
        val texts = smsThreads(listOf(
            SmsRow(3, "5550100", InboxLine("Newest", "10:10", mine = true)),
            SmsRow(2, "5550101", InboxLine("Another thread", "10:05")),
            SmsRow(3, "5550100", InboxLine("First", "10:00")),
        ))
        assertEquals(listOf("5550100", "5550101"), texts.map { it.title })
        assertEquals(listOf("First", "Newest"), texts.first().messages.map { it.text })
        assertTrue(texts.first().messages.last().mine)
        assertFalse(texts.any { it.unread || it.canReply || it.notification != null })
        val disabled = AuraInbox(true) { _, _ -> false }
        disabled.updateSms(texts)
        assertTrue(disabled.history.isEmpty())

        val inbox = AuraInbox(true, smsEnabled = true) { _, _ -> error("SMS history must never send") }
        inbox.clearNotifications(InboxStatus.AccessRequired)
        inbox.updateSms(texts)
        val id = texts.first().id
        assertTrue(inbox.open(id))
        inbox.update(emptyList(), true, Long::toString)
        assertEquals(InboxStatus.Connected, inbox.status)
        assertEquals(id, inbox.selected)
        assertEquals(0, inbox.unread)
        assertTrue(inbox.homeIcons(false).isEmpty())
        assertFalse(inbox.reviewedReply(texts.first(), "OK"))
        inbox.update(listOf(post(ChatApp.GoogleMessages.packageName, 1)), true, Long::toString)
        inbox.updateSms(null)
        assertTrue(inbox.history.isEmpty())
        assertNull(inbox.selected)
        assertEquals(1, inbox.unread)
        inbox.updateSms(texts)
        inbox.revoke()
        assertTrue(inbox.history.isEmpty())
        assertTrue(inbox.threads.isEmpty())
    }

    @Test fun iconsGroupUnreadThreadsAndMatchTheExactNotification() {
        val inbox = AuraInbox(true) { _, _ -> false }
        val app = ChatApp.Slack.packageName
        inbox.update(listOf(post(app, 1, key = "older"), post(app, 2, key = "latest"),
            post(ChatApp.WhatsApp.packageName, 3)), groups = true, time = Long::toString)
        assertEquals(listOf(ChatApp.WhatsApp, ChatApp.Slack), inbox.homeIcons(false).map { it.app })
        assertTrue(inbox.homeIcons(true).isEmpty())
        inbox.previews = false
        assertTrue(inbox.homeIcons(false).isEmpty())
        assertNull(inbox.notificationThread(app, "latest"))
        inbox.previews = true
        assertNull(inbox.notificationThread(ChatApp.Messenger.packageName, "latest"))
        val latest = inbox.notificationThread(app, "latest")!!
        assertSame(latest, inbox.homeIcons(false).last())
        assertTrue(inbox.open(latest.id))
        assertEquals(latest.id, inbox.selected)
        inbox.back()
        assertNull(inbox.selected)
        assertEquals(3, inbox.threads.size)
        assertNull(inbox.notificationThread(app, "latest"))
        assertEquals("older", inbox.homeIcons(false).last().notification?.key)
        inbox.revoke()
        assertNull(inbox.notificationThread(app, "older"))
        assertTrue(inbox.homeIcons(false).isEmpty())
    }

    @Test fun eachSampleRepliesOnlyToTheSelectedSource() {
        var accept = false
        val attempts = mutableListOf<String>()
        val inbox = AuraInbox(false) { thread, _ -> attempts.add(thread.source); accept }
        val sources = listOf("WhatsApp", "Google Messages · RCS", "Slack", "Facebook Messenger", "Google Messages · SMS")
        val samples = inbox.threads
        val replyable = samples.filter { it.canReply }
        assertEquals(sources, replyable.map { it.source })
        assertEquals(messagingApps.values.toSet(), samples.map { it.app }.toSet())
        assertEquals(messagingApps.size, samples.map { it.app.icon }.distinct().size)
        val text = "Voice reply"
        replyable.forEachIndexed { index, thread ->
            assertTrue(inbox.open(thread.id))
            assertEquals(sources.lastIndex - index, inbox.unread)
            val current = inbox.threads.single { it.id == thread.id }
            assertFalse(inbox.reviewedReply(thread, text))
            assertFalse(inbox.reviewedReply(current, " "))
            accept = false
            assertFalse(inbox.reviewedReply(current, text))
            assertEquals(thread.messages, current.messages)
            accept = true
            assertTrue(inbox.reviewedReply(current, text))
            assertEquals(thread.id, inbox.selected)
            assertFalse(inbox.reviewedReply(current, text))
            assertEquals(text, inbox.threads.first().messages.last().text)
            assertEquals(thread.id, inbox.threads.first().id)
            inbox.back()
            assertNull(inbox.selected)
        }
        inbox.open(samples.last().id)
        assertFalse(inbox.reviewedReply(samples.last(), text))
        assertEquals(sources.flatMap { listOf(it, it) }, attempts)
    }

    private fun post(pkg: String, time: Long, group: Boolean = false, text: String = "Hello",
                     mine: Boolean = false, key: String = "42") =
        Conversation(key, pkg, "Same title", listOf(Conversation.Line("Sender", text, time, mine)),
            null, time, null, null, group)

    @Test fun slackChannelsWithTheSameTitleStaySeparate() {
        val inbox = AuraInbox(true) { _, _ -> error("No reply action") }
        val first = post("com.Slack", 30, group = true, key = "one")
        val second = post("com.Slack", 20, group = true, key = "two")
        val posts = listOf(first, second, post("com.slack", 40))
        inbox.update(posts, false, Long::toString)
        assertTrue(inbox.threads.isEmpty())
        inbox.update(posts, true, Long::toString)
        assertEquals(listOf(first, second), inbox.threads.map { it.notification })
        assertTrue(inbox.threads.all { it.app == ChatApp.Slack && !it.canReply })
        val line = inbox.threads.first().messages.single()
        assertEquals("Sender", line.sender)
        assertEquals("Hello", line.text)
        assertEquals("Sender: Hello", line.preview)
        assertTrue(inbox.open(inbox.threads.first().id))
        assertTrue(inbox.threads.last().unread)
        inbox.update(listOf(second), true, Long::toString)
        assertNull(inbox.selected)
        assertSame(second, inbox.threads.single().notification)
    }

    @Test fun activePostsAreScopedFilteredAndClearedOnLoss() {
        val inbox = AuraInbox(true) { _, _ -> error("No reply action") }
        val whatsapp = post("com.whatsapp", 40)
        val messenger = post("com.facebook.orca", 30, group = true)
        val google = post("com.google.android.apps.messaging", 20, mine = true)
        val posts = listOf(google, messenger, whatsapp, post("com.whatsapp.other", 99), whatsapp)
        assertFalse(inbox.access)
        inbox.update(posts, false, Long::toString)
        assertEquals(listOf("WhatsApp", "Google Messages"), inbox.threads.map { it.source })
        assertEquals(1, inbox.unread)
        inbox.open(inbox.threads.first().id)
        val old = inbox.threads.first()
        assertFalse(inbox.reviewedReply(old, "Voice reply"))
        inbox.update(posts, true, Long::toString)
        assertEquals(3, inbox.threads.map { it.id }.distinct().size)
        assertSame(old, inbox.threads.first())
        assertEquals(listOf(ChatApp.WhatsApp, ChatApp.Messenger, ChatApp.GoogleMessages), inbox.threads.map { it.app })
        assertEquals("Facebook Messenger", inbox.threads[1].source)
        assertEquals("Sender: Hello", inbox.threads[1].messages.single().preview)
        assertEquals(1, inbox.unread)
        val replacement = post("com.whatsapp", 50, text = "Updated")
        inbox.update(posts + replacement, true, Long::toString)
        assertEquals(2, inbox.unread)
        assertEquals("Updated", inbox.threads.first().messages.last().text)
        assertFalse(whatsapp.samePost(replacement))
        assertFalse(whatsapp.samePost(post("com.facebook.orca", 40)))
        assertFalse(whatsapp.samePost(post("com.whatsapp", 40, text = "Changed")))
        inbox.update(listOf(messenger), true, Long::toString)
        assertNull(inbox.selected)
        inbox.open(inbox.threads.single().id)
        inbox.revoke()
        assertFalse(inbox.access)
        assertNull(inbox.selected)
        assertTrue(inbox.threads.isEmpty())
        assertFalse(inbox.reviewedReply(old, "Voice reply"))
        inbox.update(emptyList(), true, Long::toString)
        assertTrue(inbox.access)
        assertEquals(0, inbox.unread)
    }
}

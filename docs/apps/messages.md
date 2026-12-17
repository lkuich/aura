# Messages · Unified inbox

[Shared handoff](README.md) · 2026-12-16 · Google Messages, WhatsApp, Facebook Messenger and Slack

## Turn on live messages

In the phone companion, open **Dashboard**. Enable **Live messages while parked** and grant Android **Notification access**. The switch defaults off and stays out of settings exports. Existing access for music or directions alone keeps Messages in sample mode. Switch live messages off to clear the parked inbox and return to samples. **Preview dashboard** follows these preferences and uses the same confirmation steps for real replies. Leaving the foreground clears the preview inbox.

The live inbox shows one row per conversation, newest first. Tap a row to see the available messages. Threads with matching display names keep their own identities. The grid button opens messaging apps, where you can see which sources are available.

For parked projection, **Conversations from car apps** asks installed, supported Android Car App Library services for the chats they share with Aura. It defaults off and excludes phone preview. A service can decline access or return only a subset. Aura never opens background chats or invokes mark-as-read. Notification access remains useful when the service declines. An empty source does not establish that there are no messages.

On the test phone, Google Messages and WhatsApp both advertised messaging services and rejected an isolated test host. Messenger and Slack advertised no car messaging service. No supported app exposed a personal archive through AppFunctions there. This build has no Slack workspace integration.

Aura can use the installed apps’ Android notifications. The WhatsApp Business Platform and Messenger Platform serve business and Page conversations. Neither is a personal chat archive. Aura needs no Meta account token or cloud relay.

| Source | Android package | What appears |
| --- | --- | --- |
| Google Messages | `com.google.android.apps.messaging` | Active message notifications. Only the synthetic examples distinguish SMS and RCS. |
| WhatsApp | `com.whatsapp` | Active conversations with supported notification data. |
| Facebook Messenger | `com.facebook.orca` | Active conversations with supported notification data. |
| Slack | `com.Slack` | Active direct messages and channels that Slack posts as Android conversations. |

Slack needs no workspace token. Aura uses the title and senders Slack provides. Two notifications with the same channel name stay separate by notification key, even if Slack omits the workspace name. The group preference applies when Slack marks a conversation as a group. Muted channels without notifications won’t appear.

## ChatGPT replies · 2026-12-16

The GPT icon at the bottom right of the chat starts [Aura Voice](../voice.md) for that thread. Opening a thread alone does not start an assistant request. After consent, the assistant can receive up to six recent lines from a replyable conversation. The chat icon locks voice to this recipient and app. Say the message directly, including a question like “Are you coming?” Aura shows the proposed words in a **Draft** bubble. Ask for edits or say “Cancel”. After the readback, confirm naturally with “Yes”, “Go ahead” or “Sounds good”. Switching conversations invalidates the draft.

A **Submitted** bubble means Aura handed the reply to Android. When the messaging app shares its own copy, it replaces the local bubble. If the notification disappears, Aura drops the incoming lines and keeps only its own submissions for that conversation during this parked session. The phone app owns delivery status.

## Recent SMS history · 2026-12-16

With **Live messages while parked** enabled, turn on **Recent SMS history** and allow SMS access on the phone. Android may mention sending in its permission prompt. Aura requests only `READ_SMS`. Some installers restrict this permission. If unavailable, live notifications still work.

Aura reads up to five valid incoming and sent texts, including verification codes, from Android’s SMS provider. Grant Contacts under **Dashboard → Phone** for saved names. Ambiguous or missing names fall back to the address. SMS history stays out of badges. In an SMS thread the same icon shares the selected recipient label with voice while keeping historical text local. After confirmation, finish sending in the phone’s SMS app. The SMS provider excludes RCS and MMS. Disabling history or live messages stops observation. Inbox consents stay out of backups.

## Compose · 2026-12-16

Tap **Compose** and say who to message, which app to use and what to say. Alternatively, tap the grid and choose a service to start voice in that app. The separate arrow opens the original app on your phone. Ask for edits by voice. After Aura reads back the app, recipient and message, confirm naturally or say “Cancel.” A new phone draft still requires completion in the app. Android may block background launches. Sample mode never leaves Aura.

## Interaction

Home shows one gold icon for each service with unread messages. New live messages briefly show the sender and service in the dock. Tap the sender to open that thread, hold for available actions or dismiss to leave it unread. Inbox rows and open chats show the app’s icon and name. A small badge overlaps the contact photo when available. Home icons and dock notices open the matching conversation in Messages. Wide panes show the inbox alongside the thread. The conversation header uses one line. A reply keeps the conversation open. The header arrow or hardware Back returns to the inbox at either width. Back again goes Home. Unread dots track unseen notifications within Aura. Opening a thread leaves the source app’s read state alone.

Live replies require an available Android text reply action or a current app conversation callback. Confirm the spoken readback or cancel. Aura rechecks the source and action before submission. A successful handoff means Android accepted the action. Only the messaging app can confirm delivery. Samples update locally without sending anything.

## Privacy and lifecycle

`CarRuntime` observes `CarNotificationListener` while opted in and parked. `ui/car/AuraInbox.kt` keeps the latest snapshot in memory. Notification keys and car service conversation IDs remain scoped to their originating app. Dismissed notifications lose their text and reply actions. Missing text, hidden content, disabled notifications and unavailable replies depend on each app. Revoking notification access clears live posts. SMS permission is independent. Driving, unknown parking status and teardown clear all sources. Home previews respect banner and DND settings. Group notifications respect the group preference.

## Acceptance

- Use `AuraInboxTest` for provider separation, repeated events, stale replies, missing actions, access loss and retry. Never send real replies in a routine check.
- Exercise each sample, an unread icon on Home, direct dock access, resizing and compact Back. Confirm one selection leaves other threads unread.
- On a dedicated emulator without notification access, opt in and check that no sample or real text remains. Switch back off. Verify individual provider formats and handoffs separately with consent before claiming device compatibility.

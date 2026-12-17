# Aura Voice · 2026-12-16

Aura Voice is an online experiment for the Aura debug build. Parked sessions support Phone, dashboard actions, vehicle readings and playback controls. A driving turn requires a current player. It supports playback controls and, with Spotify active, song and episode search. Use the steering-wheel voice button or the ChatGPT control beside Home. By default, review the disclosure and press again to start. With **Start ChatGPT on search or keypad** enabled, a parked search or keypad can start listening automatically under that opt-in. Press the voice button or Back to stop.

## Phone preview · 2026-12-16

Disconnect the car, open **Preview dashboard** and tap ChatGPT beside Home. The phone microphone uses the same permission, API credentials, About me note and consent settings as the projected dashboard. The normal API charges apply. In **Dashboard**, enable live messages and grant notification access for real conversations. Opening a chat alone keeps its text local. Starting a voice reply can share up to six lines with OpenAI. SMS history text stays local. A confirmed reply to a live notification goes to the real conversation.

The preview has no vehicle readings or active guidance. Call approval opens the system dialer. Leaving the foreground stops voice and clears live inbox data. Starting projection closes the preview.

## Steering wheel · 2026-12-16

A forwarded Assistant, Voice Assist or Search press invokes Aura Voice once, including a hold. Consent, parked restrictions, media-only driving sessions and the regular assistant fallback still apply. If a disclosure appears, press again to confirm. A held MODE, Media or Play/Pause pauses the current player when the head unit forwards the hold. Explicit button remaps take priority.

## Personal context and voice turns · 2026-12-16

In the phone app, open **About me**, write in your own words and choose **Save note**. For example, “My wife is Maya Chen. We usually text on WhatsApp.” Use names as they appear in Contacts and your inbox. The model uses the note to interpret requests. Check the name, number or conversation before approving any action. Calls still need on-screen approval. Say “WhatsApp my wife.” Aura should ask for the message, read back the service, recipient and draft, and wait for your approval. If the relationship is unknown, give the saved name. A current reply action can submit the message. Otherwise the phone app must finish sending.

Aura stores up to 2,000 characters locally, excludes the note from settings exports and shares it with OpenAI in general parked voice sessions, including automatic starts. Driving and focused chat requests omit it from their instructions. **Clear text** followed by **Remove note** deletes the saved copy. Saving or removing ends an active session.

Android takes turns automatically over one Realtime connection. Wait for the waveform before speaking again. Aura pauses mic uploads while thinking and speaking, through tool follow-ups, and for 450 ms after the last audio frame plays to let cabin echo fade. Tap ChatGPT or press Back to stop during an answer.

## Interactive browser study · 2026-12-16

The [browser preview](../prototype/README.md#gpt-voice-study--2026-12-16) explores a ChatGPT button beside Home, an audio-reactive dock waveform, automatic field entry and conversations across all five simulated apps. It uses a local Node server and WebRTC. In the browser, say “Send it” after the readback to add the reviewed message to the sample conversation. The model interprets the spoken confirmation. The mockup requires a new speech turn after each edit and sends the stored draft only once. The browser cannot place a cellular call, send a real message or start live guidance.

## One-time setup for a personal phone · 2026-12-16

Use an Aura dashboard debug build with personal key support on Android 8 or later. While parked, allow microphone access and connect the phone to your computer with authorized ADB. Select that phone with `ANDROID_SERIAL` and set `AURA_PACKAGE` to the installed package (`net.prototux.aura` for the side-by-side install or `net.prototux.aare` for the default build). From the repository root, run

```sh
./tools/aura-voice.py --personal
```

The helper reads `OPENAI_API_KEY` as described below. It replaces temporary credentials with the project key in the debug app’s private no-backup directory. Anyone with authorized debugging or root access can read the key and spend API credit. Use a dedicated, revocable key with Realtime access and monitor usage. Never distribute it.

Disconnect the computer. With internet access and the car parked, tap ChatGPT, review the disclosure and tap again within 12 seconds. Voice works across restarts and in-place app updates without the ten-minute limit. Driving still requires an active player and allows media commands only.

To rotate the key, end the session and rerun the command with the new key. To remove it, end the session and run `./tools/aura-voice.py --disable`. Revoke the key in OpenAI if the phone is lost or access is compromised. Running the helper without flags replaces personal access with temporary access.

## Try it on the desktop peer

1. Follow [Testing](../TESTING.md) to pair a dedicated emulator, export its `ANDROID_SERIAL` and install the APK built with `-Paura.dashboard=true`. Use API 26 or later. Allow microphone access in Android settings for the test app. The desktop peer can capture your computer's microphone. Only test where everyone within earshot agrees.
2. Run `./tools/aura-voice.py` from the Mac. With both debug packages installed, set `AURA_PACKAGE` to `net.prototux.aura` or `net.prototux.aare` for provisioning and removal. It reads `OPENAI_API_KEY`, then `OPENAI_API_KEY` in the ignored repository-root `.env` (use `chmod 600 .env`), or prompts without echoing. Use a project with [Realtime API](https://developers.openai.com/api/docs/guides/realtime-conversations) access and billing. API use incurs charges. Never put the key in Gradle, a command argument or the APK.
3. Start `./headunit.sh --route none --script 'park@1'`. With the parked Aura dashboard visible, press **V** and review the disclosure. Press **V** again within 12 seconds to connect. Watch the dock waveform for microphone activity. Tap it to mute or unmute, or tap ChatGPT to end the session.
4. Try “What's the outside temperature?” or “Are any doors open?” With a test media session active, try “Pause the music”, “Play”, “Next track” or “Previous track”. Speak during an answer and verify that it continues. Wait for the waveform and ask a follow-up. Press **V** to finish.
5. With the test episode playing, simulate driving. Use **V** twice for a new media-only session. Try “Go back ten seconds” or “Skip ahead thirty seconds”. Requests to read vehicle data must fail. The source app must allow seeking and report the duration.
6. Run `./tools/aura-voice.py --disable` to remove the credential. Stop an active conversation first. Unconfigured or expired credentials leave the regular assistant path available.

With no flags the helper requests ten [10-minute client secrets](https://developers.openai.com/api/reference/resources/realtime/subresources/client_secrets/methods/create) for `gpt-realtime-2.1` and writes only those secrets and expiries into the debug app's private no-backup directory via ADB. Refresh them after expiry or ten connections. This replaces a deployed token service for local development. Before distributing any client, provide authenticated, rate-limited issuance with account quotas and revocation. In this temporary mode the project key remains on the developer computer.

## Spotify while driving · 2026-12-16

Set up [Spotify](apps/music.md) and start a track on the selected phone before driving. Use the voice key, review the disclosure and confirm. Ask “Find Africa by Toto”, then “Play the first one”. Spotify receives the query. OpenAI receives up to three song or episode titles with artist names or episode dates. A new search replaces the choices. Selecting a number consumes them. Changing players or ending the session clears them. Driving voice search leaves the library closed.

## Runtime and data

- [AuraVoice](../app/src/aura/java/net/prototux/aare/host/AuraVoice.kt) uses the existing microphone router, including its phone-mic fallback. After consent, mic audio goes to OpenAI during listening turns. Replies use Android assistant audio with transient ducking focus. Actual speaker routing depends on Android and AARE audio capture. Without a supported route the phone may play the reply.
- [Realtime](../app/src/aura/java/net/prototux/aare/host/Realtime.kt) configures PCM16 mono at 24 kHz over a TLS WebSocket and server voice activity detection. Aura requests responses explicitly after the user turn and disables automatic server interruptions. Process tools only from completed, current responses. Discard duplicate call IDs.
- `vehicle_status` supplies available readings and warnings from `VehicleStatus`, excluding identity, passenger and toll-card fields. The response can include odometer, fuel, range, tyre, climate and door information. `car_media` requests play, pause, next, previous, back 10 seconds or forward 30 seconds through the existing media owner. It requires an active player. An accepted request does not prove playback changed. For app actions, the parked session can also share requested route and conversation data.
- A change between parked and driving ends the turn and requires fresh consent. Changing players ends a driving turn. Unknown status, projection loss, a call, audio focus loss, microphone takeover or disconnect ends the session. Connection timeout is 12 seconds, inactivity timeout 15 seconds and session limit 90 seconds. No automatic retries or replay of actions. The host does not persist audio or transcripts. Check the provider's data controls before speaking sensitive information.

## Phone while parked · 2026-12-16

Enable the [Phone permissions](apps/phone.md) you want to use. Try “Open my contacts”, “Who called me last?”, “Show the keypad” or “Call Jo at work”. If several results match, choose a person and line. Review the displayed name and number. Select **Call** by touch or controller. For a dictated number, check the digits in the keypad and press the handset button. **Cancel**, Back, a new speech turn or ending the session dismisses the review. Use the Android dialer for emergency calls.

- `phone_open` opens a Phone tab. With parked consent, `phone_contacts` searches locally by name and `phone_recents` filters the latest 100 entries. Each result set shares up to three labels, standard line types or call times and directions with OpenAI. Private calls have no callback ID. The tools omit full numbers, photos and Android record IDs. Spoken numbers are part of microphone audio.
- `phone_review` only accepts a random ID from the latest lookup, valid for at most 30 seconds within this session. A local press consumes the review, checks the live list for the same caller and number, and releases voice before handing off to Phone. The model has no dial, answer or hang-up action.

## Messages and dashboard controls · 2026-12-16

In the phone companion, open **Dashboard**. Each of these settings is local to this installation.

- **Start ChatGPT on search or keypad** allows microphone access on entry to Navigation, Spotify and YouTube search or the Phone keypad. Without it, tap GPT in the search bar, beside the Phone tabs or beside the handset and review the disclosure. The dock logo and voice key also work. The voice session can share requested app data with OpenAI. The English confirmation phrases below use input transcription.
- **Compose** starts voice. The grid lets you choose a specific service. The GPT icon at the bottom right uses the selected thread and can share six lines capped at 400 characters each. In SMS, the icon shares the recipient label and opens a draft on the phone after confirmation.
- **Live messages while parked** requires Android notification access. Leave it off for synthetic conversations. A current notification or authorized car conversation can accept replies. With no matching chat, a saved contact can be used for a WhatsApp or SMS phone draft. Messenger and Slack require recipient selection on the phone. Confirm the draft and finish sending there. A successful handoff to the source app does not guarantee delivery.

Tap the GPT icon at the bottom right to dictate directly in a thread. This limits the assistant to a reply in that chat, edits, clarification, arrival lookup and confirmation. Check the **Draft** bubble. After a successful handoff the bubble reads **Submitted** until the app shows its own copy. To choose a recipient by voice instead, say “Tell Maya I’ll be there soon” from the dock. Ask for edits, wait for the readback, then confirm with “Yes”, “Sounds good”, “Go ahead” or a similar clear answer. Say “Cancel” to discard the draft. A fresh spoken confirmation must match the current draft after playback. Editing, cancellation, a different notification or a 60-second timeout invalidates a previous approval. A submitted draft cannot be reused. Say “goodbye”, “bye bye” or “stop listening” to disconnect. A request such as “Tell Maya goodbye” is still a message.

While parked, try “Open Music”, “Search Spotify for jazz”, “Play the second result”, “Search YouTube for nature”, “Find a café”, “Preview the first route” or “Tell Maya when I’ll arrive”. Navigation uses live Mapbox search and guidance. ETA requires current progress. Catalog and playback requests depend on the connected account, available results and player. These are scoped commands for Aura’s own controllers. The assistant has no general screen automation or arbitrary Android intents.

## Before distribution

Replace development provisioning with authenticated, rate-limited client secret issuance and test revocation. Verify vehicle microphone routing, readback timing and interruptions in a parked cabin. Exercise Android replies with consenting test recipients and verify the inline action for each supported provider.

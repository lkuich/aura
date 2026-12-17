# Aura design brief

Aura should feel at home in the cabin of a 2024 Lexus LC 500. The first canvas is the factory 12.3-inch touchscreen. The experience should feel elegant, refined and personal, with subtle motion and enough space for each element to be legible at a glance.

## Prototype handoff · 2026-12-16

Use the [ambient mockup](prototype/index.html?ambient) for Home, dock notices and calls. Compare the parked build at 1920×768. The scenario controls belong only to the browser.

[Open the browser prototype](prototype/index.html) and follow the [walkthrough](prototype/README.md). The five apps use fixtures. The local [voice study](prototype/README.md#gpt-voice-study--2026-12-16) can connect to GPT after opt-in. Its two workspaces, animated split, temporary call view and Messages navigation, dock and app interactions are the reference for Android. [Five app briefs](docs/apps/README.md) document the Android features and prototype entry points.

For a quick review, open Messages beside Navigation, select Navigation twice from the dock, then tap the map itself. Check that the split stays put and the dock stays visible. Press **P** to simulate driving and **I** to simulate an incoming call. End it and confirm the old split returns. Switch to Parked, return Home, hold the wallpaper and choose **App layout** to move Navigation to the right. Repeat with the music app enlarged. The preferred app should stay in place throughout.

The projected Android shell and the browser have different capabilities. See [the build and test matrix](TESTING.md). Android Navigation uses Mapbox Standard with a tilted night view, 3D buildings and phone location. Preview the full route from overhead with a white origin ring, gold destination pin and a bottom summary with Start. Keep the two-tone mint vehicle arrow slightly below center in perspective and centered in the overhead view. Keep the mint route visible between the floating turn and arrival cards on the left. Place Search, Recenter and the view switch at the upper right, with Mapbox attribution at the lower right. Use a mint icon for progress and gold for issues. Give each status an accessible name and show the explanation on tap. Only draw a vehicle after a reliable fix. Dragging the map suspends follow without resizing the pane. The browser's driving simulation never grants permission to render a restricted Android screen.

The [mobile companion](docs/mobile-companion.md) covers phone setup, Shizuku audio and the few dashboard choices that belong on the phone. In the phone’s Dashboard sheet, gold checks on thumbnails mark the parked album. The parked **Featured** grid shows only the owner’s picks. A gold border and check mark the current photo. Tap a thumbnail to apply it immediately or open **Gallery** for the rest of the shared photos. The animation remains the default when the library is empty.

## Visual direction

Let the photograph, album artwork or map provide most of the color. Use restrained surfaces, precise alignment and clear typography to carry the rest. Keep the time, track title and next navigation instruction easy to find in daylight and at night.

Give the cabin a quiet visual rhythm. Keep the dock steady as workspaces slide past it. When two apps resize, move the shared edge smoothly and keep each app on its side. Background animation should be slow and subtle enough that a notification or a change in playback is immediately apparent.

## Workspace 1 · Dashboard

The dashboard is the home view. A photograph from the phone gallery gives it a personal focal point. The owner can create a **Featured** album to choose which photos appear. The dashboard also supports a custom, shader-like animated background. Keep text and controls readable over both bright photos and moving backgrounds.

On parked Android Home, one gold icon per unread service sits below the weather. Tap it to open the latest unread thread. A new message briefly shows the sender and service beside Home in the dock. Tap the sender to open the conversation or hold for available actions. Dismiss keeps the thread unread.

A call takes priority in the same space. Show the portrait, caller and answer or decline controls while ringing. Switch to a waveform, timer and supported controls once connected. Tap the caller to open Phone. The workspace stays in place until a user chooses another view.

**Now Playing** sits directly on the wallpaper. Keep artwork, title, artist, a thin progress line and flat transport controls aligned on the right as alerts change.

**Swipe left** to slide into Workspace 2. **Swipe right** from Workspace 2 to return to the dashboard.

**Tap the open dashboard** to hide notifications and Now Playing. The clock, date and weather move together to the lower left. During playback, five animated bars appear at the lower right. The dock stays visible while driving and slides away while parked. Tap again to restore the dashboard. Hidden notifications remain unread.

While parked, **press and hold the background** to choose photos, change the background or open **App layout**. Choose the app to keep on screen and its preferred side.

## Workspace 2 · Apps

Start with Navigation on the left and Music on the right. The preferred app keeps its place even when the driver gives the other app more space. The driver can always reach Home and the five app shortcuts from the dock while driving.

- **Tap a new app in the dock** to replace the other app with a short crossfade. Keep the preferred app on its side. Dock selections always return to the 67/33 split.
- **Tap the smaller pane or its icon** to give it more room. The divider slides and both apps stay on their sides. Repeated taps on the larger app’s icon keep the split.
- **Tap the larger pane** to interact with the app without changing the split. Controls inside either pane perform their own actions.
- **Tap the divider while parked** to swap sides. Remember the preferred app, side, pair and proportions between sessions.

### Calls and notifications

A call temporarily brings Phone into the second pane. Declining or ending the call restores the prior workspace and proportions. Opening a notification selects its thread in Messages. A reply keeps the thread open. The header arrow and hardware Back both return to the inbox. If the driver chooses a different app during a call, keep the timer in the dock and use the newer layout when returning from Phone. Temporary views never overwrite the saved pair.

## Dock

The app dock sits along the bottom of both workspaces. The five shortcuts fit between the fixed Home button on the left and the status area on the right. In the 67/33 split, give the smaller app a softer glow and a shorter, dimmer line above its icon so the larger app remains easy to spot. Whenever the dock is visible, keep driving status, signal, Wi-Fi, battery and time in the same positions across workspaces. If space is limited, swipe horizontally to scroll the shortcuts. Keep workspace gestures distinct from interactions inside an app, especially dragging the map.

2026-12-16 · The 90/10 layout is disabled in Android and the prototype. The code remains available for later use. Keep the dock visible throughout split view. Parked full-screen video retains its own dock controls.

On Android, let parked video span both panes. After three seconds of playback without interaction, fade the header upward and slide the dock entirely offscreen. Tap the video to hide or show the header and dock together. Pausing and D-pad input bring them back. Keep the dock and shell actions outside YouTube’s player so the provider controls remain available.

## App scope

| App | Intended experience |
| --- | --- |
| Messages | Show Google Messages, WhatsApp, Facebook Messenger and Slack. Pair the service icon with its name. Keep sender names above group messages. Show each thread once, with the most recent message as its preview. Default to samples. On Android, the grid opens provider choices. Compose uses a gold microphone button. The GPT reply icon floats at the bottom right, beside the last bubble. Show the voice draft and submitted reply as right-aligned bubbles with distinct Draft and Submitted labels. Require spoken confirmation after readback. |
| Music | Show the first song, podcast, episode, album and playlist before the next group of matches. Open a show to browse dated episodes. In Android Music, show unfinished episodes on the opening screen. Give the episode scrubber the full width and reserve the queue for songs. Keep the heart on Now Playing and artist pins on artist pages. Open Library to Liked Songs. Keep four tabs above a grid of unobstructed covers. Use rows with thumbnails in narrow panes. Give the player just over a third of the width and the queue the rest. Show cover art, highlight the current song and make each playable row a single tap target. |
| Navigation | Use Mapbox maps with familiar Google Maps-style place search, route selection and turn-by-turn guidance. |
| Phone | Show photos or initials beside each contact. Use gold for call controls and coral for missed calls. Select a number, review it on the parked keypad and tap the handset to call. Keep the timer and supported controls in the dock when Phone is hidden. |
| YouTube | Show static artwork and audio controls for an active phone session. Show recent uploads as compact rows or a wide grid. While parked, Android opens the signed-in phone app from the dock after opt-in. Public feeds and the embedded player remain available. The browser uses fixtures. |

These five apps define the current scope. Photos, weather, notifications and Now Playing belong to the dashboard. Spotify search accepts artist names and lists songs first. In Android, Navigation, Spotify and YouTube use the same parked search bar. Tap the gold GPT icon or the query to speak. Keep Clear separate and leave the result area free of keyboards. Phone uses the same GPT icon for contact lookup and number entry. In the browser, place the ChatGPT logo immediately right of Home and keep it reachable during focus mode and video. During voice input, replace the app shortcuts with a gold waveform driven by microphone levels. Tap the wave to mute and the logo to restore the shortcuts. Show consent in the dock. Keep explicit reviews for calls and messages. [Android voice](docs/voice.md) has its own capabilities and driving rules.

## In-car constraints

- Preserve factory safety features and driving restrictions across both workspaces. Allow moving video only while parked. Keep audio controls in the driving media card. Spotify track search while driving uses voice and numbered choices. The phone dashboard preview simulates Park so the full search UI is available there. Changing pane size must never bypass a restriction.
- Make workspace switching, app selection, pane resizing and playback controls reachable through available physical controls as well as touch. Keep focus visible.
- Adapt the layout to the usable projected area. Preserve the hierarchy and comfortable touch targets as screen size and aspect ratio change.
- Validate third-party access before promising specific actions, especially message history and replies across services. Follow the existing [projection boundaries](ARCHITECTURE.md) and [vehicle testing guidance](TESTING.md).

On 2026-12-16 the parked dock gained ChatGPT immediately beside Home. The logo hides with the dock in Home focus mode and full-screen video. An active voice session keeps the dock visible. On Android a gold microphone waveform marks the listening turn. Thinking, Speaking and Muted replace it when input pauses. Tap this area to toggle mute or the logo to stop.

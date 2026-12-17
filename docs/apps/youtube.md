# YouTube · Podcast audio and parked video

[Shared handoff](README.md) · 2026-12-16 · Aura debug offers the installed YouTube app or a public catalogue with the YouTube embedded player. The browser prototype still uses sample media.

## Use your YouTube profile while parked

1. Sign in and select your profile in the official YouTube app on the phone. To open it from Aura, choose **Dashboard → Use YouTube app while parked → Open YouTube on phone**.
2. Set up [Shizuku in Car audio](../mobile-companion.md#when-audio-needs-attention) on Android 12 or newer. The switch is off by default and stays local to this device. Enable it only if everyone with access to the car screen can use the account.
3. While parked, tap YouTube in the dock. The app uses the active profile, including its recommendations, history settings and applicable Premium benefits. YouTube controls account selection, protected playback and background audio. Some devices or videos block playback on a second display.
4. Use the header arrow to navigate in YouTube. Close returns to Aura’s public catalogue. Tap the dock icon to reopen the app. If launch fails, choose **Browse public videos**. Switching the phone setting off closes the projected app and restores the public dock shortcut.

Tap to toggle Aura’s bars. Automatic hiding during playback needs a visible YouTube media session, which may require notification access. Driving, a call, audio focus loss or disconnection closes the projected display. Signing out and switching accounts remain in YouTube on the phone.

## Browse public videos while parked

1. Open YouTube from the dock while the car explicitly reports parked. Internet access and Android System WebView are required. Public browsing needs no API key or notification access.
2. Browse the latest standard videos from Top Gear, NPR Music, National Geographic, Veritasium, Marques Brownlee and TED-Ed. Tap the search icon to filter uploads by title or channel. Tap a channel suggestion or tap GPT and say a query. Submit the query to search all of YouTube on its own site.
3. In **Subscriptions**, tap channels to follow or unfollow them. Bookmark a video to keep it in **Library**. These choices stay on this device and do not sync to a YouTube account. Bookmarks link to online videos.
4. Choose an upload and press Play. YouTube controls playback, duration, captions, ads and availability. Age, account, region or protected content restrictions may still prevent playback.
5. After three seconds of playback, the top bar fades upward and the dock slides away. Tap the video to hide or show both bars together. Pausing or using the D-pad brings them back. Back returns through YouTube pages. Close returns to the previous workspace. Driving, unknown driving status, a call, loss of car audio focus or disconnect ends the video. Parking again never restarts it.

## Listen to a podcast

1. Set up [car audio](../mobile-companion.md) and enable **Dashboard → Notification access** on the phone. Live messages can stay off.
2. While parked, start an episode in YouTube, YouTube Music or another podcast app that publishes an Android media session. Confirm the app keeps playing when you leave it.
3. Open Home or Music. For YouTube and YouTube Music the parked YouTube pane also shows the active episode. **Videos** opens the catalogue. The headphones button returns to the active session.
4. When driving begins, AARE shows the session’s static artwork, title and playback controls. Where supported, back 10 and forward 30 replace unavailable previous and next buttons. [Aura Voice](../voice.md) can request either seek while a seekable episode is active.

Playback stays with the phone app. Its background playback rules, account entitlements, Android audio capture restrictions and audio focus still apply. Aura never extracts a stream, starts a second player for the episode or automatically resumes a paused episode.

## Implementation and verification

`media/youtube/YouTube.kt` owns the live catalogue and local choices. `ui/car/YouTubePane.kt` uses compact rows and a wide grid with Aura’s shared tabs, voice search and media actions. `ui/car/YouTubePlayer.kt` keeps shell controls outside the [provider player](https://developers.google.com/youtube/terms/required-minimum-functionality). The Atom feeds omit duration, so check runtime in the player. Video traffic and submitted searches go to YouTube. No stream URLs are extracted.

Run [the parked checks](../../TESTING.md) and `YouTubeTest`. On 2026-12-16 the dedicated API 36.1 emulator showed live thumbnails, online search results, moving embedded video with captions, a bookmark after restart and driving fallback. Audio routing, actual calls, protected playback and physical head units still need hardware checks.

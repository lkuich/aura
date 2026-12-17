# Music · Spotify

[Shared handoff](README.md) · 2026-12-16 · One playback session shared by Music, Home and hardware controls.

On parked Home the player draws directly on the wallpaper. The service label, artwork, progress and flat controls use the same active source as the Music pane. The player stays in place when the dock shows a message or call.

## Android setup · 2026-12-16

1. Install Spotify and sign in on the test phone with Premium. Register a personal Web API app in the [Spotify developer dashboard](https://developer.spotify.com/dashboard). Register the exact redirect URI `net.prototux.aare.spotify://callback`. Use the developer account or an authorized test user.
2. In the Aura debug companion choose **Spotify → Connect Spotify**. Aura debug builds can use the public client ID from `AURA_SPOTIFY_CLIENT_ID` in the user’s Gradle properties. When it is absent, enter the public ID in the companion. Never enter a client secret. Sign in on the Android phone that will run Spotify. Authorization runs in the browser with PKCE. The phone keeps refresh credentials encrypted, outside settings export.
3. Check for **Spotify account connected**. **Waiting** means the browser has not finished returning to Aura. Use **Retry sign-in** if needed. Start Spotify on this phone, return to Aura, refresh phones and explicitly select this handset. If it disappears, open Spotify and select it again. Allow notification access for local transport and metadata, and phone state for call detection. Neither grant signs in to Spotify. Audio routing still uses the existing car audio settings and consent.
4. While parked, open Music. Library opens to Liked Songs. Use the tabs for up to 50 recently played tracks, playlists and pinned artists. Tap a song’s cover or title to play. Changing tabs keeps Back one step from Now Playing. Open Search and tap GPT to search by song, artist, podcast, episode, album or playlist. A new query replaces the previous results. The first match from each category appears before the next group. Artist names still find songs without separate artist rows. Open a podcast to browse episodes by date or tap an episode to play it on the selected phone. The phone preview simulates Park and uses the same voice search control. Tap the identified artist on Now Playing to open their page. The heart changes the account’s saved tracks. Pin artists from their pages. Pins stay on this phone. Disconnect clears credentials, the device choice, pins and podcast progress. To revoke authorization at Spotify, use [account apps](https://www.spotify.com/account/apps/).

In the wide player, tap a song anywhere in its row to switch tracks. Aura uses the Android session’s queue controls when available. Otherwise it starts a new list on the selected phone from the chosen song and the remaining identified tracks. A blocked icon marks unavailable rows.

Spotify owns playback, shuffle, offline availability and the queue. Album and playlist selections use the original context and position. Selecting an episode sends only that episode. Other song lists start with the chosen track and send up to 100 playable tracks from the loaded results. The active Android session provides transport and artwork even without Web API access. The Web API needs a connection. A missing or unmatched track ID disables likes until Aura can identify the current track. Selecting a different device remotely can change what the Spotify app reports. Radio is excluded.

## Steering wheel · 2026-12-16

The wheel controls the active player even when Music is closed. Next skips a song. Previous goes to the previous song before three seconds and restarts the current song from three seconds onward. When seeking is unavailable, the player handles Previous.

For Spotify episodes, Media3 podcast episodes and sessions with the Podcast genre, Next and Previous seek ten seconds forward and back. Seeking stops at the episode boundaries and requires a known duration. If seeking is unavailable, neither button changes episodes. Players that offer seeking without either track command also get ten-second jumps. Untagged episodes with track controls can behave like songs. Screen and voice controls keep their existing intervals.

## Resume a podcast · 2026-12-16

In Music, an episode uses the full player width. To pick up where you left off, open Music while parked and tap **Resume at** under the episode title. Scroll sideways for older episodes. The current episode stays out of the row while playing. Choosing a saved episode again from search, its show or voice uses the same position.

Aura remembers the last five unfinished episodes it observed on this phone while linked. Positions are local to Aura. Listening elsewhere may leave the saved time out of date. Episodes within five seconds of the end leave the row.

## Driving search · 2026-12-16

With Spotify as the current player, use [Aura Voice](../voice.md) to search for songs or podcast episodes. Ask “Find Africa by Toto”, then “Play the first one”. Playback requires the selected Connect phone. Album lists and the library stay parked.

## Prototype experience

Use a white Spotify mark where permitted. Show cover, track, artist, elapsed progress, seek when supported and previous/play-pause/next. Keep that order in the small pane. Add the queue in larger panes. Heart toggles the current song in Favorites. Library shows All tracks, Favorites, Night Drive and Morning Light in the fixture. Selecting a track adopts that list’s order. Search by song or artist, with tappable artist suggestions, clear and empty states. Support physical text input without building a keyboard. Dismiss search or library without moving the panes.

## First independent slice

Model the current item by stable ID, active queue, repeatable previous/next, favorite membership and playback intent using the four [mock tracks](../../prototype/mock.js). Handle an empty list, an unavailable track and removing the current favorite without interrupting audio. Keep Home and the queue consistent. A call pauses music. Resume only when the interruption paused it and the user has not selected a different source or manually paused.

Inspect `media/MediaHub.kt`, `media/PlaybackSource.kt`, `media/SessionTracker.kt`, `media/MediaKeys.kt`, `media/SearchView.kt` and `CarActions` in `ui/car/CarModel.kt`. Preserve focus, routing and consent. Verify Spotify account authorization, product/access limits, browsing, playback, playlist and favorite capabilities separately. Never assume a media session grants library access. Handle missing app, expired session, offline content and unsupported actions. No local file player.

## Acceptance

- Start Night Drive with Still City. Next reaches Afterglow from the pane, Home or a simulated media key. Changing pane size never restarts playback.
- Add/remove a favorite, empty Favorites, search for Mira Vale and try a missing title. Back restores the existing selection.
- Simulate a call interrupting both playing and paused states. Verify the correct resume behavior and no duplicate commands or audio sessions.

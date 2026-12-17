# Aura desktop mockup

Open [index.html](index.html) in a modern desktop browser. On macOS, run `open prototype/index.html` from the repository root. No server, build or account is required. The 1920 × 768 design scales to fit the window. Use a wide landscape window for the clearest view.

## GPT voice study · 2026-12-16

Start the local preview from the repository root using Node 22+ and an OpenAI project key with Realtime access in `OPENAI_API_KEY` in the ignored root `.env` file.

```sh
node --env-file=.env prototype/serve.mjs
```

Open [Aura in Chrome](http://127.0.0.1:4187/?ambient). Tap the ChatGPT logo immediately right of Home or press **V**. On first use, choose **Allow for this tab** and allow microphone access in Chrome. The gold waveform replaces the app shortcuts. It brightens when connected and follows your voice. Tap the waveform to mute or unmute. Say “goodbye”, “bye bye” or “stop listening” to disconnect and restore the shortcuts. You can also tap ChatGPT again or press Escape. Ending the session discards any unconfirmed draft. Hiding the tab, an incoming call or switching driving mode also ends the session. The connection closes after a minute of inactivity. Reload to reset consent.

Every text field opens Aura. Once you opt in, focusing one starts voice automatically. You can still type. Press Enter to review a message or number. Open `index.html` directly and choose **Examples** to explore without a mic or API usage. **Use mic** in that file previews the waveform locally without connecting to GPT.

| Start here | Try saying |
| --- | --- |
| Map search | “Take me to Waterfront.” Then “Tell Maya when I'll get there.” After the readback, say “Send it” or tap **Send message**. |
| Music search | “Play Afterglow.” Then “Favorite it” or “Play the next song.” |
| Messages | Select a thread, tap the mic, dictate a reply and ask for an edit. Check the recipient and wording before sending. |
| Phone | Search contacts or tap the number display. Try “Call Alex.” Review the number and tap **Call** or **Cancel**. |
| YouTube | While parked, ask for “Form by Studio Forma.” Tap ChatGPT during playback to request a pause or seek. |
| Dashboard | “Swap the panes.” “Put Navigation on the left.” “Show my wallpaper choices.” |

The server binds only to loopback and uses the project key to negotiate a WebRTC connection. Stop it with Ctrl+C when finished. Do not expose this development server over a network. The browser sends live microphone audio, fixture context and requested tool results to OpenAI after consent. API charges apply. Use fictional details when testing. The browser keeps conversation and message changes in memory. Say “Send it” after the assistant reads back the draft, or tap **Send message**. Edits need fresh confirmation. Calls still require a tap. Both stay inside the simulation. The optional live connection does not change Android projection.

## Home and calls study · 2026-12-16

[Open the alternate mockup](index.html?ambient) to try the flat Home player and gold message icons. Select an icon to open a conversation. Press **N** to preview a new message or **I** for an incoming call. Answer, mute or end the call in the dock. Switch to **Split view** to check the map and music during a call. The controls below the display are for the preview only. This study leaves the saved workspace unchanged.

## Try the walkthrough

1. Start on Home. Swipe left for Navigation and Music. Tap **Messages** to replace Music, then **Music** to bring it back. Navigation stays on its side. Drag the map to pan or use its search icon to try another route.
2. Tap the smaller pane or its dock icon to enlarge it. Tap the larger pane and check that the 2:1 split and the dock stay in place.
3. Press **P** to simulate driving. The dock stays visible even when you tap the dashboard photo to enter focus mode. Try **I** to simulate an incoming call. Decline it or answer, mute and end it. The previous layout returns. Choose another app during a call and tap the dock timer to return to Phone.
4. Tap Home and open Maya’s notification. Send a quick reply in Messages. Tap the back arrow to browse the inbox and select another conversation.
5. Switch back to Parked with **P**. Hold the Home wallpaper or press **B** and choose **App layout** to set the preferred app and side. Changes save immediately. While parked, the divider also swaps sides. Tap a **Featured** thumbnail to switch immediately. **Gallery** opens all sample photos and **Edit featured** changes the shortlist. **Choose photo** opens the device picker. A local photo stays in the tab until replaced or reloaded.
6. Open **Phone** and select a contact or recent number. While parked, you can also use the keypad. In YouTube, play **Form** and tap the handle to reveal the controls. Switching to Driving stops video and hides the keypad.

Use **←** for Home, **→** for the app workspace and **S** to swap sides while parked. **Escape** closes an overlay, exits video or returns from a conversation to the inbox before returning Home. Tab and Enter operate the controls.

### Music and YouTube

Tap the search icon in either app. Choose an artist or channel to filter the results, or type a title with a physical keyboard. Tap a result to play it. YouTube playback is available only while parked.

In Music, tap the heart to add or remove the current song from **Favorites**. Open **Library** to browse Favorites, Night Drive, Morning Light or all tracks. Pick a song to use that list as the queue, including for the dashboard controls. Favorites reset on reload.

## Scope

The browser remembers the preferred app and side, workspace, app pair and proportions when local storage is available. Temporary calls and notifications leave the saved pair intact. The simulation starts parked on reload. Driving mode is a desktop interaction preview, not a vehicle safety assessment. The clock, weather, three Vancouver routes, conversations, galleries and media catalogs are fixtures. The map is illustrative. Audio controls simulate progress silently. Video uses short looping animations or stills. Messages and calls stay in the browser. Phone uses sample contacts. Only the optional GPT voice session requests microphone access.

The original visual direction is in [DESIGN.md](../DESIGN.md). See [asset credits](assets/CREDITS.txt) for photo sources and icon licenses.

## Optional browser check

With Chrome, npm and Node installed, run these from the repository root. Only the test needs Playwright.

```sh
npm install --prefix build/preview-test --no-audit --no-fund playwright-core@1.66.0
NODE_PATH="$PWD/build/preview-test/node_modules" node prototype/smoke.cjs
NODE_PATH="$PWD/build/preview-test/node_modules" node prototype/voice-smoke.cjs
```

During an approved Realtime session the Messages demo can request contextual reply suggestions for an incoming sample. The suggestion request is text only, has no tools and uses the current synthetic conversation.

# Aura app handoff

Open the [interactive prototype](../../prototype/index.html) locally for sample interactions. The [walkthrough](../../prototype/README.md) and [design guide](../../DESIGN.md) cover the dashboard and shared shell. Each app brief documents its Android setup and verification.

| Dock label | Android guide | Prototype entry point |
| --- | --- | --- |
| Navigation | [Mapbox guidance](navigation.md) | `navigation()` |
| Music | [Spotify and phone playback](music.md) | `music()` |
| Messages | [Unified inbox](messages.md) | `messages()` |
| Phone | [Contacts, recents and calls](phone.md) | `phone()` |
| YouTube | [Podcast audio and parked video](youtube.md) | `youtube()` |

## Shared workspace

- [AuraDashboard](../../app/src/main/java/net/prototux/aare/ui/car/AuraDashboard.kt) renders the panes. The [workspace model](../../app/src/main/java/net/prototux/aare/ui/car/AuraWorkspace.kt) owns the pair, preferred side, pane sizes and temporary placement. Pane content preserves its state across layout changes and handles Back from its deepest view first.
- The Android workspace requires an unrestricted head-unit status. Use the stock fallback when status is restricted or unknown. Recheck authorization at the action owner and stop restricted work on lost eligibility or teardown, including when a pane is hidden.
- The runtime owns [Aura Voice](../voice.md), microphone consent and session cleanup. App input uses the shared voice controls. Use `carClickable`, the car theme, and keyboard and rotary alternatives.
- Follow [the projection checks](../../TESTING.md) for focus, Back, connection loss and both build flags. Record browser, emulator and vehicle evidence separately. Use sample data and keep credentials, personal content and media captures local.

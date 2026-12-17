# Aura

**A phone-powered dashboard for your car.**

Aura is an experimental fork of [AARE 1.6.0](UPSTREAM.md) for compatible Android Auto head units. It adds a customizable parked dashboard, a two-app workspace, and an Android companion for setup.

[![Watch the Aura concept film in the Lexus LC 500](docs/readme/hero.jpg)](https://lkuich.github.io/aura/)

[**▶ Watch Aura in the Lexus LC 500**](https://lkuich.github.io/aura/) · 44 seconds · [1080p MP4](https://lkuich.github.io/aura/Aura-LC-500.mp4)

[Try the browser prototype](#try-aura) · [Build for Android](docs/getting-started.md) · [Explore the design](DESIGN.md)

## On the dashboard

Set a photo from your phone, glance at weather or what’s playing, then swipe to a two-app workspace. Keep a favorite app in place and give either pane more room from the dock.

<table>
  <tr>
    <td width="50%"><img src="https://github.com/lkuich/aura/releases/download/dashboard-screenshots/home.webp" alt="Aura Home with a lake wallpaper, clock, unread message icons and app dock"><br><strong>Home</strong></td>
    <td width="50%"><img src="https://github.com/lkuich/aura/releases/download/dashboard-screenshots/navigation.webp" alt="Mapbox showing downtown Vancouver beside the unified message inbox"><br><strong>Navigation and inbox</strong></td>
  </tr>
  <tr>
    <td><img src="https://github.com/lkuich/aura/releases/download/dashboard-screenshots/messages.webp" alt="A sample WhatsApp conversation in the wider pane with the map still visible"><br><strong>Messages</strong></td>
    <td><img src="https://github.com/lkuich/aura/releases/download/dashboard-screenshots/youtube.webp" alt="YouTube’s public video catalogue beside the map while parked"><br><strong>YouTube while parked</strong></td>
  </tr>
</table>

Captured from the Android app projecting to a desktop head unit in Park. Messages uses sample conversations. [Full-resolution screenshots](https://github.com/lkuich/aura/releases/tag/dashboard-screenshots)

## Features

| Feature | What you can do |
| --- | --- |
| [Navigation](docs/apps/navigation.md) | Search for places, preview routes and follow Mapbox guidance. |
| [Music](docs/apps/music.md) | Control phone playback, browse linked Spotify and resume unfinished episodes. |
| [Messages](docs/apps/messages.md) | See supported conversations in one inbox and review voice-drafted replies. |
| [Phone](docs/apps/phone.md) | Find contacts and recent calls, then review the number before dialing. |
| [YouTube](docs/apps/youtube.md) | Control phone playback and browse or watch supported videos while parked. |
| [Aura Voice](docs/voice.md) | Opt in to ChatGPT voice for search, media controls and drafting replies. |

## Try Aura

**In a browser** · Open `prototype/index.html` locally. Use the dock to explore five apps with sample data. [Prototype walkthrough](prototype/README.md)

**On Android** · Build the opt-in debug variant and tap **Preview dashboard** in the companion to explore without a car. [Build and setup](docs/getting-started.md)

**On a head unit** · AARE handles USB or wireless projection. The projected Aura workspace requires an unrestricted status from the head unit. AARE supplies the driving interface when that status is restricted or unavailable. [Compatibility and test evidence](TESTING.md#evidence-and-hardware-checklist)

```mermaid
flowchart LR
    phone["Android phone<br/>Aura companion + AARE"] <-->|USB or wireless| car["Compatible head unit"]
    car -->|Unrestricted| aura["Aura dashboard"]
    car -->|Restricted or unknown| stock["AARE shell"]
```

## Project

[Architecture](ARCHITECTURE.md) · [Testing](TESTING.md) · [Upstream reference](UPSTREAM.md) · [Credits](docs/upstream-credits.md)

Aura builds on the work of [AARE and its contributors](https://github.com/prototux/AARE) and is licensed under the [GPL-3.0-or-later](LICENSE).

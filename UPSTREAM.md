# AARE baseline and synchronization

Use [v1.6.0](https://github.com/prototux/AARE/tree/5d726fcdb4df43ba06dc56e52979a0082579a7f0) at `5d726fcdb4df43ba06dc56e52979a0082579a7f0`. This matches the reported Z Fold7 and Lexus trial by release version. An untouched checkout built and projected locally before any Aura edits. A local debug APK has different signing and potentially different projection credentials from the tested release.

[Stock AARE manual and compatibility reports](https://github.com/prototux/AARE/blob/5d726fcdb4df43ba06dc56e52979a0082579a7f0/README.md) · [Upstream credits](docs/upstream-credits.md)

## Parked dashboard · 2026-12-16

The debug fork adapts the local [ambient prototype](prototype/index.html?ambient) into Compose and vector drawables. The Aura debug asset task keeps the silent Silk fallback. The wallpaper switcher uses phone photo grants and keeps its selected URI out of backups. Preserve [media credits](prototype/assets/CREDITS.txt) with the assets. Keep dock presentation separate from the upstream driving shell and retain notification ownership checks when merging dialer changes.

## Phone · 2026-12-16

The parked Phone pane shares Android directory queries with the stock Phone screen. Preserve the stock favourites and VoIP selection, the existing provider permission checks, and the verified dialer action owner when merging upstream changes. The browser keeps its call simulation.

## Audit on 2026-12-16

The [main snapshot](https://github.com/prototux/AARE/tree/641432555605df0f00dc1f5af25329965b5cd5dc) at `641432555605df0f00dc1f5af25329965b5cd5dc` is 604 commits ahead with 492 changed files. The comparison is source review. Main was not vehicle-tested here.

| Change since the tag | Impact on the fork |
| --- | --- |
| Video focus gating and timeout fallback (`6a9f9639`, `92544b5a`), stall monitoring (`54cd15b1`) and diagnostics (`f6ce181d`) | Candidate fixes for a reproduced black screen. Retest cold connections, focus loss, reconnect and decoder configuration together. |
| Discovery and wireless changes, including accepting clear discovery after TLS (`2bc25adb`) | Review compatibility and trust implications separately from UI work. |
| Audio capture replanning (`43357262`), Bluetooth LE knob support (`104c9431`), video player (`2db63326`) and more Media3 dependencies | Audit permissions and idle cost before adopting. Unneeded for the scaffold. |
| `3133a220` removes the built-in phone identity path and adds update-check control. Main also changes default version metadata. | Test certificate acceptance before changing baseline. Keep APK signing, phone TLS identity and head-unit trust distinct. |

## Voice · 2026-12-16

On 2026-12-16 the disconnected preview gained the shared inbox and phone-mic voice session. On 2026-12-16 Aura mapped steering-wheel holds in CarSession and kept the stock button defaults. On 2026-12-16 Aura added automatic voice turns and optional parked personal context. The debug fork uses the existing OkHttp 4.10.0 dependency (Apache 2.0) directly for [OpenAI Realtime](docs/voice.md). Keep the helper and both temporary and personal credentials separate from signing and AARE identities. Review provider billing, privacy terms and consent before wider use.

## Build and scope

`settings.gradle.kts` includes `aap`, `app` and `headunit`. Gradle 9.9.1, AGP 9.5.2, Kotlin 2.4.21 and Compose BOM 2026.09.00 are pinned in the wrapper and version catalog. App min SDK is 23, compile and target are 37. The protocol uses protobuf-lite. The app uses AndroidX Car App, Compose, coroutines, Media3, Shizuku, hidden API access and optional Xposed integration. The desktop JVM client decodes with FFmpeg. No new library is required.

Retain the protocol, discovery, transports, encoder, focus and audio routing, microphone, touch and key mapping, vehicle sensors, privileged adapters, diagnostics and simulator. The existing tests cover framing, TLS, simulated sessions, policy, UI reachability and desktop behavior. See [Architecture](ARCHITECTURE.md) for ownership. Replace dashboard content first. Extract specific runtime responsibilities as new apps require them. Leave `aap` free of UI dependencies.

The manifest covers network, Bluetooth, location, foreground services, audio capture, phone, contacts, notifications, calendar and package discovery. Some routing permissions require privileged access. Request only what a tested path needs. Screen capture requires user consent. The Aura debug build uses only Shizuku for car audio. Video works without it. The stock build retains its audio options. Review vendor behavior and Android hidden API restrictions for each privileged feature.

## Sync procedure

The `aura` branch starts at the tag. Keep `upstream` pointed at AARE and use `origin` for the GitHub fork.

```sh
git fetch upstream --tags
git rev-parse v1.6.0 upstream/main
git log --oneline v1.6.0..upstream/main
git diff --stat v1.6.0 upstream/main
```

Review security and compatibility fixes first. Trial coherent changes with their tests on a separate branch from a clean Aura checkpoint. Prefer `git cherry-pick -x` for isolated fixes. For a new stable base, review the full range and merge on an integration branch. Preserve credits and the fallback, repeat both test matrices and record the resulting baseline here. Keep the known-good signed APK and its data intact until rollback is proven.

## Music · 2026-12-16

On 2026-12-16 Aura added Park simulation to the phone preview and Spotify song and podcast episode lookup to driving voice sessions. Parked Spotify search also supports browsing shows and excludes artist rows. Aura added a full-width podcast player and local resume positions for unfinished episodes. The protocol and stock driving restrictions are unchanged.

The parked player uses Android media sessions and the [Spotify Web API](https://developer.spotify.com/documentation/web-api) for private, non-commercial testing. No Spotify SDK is bundled. The white vector icon in `spotify_white.xml` comes from [Spotify’s design assets](https://developer.spotify.com/documentation/design) and remains Spotify’s mark. Preserve attribution, links and original artwork. Personal use does not establish approval for projection or audio capture. Review the [Developer Terms](https://developer.spotify.com/terms) and [Policy](https://developer.spotify.com/policy) before live integration or any distribution.

## Distribution

2026-12-17 · The inherited tag release job runs only in `prototux/AARE`. The fork's CI builds and tests source without publishing GitHub releases. The README cover is generated concept art. The [dashboard screenshots](https://github.com/lkuich/aura/releases/tag/dashboard-screenshots) show the Aura debug app on an API 36.1 emulator projecting to the desktop head unit at 1920×1080, with sample conversations and the public YouTube catalogue.

AARE and the [aasdk-derived definitions](aap/src/main/proto/NOTICE.md) use [GPL-3.0-or-later](LICENSE). Retain notices, attribution, warranty disclaimers and the GPL. Mark modified versions with the nature and date of changes. If conveying a derivative, license the covered work under the GPL and provide recipients corresponding source including build scripts through a compliant method. Assess installation information obligations if shipping a covered user product. Preserve the [DSEG font license](app/src/main/assets/licenses/DSEG-LICENSE.txt) and review bundled third-party terms. Android Auto branding, Google services and certificate rights require separate review.

Aura modifications on 2026-12-16 add the debug companion, Shizuku-only car audio policy, parked dashboard with photo selection, desktop frame diagnostics, smoke check and development notes. The 2026-12-16 Home update reuses the forecast worker with an optional Android locality, the phone photo grants and credited prototype stills. The 2026-12-16 dashboard parity update adds a scripted long press to the desktop peer and restores the prototype’s dock and divider proportions. The 2026-12-16 workspace change at `CarShell` adds full-area parked navigation and placeholder panes. Preserve upstream layout selection and overlay ordering at this merge point. On 2026-12-16 the Aura debug navigation pane added the [Mapbox Maps SDK](https://github.com/mapbox/mapbox-maps-android/blob/main/LICENSE.md) and subsequently the [Navigation SDK](https://github.com/mapbox/mapbox-navigation-android) and Search Box API for live guidance, subject to Mapbox terms and attribution. Keep these out of stock and release variants. On 2026-12-16 the parked Google Messages, Phone and YouTube demos added synthetic fixtures and packaged the local Form clip and photos with their [credits](prototype/assets/CREDITS.txt) in Aura debug only. On 2026-12-16 the Aura parked inbox added opt-in Android notification access and confirmed quick replies for Google Messages, WhatsApp, Facebook Messenger and Slack. On 2026-12-16 Aura added podcast controls through the existing Android media session and playback-only voice commands on the driving dashboard. On 2026-12-16 the Android YouTube pane replaced the Form fixture with public Atom feeds and the [YouTube embedded player](https://developers.google.com/youtube/terms/required-minimum-functionality). The browser prototype retains the credited clip. On 2026-12-16 the Aura companion added previews and individual removal for picker photos, preserving the parked album when more images are shared. Before distribution, review upstream's `v*` release workflow, signing secrets, update endpoints, application ID, provider authorities and [certificate handling](docs/certificates.md). Never commit or redistribute private keys. The tag can embed `AARE_PHONE_CERT` and `AARE_PHONE_KEY` as assets. Leave them unset for local builds.

On 2026-12-16 Aura debug added a locally generated RSA leaf with the TLS usages and ten-year lifetime of the public v1.6.0 APK certificate. The APK signing key is independent of projection authentication. No release key is used. For an unprovisioned Aura installation, keep the previous generated identity first if present and include the new leaf in AARE’s refusal rotation. Fresh installations start with the new leaf. Preserve stock behavior, provisioned identities, peer pinning and status-specific clock warnings when merging.

On 2026-12-16 Aura debug added late Shizuku audio startup in `CarSession`. Preserve listener cleanup and the existing capture and consent rules when merging upstream audio changes.

On 2026-12-16 the Aura dashboard and Messages adopted the OpenAI ChatGPT mark from the [local favicon](prototype/assets/chatgpt.svg) as an Android vector. The mark belongs to OpenAI. See the [brand guidelines](https://openai.com/brand/).

On 2026-12-16, Aura added contact lookup for recent SMS, parked Car App Library messaging, reviewed drafts and phone app handoffs. Preserve host validation, session callback checks and local consent when merging the host.

2026-12-16 · Aura Messages groups conversations and uses voice-only drafting. Preserve stock AARE’s independent keyboard and notification flows.

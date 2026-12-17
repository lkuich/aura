# Working on Aura

For an individual app, start with the [shared handoff and app briefs](docs/apps/README.md). Keep shell navigation in the shared workspace. The browser simulation is documented in [DESIGN.md](DESIGN.md).

Read [Architecture](ARCHITECTURE.md), [Upstream](UPSTREAM.md) and [Testing](TESTING.md) before changing projection. The baseline is AARE v1.6.0. Keep the development branch separate from upstream main.

- Trace the real caller, lifecycle and teardown. Extend the existing owner. Keep Android code out of `aap`, protocol logic out of Compose and application behavior independent of screen state.
- Keep the stock shell available. Preserve driving restrictions, certificate trust, caller checks, audio focus, consent, accessibility and non-touch navigation. Use `carClickable` and the existing car theme. Avoid high-frequency sensor reads in recomposing UI.
- Default to a dedicated emulator with an explicit `ANDROID_SERIAL`. Never clear phone data, install over the known-good vehicle setup, grant privileged access or publish a build as part of a routine check.
- Leave signing material, phone identities, local SDK paths, screenshots and diagnostic logs out of source control. Preserve licenses, attribution and dated change notes.
- Run the affected JVM tests. For dashboard changes build both flag states, run the emulator smoke check and inspect the captured frames. Document any hardware gaps. Keep the root guides current as decisions change.

```sh
./gradlew :aap:test :app:testDebugUnitTest :headunit:test :app:assembleDebug
./gradlew -Paura.dashboard=true :app:assembleDebug :headunit:installDist
# After pairing a dedicated emulator, with ANDROID_SERIAL set
adb install -r app/build/outputs/apk/debug/app-debug.apk
./tools/aura-smoke.sh
git diff --check
```

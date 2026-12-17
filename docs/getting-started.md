# Build and try Aura

The browser prototype opens directly from [its local HTML file](../prototype/index.html). The Android experiment is opt-in at build time. Without `-Paura.dashboard=true`, debug builds use stock AARE. Release builds use stock AARE too.

## Android setup

Use JDK 21 for the Gradle launcher and install the Android SDK. The wrapper provisions its pinned JDK 25 daemon if needed. FFmpeg is required for the desktop head unit.

### macOS

Install JDK 21, Android Studio and FFmpeg if needed. In Android Studio, install **Android SDK Command-line Tools (latest)** from SDK Manager.

```sh
brew install --cask temurin@21 android-studio
brew install ffmpeg
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;36.0.0" "emulator"
```

### Build

```sh
./gradlew -Paura.dashboard=true :app:assembleDebug :headunit:installDist
```

Use a dedicated emulator and set `ANDROID_SERIAL` to the emulator’s actual serial from `adb devices`. To create a new one, use Device Manager in Android Studio with an API 36.1 Google Play image for your CPU. The debug APK uses AARE’s application ID and a local debug signature, so Android rejects an in-place update of the official signed APK. Keep the working vehicle installation and its data intact.

```sh
export ANDROID_SERIAL=emulator-5554  # substitute your dedicated emulator's serial
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **Aura → Preview dashboard** while disconnected. The preview uses sample messages by default and shares the companion’s workspace and wallpaper preferences. For projected testing, follow [the desktop head-unit loop](../TESTING.md#local-loop).

### Optional features

- **Connection and car audio** · The companion manages USB or opt-in wireless projection. On Android 12 or later, **Car audio** can authorize Shizuku for Aura audio capture. [Companion guide](mobile-companion.md)
- **Maps and media** · Configure a public Mapbox token for live navigation or link a personal Spotify account for browsing. Local media controls work with eligible Android media sessions. [Navigation](apps/navigation.md) · [Music](apps/music.md) · [YouTube](apps/youtube.md)
- **Messages and Phone** · The sample inbox works without notification access. Live messages, recent SMS, contacts and call history require separate phone permissions. [Messages](apps/messages.md) · [Phone](apps/phone.md)
- **Voice** · The Realtime integration requires consent and OpenAI credentials. API charges apply. [Aura Voice setup](voice.md)

The [upstream AARE manual](https://github.com/prototux/AARE/blob/5d726fcdb4df43ba06dc56e52979a0082579a7f0/README.md) documents stock setup and head-unit compatibility. Its downloads and support channels are for AARE.

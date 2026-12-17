# Aura mobile companion

Android debug build · December 16, 2026

Set up the phone once while parked. On the next drive, leave it in your pocket. If something breaks, opening Aura should tell you what still works and what to do next.

## One screen

Use the same screen for first launch, everyday status and recovery. Give the next action the most space. Below it, keep five rows. Each opens a small sheet or the relevant Android control. No tabs, setup wizard or settings tree.

```text
First launch                     After setup

A U R A                          A U R A

Set up car audio                 Projecting to Lexus
Shizuku sends music and          Wireless
directions to your car.          Car audio ready

[ Set up Shizuku ]               [ Disconnect ]
[ Preview dashboard ]

Car audio       Set up  ›        Car audio       Shizuku  ›
Spotify         Connect ›        Spotify         Connected ›
Connection      Add car ›        Connection      Wireless ›
Dashboard       Default ›        Dashboard       6 photos ›
About me        Add context ›    About me        Edit context ›
```

Borrow the [dashboard concept’s](../DESIGN.md) dark surfaces, warm accent and clear type. Use scalable text, labelled status and 48 dp minimum touch targets. Leave the clock, dock, app panes and playback controls in the car.

## First drive

1. **Set up Shizuku.** Explain why routing audio needs privileged access. Link to [Shizuku](https://shizuku.rikka.app/download/) if missing, open it if stopped, or request authorization if running. Recheck on return. If declined, keep **Connection** available and wait for the owner to retry audio.
2. **Connect your car.** Show “Plug into the car’s Android Auto USB port” and **Set up wireless**. For wireless, guide the owner through Bluetooth pairing, request only the required permissions and let Android confirm Wi-Fi access.
3. **Review trust when requested.** Show the car identity, certificate fingerprint, **Trust** and **Cancel** in Aura even if notifications are off. Explain when to reconnect. Preserve first-use trust for Bluetooth-bonded wireless cars. A changed certificate always blocks connection until explicitly reviewed.

On return, show **Ready to connect** with a cable or wireless hint, **Connecting…** during negotiation, then **Projecting to [car]** once running. If the car rejects phone authentication, show the rejection, phone certificate and status in the companion and **Connection** until the next attempt. Keep the car’s trust decision intact. Closing Aura or locking the phone leaves the session alone. **Disconnect** ends it and stops automatic retries.

## What the five rows do

| Row | Owner controls |
| --- | --- |
| **About me** | Save or remove a free-form note shared with OpenAI in [parked voice sessions](voice.md). |
| **Car audio** | Show Shizuku status and the next repair action. No method picker. |
| **Spotify** | [Connect a personal app](apps/music.md), select this phone, manage notification and call permissions, or disconnect and clear pins. |
| **Connection** | Show the current or last car. Set up wireless, disable automatic connection or review a saved certificate. Confirm before removing trust. Bluetooth pairing stays intact. When Google’s Android Auto is installed, show its status and allow disabling it after confirmation or enabling it again. Use the existing Shizuku helper when authorized and link to Android app info otherwise. |
| **Dashboard** | **Phone** requests contacts, call history and phone access. Each list works independently when granted. The preview opens the system dialer for confirmation. **Enable navigation** opts into sending precise location, search and destination data to Mapbox. Request location only while in use. **Turn off navigation** ends guidance. Under **Featured photos**, use **Add photos** to share more images through Android’s picker. Checkmarks show the parked album. Tap a thumbnail to preview it, set it as wallpaper or remove it from Aura. **Clear all** asks for confirmation. Neither action deletes originals. Offer optional **Notification access** for Now Playing, directions and messages. **Live messages while parked** separately opts into Google Messages, WhatsApp, Facebook Messenger and Slack previews and confirmed voice replies. Under it, **Recent SMS history** separately requests read access for the latest five sent and received SMS texts. Contacts permission supplies names. **Conversations from car apps** separately requests conversations from compatible messaging services during parked projection. Turning off live messages disables both. Android app settings control the underlying permissions. |

Picking one photo applies it immediately, including a previously shared photo. Picking several adds them to Featured. The preview also offers a single-photo picker. The projected **Gallery** shows only shared images. Tap one to make it the wallpaper and include it in **Featured**. **Edit featured** lets you narrow the list. Cancelling preserves the selection. Skip unavailable images and use the default wallpaper when no photos remain.

While disconnected, **Preview dashboard** opens the Aura debug workspace in landscape. It reports Park to dashboard apps while active. Music searches and playback use the linked Spotify account. Live messages, optional SMS history and microphone entry follow Dashboard preferences. Confirmed replies to live notifications are real. Back from Home returns to the companion. Connecting a car closes the preview. Keep assistant, screen mirroring and tuning pages out of the companion. Leave the stock AARE interface available separately. Never bundle unrelated permission grants or changes to Android Auto into Shizuku setup.

In **Dashboard**, turn on **Use YouTube app while parked** to show the phone’s [active YouTube profile](apps/youtube.md#use-your-youtube-profile-while-parked) when you tap YouTube in the dock. Set up Shizuku in **Car audio** first. Anyone who can use the parked display can use that account.

## When audio needs attention

Shizuku is the only Aura route for media and guidance. If it stops, keep video running and **Disconnect** available. Show **Projecting to Lexus** above **Car audio unavailable**. Put the repair action in the audio row.

| Condition | What the owner sees |
| --- | --- |
| Android below 12 | **Car audio requires Android 12 or later.** Skip the install prompt. |
| Shizuku stopped after reboot | **Car audio unavailable · Open Shizuku**. Explain that wireless debugging startup must be repeated after reboot. |
| Authorization revoked | **Allow Aura in Shizuku**. Recheck after the owner returns. |
| Authorized but routing failed | **Car audio unavailable · Reconnect**. Keep the car name and connection status visible. |

Prefer separate music and guidance channels. If the phone rejects that policy, offer the existing Shizuku mix only with consent. Explain that it captures all phone audio and directions share music volume. Never switch to root, direct privileged routing or screen capture. Preserve audio focus and call handling.

## Acceptance checks

- A fresh install can project over USB with wireless, notification reading and photos declined. A paired wireless car reconnects with the phone locked and Aura closed.
- A changed certificate blocks projection until reviewed. Cancelling leaves the previous trust decision intact.
- Stopping Shizuku during projection shows the audio issue without ending video or requesting another capture method. Starting Shizuku or granting Aura permission during projection retries previously configured audio channels without reconnecting USB. Confirm the route and actual playback.
- Removing access to every selected photo restores Silk. Revoking notification access leaves connection and audio working.

The [debug flag](getting-started.md#build) selects this companion and the parked dashboard together. Wireless is opt-in on fresh installs. On supported Android 13+ phones, associate a trusted wireless car in **Connection** to allow background startup. Android can still require Wi-Fi confirmation. Verify locked-phone reconnect, focus and guidance volume on the parked Lexus.

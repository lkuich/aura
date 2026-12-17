# Phone · Calls

[Shared handoff](README.md) · 2026-12-16

## Set up the phone

In Aura on the handset, open **Dashboard → Phone → Allow phone access**. Android asks separately for contacts, call logs and phone permissions. **Manage phone permissions** opens the app settings if a prompt is unavailable. Some Android builds restrict call logs. Granting access to one list leaves the other permission unchanged.

## Use Phone

- **Recents** shows the last 100 Android call-log entries, including repeated calls. Missed calls appear in coral. Private numbers cannot be called back.
- **Contacts** lists saved phone numbers and their labels. Contact photos fall back to initials. Names missing from the log can be matched to a saved number when contact access is allowed.
- Tap GPT beside the directory tabs to look up a contact by voice. Tap GPT beside the handset to dictate a number. Voice lookup alone never places a call.
- Select an entry to review its number. Tap the gold handset to call. Wide panes show the keypad alongside the list. Narrow panes open a dedicated keypad with a back arrow. Hold zero for + or hold Delete to clear the number.
- In a parked projection, Aura requests calls through Android Telecom. Use the system dialer for emergency numbers, service codes and extensions. The disconnected dashboard preview hands the number to the system dialer for confirmation.
- The dock and Phone share ringing and active call controls. The dialer must provide a supported action for mute. Existing hardware buttons, system audio routing and driving restrictions still apply.

## Implementation and checks

On 2026-12-16 [Aura Voice](../voice.md) added parked access to Phone tabs, name searches, filtered recent calls and single-use call review. The projected dashboard requires a local Call press. In disconnected preview the phone microphone supports the same voice lookup and review. Pressing Call hands off to the system dialer.

The stock phone screen and Aura use the same Android provider queries in `PhoneDirectory.kt`. Aura reads the selected list off the main thread and observes changes while visible. `PhoneStatusBridge` resolves caller identity, `CarRuntime` owns call state and checks parked eligibility, and `Calls` handles Telecom. The [browser prototype](../../prototype/index.html?ambient) uses fictional data.

Run `PhoneDirectoryTest` and `ContactCalleesTest`. On a dedicated emulator, seed synthetic contacts and calls, check denied permissions and verify the preview stops at the system dialer. Simulate ringing through the emulator modem, answer and end, and check that Recents refreshes. Carrier calling, multi-SIM selection, dialer-specific actions and vehicle audio need separate hardware validation.

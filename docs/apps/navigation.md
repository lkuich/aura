# Navigation · Mapbox

[Shared handoff](README.md) · 2026-12-16 · Owner of maps and route guidance. The shell owns workspace navigation.

## Online guidance · 2026-12-16

Use `-Paura.dashboard=true` and a public Mapbox token in `AURA_MAPBOX_PUBLIC_TOKEN` in your user Gradle properties. The Aura debug APK includes this recoverable public token and the Maps and Navigation SDKs. Keep secret tokens out of the build. The account needs Search Box and Directions access. Usage may incur Mapbox charges.

1. On the phone, open **Dashboard → Enable navigation**, allow precise location while in use and turn on Android location. The opt-in stays on this installation. The phone’s **Turn off navigation** control ends guidance.
2. Open Navigation in the parked workspace. Until the first reliable fix the map has a default Vancouver view with no vehicle. The magnifying glass opens **Destinations**. Tap GPT and say a place or address to send the completed text and location to [Search Box](https://docs.mapbox.com/api/search/search-box/). Results are temporary.
3. Select a destination for a top-down preview of the traffic-aware driving route. The white ring marks the start and the gold pin marks the destination. Check the travel time, distance and arrival time. **Back** returns to the same results. **Start** activates the displayed route and restores the chosen map view.
4. Tap the turn or the arrival estimate to reopen Destinations. The current trip continues until you tap **Start** on a replacement. The **×** beside the estimate ends guidance. The check mark clears an arrival.
5. The layers icon switches from Mapbox Standard’s 3D night view to an overhead map. The cube brings back perspective. These controls keep the current route and zoom.
6. Drag to suspend tracking and use **Recenter** to follow again. Hardware focus exposes directional pan controls. The parked dashboard retains the trip across Home, Phone and changes in pane width or side. Tapping the larger map leaves the split unchanged.

Tap a status icon to see its explanation. Mint signals work in progress, gold indicates a problem. A crossed-out GPS icon with a dimmed vehicle means the last fix has expired.

Location fixes older than 15 seconds or with accuracy worse than 100 metres cannot start a trip. A stale fix or network loss suppresses turn instructions. Mapbox may cache data internally. Aura has no offline download or offline routing workflow. The browser prototype retains its Vancouver fixtures. There is no live voice, cluster output or moving-vehicle mode in this slice.

## Acceptance

Use the [projection checklist](../../TESTING.md). Check search, no results, local Back, replacement, cancellation and off-route recovery. Inspect compact, wide and swapped map frames for attribution and legible directions. Verify a pan never expands the pane. Verify teardown on permission loss, restricted driving and disconnect. Keep real addresses, tokens and diagnostics out of source control.

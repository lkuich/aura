#!/bin/sh
# Run after pairing the desktop head unit with a fresh AVD and installing the Aura debug APK.
set -eu
cd "$(dirname "$0")/.."
case "${ANDROID_SERIAL:-}" in
    emulator-*) ;;
    *) echo 'Set ANDROID_SERIAL to the test emulator from adb devices.' >&2; exit 1 ;;
esac
out=$(mktemp -d "${TMPDIR:-/tmp}/aura.XXXXXX")
echo "Projection screenshots and logs in $out"
adb logcat -T 1 -s Aura AareSession > "$out/phone.log" &
logger_pid=$!
# Default 1280x720, Navigation preferred on the left. Choose Music, focus Navigation,
# tap the large map, switch apps, return Home, then exercise focus, wallpaper menus and fallback.
# Use up to three shared photos so the gallery occupies one row.
./headunit.sh --route none --headless "$out" \
    --script 'park@1 tap:544,676@5 tap:448,676@7 tap:330,340@10 tap:640,678@16 tap:736,678@18 tap:832,678@20 key:4@23 tap:640,320@26 tap:640,320@29 hold:640,320@32 tap:976,279@36 key:4@39 tap:860,279@42 key:22@44.5 key:22@45.5 key:4@47 key:4@50 drive@53 park@57 bye@61' > "$out/hu.log" 2>&1 &
hu_pid=$!
trap 'kill "$hu_pid" "$logger_pid" 2>/dev/null || true' EXIT
trap 'exit 1' INT TERM

# The script starts over on reconnect. Require a second video stream after bye.
for i in $(seq 1 90); do
    kill -0 "$hu_pid" || { tail "$out/hu.log"; exit 1; }
    if awk '/^script: bye/ { bye=1 } bye && /^video started/ { ok=1 } END { exit !ok }' "$out/hu.log"; then
        grep -q 'touch dispatchMs=' "$out/phone.log"
        grep -q 'page=Apps .*large=Navigation expanded=false' "$out/phone.log"
        if grep -q 'expanded=true' "$out/phone.log"; then
            echo 'Unexpected 90/10 layout'
            exit 1
        fi
        for app in Music Messages Phone YouTube; do
            grep -q "page=Apps left=Navigation right=$app .*expanded=false" "$out/phone.log"
        done
        grep -q 'page=Focus' "$out/phone.log"
        awk '
            /page=Gallery/ { gallery=1 }
            gallery && /page=Layout/ { layout=1 }
            layout && /page=Background/ { back=1 }
            back && /page=Home/ { home=1 }
            END { exit !home }
        ' "$out/phone.log"
        grep -q 'key dispatchMs=' "$out/phone.log"
        grep -q '^decoded:' "$out/hu.log"
        test -s "$out/latest.png"
        echo 'Touch, navigation, key dispatch, decoding and video restart observed. Review the PNGs for Back and driving restrictions.'
        exit 0
    fi
    sleep 1
done
tail "$out/hu.log"
exit 1

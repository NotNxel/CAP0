#!/usr/bin/env bash
# Installs the APK on the CI emulator, walks every tab and captures screenshots + logs.
set -x
PKG=com.cap0.studio
ACT="$PKG/.MainActivity"
OUT=shots
mkdir -p "$OUT"
APK=$(ls apk/*.apk | head -n1)

adb wait-for-device
adb shell getprop ro.build.version.release
adb install -r -g "$APK" > "$OUT/install.txt" 2>&1 || { echo "INSTALL FAILED" >> "$OUT/install.txt"; }
adb logcat -c
adb logcat -v time > "$OUT/logcat-stream.txt" 2>&1 &
LOGPID=$!

alive() { timeout 10 adb get-state 2>/dev/null | grep -q device; }
shot() {
  if alive; then timeout 40 adb exec-out screencap -p > "$OUT/$1.png"; echo "$(date -u +%T) shot $1" >> "$OUT/timeline.txt"
  else echo "$(date -u +%T) $1 skipped: device offline" >> "$OUT/timeline.txt"; fi
}
go() { alive && timeout 45 adb shell am start -n "$ACT" "$@" > /dev/null 2>&1; }

go --ei cap0.tab 0
sleep 25
shot 01_studio
go --ei cap0.tab 0 --es cap0.open snapshot
sleep 7
go --ei cap0.tab 0 --es cap0.open nopost
sleep 4
go --ei cap0.tab 0 --es cap0.open snapshot
sleep 7
shot 01b_studio_nopost
go --ei cap0.tab 0 --es cap0.open opaque
sleep 10
go --ei cap0.tab 0 --es cap0.open snapshot
sleep 7
shot 01c_studio_opaque
go --ei cap0.tab 0 --es cap0.open surface
sleep 10
go --ei cap0.tab 0 --es cap0.open snapshot
sleep 7
shot 01d_studio_surface
adb shell ls -la /sdcard/Pictures/CAP0/ > "$OUT/pictures.txt" 2>&1
for i in 1 2 3 4; do adb pull /sdcard/Pictures/CAP0/cap0_snap_$i.png "$OUT/00_snap_$i.png" >> "$OUT/pictures.txt" 2>&1; done
adb logcat -d -v time | grep -E "CAP0|Filament|AndroidRuntime|FATAL" > "$OUT/logcat-early.txt"

go --ei cap0.tab 0 --es cap0.open wardrobe
sleep 5
shot 02_wardrobe

go --ei cap0.tab 0 --es cap0.open body
sleep 4
shot 03_body

go --ei cap0.tab 0 --es cap0.open fit
sleep 3
shot 03b_fit

go --ei cap0.tab 1
sleep 7
shot 04_scanner

go --ei cap0.tab 2
sleep 4
shot 05_wishlist

go --ei cap0.tab 2 --es cap0.open detail
sleep 4
shot 05b_wishlist_detail

go --ei cap0.tab 3
sleep 3
shot 06_outsmart

go --ei cap0.tab 3 --es cap0.open generate
sleep 8
shot 07_outsmart_result

go --ei cap0.tab 4
sleep 4
shot 08_vault

go --ei cap0.tab 4 --es cap0.open laundry
sleep 3
shot 08b_laundry

go --ei cap0.tab 0 --es cap0.theme light
sleep 6
shot 09_studio_light

go --ei cap0.tab 2 --es cap0.theme light
sleep 3
shot 10_wishlist_light

go --ei cap0.tab 4 --es cap0.theme light
sleep 3
shot 11_vault_light

go --ei cap0.tab 0 --es cap0.theme dark --es cap0.open hero
sleep 6
shot 12_studio_hero

adb shell "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Check out this product on Myntra https://www.myntra.com/tshirts/roadster/roadster-men-black-solid-round-neck-pure-cotton-t-shirt/1700944/buy' -n $ACT" > /dev/null 2>&1
sleep 18
shot 13_share_import

kill $LOGPID 2>/dev/null
grep -E "CAP0|Filament|AndroidRuntime|FATAL|ANR" "$OUT/logcat-stream.txt" | tail -400 > "$OUT/logcat-cap0-stream.txt"
adb shell dumpsys gfxinfo "$PKG" > "$OUT/gfxinfo.txt" 2>&1
adb logcat -d -v time > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
grep -E "CAP0|FATAL|AndroidRuntime|Filament|libc " "$OUT/logcat.txt" | tail -300 > "$OUT/logcat-cap0.txt"
exit 0

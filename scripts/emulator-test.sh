#!/usr/bin/env bash
# Emulator check for Plant Care Life. Needs a running emulator (or any adb device) and a debug APK.
# Silent: run the emulator with -no-audio; this script also turns every volume to 0.
#
#   ./scripts/emulator-test.sh [path/to/app-debug.apk] [output folder]
#
# Prints PASS or FAIL for each check, saves screenshots to the output folder, exits 1 if anything failed.
set -u
APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
OUT="${2:-emulator-test-output}"
PKG=systems.victis.plantcare
mkdir -p "$OUT"
FAILS=0
pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILS=$((FAILS + 1)); }
skip() { echo "SKIP  $1"; }
sh() { adb shell "$@" | tr -d '\r'; }
shot() { adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true; }
ui() { # fresh screen dump (an old dump is never reused)
  sleep "${1:-2}"
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  for _ in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    X=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr -d '\r')
    grep -q '<hierarchy' <<<"$X" && { echo "$X"; return; }
    sleep 1
  done
  echo ""
}
has() { grep -qE -- "$2" <<<"$1"; }
seen() { echo "      on screen: $(grep -o 'text="[^"]*"' <<<"$1" | grep -v 'text=""' | cut -d'"' -f2 | head -40 | paste -sd'|')"; }
size() { sh wm size | grep -o '[0-9]*x[0-9]*' | tail -1; }
swipe_up() { local wh w h; wh=$(size); w=${wh%x*}; h=${wh#*x}; adb shell input swipe $((w / 2)) $((h * 7 / 10)) $((w / 2)) $((h * 3 / 10)) 300; }
swipe_down() { local wh w h; wh=$(size); w=${wh%x*}; h=${wh#*x}; adb shell input swipe $((w / 2)) $((h * 3 / 10)) $((w / 2)) $((h * 8 / 10)) 200; }
top() { for _ in 1 2 3 4 5 6; do swipe_down; done; sleep 1; }
keyboard_away() { sh dumpsys input_method | grep -q 'mInputShown=true' && { sh input keyevent KEYCODE_BACK; sleep 1; }; return 0; }
# Taps the first view whose attribute $1 (text or content-desc) fully matches extended regex $2.
# Scrolls down to look for it, up to 8 times. Returns 1 if not found.
tap() {
  local xml b
  for _ in 1 2 3 4 5 6 7 8 9; do
    xml=$(ui 1)
    b=$(grep -oE "$1=\"($2)\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" <<<"$xml" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tail -1)
    if [ -n "$b" ]; then
      read -r x1 y1 x2 y2 < <(tr -s '[],' ' ' <<<"$b")
      adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); return 0
    fi
    keyboard_away; swipe_up
  done
  return 1
}
tap_text() { tap text "$1"; }
# Looks for extended regex $1 on screen, scrolling down up to 6 times. Leaves the last dump in XML.
find() { for _ in 1 2 3 4 5 6 7; do XML=$(ui 1); has "$XML" "$1" && return 0; keyboard_away; swipe_up; done; return 1; }
data() { sh run-as $PKG cat files/plants.json 2>/dev/null; }
start() { sh am start -W -n $PKG/.MainActivity >/dev/null; }
restart() { sh am force-stop $PKG; start; }

adb wait-for-device
SDK=$(sh getprop ro.build.version.sdk)
echo "Device Android SDK $SDK"
for s in 0 1 2 3 4 5 6 7 8 9 10; do sh media volume --stream $s --set 0 >/dev/null 2>&1 || true; done
sh cmd notification set_dnd priority >/dev/null 2>&1 || true

DAY=$(sh date +%Y-%m-%d)
TODAY=$(( $(date -u -d "$DAY" +%s) / 86400 ))
echo "Device date $DAY (day $TODAY)"

# 1. Install
if adb install -r -g "$APK" >/dev/null; then pass "1 installs"; else fail "1 installs"; echo "Can't go on without the app."; exit 1; fi

# 2. Only notifications and restart, plus the optional internet and network state used only by Report a bug.
# Derek, 2026-12-07: "add the internet permission and say internet permission is optional for all these apps. It only is ever needed for you to send us a bug report".
PERMS=$(sh dumpsys package $PKG | sed -n '/requested permissions:/,/install permissions:/p')
EXTRA=$(grep -o 'android.permission.[A-Z_]*' <<<"$PERMS" | sort -u | grep -v -x -E 'android.permission.(POST_NOTIFICATIONS|RECEIVE_BOOT_COMPLETED|INTERNET|ACCESS_NETWORK_STATE)' || true)
if [ -z "$EXTRA" ]; then pass "2 asks only for notifications, restart and the bug report's internet"; else fail "2 unexpected permissions: $EXTRA"; fi

# 3. First start
start
XML=$(ui 4)
if has "$XML" 'Add your first plant'; then pass "3 first start invites a first plant"; else fail "3 first start"; seen "$XML"; fi
shot 01-first-start

# 4. Add a pothos from the guide, watered today, in the kitchen
tap_text "Add a plant"
XML=$(ui 2)
if has "$XML" 'content-desc="African violet, also called'; then pass "4 guide list shows"; else fail "4 guide list shows"; seen "$XML"; fi
tap content-desc "Search the plant guide"; sleep 1
adb shell input text "devil"
XML=$(ui 2)
if has "$XML" 'content-desc="Pothos, also called' && ! has "$XML" 'content-desc="Boston fern'; then pass "4b search by another name finds pothos"; else fail "4b search"; seen "$XML"; fi
shot 02-search
tap content-desc "Pothos, also called[^\"]*"
XML=$(ui 2)
if has "$XML" 'text="New plant"' && has "$XML" 'Poisonous to cats and dogs'; then pass "4c guide fills in the plant, with pet warning"; else fail "4c new plant screen"; seen "$XML"; fi
shot 03-new-plant
keyboard_away
tap_text "Kitchen"
if find 'text="7 days"'; then pass "4d schedule filled from the guide"; else fail "4d schedule filled"; seen "$XML"; fi
tap_text "Today"
tap_text "Save plant"
sleep 2; top
if find 'Nothing needs doing today' && find 'All plants \(1\)'; then pass "4e saved; watered today so nothing due"; else fail "4e saved"; seen "$XML"; fi
D=$(data)
if grep -q '"species": *"pothos"' <<<"$D" && grep -q '"room": *"Kitchen"' <<<"$D"; then pass "4f saved on the phone with its guide entry"; else fail "4f saved data"; echo "$D" | head -30; fi

# 5. Add a Boston fern, not sure when watered, also in the kitchen
top
tap_text "Add a plant"
tap content-desc "Search the plant guide"; sleep 1
adb shell input text "fern"
keyboard_away
tap content-desc "Boston fern, also called[^\"]*"
sleep 2; keyboard_away
tap_text "Kitchen"
tap_text "Save plant"
sleep 2; top; XML=$(ui 1)
if has "$XML" 'text="Boston fern"' && has "$XML" 'text="Water today"' && has "$XML" 'text="Watered"'; then pass "5 new fern is due today"; else fail "5 fern due"; seen "$XML"; fi
shot 04-today

# 6. Watered, then undo
tap_text "Watered"
XML=$(ui 2)
if has "$XML" 'Nothing needs doing today' && has "$XML" 'text="Undo: watered Boston fern"'; then pass "6 watered clears it, offers undo"; else fail "6 watered"; seen "$XML"; fi
tap_text "Undo: watered Boston fern"
XML=$(ui 2)
if has "$XML" 'text="Water today"'; then pass "6b undo brings it back"; else fail "6b undo"; seen "$XML"; fi

# 7. Inject plants with history: one watered every 10 days on a 7-day schedule, one wet, one to mist
sh am force-stop $PKG
cat > "$OUT/plants.json" <<EOF
{"format":"plant-care","version":1,"plants":[
 $(data | python3 -c 'import json,sys; d=json.load(sys.stdin); print(",".join(json.dumps(p) for p in d["plants"]))'),
 {"id":"t1","name":"Hall monstera","room":"Kitchen","species":"monstera","waterSummer":7,"waterWinter":7,"created":$((TODAY-60)),
  "last":{"water":$((TODAY-10))},"log":[[$((TODAY-50)),"water","done"],[$((TODAY-40)),"water","done"],[$((TODAY-30)),"water","done"],[$((TODAY-20)),"water","done"],[$((TODAY-10)),"water","done"]]},
 {"id":"t2","name":"Desk calathea","room":"Office","species":"calathea","waterSummer":5,"waterWinter":8,"created":$((TODAY-30)),
  "last":{"water":$((TODAY-9)),"mist":$((TODAY-3))},"every":{"mist":3},"log":[]}
]}
EOF
adb shell "run-as $PKG sh -c 'cat > files/plants.json'" < "$OUT/plants.json"
start
XML=$(ui 3)
if has "$XML" "Hall monstera: you.ve been watering about every 10 days, not 7"; then pass "7 learns the real rhythm and suggests 10 days"; else fail "7 suggestion"; seen "$XML"; fi
shot 05-suggestion
tap_text "Use 10 days"
sleep 2
D=$(data)
if python3 -c 'import json,sys; d=json.loads(sys.argv[1]); p=[x for x in d["plants"] if x["id"]=="t1"][0]; sys.exit(0 if p["waterSummer"]==10 and p["waterWinter"]==10 else 1)' "$D"; then pass "7b schedule changed to 10 days"; else fail "7b schedule changed"; fi
XML=$(ui 2)
if ! has "$XML" "you.ve been watering about"; then pass "7c suggestion gone"; else fail "7c suggestion gone"; seen "$XML"; fi

# 7d. Two waterings due in the kitchen (fern, monstera): one button waters both
top
if tap text "Water all 2 in Kitchen"; then
  sleep 2; XML=$(ui 1)
  D=$(data)
  if python3 -c 'import json,sys; d=json.loads(sys.argv[1]); t=int(sys.argv[2]); k=[p for p in d["plants"] if p["room"]=="Kitchen"]; sys.exit(0 if len(k)==3 and all(p.get("last",{}).get("water")==t for p in k) else 1)' "$D" "$TODAY"; then
    pass "7d water all 2 in Kitchen waters both"; else fail "7d water all saved"; fi
else fail "7d water-all-in-room button"; seen "$XML"; fi

# 8. Still wet and mist
top
XML=$(ui 2)
if has "$XML" 'text="Desk calathea"' && has "$XML" 'text="Mist today"'; then pass "8 mist reminder shows"; else fail "8 mist reminder"; seen "$XML"; fi
# Office: calathea water is due (9 days on an 8-day winter schedule). Its Still wet button:
tap content-desc "Soil still wet[^\"]*"   # first one on screen in room order
sleep 2
D=$(data)
if grep -q '"snooze"' <<<"$D" && python3 -c 'import json,sys; d=json.loads(sys.argv[1]); s=[p.get("snooze",{}).get("water") for p in d["plants"]]; sys.exit(0 if any(x and x>='"$TODAY"' for x in s) else 1)' "$D"; then
  pass "8b still wet asks again later"; else fail "8b still wet"; fi
tap_text "Done"
sleep 2
if data | grep -q '"mist"'; then pass "8c mist done saved"; else fail "8c mist done"; fi
shot 06-after-answers

# 10. Plant page and light meter
top
tap text "Pothos .{1,2} Kitchen[^\"]*"
XML=$(ui 2)
if has "$XML" 'text="Pothos"' && has "$XML" 'Water every 1?[0-9] days now' && find 'Poisonous to cats and dogs if chewed'; then pass "10 plant page"; else fail "10 plant page"; seen "$XML"; fi
shot 07-plant
tap_text "Check the light here"
XML=$(ui 2)
if has "$XML" 'Light for Pothos'; then pass "10b light meter opens for the plant"; else fail "10b light meter"; seen "$XML"; fi
if adb emu sensor set light 15000 >/dev/null 2>&1; then
  XML=$(ui 3)
  if has "$XML" 'Good spot for this plant'; then pass "10c 15,000 lux is a good spot for pothos"; else fail "10c light verdict good"; seen "$XML"; fi
  shot 08-light
  adb emu sensor set light 300 >/dev/null 2>&1
  XML=$(ui 4)
  if has "$XML" 'Too dark for this plant'; then pass "10d 300 lux is too dark"; else fail "10d light verdict dark"; seen "$XML"; fi
else
  skip "10c-d emulator light sensor can't be set"
fi
sh input keyevent KEYCODE_BACK; sleep 1; sh input keyevent KEYCODE_BACK; sleep 1

# 11. Going away: tomorrow for a week
top
tap_text "Going away"
tap_text "First day away"
XML=$(ui 2)
tap text "OK|Ok|ok" || tap text "Set"
XML=$(ui 3)
if has "$XML" 'Before you go' && has "$XML" "While you.re away"; then pass "11 trip plan shows"; else fail "11 trip plan"; seen "$XML"; fi
shot 09-trip
if tap_text "Send the list to a plant sitter"; then
  XML=$(ui 3)
  FOCUS=$(sh dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | head -2)
  # With only one app that can take the list, older Android skips the chooser and opens that app.
  if grep -qiE 'chooser|resolver|intentresolver' <<<"$FOCUS" || has "$XML" 'Send the plant list|Copy|Bluetooth'; then pass "11b sitter list opens the share sheet"
  elif [ -n "$FOCUS" ] && ! grep -q "$PKG" <<<"$FOCUS"; then pass "11b sitter list handed to the only app that takes it"
  else fail "11b share sheet"; seen "$XML"; fi
  for _ in 1 2 3; do sh dumpsys window | grep -E 'mCurrentFocus' | grep -q "$PKG" && break; sh input keyevent KEYCODE_BACK; sleep 1; done
else
  skip "11b no plant needs a sitter on this trip"
fi
tap_text "Clear the trip"; sleep 1
sh input keyevent KEYCODE_BACK; sleep 1

# 12. Reminders: one alarm set, test reminder posts a notification
if sh dumpsys alarm | grep -q "$PKG"; then pass "12 daily alarm is set"; else fail "12 daily alarm is set"; fi
top
tap_text "Settings and backup"
XML=$(ui 2)
if has "$XML" 'text="Remind me at [^"]+"'; then pass "12b settings show the reminder time"; else fail "12b settings"; seen "$XML"; fi
shot 10-settings
tap_text "Send a test reminder now"
sleep 2
N=$(sh dumpsys notification --noredact | grep -A 120 "pkg=$PKG" | head -160)
if grep -qE 'needs? care today|Test reminder' <<<"$N"; then pass "12c reminder notification posted"; else fail "12c reminder notification"; grep -E 'android\.(title|text)' <<<"$N" | head -5; fi
sh input keyevent KEYCODE_BACK; sleep 1

# 13. Kept after a restart
restart
XML=$(ui 3)
if has "$XML" 'All plants \(4\)'; then pass "13 four plants kept after restart"; else top; XML=$(ui 2); if has "$XML" 'All plants \(4\)'; then pass "13 four plants kept after restart"; else fail "13 kept after restart"; seen "$XML"; fi; fi

# 14. Dark mode
sh cmd uimode night yes >/dev/null 2>&1
restart
sleep 2; top
shot 11-dark
sh cmd uimode night no >/dev/null 2>&1

# 15. No crashes
if adb logcat -d -b crash | grep -q "$PKG"; then fail "15 no crashes"; adb logcat -d -b crash > "$OUT/crash.txt"; else pass "15 no crashes"; fi

echo
if [ "$FAILS" -eq 0 ]; then echo "All checks passed."; else echo "$FAILS check(s) failed."; fi
exit $(( FAILS > 0 ))

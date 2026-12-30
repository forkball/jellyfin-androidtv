#!/usr/bin/env bash
# Signs the debug app in to the demo server on a running TV emulator and takes screenshots.
# Usage: take.sh <apk> <session.json> <output folder>
set -euo pipefail

apk=$1 session=$2 out=$3
app=org.jellyfin.androidtv.debug
start=$app/org.jellyfin.androidtv.ui.startup.StartupActivity
value() { python3 -c 'import json,sys,uuid; v=json.load(open(sys.argv[1]))[sys.argv[2]]; print(uuid.UUID(v) if sys.argv[3:] else v)' "$session" "$@"; }
mkdir -p "$out"

adb install -r -g "$apk"
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $scale 0; done

# The app normally writes these two files after signing in
tmp=$(mktemp -d)
cat > "$tmp/authentication_store.json" <<JSON
{"version":2,"servers":{"$(value server id)":{"name":"Demo","address":"http://10.0.2.2:8096","version":"$(value version)","users":{"$(value user id)":{"name":"demo","access_token":"$(value token)"}}}}}
JSON
cat > "$tmp/authentication.xml" <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><int name="store_version" value="2" /><string name="last_server_id">$(value server id)</string><string name="last_user_id">$(value user id)</string></map>
XML
adb push "$tmp/." /data/local/tmp/signin/
adb shell chmod -R a+rX /data/local/tmp/signin
adb shell "run-as $app sh -c 'mkdir -p files shared_prefs && cp /data/local/tmp/signin/authentication_store.json files/ && cp /data/local/tmp/signin/authentication.xml shared_prefs/'"
adb shell rm -r /data/local/tmp/signin

shot() { adb exec-out screencap -p > "$out/$1.png"; echo "Saved $1"; }
open() { adb shell am force-stop $app; adb shell am start -W -n "$start" "$@" > /dev/null; }
wait_for_text() {
    for _ in $(seq 20); do
        adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
        if adb shell cat /sdcard/ui.xml 2> /dev/null | grep -qF "$1"; then return; fi
        sleep 2
    done
    shot "failed"
    echo "Did not find '$1' on the screen" >&2
    adb logcat -d -t 300 >&2
    return 1
}

adb logcat -c
open
wait_for_text "Movies"
sleep 12
shot home
adb shell input keyevent DPAD_DOWN; sleep 4
shot home-row-2
adb shell input keyevent DPAD_DOWN; sleep 4
shot home-row-3
adb shell input keyevent DPAD_UP; adb shell input keyevent DPAD_UP; sleep 4
shot home-up-again

# The top bar opens a library
open
wait_for_text "Television"
sleep 12
adb shell input keyevent DPAD_UP; sleep 2
adb shell input keyevent DPAD_RIGHT; sleep 2
shot home-top-bar
adb shell input keyevent DPAD_CENTER
wait_for_text "sorted by"
sleep 10
shot library
adb shell input keyevent BACK
wait_for_text "Show another"

open
wait_for_text "Television"
sleep 12
adb shell input keyevent DPAD_UP; sleep 2
adb shell input keyevent DPAD_RIGHT; adb shell input keyevent DPAD_RIGHT; sleep 1
adb shell input keyevent DPAD_CENTER
wait_for_text "from 'Shows'"
sleep 6
shot library-tv

# Playing a show, when there is one in the picks
open
wait_for_text "Show another"
sleep 12
adb shell input keyevent DPAD_RIGHT; adb shell input keyevent DPAD_RIGHT; sleep 1
for _ in $(seq 6); do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
    if adb shell cat /sdcard/ui.xml | grep -qF "TV-14"; then
        shot home-show
        adb shell input keyevent DPAD_LEFT; adb shell input keyevent DPAD_LEFT; sleep 1
        adb shell input keyevent DPAD_CENTER; sleep 10
        adb shell input keyevent DPAD_UP; sleep 2
        shot home-show-play
        break
    fi
    adb shell input keyevent DPAD_CENTER; sleep 3
done

# The buttons of the featured title
open
wait_for_text "Show another"
sleep 12
adb shell input keyevent DPAD_RIGHT; adb shell input keyevent DPAD_RIGHT; sleep 1
adb shell input keyevent DPAD_CENTER; sleep 5
shot home-another
adb shell input keyevent DPAD_LEFT; sleep 1
adb shell input keyevent DPAD_CENTER; sleep 8
shot home-more-info
adb shell input keyevent BACK
wait_for_text "Show another"
sleep 5
shot home-after-back
adb shell input keyevent DPAD_LEFT; adb shell input keyevent DPAD_LEFT; sleep 1
adb shell input keyevent DPAD_CENTER; sleep 10
shot home-play
if ! adb shell dumpsys media_session | grep -A 40 "$app" | grep -q "state=PLAYING"; then echo "Note: no playing media session found"; fi

open --es ItemId "$(value movie)"
wait_for_text "invented story"
sleep 6
shot movie

open --es ItemId "$(value series)"
wait_for_text "invented story"
sleep 6
shot series

if adb logcat -d | grep -A 30 "FATAL EXCEPTION"; then echo "The app crashed" >&2; exit 1; fi

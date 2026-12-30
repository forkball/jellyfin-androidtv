#!/usr/bin/env bash
# Signs the app in to the demo server on a running TV emulator and takes screenshots.
# Usage: take.sh <apk> <debug apk> <session.json> <output folder> <home|library|details>
set -euo pipefail

apk=$1 debug_apk=$2 session=$3 out=$4 part=$5
app=org.jellyfin.androidtv.debug
start=$app/org.jellyfin.androidtv.ui.startup.StartupActivity
value() { python3 -c 'import json,sys,uuid; v=json.load(open(sys.argv[1]))[sys.argv[2]]; print(uuid.UUID(v) if sys.argv[3:] else v)' "$session" "$@"; }
mkdir -p "$out"

# Only the files of the debug version can be written, so sign in with that one first
adb install -r -g "$debug_apk"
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
adb install -r -g "$apk"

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

press() { for key in "$@"; do adb shell input keyevent "DPAD_$key"; done; sleep 1; }

adb logcat -G 16M
adb logcat -c

# Taps something by its name
tap_text() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
    local spot
    spot=$(adb shell cat /sdcard/ui.xml | python3 -c 'import re,sys; m=re.search(r"text=\"%s\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"" % re.escape(sys.argv[1]), sys.stdin.read()); a,b,c,d=map(int,m.groups()); print((a+c)//2,(b+d)//2)' "$1")
    adb shell input tap $spot
    sleep 1
}

# Opens the first page of a library
open_library() { open --es ItemId "$(value "$1")" --ez ItemIsUserView true; wait_for_text "More info"; sleep 6; }

home_shots() {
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

# Playing a show. The picks are random, so look for one a few times
find_show() {
    for _ in $(seq 4); do
        open
        wait_for_text "More info"
        sleep 8
        press RIGHT RIGHT RIGHT
        for _ in $(seq 6); do
            adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
            if adb shell cat /sdcard/ui.xml | grep -qF "TV-14"; then return; fi
            press CENTER
            sleep 2
        done
    done
    echo "No show in the picks" >&2
    return 1
}
find_show
shot home-show
press LEFT LEFT LEFT
press CENTER; sleep 10
press UP; sleep 1
shot home-show-play

# The featured title moves on by itself after 10 seconds without input, and not while the remote is used
featured() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml | python3 -c 'import re,sys; x=sys.stdin.read(); n=[m for m in re.findall(r"<node [^>]*>", x) if re.search(r"featured_(title|logo|meta)\"", m)]; print(sorted(re.findall(r"(?:text|content-desc)=\"([^\"]+)\"", " ".join(n))))'; }
open
wait_for_text "More info"
sleep 3
press RIGHT
first=$(featured)
for _ in $(seq 7); do press RIGHT; press LEFT; done
held=$(featured)
sleep 13
moved=$(featured)
echo "Featured: $first, while using the remote: $held, after waiting: $moved"
[ "$first" = "$held" ] || { echo "The featured title changed while the remote was used" >&2; exit 1; }
[ "$first" != "$moved" ] || { echo "The featured title did not move on" >&2; exit 1; }

# The arrows go to the next title and back
open
wait_for_text "More info"
sleep 10
press RIGHT RIGHT RIGHT
press CENTER; sleep 4
shot home-next
press LEFT
press CENTER; sleep 4
shot home-previous
press LEFT
press CENTER; sleep 8
shot home-more-info
adb shell input keyevent BACK
wait_for_text "More info"
sleep 5
shot home-after-back
press LEFT LEFT
press CENTER; sleep 10
shot home-play


}

library_shots() {
# The top bar opens a library
open
wait_for_text "Television"
sleep 12
adb shell input keyevent DPAD_UP; sleep 2
adb shell input keyevent DPAD_RIGHT; sleep 2
shot home-top-bar
adb shell input keyevent DPAD_CENTER
wait_for_text "Continue watching"
sleep 10
shot library-home-movies
genre_rows() { adb logcat -d | grep -c "Adding the row of a genre" || true; }
# The library has 9 genres. Their rows are added while moving down
at_start=$(genre_rows)
for row in continue watchlist added genre; do adb shell input keyevent DPAD_DOWN; sleep 3; shot "library-home-movies-$row"; done
for _ in $(seq 9); do adb shell input keyevent DPAD_DOWN; sleep 1; done
sleep 3
shot library-home-movies-last
at_end=$(genre_rows)
echo "Genre rows at the start: $at_start, at the end: $at_end"
[ "$at_start" -le 3 ] || { echo "The rows of genres do not wait" >&2; exit 1; }
[ "$at_end" = 9 ] || { echo "Not every genre was added" >&2; exit 1; }
for _ in $(seq 13); do adb shell input keyevent DPAD_UP; done
adb shell input keyevent BACK
wait_for_text "More info"

open
wait_for_text "Television"
sleep 12
adb shell input keyevent DPAD_UP; sleep 2
adb shell input keyevent DPAD_RIGHT; adb shell input keyevent DPAD_RIGHT; sleep 1
adb shell input keyevent DPAD_CENTER
wait_for_text "Continue watching"
sleep 6
shot library-home-shows
adb shell input keyevent DPAD_DOWN; sleep 4
shot library-home-shows-row

# The menu of a library. Opens it with the remote, and taps the entries by their name
# Opens the menu of a library in the top bar
open_top_menu() {
    press UP
    if [ "$1" = shows ]; then press RIGHT RIGHT; else press RIGHT; fi
    press CENTER
    wait_for_text 'text="Collections"'
}
# Opens the menu of a grid from the poster on the left
open_grid_menu() { press UP; press CENTER; wait_for_text 'text="Collections"'; }

open_library library
open_top_menu movies
shot menu-movies
press DOWN; press CENTER
wait_for_text "from 'Movies'"
sleep 6
shot library
open_grid_menu
shot menu-grid
tap_text "Collections"
wait_for_text "from 'Collections'"
sleep 5
shot menu-collections
open_grid_menu
tap_text "Favorites"
wait_for_text "Favorites from"
sleep 5
shot menu-favorites
# Back goes to the first page, not through every view
adb shell input keyevent BACK
wait_for_text "More info"
sleep 3
shot library-home-after-back

open_library shows
open_top_menu shows
shot menu-shows
tap_text "All shows"
wait_for_text "from 'Shows'"
sleep 5
shot library-tv
open --es ItemId "$(value movie)"
wait_for_text "invented story"
sleep 6
shot movie
}

# Pages without titles select the library menu, not the filters
empty_shots() {
python3 .github/screenshots/clear_lists.py http://localhost:8096 "$session"
is_selected() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
    adb shell cat /sdcard/ui.xml | grep -oE '<node [^>]*>' | grep 'focused="true"' | grep -qF "text=\"$1\"" || { shot failed; echo "'$1' is not selected" >&2; exit 1; }
}
open_library library
press UP; press RIGHT; press CENTER
wait_for_text 'text="Collections"'
press DOWN DOWN; press CENTER
wait_for_text "No favorites yet"
is_selected "Favorites"
shot empty-favorites
press CENTER
wait_for_text 'text="Browse"'
# With the remote, because nothing is selected after a tap
press DOWN DOWN DOWN; press CENTER
wait_for_text "No collections yet"
is_selected "Collections"
shot empty-collections
# The buttons on the right are at the same place as on a page with titles
home_button() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
    adb shell cat /sdcard/ui.xml | grep -oE '<node [^>]*>' | grep 'content-desc="Home"' | grep -oE 'bounds="[^"]*"' | tail -1
}
empty=$(home_button)
press CENTER
wait_for_text 'text="Browse"'
press DOWN; press CENTER
wait_for_text "from 'Movies'"
sleep 5
filled=$(home_button)
echo "Home button on an empty page: $empty, on a page with titles: $filled"
[ -n "$empty" ] && [ "$empty" = "$filled" ] || { echo "The buttons moved" >&2; exit 1; }
}

# The pages of titles
details_shots() {
# Adding a show to an empty watchlist brings up its row
open_library shows
if adb shell cat /sdcard/ui.xml | grep -qF 'text="Watchlist"'; then echo "The watchlist should be empty" >&2; exit 1; fi
press RIGHT; press CENTER
wait_for_text "Add to watchlist"
sleep 4
press RIGHT RIGHT RIGHT
shot watchlist-add
press CENTER
wait_for_text "Remove from watchlist"
press CENTER
wait_for_text "Add to watchlist"
press CENTER
wait_for_text "Remove from watchlist"
shot watchlist-remove
adb shell input keyevent BACK
wait_for_text "More info"
sleep 6
press DOWN DOWN; sleep 3
wait_for_text 'text="Watchlist"'
shot watchlist-row

open --es ItemId "$(value series)"
wait_for_text "invented story"
sleep 6
shot series
}

# Each part can run on an emulator of their own
case $part in
    home) home_shots ;;
    library) library_shots ;;
    details) details_shots; empty_shots ;;
esac

if adb logcat -d | grep -A 30 "FATAL EXCEPTION"; then echo "The app crashed" >&2; exit 1; fi

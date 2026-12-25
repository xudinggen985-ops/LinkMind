#!/usr/bin/env bash
set -eu
mkdir -p report
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
image='system-images;android-34;default;x86_64'
sudo setfacl -m "u:$USER:rw" /dev/kvm || sudo chgrp "$(id -gn)" /dev/kvm
sdkmanager --list > /tmp/sdklist
if ! grep -Fq "$image" /tmp/sdklist; then image='system-images;android-34;google_apis;x86_64'; fi
sdkmanager "emulator" "$image" >/dev/null
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n lm -k "$image" -d pixel_4 --force
if ! test -f "$ANDROID_AVD_HOME/lm.ini"; then
  location="$(find "$HOME" -type f -name lm.ini -print -quit)"
  if test -n "$location"; then export ANDROID_AVD_HOME="$(dirname "$location")"; fi
fi
emulator -list-avds
emulator -list-avds | grep -x lm
emulator -avd lm -no-window -no-skin -cores 2 -memory 2304 -gpu swiftshader_indirect -noaudio -no-boot-anim -no-snapshot -no-metrics >/tmp/bootlog 2>&1 &
trap 'tail -15 /tmp/bootlog; adb emu kill || true' EXIT
timeout 150 adb wait-for-device
for i in {1..120}; do
  if adb shell getprop sys.boot_completed | grep -q 1; then break; fi
  sleep 2
done
pkg=com.linkmind.app
adb shell input keyevent 82
adb shell wm size 720x1500
adb shell wm density 300
adb shell settings put system screen_off_timeout 1800000
sleep 12
adb shell input keyevent 82
adb install -r legacy/app/build/outputs/apk/debug/app-debug.apk
adb shell run-as "$pkg" mkdir -p shared_prefs files
python3 - <<'PY'
import json,html
links=[dict(url='https://example.org/art/'+str(i),title='Sketchbook '+str(i),categories=[['Study','Art','Tools','Design'][i%4]],addedAt=1710000000000+i*86400000,pinned=i<3) for i in range(500)]
for name,content in [('linkmind','<string name="links">'+html.escape(json.dumps(links))+'</string><string name="language">en</string>'),('appearance','<boolean name="favicons" value="false"/><float name="opacity" value="0.6"/>'),('flow','<boolean name="check" value="false"/>')]:
 open('/tmp/'+name+'.xml','w').write('<map>'+content+'</map>')
PY
for f in appearance linkmind flow; do adb shell -T "run-as $pkg sh -c 'cat > shared_prefs/$f.xml'" </tmp/$f.xml; done
command -v convert || (sudo apt-get update -qq && sudo apt-get install -y imagemagick)
convert docs/images/logo.png -resize '1080x1920^' -gravity center -extent 1080x1920 -quality 95 /tmp/wall.jpg
adb shell -T "run-as $pkg sh -c 'cat > files/background.jpg'" </tmp/wall.jpg
adb logcat -c
function check_screen() {
    for attempt in 1 2 3; do
        adb shell uiautomator dump /sdcard/lm.xml >/dev/null || true
        adb shell cat /sdcard/lm.xml >report/"$1".xml
        if grep -q "Launcher isn't responding" report/"$1".xml; then
            adb shell input keyevent BACK
            sleep 3
            continue
        fi
        if grep -qi "$2" report/"$1".xml; then
            adb exec-out screencap -p >report/"$1".png
            echo "Verified $1: $2"
            return 0
        fi
        sleep 2
    done
    adb exec-out screencap -p >report/"$1-fail".png
    grep -o 'text="[^"]*"' report/"$1".xml | head -30
    adb logcat -d AndroidRuntime:E '*:S'
    return 1
}
function tap_ui() {
    python3 - "$1" "$2" <<'TAP'
import sys, re, subprocess, xml.etree.ElementTree as ET
for el in ET.parse('report/'+sys.argv[1]+'.xml').iter():
 if sys.argv[2] in [el.get('content-desc'),el.get('text')]:
  a,b,c,d=map(int,re.findall(r'\d+',el.get('bounds')))
  subprocess.check_call(['adb','shell','input','tap',str((a+c)//2),str((b+d)//2)])
  break
else: sys.exit(1)
TAP
    sleep 2
}
for build in baseline liquid; do
  if [ "$build" = liquid ]; then
    adb shell am force-stop "$pkg"
    adb install -r dist/LinkMind-V2.0.0.apk
  fi
  echo "Benchmark: $build"
  adb shell am start -W -S -n "$pkg/.MainActivity" >/dev/null
  sleep 5
  check_screen "$build-ready" '500 bookmarks'
  for n in 1 2 3; do
    adb shell am start -W -S -n "$pkg/.MainActivity" | tee -a "report/$build-start.txt"
    sleep 3
    adb shell pidof "$pkg" || { adb logcat -d AndroidRuntime:E '*:S'; exit 1; }
  done
  check_screen "$build-home" 'Sketchbook'
  adb shell dumpsys gfxinfo "$pkg" reset >/dev/null
  adb shell 'for i in 1 2 3 4 5; do input swipe 360 1170 360 360 560; done'
  sleep 3
  adb shell dumpsys gfxinfo "$pkg" >"report/$build-frames.txt"
  head -22 "report/$build-frames.txt"
  check_screen "$build-scroll" 'Sketchbook'
done
adb logcat -d -s LinkMind | tail -15
tap_ui liquid-scroll Galaxy
check_screen sky '500 stars'
tap_ui sky Rewind
check_screen rewind 'Shuffle'
tap_ui rewind Insights
check_screen stats 'Save activity'
adb shell input keyevent 4
sleep 2
check_screen back 'Sketchbook'
tap_ui back 'Add URL'
check_screen add 'Enter URL'
adb shell input keyevent 4
sleep 2
check_screen afterAdd 'Sketchbook'
tap_ui afterAdd Organize
check_screen organize 'Batch'
tap_ui organize Order
check_screen sorting 'Pinned links'
adb shell input keyevent 4
sleep 2
check_screen again 'Sketchbook'
tap_ui again Settings
check_screen settings 'Appearance'
tap_ui settings Appearance
check_screen glass 'Material'
tap_ui glass Canvas
check_screen canvas 'Live preview'
adb shell input keyevent 4
sleep 1
adb shell input keyevent 4
sleep 2
check_screen themed 'Sketchbook'
python3 - <<'METRICS'
from pathlib import Path
from statistics import median
import re
for build in ['baseline','liquid']:
    p=Path('report')
    times=list(map(int,re.findall(r'TotalTime: (\d+)',(p/(build+'-start.txt')).read_text())))
    stats=(p/(build+'-frames.txt')).read_text()
    frames=int(re.search(r'Total frames rendered: (\d+)',stats).group(1))
    print('RESULT:',build,'cold start median:',median(times),'ms, frames:',frames)
    assert len(times)==3 and frames>10
METRICS
adb install -r dist/LinkMind-V2.0.0-alongside.apk
adb shell am start -W -S -n com.linkmind.app.liquid/com.linkmind.app.MainActivity
sleep 3
check_screen alongside 'com.linkmind.app.liquid'
adb shell pidof com.linkmind.app.liquid
adb shell pm list packages | grep com.linkmind.app
if adb logcat -d AndroidRuntime:E '*:S' | grep -q 'FATAL EXCEPTION'; then adb logcat -d AndroidRuntime:E '*:S'; exit 1; fi

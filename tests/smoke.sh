#!/usr/bin/env bash
set -eu
mkdir -p report
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
image='system-images;android-34;google_apis;x86_64'
sudo setfacl -m "u:$USER:rw" /dev/kvm || sudo chgrp "$(id -gn)" /dev/kvm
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
emulator -avd lm -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -no-snapshot -no-metrics >/tmp/bootlog 2>&1 &
trap 'tail -15 /tmp/bootlog; adb emu kill || true' EXIT
timeout 150 adb wait-for-device
for i in {1..120}; do
  if adb shell getprop sys.boot_completed | grep -q 1; then break; fi
  sleep 2
done
pkg=com.linkmind.app
adb shell input keyevent 82
adb shell wm size 1080x2280
adb shell wm density 440
adb install -r app/build/outputs/apk/debug/app-debug.apk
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
for n in 1 2 3; do
  adb shell am start -W -S -n "$pkg/.MainActivity" | tee -a report/start.txt
  sleep 2
  adb shell pidof "$pkg" || { adb logcat -d AndroidRuntime:E '*:S'; exit 1; }
done
adb exec-out screencap -p >report/home.png
adb shell dumpsys gfxinfo "$pkg" reset >/dev/null
adb shell 'for i in 1 2 3 4 5; do input swipe 540 1750 540 500 450; done'
sleep 1
adb shell dumpsys gfxinfo "$pkg" >report/frames.txt
head -22 report/frames.txt
adb logcat -d -s LinkMind | tail -15
if grep -q 'versionName = "2.0.0"' app/build.gradle.kts; then
  adb shell input tap 100 135
  sleep 2
  adb exec-out screencap -p >report/galaxy.png
  adb shell uiautomator dump /sdcard/lm.xml >/dev/null
  adb shell cat /sdcard/lm.xml >report/lm.xml
  grep -o 'text="[^"]*"' report/lm.xml | head -22
  adb shell input keyevent 4
fi
if adb logcat -d AndroidRuntime:E '*:S' | grep -q 'FATAL EXCEPTION'; then adb logcat -d AndroidRuntime:E '*:S'; exit 1; fi

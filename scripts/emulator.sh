#!/usr/bin/env bash
# Runs on the CI emulator (API 35): generates the baseline profile from real navigation, then measures
# cold start of the R8 release build, installed with a throwaway key. Numbers are emulator numbers.
set -euo pipefail
mkdir -p emulator-evidence

adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
if ! ./gradlew :app:generateBaselineProfile; then
    python3 - <<'PY'
from pathlib import Path
from xml.etree import ElementTree as ET
for report in Path('benchmark/build/outputs').rglob('TEST-*.xml'):
    for failure in ET.parse(report).getroot().iter('failure'):
        print(failure.attrib.get('message', ''))
        print((failure.text or '')[:4000])
PY
    exit 1
fi
find app/src -path '*/generated/baselineProfiles/*.txt' -print -exec cp '{}' emulator-evidence/ ';'
test -s emulator-evidence/baseline-prof.txt
for kind in baseline startup; do
    profile="emulator-evidence/$kind-prof.txt"
    if [[ -s "$profile" ]]; then
        echo "TOOLS_PROFILE_BEGIN $kind"
        cat "$profile"
        echo
        echo "TOOLS_PROFILE_END $kind"
    fi
done

# Cold start of the real release build (R8, the committed profile if there is one), debug-signed.
./gradlew :app:assembleRelease
tools="$ANDROID_HOME/build-tools/37.0.0"
keytool -genkeypair -keystore "$RUNNER_TEMP/throwaway.jks" -storepass android -keypass android -alias t -keyalg RSA -keysize 2048 -validity 2 -dname "CN=throwaway" >/dev/null
"$tools/apksigner" sign --ks "$RUNNER_TEMP/throwaway.jks" --ks-pass pass:android --key-pass pass:android --out emulator-evidence/tools-release.apk app/build/outputs/apk/release/app-release-unsigned.apk
adb install -r emulator-evidence/tools-release.apk
adb shell am start -W -n ua.olex.tools/.MainActivity >/dev/null
sleep 5
adb shell input keyevent KEYCODE_HOME
adb shell cmd package compile -f -m speed-profile ua.olex.tools || true
for iteration in $(seq 1 7); do
    adb shell am force-stop ua.olex.tools
    sleep 1
    adb shell am start -W -n ua.olex.tools/.MainActivity
done | tee emulator-evidence/cold-start.txt
test "$(grep -c '^TotalTime: [0-9][0-9]*' emulator-evidence/cold-start.txt)" -eq 7
echo "TOOLS_COLD_START_MS $(grep '^TotalTime' emulator-evidence/cold-start.txt | awk '{print $2}' | tr '\n' ' ')"

for kind in baseline startup; do
    echo "TOOLS_PROFILE_RULES $kind $(grep -c . "emulator-evidence/$kind-prof.txt")"
done
python3 scripts/check_ui_state.py | tee emulator-evidence/ui-state.txt

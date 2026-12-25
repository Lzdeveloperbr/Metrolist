#!/usr/bin/env bash
# Usage: run.sh Lanfy.app OUTPUT_DIRECTORY
set -uo pipefail
app=$1; mkdir -p "$2"; out=$(cd "$2" && pwd)
cd "$(dirname "$0")"
udid=$(xcrun simctl list devices available --json | python3 -c '
import json, sys
found = [(runtime, device) for runtime, items in json.load(sys.stdin)["devices"].items() if ".iOS-" in runtime
         for device in items if device["name"].startswith("iPhone")]
found.sort(key=lambda item: item[0])
best = [device for _, device in found if device["name"] in ("iPhone 17", "iPhone 17e", "iPhone 16")] or [device for _, device in found]
print(best[-1]["udid"])
print(best[-1]["name"], file=sys.stderr)')
xcrun simctl boot "$udid"; xcrun simctl bootstatus "$udid" -b > /dev/null
xcrun simctl spawn "$udid" defaults write -g AppleLanguages -array pt-BR en
xcrun simctl spawn "$udid" defaults write -g AppleLocale -string pt_BR
xcrun simctl shutdown "$udid"; xcrun simctl boot "$udid"; xcrun simctl bootstatus "$udid" -b > /dev/null
xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 --wifiBars 3 --cellularBars 4
xcrun simctl install "$udid" "$app" || exit 1
xcrun simctl spawn "$udid" log stream --level debug --predicate 'process == "Metrolist"' > "$out/device.log" 2>&1 &
logger=$!
brew list xcodegen > /dev/null 2>&1 || brew install --quiet xcodegen
xcodegen generate --quiet
TEST_RUNNER_OUT="$out" xcodebuild test -project Drive.xcodeproj -scheme Drive -destination "id=$udid" \
  -derivedDataPath "$TMPDIR/drive" > "$out/xcodebuild.log" 2>&1
echo "xcodebuild ended with $?"
kill "$logger"
cp ~/Library/Logs/DiagnosticReports/Metrolist*.ips "$out/" 2> /dev/null
tail -c 3000000 "$out/device.log" > "$out/device.txt"; rm "$out/device.log"
grep -E "DRIVE|error:|failed" "$out/xcodebuild.log" | tail -150
ls "$out"

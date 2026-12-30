#!/bin/bash
# Inject UI events only on the local K2001 emulator. No phone commands.
set -euo pipefail
device() { adb -s emulator-5554 "$@"; }
[[ "$(device emu avd name | sed -n '1p' | tr -d '\r')" == K2001_HeadUnit ]] || exit 1
callEvent() {
    local event="$1"
    shift
    device shell am broadcast -a "com.bt.ACTION_BT_$event" "$@" app.ray.player | grep 'Broadcast completed'
}
device shell am start -W -n app.ray.player/.MainLayout
sleep 1
trap 'callEvent END_CALL' EXIT
callEvent INCOMING_NUMBER --es extra_phone_number 5550101
callEvent INCOMING_CALL
callEvent INCOMING_NAME --es extra_phone_name Alex
callEvent INCOMING_CALL
sleep 4
callEvent BEGIN_CALL_ONLINE
callEvent INCOMING_NAME --es extra_phone_name Alexander
sleep 5
callEvent END_CALL
trap - EXIT
callEvent INCOMING_NUMBER --es extra_phone_number 5550101

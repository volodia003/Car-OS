#!/bin/bash
set -eu
umask 077
devices=$(adb devices)
if [ "$#" -gt 1 ]; then exit 2; fi
serial=$(printf '%s\n' "$devices" | awk -v id="${1:-}" 'NR>1 && NF && (!id || id==$1) {n++; if ($2=="device") s=$1} END {if(n==1) print s}')
if [ -z "$serial" ]; then
  echo 'Нужна одна авторизованная магнитола. Проверь adb devices и укажи её через npm run diagnose -- SERIAL.' >&2
  exit 1
fi
model=$(adb -s "$serial" shell getprop ro.product.model)
echo "Устройство: $model"
mkdir -p reports
dir=$(mktemp -d "reports/$(date +%Y%m%d-%H%M%S)-XXXXXX")
failures=0
collect() {
  local name=$1
  shift
  if ! adb -s "$serial" shell "$@" > "$dir/$name.txt" 2>> "$dir/errors.txt"; then
    echo "$name" >> "$dir/errors.txt"
    failures=$((failures+1))
  fi
}
collect system 'for p in ro.product.manufacturer ro.product.model ro.board.platform ro.hardware ro.product.cpu.abilist ro.product.cpu.abi ro.build.version.release ro.build.version.sdk ro.build.display.id ro.build.version.security_patch ro.fota.platform ro.mcu.version; do echo "$p=$(getprop $p)"; done; uname -r; wm size; wm density; df /data; cat /proc/meminfo'
collect webview dumpsys webviewupdate
collect packages pm list packages -f
collect disabled pm list packages -d
collect services service list
collect memory dumpsys meminfo
collect cpu dumpsys cpuinfo
echo "Отчёт: $dir. Ошибок команд: $failures"
test "$failures" -eq 0

#!/bin/bash
set -eu
root="$(cd "$(dirname "$0")" && pwd)"
mode=preview
case "${2:---dry-run}" in
  --dry-run) ;;
  --apply) mode=apply ;;
  *) exit 2 ;;
esac
exec python3 "$root/packages.py" restore "${1:?Укажите ADB SERIAL}" "$mode"

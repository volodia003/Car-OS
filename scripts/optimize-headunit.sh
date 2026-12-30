#!/bin/bash
set -eu
root="$(cd "$(dirname "$0")" && pwd)"
mode=preview
case "${2:---dry-run}" in
  --dry-run) ;;
  --apply) mode=apply ;;
  *) exit 2 ;;
esac
if [[ "$mode" == apply && -z "${1:-}" ]]; then exit 2; fi
exec python3 "$root/packages.py" disable "${1:-offline}" "$mode"

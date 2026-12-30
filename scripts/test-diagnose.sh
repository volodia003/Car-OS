#!/bin/bash
set -eu
script="$PWD/scripts/diagnose.sh"
work=$(mktemp -d)
cd "$work"
cat >adb <<'MOCK'
#!/bin/bash
if [[ $1 == devices ]]; then
  printf 'List of devices attached\n%b\n' "$DEVICES"
  exit
fi
echo "$*" >> calls
[[ $1 == -s && $2 == car && $3 == shell ]] || exit 1
case "$4" in
  getprop|for\ *|dumpsys|pm|service) echo mock ;;
  *) exit 1 ;;
esac
MOCK
chmod +x adb
export PATH="$work:$PATH"
for devices in '' 'car unauthorized' 'car offline' 'car device\nphone device'; do
  if DEVICES="$devices" bash "$script" 2>/dev/null; then exit 1; fi
  test ! -f calls
done
DEVICES='phone device\ncar device' bash "$script" car
test "$(wc -l < calls)" -eq 8
test -s reports/*/system.txt
test ! -s reports/*/errors.txt
echo 'ADB mock tests passed'

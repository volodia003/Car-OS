import json, sys
from pathlib import Path

def memory(d):
    m = {}
    for p in d["processes"]:
        if p.get("pssKiB"):
            m[p["name"]] = m.get(p["name"], 0) + p["pssKiB"]
    return m

if len(sys.argv) > 1:
    files = list(map(Path, sys.argv[1:]))
else:
    files = sorted(Path("reports").glob("v3-*.json"))
    if not files:
        files = sorted(Path("reports").glob("v2-*.json"))

records = [json.loads(f.read_text()) for f in files]
if not records:
    sys.exit("Нет замеров 2.0/3.0")

rows = []
for f, d in zip(files, records):
    env = d.get("environment") or {}
    extra = ""
    if env:
        extra = " | adb:5555=%s su=%s" % (env.get("adbTcp5555Open"), bool(env.get("suPaths")))
    print(f.name, "v%s" % d.get("version"), d["modeLabel"], "RAM MiB", d.get("availableMiB"), "BT", d.get("btEnabled"), d.get("audio"), extra)
    rows.append(memory(d))

print("PSS MiB по замерам в порядке выше. Прочерк означает отсутствие данных.")
for name in sorted(set().union(*rows), key=lambda k: -max(m.get(k, 0) for m in rows)):
    print(" ".join("%6.1f" % (m[name] / 1024) if name in m else "     -" for m in rows), name)

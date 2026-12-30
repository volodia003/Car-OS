"""Reversible per-device package changes. Requires an existing ADB connection."""
import argparse
import fcntl
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
STATE = ROOT / "reports" / "packages"
PROTECTED = {
    "app.ray.player", "com.android.launcher", "com.android.chrome",
    "com.nwd.radio", "com.nwd.radio.service", "com.nwd.volumeview",
    "com.nwd.kernel", "com.nwd.backcar", "com.nwd.android.phone",
    "com.nwd.bt.music", "com.bt.bc03", "com.goodocom.gocsdk",
    "com.google.android.gms", "com.google.android.gsf",
    "com.google.android.gsf.login", "com.android.vending",
}


def validate(name):
    if not re.fullmatch(r'[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+', name) or name in PROTECTED:
        raise ValueError("Недопустимый или защищённый пакет: " + name)
    return name


def plan():
    lines = (ROOT / "debloat.txt").read_text().splitlines()
    packages = [line.partition('#')[0].strip() for line in lines]
    return sorted(set(validate(p) for p in packages if p))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("operation", choices=["disable", "restore"])
    parser.add_argument("device")
    parser.add_argument("mode", nargs="?", choices=["apply", "preview"], default="preview")
    args = parser.parse_args()
    restore = args.operation == "restore"
    if not restore and args.mode == "preview":
        print("Кандидаты без проверки устройства:", *plan(), sep="\n")
        return

    def shell(*cmd):
        return subprocess.check_output(["adb", "-s", args.device, "shell", *cmd],
                                       timeout=20, text=True).strip()

    def packages(flag):
        rows = shell("pm", "list", "packages", flag).splitlines()
        if not all(row.startswith("package:") for row in rows):
            raise ValueError("Не удалось прочитать список пакетов")
        return {row[8:].strip() for row in rows}

    def states():
        enabled, disabled = packages("-e"), packages("-d")
        if not enabled or enabled & disabled:
            raise ValueError("Неоднозначное состояние пакетов")
        return enabled, disabled

    serial = shell("getprop", "ro.serialno")
    identity = [args.device, serial, shell("getprop", "ro.build.fingerprint"),
                shell("getprop", "ro.product.model"), shell("settings", "get", "secure", "android_id")]
    if not identity[2] or not re.fullmatch("[0-9a-fA-F]{1,32}", identity[-1]):
        raise ValueError("Не удалось подтвердить идентификатор устройства")
    os.umask(0o077)
    STATE.mkdir(parents=True, exist_ok=True)
    path = STATE / (identity[-1] + ".json")
    lock = path.with_suffix(".lock").open("a")
    fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)

    def save():
        tmp = path.with_suffix(".tmp")
        tmp.write_text(json.dumps(record, ensure_ascii=False, indent=2))
        tmp.replace(path)

    if restore:
        if not path.exists():
            raise ValueError("Для устройства нет снимка. Автоматический откат невозможен.")
        record = json.loads(path.read_text())
        if record["identity"][1:] != identity[1:]:
            raise ValueError("Снимок относится к другой системе")
        targets = [validate(n) for n in record["pending"] if record["before"][n] == "enabled"]
    else:
        if path.exists():
            raise ValueError("Сначала восстановите предыдущий снимок: " + str(path))
        enabled, disabled = states()
        before = {n: "enabled" if n in enabled else "disabled" if n in disabled else "absent"
                  for n in plan()}
        targets = [n for n in before if before[n] == "enabled"]
        record = dict(identity=identity, before=before, pending=[])
        print("Исходные состояния:", before)
        if targets:
            save()

    for name in targets:
        enabled, disabled = states()
        if name not in enabled | disabled:
            raise ValueError("Пакет отсутствует: " + name)
        if restore and args.mode == "preview":
            print(name, "включить" if name in disabled else "уже включён")
            continue
        if not restore:
            if name not in enabled:
                continue
            # Record intent before the command so a lost ADB connection is recoverable.
            record["pending"].append(name)
            save()
        if not restore or name in disabled:
            print(shell("pm", "enable" if restore else "disable", name))
            if name not in states()[0 if restore else 1]:
                raise ValueError("Изменение не подтверждено: " + name)
        if restore:
            record["pending"].remove(name)
            save()
    if path.exists() and not record["pending"] and args.mode == "apply":
        path.unlink()
    print("Снимок:", path if path.exists() else "нет активных изменений")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, subprocess.SubprocessError) as exc:
        sys.exit(str(exc))

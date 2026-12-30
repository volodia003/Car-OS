#!/usr/bin/env python3
"""
Живой монитор логов, UART-пакетов MCU и нажатий клавиш с K2001 через Wi-Fi ADB.
- Показывает события в реальном времени в терминале MacBook.
- Пишет копию в diagnostics/logs/live-YYYYMMDD-HHMMSS.log.
- Если задана переменная RAY_LOG_URL — отправляет JSON-события на твой сервер в реальном времени.

Запуск:
  python3 scripts/live-monitor.py [IP:PORT]
  RAY_LOG_URL="https://example.com/logs" python3 scripts/live-monitor.py SERIAL
"""
import json
import os
import queue
import re
import subprocess
import sys
import threading
import time
import urllib.request
from pathlib import Path

DEVICE = sys.argv[1] if len(sys.argv) > 1 else "SERIAL"
SERVER_URL = os.environ.get("RAY_LOG_URL", "").strip()
SERVER_TOKEN = os.environ.get("RAY_LOG_TOKEN", "").strip()

PATTERN = re.compile(
    r"nwdapp_|ACTION_KEY|ACTION_OS_KEY|ACTION_VOLUME|ACTION_MUTE|ACTION_BT_|"
    r"AudioProtocal|McuAudio|SettingTableKey|SourceMgr|NwdKeyManager|InputManager|"
    r"BtMusicInterface|RadioService|AVRCP|F0[0-9A-F]{6,}",
    re.IGNORECASE,
)

log_dir = Path(__file__).resolve().parent.parent / "diagnostics" / "logs"
log_dir.mkdir(parents=True, exist_ok=True)
log_path = log_dir / f"live-{time.strftime('%Y%m%d-%H%M%S')}.log"

send_q: "queue.Queue[dict]" = queue.Queue(maxsize=200)


def server_worker():
    batch = []
    last_flush = time.monotonic()
    while True:
        try:
            item = send_q.get(timeout=0.5)
            batch.append(item)
        except queue.Empty:
            pass
        if batch and (len(batch) >= 10 or time.monotonic() - last_flush >= 1.5):
            payload = json.dumps({"device": DEVICE, "events": batch}, ensure_ascii=False).encode("utf-8")
            req = urllib.request.Request(SERVER_URL, data=payload, method="POST")
            req.add_header("Content-Type", "application/json")
            if SERVER_TOKEN:
                req.add_header("Authorization", f"Bearer {SERVER_TOKEN}")
            try:
                urllib.request.urlopen(req, timeout=4).close()
            except Exception as exc:
                print(f"[server-error] {exc}", file=sys.stderr, flush=True)
            batch.clear()
            last_flush = time.monotonic()


def main():
    print(f"Подключаюсь к {DEVICE} ...")
    subprocess.run(["adb", "connect", DEVICE], check=False)
    print(f"Лог-файл: {log_path}")
    if SERVER_URL:
        print(f"Отправка на сервер: {SERVER_URL}")
        threading.Thread(target=server_worker, daemon=True).start()
    else:
        print("Отправка на сервер выключена (задай RAY_LOG_URL для включения).")
    print("Нажимай кнопки на руле / громкость / EQ. Остановка: Ctrl+C\n")

    proc = subprocess.Popen(
        ["adb", "-s", DEVICE, "logcat", "-v", "time"],
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        errors="replace",
    )
    try:
        with log_path.open("w", encoding="utf-8") as fh:
            for raw in proc.stdout:
                line = raw.rstrip()
                if not PATTERN.search(line):
                    continue
                print(line, flush=True)
                fh.write(line + "\n")
                fh.flush()
                if SERVER_URL:
                    try:
                        send_q.put_nowait({"ts": time.time(), "line": line})
                    except queue.Full:
                        pass
    except KeyboardInterrupt:
        print("\nОстановлено.")
    finally:
        proc.terminate()


if __name__ == "__main__":
    main()

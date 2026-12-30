#!/usr/bin/env python3
"""
Ray Car OS — K2001 Head Unit Simulator Quick Actions Panel
Sends exact NWD/BT broadcasts straight into the Android emulator (or real head unit via ADB)
so you can test tracks, covers, lyrics, calls, SWC keys, volume, mute, and ignition wake
without sitting in the car!

Usage:
  python3 ray-emu.py [--serial emulator-5554] [--port 8765]
Then open http://127.0.0.1:8765 in your browser.
"""
import argparse
import json
import subprocess
import threading
import time
import urllib.parse
from http.server import BaseHTTPRequestHandler, HTTPServer

SERIAL = "emulator-5554"
SYNC_ENABLED = False
SYNC_STATE = {
    "enabled": False,
    "source": "",
    "state": "stopped",
    "artist": "",
    "title": "",
    "last_push": "",
}
_last_track_key = ""
_last_play_state = ""

SAMPLE_TRACKS = [
    ("Three Days Grace", "Animal I Have Become"),
    ("Linkin Park", "Numb"),
    ("Papa Roach", "Getting Away With Murder"),
    ("Animal ДжаZ", "Ангел (Remastered)"),
    ("Дурной Вкус", "Думаешь ты"),
    ("Кино", "Группа крови"),
    ("Beamon", "NIGHTMARES ON MY FLEECE"),
]

HTML = """<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>K2001 Simulator — Ray Car OS</title>
<style>
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, sans-serif; }
  body { margin: 0; padding: 20px; background: #0c0d10; color: #fff; }
  h1 { font-size: 18px; margin: 0 0 6px; }
  .sub { font-size: 12px; color: #9ea4ad; margin-bottom: 16px; }
  .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; max-width: 960px; }
  .card { background: #14151a; border: 1px solid #2a2d36; border-radius: 14px; padding: 14px; }
  .card h2 { font-size: 12px; letter-spacing: .06em; text-transform: uppercase; color: #9ea4ad; margin: 0 0 10px; }
  .row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 8px; }
  button {
    background: #20232a; color: #fff; border: 1px solid #303440; border-radius: 10px;
    padding: 9px 12px; font-size: 13px; font-weight: 600; cursor: pointer;
  }
  button:hover { background: #2c313c; }
  button.red { background: #b80000; border-color: #d41515; }
  button.blue { background: #0e47b8; border-color: #2463de; }
  button.green { background: #0fa846; color: #000; border-color: #16c454; }
  input[type=text], input[type=number] {
    width: 100%; background: #0c0d10; color: #fff; border: 1px solid #303440;
    border-radius: 8px; padding: 8px 10px; font-size: 13px; margin-bottom: 8px;
  }
  #log { font-family: ui-monospace, monospace; font-size: 11px; color: #9ea4ad; margin-top: 12px; white-space: pre-wrap; }
</style>
</head>
<body>
  <h1>Пульт эмулятора K2001 (800×480 • 160 dpi • 770 MB RAM)</h1>
  <div class="sub">Устройство: <b id="serial"></b></div>
  <div class="grid">
    <div class="card">
      <h2>Зажигание и питание</h2>
      <div class="row">
        <button class="red" onclick="act('wake')">Зажигание ON (Wake Up)</button>
        <button onclick="act('home')">Кнопка HOME</button>
        <button onclick="act('open_ray')">Открыть Ray Car OS</button>
      </div>
      <div class="row">
        <button class="blue" onclick="act('a2dp_on')">BT Подключён</button>
        <button onclick="act('a2dp_off')">BT Отключён</button>
      </div>
    </div>

    <div class="card">
      <h2>Плеер Bluetooth (AVRCP)</h2>
      <div class="row">
        <button class="green" onclick="act('play')">▶ Play</button>
        <button onclick="act('pause')">❚❚ Pause</button>
        <button onclick="act('prev')">⏮ Prev</button>
        <button onclick="act('next')">⏭ Next</button>
      </div>
      <input id="artist" type="text" placeholder="Исполнитель" value="Three Days Grace"/>
      <input id="title" type="text" placeholder="Название трека" value="Animal I Have Become"/>
      <div class="row">
        <button class="blue" onclick="sendCustomTrack()">Отправить ID3 трек</button>
      </div>
    </div>

    <div class="card">
      <h2>Руль и кнопки панели (SWC)</h2>
      <div class="row">
        <button onclick="swc(14)">VOL+</button>
        <button onclick="swc(15)">VOL−</button>
        <button onclick="swc(2)">MUTE</button>
        <button onclick="swc(5)">NEXT (K:5)</button>
        <button onclick="swc(6)">PREV (K:6)</button>
        <button onclick="swc(22)">PAUSE (K:22)</button>
        <button onclick="swc(254)">HOME мусор (K:254)</button>
      </div>
    </div>

    <div class="card">
      <h2>Звонки</h2>
      <input id="phone" type="text" placeholder="Номер / имя" value="+7 999 123-45-67"/>
      <div class="row">
        <button class="green" onclick="callSim('incoming')">Входящий звонок</button>
        <button class="blue" onclick="callSim('online')">Разговор</button>
        <button class="red" onclick="callSim('end')">Сброс</button>
      </div>
    </div>

    <div class="card">
      <h2>Быстрый перебор треков с обложками</h2>
      <div id="presets" class="row"></div>
    </div>

    <div class="card">
      <h2>Синхронизация с Mac (Spotify / Music)</h2>
      <div class="row">
        <button id="syncBtn" class="green" onclick="toggleSync()">Автопроброс: ВЫКЛ</button>
        <button class="blue" onclick="post('/sync?action=push')">Отправить сейчас</button>
      </div>
      <div id="syncNow" class="sub" style="margin-bottom:0">Проверка плеера…</div>
    </div>

    <div class="card">
      <h2>Громкость MCU (0..40)</h2>
      <input id="vol" type="range" min="0" max="40" value="14" style="width:100%" oninput="setVol(this.value)"/>
      <div class="sub">Текущая: <b id="volVal">14</b> / 40</div>
    </div>
  </div>
  <div id="log">Готов.</div>
<script>
const PRESETS = __PRESETS__;
document.getElementById('serial').textContent = '__SERIAL__';
const log = (m) => { document.getElementById('log').textContent = m; };
const post = (url) => fetch(url).then(r => r.text()).then(log);
const act = (a) => post('/act?cmd=' + encodeURIComponent(a));
const swc = (k) => post('/swc?code=' + k);
const setVol = (v) => { document.getElementById('volVal').textContent = v; post('/vol?v=' + v); };
const sendCustomTrack = () => {
  const a = document.getElementById('artist').value;
  const t = document.getElementById('title').value;
  post('/track?artist=' + encodeURIComponent(a) + '&title=' + encodeURIComponent(t));
};
const callSim = (s) => post('/call?state=' + s + '&num=' + encodeURIComponent(document.getElementById('phone').value));
const toggleSync = () => post('/sync?action=toggle').then(refreshSync);
const refreshSync = () => fetch('/sync?action=status').then(r => r.json()).then(d => {
  const btn = document.getElementById('syncBtn');
  btn.textContent = 'Автопроброс: ' + (d.enabled ? 'ВКЛ' : 'ВЫКЛ');
  btn.className = d.enabled ? 'green' : '';
  const icon = d.state === 'playing' ? '▶ ' : (d.state === 'paused' ? '❚❚ ' : '○ ');
  document.getElementById('syncNow').textContent = d.title
    ? (icon + (d.artist ? d.artist + ' — ' : '') + d.title + (d.source ? ' (' + d.source + ')' : ''))
    : 'Ничего не играет в Spotify / Music';
});
setInterval(refreshSync, 2000);
refreshSync();
PRESETS.forEach(([a, t]) => {
  const b = document.createElement('button');
  b.textContent = a + ' — ' + t;
  b.onclick = () => {
    document.getElementById('artist').value = a;
    document.getElementById('title').value = t;
    post('/track?artist=' + encodeURIComponent(a) + '&title=' + encodeURIComponent(t));
  };
  document.getElementById('presets').appendChild(b);
});
</script>
</body>
</html>
"""


def adb_shell(cmd: str) -> str:
    r = subprocess.run(["adb", "-s", SERIAL, "shell", cmd], capture_output=True, text=True)
    return (r.stdout + r.stderr).strip()


def _escape_sh(s: str) -> str:
    return (s or "").replace("'", "").replace("\n", " ").replace("\r", " ").strip()


def read_host_now_playing():
    """Reads currently playing/paused track from Spotify or Apple Music via osascript."""
    for app_name in ("Spotify", "Music"):
        script = (
            f'if application "{app_name}" is running then\n'
            f'  tell application "{app_name}" to if player state is playing or player state is paused then '
            f'return "{app_name}|" & (player state as text) & "|" & (artist of current track) & "|" & (name of current track)\n'
            f'end if\n'
            f'return ""'
        )
        try:
            r = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            out = (r.stdout or "").strip()
            if out and "|" in out:
                parts = out.split("|", 3)
                if len(parts) >= 4:
                    return {
                        "source": parts[0].strip(),
                        "state": parts[1].strip(),
                        "artist": parts[2].strip(),
                        "title": parts[3].strip(),
                    }
        except Exception:
            pass
    return None


def push_track_to_emu(artist: str, title: str, state: str, include_a2dp: bool = True) -> str:
    a = _escape_sh(artist)
    t = _escape_sh(title)
    parts = []
    if include_a2dp:
        parts.append("am broadcast -a com.bt.ACTION_A2DP_ESTABLISHED")
    parts.append(f"am broadcast -a com.bt.ACTION_AVRCP_MUSIC_ID3 --es extra_avrcp_id3_artist '{a}' --es extra_avrcp_id3_title '{t}'")
    parts.append("am broadcast -a com.bt.ACTION_BT_MUSIC_PLAY" if state == "playing" else "am broadcast -a com.bt.ACTION_BT_MUSIC_PAUSE")
    return adb_shell("; ".join(parts))


def host_sync_loop():
    global _last_track_key, _last_play_state
    while True:
        try:
            if SYNC_ENABLED:
                info = read_host_now_playing()
                if info:
                    SYNC_STATE.update(info)
                    key = info["artist"] + "||" + info["title"]
                    if key != _last_track_key:
                        push_track_to_emu(info["artist"], info["title"], info["state"], include_a2dp=(_last_track_key == ""))
                        _last_track_key = key
                        _last_play_state = info["state"]
                        SYNC_STATE["last_push"] = key
                    elif info["state"] != _last_play_state:
                        adb_shell("am broadcast -a com.bt.ACTION_BT_MUSIC_PLAY" if info["state"] == "playing" else "am broadcast -a com.bt.ACTION_BT_MUSIC_PAUSE")
                        _last_play_state = info["state"]
                else:
                    SYNC_STATE["state"] = "stopped"
        except Exception:
            pass
        time.sleep(1.5)


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        qs = urllib.parse.parse_qs(parsed.query)
        path = parsed.path

        if path == "/":
            page = HTML.replace("__PRESETS__", json.dumps(SAMPLE_TRACKS, ensure_ascii=False)).replace("__SERIAL__", SERIAL)
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.end_headers()
            self.wfile.write(page.encode("utf-8"))
            return

        msg = "ok"
        if path == "/act":
            cmd = qs.get("cmd", [""])[0]
            if cmd == "wake":
                msg = adb_shell("am broadcast -a com.nwd.ACTION_OS_WAKE_UP")
            elif cmd == "home":
                msg = adb_shell("input keyevent KEYCODE_HOME")
            elif cmd == "open_ray":
                msg = adb_shell("am start -n app.ray.player/.MainLayout")
            elif cmd == "a2dp_on":
                msg = adb_shell("am broadcast -a com.bt.ACTION_A2DP_ESTABLISHED")
            elif cmd == "a2dp_off":
                msg = adb_shell("am broadcast -a com.bt.ACTION_A2DP_RELEASE")
            elif cmd == "play":
                msg = adb_shell("am broadcast -a com.bt.ACTION_BT_MUSIC_PLAY")
            elif cmd == "pause":
                msg = adb_shell("am broadcast -a com.bt.ACTION_BT_MUSIC_PAUSE")
            elif cmd == "next":
                msg = adb_shell("am broadcast -a com.bt.ACTION_AVRCP_MUSIC_ID3 --es extra_avrcp_id3_artist 'Linkin Park' --es extra_avrcp_id3_title 'Numb'")
            elif cmd == "prev":
                msg = adb_shell("am broadcast -a com.bt.ACTION_AVRCP_MUSIC_ID3 --es extra_avrcp_id3_artist 'Papa Roach' --es extra_avrcp_id3_title 'Getting Away With Murder'")
        elif path == "/track":
            a = qs.get("artist", [""])[0].replace("'", "")
            t = qs.get("title", [""])[0].replace("'", "")
            msg = adb_shell(f"am broadcast -a com.bt.ACTION_A2DP_ESTABLISHED; am broadcast -a com.bt.ACTION_AVRCP_MUSIC_ID3 --es extra_avrcp_id3_artist '{a}' --es extra_avrcp_id3_title '{t}'; am broadcast -a com.bt.ACTION_BT_MUSIC_PLAY")
        elif path == "/swc":
            code = int(qs.get("code", ["0"])[0])
            msg = adb_shell(f"am broadcast -a com.nwd.action.ACTION_KEY_VALUE --ei extra_key_value {code}")
        elif path == "/vol":
            v = max(0, min(40, int(qs.get("v", ["14"])[0])))
            msg = adb_shell(f"settings put system mcu_system_volume {v}; am broadcast -a com.nwd.action.ACTION_VOLUME_STATE_CHANGE")
        elif path == "/sync":
            global SYNC_ENABLED, _last_track_key, _last_play_state
            action = qs.get("action", ["status"])[0]
            if action == "status":
                SYNC_STATE["enabled"] = SYNC_ENABLED
                self.send_response(200)
                self.send_header("Content-Type", "application/json; charset=utf-8")
                self.end_headers()
                self.wfile.write(json.dumps(SYNC_STATE, ensure_ascii=False).encode("utf-8"))
                return
            elif action == "toggle":
                SYNC_ENABLED = not SYNC_ENABLED
                SYNC_STATE["enabled"] = SYNC_ENABLED
                if SYNC_ENABLED:
                    _last_track_key = ""
                    _last_play_state = ""
                msg = "Автопроброс: " + ("ВКЛ" if SYNC_ENABLED else "ВЫКЛ")
            elif action == "push":
                info = read_host_now_playing()
                if info:
                    SYNC_STATE.update(info)
                    _last_track_key = info["artist"] + "||" + info["title"]
                    _last_play_state = info["state"]
                    msg = push_track_to_emu(info["artist"], info["title"], info["state"], True)
                else:
                    msg = "В Spotify / Music сейчас ничего не играет"
        elif path == "/call":
            st = qs.get("state", ["end"])[0]
            num = qs.get("num", [""])[0].replace("'", "")
            if st == "incoming":
                msg = adb_shell(f"am broadcast -a com.bt.ACTION_BT_INCOMING_CALL; am broadcast -a com.bt.ACTION_BT_INCOMING_NUMBER --es extra_phone_number '{num}'")
            elif st == "online":
                msg = adb_shell("am broadcast -a com.bt.ACTION_BT_BEGIN_CALL_ONLINE")
            else:
                msg = adb_shell("am broadcast -a com.bt.ACTION_BT_END_CALL")

        self.send_response(200)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.end_headers()
        self.wfile.write(msg.encode("utf-8"))

    def log_message(self, fmt, *args):
        pass


def main():
    global SERIAL
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default="emulator-5554")
    ap.add_argument("--port", type=int, default=8765)
    args = ap.parse_args()
    SERIAL = args.serial
    t = threading.Thread(target=host_sync_loop, daemon=True)
    t.start()
    print(f"K2001 Simulator Panel -> http://127.0.0.1:{args.port} (ADB: {SERIAL}, host sync OFF)")
    HTTPServer(("127.0.0.1", args.port), Handler).serve_forever()


if __name__ == "__main__":
    main()

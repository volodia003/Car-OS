import json, os, time, http.server, secrets
from pathlib import Path
os.umask(0o077)
ip, key = Path("out/session").read_text().split()
apk = Path("out/Ray.apk").read_bytes()
folder = Path("reports")
folder.mkdir(exist_ok=True)
request = Path("out/request")
page = """<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<title>Ray Diagnostics 3.0</title><body style="background:#142128;color:white;font:22px sans-serif;padding:4%">
<h2>Ray Diagnostics 3.0</h2><a style="color:#9fecbe" href="/Ray3.apk">Скачать Ray3.apk</a>
<p>Установи обновление поверх 2.0, выбери режим («Покой», «Музыка» или «Звонок») и нажми «Отправить на Mac».</p>
<p style="font-size:16px;color:#b8c7ce">Собирает: BT/NWD/GOC компоненты, meminfo, безопасные свойства системы, статус adb:5555 и su, пути и размеры APK.</p></body>""".encode()

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args): pass
    def setup(self):
        super().setup()
        self.connection.settimeout(8)
    def reply(self, code, data=b"", kind="text/plain", filename=None):
        self.send_response(code)
        self.send_header("Content-Type", kind)
        if kind.startswith("application/") and filename:
            self.send_header("Content-Disposition", 'attachment; filename="%s"' % filename)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)
    def do_GET(self):
        if self.path == "/":
            return self.reply(200, page, "text/html; charset=utf-8")
        if self.path == "/Ray3.apk":
            return self.reply(200, apk, "application/vnd.android.package-archive", "Ray3.apk")
        if self.path == "/Ray2.apk":
            return self.reply(200, apk, "application/vnd.android.package-archive", "Ray3.apk")
        if self.path == "/" + key + "/request":
            if request.is_file():
                cmd = request.read_bytes().strip()
                fresh = 0 <= time.time() - request.stat().st_mtime < 60
                request.unlink()
                if fresh and cmd in (b"0", b"1", b"2"):
                    return self.reply(200, cmd)
            return self.reply(204)
        self.reply(404)
    def do_POST(self):
        if self.path != "/" + key:
            return self.reply(404)
        try:
            n = int(self.headers["Content-Length"])
            if not 0 < n < 4194304:
                raise ValueError()
            data = json.loads(self.rfile.read(n))
            ver = data.get("version")
            if not isinstance(data, dict) or ver not in (2, 3) or data.get("modeLabel") not in ("Покой", "Звонок", "Музыка"):
                raise ValueError()
            if not isinstance(data.get("packages"), dict) or not isinstance(data.get("processes"), list):
                raise ValueError()
        except (TypeError, ValueError, RecursionError):
            return self.reply(400)
        prefix = "v%d-" % ver
        path = folder / (prefix + time.strftime("%Y%m%d-%H%M%S") + "-" + secrets.token_hex(4) + ".json")
        with path.open("x") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
        self.server.received += 1
        self.reply(201)
        print(path, flush=True)

with http.server.HTTPServer((ip, 8080), Handler) as server:
    server.received = 0
    server.timeout = 2
    end = time.monotonic() + 3600
    print("Ready", ip, flush=True)
    while server.received < 10 and time.monotonic() < end:
        server.handle_request()

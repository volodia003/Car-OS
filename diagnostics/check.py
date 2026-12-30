from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
import time
ip=Path("out/session").read_text().split()[0]
apk=Path("out/Ray.apk").read_bytes()
page="""<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>Ray</title>
<body style="background:#12191e;color:white;font:22px sans-serif;padding:4%">
<h2>Ray · Mac доступен</h2>
<p id="status">Проверяю порт 8787…</p>
<p><a style="color:#85efc6" href="/Ray.apk" download="Ray.apk">Скачать Ray.apk (16 КБ)</a></p>
<script>
var s=document.getElementById('status');
if(window.fetch){fetch('http://HOST:8787/Ray.apk',{mode:'no-cors',cache:'no-store'}).then(function(){s.textContent='Порт 8787 доступен'}).catch(function(){s.textContent='Не удалось проверить порт 8787'})}else{s.textContent='Порт 8080 доступен'}
</script>""".replace("HOST",ip)
class Check(BaseHTTPRequestHandler):
    def setup(self):
        super().setup()
        self.connection.settimeout(4)
    def do_GET(self):
        if self.path not in ('/','/Ray.apk'):return self.send_error(404)
        file=self.path!='/'
        data=apk if file else page.encode()
        self.send_response(200)
        self.send_header('Content-Type','application/vnd.android.package-archive' if file else 'text/html; charset=utf-8')
        self.send_header('Content-Length',str(len(data)))
        if file:self.send_header('Content-Disposition','attachment; filename="Ray.apk"')
        self.send_header('Cache-Control','no-store')
        self.end_headers()
        self.wfile.write(data)
with HTTPServer((ip,8080),Check) as srv:
    srv.timeout=2
    end=time.monotonic()+2400
    while time.monotonic()<end and not any(Path('reports').glob('report-*.json')):srv.handle_request()

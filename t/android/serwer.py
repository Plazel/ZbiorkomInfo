#!/usr/bin/env python3
"""Serwer dla emulatora Androida (adres 10.0.2.2:8770): /data/ – dane z repozytorium, /apl/ – katalog z wydaniem do próby aktualizacji, reszta – kafelki mapy
z tiles.openfreemap.org. Użycie: python3 t/android/serwer.py KATALOG_WYDANIA KATALOG_PAMIĘCI
Budowanie aplikacji: gradle :app:assembleRelease -Pabi=x86_64 -Plokalnie -PbezPosrednika -PadresDanych=http://10.0.2.2:8770/data/ -PadresKafelkow=http://10.0.2.2:8770 -PadresAktualizacji=http://10.0.2.2:8770/apl/"""
import hashlib, os, sys, urllib.request, urllib.parse
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'); APL, PAM = sys.argv[1:3]; os.makedirs(PAM, exist_ok=True); SRC = 'https://tiles.openfreemap.org'
class H(SimpleHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def translate_path(self, p):
        p = urllib.parse.unquote(p.split('?')[0]); r = os.path.realpath(APL if p.startswith('/apl/') else os.path.join(R, 'data')); q = os.path.realpath(os.path.join(r, p.split('/', 2)[2])); return q if q.startswith(r) else r + '/brak'
    def do_GET(self):
        if self.path.startswith(('/data/', '/apl/')): return super().do_GET()
        f = os.path.join(PAM, hashlib.sha1(self.path.encode()).hexdigest())
        if not os.path.exists(f):
            try:
                with urllib.request.urlopen(urllib.request.Request(SRC + self.path, headers={'User-Agent': 'ZbiorkomInfo-Android-test'}), timeout=30) as o: d = o.read(); t = o.headers.get('Content-Type', ''); g = o.headers.get('Content-Encoding', '')
            except urllib.error.HTTPError as e: self.send_response(e.code); self.send_header('Content-Length', '0'); self.end_headers(); return
            open(f + '.t', 'w').write(t + '\n' + g); open(f + '.x', 'wb').write(d); os.replace(f + '.x', f)
        d = open(f, 'rb').read(); t, g = open(f + '.t').read().split('\n')
        if 'json' in t: u = b'http://' + self.headers.get('Host', '10.0.2.2:8770').encode(); d = d.replace(SRC.encode(), u).replace(b'http://10.0.2.2:8770', u)
        self.send_response(200); self.send_header('Content-Type', t); self.send_header('Content-Length', str(len(d)))
        if g: self.send_header('Content-Encoding', g)
        self.end_headers(); self.wfile.write(d)
    def log_message(self, f, *a): print(f % a, flush=True)
ThreadingHTTPServer(('127.0.0.1', 8770), H).serve_forever()

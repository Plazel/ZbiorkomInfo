#!/usr/bin/env python3
"""Wydanie aplikacji: sprawdza podpisany plik APK, przygotowuje wersja.json i (z --opublikuj właściciel/repozytorium) tworzy wydanie na GitHubie.
Najpierw: gradle :app:assembleRelease z kluczem podpisu. Opis zmian: android/zmiany.txt – wiersze od „# nazwa wersji” do następnego takiego wiersza."""
import hashlib, json, os, re, subprocess, sys, tempfile, urllib.request, glob
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'); ODCISK = open(os.path.join(A, 'odcisk_klucza.txt')).read().split()[0]
W = dict(x.strip().split('=', 1) for x in open(os.path.join(A, 'wersja.properties'), encoding='utf-8') if '=' in x and x[0] != '#'); kod, nazwa = int(W['kod']), W['nazwa']
apk = os.path.join(A, 'app/build/outputs/apk/release/app-release.apk')
sdk = sorted(glob.glob(os.path.join(os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT'], 'build-tools/*')), key=lambda p: [int(x) for x in re.findall(r'\d+', os.path.basename(p))])[-1]
# podpis: zawsze ten sam klucz – inaczej telefon odrzuci aktualizację
c = subprocess.run([sdk + '/apksigner', 'verify', '--print-certs', apk], capture_output=True, text=True); m = re.search(r'SHA-256 digest: ([0-9a-f]{64})', c.stdout)
if c.returncode or not m or m[1] != ODCISK: sys.exit('Plik nie jest podpisany kluczem aplikacji: ' + (m[1] if m else c.stderr[-300:]))
b = subprocess.run([sdk + '/aapt2', 'dump', 'badging', apk], capture_output=True, text=True).stdout; g = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", b)
if (g[1], int(g[2]), g[3]) != ('io.github.plazel.zbiorkominfo', kod, nazwa): sys.exit('Zła wersja w pliku: ' + g[0])
if 'application-debuggable' in b: sys.exit('To jest wersja do testów, nie wydanie')
zm = []; w = False
for x in open(os.path.join(A, 'zmiany.txt'), encoding='utf-8').read().splitlines():
    if x.startswith('# '): w = x[2:].strip() == nazwa
    elif w and x.strip(): zm.append(x.strip())
if not zm: sys.exit('Brak opisu zmian wersji %s w android/zmiany.txt' % nazwa)
d = open(apk, 'rb').read(); plik = 'ZbiorkomInfo-%s.apk' % nazwa
j = {'kod': kod, 'nazwa': nazwa, 'plik': plik, 'sha256': hashlib.sha256(d).hexdigest(), 'rozmiar': len(d), 'zmiany': zm}
out = os.path.join(A, 'app/build/wydanie'); os.makedirs(out, exist_ok=True); open(os.path.join(out, plik), 'wb').write(d); json.dump(j, open(os.path.join(out, 'wersja.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1); print(json.dumps(j, ensure_ascii=False))
if '--opublikuj' in sys.argv:
    repo = sys.argv[sys.argv.index('--opublikuj') + 1]; T = os.environ['GH_TOKEN']
    def api(met, url, dane=None, typ='application/json'):
        r = urllib.request.Request(url, dane, {'Authorization': 'Bearer ' + T, 'Accept': 'application/vnd.github+json', 'Content-Type': typ}, method=met)
        with urllib.request.urlopen(r, timeout=300) as o: t = o.read(); return json.loads(t) if t else None
    # szkic → pliki → publikacja: telefony nigdy nie widzą wydania bez pliku
    sha = subprocess.run(['git', '-C', A, 'rev-parse', 'HEAD'], capture_output=True, text=True).stdout.strip()
    r = api('POST', f'https://api.github.com/repos/{repo}/releases', json.dumps({'tag_name': 'aplikacja-' + nazwa, 'target_commitish': sha, 'name': 'ZbiorkomInfo %s na Androida' % nazwa, 'body': '\n'.join('- ' + x for x in zm), 'draft': True}).encode())
    try:
        for n, typ in ((plik, 'application/vnd.android.package-archive'), ('ZbiorkomInfo.apk', 'application/vnd.android.package-archive'), ('wersja.json', 'application/json')):
            t = d if n.endswith('.apk') else open(os.path.join(out, n), 'rb').read(); a = api('POST', f'https://uploads.github.com/repos/{repo}/releases/{r["id"]}/assets?name={n}', t, typ)
            if a['size'] != len(t): raise SystemExit('Plik %s zapisany niecały' % n)
        q = api('PATCH', f'https://api.github.com/repos/{repo}/releases/{r["id"]}', json.dumps({'draft': False, 'make_latest': 'true'}).encode()); print('opublikowano:', q['html_url'])
    except BaseException: api('DELETE', f'https://api.github.com/repos/{repo}/releases/{r["id"]}'); raise

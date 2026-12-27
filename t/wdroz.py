"""Zabezpieczenia proxy/wdroz.py na atrapie Cloudflare (bez sieci): zwykłe wgranie, ta sama wersja, kod spoza historii, zmieniona konfiguracja,
inne odpowiedzi po wgraniu, błąd API – za każdym razem, co zostało na „serwerze”. python3 t/wdroz.py"""
import importlib.util, io, json, os, sys, contextlib
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sp = importlib.util.spec_from_file_location('wdroz', R + '/proxy/wdroz.py'); W = importlib.util.module_from_spec(sp); sp.loader.exec_module(W)
W.time.sleep = lambda s: None
NOWY = open(W.PLIK, 'rb').read(); STARY = b'// stara wersja\nexport default {};\n'; zle = 0


def proba(nazwa, kod, oczek, konf=False, odp=False, blad=False, hist=True, arg=()):
    global zle
    s = {'kod': kod, 'wgrania': 0, 'konf': {'bindings': [{'name': 'KONTA', 'type': 'kv_namespace'}, {'name': 'ADMIN_TOKEN', 'type': 'secret_text'}]}}

    def http(url, method='GET', data=None, headers=None):
        J = lambda r, k=200: (k, {}, json.dumps({'success': k == 200, 'errors': [] if k == 200 else ['atrapa'], 'result': r}).encode())
        if url.endswith('/accounts'): return J([{'id': 'k'}])
        if url.endswith('/settings'): return J(s['konf'])
        if url.endswith('/content/v2'): return 200, {'Content-Type': 'application/javascript'}, s['kod']
        if method == 'PUT':
            s['wgrania'] += 1
            if blad and s['wgrania'] == 1: return J(None, 400)
            s['kod'] = data.split(b'javascript+module\r\n\r\n', 1)[1].rsplit(b'\r\n--', 1)[0]
            if konf: s['konf']['bindings'] = s['konf']['bindings'][:1]
            return J({})
        if odp and s['kod'] == NOWY: return 500, {}, b'awaria'
        return 200, {}, b'{"ok":[]}'
    W.http = http; W.z_historii = lambda t: 'abc1234' if hist else None; sys.argv = ['wdroz.py', *arg]; o = io.StringIO(); koniec = ''
    with contextlib.redirect_stdout(o):
        try: W.main()
        except SystemExit as e: koniec = str(e.code)
    jest = ('nowy' if s['kod'] == NOWY else 'stary' if s['kod'] == STARY else '?', s['wgrania'], bool(koniec))
    if jest != oczek: zle += 1
    print('ok ' if jest == oczek else 'ŹLE', nazwa, jest, '|', koniec[:90])


proba('zwykłe wgranie', STARY, ('nowy', 1, False))
proba('ta sama wersja', NOWY, ('nowy', 0, False))
proba('samo sprawdzenie', STARY, ('stary', 0, False), arg=['--sprawdz'])
proba('kod spoza historii', STARY, ('stary', 0, True), hist=False)
proba('kod spoza historii, --mimo', STARY, ('nowy', 1, False), hist=False, arg=['--mimo'])
proba('zmieniona konfiguracja', STARY, ('stary', 2, True), konf=True)
proba('worker nie odpowiada po wgraniu', STARY, ('stary', 2, True), odp=True)
proba('API odrzuca wgranie', STARY, ('stary', 2, True), blad=True)
print('bad', zle); sys.exit(zle > 0)

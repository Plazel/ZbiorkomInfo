#!/usr/bin/env python3
"""Wgranie proxy/worker.js na Cloudflare (worker divine-limit-0a3b) – sam kod; sekrety, zmienne i baza KONTA zostają bez zmian.

  python3 proxy/wdroz.py             porównanie z działającą wersją, wgranie i sprawdzenie; przy błędzie wraca poprzednia wersja
  python3 proxy/wdroz.py --sprawdz   samo porównanie, bez wgrywania
  python3 proxy/wdroz.py --mimo      wgranie także wtedy, gdy na Cloudflare działa kod, którego nie ma w historii repozytorium
                                     (zmiana ręczna w panelu – najpierw przenieść ją do proxy/worker.js!)

Token API (Workers Scripts: Edit, Account Settings: Read): w sesji w chmurze dokłada go proxy środowiska („Network secrets”,
api.cloudflare.com); gdzie indziej – zmienna CLOUDFLARE_API_TOKEN. Tokenu nie wpisywać do plików repozytorium.
"""
import email, json, os, subprocess, sys, time, urllib.error, urllib.request, uuid

API = 'https://api.cloudflare.com/client/v4'
WORKER = 'divine-limit-0a3b'
ADRES = 'https://divine-limit-0a3b.latka1500.workers.dev'
PLIK = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'worker.js')
REPO = os.path.dirname(os.path.dirname(PLIK))


def http(url, method='GET', data=None, headers=None):
    """(kod, nagłówki, treść) – także dla odpowiedzi z błędem"""
    h = {'User-Agent': 'worker-deploy/1.0', **(headers or {})}
    if url.startswith(API) and os.environ.get('CLOUDFLARE_API_TOKEN'):
        h['Authorization'] = 'Bearer ' + os.environ['CLOUDFLARE_API_TOKEN']
    try:
        with urllib.request.urlopen(urllib.request.Request(url, data=data, method=method, headers=h), timeout=40) as r:
            return r.status, r.headers, r.read()
    except urllib.error.HTTPError as e:
        return e.code, e.headers, e.read()


def api(path, **k):
    kod, _, b = http(API + path, **k)
    try:
        d = json.loads(b)
    except ValueError:
        sys.exit(f'Cloudflare: HTTP {kod}, odpowiedź nie jest JSON-em: {b[:200]!r}')
    if not d.get('success'):
        raise RuntimeError(f'Cloudflare: HTTP {kod} {d.get("errors")}')
    return d['result']


def kod_na_serwerze(S):
    """treść działającego pliku (odpowiedź jest wieloczęściowa; worker ma dokładnie jeden moduł)"""
    kod, h, b = http(API + S + '/content/v2')
    if kod != 200:
        raise RuntimeError(f'Odczyt kodu: HTTP {kod}')
    ct = h.get('Content-Type', '')
    if 'multipart' not in ct:
        return b
    cz = email.message_from_bytes(b'Content-Type: ' + ct.encode() + b'\r\n\r\n' + b).get_payload()
    if len(cz) != 1:
        raise RuntimeError(f'Worker ma {len(cz)} plików, a skrypt zna tylko jeden – nic nie wgrano')
    return cz[0].get_payload(decode=True)


def wgraj(S, tresc):
    g = uuid.uuid4().hex
    cz = [f'--{g}\r\nContent-Disposition: form-data; name="metadata"\r\nContent-Type: application/json\r\n\r\n'
          + json.dumps({'main_module': 'worker.js'}) + '\r\n',
          f'--{g}\r\nContent-Disposition: form-data; name="worker.js"; filename="worker.js"\r\nContent-Type: application/javascript+module\r\n\r\n']
    api(S + '/content', method='PUT', data=cz[0].encode() + cz[1].encode() + tresc + f'\r\n--{g}--\r\n'.encode(),
        headers={'Content-Type': f'multipart/form-data; boundary={g}'})


def konfiguracja(S):
    """powiązania i ustawienia bez opisu ostatniego wgrania (annotations zmienia się zawsze)"""
    r = api(S + '/settings')
    r.pop('annotations', None)
    r['bindings'] = sorted(r.get('bindings', []), key=lambda b: b['name'])
    return r


def proby():
    """co worker odpowiada: ustawienia z bazy KONTA, odmowa bez logowania, przekazywanie danych na żywo, obcy adres"""
    w = {}
    kod, _, b = http(ADRES + '/konto/konfig')
    w['konfig'] = (kod, sorted(json.loads(b)) if kod == 200 else b[:200].decode('utf8', 'replace'))
    w['admin bez logowania'] = http(ADRES + '/admin/konta')[0]
    w['komunikaty ZTM'] = http(ADRES + '/alerts')[0]
    w['obcy adres'] = http(ADRES + '/?url=https://example.com/')[0]
    return w


norm = lambda b: b.replace(b'\r\n', b'\n').rstrip()


def z_historii(tresc):
    git = lambda *a: subprocess.run(['git', '-C', REPO, *a], capture_output=True).stdout
    for c in git('log', '--all', '--format=%h', '--', 'proxy/worker.js').decode().split():
        if norm(git('show', c + ':proxy/worker.js')) == norm(tresc):
            return c


def main():
    nowy = open(PLIK, 'rb').read()
    r = subprocess.run(['node', '--input-type=module', '--check'], input=nowy, capture_output=True)
    if r.returncode:
        sys.exit('Błąd składni w proxy/worker.js:\n' + r.stderr.decode())
    konta = api('/accounts')
    if len(konta) != 1:
        sys.exit(f'Token widzi {len(konta)} kont Cloudflare – potrzebne dokładnie jedno')
    S = f'/accounts/{konta[0]["id"]}/workers/scripts/{WORKER}'
    stary = kod_na_serwerze(S)
    if norm(stary) == norm(nowy):
        return print('Na Cloudflare działa już ta wersja – nic do wgrania.')
    c = z_historii(stary)
    print(f'Na Cloudflare: {"wersja z commita " + c if c else "KOD SPOZA HISTORII REPOZYTORIUM"} ({len(stary)} B), w repozytorium: {len(nowy)} B')
    if '--sprawdz' in sys.argv:
        return
    if not c and '--mimo' not in sys.argv:
        sys.exit('Nie wgrano: ktoś zmienił kod w panelu albo w innej sesji. Porównać i przenieść zmiany do proxy/worker.js.')
    k0, p0 = konfiguracja(S), proby()
    try:
        wgraj(S, nowy)
        if norm(kod_na_serwerze(S)) != norm(nowy):
            raise RuntimeError('po wgraniu na Cloudflare jest inny kod')
        if konfiguracja(S) != k0:
            raise RuntimeError('zmieniła się konfiguracja workera (powiązania albo ustawienia)')
        for i in range(4):      # (nowa wersja dochodzi do wszystkich serwerów po kilku sekundach)
            time.sleep(5)
            p1 = proby()
            if p1 == p0:
                break
        else:
            raise RuntimeError(f'worker odpowiada inaczej niż przed wgraniem: {p0} → {p1}')
    except Exception as e:
        print('BŁĄD:', e)
        wgraj(S, stary)
        sys.exit('Przywrócono poprzednią wersję.' if norm(kod_na_serwerze(S)) == norm(stary) else 'NIE UDAŁO SIĘ PRZYWRÓCIĆ poprzedniej wersji – sprawdzić w panelu!')
    print('Wgrano. Kod zgodny z repozytorium, konfiguracja bez zmian:', ', '.join(b['name'] for b in k0['bindings']))
    print('Odpowiedzi:', p1)


if __name__ == '__main__':
    main()

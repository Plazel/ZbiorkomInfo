"""Czy zbudować dane teraz (cogodzinne sprawdzenie w .github/workflows/update.yml) – wypisuje „1” albo „0”, powód na stderr. Tak, gdy:
- dane nie są z dzisiaj, a minęła 5:00: codzienne uruchomienie GitHub opóźnia o wiele godzin albo pomija, a budowanie, które się nie udało, nie było powtarzane –
  strona pokazywała wtedy rozkład ułożony wczoraj (bez zmian ogłoszonych w nocy);
- jakieś źródło było niedostępne albo miasto zostało z poprzednich danych (data/brak_zrodel.json) – ponownie najwcześniej po 3 godzinach;
- przewoźnik kolejowy wystawił nowy plik (kolej_zmiana.py) albo MPK Nowy Sącz uruchomiło inny rozkład (numer z data/kontrola.json)."""
import datetime, json, os, subprocess, sys, urllib.request
H = os.path.dirname(os.path.abspath(__file__)); D = os.path.join(H, 'data')
NS_API = 'https://www.mpk.nowysacz.pl/wp-json/mpk/v1/timetable/active'


def dane(f):
    try: return json.load(open(os.path.join(D, f), encoding='utf-8'))
    except Exception: return {}


def czas(t, w):
    try: return datetime.datetime.strptime(t or '', w)
    except ValueError: return None


def ns_zmiana():
    ma = dane('kontrola.json').get('ns')
    if not ma: return False
    try:
        with urllib.request.urlopen(urllib.request.Request(NS_API, headers={'User-Agent': 'Mozilla/5.0'}), timeout=60) as r: A = json.load(r)
    except Exception: return False
    return bool(A.get('id')) and '%s %s' % (A['id'], A.get('created_at')) != ma


def powod(teraz):
    g = czas(dane('index.json').get('generated'), '%d.%m.%Y %H:%M')
    if not g or g.date() < teraz.date() and teraz.hour >= 5: return 'dane z %s' % g
    b = dane('brak_zrodel.json')
    if b:
        s = czas(b.get('sprawdzono'), '%Y-%m-%d %H:%M')
        if not s or teraz - max(s, g) >= datetime.timedelta(hours=3): return 'brakowało źródeł: %s' % ', '.join(b.get('zrodla', {}))
    if subprocess.run([sys.executable, os.path.join(H, 'kolej_zmiana.py')], stdout=subprocess.PIPE, text=True, timeout=600).stdout.strip() == '1': return 'nowy plik przewoźnika kolejowego'
    if ns_zmiana(): return 'nowy rozkład MPK Nowy Sącz'
    return ''


if __name__ == '__main__':
    p = powod(datetime.datetime.now()); print('1' if p else '0'); sys.stderr.write((p or 'nic do zrobienia') + '\n')

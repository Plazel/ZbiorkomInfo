"""Bramka budowania (czy_budowac.py) przy różnych stanach danych: python3 t/bramka.py – pliki data/ podstawione w katalogu tymczasowym, bez sieci."""
import datetime, json, os, subprocess, sys, tempfile
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')); import czy_budowac as C
D = C.D = tempfile.mkdtemp(); T = lambda s: datetime.datetime.strptime(s, '%d.%m.%Y %H:%M'); zle = 0
kolej = ['0']; C.subprocess = type('S', (), {'run': staticmethod(lambda *a, **k: type('R', (), {'stdout': kolej[0]})()), 'PIPE': None})
def pr(co, teraz, gen, chce, brak=None, ns=None, api=None, k='0'):
    global zle
    for f, v in (('index.json', gen and {'generated': gen}), ('brak_zrodel.json', brak), ('kontrola.json', ns and {'ns': ns})):
        p = os.path.join(D, f)
        if v: json.dump(v, open(p, 'w'))
        elif os.path.exists(p): os.remove(p)
    kolej[0] = k
    class O:
        def __enter__(s): return s
        def __exit__(s, *a): pass
        def read(s, *a): return json.dumps(api).encode()
    def uo(*a, **kk):
        if api is None: raise OSError('brak sieci')
        return O()
    C.urllib.request.urlopen = uo; p = C.powod(T(teraz)); ok = bool(p) == chce; zle += not ok
    print('ok ' if ok else 'ŹLE', co, '→', p or 'nie buduj')
pr('dane z wczoraj, przed 5:00', '25.12.2026 04:30', '24.12.2026 03:10', False)
pr('dane z wczoraj, po 5:00', '25.12.2026 05:10', '24.12.2026 03:10', True)
pr('dane z dzisiaj', '25.12.2026 12:00', '25.12.2026 05:40', False)
pr('brak pliku danych', '25.12.2026 12:00', None, True)
pr('brak źródła, godzinę temu', '25.12.2026 12:00', '25.12.2026 11:00', False, {'sprawdzono': '2026-12-25 11:00', 'zrodla': {'ber': 'x'}})
pr('brak źródła, 3 godziny temu', '25.12.2026 14:05', '25.12.2026 11:00', True, {'sprawdzono': '2026-12-25 11:00', 'zrodla': {'ber': 'x'}})
pr('nowy plik kolejowy', '25.12.2026 12:00', '25.12.2026 05:40', True, k='1')
pr('ten sam rozkład MPK Nowy Sącz', '25.12.2026 12:00', '25.12.2026 05:40', False, ns='86 2026-09-11 16:29:25', api={'id': 86, 'created_at': '2026-09-11 16:29:25'})
pr('nowy rozkład MPK Nowy Sącz', '25.12.2026 12:00', '25.12.2026 05:40', True, ns='86 2026-09-11 16:29:25', api={'id': 88, 'created_at': '2026-12-31 10:00:00'})
pr('MPK Nowy Sącz nie odpowiada', '25.12.2026 12:00', '25.12.2026 05:40', False, ns='86 2026-09-11 16:29:25')
print('błędy:', zle); sys.exit(bool(zle))

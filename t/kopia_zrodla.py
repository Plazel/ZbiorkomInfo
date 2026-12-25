"""fetch_src: przewoźnik nie odpowiada -> zachowana kopia jego pliku przed gorszym źródłem zapasowym (Ostrawa). Bez sieci. „bad 0”"""
import json, ast, os, sys, time, zipfile, shutil, tempfile, datetime, csv, io
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'build.py'), encoding='utf-8').read()
T = tempfile.mkdtemp(); G = dict(os=os, time=time, zipfile=zipfile, shutil=shutil, datetime=datetime, csv=csv, io=io, SRC_CACHE=T + '/c', MISSING={}, NEED_WEEKEND=set(),
    SOURCES={'ost': 'glowne', 'inne': 'glowne'}, SOURCES_ALT={'ost': 'zapas', 'inne': 'zapas'}, uwaga=lambda *a: None, feed_start=lambda p: None, json=json, OUT=T); os.makedirs(T + '/c')
want = {'fetch_src', 'feed_last', 'feed_old', 'kopia_dobra', 'opublikowane_dobre'}
for n in ast.parse(src).body:
    if isinstance(n, ast.FunctionDef) and n.name in want or isinstance(n, ast.Assign) and getattr(n.targets[0], 'id', '') == 'KOPIA_NAJPIERW': exec(compile(ast.Module([n], []), 'build', 'exec'), G)
def plik(p, kto, dni=30):
    e = (datetime.date.today() + datetime.timedelta(days=dni)).strftime('%Y%m%d')
    with zipfile.ZipFile(p, 'w') as z:
        for f in ('stops', 'routes', 'trips', 'stop_times'): z.writestr(f + '.txt', kto)
        z.writestr('calendar.txt', 'service_id,monday,tuesday,wednesday,thursday,friday,saturday,sunday,start_date,end_date\n1,1,1,1,1,1,1,1,20200101,%s\n' % e)
dziala = set()
def fetch(url, dest):
    if url not in dziala: raise IOError('brak')
    plik(dest, url)
G['fetch'] = fetch; bad = 0
def proba(opis, key, ma, kopia, zrodla, wiek=1, dni=30, zapas=False, strona=None):
    global bad; k = T + '/c/' + key; dziala.clear(); dziala.update(zrodla)
    class PR: ix = {'routes': [{'op': 'O', 'rp': 'x', 'c': ['ost']}], 'dtEnd': {'O': (datetime.date.today() + datetime.timedelta(days=strona[1])).strftime('%Y%m%d')}} if strona else {'routes': []}
    G['PREV'] = PR; json.dump({'uwagi': [['ost', 'ze źródła zapasowego (x)']] if strona and strona[0] == 'zapas' else []}, open(T + '/kontrola.json', 'w'))
    for x in (k, k + '.wlasny'):
        if os.path.exists(x): os.remove(x)
    if kopia: plik(k, 'kopia', dni); os.utime(k, (time.time() - wiek * 86400,) * 2)
    if kopia and not zapas: open(k + '.wlasny', 'w').close()
    d = T + '/d.zip'; ok = G['fetch_src'](key, d); r = zipfile.ZipFile(d).read('stops.txt').decode() if ok else None; bad += r != ma; print('OK ' if r == ma else 'ZLE', opis, r)
    if os.path.exists(d): os.remove(d)
proba('główne działa', 'ost', 'glowne', True, {'glowne', 'zapas'})
proba('główne nie działa, dobra kopia', 'ost', 'kopia', True, {'zapas'})
proba('kopia za stara', 'ost', 'zapas', True, {'zapas'}, wiek=20)
proba('kopia kończy się za 3 dni', 'ost', 'zapas', True, {'zapas'}, dni=3)
proba('kopia ze źródła zapasowego', 'ost', 'zapas', True, {'zapas'}, zapas=True)
proba('na stronie dobre dane, kopia z zapasu', 'ost', None, True, {'zapas'}, zapas=True, strona=('dobre', 30))
proba('na stronie dane z zapasu', 'ost', 'zapas', True, {'zapas'}, zapas=True, strona=('zapas', 30))
proba('dane na stronie zaraz się kończą', 'ost', 'zapas', True, {'zapas'}, zapas=True, strona=('dobre', 3))
proba('na stronie dobre dane, przewoźnik działa', 'ost', 'glowne', True, {'glowne', 'zapas'}, zapas=True, strona=('dobre', 30))
proba('bez kopii', 'ost', 'zapas', False, {'zapas'})
proba('inne miasto – jak dotąd', 'inne', 'zapas', True, {'zapas'})
proba('nic nie działa', 'inne', 'kopia', True, set())
print('bad', bad); shutil.rmtree(T); sys.exit(bool(bad))

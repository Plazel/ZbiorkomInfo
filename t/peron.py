"""Perony pociągów na stronie = perony z pliku kolejowego (każdy postój każdego kursu); „inny peron” ma być 0 (pojedynczy: pociąg spoza linii strony o tych samych godzinach – ścisłe porównanie z datami robi kontrola.py).
Przykład: python3 -I t/peron.py rail.zip data gda_3,gdy_0,krk_0,km_0,waw_0,poz_0"""
import zipfile,csv,io,sys,json,re,collections
z=zipfile.ZipFile(sys.argv[1]); R=lambda n:csv.DictReader(io.TextIOWrapper(z.open(n),'utf-8-sig')); D=sys.argv[2]
par,nm,pl={}, {}, {}
for r in R('stops.txt'):
    par[r['stop_id']]=r.get('parent_station') or r['stop_id']; nm[r['stop_id']]=r['stop_name']
    m=re.fullmatch(r'\s*(\d+[a-f]?)\s*',r.get('platform_code') or ''); pl[r['stop_id']]=m[1] if m else ''
trips={r['trip_id']:r for r in R('trips.txt')}
print('trasy',len({t['route_id'] for t in trips.values()}))
# strona: (stacja, peron, minuta) wg linii
page=collections.defaultdict(lambda:collections.defaultdict(set)); lines=set()
for f in sys.argv[3].split(','):
    for k,L in json.load(open(f'{D}/rp/{f}.json')).items():
        if not k.startswith('k'): continue
        lines.add(k)
        for d in L['dirs']:
            for t0,pi in {tuple(e[:2]) for p in d['plans'] for e in p}:
                pr=d['prof'][pi]; pf=pr[3] if len(pr)>3 else {};  n=tuple((re.sub(r'^[a-z](.*)p(\d*[a-f]?)$',r'\1',d['stops'][x][0]),t0+o) for x,o in zip(d['pats'][pr[0]],pr[1]))
                for j,((s,t),x) in enumerate(zip(n,d['pats'][pr[0]])): page[s][(t%1440)].add((k,re.search(r'(?:p(\d*[a-f]?))?$',d['stops'][x][0])[1] if str(j) not in pf else pf[str(j)],n))
rows=collections.defaultdict(list)
for r in R('stop_times.txt'):
    h,m,_=(r['departure_time'] or r['arrival_time']).split(':'); rows[r['trip_id']].append((int(r['stop_sequence']),par[r['stop_id']],int(h)*60+int(m),pl[r['stop_id']]))
tot=collections.Counter(); bad=collections.Counter(); emp=collections.Counter(); st=collections.Counter(); stt=collections.Counter()
for t,v in rows.items():
    v.sort(); full={(a,b) for _,a,b,_ in v}
    for _,s,tm,p in v:
        c=[x for x in page.get(s,{}).get(tm%1440,()) if len(set(x[2])&full)>=len(x[2])*.95]
        if not c: continue
        k=c[0][0]; tot[k]+=1; stt[nm[s]]+=1
        if not p: emp[k]+=1
        elif p not in {x[1] for x in c}: bad[k]+=1; st[nm[s]]+=1
print('postoje',sum(tot.values()),'bez peronu w pliku',sum(emp.values()),'inny peron',sum(bad.values()))
print([(k,tot[k],bad[k],round(100*bad[k]/tot[k])) for k,_ in bad.most_common(25)])
print([(s,stt[s],n) for s,n in st.most_common(25)])

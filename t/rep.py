import sys,csv,collections;import os;sys.path.insert(0,os.path.join(os.path.dirname(os.path.abspath(__file__)),'..'));import kolej_zb as k
d='/tmp/kz/skmt/'
st=list(csv.DictReader(open(d+'stop_times.txt',encoding='utf-8-sig')));stops=list(csv.DictReader(open(d+'stops.txt',encoding='utf-8-sig')))
T={t['trip_id']:t for t in csv.DictReader(open(d+'trips.txt',encoding='utf-8-sig'))};R={r['route_id']:r['route_short_name'] for r in csv.DictReader(open(d+'routes.txt',encoding='utf-8-sig'))}
S={s['stop_id']:s for s in stops};SN=lambda i:S[i]['stop_name']
k.REGION_BOX.clear();bad=k.bad_trips('SKMT',stops,st)
by=collections.defaultdict(list)
for x in st: by[x['trip_id']].append(x)
for L in by.values(): L.sort(key=lambda x:int(x['stop_sequence']))
tm=lambda s:int(s.split(':')[0])*60+int(s.split(':')[1])
off=lambda t:[tm(x['arrival_time'] or x['departure_time'])-tm(by[t][0]['departure_time'] or by[t][0]['arrival_time']) for x in by[t]]
G=collections.defaultdict(list)
for t in by:
    if t not in bad: G[(T[t]['route_id'],SN(by[t][-1]['stop_id']),len(by[t]))].append(t)
rep={};miss=collections.Counter()
for t in bad:
    c=G.get((T[t]['route_id'],T[t].get('trip_headsign'),len(by[t])),[])
    if not c: miss[(R[T[t]['route_id']],T[t].get('trip_headsign'),len(by[t]))]+=1;continue
    o=off(t);best=min(c,key=lambda g:sum(abs(a-b) for a,b in zip(off(g),o)))
    rep[t]=(best,sum(abs(a-b) for a,b in zip(off(best),o)))
print('repaired',len(rep),'of',len(bad));print('diff distribution',collections.Counter(min(v[1]//5*5,60) for v in rep.values()))
print('missing',miss.most_common())

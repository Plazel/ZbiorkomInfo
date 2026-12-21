import csv,collections,json,sys
S={r['stop_id']:r for r in csv.DictReader(open('stops.txt',encoding='utf-8-sig'))}
R={r['route_id']:r for r in csv.DictReader(open('routes.txt',encoding='utf-8-sig'))}
tram={r['trip_id'] for r in csv.DictReader(open('trips.txt',encoding='utf-8-sig')) if R[r['route_id']]['route_type'] in('0','900')}
T=collections.defaultdict(list)
for r in csv.DictReader(open('stop_times.txt',encoding='utf-8-sig')):
    if r['trip_id'] in tram: T[r['trip_id']].append((int(r['stop_sequence']),r['stop_id']))
E=collections.Counter()
for v in T.values():
    v.sort()
    for a,b in zip(v,v[1:]): E[(a[1],b[1])]+=1
def cand(n):
    return [k for k,v in S.items() if v['stop_name'].rsplit(' ',1)[0]==n]
def path(names):
    C=[cand(n) for n in names]
    best={c:(0,[c]) for c in C[0]}
    for i in range(1,len(C)):
        nb={}
        for c in C[i]:
            opts=[(s+(1 if E[(p,c)] else 0),pp+[c]) for p,(s,pp) in best.items()]
            nb[c]=max(opts,key=lambda x:x[0])
        best=nb
    s,p=max(best.values(),key=lambda x:x[0])
    gaps=[(names[i],names[i+1]) for i in range(len(p)-1) if not E[(p[i],p[i+1])]]
    return p,s,gaps
A=["Strzyża PKM","Wilka-Krzyżanowskiego","Zamenhofa","Wojska Polskiego","Galeria Bałtycka","Klonowa","Jaśkowa Dolina","Miszewskiego","Politechnika","Opera Bałtycka","Traugutta","Uniwersytet Medyczny","Chodowieckiego","Brama Oliwska","Dworzec PKS","Nowe Ogrody","Węzeł Groddecka"]
B=["Węzeł Groddecka","Śródmieście SKM","Brama Wyżynna","Dworzec Główny","Brama Oliwska","Chodowieckiego","Uniwersytet Medyczny","Traugutta","Opera Bałtycka","Politechnika","Miszewskiego","Jaśkowa Dolina","Klonowa","Galeria Bałtycka","Wojska Polskiego","Zamenhofa","Wilka-Krzyżanowskiego","Strzyża PKM"]
for X in(A,B):
    p,s,g=path(X); print([S[x]['stop_name'] for x in p]); print(p); print('gaps',g)

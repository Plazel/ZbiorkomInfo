# Projekty NetworkMakera z prawdziwych sieci (data/map*.json) – do prób schematów. Przebieg i przystanki każdego kierunku z tego samego wariantu (`vr`).
# python3 t/nm/sieci.py plik.json OBSZAR [miasto] [typy=tram,bus] [linie=1,2,3 albo liczba] [warianty=0/1]
import json,sys,math,os
a=sys.argv[1:]+['']*6
out,area,city,types,sel,var=a[0],a[1],a[2] or None,(a[3] or 'tram,bus').split(','),a[4],a[5]=='1'
K=math.cos(54.45*math.pi/180)*1000
M=json.load(open(f'data/map_{area}.json' if os.path.exists(f'data/map_{area}.json') else 'data/map.json'))['routes'];I=json.load(open(f'data/ix/{area}.json'));st=I['stops']
def geom(g):
    o=[];x=y=0
    for i in range(0,len(g)-1,2):
        x+=g[i];y+=g[i+1];o.append([round(-y/100/1000,6),round(x/100/K,6)])
    return o
sid=lambda k:'n9'+k if k.isdigit() else 'n8'+''.join(str(ord(c)) for c in k)
PAL=['#e6194b','#3cb44b','#4363d8','#f58231','#911eb4','#008080','#9a6324','#800000','#000075','#e6a800']
R=[r for r in I['routes'] if (not city or city in r['c']) and r['t'] in types and r['id'] in M and M[r['id']].get('vr')]
R.sort(key=lambda r:(types.index(r['t']),len(r['n']),r['n']))
if sel and not sel.isdigit():w=sel.split(',');R=[r for r in R if r['n'] in w]
elif sel.isdigit() and int(sel)>1:R=R[:int(sel)]
elif sel:R=[r for r in R if r['n']==sel]
lines=[];kinds={};n=0
for li,r in enumerate(R):
    vr=M[r['id']]['vr'];kd={'tram':'tram','rail':'rail'}.get(r['t'],'street');root=None
    main=[next((v for v in vr if v['d']==d and v.get('m')),None) for d in(0,1)]
    todo=[(v,'B' if d and main[0] else None) for d,v in enumerate(main) if v]
    if var:todo+=[(v,'V') for v in vr if not v.get('m') and int(v.get('n') or 0)>=5]
    for v,di in todo:
        ids=[sid(s) for s in v['s'] if s in st]
        for s in v['s']:
            if s in st:kinds.setdefault(s,set()).add(r['t'])
        if len(ids)<2 or len(v['g'])<4:continue
        l={'id':'l%d'%(1000+n),'num':r['n'],'color':PAL[li%10],'stops':ids,'segs':[{'pts':geom(v['g']),'mode':kd}],'wp':[],'auto':False};n+=1
        if r['t'] in('tram','rail'):l['shape']='round'
        if di and root:
            l['par']=root
            if di=='B':l.update(dir='B',rev=root)
        else:root=l['id']
        lines.append(l)
stops=[]
for k,s in st.items():
    if k not in kinds:continue
    t=kinds[k];o={'id':sid(k),'name':s[0]+(' '+s[1] if s[1] and len(s[1])<3 else ''),'num':s[1] or '','ll':[s[2],s[3]]}
    if 'tram' in t:o['tram']=True
    if t&{'bus','trol','night','reg','repl'}:o['bus']=True
    if 'rail' in t:o['rail']=True
    stops.append(o)
S={'city':{'gdy':'gdynia','sop':'sopot','byd':'bydgoszcz'}.get(city or area,'gdansk'),'lines':lines,'stops':stops,'sel':None,'custom':[],'cats':[],'stFix3':1,'stFix4':1,'stFix5':1,'stHist2':1,'stopFixV':99,'numZI':1,'numZI2':1,'pf1':1}
json.dump(S,open(out,'w'),ensure_ascii=False,separators=(',',':'))
print(out,len(R),'linii',len(lines),'przebiegów',len(stops),'słupków')

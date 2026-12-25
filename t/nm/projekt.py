# Duży projekt NetworkMakera z prawdziwych danych (Gdańsk): linie w obu kierunkach (POWRÓT jako wariant), przebiegi z data/map.json, wszystkie słupki.
# python3 t/nm/projekt.py plik.json [liczba linii=80]
import json,math,sys
N=int(sys.argv[2]) if len(sys.argv)>2 else 80
M=json.load(open('data/map.json'))['routes'];I=json.load(open('data/ix/tri.json'));K=math.cos(54.45*math.pi/180)*1000
st=I['stops'];sid=lambda k:'n9'+k if k.isdigit() else 'n8'+''.join(str(ord(c)) for c in k)
stops=[];use={}
RP={}
def rp(r):
    if r['rp'] not in RP:RP[r['rp']]=json.load(open('data/rp/'+r['rp']+'.json'))
    return RP[r['rp']][r['id']]
def geom(g):
    a=[];x=y=0
    for i in range(0,len(g)-1,2):
        x+=g[i];y+=g[i+1];a.append([round(-y/100/1000,6),round(x/100/K,6)])
    return a
lines=[];kinds={}
R=[r for r in I['routes'] if 'gda' in r['c'] and r['t'] in('tram','bus') and r['id'] in M]
R.sort(key=lambda r:(r['t']!='tram',len(r['n']),r['n']))
PAL=['#e6194b','#3cb44b','#4363d8','#f58231','#911eb4','#008080','#9a6324','#800000','#000075','#e6a800']
for li,r in enumerate(R[:N]):
    gs=M[r['id']]['g'] if 'g' in M[r['id']] else [];gs=[geom(g) for g in gs if len(g)>=8]
    if not gs:continue
    D=rp(r)['dirs'];kd='tram' if r['t']=='tram' else 'street';root=None
    for di,d in enumerate(D[:2]):
        p=d['pats'][0];ids=[]
        for k in (p.get('i') or p.get('s') or range(len(d['stops']))) if isinstance(p,dict) else range(len(d['stops'])):
            s=d['stops'][k];s=s[0] if isinstance(s,list) else s.get('id') if isinstance(s,dict) else s
            s=str(s)
            if s in st:ids.append(sid(s));kinds.setdefault(s,set()).add(r['t'])
        g=max(gs,key=len) if di==0 else (sorted(gs,key=len)[-2] if len(gs)>1 else gs[0][::-1])
        l={'id':'l%d'%(1000+li*2+di),'num':r['n'],'color':PAL[li%10],'stops':ids,'segs':[{'pts':g,'mode':kd}],'wp':[],'auto':False}
        if r['t']=='tram':l['shape']='round'
        if di and root:l.update(par=root,dir='B',rev=root)
        else:root=l['id']
        lines.append(l)
for k,s in st.items():
    if s[4]!='gda' and k not in kinds:continue
    t=kinds.get(k,{'bus'});o={'id':sid(k),'name':s[0]+(' '+s[1] if s[1] else ''),'num':s[1] or '','ll':[s[2],s[3]]}
    if 'tram' in t:o['tram']=True
    if 'bus' in t:o['bus']=True
    stops.append(o)
S={'city':'gdansk','lines':lines,'stops':stops,'sel':None,'custom':[],'cats':[],'stFix3':1,'stFix4':1,'stFix5':1,'stHist2':1,'stopFixV':99,'numZI':1,'numZI2':1,'pf1':1}
json.dump(S,open(sys.argv[1],'w'),ensure_ascii=False,separators=(',',':'))
print(len(lines),'linii/kierunków',len(stops),'przystanków',sum(len(l['segs'][0]['pts']) for l in lines),'punktów',sum(len(l['stops']) for l in lines),'zatrzymań')

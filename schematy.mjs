// Schematy sieci miast do widoku „Schemat” na mapie (data/schemat/<miasto>.json). Układ liczy ten sam rdzeń co schematy w NetworkMakerze –
// funkcja schCore wycinana z networkmaker/index.html (jedno źródło algorytmu), wejście z data/map*.json i data/ix/*.json.
// node schematy.mjs [data] [miasta po przecinku] [--wszystko] [--limit=sekundy] [--watki=3] [--wyjscie=katalog]
// Każdy zestaw ma dwa układy: <miasto>_<zestaw>.json – linie jednego koloru w jednym pasie („Scalaj kierunki” w ustawieniach mapy włączone) i <miasto>_<zestaw>-o.json –
// każda linia we własnym pasie (wyłączone); drugiego nie ma, gdy w zestawie nie ma dwóch linii jednego koloru – strona bierze wtedy pierwszy.
// Liczone są tylko schematy, których sieć się zmieniła (odcisk w data/schemat/odcisk.json); po limicie czasu reszta w następnym budowaniu.
// --start=n – układ z innego punktu startu (gdy w gotowym schemacie coś wyszło źle: policzyć kilka do osobnych katalogów i wybrać najlepszy).
// node schematy.mjs data --przepisz=<dawny odcisk rdzenia> – po zmianie schCore, która nie zmienia tych schematów (np. tylko styl „Mapa” NetworkMakera): gotowe pliki zostają,
// a w odcisk.json zmienia się sam odcisk rdzenia. Tylko po sprawdzeniu, że wynik jest identyczny (t/nm/zgodne.js).
import fs from 'node:fs';import path from 'node:path';import crypto from 'node:crypto';import os from 'node:os';
import {Worker,isMainThread,parentPort,workerData} from 'node:worker_threads';import {fileURLToPath} from 'node:url';
const TU=path.dirname(fileURLToPath(import.meta.url));
export function rdzen(){const s=fs.readFileSync(path.join(TU,'networkmaker/index.html'),'utf8'),a=s.indexOf('function schCore(D,prog){'),b=s.indexOf('\nconst SCHC=new Map();');
 if(a<0||b<a)throw new Error('nie znaleziono schCore w networkmaker/index.html');let k=s.slice(a,b);k=k.slice(0,k.lastIndexOf('}')+1);return {kod:k,schCore:new Function(k+';return schCore')()}}
/* znaczki kierunku na odcinkach jednokierunkowych – funkcje z bloku ZNACZKI w networkmaker/index.html (te same co w NetworkMakerze) */
export function znaczki(){const s=fs.readFileSync(path.join(TU,'networkmaker/index.html'),'utf8'),a=s.indexOf('/*ZNACZKI*/'),b=s.indexOf('/*ZNACZKI_END*/');if(a<0||b<a)throw new Error('nie znaleziono bloku ZNACZKI w networkmaker/index.html');const kod=s.slice(a,b);return{kod,...new Function(kod+';return {schGeo,schTw,schOne,schOd,schZn}')()}}
if(!isMainThread){const {schCore}=rdzen();parentPort.on('message',({i,D})=>{const t=Date.now();try{const R=schCore(D,()=>{});parentPort.postMessage({i,R,ms:Date.now()-t})}catch(e){parentPort.postMessage({i,err:String(e&&e.stack||e)})}})}

const ARG=process.argv.slice(2),OPT=Object.fromEntries(ARG.filter(a=>a.startsWith('--')).map(a=>{const [k,v]=a.slice(2).split('=');return[k,v??'1']})),POZ=ARG.filter(a=>!a.startsWith('--'));
const DATA=path.resolve(POZ[0]||'data'),OUT=path.resolve(OPT.wyjscie||path.join(DATA,'schemat'));
const js=f=>JSON.parse(fs.readFileSync(f,'utf8'));
const TRI=['gda','sop','gdy'],K0=Math.cos(54.45*Math.PI/180)*1000;
/* przebieg z map*.json (przyrosty, setne jednostki) → metry (rzut lokalny wokół środka miasta, y w dół) */
const dec=(g,kx)=>{const o=[];let x=0,y=0;for(let i=0;i+1<g.length;i+=2){x+=g[i];y+=g[i+1];o.push([x/100*kx,y/100*111.195])}return o};
/* kolory linii dokładnie takie, jak rysuje strona: funkcje wycięte z index.html (jedno źródło reguł), policzone dla całego indeksu; AUTO – kolory dobrane automatycznie */
export function kolory(I){const s=fs.readFileSync(path.join(TU,'index.html'),'utf8'),w=(a,b,o)=>{const i=s.indexOf(a),j=i<0?-1:s.indexOf(b,i+a.length);if(i<0||j<0||s.indexOf(a,i+1)>=0)throw new Error('kolory: nie znaleziono w index.html: '+a);return s.slice(i,o?j+b.length:j)},R=I.routes.map(r=>({...r}));
 const kod=[w('const NUM_COL=','\n'),w("const PALETTE={'4'",'\n// the text on a coloured symbol'),w('const SEP_AREAS=','\n'),w('const areaOf=','\n'),w('function nightTrams(){','\nfunction setCorridor('),w('function lineColor(r){','\n')].join('\n');
 const {of,A}=new Function('IDX',kod+';nightTrams();autoColors();return {of:lineColor,A:AUTO_COL}')({...I,routes:R}),K=new Map(R.map(r=>[r.id,String(of(r)).toLowerCase()]));return {K,A}}
/* kolejność linii jak w sekcji Rozkłady (funkcja sections z index.html – jedno źródło): rodzaje po kolei, S-Bahn/SKM przed innymi pociągami, dalej numery rosnąco. Krynica i Nowy Sącz mają sekcje według przewoźników –
   przy krańcu nie widać, czyja to linia, więc autobusy razem, po numerach */
const KOL=new Map();function kolejnosc(I,miasto){const k0=KOL.get(miasto);if(k0)return k0;const s=fs.readFileSync(path.join(TU,'index.html'),'utf8'),w=(a,b)=>{const i=s.indexOf(a),j=i<0?-1:s.indexOf(b,i+a.length);if(i<0||j<0||s.indexOf(a,i+1)>=0)throw new Error('kolejność: nie znaleziono w index.html: '+a);return s.slice(i,j)};
 const S=new Function('IDX','city',[w('const NUM_COL=','\n'),w('const SEP_AREAS=','\n'),w('const areaOf=','\n'),w('const inCity=','\n'),w('function sections(){','\n// an example of lines to join')].join('\n')+';return sections().map(q=>({icon:q.icon,lines:q.lines.map(r=>r.id),n:q.lines.map(r=>r.n)}))')(I,miasto);
 let L=S.flatMap(q=>q.lines);if(['km','ns'].includes(miasto)){const C=new Intl.Collator('pl',{numeric:true}),A=S.flatMap(q=>q.lines.map((id,i)=>[id,q.n[i],['bus','night','rail'].indexOf(q.icon),/^\p{Lu}\p{Ll}{3,}/u.test(q.n[i])?1:0]));A.sort((a,b)=>a[2]-b[2]||a[2]<2&&(a[3]-b[3]||C.compare(a[1],b[1])));L=A.map(a=>a[0])}
 const m=new Map(L.map((id,i)=>[id,i]));KOL.set(miasto,m);return m}
/* Kursy skrócone: przystanki na trasie linii (nie jej krańce), na których kończy co najmniej SKR kursów jednego kierunku i nie mniej niż pięć dziennie (12 – Strzyża PKM: co piąty). Tylko prawdziwe kursy skrócone: bez zjazdów
   do zajezdni (dp) i bez stacji, na której pociąg kończy, a linia jedzie dalej innym składem (Gdańsk Osowa – nie ma jej w `ve`). Miejsce już pokazane (P0: „linia|przystanek”) znika dopiero poniżej SKR0 – przy zmianach
   o jeden kurs schemat nie jest liczony od nowa co kilka dni */
const SKR=.18,SKR0=.13;
export function skrocone(m,nz,P0,id){const o=new Set(),dp=new Set(m.dp||[]),ve=new Set((m.ve||[]).map(nz));for(const d of[0,1]){const V=m.vr.filter(v=>v.d===d&&v.n&&!v.s.some(x=>dp.has(x))),t=V.reduce((a,v)=>a+v.n,0),c=new Map();if(t<8)continue;
  V.forEach(v=>{if(v.m)return;const n=nz(v.s[v.s.length-1]);c.set(n,(c.get(n)||0)+v.n)});c.forEach((k,n)=>{if(ve.has(n)&&k>=5&&k/t>=(P0&&P0.has(id+'|'+n)?SKR0:SKR))o.add(n)})}return[...o].sort()}
const ZN=20;   /* (wysokość znaku linii przy krańcu; nazwy krańców – pogrubione, tej samej wielkości co pozostałe: większe, wielkimi literami, przytłaczały rysunek) */
const isRail=r=>r.t==='rail',szyny=r=>['tram','trol','rail'].includes(r.t)&&!r.nt;
/* rodzaj drogi: 0 – ulica (także tory tramwajowe), 1 – kolej, 2 – metro, 3 – woda; tylko linie tej samej drogi mogą jechać na schemacie tą samą ulicą */
const tor=r=>r.cat==='ferry'?3:!isRail(r)?0:r.cat==='metro'?2:1;
const CROP=new Set(['reg','xb','priv']),daleka=r=>isRail(r)&&r.cat!=='metro'||CROP.has(r.cat);
const ZEST={szyny:{f:szyny},czeste:{f:r=>r.t!=='night'&&!r.nt&&(szyny(r)||r.f)},dzienne:{f:r=>r.t!=='night'&&!r.nt},nocne:{f:r=>r.t==='night'||r.nt}};

/* linie miasta → wejście rdzenia; linie jednego koloru jednym wspólnym pasem („Scalaj kierunki” włączone) albo każda własnym (osobno) */
export function wejscie(I,M,CW,miasto,set,osobno=false,P0=null){
 if(!I.kol)I.kol=kolory(I);
 const inC=r=>miasto==='all'?(r.c||[]).some(c=>TRI.includes(c)||c==='oth')&&!(r.c||[]).includes('nm'):(r.c||[]).includes(miasto),aIn=a=>miasto==='all'?TRI.includes(a):a===miasto;
 const L=I.routes.filter(r=>inC(r)&&ZEST[set].f(r)&&M[r.id]&&r.cat!=='cable').sort((a,b)=>a.id<b.id?-1:1);
 let la=0,ln=0;L.forEach(r=>M[r.id].vr.forEach(v=>v.m&&v.s.forEach(s=>{const S=I.stops[s];if(S&&aIn(S[4])){la+=S[2];ln++}})));if(!ln)return null;la/=ln;
 const kx=111.195*Math.cos(la*Math.PI/180)/(K0/1000),P=s=>{const S=I.stops[s];return[S[3]*K0*kx,-S[2]*1000*111.195]};
 /* zasięg sieci miejskiej: otoczka przystanków linii miejskich; kolej i linie regionalne pokazywane do niej (i odrobinę dalej), dalszy ciąg – strzałka
    z nazwami stacji końcowych. Bez tego kilkadziesiąt stacji w promieniu 60 km zmniejszało miasto do małej plamy */
 const BP=[],seen=new Set();L.forEach(r=>{if(!daleka(r))M[r.id].vr.forEach(v=>v.m&&v.s.forEach(x=>{if(I.stops[x]&&!seen.has(x)){seen.add(x);BP.push(P(x))}}))});
 let H=null,RR=0;if(BP.length>=25){H=otoczka(BP);let a=0;H.forEach((p,i)=>{const q=H[(i+1)%H.length];a+=p[0]*q[1]-q[0]*p[1]});RR=Math.sqrt(Math.abs(a)/2/Math.PI);if(!(RR>800))H=null}
 const blisko=(x,q)=>{const d=odH(H,q);return d<=Math.max(1500,.2*RR)||aIn(I.stops[x][4])&&d<=.7*RR};
 /* zespoły przystanków: ta sama nazwa, słupki do 300 m od siebie */
 const uz=new Set(),RUN=[],CEL=new Map();
 L.forEach(r=>{const V=[0,1].map(d=>M[r.id].vr.find(v=>v.m&&v.d===d)).filter(Boolean);V.forEach((v,k)=>{let s=v.s.filter(x=>I.stops[x]),g=dec(v.g,kx),e0=null,e1=null;
   if(daleka(r)){const Q=s.map(P);let c=H?s.map((x,i)=>blisko(x,Q[i])):[];if(!c.includes(true)){c=s.map(x=>aIn(I.stops[x][4]));if(!c.includes(true))return}
     const N=s.length;let a=c.indexOf(true)-1,b=c.lastIndexOf(true)+1;if(a<=2)a=0;if(b>=N-3)b=N-1;   /* (jedna stacja dalej; do krańca, gdy zostały najwyżej dwie) */
     /* (dalszy ciąg: punkt tuż za ostatnią pokazaną stacją, w stronę następnej; wspólny dla linii jadących dalej tą samą drogą) */
     const cel=(i,j,kon)=>{const n=I.stops[s[i]][0]+'|'+I.stops[s[j]][0],dx=Q[j][0]-Q[i][0],dy=Q[j][1]-Q[i][1],d=Math.hypot(dx,dy)||1,t=Math.min(d,Math.max(900,.12*(RR||d)));
       const o=CEL.get(n)||CEL.set(n,{n:new Map(),x:Q[i][0]+dx/d*t,y:Q[i][1]+dy/d*t}).get(n),m=I.stops[s[kon]][0];o.n.set(m,(o.n.get(m)||0)+1);return o};
     if(a>0)e0=cel(a,a-1,0);if(b<N-1)e1=cel(b,b+1,N-1);
     if(e0||e1){const near=(q,f)=>{let bi=f,bd=1e18;for(let i=f;i<g.length;i++){const d=Math.hypot(g[i][0]-q[0],g[i][1]-q[1]);if(d<bd){bd=d;bi=i}}return bi};const i0=e0?near(Q[a],0):0,i1=e1?near(Q[b],i0):g.length-1;
       g=[...(e0?[[e0.x,e0.y]]:[]),...g.slice(i0,i1+1),...(e1?[[e1.x,e1.y]]:[])];s=s.slice(a,b+1)}}
   if(s.length<2||g.length<2)return;s.forEach(x=>uz.add(x));RUN.push({r,k,s,g,e0,e1})})});
 const gr=new Map();[...uz].sort().forEach(s=>{const n=I.stops[s][0];(gr.get(n)||gr.set(n,[]).get(n)).push(s)});
 const LI=new Map();RUN.forEach(({r,s})=>s.forEach(x=>(LI.get(x)||LI.set(x,new Set()).get(x)).add(r.id)));const RAIL=new Set(L.filter(isRail).map(r=>r.id));
 const UN=[],UX=new Map(),GP=[];[...gr].sort((a,b)=>a[0]<b[0]?-1:1).forEach(([n,g])=>{const od=new Set(),p=g.map(P);g.forEach((_,i)=>{if(od.has(i))return;const c=[i];od.add(i);for(let k=0;k<c.length;k++)g.forEach((_,j)=>{if(!od.has(j)&&Math.hypot(p[j][0]-p[c[k]][0],p[j][1]-p[c[k]][1])<300){od.add(j);c.push(j)}});
   GP.push({n,ids:c.map(j=>g[j]),p:c.map(j=>p[j]),l:new Set(c.flatMap(j=>[...LI.get(g[j])])),st:c.some(j=>[...LI.get(g[j])].some(i=>RAIL.has(i))),mj:c.some(j=>[...LI.get(g[j])].some(i=>!RAIL.has(i))),x:c.reduce((t,j)=>t+p[j][0],0)/c.length,y:c.reduce((t,j)=>t+p[j][1],0)/c.length})})});
 /* stacja i przystanki miejskie przy niej („Gdańsk Brętowo” i „Brętowo PKM”) – jeden węzeł: jedno miejsce i jeden symbol na schemacie (wezly) */
 wezly(GP,MIA[miasto]||[]).forEach(({g,name})=>{const u=UN.length,n=g.length;g.forEach(q=>q.ids.forEach(i=>UX.set(i,u)));UN.push({name,p:g.flatMap(q=>q.p),x:g.reduce((t,q)=>t+q.x,0)/n,y:g.reduce((t,q)=>t+q.y,0)/n,...(n>1?{w:g}:{})})});
 CEL.forEach(o=>{o.u=UN.length;UN.push({name:[...o.n].sort((a,b)=>b[1]-a[1]||(a[0]<b[0]?-1:1)).slice(0,2).map(q=>q[0]).join(', '),x:o.x,y:o.y,dal:1})});
 /* im dalej za miastem, tym mocniej ściśnięte odległości (promieniście od środka – kolejność i połączenia ulic bez zmian): kilka stacji kolei 30–60 km dalej
    zmniejszało całe miasto do małej plamy w środku rysunku */
 const med=a=>a.sort((x,y)=>x-y)[a.length>>1],mx=med(UN.map(u=>u.x)),my=med(UN.map(u=>u.y)),od=UN.map(u=>Math.hypot(u.x-mx,u.y-my)).sort((x,y)=>x-y),R0=od[Math.floor((od.length-1)*.85)]||1,FR=.22*R0;
 const rm=v=>Math.round(v*10)/10,sh=p=>{const x=p[0]-mx,y=p[1]-my,d=Math.hypot(x,y),k=d>R0?(R0+FR*Math.log(1+(d-R0)/FR))/d:1;return[rm(x*k),rm(y*k)]};UN.forEach(u=>{[u.x,u.y]=sh([u.x,u.y]);if(u.p)u.p=u.p.map(sh)});
 const lines=[],ids=[],gl=new Map(),PAS=new Map();
 const OPIS=[];RUN.forEach(({r,k,s,g,e0,e1})=>{const st=[],sn=[];if(e0){st.push([e0.u,UN[e0.u].x,UN[e0.u].y]);sn.push(['<',e0.x,e0.y])}s.forEach(x=>{const u=UX.get(x);if(!st.length||st[st.length-1][0]!==u){st.push([u,...sh(P(x))]);sn.push([I.stops[x][0],...P(x)])}});if(e1){st.push([e1.u,UN[e1.u].x,UN[e1.u].y]);sn.push(['>',e1.x,e1.y])}if(st.length<2)return;
   const b=gl.has(r.id);if(b){const A=gl.get(r.id);if(!st.some(q=>!A.u.has(q[0])))return}   /* (drugi kierunek tylko, gdy obsługuje przystanki spoza pierwszego) */
   const li=lines.length,g0=b?gl.get(r.id).li:li,sz=set!=='nocne'&&!szyny(r)&&!r.f;if(!b)gl.set(r.id,{li,u:new Set(st.map(q=>q[0]))});
   /* pas linii (bez „osobno”): wszystkie linie rysowane tym samym kolorem razem, bez względu na rodzaj pojazdu (rzadkie autobusy, tramwaje i trolejbusy są tak samo szare) */
   const kl=I.kol.K.get(r.id);let pas=g0;if(!osobno){if(!PAS.has(kl))PAS.set(kl,li);pas=PAS.get(kl)}
   const n=String(r.n).length,okr=r.t==='tram'||isRail(r)||r.nt;
   lines.push({g:pas,g0,tr:tor(r),w:sz?7:8,num:String(r.n),color:kl,bw:n>3?10+6*n:okr&&n>2?ZN+5.5*(n-2):n>2?ZN+2:ZN,pts:g.map(sh),st,loop:false,b,v:false,ow:false,tu:[...new Set([st[0][0],st[st.length-1][0]])]});ids.push(r.id);OPIS.push({st:sn,pts:g,d:k})});
 if(!lines.some(l=>l.st.length>1))return null;
 /* kolejność znaków przy krańcach i miejsca kursów skróconych (sk – zespoły na narysowanej trasie linii, poza jej krańcami) */
 const KO=kolejnosc(I,miasto),SK=[];lines.forEach((l,li)=>{l.o=KO.get(ids[li])??1e5+li;if(l.g0!==li)return;const id=ids[li],R_=lines.flatMap((m,j)=>m.g0===li?[j]:[]),na=new Map(),kr=new Set(R_.flatMap(j=>[lines[j].st[0][0],lines[j].st[lines[j].st.length-1][0]])),kn=new Set(M[id].vr.filter(v=>v.m).flatMap(v=>[v.s[0],v.s[v.s.length-1]].map(x=>(I.stops[x]||[])[0])));
  R_.forEach(j=>OPIS[j].st.forEach((q,i)=>{if(!na.has(q[0]))na.set(q[0],lines[j].st[i][0])}));const u=[];skrocone(M[id],x=>(I.stops[x]||[])[0],P0,id).forEach(n=>{const z=na.get(n);if(z===undefined||kr.has(z)||kn.has(n)||UN[z].dal)return;SK.push(id+'|'+n);if(!u.includes(z))u.push(z)});if(u.length)l.sk=u});
 if(!osobno){const m=new Map();lines.forEach(l=>m.set(l.g,Math.min(m.get(l.g)||9,l.w)));lines.forEach(l=>{l.w=m.get(l.g)})}   /* (jeden pas – jedna grubość) */
 /* odcinki, którymi linia jeździ też w drugą stronę (znaczki kierunku): drugi kierunek nienarysowany (bez własnych przystanków) i warianty; drugi kierunek narysowany – porównuje rysunek (schOne) */
 const dwie=schTw=>lines.map((l,li)=>{const A=OPIS[li],para=lines.some((m,j)=>j!==li&&m.g0===l.g0),O=M[ids[li]].vr.filter(v=>!para||!v.m).map(v=>{const s=v.s.filter(x=>I.stops[x]),wl=v.m&&v.d===A.d;return{st:s.map(x=>[I.stops[x][0],...P(x)]),pts:dec(v.g,kx),g:para||wl}}).filter(o=>o.st.length>1);O.push({...A,g:true});   /* (własna trasa zawsze też: dojazd i powrót tą samą ulicą – N65 do Dębogórza) */const t=schTw(A,O);return t.every(Boolean)?true:t.some(Boolean)?t:false}),
  /* linia li staje w zespole u w obu kierunkach, a przy nim jeździ tam i z powrotem tą samą ulicą */dwukier=tw=>(li,l,u)=>{const t=tw[li],T=i=>t===true||!!t&&!!t[i],K=l.st.flatMap((x,i)=>x===u?[i]:[]);if(K.some(k=>T(k)&&k+1<l.st.length&&K.some(j=>j>0&&l.st[j-1]===l.st[k+1])))return true;   /* (jedna trasa: dojazd i powrót przez ten sam przystanek) */
   const k=K.find(k=>T(k-1)||T(k));if(k===undefined)return false;const n=OPIS[li].st[k]&&OPIS[li].st[k][0],V=M[ids[li]].vr,ma=d=>V.some(v=>v.d===d&&v.s.some(x=>I.stops[x]&&I.stops[x][0]===n)),PR=new Set(V.flatMap(v=>v.s.slice(1).map((x,i)=>(I.stops[v.s[i]]||[])[0]+'|'+(I.stops[x]||[])[0])));if([...PR].some(z=>{const [a,b]=z.split('|');return a===n&&b!==n&&PR.has(b+'|'+a)}))return true;return ma(OPIS[li].d)&&V.some(v=>v.d!==OPIS[li].d)&&ma(1-OPIS[li].d)},
  obie=()=>lines.map((l,li)=>{if(lines.some((m,j)=>j!==li&&m.g0===l.g0))return null;const A=OPIS[li],V=M[ids[li]].vr.filter(v=>v.d!==A.d);if(!V.length)return null;const n=new Set(V.flatMap(v=>v.s.map(x=>I.stops[x]&&I.stops[x][0])));return new Set(l.st.filter((q,i)=>/^[<>]$/.test(A.st[i][0])||n.has(A.st[i][0])).map(q=>q[0]))});
 return{ids,sk:SK,dwie,dwukier,obie,uz:UN.map((u,i)=>({id:u.w?u.w[0].ids[0]:[...UX].find(q=>q[1]===i)?.[0]||null,dal:u.dal,...(u.w?{w:u.w.map(g=>g.ids[0]),nn:u.w.map(g=>g.n)}:{})})),D:{style:'cur',fst:17,low:1,bh:ZN,tm:4,lines,units:UN.map(u=>({name:u.name,x:u.x,y:u.y,...(u.p&&u.p.length>1?{p:u.p}:{}),...(u.dal?{d:1}:{}),...(u.w?{w:1}:{})})),cw:CW}}}
/* Węzły przesiadkowe: stacja kolei (metra) i przystanki o innej nazwie, które do niej należą – „Gdańsk Brętowo” i „Brętowo PKM”, „Gdynia Główna” i „Gdynia Dworzec Gł. PKP”, „Warszawa Gdańska”,
   „Dworzec Gdański” i „Dworzec Gdański A17”. Decyduje nazwa (ta sama po odjęciu miasta i słów oznaczających dworzec) i odległość; przystanek, który sam mówi, że jest przy stacji (PKP, SKM, Dworzec, Bf…), może być
   dalej i mieć nazwę niepełną. Przystanki, na których staje ta sama linia, to zawsze dwa miejsca (Gdynia Dworzec Gł. PKP – Hala, Morska): przy stacji zostaje jeden, pozostałe osobno */
const MIA={gda:['gdansk'],gdy:['gdynia'],sop:['sopot'],all:['gdansk','gdynia','sopot'],waw:['warszawa'],krk:['krakow'],poz:['poznan'],prg:['praha'],ber:['berlin'],muc:['munchen'],ffm:['frankfurt'],ham:['hamburg'],fl:['flensburg'],ns:['nowy','sacz']};
const ZNST=new Set('pkp skm pkm ska wkd dworzec dw stacja kolejowy przesiadkowy metro s su u bf bhf bahnhof hbf hauptbahnhof nadrazi nadr station stasjon stanica cs t'.split(' ')),GLOW=new Set('glowny glowna glowne gl hl hlavni hbf hauptbahnhof'.split(' ')),
 POBOK=new Set('wezel sw swietego sw al aleje aleja pl plac ul im p r'.split(' ')),STRONY=new Set('nord sud ost west wschod zachod polnoc poludnie wschodni zachodni tunel tram autobus'.split(' ')),SKRN={pln:'polnocny',pld:'poludniowy',os:'osiedle'};
const slowa=n=>n.replace(/\s[AC]\d+$/,'').toLowerCase().replace(/ł/g,'l').replace(/ß/g,'ss').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/s\+u/g,'su').split(/[^a-z0-9]+/).filter(Boolean);
/* z – czy nazwa mówi o stacji, k – słowa, które ją odróżniają (początki: „Wschodnia” i „Wschodni”), g – dworzec główny albo sama nazwa miasta */
const opisN=(n,M)=>{const w=slowa(n),z=w.some(x=>ZNST.has(x))&&!(w.includes('pks')&&!w.includes('pkp')),t=w.filter(x=>(x.length>1||/\d/.test(x))&&!ZNST.has(x)&&!GLOW.has(x)&&!POBOK.has(x)&&!M.includes(x)&&x!=='pks').map(x=>SKRN[x]||x),k=[...new Set(t.map(x=>x.slice(0,6)))];return{z,k,t:t.join(' '),g:!k.length&&w.some(x=>GLOW.has(x)||M.includes(x)||ZNST.has(x))}};
/* nazwa bez dopisku ulicy: „Dworzec Wschodni (Kijowska)”, „Gdynia Dworzec Gł. PKP - Hala” */
const bezD=n=>n.replace(/\s+-\s+.*$/,'').replace(/\s*\([^)]*\)\s*$/,'').replace(/\s[AC]\d+$/,'').trim()||n;
export function wezly(G,M){const P=new Map(G.map(g=>[g,{a:opisN(g.n,M),b:opisN(bezD(g.n),M),c:g.n.split('/').map(x=>opisN(x,M))}])),odl=(a,b)=>{let m=1e18;for(const p of a.p)for(const q of b.p){const d=Math.hypot(p[0]-q[0],p[1]-q[1]);if(d<m)m=d}return m};
 const zaw=(a,b)=>a.length&&a.every(x=>b.includes(x)),row=(a,b)=>a.length===b.length&&zaw(a,b);
 /* pokrewieństwo nazw stacji i przystanku: 0 – brak, 1 – niepełna nazwa przy przystanku „przy stacji”, 2 – dopisek (ulica, wejście), 3 – ta sama nazwa */
 const pokr=(R,N)=>{const r=P.get(R).b,x=P.get(N),t=o=>{if(r.g||!r.k.length)return o.z&&(o.g||o.k.every(w=>[...STRONY].some(s=>s.startsWith(w)||w.startsWith(s.slice(0,6)))))?o.k.length?1:3:0;return row(r.k,o.k)&&(o.z||N.st)?3:o.z&&(zaw(r.k,o.k)||zaw(o.k,r.k))?1:0};
   const p=[t(x.a),r.t&&r.t===x.a.t?2.5:0,/* (nazwa bez słowa „stacja” – tylko dokładnie ta sama: „Port Lotniczy”, ale nie „Barcice - Kościół” przy stacji Barcice) */Math.min(t(x.b),bezD(N.n)===N.n?3:2),...x.c.map(o=>Math.min(t(o),x.c.length>1?1.5:3))];return Math.max(...p)};
 const E=[];G.forEach(R=>{if(!R.st)return;G.forEach(N=>{if(N===R||N.st&&!N.mj&&R.mj)return;const d=odl(R,N);if(d>=350)return;const k=pokr(R,N);if(!k||k===2.5&&d>=220)return;E.push({R,N,k,d})})});
 E.sort((a,b)=>b.k-a.k||a.d-b.d||(a.R.n+a.N.n<b.R.n+b.N.n?-1:1));
 const W=new Map(G.map(g=>[g,[g]]));E.forEach(({R,N})=>{const a=W.get(R),b=W.get(N);if(a===b||a.some(p=>b.some(q=>[...p.l].some(i=>q.l.has(i))||p.st&&q.st&&!pokr(p,q)&&!pokr(q,p))))return;/* (dwie stacje o niespokrewnionych nazwach to nigdy jeden węzeł: Hauptbahnhof i Mönckebergstraße przez „HBF/Mönckebergstraße”) */const c=[...a,...b];c.forEach(g=>W.set(g,c))});
 return[...new Set(W.values())].map(g=>{if(g.length<2)return{g,name:g[0].n};const name=nazwaW(g,M),w=q=>(q.n===name?4:0)+(q.n.includes(name)?2:0)+(q.mj?1:0);return{g:g.slice().sort((a,b)=>w(b)-w(a)||b.l.size-a.l.size||(a.n<b.n?-1:1)),name}})}
/* nazwa węzła jak na zwykłej mapie – z przystanków miejskich, bez dopisku ulicy (jest w niej i miejsce, i dworzec: „Brętowo PKM”); nazwa stacji, gdy sama mówi o stacji i nie zaczyna się od miasta („S Friedenau”, nie „Rubensstr./S Friedenau”).
   Kilka różnych: ta, która mieści się w pozostałych, wspólny początek („Dworzec Główny” z „… Tunel” i „… Zachód”), a bez tego – przystanku z największą liczbą linii */
function nazwaW(g,M){const pelna=n=>{const o=opisN(n,M);return o.k.length>0||slowa(n).some(x=>GLOW.has(x)||M.includes(x)||/^(dworzec|bahnhof|nadrazi)$/.test(x))},kr=n=>{const b=bezD(n),u=b.split('/')[0].trim();for(const x of[u,b])if(x!==n&&opisN(x,M).z&&pelna(x)&&opisN(x,M).k.length)return x;return opisN(b,M).z&&pelna(b)?b:n.replace(/\s[AC]\d+$/,'')},
  miej=g.filter(q=>q.mj),A=[...miej,...g.filter(q=>!q.mj&&(!miej.length||opisN(q.n,M).z&&!M.includes(slowa(q.n)[0])))],B=new Map();A.forEach(q=>{const n=kr(q.n);B.set(n,(B.get(n)||0)+q.l.size)});const N=[...B.keys()];if(N.length===1)return N[0];
 const w1=N.filter(n=>pelna(n)&&N.every(x=>(' '+x).replace(/\//g,' ').includes(' '+n)))[0];if(w1)return w1;const w=N.map(n=>n.split(' '));let i=0;while(w.every(x=>x[i]!==undefined&&x[i]===w[0][i]))i++;const wsp=w[0].slice(0,i).join(' ').replace(/[\s,/(-]+$/,'');if(wsp&&pelna(wsp))return wsp;
 const st=g.find(q=>q.st&&N.length>2&&pelna(q.n)&&!M.includes(slowa(q.n)[0]));return st?bezD(st.n):[...B].sort((a,b)=>b[1]-a[1]||(a[0]<b[0]?-1:1))[0][0]}
/* otoczka wypukła i odległość punktu od niej (0 w środku) */
function otoczka(p){p=[...p].sort((a,b)=>a[0]-b[0]||a[1]-b[1]);const x=(o,a,b)=>(a[0]-o[0])*(b[1]-o[1])-(a[1]-o[1])*(b[0]-o[0]),pol=q=>{const h=[];for(const c of q){while(h.length>1&&x(h[h.length-2],h[h.length-1],c)<=0)h.pop();h.push(c)}h.pop();return h};return[...pol(p),...pol([...p].reverse())]}
function odH(H,q){let m=1e18,wew=true;for(let i=0;i<H.length;i++){const a=H[i],b=H[(i+1)%H.length],dx=b[0]-a[0],dy=b[1]-a[1],l=dx*dx+dy*dy||1;if(dx*(q[1]-a[1])-dy*(q[0]-a[0])<0)wew=false;const t=Math.max(0,Math.min(1,((q[0]-a[0])*dx+(q[1]-a[1])*dy)/l));m=Math.min(m,Math.hypot(q[0]-a[0]-t*dx,q[1]-a[1]-t*dy))}return wew?0:m}

/* wynik rdzenia → zwarty zapis: box, L – linie [id, grubość, przebieg w dziesiątych jednostki, przyrosty], S – przystanki, N – numery na liniach */
export function zapis(R,w){const f1=v=>Math.round(v*10)/10;
 const L=R.lines.map((p,i)=>p?[w.ids[i],p.w,sciezka(p.d)]:[w.ids[i],0,'']);
 const S=R.stops.map(q=>{
   const z=w.uz[q.u]||{},   /* (zespół podany przez rdzeń, nie szukany po nazwie: „3 Maja” jest w Gdyni i w Sopocie, a przez oba jeździ ta sama linia) */
    o={n:z.nn?[...new Set([q.n,...z.nn])].join(' / '):q.n,   /* (węzeł: nazwa na schemacie i nazwy wszystkich jego przystanków – po każdej da się go znaleźć) */
     l:q.ls,b:q.S.map(b=>b.flat().map(f1)),r:f1(q.r),t:[q.L.an==='start'?0:q.L.an==='end'?2:1,f1(q.L.x),f1(q.L.y),q.L.rot,q.L.fs,q.L.tl]};
   if(z.id)o.id=z.id;if(z.w)o.w=z.w;   /* (w – po jednym słupku każdego przystanku węzła) */
   if(z.dal)o.d=1;if(q.T)o.T=1;if(q.od!=null)o.od=Math.round(q.od*100)/100;/* g – znaki linii kończących tu trasę, gs – linii, których część kursów tu kończy (znak odwrócony; osobne pole – starsze wersje aplikacji go nie znają i nie pokażą krańca, którego nie ma) */
   for(const [k,vo] of[['g',false],['gs',true]]){const a=q.bg.filter(b=>!!b.vo===vo);if(a.length)o[k]=a.map(b=>[b.g,b.w,f1(b.x),f1(b.y)])}return o});
 return{box:R.box.map(Math.round),L,S,N:R.nums.map(e=>e.map(b=>[b.g,b.w,f1(b.x),f1(b.y)]))}}
/* linie, które cofają się po własnym śladzie dalej niż PR jednostek od znaku przystanku (dwa zakręty wciśnięte w za krótki odcinek): [„linia przystanek odległość”], n – wszystkie zawrotki */
export function czubki(D,PR=6){const pts=(p,q,a,b)=>{const dx=b[0]-a[0],dy=b[1]-a[1],L=dx*dx+dy*dy;let t=L?((p-a[0])*dx+(q-a[1])*dy)/L:0;t=t<0?0:t>1?1:t;return Math.hypot(a[0]+dx*t-p,a[1]+dy*t-q)};
 const o=[];o.n=0;D.L.forEach((l,li)=>{if(!l[2])return;const t=l[2].match(/[Mla]|-?\d+/g);let k=0,c='',x=0,y=0,u=null;const P=[];let G=[];const kon=()=>{/* próbki co 1 j.: czubek = 6 j. przed i 6 j. za nim to samo miejsce, a sam czubek dalej */const Q=[];for(let i=1;i<G.length;i++){const [a,b]=[G[i-1],G[i]],n=Math.max(1,Math.round(Math.hypot(b[0]-a[0],b[1]-a[1])));for(let j=0;j<n;j++)Q.push([a[0]+(b[0]-a[0])*j/n,a[1]+(b[1]-a[1])*j/n])}for(let i=7;i<Q.length-7;i++){const d=Math.hypot(Q[i-6][0]-Q[i+6][0],Q[i-6][1]-Q[i+6][1]);if(d<2.2&&Math.hypot(Q[i][0]-Q[i-6][0],Q[i][1]-Q[i-6][1])>4){P.push(Q[i].map(v=>Math.round(v)));i+=8}}G=[]};/* kierunek na początku i końcu każdego kawałka */
 while(k<t.length){if(/[Mla]/.test(t[k]))c=t[k++];if(c==='M'){kon();x=+t[k++];y=+t[k++];G=[[x/10,y/10]];continue}let r=0,sw=0;if(c==='a'){r=+t[k];sw=+t[k+4];k+=5}const dx=+t[k++],dy=+t[k++],L=Math.hypot(dx,dy);
  if(c==='a'&&L>1){const R=Math.max(r,L/2),h=Math.sqrt(Math.max(0,R*R-L*L/4))*(sw?1:-1),cx=x+dx/2-dy/L*h,cy=y+dy/2+dx/L*h,a0=Math.atan2(y-cy,x-cx);let da=Math.atan2(y+dy-cy,x+dx-cx)-a0;if(sw&&da<0)da+=2*Math.PI;if(!sw&&da>0)da-=2*Math.PI;const n=Math.max(2,Math.ceil(Math.abs(da)*R/20));for(let q=1;q<n;q++)G.push([(cx+R*Math.cos(a0+da*q/n))/10,(cy+R*Math.sin(a0+da*q/n))/10])}x+=dx;y+=dy;G.push([x/10,y/10])}kon();
 P.forEach(p=>{o.n++;let m=1e9,n='';D.S.forEach(s=>{if(!s.l.includes(li))return;s.b.forEach(b=>{const d=pts(p[0],p[1],[b[0],b[1]],[b[2],b[3]]);if(d<m){m=d;n=s.n}})});if(m>PR)o.push(D.L[li][0]+' '+n+' '+Math.round(m))})});return o}
/* dopisek do gotowego schematu, niezależny od układu (nie liczy go od nowa): J – znaczki kierunku na odcinkach jednokierunkowych, C – kolory linii dobrane automatycznie, według których linie mają wspólny pas */
let ZK=null;
export function dodaj(o,w,I,osobno){if(!ZK)ZK=znaczki();const id=new Map(w.uz.map((u,i)=>[u.id,i])),tw=w.dwie(ZK.schTw);
 const ob=w.obie(),L=o.L.map(([,b,d],i)=>({d,w:b,g:w.D.lines[i].g,g0:w.D.lines[i].g0,b:w.D.lines[i].b,tw:tw[i],ob:ob[i],st:w.D.lines[i].st.map(q=>q[0])})),S=o.S.map(s=>({u:s.id?id.get(s.id):-1,l:s.l,b:s.b,r:s.r,od:s.d?0:s.o1?null:s.od}));
 o.J=ZK.schOne(L,S,o.N.flat().map(b=>({w:b[1],x:b[2],y:b[3]})));
 const dk=w.dwukier(tw);ZK.schOd(L,S).forEach((v,i)=>{const s=o.S[i];if(s.o1){delete s.od;delete s.o1}if(!s.d&&s.od==null&&v!=null&&!s.l.some(li=>dk(li,L[li],S[i].u))){s.od=Math.round(v*100)/100;s.o1=1}});   /* (o1 – dopisane tutaj, nie przez rdzeń; nie tam, gdzie linia wjeżdża i wraca tą samą ulicą w jednym kursie – N65 do Dębogórza) */
 /* o0 – rdzeń zna tylko narysowane trasy; gdy linia staje tu też jadąc z powrotem tą samą ulicą (kursy dłuższe od narysowanej trasy), przystanek nie jest jednokierunkowy */
 o.S.forEach((s,i)=>{delete s.o0;if(!s.d&&!s.o1&&s.od!=null&&s.l.some(li=>dk(li,L[li],S[i].u)))s.o0=1});
 delete o.C;if(!osobno){const C={};w.ids.forEach(i=>{if(I.kol.A[i])C[i]=I.kol.A[i]});if(Object.keys(C).length)o.C=C}return o}
/* „M x yL x yA r r 0 0 s x y” → „M..l..a..” z przyrostami w dziesiątych (bez narastania zaokrągleń) – plik o ok. 40 % mniejszy */
function sciezka(d){const t=d.match(/[MLA]|-?[\d.]+/g)||[];let o='',px=0,py=0,i=0,c='';const j=(a,b)=>o&&!/[a-zA-Z]$/.test(o)&&b>=0?' '+b:''+b;
 while(i<t.length){if(/[MLA]/.test(t[i]))c=t[i++];let r=0,s=0;if(c==='A'){r=Math.round(+t[i]*10);s=+t[i+4];i+=5}const x=Math.round(+t[i]*10),y=Math.round(+t[i+1]*10);i+=2;
  if(c==='M')o+='M'+x+' '+y;else if(x!==px||y!==py)o+=c==='A'?'a'+r+' '+r+' 0 0 '+s+' '+(x-px)+' '+(y-py):'l'+(x-px)+(y-py<0?'':' ')+(y-py);px=x;py=y}return o}

/* zestawy miasta: kolej, tramwaje, trolejbusy (gdy są przynajmniej 3 linie) · wszystkie linie dzienne (w największych miastach – linie częste) · linie nocne */
const DUZE=2100;
export function zestawy(I,miasto){const L=I.routes.filter(r=>(r.c||[]).includes(miasto)||miasto==='all'&&(r.c||[]).some(c=>TRI.includes(c))),o=[];
 const nd=new Set();L.forEach(r=>{if(ZEST.dzienne.f(r))(r.sn||[]).forEach(n=>nd.add(n))});
 if(L.filter(ZEST.szyny.f).length>=3&&L.some(r=>ZEST.szyny.f(r)&&!daleka(r)))o.push('szyny');if(L.some(ZEST.dzienne.f))o.push(nd.size>DUZE?'czeste':'dzienne');if(L.some(ZEST.nocne.f))o.push('nocne');return o}

if(isMainThread&&process.argv[1]&&path.resolve(process.argv[1])===fileURLToPath(import.meta.url)){await glowny()}
async function glowny(){const t0=Date.now(),I=js(path.join(DATA,'index.json')),M={};fs.readdirSync(DATA).filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js(path.join(DATA,f)).routes));
 const CW=js(path.join(TU,'reczne/schemat_litery.json')),RD=crypto.createHash('sha1').update(rdzen().kod+zapis+sciezka).digest('hex').slice(0,10);
 const mia=[...new Set(I.routes.flatMap(r=>r.c||[]))].filter(c=>c!=='nm'&&c!=='oth').sort();mia.push('all');const wyb=POZ[1]?new Set(POZ[1].split(',')):null;
 fs.mkdirSync(OUT,{recursive:true});const FO=path.join(OUT,'odcisk.json');let OD={};try{OD=js(FO)}catch(e){}
 if(OPT.przepisz){let n=0;for(const o of Object.values(OD))if(o.r===OPT.przepisz){o.r=RD;n++}fs.writeFileSync(FO,JSON.stringify(OD,null,0).replace(/\},/g,'},\n'));console.log(`odcisk rdzenia ${OPT.przepisz} → ${RD}: ${n} z ${Object.keys(OD).length}`);return}
 const JOB=[],SP={},SO=new Set();let DOP=0;
 for(const c of mia){SP[c]=[];for(const z of zestawy(I,c))for(const o of [0,1]){let w=null;try{w=wejscie(I,M,CW,c,z,!!o,new Set(OD[c+'_'+z+(o?'-o':'')]?.sk||[]))}catch(e){console.log(`schemat ${c} ${z}: ${e&&e.stack||e}`)}if(!w)break;const k=c+'_'+z+(o?'-o':'');
   if(!o)SP[c].push(z);else{if(!wspolne(w.D.lines))break;SO.add(k)}
   /* odcisk: sama sieć (linie, przystanki, przebiegi co ok. 50 m) – drobna różnica położeń nie liczy schematu od nowa */
   const hs=crypto.createHash('sha1').update(JSON.stringify([w.ids,w.D.lines.map(l=>[l.g,l.g0,l.tr,l.num,l.w,l.st.map(q=>q[0]),l.pts.length>1?przeb(l.pts):0]),w.D.units.map(u=>[u.name,Math.round(u.x/50),Math.round(u.y/50),u.w||0]),w.sk])).digest('hex').slice(0,16);
   if(wyb&&!wyb.has(c)&&!wyb.has(c+'_'+z)&&!wyb.has(k))continue;const old=OD[k];if(!OPT.wszystko&&old&&old.h===hs&&old.r===RD&&fs.existsSync(path.join(OUT,k+'.json'))){   /* (układ bez zmian: same znaczki i kolory – zapis tylko, gdy coś się w nich zmieniło) */
    try{const f=path.join(OUT,k+'.json'),t=fs.readFileSync(f,'utf8'),n=JSON.stringify(dodaj(JSON.parse(t),w,I,!!o));if(n!==t){fs.writeFileSync(f,n);DOP++}}catch(e){console.log(`schemat ${k}, znaczki: ${e&&e.stack||e}`)}continue}
   JOB.push({k,w,hs,nowy:!old||!fs.existsSync(path.join(OUT,k+'.json')),n:w.D.units.length})}}
 const spisz=()=>{
  /* spis dla strony: które zestawy ma miasto (tylko istniejące pliki); pliki po usuniętych miastach znikają */
   const spis={};for(const c of mia){const z=SP[c].filter(z=>fs.existsSync(path.join(OUT,c+'_'+z+'.json')));if(z.length)spis[c]=z}
   const wer={};for(const f of fs.readdirSync(OUT)){const k=f.replace(/\.json$/,'');if(k==='odcisk'||k==='spis')continue;const j=k.lastIndexOf('_'),o=k.endsWith('-o');/* (po zestawach miasta, nie po gotowych plikach: układ „-o” policzony przed swoją parą był kasowany – krk_szyny-o, waw_czeste-o) */if(!(SP[k.slice(0,j)]||[]).includes(k.slice(j+1).replace(/-o$/,''))||o&&!SO.has(k)){fs.unlinkSync(path.join(OUT,f));delete OD[k]}else wer[k]=crypto.createHash('sha1').update(fs.readFileSync(path.join(OUT,f))).digest('hex').slice(0,8)}
   fs.writeFileSync(FO,JSON.stringify(Object.fromEntries(Object.entries(OD).sort()),null,0).replace(/\},/g,'},\n'));fs.writeFileSync(path.join(OUT,'spis.json'),JSON.stringify({m:spis,w:wer}));};   /* (po każdym schemacie – przerwane budowanie nie liczy gotowych od nowa) */
 /* najpierw brakujące, potem zmienione; małe przed dużymi */
 JOB.sort((a,b)=>b.nowy-a.nowy||a.n-b.n);const lim=(+OPT.limit||0)*1000,nW=Math.max(1,Math.min(+OPT.watki||3,os.cpus().length));let i=0,zr=0,bl=0;
 await Promise.all(Array.from({length:Math.min(nW,JOB.length)},()=>new Promise(done=>{let W=null,cur=null,tm=0;
  const start=()=>{W=new Worker(fileURLToPath(import.meta.url));W.on('message',m=>{clearTimeout(tm);const J=cur;if(m.err||!m.R){bl++;console.log(`schemat ${J.k}: ${m.err||'pusty'}`)}
     /* odcinki ulic leżące na sobie (więcej niż --powtorz, zwykle 2) albo linia cofająca się po swoim śladzie: jeszcze raz z innego punktu startu (do trzech powtórek), zostaje najlepszy z układów */
     else{m.cz=czubki(zapis(m.R,J.w)).length;m.zl=m.R.info.ovl+3*m.cz;if(J.raz&&J.raz.zl<=m.zl)m=J.raz;if(m.zl>+(OPT.powtorz??2)&&(J.p=(J.p||0)+1)<4){J.raz=m;licz({...J.w.D,seed:J.p});return}
      const o=dodaj(zapis(m.R,J.w),J.w,I,J.k.endsWith('-o')),t=JSON.stringify(o);fs.writeFileSync(path.join(OUT,J.k+'.json'),t);OD[J.k]={h:J.hs,r:RD,...(J.w.sk.length?{sk:J.w.sk}:{})};spisz();zr++;console.log(`schemat ${J.k}: ${o.L.length} przebiegów, ${o.S.length} przystanków, ${Math.round(m.ms/1000)} s, ${Math.round(t.length/1024)} kB, nazwy ${m.R.info.bad.toFixed(1)}${m.R.info.ovl?`, na sobie ${m.R.info.ovl}`:''}${m.cz?`, cofki ${m.cz}`:''}${J.raz?` (powtórki: ${Math.min(3,J.p)})`:''}`);J.raz=null}next()});
    W.on('error',e=>{clearTimeout(tm);bl++;console.log(`schemat ${cur&&cur.k}: ${e}`);start();next()})};
  const next=()=>{if(i>=JOB.length||lim&&Date.now()-t0>lim){if(W)W.terminate();done();return}cur=JOB[i++];licz(OPT.start?{...cur.w.D,seed:+OPT.start}:cur.w.D)};
  const licz=D=>{tm=setTimeout(()=>{bl++;console.log(`schemat ${cur.k}: przerwany po 10 min`);W.removeAllListeners();W.terminate();start();next()},600000);W.postMessage({i:cur.k,D})};
  start();next()})));
 spisz();
 console.log(`schematy: policzone ${zr}, uzupełnione ${DOP}, błędy ${bl}, na następne budowanie ${JOB.length-i}, razem ${Math.round((Date.now()-t0)/1000)} s`)}
/* w zestawie są przynajmniej dwie linie jednego koloru (wspólny pas) */
function wspolne(L){const m=new Map();return L.some(l=>{if(l.color[0]==='l')return false;const g=m.get(l.color);if(g===undefined){m.set(l.color,l.g0);return false}return g!==l.g0})}
function przeb(p){const o=[];let a=null;p.forEach((q,i)=>{if(!a||i===p.length-1||Math.hypot(q[0]-a[0],q[1]-a[1])>150){o.push(Math.round(q[0]/50),Math.round(q[1]/50));a=q}});return o}

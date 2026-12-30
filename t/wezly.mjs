// Węzły przesiadkowe na schematach (30.12.2026): stacja i przystanki obok niej jako jedno miejsce („Brętowo PKM” = Brętowo PKM + Gdańsk Brętowo), w pliku pole `w` – po jednym słupku każdego przystanku.
// Sprawdza gotowe pliki: każdy słupek węzła istnieje, żaden przystanek nie jest narysowany drugi raz obok swojego węzła, przystanki węzła leżą blisko siebie i nie staje na nich ta sama linia; wypisuje węzły do przejrzenia.
//   node t/wezly.mjs [katalog=data/schemat] [miasto_zestaw,…]     V=1 – lista węzłów, DANE=katalog z index.json
import fs from 'node:fs';
const R=new URL('..',import.meta.url).pathname,js=f=>JSON.parse(fs.readFileSync(f,'utf8')),K=process.argv[2]||R+'data/schemat',DN=process.env.DANE||R+'data',I=js(DN+'/index.json'),V=+process.env.V||0;
const F=(process.argv[3]?process.argv[3].split(','):fs.readdirSync(K).filter(f=>/_.*\.json$/.test(f)).map(f=>f.slice(0,-5))).sort(),m=(a,b)=>Math.hypot((a[2]-b[2])*111000,(a[3]-b[3])*111000*Math.cos(a[2]*Math.PI/180));
/* węzły, które muszą być (zgłoszone przez użytkownika i podobne) */
const MUSI={gda_szyny:['Brętowo PKM','Śródmieście SKM','Dworzec Główny'],gda_dzienne:['Brętowo PKM','Śródmieście SKM','Dworzec Główny'],gdy_szyny:['Karwiny PKM'],sop_szyny:['Sopot PKP']};
let zle=0,ile=0;const Z=new Map(),blad=(...a)=>{zle++;if(zle<40)console.log('  źle:',...a)};
for(const f of F){const D=js(K+'/'+f+'.json'),c=f.split('_')[0],N=new Map();D.S.forEach(s=>s.n.split(' / ').forEach(n=>(N.get(n)||N.set(n,[]).get(n)).push(s)));
 for(const s of D.S){if(!s.w)continue;ile++;const P=s.w.map(i=>I.stops[i]);if(P.some(p=>!p)){blad(f,s.n,'nieznany słupek',s.w);continue}if(s.w.length<2)blad(f,s.n,'węzeł z jednego przystanku');
  const n=s.t[5].join(' ');if(!s.n.split(' / ')[0].length||s.n.split(' / ').length<2&&new Set(P.map(p=>p[0])).size>1)blad(f,s.n,'nazwa bez przystanków');
  P.forEach((p,i)=>P.forEach((q,j)=>{if(j>i&&m(p,q)>900)blad(f,s.n,Math.round(m(p,q))+' m między '+p[0]+' i '+q[0])}));
  /* ten sam przystanek osobno w pobliżu */P.forEach(p=>(N.get(p[0])||[]).forEach(q=>{if(q===s||q.l.some(l=>s.l.some(z=>D.L[z][0]===D.L[l][0])))return;/* (ta sama linia staje w obu miejscach po kolei: Metro Wawrzyszew 184, Rødtvet T 25 – dwa miejsca są prawdziwe) */const o=I.stops[(q.w||[q.id])[0]];if(o&&m(o,p)<400)blad(f,p[0],'narysowany także osobno, poza węzłem',s.n)}));
  const k=c+' '+s.n.split(' / ')[0];if(!Z.has(k))Z.set(k,[n,...new Set(P.map(p=>p[0]))])}
 (MUSI[f.replace(/-o$/,'')]||[]).forEach(n=>{if(!D.S.some(s=>s.w&&s.n.split(' / ')[0]===n))blad(f,'brak węzła',n)})}
if(V)[...Z].sort((a,b)=>a[0]<b[0]?-1:1).forEach(([k,a])=>console.log('  ',k.split(' ')[0],a[0],'=',a.slice(1).join(' + ')));
console.log(`plików ${F.length}, znaków węzłów ${ile}, różnych węzłów ${Z.size}, niezaliczone: ${zle}`);

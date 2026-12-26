// Wystające przystanki („zęby grzebienia”) na schematach mapy: linia zjeżdża do przystanku i wraca tą samą drogą. Zostać mogą tylko:
//  konc – koniec ślepej ulicy albo kraniec innych linii;  dwa – linia staje na rozwidleniu w obie strony (A – B – A) albo linie ruszają stamtąd w różne strony (przystanku nie da się postawić przy żadnej wspólnej drodze);  dalej – zjazd dłuższy niż 450 m;  a „do poprawy” ma być 0
// node t/zjazdy.mjs [miasto,…] [V=1 – wypisz wszystkie]   (3 procesy, ok. 40 s dla wszystkich miast)
import fs from 'node:fs';import {fork} from 'node:child_process';import {fileURLToPath} from 'node:url';import {rdzen,wejscie,zestawy} from '../schematy.mjs';
const H=fileURLToPath(new URL('..',import.meta.url)),js=f=>JSON.parse(fs.readFileSync(H+f,'utf8')),N=3;
if(!process.send){const mi=process.argv[2]||'';const R=(await Promise.all(Array.from({length:N},(_,i)=>new Promise((ok,no)=>{const c=fork(fileURLToPath(import.meta.url),[mi,i]);let o=null;c.on('message',m=>o=m);c.on('exit',k=>o?ok(o):no(new Error('proces '+i+' kod '+k)))})))).flat();
 const S={};R.forEach(x=>{const s=S[x.k]=S[x.k]||{};s[x.t]=(s[x.t]||0)+1});Object.keys(S).sort().forEach(k=>console.log(k.padEnd(14),JSON.stringify(S[k])));
 R.filter(x=>x.t==='do poprawy'||process.env.V).sort((a,b)=>a.len-b.len).forEach(x=>console.log(x.t,x.k,x.st,x.len+' m, rozwidlenie:',x.roz||'–',x.l.slice(0,6).join(',')));console.log('do poprawy:',R.filter(x=>x.t==='do poprawy').length);process.exit()}
const [,,mi,part]=process.argv,I=js('data/index.json'),M={},CW=js('reczne/schemat_litery.json');fs.readdirSync(H+'data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js('data/'+f).routes));
const kod=rdzen().kod;if(kod.split('prog(.22);').length!==2)throw new Error('schCore: brak miejsca „prog(.22)”');const core=new Function(kod.replace('prog(.22);',"prog(.22);ZB({LW,V,STN,Ed});throw 'stop';")+';return schCore')();
const J=[],O=[];for(const c of mi?mi.split(','):[...new Set(I.routes.flatMap(r=>r.c||[]))].filter(c=>c!=='nm'&&c!=='oth').sort())for(const z of zestawy(I,c))J.push([c,z]);
J.forEach(([c,z],n)=>{if(n%N!==+part)return;const w=wejscie(I,M,CW,c,z);if(!w)return;
 globalThis.ZB=({LW,V,STN,Ed})=>{const T=new Map();
  LW.forEach((W,li)=>{if(!W)return;for(let i=1;i<W.n.length-1;i++)if(W.e[i-1]===W.e[i]&&W.n[i-1]!==W.n[i]){const k=W.e[i]+'_'+W.n[i];let t=T.get(k);if(!t)T.set(k,t={b:W.n[i],j:W.n[i-1],e:W.e[i],L:new Set(),ok:''});t.L.add(w.ids[li]);
   {const c=[];if(!W.s[i-1]&&i>1)c.push(W.e[i-2]);if(!W.s[i+1]&&i+2<W.n.length)c.push(W.e[i+1]);t.T=t.T?t.T.filter(k=>c.includes(k)):c;if(!t.T.length)t.ok=t.ok||'dwa'}if(i>1&&W.e[i-2]===W.e[i+1])t.ok='konc'}});
  T.forEach(t=>{const E=Ed.get(t.e),q=v=>V.get(v).s>=0?STN[V.get(v).s].name:null;if([...Ed.values()].some(e=>e.id!==t.e&&(e.a===t.b||e.b===t.b))||LW.some(W=>W&&(W.n[0]===t.b||W.n[W.n.length-1]===t.b)))t.ok='konc';
   if(!t.ok&&E.len>450)t.ok='dalej';O.push({k:c+'_'+z,st:q(t.b),roz:q(t.j),len:Math.round(E.len),l:[...t.L],t:t.ok||'do poprawy'})})};
 try{core(w.D,()=>{})}catch(e){if(e!=='stop')throw e}});
process.send(O);process.disconnect();

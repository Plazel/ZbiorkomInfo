// Rozkład z planem każdej daty („dt”): dla wszystkich linii miast A – każda data okna pokazana dokładnie raz, kolumna = plan tej daty z danych, w pełnym
// tygodniu są soboty i niedziele, jeżeli linia wtedy jeździ; wypis dni szczególnych, zmian i ramek. A=gda,ham P=8790 (kopia z t/kopia.py) NODE_PATH=$(npm root -g)
const {chromium}=require('playwright');const E=process.env,A=(E.A||'gda').split(','),T=E.T||'2026-12-24T14:20',P=E.P||8765;
(async()=>{const b=await chromium.launch();await Promise.all(A.map(async c=>{const p=await (await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.setFixedTime(new Date(T+':00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}`,{waitUntil:'domcontentloaded'});
try{await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes&&IDX.routes.filter(inCity).length,null,{timeout:40000})}catch(e){console.log(c,'BRAK LINII');return}
const o=await p.evaluate(async()=>{const R=IDX.routes.filter(inCity),bad=[],X={},U={},Q={},E={},NW={},old=[],mx={n:0};let n=0;const inc=(o,k,l)=>{(o[k]=o[k]||[]).push(l)};
 for(const r of R){try{const L=await loadRoute(r.id);if(!L.dirs.every(d=>d._d)){old.push(r.n);continue}for(const D of [L.dirs,...(L.dirs.length>1?L.dirs.map(d=>[d]):[])]){const P=wkSpan(D);   /* (kolumny liczone osobno dla każdego kierunku) */
  for(let i=0;i<P.L.length;i++){WEEK=i;const G=wkCols(D),seen=[];n++;if(G.some(g=>g.nw)){inc(NW,G.map(g=>g.k).join('+'),r.n);if(D.some(d=>d.dt.some((v,q)=>v>=0&&(d.plans[v]||[]).length&&plainDay(dAdd(L.d0,q))!=='w'&&dAdd(L.d0,q)>=P.a)))bad.push('nw '+r.n);continue}if(G.length>mx.n){mx.n=G.length;mx.l=r.n+' '+G.map(g=>g.k)}
   G.forEach(g=>{if(g.t==='x')inc(X,g.dates.join('+'),r.n);if(g.t==='p')inc(Q,g.k,r.n);if(g.until)inc(U,g.until,r.n);if(g.est){inc(E,g.est,r.n);if(i&&r.op!=='MPK Nowy Sącz')bad.push('przewidywany '+r.n+' '+g.k)}
    g.dates.forEach(ds=>{seen.push(ds);const q=Math.round((dOf(ds)-dOf(L.d0))/864e5);D.forEach(d=>{const w=d.dt[q]<0?[]:d.plans[d.dt[q]];if(planId(tripsOf(d,g.k))!==planId(w)||planId(planOf(d,dayKeyOf(ds,L)))!==planId(w)||planId(planOf(d,'@'+ds+'|w0'))!==planId(w))bad.push(r.n+' '+g.k+' '+ds)})})});
   for(let x=P.L[i]<P.a?P.a:P.L[i];x<=P.b&&x<=dAdd(P.L[i],6);x=dAdd(x,1))if(seen.filter(y=>y===x).length!==1)bad.push('data '+r.n+' '+x)}
  if(dOf(P.b).getDay()!==0)bad.push('koniec nie w niedzielę '+r.n+' '+P.b)}}catch(e){bad.push(r.n+' '+e.message)}}
 WEEK=0;const s=o=>Object.fromEntries(Object.entries(o).sort().map(([k,v])=>[k,v.length+': '+[...new Set(v)].slice(0,7)]));return {linie:R.length,stare:old.length,tyg:n,bad:bad.length,b5:bad.slice(0,5),szczeg:s(X),piatki:s(Q),zmiany:s(U),przewid:s(E),robocze:s(NW),mx}});
console.log(c,JSON.stringify(o),er.length?er.slice(0,3):'')}));await b.close()})();

// Rozkład tydzień po tygodniu (wkCols): dla wszystkich linii miast z A – każda data tygodnia w dokładnie jednej kolumnie, kursy kolumny = kursy
// tej daty (dayKeyOf), brak „Dni roboczych” w tygodniu bez zwykłego dnia. A=gda,krk T=2026-12-24T14:20 NODE_PATH=$(npm root -g)
const {chromium}=require('playwright');const E=process.env,A=(E.A||'gda').split(','),T=E.T||'2026-12-24T14:20',P=E.P||8765;
(async()=>{const b=await chromium.launch();await Promise.all(A.map(async c=>{const p=await (await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.setFixedTime(new Date(T+':00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}`,{waitUntil:'domcontentloaded'});await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes&&IDX.routes.filter(inCity).length,null,{timeout:40000});
const o=await p.evaluate(async()=>{const R=IDX.routes.filter(inCity),bad=[],unt=[],mx={n:0};let n=0,t0=performance.now();
 for(const r of R){try{const L=await loadRoute(r.id),P=wkSpan(L.dirs);if(!P)continue;
  for(let i=0;i<P.L.length;i++){WEEK=i;const G=wkCols(L.dirs),seen=[];n++;if(G.length>mx.n){mx.n=G.length;mx.l=r.n+' '+G.map(g=>g.k)}
   G.forEach(g=>{if(g.until)unt.push(r.n+':'+g.dates+'→'+g.until);g.dates.forEach(ds=>{seen.push(ds);L.dirs.forEach(d=>{const x=planId(planOf(d,dayKeyOf(ds,L))),y=planId(tripsOf(d,g.k));if(x!==y&&g.t!=='p')bad.push(r.n+' '+g.k+' '+ds)})})});
   if(new Set(seen).size!==seen.length)bad.push('dwa razy '+r.n);for(let x=P.L[i]<P.a?P.a:P.L[i];x<=P.b&&x<=dAdd(P.L[i],6);x=dAdd(x,1))if(!seen.includes(x))bad.push('brak '+r.n+' '+x)}}catch(e){bad.push(r.n+' '+e.message)}}
 return {linie:R.length,tyg:n,ms:Math.round(performance.now()-t0),bad:bad.length,b5:bad.slice(0,5),unt:unt.length,u6:unt.slice(0,6),mx}});
console.log(c,JSON.stringify(o),er.length?er.slice(0,3):'')}));await b.close()})();

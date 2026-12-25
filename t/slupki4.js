// Dni szczególne na całej trasie: każdy przystanek danego kierunku ma na ekranie te same kolumny dni szczególnych (A=miasto, CZ=k/n – część linii, W=tydzień, P=port).
// „rozne” – kierunki, w których żółte kolumny różnią się między przystankami (musi być puste)
const {chromium}=require('playwright');const E=process.env;(async()=>{const b=await chromium.launch();const A=E.A||'gda',[k,n]=(E.CZ||'0/1').split('/').map(Number);
const p=await(await b.newContext({viewport:{width:1300,height:950},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.setFixedTime(new Date((E.T||'2026-12-25T14:20')+':00+01:00'));await p.goto(`http://localhost:${E.P||8765}/?miasto=${A}#`);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes&&IDX.routes.filter(inCity).length);
const o=await p.evaluate(async([k,n,W])=>{const o={linie:0,przyst:0,zolte:0,rozne:[]};const R=IDX.routes.filter(inCity).filter((r,i)=>i%n===k),t0=performance.now();for(const r of R){if(performance.now()-t0>85e3){o.przerwane=r.n;break}const L=await loadRoute(r.id);o.linie++;
 for(let di=0;di<L.dirs.length;di++){const d=L.dirs[di],S=new Map(),m=d.stops.length,ix=[...new Set([0,1,Math.floor(m/4),Math.floor(m/2),Math.floor(3*m/4),m-3])].filter(i=>i>=0&&i<m-1);
  for(const si of ix){WEEK=W;await renderStop(r.id,di,si);const c=[...document.querySelectorAll('#grid .col')];if(!c.length)continue;o.przyst++;S.set(c.filter(x=>x.classList.contains('xcol')).map(x=>x.dataset.day).join(),si)}
  if([...S.keys()].some(x=>x))o.zolte++;if(S.size>1)o.rozne.push([r.n,di,[...S]])}}return o},[k,n,+(E.W||0)]);
o.rozneN=o.rozne.length;o.rozne=o.rozne.slice(0,6);console.log(A,E.CZ||'',JSON.stringify(o),er.slice(0,2));await b.close()})()

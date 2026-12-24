// Dni szczególne na całej trasie: na każdym przystanku każdej linii te same kolumny dni szczególnych (CZ=k/n – część linii, A=miasto) i czas porównania; z C=1 zrzuty: arkusz wydruku i uwaga po kliknięciu
const {chromium}=require('playwright');const E=process.env;(async()=>{const b=await chromium.launch();const A=E.A||'gda';
const p=await(await b.newContext({viewport:{width:1300,height:950},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.setFixedTime(new Date('2026-12-24T10:00:00+01:00'));await p.goto(`http://localhost:8765/?miasto=${A}#`+(E.C?'t3-0-8':''),{waitUntil:'domcontentloaded'});await p.waitForFunction(()=>IDX&&document.querySelector('#app').children.length>0&&!document.querySelector('#app>.loading'),null,{timeout:40000});await p.waitForTimeout(1500);
if(E.C){await p.click('[data-note=tw1]');await p.waitForTimeout(200);await p.screenshot({path:'/tmp/t/s4_uwaga.png'});
 await p.evaluate(async()=>{const r=IDX.routes.find(x=>x.id==='3'),L=await loadRoute('3');const h=buildSheet(lineSheet(r,L,0,8,true));document.body.replaceChildren(h);h.style.cssText='display:block!important;position:static;visibility:visible;left:0;top:0;height:auto;opacity:1'});await p.waitForTimeout(400);
 await p.locator('.ps').first().screenshot({path:'/tmp/t/s4_druk.png'});console.log('błędy',er);return b.close()}
const [k,n]=(E.CZ||'0/1').split('/').map(Number);
console.log(A,await p.evaluate(async([k,n])=>{const o={linie:0,z_dniami:0,rozne:[],max:0,ml:''};const R=IDX.routes.filter((r,i)=>i%n===k&&(city==='all'||(r.c||[city]).includes(city)));
 for(const r of R){let L;try{L=perMain(await loadRoute(r.id))}catch(e){continue}o.linie++;PER_LS=[L];XD_CUR=xdOf([L]);XD_FRI=xFri([L]);let any=0;
  L.dirs.forEach((d,di)=>{const s=new Set();d.stops.forEach((x,si)=>{if(si%4&&si<d.stops.length-1)return;const D=DK(L.dirs),q={};D.forEach(y=>q[y]=depsTw(d,si,y));const t=performance.now();dropSameX(D,q,a=>a.map(x=>x.t).join(),[L]);const ms=performance.now()-t;if(ms>o.max){o.max=ms;o.ml=r.n}s.add(D.filter(isXD).map(y=>xLbl(y,q)).join('|'))});if(s.size>1)o.rozne.push(r.n);if([...s][0])any=1});o.z_dniami+=any}
 o.max=Math.round(o.max);return JSON.stringify(o)},[k,n]),'błędy',er);await b.close()})()

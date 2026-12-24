// Widok tygodniowy: przejście do najbliższego kursu, łączenie linii, wydruk (arkusz), brygady, tłumaczenia, test dymny
const {chromium}=require('playwright');
(async()=>{const b=await chromium.launch();
const run=async(name,h,f,o={})=>{const W=o.W||1440,x=await b.newContext({viewport:{width:W,height:900},timezoneId:'Europe/Warsaw',serviceWorkers:'block'});const p=await x.newPage(),er=[];p.on('pageerror',e=>er.push(e.message));
await p.addInitScript(l=>l&&localStorage.setItem('ztm.lang',JSON.stringify(l)),o.lang);await p.clock.setFixedTime(new Date('2026-12-24T14:20:00+01:00'));
try{await p.goto(`http://localhost:8765/?miasto=${o.c||'gda'}#${h}`,{waitUntil:'domcontentloaded'});await p.waitForTimeout(5000);const r=f?await f(p):'';await p.screenshot({path:`/tmp/t/r_${name}.png`});console.log(name,JSON.stringify(r),er.length?'BLEDY '+er:'ok')}catch(e){console.log(name,'WYJATEK',e.message.slice(0,300),er)}};
const cols=p=>p.evaluate(()=>[(document.querySelector('.wkRng')||{}).textContent,...[...document.querySelectorAll('#grid .col>h3,.untl:not(.no)')].map(h=>h.innerText.replace(/\s+/g,' '))]);
const sheet=i=>p=>p.evaluate(async i=>{WEEK=i;const r=IDX.routes.find(r=>r.id==='168'||r.n==='168'),L=await loadRoute(r.id);const S=lineSheet(r,L,0,0,true);S.fmt='a4';const h=buildSheet(S);h.id='tst';h.style.cssText+=';position:fixed;inset:0;z-index:99999;background:#fff;display:block;overflow:auto';document.body.append(h);
 return {ps:[...h.querySelectorAll('.psch,.psxn')].map(q=>q.textContent.trim()),od:(h.textContent.match(/ważny od[^A-Z]{0,30}/i)||[''])[0]}},i);
await Promise.all([
run('norun','t4-0-0',async p=>{await p.click('.noRunGo');await p.waitForTimeout(1500);return cols(p)}),
run('combo',process.env.CB||'c3+8',async p=>{const a=await p.evaluate(()=>location.hash);return [a,await cols(p)]}),
run('ark0','t168-0-0',sheet(0)),run('ark2','t168-0-0',sheet(2)),
run('bryg','l168-b',async p=>p.evaluate(()=>[(document.querySelector('.wkRng')||{}).textContent,[...document.querySelectorAll('#bgDate option')].map(o=>o.textContent)])),
run('trasa','l168',null),run('s42','tbeS42-0-0',p=>p.evaluate(()=>(document.querySelector('.noRun')||{}).innerText),{c:'ber'}),run('n4','t4-0-0',p=>p.evaluate(()=>(document.querySelector('.noRun')||{}).innerText)),run('n4de','t4-0-0',p=>p.evaluate(()=>(document.querySelector('.noRun')||{}).innerText),{lang:'de'}),run('w168','t168-0-0',async p=>{for(let i=0;i<2;i++){await p.click('.wkAr:last-child');await p.waitForTimeout(900)}return cols(p)}),
...['en','sk','cs','nl','no'].map(l=>run('j'+l,'t168-0-0',async p=>{for(let i=0;i<2;i++){await p.locator('.wkAr').last().click();await p.waitForTimeout(900)}return cols(p)},{lang:l})),
run('zbior','t168-0-0',async p=>p.evaluate(async()=>{const L=await loadRoute('168').catch(()=>null)||await loadRoute(IDX.routes.find(r=>r.n==='168').id);return [batchStops(L,0).length,L.dirs[0].stops.length,WEEK]})),
]);
await Promise.all([run('s_home','',null),run('s_mapa','mapa',null),run('s_odj','odjazdy',null),run('s_pol','polaczenia',null),run('s_przyst','sBrama Wyżynna',null),run('s_tel','t3-0-0',null,{W:390}),run('waw','',async p=>p.evaluate(()=>IDX.routes.length),{c:'waw'})]);
await b.close()})();

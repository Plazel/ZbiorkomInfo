// MPK Nowy Sącz – zapowiedziane zmiany (reczne/ns_zmiany.json) na ekranie: linie zlikwidowane bez kursów od podanego dnia, zmienione z ramką „Rozkład przewidywany”.
// Kopia strony z danymi z t/budowa.py: P=8791 T=2026-12-25T14:20 NODE_PATH=$(npm root -g) node t/nszm.js   → zrzuty /tmp/t/nszm_*.png
const {chromium}=require('playwright');const E=process.env,P=E.P||8791,T=E.T||'2026-12-25T14:20';
(async()=>{const b=await chromium.launch();await Promise.all(['19','33','39','49','24','34','42','46','1'].flatMap(n=>n==='34'||n==='19'?[[n,1440],[n,390]]:[[n,1440]]).map(async([n,W])=>{
 const p=await (await b.newContext({viewport:{width:W,height:900},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage(),er=[];p.on('pageerror',e=>er.push(e.message));await p.clock.install({time:new Date(T+':00+01:00')});
 await p.goto(`http://localhost:${P}/?miasto=ns`,{waitUntil:'domcontentloaded'});await p.waitForTimeout(3500);
 const id=await p.evaluate(n=>{const r=IDX.routes.find(r=>r.n===n&&r.op==='MPK Nowy Sącz');if(r)location.hash='#t'+r.id+'-0-0';return r&&r.id},n);if(!id){console.log(n,'– nie ma linii',er);return}
 await p.waitForTimeout(1500);const o=[];
 for(let i=0;i<3;i++){o.push(await p.evaluate(()=>[(document.querySelector('.wkRng')||{}).textContent,(document.querySelector('.noRun')||{}).innerText,...[...document.querySelectorAll('#grid .col')].map(c=>c.querySelector('h3').innerText.replace(/\s+/g,' ')+' '+((c.querySelector('.untl:not(.no)')||{}).innerText||'')+': '+c.querySelectorAll('.mins>*').length)].filter(Boolean)));
  await p.screenshot({path:`/tmp/t/nszm_${n}_${W}_${i}.png`});const a=p.locator('.wkAr').last();if(!await a.count()||await a.isDisabled())break;await a.click();await p.waitForTimeout(600)}
 console.log(n,W,er.length?er:'ok',JSON.stringify(o))}));await b.close()})();

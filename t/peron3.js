// Lista przystanków linii z wariantem z innego peronu krańca (Gdańsk 3, Nowy Port – Brzeźno Dom Zdrojowy). P=port W=szer. H=adres TAG=
const {chromium}=require('playwright');const E=process.env;(async()=>{const b=await chromium.launch();const w=+(E.W||390);
const c=await b.newContext({viewport:{width:w,height:1500},timezoneId:'Europe/Warsaw',serviceWorkers:'block'});const p=await c.newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.install({time:new Date('2026-12-24T10:00:00+01:00')});await p.goto(`http://localhost:${E.P||8765}/?miasto=gda#${E.H||'l3'}`,{waitUntil:'domcontentloaded',timeout:40000});
for(let i=0;i<20;i++){await p.clock.runFor(500);await p.waitForTimeout(400);if(await p.evaluate(()=>document.querySelectorAll('.slist li,#sl tr').length))break}
await p.clock.runFor(1500);await p.waitForTimeout(500);
const r=await p.evaluate(()=>[...document.querySelectorAll('.slist,#sl')].map(u=>[...u.querySelectorAll('li,tr')].map(l=>(l.classList.contains('var')?'~':'')+(l.querySelector('.nm,.n')||l).textContent.trim()+' '+((l.querySelector('.num,.p')||{}).textContent||'').trim()).join(' · ')));
console.log(E.H,w,r.join('\n'));console.log('kolumny',await p.evaluate(()=>[...document.querySelectorAll('#grid .col')].slice(0,3).map(c=>c.innerText.replace(/\s+/g,' ').slice(0,160))));console.log('błędy',er);await p.screenshot({path:`/tmp/t/pe_${E.TAG||'a'}.png`});await b.close()})()

// Widok tygodniowy na ekranie. L=adres1,adres2 (np. t3-0-0) W=szer. H=wys. DK=1 ciemny LG=język N=ile razy „następny tydzień” OUT=przedrostek C=miasto
const {chromium}=require('playwright');const E=process.env,W=+(E.W||1440),N=+(E.N||1);
(async()=>{const b=await chromium.launch();await Promise.all((E.L||'t3-0-0').split(',').map(async h=>{const x=await b.newContext({viewport:{width:W,height:+(E.H||900)},timezoneId:'Europe/Warsaw',serviceWorkers:'block',hasTouch:W<700,isMobile:W<700,colorScheme:E.DK?'dark':'light'});
const p=await x.newPage(),er=[];p.on('pageerror',e=>er.push(e.message));p.on('console',m=>m.type()==='error'&&!/ERR_|Failed to load|CORS/.test(m.text())&&er.push(m.text()));
await p.addInitScript(([d,l])=>{localStorage.setItem('ztm.theme',JSON.stringify(d?'dark':'light'));if(l)localStorage.setItem('ztm.lang',JSON.stringify(l))},[E.DK,E.LG]);
await p.clock.setFixedTime(new Date((E.T||'2026-12-24T14:20')+':00+01:00'));await p.goto(`http://localhost:8765/?miasto=${E.C||'gda'}#${h}`,{waitUntil:'domcontentloaded'});
const st=()=>p.evaluate(()=>({tydz:(document.querySelector('.wkRng')||{}).textContent,kol:[...document.querySelectorAll('#grid .col>h3')].map(h=>h.innerText.replace(/\s+/g,' ')||h.textContent),ramki:[...document.querySelectorAll('.untl:not(.no)')].map(q=>q.textContent),zakl:[...document.querySelectorAll('.colTabs button')].map(q=>q.innerText.replace(/\n/g,' ')),puste:[...document.querySelectorAll('#grid .empty')].map(q=>q.innerText),poz:document.documentElement.scrollWidth-innerWidth}));
for(let i=0;i<=N;i++){await p.waitForSelector('#grid .cols, .noRun, #grid .empty',{timeout:40000});await p.waitForTimeout(900);console.log(h,i,JSON.stringify(await st()));await p.screenshot({path:`/tmp/t/${E.OUT||'w'}_${h.replace(/\W/g,'_')}_${i}.png`});
 if(i<N){const n=p.locator('.wkAr').last();if(await n.count()===0||await n.isDisabled()){console.log('koniec tygodni');break}await n.click()}}
if(er.length)console.log(h,'BLEDY',er)}));await b.close()})();

// Kraniec 01 / 02 (Gdańsk 3): kliknięcie wiersza, zaznaczony kurs ze słupka 02, arkusz wydruku, tłumaczenie. LG=język
const {chromium}=require('playwright');const E=process.env;(async()=>{const b=await chromium.launch();
const p=await(await b.newContext({viewport:{width:1440,height:1000},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.setFixedTime(new Date('2026-12-24T10:00:00+01:00'));if(E.LG)await p.addInitScript(l=>localStorage.setItem('ztm.lang',JSON.stringify(l)),E.LG);
await p.goto('http://localhost:8765/?miasto=gda#l3',{waitUntil:'domcontentloaded'});await p.waitForSelector('.slist li',{timeout:40000});await p.waitForTimeout(800);
for(const [u,n] of [[0,'start'],[1,'koniec']]){await p.evaluate(()=>location.hash='#l3');await p.waitForSelector('.slist li');await p.waitForTimeout(400);
 await p.evaluate(u=>{const l=[...document.querySelectorAll('.slist')[u].querySelectorAll('li')].find(x=>/Brzeźno Dom/.test(x.textContent));l.querySelector('button').click()},u);await p.waitForSelector('#sl tr');await p.waitForTimeout(900);
 console.log(n,await p.evaluate(()=>{const o={h:location.hash,od:document.querySelector('.fromto2').innerText.replace(/\s+/g,' '),uw:[...document.querySelectorAll('.notes p')].map(x=>x.innerText)};
  o.min=[...document.querySelectorAll('#sl tr')].filter(t=>t.querySelector('.m').textContent).map(t=>t.querySelector('.m').textContent+' '+t.querySelector('.n').textContent).slice(0,4);
  const [,id,di,si]=/^#t(\w+)-(\d+)-(\d+)/.exec(location.hash);const r=IDX.routes.find(x=>x.id===id);const L=PER_LS[0],z=lineSheet(r,L,+di,+si,true),q=endTw(L.dirs[di]).tw.get(+si)[0],z1=lineSheet(r,L,+di,q);
  o.druk={head:z.head,num:z.num,notes:z.notes,lista:z.list.slice(0,3).map(x=>x.m+' '+x.n+' '+x.p),n:Object.values(z.cols).map(c=>c.length)};o.zbiorczo={num:z1.num,notes:z1.notes,n:Object.values(z1.cols).map(c=>c.length)};
  const sp=[...document.querySelectorAll('.mins span[data-tr]')].find(x=>x.dataset.k==='a');if(sp){sp.click();o.kurs=[...document.querySelectorAll('#sl tr')].map(t=>(t.classList.contains('cur')?'*':'')+t.innerText.replace(/\s+/g,' ')).slice(0,9)}return o}));
 await p.screenshot({path:`/tmp/t/s3_${E.LG||'pl'}_${n}.png`})}
console.log('błędy',er);await b.close()})()

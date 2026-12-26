// Praga (linie podmiejskie, pociągi, dwie linie S2) i Łódź (R11…): lista linii, rozkłady, mapa miasta (zasięg), wyszukiwarka, przystanek poza miastem, telefon. Kopia strony z t/budowa.py:
// P=8794 NODE_PATH=$(npm root -g) node t/podmiejskie.js → /tmp/t/pdm_*.png
const {chromium}=require('playwright');const P=process.env.P||8794,T=process.env.T||'2026-12-28T14:20';
(async()=>{const b=await chromium.launch();const go=async(name,c,h,W,f)=>{const p=await (await b.newContext({viewport:{width:W,height:900},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage(),er=[];p.on('pageerror',e=>er.push(e.message));
 try{await p.clock.setFixedTime(new Date(T+':00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}${h}`,{waitUntil:'domcontentloaded'});await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes&&!document.documentElement.classList.contains('booting'),null,{timeout:40000});
 await p.waitForTimeout(2500);const r=f?await f(p):'';await p.screenshot({path:`/tmp/t/pdm_${name}.png`});console.log(name,er.length?er:'ok',JSON.stringify(r).slice(0,1100))}catch(e){console.log(name,'BŁĄD',er,String(e).slice(0,300))}await p.close()};
const secs=p=>p.evaluate(()=>{const h=[...document.querySelectorAll('#board .section')],s=h.find(x=>/regionalne|zastępcze/.test(x.innerText));if(s)s.scrollIntoView();return h.map(x=>x.querySelector('h2').innerText+' '+x.querySelectorAll('.chips>*').length+' ucięte '+[...x.querySelectorAll('.chips>*')].filter(c=>c.scrollWidth>c.clientWidth+1).map(c=>c.innerText))});
const info=p=>p.evaluate(()=>[document.querySelector('.fromto2')?.innerText.replace(/\s+/g,' '),[...document.querySelectorAll('#grid .col')].map(c=>c.querySelector('h3').innerText+': '+c.querySelectorAll('.mins>*').length),[...document.querySelectorAll('.notes li')].map(x=>x.innerText).slice(0,4)]);
await Promise.all([go('lista','prg','',1440,secs),go('listat','prg','',390,secs),go('ldz','ldz','',1440,secs),go('ldzR11','ldz','#tldR11-0-0',1440,info)]);
await Promise.all([go('317','prg','#tpg317-0-0',1440,info),go('R17','prg','#tpgR17-0-0',390,info),
 go('S2','prg','',1440,p=>p.evaluate(()=>IDX.routes.filter(r=>['S2','S9','S10'].includes(r.n)&&r.c.includes('prg')).map(r=>[r.id,r.d||r.ends||r.h]))),
 go('szukaj','prg','',1440,p=>p.evaluate(()=>{const X=Object.values(IDX.stops).filter(S=>S[4]==='prgx').map(S=>S[0]),n=X[5];return [X.length,n,typeof gsItemsAll==='function'?gsItemsAll(n).slice(0,3).map(i=>[i.k,i.n||i.t]):'-',city]}))]);
const mapa=lin=>async p=>{await p.waitForFunction(()=>MAP.data&&MAP.vb,null,{timeout:60000});if(lin)await p.evaluate(l=>{MAP.hl=new Set([l]);applyHL()},lin);await p.waitForTimeout(3000);return p.evaluate(()=>['widok',MAP.vb,'obszar',MAP.base])};
await go('mapa','prg','#mapa',1440,mapa());await go('mapa317','prg','#mapa',1440,mapa('pg317'));
await b.close()})();

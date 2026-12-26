/* Linia tylko w dni robocze otwarta w weekend: komunikat „Linia nie kursuje…” i pod nim kolumna „Dni robocze”; linia zawieszona – komunikat zostaje; linia weekendowa i dzień roboczy bez zmian. P=port */
const {chromium}=require('playwright');const P=process.env.P||8765;(async()=>{const b=await chromium.launch();let bad=0;const chk=(n,o,v)=>{if(!o)bad++;console.log(o?'ok ':'ZLE',n,JSON.stringify(v))};
const pg=async(c,t,w=1300)=>{const p=await(await b.newContext({viewport:{width:w,height:w<500?844:900},hasTouch:w<500,isMobile:w<500,timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();p.er=[];p.on('pageerror',e=>p.er.push(e.message));p.setDefaultTimeout(60000);await p.clock.setFixedTime(new Date(t+':00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}`);await p.waitForTimeout(3500);return p};
const st=p=>p.evaluate(()=>({tyg:document.querySelector('.wkRng')?.textContent||'',kol:[...document.querySelectorAll('#grid .col h3')].map(x=>x.innerText.replace(/\s+/g,' ')),n:document.querySelectorAll('#grid .mins span[data-tr]').length,nx:document.querySelectorAll('#grid .nx').length,kom:document.querySelector('.noRun')?.innerText||''}));
const id=(p,n)=>p.evaluate(n=>IDX.routes.find(r=>r.n===n&&inCity(r)).id,n);const go=async(p,h)=>{await p.evaluate(h=>{location.hash=h},h);await p.waitForTimeout(1000);return st(p)};
for(const w of [1300,390]){const p=await pg('gda','2026-12-26T14:50',w),i=await id(p,'11');let s=await go(p,`#t${i}-1-0`);
 chk(w+' linia 11 w sobotę',s.kol.join()==='Dni robocze'&&s.n>20&&!s.nx&&/26\.12 – 27\.12\.2026\..*28\.12\.2026/.test(s.kom)&&s.tyg==='21.12 – 27.12',s);await p.screenshot({path:`/tmp/t/rob_${w}.png`});
 const same=await p.evaluate(async i=>{const L=await loadRoute(i),d=L.dirs[1],q=Math.round((dOf('20261228')-dOf(L.d0))/864e5);return document.querySelectorAll('#grid .mins span[data-tr]').length===departures(d,0,'w20261228').length&&d.plans[d.dt[q]].length>0},i);chk(w+' godziny = 28.12',same,same);
 const pr=await p.evaluate(async i=>{const L=await loadRoute(i),r=IDX.routes.find(r=>r.id===i),x=lineSheet(r,L,0,0,true),h=typeof x==='string'?x:JSON.stringify(x&&x.cols?Object.keys(x.cols):x&&x.outerHTML||Object.keys(x||{}));return h.slice(0,200)},i).catch(e=>'ERR '+e.message);console.log('  wydruk',pr);
 const kn=await p.evaluate(async i=>{const L=await loadRoute(i);return L.dirs[0].stops.length-1},i);console.log('  kraniec',JSON.stringify(await go(p,`#t${i}-0-${kn}`)));
 await go(p,`#t${i}-1-0`);await p.click('.noRunGo');await p.waitForTimeout(900);s=await st(p);chk(w+' klik daty',s.tyg==='28.12 – 03.01'&&!s.kom&&s.n>20,s);
 s=await go(p,`#t${await id(p,'6')}-0-3`);chk(w+' linia 6',s.n>0&&!s.kol.includes('Dni robocze'),s);
 /* linie bez kursów i bez kolumny roboczej: komunikat */
 const z=await p.evaluate(async()=>{const o=[];for(const r of IDX.routes.filter(inCity)){const L=await loadRoute(r.id),G=wkCols([L.dirs[0]]);if(G.length&&!G.some(g=>g.nw)&&!G.some(g=>tripsOf(L.dirs[0],g.k).length))o.push([r.id,r.n])}return o});
 console.log('  bez kursów:',z.map(x=>x[1]).join());if(z[0]){s=await go(p,`#t${z[0][0]}-0-0`);chk(w+' zawieszona '+z[0][1],!!s.kom,s)}
 chk(w+' błędy',!p.er.length,p.er);await p.context().close()}
{const p=await pg('gda','2026-12-28T10:00'),i=await id(p,'11'),s=await go(p,`#t${i}-0-0`);chk('linia 11 w poniedziałek',!s.kom&&s.kol.includes('Dni robocze')&&s.nx===1,s);chk('błędy',!p.er.length,p.er)}
{const p=await pg('gda','2026-12-26T14:50');const s=await p.evaluate(async()=>{const o={},f=n=>IDX.routes.find(r=>r.n===n&&inCity(r)).id;const A=await loadRoute(f('11')),B=await loadRoute(f('6'));o.oba=DK([A.dirs[0],B.dirs[0]]);return o});chk('łączenie 11+6 – kolumny weekendu',s.oba.every(k=>!/^w/.test(k)),s)}
console.log('bad',bad);await b.close()})()

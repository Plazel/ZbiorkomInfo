/* Wybór tygodnia: każde wejście w linię = bieżący tydzień; wybrany tydzień zostaje tylko w obrębie tej samej linii; tygodnie nieopublikowane w całości ukryte;
   kolumny z rozkładu pokazywanego kierunku (K7 w Krynicy 25–27.12). P=port */
const {chromium}=require('playwright');const P=process.env.P||8765;(async()=>{const b=await chromium.launch();let bad=0;
const pg=async(c,t,w=1300)=>{const p=await(await b.newContext({viewport:{width:w,height:900},hasTouch:w<500,timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();p.er=[];p.on('pageerror',e=>p.er.push(e.message));p.setDefaultTimeout(60000);await p.clock.setFixedTime(new Date(t+':00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}`);await p.waitForTimeout(3500);return p};
const st=p=>p.evaluate(()=>[WEEK,document.querySelector('.wkRng')?.textContent||'',[...document.querySelectorAll('#grid .col h3')].map(x=>x.innerText.replace(/\s+/g,' ')).join(' | '),[...document.querySelectorAll('.untl:not(.no)')].map(x=>x.innerText).join()]);
const go=async(p,h)=>{await p.evaluate(h=>{location.hash=h},h);await p.waitForTimeout(900);return st(p)};const chk=(n,o,v)=>{if(!o)bad++;console.log(o?'ok ':'ZLE',n,JSON.stringify(v))};
const nx=async p=>{await p.locator('.wkAr').nth(1).click();await p.waitForTimeout(700)};
await Promise.all([(async()=>{const p=await pg('gda','2026-12-25T12:00');const [a,c]=await p.evaluate(()=>['6','8'].map(n=>IDX.routes.find(r=>r.n===n&&inCity(r)).id));let s;
 s=await go(p,`#t${a}-0-3`);chk('wejście 6',s[0]===0&&s[1]==='21.12 – 27.12',s);await nx(p);s=await st(p);chk('następny tydzień',s[0]===1&&!s[3],s);await p.screenshot({path:'/tmp/t/tydz_6.png'});
 chk('dalej nie ma',await p.locator('.wkAr').nth(1).isDisabled(),'4.01 – 10.01 ukryty');
 s=await go(p,`#t${a}-0-5`);chk('inny przystanek tej linii – tydzień zostaje',s[0]===1,s);s=await go(p,`#t${a}-1-5`);chk('drugi kierunek – zostaje',s[0]===1,s);s=await go(p,`#t${c}-0-3`);chk('inna linia',s[0]===0,s);await nx(p);await go(p,'#');s=await go(p,`#l${c}`);chk('ta sama linia po powrocie do listy',s[0]===0&&s[1]==='21.12 – 27.12',s);
 await nx(p);s=await st(p);await go(p,'#sBrama Wyżynna');s=await go(p,`#l${c}`);chk('po stronie przystanku',s[0]===0,s);if(p.er.length)chk('błędy',0,p.er)})(),
 (async()=>{const p=await pg('km','2026-12-25T23:00');const f=(d,n)=>p.evaluate(([d,n])=>loadRoute('kPR').then(L=>L.dirs[d].stops.findIndex(s=>sName(s[0])===n)),[d,n]);
 let s=await go(p,`#tkPR-0-${await f(0,'Krynica-Zdrój')}`);chk('K7 → Kraków',s[2]==='Niedziele i święta',s);await p.screenshot({path:'/tmp/t/tydz_k7.png'});s=await go(p,`#tkPR-1-${await f(1,'Nowy Sącz')}`);chk('K7 → Krynica: 15:55 z Tarnowa tylko 27.12',/2[56]\.12/.test(s[2]),s);await p.screenshot({path:'/tmp/t/tydz_k7b.png'});if(p.er.length)chk('błędy',0,p.er)})(),
 (async()=>{const p=await pg('ns','2026-12-29T12:00');const s=await go(p,'#t'+await p.evaluate(()=>IDX.routes.find(r=>r.op==='MPK Nowy Sącz'&&r.n==='24').id)+'-0-2');chk('Nowy Sącz 24 – przewidywany zostaje',/przewidywany/.test(s[3]),s)})()]);
console.log('bad',bad);await b.close()})()

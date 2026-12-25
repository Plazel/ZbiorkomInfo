// Płynność: czas przejść między sekcjami i najdłuższe długie zadanie; przewijanie, przybliżanie i przesuwanie mapy. CPU=4 – spowolniony procesor (telefon)
const {chromium}=require('playwright');const {ctxOf}=require('./audyt.js');
/* VP=1440x900 – jeden rozmiar, O=wzorzec – tylko wybrane kroki */
(async()=>{const b=await chromium.launch();for(const vp of (process.env.VP||'1440x900,390x844').split(',')){const c=await ctxOf(b,vp,'light','pl',!!process.env.ADM);const p=await c.newPage();p.setDefaultTimeout(15000);
 await p.addInitScript(()=>{window.__lt=[];new PerformanceObserver(l=>l.getEntries().forEach(e=>__lt.push([Math.round(e.startTime),Math.round(e.duration)]))).observe({entryTypes:['longtask']});window.__cls=0;window.__sh=[];new PerformanceObserver(l=>l.getEntries().forEach(e=>{if(!e.hadRecentInput&&!window.__noCls){__cls+=e.value;(e.sources||[]).slice(0,3).forEach(s=>s.node&&__sh.push([e.value.toFixed(3),(s.node.id||s.node.className||s.node.nodeName)+'']))}})).observe({type:'layout-shift',buffered:true})});
 const s=await c.newCDPSession(p);await s.send('Emulation.setCPUThrottlingRate',{rate:+(process.env.CPU||4)});
 let t=Date.now();await p.goto('http://localhost:8765/?miasto=gda');await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'));console.log(vp,'start',Date.now()-t,'ms');await p.waitForTimeout(3000);
 console.log('  CLS startu',await p.evaluate(()=>[__cls.toFixed(3),__sh.slice(0,6)]));
 const go=async(n,f)=>{if(process.env.O&&!RegExp(process.env.O).test(n)){await p.evaluate(f=>{(0,eval)(f)},f);await p.waitForTimeout(700);return}const r=await p.evaluate(async f=>{__lt.length=0;const t0=performance.now();(0,eval)(f);const fr=[];let l=t0;await new Promise(r=>{const k=()=>{const n=performance.now();fr.push(n-l);l=n;n-t0>1500?r():requestAnimationFrame(k)};requestAnimationFrame(k)});await new Promise(r=>setTimeout(r,200));return {maxKl:Math.round(Math.max(...fr)),klatek:fr.length,dl:__lt.map(x=>x[1])}},f);console.log('  '+n.padEnd(22),JSON.stringify(r))};
 for(const n of ['map','dep','jp','news','guide','tt','map','tt'])await go('→'+n,`document.querySelector('nav.rail [data-nav=${n}]').click()`);
 await go('linia 2',`location.hash='#t2-0-0'`);await go('zmiana kierunku',`document.getElementById('swap').click()`);await go('przystanek',`location.hash='#sDworzec%20Główny'`);await go('wstecz',`history.back()`);
 await go('miasto Warszawa',`setCity('waw')`);await go('miasto Gdańsk',`setCity('gda')`);
 await p.evaluate(()=>document.querySelector('nav.rail [data-nav=map]').click());await p.waitForTimeout(2500);
 await go('mapa: linia 2',`MAP.hl=new Set(['2']);applyHL()`);await go('mapa: wszystkie tram.',`MAP.hl=new Set(IDX.routes.filter(r=>r.t==='tram'&&areaOf(r)==='tri').map(r=>r.id));applyHL()`);
 await go('mapa: motyw ciemny',`setTheme('dark')`);await c.close()}await b.close()})();

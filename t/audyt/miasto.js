// Zmiana miasta z zaznaczonymi liniami / kursem / Połączeniami na ekranie: bez wyjątków, nic z poprzedniego miasta
const {chromium}=require('playwright');const {ctxOf}=require('./audyt.js');
(async()=>{const b=await chromium.launch();await Promise.all(['#mapa','#polaczenia','#t2-0-0','#odjazdy'].map(async h=>{const ctx=await ctxOf(b,'1440x900','light','pl');const p=await ctx.newPage();const E=[];p.on('pageerror',e=>E.push(e.stack.split('\n').slice(0,5).join(' < ').replace(/http\S*?(:\d+:\d+)/g,'$1')));
 await p.goto('http://localhost:8765/?miasto=gda#mapa');await p.waitForFunction(()=>{try{return !!MAP.drawn}catch(e){return false}});await p.waitForTimeout(1500);
 await p.evaluate(()=>{MAP.hl=new Set([IDX.routes.find(r=>r.n==='2').id,IDX.routes.find(r=>r.n==='6').id]);applyHL()});await p.waitForTimeout(800);
 if(h!=='#mapa'){await p.click(`nav.rail [data-nav=${{'#polaczenia':'jp','#t2-0-0':'tt','#odjazdy':'dep'}[h]}]`);await p.waitForTimeout(800)}
 await p.evaluate(()=>setCity('ns'));await p.waitForTimeout(2500);if(h!=='#mapa'){await p.click('nav.rail [data-nav=map]');await p.waitForTimeout(3000)}
 console.log(h,JSON.stringify(await p.evaluate(()=>({city,hl:[...MAP.hl],drawn:MAP.drawn,kropki:[...document.querySelectorAll('#mapSvg path')].reduce((a,e)=>a+(e.getAttribute('d')||'').length,0),syms:document.querySelectorAll('#mapSyms > *').length}))),[...new Set(E)]);await ctx.close()}));await b.close()})();

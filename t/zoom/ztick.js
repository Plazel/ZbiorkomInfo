// Odświeżanie pojazdów na mapie co 10 s (t/zoom/ztick.js): ile zajmuje wątek główny włączenie pojazdów i kolejne odświeżenia (długie zadania = przycięcia w trakcie gestu).
// C=miasta po przecinku (domyślnie km,ns,byd,ost), CPU=mnożnik (4), PG=strona, ZB=katalog z zapisanymi odpowiedziami api.zbiorkom.live (warsaw.json, wroclaw.json, lodz.json, tricity.json)
const {chromium}=require('playwright');const fs=require('fs'),path=require('path');const E=process.env;
(async()=>{const tile=fs.readFileSync(path.join(__dirname,'tile.png')),b=await chromium.launch();let bad=0;
 await Promise.all((E.C||'km,ns,byd,ost').split(',').map(async(C,i)=>{await new Promise(r=>setTimeout(r,i*300));const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:2,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
  await ctx.route(/cartocdn/,r=>r.fulfill({status:200,contentType:'image/png',body:tile,headers:{'access-control-allow-origin':'*'}}));await ctx.route(/workers\.dev|allorigins|multimediagdansk|ztm\.gda|corsproxy/,r=>r.abort());
  await ctx.route(/api\.zbiorkom\.live/,r=>{const f=path.join(E.ZB||'.',(r.request().url().match(/open\/(\w+)/)||[])[1]+'.json');fs.existsSync(f)?r.fulfill({status:200,contentType:'application/json',body:fs.readFileSync(f),headers:{'access-control-allow-origin':'*'}}):r.abort()});
  const p=await ctx.newPage(),errs=[];p.on('pageerror',e=>errs.push(e.message));await p.goto(`http://localhost:${E.PORT||8765}/${E.PG||''}?miasto=${C}#mapa`);await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(3500);
  const c=await ctx.newCDPSession(p);await c.send('Emulation.setCPUThrottlingRate',{rate:+(E.CPU||4)});
  const R=await p.evaluate(async()=>{const L=[];const O=new PerformanceObserver(l=>l.getEntries().forEach(e=>L.push(e.duration)));O.observe({entryTypes:['longtask']});const w=ms=>new Promise(r=>setTimeout(r,ms)),o=[];
    const run=async f=>{L.length=0;const t=performance.now();await f();const d=performance.now()-t;await w(1800);o.push([Math.round(d),L.length?Math.round(Math.max(...L)):0,Math.round(L.reduce((a,b)=>a+b,0))])};
    await run(async()=>{const t0=VEH.t;vehMode(true);clearInterval(VEH.tm);for(let i=0;i<400&&VEH.t===t0;i++)await w(50)});await run(vehTick);await run(vehTick);return {o,n:VEH.list.length}});
  const mx=Math.max(R.o[1][1],R.o[2][1]);if(mx>100||errs.length)bad++;
  console.log(mx>100?'BŁĄD':'OK  ',C,'pojazdów',R.n,'| [czas, najdłuższe zadanie, suma długich] włączenie',JSON.stringify(R.o[0]),'odświeżenia',JSON.stringify(R.o.slice(1)),errs.slice(0,2).join());await ctx.close()}));
 console.log('niezaliczone:',bad);await b.close()})();

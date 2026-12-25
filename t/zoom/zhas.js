// Czy dodanie elementu w mapie nie przelicza stylu całej strony (t/zoom/zhas.js): kafelek, element SVG w #mapLabels i przełączenie klasy – liczba elementów i czas przeliczenia.
// Reguły :has() na przodkach mapy (html:has(#mapModal.run), #mapModal:has(#mapPop)) dawały 700+ elementów i ~100 ms na KAŻDY kafelek w trakcie przybliżania. Dopuszczalne ≤ 40 elementów.
// NODE_PATH=$(npm root -g) node t/zoom/zhas.js; C=miasto, PG=strona (kopia starej wersji)
const {chromium}=require('playwright');const fs=require('fs');
(async()=>{const b=await chromium.launch(),ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:2,isMobile:true,hasTouch:true,serviceWorkers:'block'});let bad=0;
 await ctx.route(/cartocdn/,r=>r.fulfill({status:200,contentType:'image/png',body:fs.readFileSync(__dirname+'/tile.png')}));await ctx.route(/workers\.dev/,r=>r.abort());
 const p=await ctx.newPage();await p.goto(`http://localhost:${process.env.PORT||8765}/${process.env.PG||''}?miasto=${process.env.C||'gda'}#mapa`);await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}});await p.waitForTimeout(2500);
 const f=`/tmp/zhas_${process.pid}.json`;await b.startTracing(p,{path:f,categories:['devtools.timeline','blink.user_timing']});
 const N=await p.evaluate(async()=>{const R=()=>new Promise(r=>requestAnimationFrame(()=>setTimeout(r,30))),n=[];const go=async(k,fn)=>{await R();performance.mark('s:'+k);fn();document.body.offsetWidth;getComputedStyle(document.body).color;performance.mark('e:'+k);n.push(k);await R()};
  const T=document.querySelector('#mapTiles>div')||document.querySelector('#mapTiles')||document.getElementById('mapRot'),i=document.createElement('img');await go('kafelek +',()=>T.append(i));await go('kafelek -',()=>i.remove());
  const g=document.getElementById('mapLabels'),e=document.createElementNS('http://www.w3.org/2000/svg','g');e.innerHTML='<text>x</text>';await go('svg +',()=>g.append(e));await go('svg -',()=>e.remove());
  const M=document.getElementById('mapLines'),q=document.createElementNS('http://www.w3.org/2000/svg','path');await go('linia +',()=>M.append(q));await go('linia -',()=>q.remove());return n});
 await b.stopTracing();const ev=JSON.parse(fs.readFileSync(f)).traceEvents;fs.unlinkSync(f);const mk=n=>(ev.find(e=>e.name===n)||{}).ts;
 for(const k of N){const a=mk('s:'+k),z=mk('e:'+k);let el=0,ms=0;ev.filter(e=>e.name==='UpdateLayoutTree'&&e.ph==='X'&&e.ts>=a&&e.ts<=z).forEach(e=>{el+=(e.args&&e.args.elementCount)||0;ms+=e.dur/1000});if(el>40)bad++;console.log(el>40?'BŁĄD':'OK  ',k,el+' elementów',ms.toFixed(1)+' ms')}
 console.log('niezaliczone:',bad);await b.close()})();

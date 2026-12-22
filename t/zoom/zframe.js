// Koszt klatek gestów mapy (t/zoom/zframe.js): szczypanie, obrót dwoma palcami, przesuwanie, kółko – na telefonie 390×844 DPR 3,
// widok bliski (symbole i nazwy przystanków), kilka zaznaczonych linii. Ślad przeglądarki: czas JS w klatkach, Layout, Paint, Raster.
// Wynik: średnio na klatkę gestu [ms] i liczba długich zadań (>50 ms). PORT – serwer strony, OUT – plik śladu.
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');
(async()=>{const port=process.env.PORT||8765,tile=fs.readFileSync(path.join(__dirname,'tile.png'));
 const b=await chromium.launch({args:['--enable-gpu-rasterization','--ignore-gpu-blocklist']});
 const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
 await ctx.route(/cartocdn/,r=>r.fulfill({status:200,contentType:'image/png',body:tile,headers:{'access-control-allow-origin':'*'}}));
 const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));
 await p.goto(`http://localhost:${port}/?miasto=gda#mapa`);await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(2500);
 // widok: Śródmieście Gdańska, bliskie przybliżenie (symbole + nazwy; K – inna skala w jednostkach mapy na piksel); PRE – kod wykonany przed pomiarem
 await p.evaluate(K=>{
   const [x,y]=proj(54.3530,18.6460);const s=K||(SYM_KL||.004)*.8,el=document.getElementById('mapRot'),bw=el.clientWidth,bh=el.clientHeight;
   MAP.vb={x:x-bw*s/2,y:y-bh*s/2,w:bw*s,h:bh*s};applyVB();renderLabels()},+(process.env.K||0));
 await p.waitForTimeout(2500);
 if(process.env.PRE)await p.evaluate(process.env.PRE);
 const info=await p.evaluate(()=>({syms:document.querySelectorAll('#mapLabels .mss').length,labels:document.querySelectorAll('#mapLabels text.msn').length,sprites:document.querySelectorAll('#mapLabels image').length,lines:document.querySelectorAll('#mapLines polyline').length,k:unitsPerPx()}));
 console.log('scene',JSON.stringify(info));
 const box=await p.locator('#mapSvg').boundingBox();const c=await ctx.newCDPSession(p);const cx=box.x+box.width/2,cy=box.y+box.height*.45;
 const T=(pts)=>pts.map((q,i)=>({x:q[0],y:q[1],id:i}));
 const gest=async(fn,steps)=>{await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:T(fn(0))});for(let i=1;i<=steps;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:T(fn(i/steps))});await p.waitForTimeout(16)}await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(600)};
 const scen={
  pinch:async()=>{await gest(t=>{const d=80+200*Math.sin(t*Math.PI);return [[cx-d/2,cy],[cx+d/2,cy]]},60)},
  rotate:async()=>{await gest(t=>{const a=t*1.4,r=110;return [[cx-r*Math.cos(a),cy-r*Math.sin(a)],[cx+r*Math.cos(a),cy+r*Math.sin(a)]]},60);await p.evaluate(()=>setMapRot(0))},
  pan:async()=>{await gest(t=>[[cx-120*Math.sin(t*Math.PI*2),cy-80*Math.sin(t*Math.PI)]],60)},
 };
 const R={};
 for(const [name,run] of Object.entries(scen)){await p.waitForTimeout(500);
   const file=(process.env.OUT||'/tmp/t/zf_')+name+'.json';await b.startTracing(p,{path:file,categories:['devtools.timeline','disabled-by-default-devtools.timeline','disabled-by-default-devtools.timeline.frame']});
   await run();await b.stopTracing();
   const ev=JSON.parse(fs.readFileSync(file)).traceEvents;let js=0,lay=0,paint=0,ras=0,comm=0,lt=0,frames=0;
   for(const e of ev){if(e.ph!=='X'||!e.dur)continue;const d=e.dur/1000;
     if(e.name==='FunctionCall'||e.name==='EventDispatch'||e.name==='FireAnimationFrame'||e.name==='TimerFire')js+=d;
     else if(e.name==='Layout')lay+=d;else if(e.name==='Paint')paint+=d;else if(e.name==='RasterTask')ras+=d;else if(e.name==='Commit')comm+=d;
     if(e.name==='RunTask'&&d>50)lt++;}
   frames=ev.filter(e=>e.name==='DrawFrame'||e.name==='BeginMainThreadFrame').length;
   R[name]={js:+js.toFixed(0),layout:+lay.toFixed(0),paint:+paint.toFixed(0),raster:+ras.toFixed(0),commit:+comm.toFixed(0),longTasks:lt};}
 console.log(JSON.stringify(R));console.log('errors',errs.slice(0,3));await b.close()})();

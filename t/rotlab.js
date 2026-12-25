/* obracanie mapy: nazwy prosto w każdej klatce, a układ po zakończeniu gestu taki sam jak w ostatniej klatce
   NODE_PATH=$(npm root -g) node t/rotlab.js; zrzuty /tmp/t/rl_*.png */
const {chromium}=require('playwright');
(async()=>{const b=await chromium.launch();let bad=0;const T=(n,ok,x)=>{if(!ok)bad++;console.log(ok?'OK  ':'BŁĄD',n,JSON.stringify(x))};const E=[];
 const run=async(n,q,prep)=>{const c=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:2,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw'});const p=await c.newPage();p.setDefaultTimeout(60000);p.on('pageerror',e=>E.push(e.message));
  await p.goto('http://localhost:8765/?miasto='+q+'#mapa');await p.waitForFunction(()=>MAP.vb&&MAP.labels&&document.querySelector('#mapLabels'));await p.waitForTimeout(1500);await p.evaluate(prep);await p.waitForTimeout(1500);
  const cd=await c.newCDPSession(p),t=(type,a)=>cd.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[0,180].map((d,i)=>({x:195+90*Math.cos((a+d)*Math.PI/180),y:430+90*Math.sin((a+d)*Math.PI/180),id:i}))});
  const S=()=>p.evaluate(()=>{const o={};document.querySelectorAll('#mapLabels text').forEach(t=>{const m=t.getScreenCTM(),r=t.getBoundingClientRect(),a=Math.atan2(m.b,m.a)*180/Math.PI,cx=r.x+r.width/2,cy=r.y+r.height/2;if(cx>0&&cx<390&&cy>60&&cy<780){let k=t.textContent;while(o[k])k+='#';o[k]=[cx,cy,Math.abs(a)]}});/* (bez zaznaczonej linii: nazwy na płótnie – zawsze prosto) */if(SC.on)scList().names.forEach(n=>{const A=document.querySelector('.mapArea').getBoundingClientRect(),cx=A.left+n.x+n.w/2,cy=A.top+n.y-5;if(cx>0&&cx<390&&cy>60&&cy<780){let k=n.name+n.pole;while(o[k])k+='#';o[k]=[cx,cy,0]}});return {o,rot:MAP.rot||0,rect:[...document.querySelectorAll('#mapLabels .mkStop')].length}});
  let worst=0,seen=0;await t('touchStart',0);for(let a=0;a<=75;a+=3){await t('touchMove',a);await p.waitForTimeout(40);const s=await S();const v=Object.values(s.o);seen=Math.max(seen,v.length);v.forEach(x=>worst=Math.max(worst,x[2]))}
  await p.screenshot({path:`/tmp/t/rl_${n}_w.png`});await p.waitForTimeout(500);const a=await S();await t('touchEnd');await p.waitForTimeout(1200);const z=await S();await p.screenshot({path:`/tmp/t/rl_${n}_k.png`});
  const K=Object.keys(a.o),mv=K.filter(k=>z.o[k]&&Math.hypot(a.o[k][0]-z.o[k][0],a.o[k][1]-z.o[k][1])>1.5),gone=K.filter(k=>!z.o[k]),nw=Object.keys(z.o).filter(k=>!a.o[k]);
  T(n+' nazwy prosto w każdej klatce',seen>0&&worst<=1,{seen,worst:+worst.toFixed(2),rot:Math.round(z.rot)});T(n+' układ po geście bez zmian',!mv.length&&!gone.length&&!nw.length,{n:K.length,mv,gone,nw});await c.close()};
 await Promise.all([
  run('linia4','km',()=>{const r=IDX.routes.find(r=>r.n==='4'&&(r.c||[]).includes('km'));MAP.hl.clear();MAP.hl.add(r.id);applyHL();mapFitIfOut(r.id)}),
  run('linia6','gda',()=>{const r=IDX.routes.find(r=>r.n==='6'&&r.t==='tram');MAP.hl.clear();MAP.hl.add(r.id);applyHL()}),
  run('przyst','gda',async()=>{const gi=MAP.stopG.findIndex(G=>G.subs&&G.subs.some(x=>x.name==='Brama Wyżynna'));const G=MAP.stopG[gi];await openStopPop('Brama Wyżynna','',{clientX:200,clientY:400},gi,true);document.getElementById('mapPop').remove();const w=6;MAP.vb={x:G.x-w/2,y:G.y-w,w,h:w*2};applyVB();renderLabels()}),
  run('bez','gda',()=>{const G=MAP.stopG.find(G=>G.subs&&G.subs.some(x=>x.name==='Brama Wyżynna')),w=5;MAP.hl.clear();applyHL();MAP.vb={x:G.x-w/2,y:G.y-w,w,h:w*2};applyVB();renderLabels()})]);
 T('błędy strony',!E.length,E);await b.close();console.log('niezaliczone:',bad)})();

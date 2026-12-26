// Zamknięcie kursu otwartego z mapy = odwrotność otwarcia: panel zsuwa się, widok płynnie wraca (klatka po klatce).
// NODE_PATH=$(npm root -g) [VP=1440x900] [S=puste|wstecz|strzalka|sciagniecie|przystanek|przerwij] [PG=kopia.html] node t/runzam.js
// skok – największa zmiana skali (razy) i położenia pojazdu (px) między klatkami; panel – klatki, w których widać zsuwający się panel;
// powrot – różnica widoku względem sprzed otwarcia (ułamek szerokości); poj_min – najmniejsza liczba pojazdów w klatkach powrotu
const {chromium}=require('playwright'),fs=require('fs'),path=require('path');
const E=process.env,[W,H]=(E.VP||'390x844').split('x').map(Number),tel=W<=760,DIR=E.DIR||'/tmp/t';
(async()=>{const b=await chromium.launch(),tile=fs.readFileSync(path.join(__dirname,'zoom/tile.png'));
 for(const S of (E.S||'puste,wstecz,strzalka,sciagniecie,przystanek,przerwij').split(',')){
 const c=await b.newContext({viewport:{width:W,height:H},hasTouch:tel,isMobile:tel,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
 await c.route(/cartocdn/,r=>r.fulfill({status:200,contentType:'image/png',body:tile,headers:{'access-control-allow-origin':'*'}}));await c.route(/workers\.dev|allorigins|multimediagdansk|ztm\.gda|zbiorkom/,r=>r.abort());
 const p=await c.newPage(),err=[];p.on('pageerror',e=>err.push(e.message));p.setDefaultTimeout(60000);
 await p.goto(`http://localhost:${E.PORT||8765}/${E.PG||''}?miasto=gda#mapa`);await p.waitForFunction(()=>{try{return MAP.vb&&MAP.drawn&&!document.documentElement.classList.contains('booting')}catch(e){return false}});await p.waitForTimeout(1200);
 /* atrapa pojazdów: linie z odjazdami, położenia z rozkładu (estVehicles) */
 await p.evaluate(()=>{window.gdVehicles=async()=>window.__V||(window.__V=(await estVehicles()));});
 await p.evaluate(()=>{const g=[...MAP.stopG].find(x=>x.name==='Brama Wyżynna'),[w,h]=mapSvgWH(),q=.09;MAP.vb={x:g.x-w*q/2,y:g.y-h*q/2,w:w*q,h:h*q};applyVB();renderLabels()});
 if(S==='przystanek'){await p.evaluate(()=>{const gi=MAP.stopG.findIndex(x=>x.name==='Brama Wyżynna');MAP.vb0={...MAP.vb};openStopPop('Brama Wyżynna','',{clientX:200,clientY:200},gi,true)});await p.waitForSelector('#mapPop .mr[data-i]');await p.evaluate(()=>{window.__v0={...MAP.vb};document.querySelector('#mapPop .mr[data-i]').click()})}
 else{await p.evaluate(()=>{if(!VEH.on)document.querySelector('[data-mv=veh]').click()});await p.waitForFunction(()=>VEH.list.length>5&&vhList().length);await p.waitForTimeout(500);
  await p.evaluate(()=>{const v=MAP.vb,[w,h]=mapSvgWH(),L=vhList(),o=L.slice().sort((a,b)=>Math.hypot(a.x-w/2,a.y-h/2)-Math.hypot(b.x-w/2,b.y-h/2))[0].it;window.__v0={...v};window.__N=()=>VEH.on&&(VH.in1||VH.cv&&VH.cv.width)?vhList().length:0;/* (pojazdy narysowane na płótnie) */window.__n0=__N();window.__id=String(o.v.id);vehOpen(o)})}
 await p.waitForFunction(()=>RUN.d&&document.querySelector('#runPanel .rpList,#runPanel .rpNone')&&!RUN.first&&!MAP.flyRaf);await p.waitForTimeout(1200);await p.screenshot({path:`${DIR}/rz_${W}_${S}_kurs.png`});
 await p.evaluate(()=>{window.__F=[];const xy=RUN.pos.xy.slice();const f=()=>{const v=MAP.vbS,m=document.getElementById('mapSvg').getScreenCTM(),o=document.querySelector('.rpOut'),B=document.querySelector('.mapBody').getBoundingClientRect();
   __F.push({t:performance.now(),k:1/m.a,X:xy[0]*m.a+m.e,Y:xy[1]*m.d+m.f,o:o?[o.getBoundingClientRect().left-B.left,o.getBoundingClientRect().top-B.top,+getComputedStyle(o).opacity]:null,run:!!RUN.d,n:window.__N?__N():0,pan:document.querySelectorAll('.runPanel').length});window.__r=requestAnimationFrame(f)};f()});
 await p.waitForTimeout(150);
 if(S==='wstecz')await p.goBack();
 else if(S==='strzalka')await p.evaluate(()=>document.getElementById('gdBackTop').click());
 else if(S==='sciagniecie')await p.evaluate(async()=>{const P=document.getElementById('runPanel'),h=P.querySelector('.rpH'),r=h.getBoundingClientRect(),ev=(n,y)=>h.dispatchEvent(new PointerEvent(n,{bubbles:true,pointerId:1,pointerType:'touch',clientX:r.left+40,clientY:y,button:n==='pointermove'?-1:0}));ev('pointerdown',r.top+5);for(let i=1;i<=12;i++){ev('pointermove',r.top+5+i*25);await new Promise(q=>requestAnimationFrame(q))}ev('pointerup',r.top+305)});
 else{const q=await p.evaluate(()=>{const R=document.querySelector('.mapArea').getBoundingClientRect(),P=document.getElementById('runPanel').getBoundingClientRect(),y1=innerWidth<=760?P.top:R.bottom;for(let y=R.top+90;y<y1-30;y+=17)for(let x=R.left+30;x<R.right-80;x+=23){const e=document.elementFromPoint(x,y);if(e&&e.closest('#mapSvg')&&!e.closest('polyline,[data-id],[data-ids],#mapVeh')&&!scHit({clientX:x,clientY:y}))return [x,y]}});if(tel)await p.touchscreen.tap(...q);else await p.mouse.click(...q)}
 if(S==='przerwij'){await p.waitForFunction(()=>MAP.flyRaf);await p.waitForTimeout(150);await p.evaluate(()=>document.querySelector('.mapArea').dispatchEvent(new PointerEvent('pointerdown')))}
 else for(const t of [120,200])await p.waitForTimeout(t).then(()=>p.screenshot({path:`${DIR}/rz_${W}_${S}_${t}.png`}));
 await p.waitForTimeout(1900);await p.screenshot({path:`${DIR}/rz_${W}_${S}_po.png`});
 console.log(S.padEnd(12),JSON.stringify(await p.evaluate(()=>{cancelAnimationFrame(__r);const F=__F,i0=F.findIndex(f=>!f.run),A=F.slice(Math.max(0,i0-1));let sk=0,sp=0;for(let i=1;i<A.length;i++){sk=Math.max(sk,Math.abs(Math.log(A[i].k/A[i-1].k)));sp=Math.max(sp,Math.hypot(A[i].X-A[i-1].X,A[i].Y-A[i-1].Y))}
   const mv=A.filter((f,i)=>i&&Math.abs(f.k-A[i-1].k)>1e-9),O=A.filter(f=>f.o),v=MAP.vb,z=__v0;
   return {skala:[+A[0].k.toFixed(4),+A[A.length-1].k.toFixed(4)],zmiana1:[+(A[1].k/A[0].k).toFixed(3),Math.round(Math.hypot(A[1].X-A[0].X,A[1].Y-A[0].Y))],skok:[+Math.exp(sk).toFixed(2),Math.round(sp)],klatki:mv.length,ms:mv.length?Math.round(mv[mv.length-1].t-A[0].t):0,panel:O.length,panel_od_do:O.length?[O[0].o,O[O.length-1].o].map(a=>a.map(x=>+x.toFixed(2))):null,zostal:document.querySelectorAll('.runPanel').length,
    powrot:+(Math.hypot(v.x+v.w/2-z.x-z.w/2,v.y+v.h/2-z.y-z.h/2)/z.w).toFixed(4),powrot_sk:+(v.w/z.w).toFixed(4),poj_min:Math.min(...A.slice(1).map(f=>f.n)),poj:[window.__n0,window.__N?__N():0],veh:VEH.on,pop:!!document.getElementById('mapPop'),runV:!!(history.state||{}).runV,kurs:!!RUN.d}})),err);
 await c.close()}await b.close()})();

/* strzałka kierunku przy kropce położenia (zgodność z kropką w ruchu mapy, obrót) i długie numery linii (SKA1) na małych tablicach
   NODE_PATH=$(npm root -g) node t/heading.js; zrzuty /tmp/t/hd_*.png */
const {chromium}=require('playwright');
(async()=>{const b=await chromium.launch();let bad=0;const T=(n,ok,x)=>{if(!ok)bad++;console.log(ok?'OK  ':'BŁĄD',n,JSON.stringify(x))};const E=[];
 const run=async th=>{const c=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:2,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',colorScheme:th});
  await c.addInitScript(th=>{localStorage.setItem('ztm.theme',JSON.stringify(th));const p={coords:{latitude:50.0665,longitude:19.9450,accuracy:10,heading:null,speed:0},timestamp:0};
   navigator.geolocation.getCurrentPosition=f=>setTimeout(()=>f(p),50);navigator.geolocation.watchPosition=f=>{setTimeout(()=>f(p),100);return 1}},th);
  const p=await c.newPage();p.setDefaultTimeout(60000);p.on('pageerror',e=>E.push(e.message));
  await p.goto('http://localhost:8765/?miasto=krk#mapa');await p.waitForFunction(()=>window.MAP!==undefined||typeof MAP!=='undefined'&&MAP.me&&document.querySelector('#mapMe path'),null,{timeout:40000});await p.waitForTimeout(2500);
  T(th+' bez kompasu – sama kropka',await p.evaluate(()=>document.getElementById('mapMeA').hidden),'');
  const ori=(a,be=0,g=0)=>p.evaluate(([a,be,g])=>{dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute',{alpha:a,beta:be,gamma:g,absolute:true}))},[a,be,g]);
  const M=()=>p.evaluate(()=>{const d=document.querySelector('#mapMe path').getBoundingClientRect(),i=document.querySelector('#mapMeA i'),r=i.getBoundingClientRect();const m=new DOMMatrix(getComputedStyle(i).transform);
    return {off:Math.hypot(d.x+d.width/2-r.x-r.width/2,d.y+d.height/2-r.y-r.height/2),ang:Math.round((Math.atan2(m.b,m.a)*180/Math.PI+360)%360),hid:document.getElementById('mapMeA').hidden}});
  for(const [a,be,w] of [[270,10,90],[0,10,0],[315,30,45],[270,90,90],[180,80,180]]){await ori(a,be);await p.waitForTimeout(350);const m=await M();T(th+' kierunek '+w,!m.hid&&m.off<1&&Math.min(Math.abs(m.ang-w),360-Math.abs(m.ang-w))<=1,m)}
  await ori(300,10);await p.waitForTimeout(350);await p.screenshot({path:`/tmp/t/hd_${th}.png`});
  const L=await p.evaluate(async()=>{const o=[];for(let i=0;i<10;i++){const v=MAP.vb;MAP.vb={x:v.x+v.w*.02,y:v.y+v.h*.01,w:v.w*1.05,h:v.h*1.05};previewVB();const d=document.querySelector('#mapMe path').getBoundingClientRect(),r=document.querySelector('#mapMeA i').getBoundingClientRect();o.push(Math.hypot(d.x+d.width/2-r.x-r.width/2,d.y+d.height/2-r.y-r.height/2));await new Promise(requestAnimationFrame)}applyVB();return Math.max(...o)});T(th+' w ruchu przy kropce',L<1,L);
  await p.evaluate(()=>setMapRot(70));await p.waitForTimeout(600);T(th+' obrócona mapa',(await M()).off<1,await M());await p.screenshot({path:`/tmp/t/hdrot_${th}.png`});await p.evaluate(()=>setMapRot(0));
  await p.evaluate(()=>{const gi=MAP.stopG.findIndex(G=>G.ps.some(x=>[...x.rs].some(r=>r.n==='SKA1')&&/Lotnisko|Zabłocie/.test(x.name))),n=MAP.stopG[gi].ps.find(x=>[...x.rs].some(r=>r.n==='SKA1')).name;return openStopPop(n,'',{clientX:200,clientY:400},gi,true)});await p.waitForSelector('#mapPop .mb');await p.waitForTimeout(500);
  const fit=s=>p.evaluate(s=>[...document.querySelectorAll(s)].filter(e=>e.offsetWidth).map(e=>{const r=document.createRange();r.selectNodeContents(e);const t=r.getBoundingClientRect(),q=e.getBoundingClientRect();return [e.textContent,+t.width.toFixed(1),q.width]}).filter(x=>x[0].length>3),s);
  let f=await fit('#mapPop .mb');T(th+' tablica na mapie',f.length&&f.every(x=>x[1]<=x[2]-3),f.slice(0,3));await p.screenshot({path:`/tmp/t/hdpop_${th}.png`});
  await p.click('#mapPop .mr');await p.waitForSelector('.runPanel .mb,#mapTitle .mb',{state:'attached'});await p.waitForTimeout(1200);f=await fit('.runPanel .mb,#mapTitle .mb');T(th+' widok kursu',f.every(x=>x[1]<=x[2]-3),f);await p.screenshot({path:`/tmp/t/hdrun_${th}.png`});
  await p.goto('http://localhost:8765/?miasto=krk&x=1#sKrak%C3%B3w%20G%C5%82%C3%B3wny');await p.waitForSelector('.spNext .mb');await p.waitForTimeout(500);f=await fit('.spNext .mb');T(th+' strona przystanku',f.length&&f.every(x=>x[1]<=x[2]-3),f.slice(0,2));await p.screenshot({path:`/tmp/t/hdsp_${th}.png`});await c.close()};
 await Promise.all(['light','dark'].map(run));T('błędy strony',!E.length,E);await b.close();console.log('niezaliczone:',bad)})();

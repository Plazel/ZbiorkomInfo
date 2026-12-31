/* śledzony kurs bez położenia użytkownika (kropka i strzałka), po zamknięciu kursu położenie wraca (wymaganie 31.12.2026)
   NODE_PATH=$(npm root -g) node t/bezmnie.js; serwer :8765; VP=1440x900 – komputer */
const {chromium}=require('playwright');
(async()=>{const b=await chromium.launch();let bad=0;const T=(n,ok,x)=>{if(!ok)bad++;console.log(ok?'OK  ':'BŁĄD',n,JSON.stringify(x))};const E=[];
 const [w,h]=(process.env.VP||'390x844').split('x').map(Number),tel=w<700;
 const c=await b.newContext({viewport:{width:w,height:h},isMobile:tel,hasTouch:tel,timezoneId:'Europe/Warsaw'});
 await c.addInitScript(()=>{let n=0;const p=()=>({coords:{latitude:50.0665+(n++%5)*1e-4,longitude:19.9450,accuracy:10,heading:null,speed:0},timestamp:Date.now()});
  navigator.geolocation.getCurrentPosition=f=>setTimeout(()=>f(p()),50);navigator.geolocation.watchPosition=f=>{setInterval(()=>f(p()),300);return 1};
  setInterval(()=>dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute',{alpha:n*7%360,beta:10,gamma:0,absolute:true})),100)});
 const p=await c.newPage();p.setDefaultTimeout(50000);p.on('pageerror',e=>E.push(e.message));
 await p.goto('http://localhost:8765/?miasto=krk#mapa');await p.waitForFunction(()=>typeof MAP!=='undefined'&&MAP.me&&document.querySelector('#mapMe path')&&!document.getElementById('mapMeA').hidden);
 const M=()=>p.evaluate(()=>({kropka:!!document.querySelector('#mapMe path'),strzalka:!document.getElementById('mapMeA').hidden,kurs:!!RUN.d}));
 T('mapa – położenie widać',(x=>x.kropka&&x.strzalka)(await M()),await M());
 await p.evaluate(()=>{const gi=MAP.stopG.findIndex(G=>G.ps.some(x=>/^Rondo Mogilskie/.test(x.name)));openStopPop(MAP.stopG[gi].ps[0].name,'',{clientX:200,clientY:400},gi,true)});
 await p.waitForSelector('#mapPop .mr');await p.click('#mapPop .mr');await p.waitForFunction(()=>RUN.d);
 let ile=0;for(let i=0;i<12;i++){await p.waitForTimeout(250);const m=await M();if(m.kropka||m.strzalka)ile++}
 T('kurs – bez położenia (12 prób)',!ile,{ile,...await M()});await p.screenshot({path:`/tmp/t/bezmnie_${w}.png`});
 await p.evaluate(()=>runExit());await p.waitForTimeout(1800);const x=await M();T('po zamknięciu wraca',x.kropka&&x.strzalka&&!x.kurs,x);
 T('błędy strony',!E.length,E);await b.close();console.log('niezaliczone:',bad)})();

/* strzałka kierunku przy położeniu: opóźnienie, skoki i drżenie przy odczytach kompasu 60/s (P=port, CPU=4 – wolniejszy telefon)
   „opozn_ms” – za ile strzałka powtarza ruch telefonu (obrót 120°/s), „ustal_ms” – po nagłym obrocie o 90° do 5° od celu, „krok” – największy skok przy powolnym obrocie 6°/s,
   „drzenie” – ruch strzałki przy odczytach drżących ±1°, „przechyl” – największy skok kierunku przy podnoszeniu telefonu (z przechyłem w bok), „poziomo” – telefon w poziomie */
const {chromium}=require('playwright');const P=process.env.P||8765;(async()=>{const b=await chromium.launch();
const c=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
await c.addInitScript(()=>{const p={coords:{latitude:54.3553,longitude:18.6440,accuracy:10,heading:null,speed:0},timestamp:0};navigator.geolocation.getCurrentPosition=f=>setTimeout(()=>f(p),50);navigator.geolocation.watchPosition=f=>{setTimeout(()=>f(p),100);return 1}});
const p=await c.newPage(),er=[];p.on('pageerror',e=>er.push(e.message));p.setDefaultTimeout(60000);await p.goto(`http://localhost:${P}/?miasto=gda#mapa`);await p.waitForFunction(()=>typeof MAP!=='undefined'&&MAP.me&&document.querySelector('#mapMe path'));await p.waitForTimeout(2500);
if(process.env.CPU)await(await c.newCDPSession(p)).send('Emulation.setCPUThrottlingRate',{rate:+process.env.CPU});
const r=await p.evaluate(async()=>{const el=document.querySelector('#mapMeA i'),ang=()=>{const m=new DOMMatrix(getComputedStyle(el).transform);return Math.atan2(m.b,m.a)*180/Math.PI},df=(a,b)=>((a-b)%360+540)%360-180;
 const ev=(h,be=20,ga=0)=>dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute',{alpha:((360-h)%360+360)%360,beta:be,gamma:ga,absolute:true}));
 const run=(ms,f)=>new Promise(R=>{const t0=performance.now(),L=[];const s=()=>{const t=performance.now()-t0;const q=f(t);L.push([t,ang(),q]);t<ms?requestAnimationFrame(s):R(L)};requestAnimationFrame(s)});
 const o={};ev(0);await new Promise(r=>setTimeout(r,600));
 let L=await run(2000,t=>{const h=.12*t;ev(h);return h});const T=L.filter(x=>x[0]>700);o.opozn_ms=Math.round(T.reduce((s,x)=>s+df(x[2],x[1]),0)/T.length/.12);o.klatka_ms=Math.round(2000/L.length);
 ev(0);await new Promise(r=>setTimeout(r,800));L=await run(1200,t=>{ev(90);return 90});o.ustal_ms=Math.round((L.find(x=>Math.abs(df(90,x[1]))<5)||[9999])[0]);
 L=await run(2500,t=>{const h=90+.006*t;ev(h);return h});o.krok=+Math.max(...L.slice(5).map((x,i)=>Math.abs(df(x[1],L[i+4][1])))).toFixed(2);
 ev(100);await new Promise(r=>setTimeout(r,800));L=await run(2000,t=>{ev(100+(Math.random()*2-1));return 100});const Z=L.slice(20).map(x=>df(x[1],100));o.drzenie=+(Math.max(...Z)-Math.min(...Z)).toFixed(2);
 /* kierunek wyliczony (bez wygładzania) dla telefonu podnoszonego od 0 do 90° z przechyłem w bok 20° */
 let w=0,pr=null;for(let be=0;be<=90;be+=.5){ev(0,be,20);const h=HD.h;if(pr!=null)w=Math.max(w,Math.abs(df(h,pr)));pr=h}o.przechyl=+w.toFixed(1);
 const O=screen.orientation;Object.defineProperty(screen,'orientation',{configurable:true,value:{angle:90}});dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute',{alpha:0,beta:0,gamma:-1,absolute:true}));const a=HD.h;dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute',{alpha:0,beta:0,gamma:-89,absolute:true}));o.poziomo=[a,HD.h].map(Math.round);
 return o});
console.log(JSON.stringify(r),er);await b.close()})()

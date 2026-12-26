// Zaznaczanie dużych zestawów linii (t/zoom/zsel.js), telefon 390×844 DPR 3, procesor 4× wolniejszy (wątek roboczy nie jest spowalniany – na prawdziwym telefonie linie pojawią się później):
// 1) po dotknięciu przystanku – kiedy są linie i jakie jest najdłuższe zadanie głównego wątku (duże zestawy liczy wątek roboczy – powinno być < 100 ms);
// 2) zmiana zaznaczenia klatka po klatce – poprzednie linie i przystanki zostają do narysowania nowych (żadnej pustej klatki);
// 3) przeglądarka bez wątków roboczych – linie i przystanki i tak są. PORT – port serwera (domyślnie 8765)
const {chromium}=require('playwright');const U='http://localhost:'+(process.env.PORT||8765)+'/?miasto=';let zle=0;const mow=(ok,...a)=>{if(!ok)zle++;console.log(ok?'OK  ':'ŹLE ',...a)};
const gotowa=p=>p.waitForFunction(()=>{try{return MAP.drawn&&!document.documentElement.classList.contains('booting')}catch(e){return false}});
const SEL=()=>{window.zazn=S=>{MAP.stopHL=S;MAP.hl.clear();MAP.labels.filter(q=>q.name===S).forEach(X=>X.lines.forEach(i=>MAP.hl.add(i)));applyHL();renderLabels()};window.stan=()=>[[...document.querySelectorAll('#mapLines path')].filter(e=>(e.getAttribute('d')||'').length>3).length,document.querySelectorAll('#mapLabels>g').length]};
(async()=>{const b=await chromium.launch(),E=[];
 for(const [c,S,w] of [['poz','Rondo Kaponiera',40],['km','Krynica Zdrojowa - Bank',30],['gda','Brama Wyżynna',40]]){
  const p=await b.newPage({viewport:{width:390,height:844},deviceScaleFactor:3,hasTouch:true,isMobile:true});p.on('pageerror',e=>E.push(c+' '+e.message));
  await p.addInitScript(()=>{window.LT=[];new PerformanceObserver(l=>l.getEntries().forEach(e=>LT.push([e.startTime,e.duration]))).observe({type:'longtask'})});
  await p.goto(U+c+'#mapa');await gotowa(p);await p.waitForTimeout(2000);await p.evaluate(SEL);const C=await p.context().newCDPSession(p);await C.send('Emulation.setCPUThrottlingRate',{rate:4});
  for(let n=0;n<2;n++){const r=await p.evaluate(async([S,w])=>{const L=MAP.labels.find(q=>q.name===S),[W,H]=mapSvgWH();MAP.hl.clear();MAP.stopHL=null;applyHL();MAP.vb={x:L.x-w/2,y:L.y-w*H/W/2,w,h:w*H/W};applyVB();renderLabels();await new Promise(r=>setTimeout(r,900));
    LT.length=0;const t=performance.now();zazn(S);let g=0;while(!g&&performance.now()-t<9000){await new Promise(r=>requestAnimationFrame(r));if(MAP.par&&MAP.par.G&&Math.abs(unitsPerPx()/MAP.par.G.k-1)<2e-4&&stan()[0])g=performance.now()-t}
    await new Promise(r=>setTimeout(r,300));return [Math.round(g),Math.round(Math.max(0,...LT.filter(q=>q[0]>=t-5).map(q=>q[1])))]},[S,w*(1+n*.02)]);mow(r[0]&&r[1]<150,c,S,`linie po ${r[0]} ms, najdłuższe zadanie ${r[1]} ms`)}
  const F=await p.evaluate(async S=>{const inny=MAP.labels.filter(q=>q.name!==S&&q.lines&&[...q.lines].length>5).sort((a,b)=>{const L=MAP.labels.find(q=>q.name===S);return Math.hypot(a.x-L.x,a.y-L.y)-Math.hypot(b.x-L.x,b.y-L.y)})[0].name,o=[];
   for(const n of [inny,S]){zazn(n);const t=performance.now();let m0=1e9,m1=1e9;while(performance.now()-t<1200){await new Promise(r=>requestAnimationFrame(r));const [a,b]=stan();m0=Math.min(m0,a);m1=Math.min(m1,b)}o.push([n,m0,m1])}return o},S);
  F.forEach(q=>mow(q[1]>0&&q[2]>0,c,'zmiana na',q[0],`– najmniej linii w klatce ${q[1]}, najmniej przystanków ${q[2]}`));await p.close()}
 const p=await b.newPage();p.on('pageerror',e=>E.push('bez wątku '+e.message));await p.addInitScript(()=>{window.Worker=function(){throw new Error('brak')}});await p.goto(U+'km#mapa');await gotowa(p);await p.waitForTimeout(800);await p.evaluate(SEL);
 const r=await p.evaluate(async()=>{zazn('Krynica Zdrojowa - Bank');await new Promise(r=>setTimeout(r,600));return stan()});mow(r[0]>0&&r[1]>0,'bez wątku roboczego: linie, przystanki',r);
 mow(!E.length,'błędy strony',E);console.log('niezaliczone:',zle);await b.close()})();

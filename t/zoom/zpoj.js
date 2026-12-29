// Pojazdy na płótnie (moduł VH) w działaniu i płynność przejścia kropka → małe koło → pełne koło z numerem (t/zoom/zpoj.js). V=tel|kom; zrzuty /tmp/t/zp_*.png. Każdy krok OK/BŁĄD.
// wymiary – vhGeo bez skoków; obraz – różnica między kolejnymi skalami (co 1 %) bez pojedynczych skoków; położenie = SVG (także na obróconej mapie); klik, skupisko, kurs i powrót;
// zaznaczone linie; kolory opóźnień; wygaszanie; wyszukany pojazd; motyw; przejazd po odświeżeniu
const {open}=require('./common.js');const V=process.env.V||'tel',tel=V==='tel';
(async()=>{const {b,p,errs}=await open({q:'?miasto=gda',tileDelay:0,...(tel?{vp:{width:390,height:844},dpr:2,touch:true}:{})});let bad=0;
 const T=(n,ok,x)=>{if(!ok)bad++;console.log(ok?'OK  ':'BŁĄD',n,x===undefined?'':JSON.stringify(x))},W=ms=>p.waitForTimeout(ms),S=n=>p.screenshot({path:`/tmp/t/zp_${V}_${n}.png`});
 await p.evaluate(()=>{window.vehTick=async()=>{};
  window.CV=()=>VH.in1?SC.cv:VH.cv;window.box=(x,y,r)=>{const c=CV();if(!c||!c.width)return null;const E=c.width/VH.W;return c.getContext('2d').getImageData(Math.round((x-r)*E),Math.round((y-r)*E),Math.round(2*r*E),Math.round(2*r*E))};
  window.go=(k,x,y)=>{const [w,h]=mapSvgWH();MAP.vb={x:x-w*k/2,y:y-h*k/2,w:w*k,h:h*k};applyVB();renderLabels()};
  window.ve=(id,r,X,Y,ang,dl)=>({v:{id,rid:r.id,line:r.n,lat:-Y/1000,lon:X/(1000*Math.cos(54.45*Math.PI/180)),label:id,head:'Test'},r,ang,dl:dl||0,an:null,X,Y});
  window.R=n=>MAP.routes.find(r=>r.n===n);const G=MAP.stopG.find(g=>g.name==='Brama Wyżynna');window.O=[G.x,G.y];
  window.set=L=>{VEH.list=L;drawVehs()}});
 /* 1. wymiary symbolu – ciągłe */
 {const r=await p.evaluate(()=>{let mx=0,at='',nan=0,P=null;for(let k=.3;k>.004;k/=1.005){const g=vhGeo(k),q={R:g.R,wo:g.wo,na:g.na*10,tip:g.tip,base:g.base,hf:g.hf,as:g.as,a:g.a*10,ba:g.ba*6};for(const n in q){if(!isFinite(q[n]))nan++;if(P&&Math.abs(q[n]-P[n])>mx){mx=Math.abs(q[n]-P[n]);at=n+' '+k.toFixed(4)}}P=q}return {skok_px:+mx.toFixed(2),gdzie:at,nan}});T('wymiary bez skoków (skala co 0,5 %)',!r.nan&&r.skok_px<.6,r)}
 /* 2. obraz – różnica kolejnych klatek (skala co 1 %) */
 {const r=await p.evaluate(async()=>{vehMode(true);const out=[];set([ve('a',R('11'),O[0],O[1],200),ve('b',R('112'),O[0]+1e-9,O[1],null)]);VH.al=1;
   for(const L of [['tramwaj','11',200],['autobus','112',20],['nocny','N1',null]]){const D=[];let A=null,kk=0;set([ve('a',R(L[1])||R('111'),O[0],O[1],L[2])]);
    for(let k=.22;k>.016;k/=1.01){const [w,h]=mapSvgWH();MAP.vb={x:O[0]-w*k/2,y:O[1]-h*k/2,w:w*k,h:h*k};MAP.vbS={...MAP.vb};VH.L=VEH.list;VH.fl=null;VH.al=1;
     /* (same pojazdy: osobne płótno) */const c=scNew(200,120);const x=c.getContext('2d');const v=scView();VH.E=1.5;vhSz();VH.W=200/1.5;VH.H=120/1.5;v.W=VH.W/2;v.H=VH.H/2;vhPaint(x,v,{now:performance.now(),mov:false,sig:'x'});VH.sig='';
     const d=x.getImageData(0,0,200,120).data;if(A){let s=0;for(let i=0;i<d.length;i++)s+=Math.abs(d[i]-A[i]);D.push([s/255,k])}A=d}
    const S=D.map(q=>q[0]).sort((a,b)=>a-b),m=D.reduce((a,q)=>q[0]>a[0]?q:a);out.push({co:L[0],mediana:+S[S.length>>1].toFixed(0),p95:+S[Math.floor(S.length*.95)].toFixed(0),max:+m[0].toFixed(0),przy:+m[1].toFixed(4)})}
   vhSz();MAP.vbS={...MAP.vb};return out});T('obraz bez skoków',r.every(q=>q.mediana>0&&q.max<3*q.p95),r)}
 /* 3. położenie = SVG, także na obróconej mapie; symbol prosto */
 for(const rot of [0,50,180]){const r=await p.evaluate(async rot=>{setMapRot(rot);set([ve('a',R('11'),O[0],O[1],null)]);go(.02,...O);await new Promise(r=>setTimeout(r,700));const q=vhList()[0],M=document.getElementById('mapSvg').getScreenCTM(),A=document.querySelector('.mapArea').getBoundingClientRect(),d=Math.hypot(M.a*O[0]+M.c*O[1]+M.e-A.left-q.x,M.b*O[0]+M.d*O[1]+M.f-A.top-q.y);
    const g=box(q.x,q.y,9),E=CV().width/VH.W;/* cyfry „11” w kole – białe kolumny; prosto = więcej bieli w pionie niż w poziomie */let mx=0,my=0;for(let i=0;i<g.width;i++){let a=0,b=0;for(let j=0;j<g.height;j++){const w=(x,y)=>{const o=4*(y*g.width+x);return g.data[o]>200&&g.data[o+1]>200&&g.data[o+2]>200&&g.data[o+3]>200?1:0};a+=w(i,j);b+=w(j,i)}mx=Math.max(mx,a);my=Math.max(my,b)}
    return {blad_px:+d.toFixed(2),kol:+(mx/E).toFixed(1),wier:+(my/E).toFixed(1),in1:VH.in1}},rot);T('położenie i napis prosto, obrót '+rot,r.blad_px<.7&&r.kol>r.wier,r)}
 await p.evaluate(()=>setMapRot(0));
 /* 4. zrzuty: sieć pojazdów w kilku skalach */
 await p.evaluate(()=>{const L=[],Q=MAP.routes.filter(r=>r.t!=='rail');for(let i=0;i<220;i++){const r=Q[i*7%Q.length],g=MAP.data.routes[r.id],c=g&&g.g&&g.g[0];if(!c)continue;const q=c[(i*37)%c.length];L.push(ve('v'+i,r,q[0],q[1],i*47%360,[-120,0,150,400,900][i%5]))}window.NET=L;set(L)});
 for(const k of [.17,.14,.1,.04,.02]){await p.evaluate(k=>go(k,...O),k);await W(700);await S('skala_'+k)}
 {const r=await p.evaluate(()=>{const n=vhList().length,A=mapSvgWH();return {n,jest:vhList().filter(q=>{if(q.x<8||q.y<8||q.x>A[0]-8||q.y>A[1]-8)return false;const d=box(q.x,q.y,4);let a=0;for(let i=3;i<d.data.length;i+=4)a+=d.data[i];return a/(d.data.length/4)<200}).length}});T('każdy pojazd narysowany',r.n>3&&!r.jest,r)}
 /* 5. motyw ciemny i kolory opóźnień */
 await p.evaluate(()=>document.documentElement.dataset.theme='dark');await W(700);await S('ciemny');await p.evaluate(()=>{const s=document.getElementById('mapDlSw');s.checked=!s.checked;s.dispatchEvent(new Event('change',{bubbles:true}))});await W(500);
 {const r=await p.evaluate(()=>({tryb:!!vehDlMode(),kolory:new Set(vhList().map(q=>q.it.st.bg)).size,pojazdow:vhList().length}));T('kolory opóźnień',r.tryb&&r.kolory>1&&r.kolory<8,r)}await S('opoznienia');
 await p.evaluate(()=>{const s=document.getElementById('mapDlSw');s.checked=!s.checked;s.dispatchEvent(new Event('change',{bubbles:true}));document.documentElement.dataset.theme='light'});await W(600);
 /* 5b. numer brygady: tylko przy „Dla nerdów”; obok koła, po przeciwnej stronie niż strzałka */
 {const r=await p.evaluate(async()=>{const w=ms=>new Promise(r=>setTimeout(r,ms)),biel=(x,y)=>{const d=box(x,y,5).data;let n=0;for(let i=0;i<d.length;i+=4)if(d[i]>245&&d[i+1]>245&&d[i+2]>245&&d[i+3]>250)n++;return +(n/(d.length/4)).toFixed(2)};go(.02,...O);const A=ve('a',R('11'),O[0],O[1],180),B=ve('b',R('112'),O[0]+3,O[1],0);A.v.brig='11/03';B.v.brig='014';const o=[];
    for(const [t,b] of [[false,true],[true,false],[true,true]]){store.set('ztm.tools',t);store.set('ztm.vehBrig',b);set([A,B]);await w(400);const q=vhList();o.push([biel(q[0].x+18,q[0].y-5),biel(q[1].x-18,q[1].y-5)])}store.set('ztm.tools',false);store.set('ztm.vehBrig',false);return {o,nr:[vehBr(A.v),vehBr(B.v),vehBr({trip:{vehicleService:'006-10'}})]}});
  T('numer brygady',r.nr.join()==='3,14,10'&&r.o[2].every((x,i)=>x>.4&&r.o[0][i]<.4&&r.o[1][i]<.4),r)}
 {await p.evaluate(()=>{store.set('ztm.tools',true);store.set('ztm.vehBrig',true);NET.forEach((q,i)=>q.v.brig='x/'+(i%23+1));go(.02,...O);set(NET)});await W(500);await S('brygady');await p.evaluate(()=>{store.set('ztm.tools',false);store.set('ztm.vehBrig',false);drawVehs()})}
 /* 6. zaznaczona linia: tylko jej pojazdy, osobne płótno nad linią; po wyczyszczeniu znów wspólne */
 {const r=await p.evaluate(async()=>{const id=NET[0].r.id,w=ms=>new Promise(r=>setTimeout(r,ms));go(.1,...O);await w(400);const n0=vhList().length;MAP.hl.add(id);applyHL();drawVehs();await w(700);const a={n:VEH.list.length,widac:vhList().length,tylko:vhList().every(q=>q.it.r.id===id),osobne:!VH.in1&&VH.cv&&VH.cv.width>0&&VH.cv.style.display!=='none'};MAP.hl.clear();applyHL();drawVehs();await w(700);return {...a,po:vhList().length===n0,wspolne:VH.in1&&(!VH.cv||!VH.cv.width)}});T('zaznaczona linia',r.tylko&&r.osobne&&r.po&&r.wspolne,r)}
 /* 7. przejazd po odświeżeniu: położenie pośrednie, potem końcowe; bez zatrzymanej pętli */
 {const r=await p.evaluate(async()=>{const w=ms=>new Promise(r=>setTimeout(r,ms));go(.02,...O);const it=ve('a',R('11'),O[0],O[1],90);set([it]);await w(400);const x0=vhList()[0].x;it.X+=.5;it.an={f:[O[0],O[1]],t0:performance.now()};VH.anT=performance.now()+VEH_AN+50;vhSoon();await w(VEH_AN/2);const x1=vhList()[0].x;await w(VEH_AN);const x2=vhList()[0].x;let n=0;const f=vhPaint;window.vhPaint=function(){n++;return f.apply(this,arguments)};await w(500);window.vhPaint=f;return {x0:+x0.toFixed(1),x1:+x1.toFixed(1),x2:+x2.toFixed(1),rysowan_po:n}});T('przejazd po odświeżeniu',r.x1>r.x0+3&&r.x2>r.x1+3&&Math.abs(r.x2-r.x0-25)<1&&!r.rysowan_po,r)}
 /* 8. wyszukany pojazd – czerwony pierścień */
 {const r=await p.evaluate(async()=>{VEH.sel='a';drawVehs();await new Promise(r=>setTimeout(r,300));const q=vhList()[0],g=box(q.x,q.y,34);let n=0;for(let i=0;i<g.data.length;i+=4)if(g.data[i]>190&&g.data[i+1]<50&&g.data[i+2]<60)n++;VEH.sel=null;drawVehs();return n});T('wyszukany pojazd',r>150,r)}
 /* 9. klik: skupisko → okienko z wyborem; pojedynczy → widok kursu, bez klatki bez pojazdu; powrót */
 await p.evaluate(()=>{go(.02,...O);set([ve('a',R('11'),O[0],O[1],90),ve('b',R('112'),O[0]+.3,O[1],0),ve('c',R('3')||R('2'),O[0]-3,O[1]+4,180)])});await W(500);
 const at=id=>p.evaluate(id=>{const A=document.querySelector('.mapArea').getBoundingClientRect(),q=vhList().find(q=>q.it.v.id===id);return [A.left+q.x,A.top+q.y]},id);
 {const q=await at('a');tel?await p.touchscreen.tap(...q):await p.mouse.click(...q);await W(500);const n=await p.evaluate(()=>document.querySelectorAll('#vehPick button').length);await S('skupisko');T('skupisko',n===2,n);await p.keyboard.press('Escape');await W(200)}
 {const q=await at('c');await p.evaluate(()=>{window.LOG=[];const t0=performance.now();const f=()=>{const g=document.getElementById('mapVeh'),kp=!!VH.keep,c=CV();LOG.push([Math.round(performance.now()-t0),kp&&!!c&&c.style.display!=='none',!!g&&g.getBoundingClientRect().width>5,!!VEH.on,VH.al]);if(performance.now()-t0<3500)requestAnimationFrame(f)};f()});
  tel?await p.touchscreen.tap(...q):await p.mouse.click(...q);await W(3800);const r=await p.evaluate(()=>({kurs:!!RUN.d,linia:RUN.d&&RUN.d.r.n,puste:LOG.filter(l=>!l[1]&&!l[2]&&!(l[3]&&l[4]===1)).length,klatek:LOG.length,zostal:!!VH.keep}));T('pojazd → kurs, bez klatki bez pojazdu',r.kurs&&!r.puste&&!r.zostal,r);await S('kurs')}
 {await p.evaluate(()=>{runExit()});await W(1500);const r=await p.evaluate(()=>({on:VEH.on,kurs:!!RUN.d}));T('powrót do pojazdów',r.on&&!r.kurs,r)}
 /* 10. wyłączenie – płynne wygaszenie i puste płótno */
 {const r=await p.evaluate(async()=>{const w=ms=>new Promise(r=>setTimeout(r,ms));go(.1,...O);set(NET);await w(600);const f=()=>new Promise(r=>requestAnimationFrame(r)),a=[VH.al];vehMode(false);for(let i=0;i<4;i++){await f();a.push(+VH.al.toFixed(2))}await w(700);return {a,po:VH.al,in1:VH.in1,naz:scList().syms.length>10}});T('wygaszanie',r.a[0]===1&&r.a.some(x=>x>0&&x<1)&&!r.po&&!r.in1&&r.naz,r)}
 const er=errs.filter(e=>!/Failed to load|CORS|ERR_/.test(e));T('błędy strony',!er.length,er.slice(0,4));console.log('niezaliczone:',bad);await b.close()})();

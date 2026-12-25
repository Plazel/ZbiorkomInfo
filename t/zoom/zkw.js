// Płynne przejście kropek przystanków w kwadraty z ikoną (Mapa, między SYM_K0 a SYM_K1). NODE_PATH=$(npm root -g) node t/zoom/zkw.js [mobile]; C=miasto, ROT=kąt.
// W każdej klatce gestu (przybliżanie i oddalanie) mierzona wielkość symbolu na ekranie: „skok” = największa zmiana między klatkami względem zmiany skali; „puste” = klatki bez symboli.
// Położenia i wielkości z scList() (przystanki są na płótnie #mapStops). Na końcu porównanie obrazu w trakcie gestu i po zatrzymaniu (różnica pikseli) oraz dotknięcie kwadratu w połowie przejścia. Zrzuty: /tmp/t/zkw_*.png
const {open}=require('./common.js');const fs=require('fs');const {PNG}=require(process.env.PNGJS||'pngjs');
(async()=>{const mob=process.argv[2]==='mobile',C=process.env.C||'gda',pre='/tmp/t/zkw_'+C+(mob?'_m':'')+(process.env.ROT?'_r':'');fs.mkdirSync('/tmp/t',{recursive:true});
 const {b,p,errs}=await open({q:'?miasto='+C,tileDelay:0,...(mob?{vp:{width:390,height:844},dpr:3,touch:true}:{})});
 if(process.env.ROT)await p.evaluate(r=>setMapRot(+r),process.env.ROT);
 await p.evaluate(()=>{window.at=(k,rest)=>{const G=MAP.stopG.slice().sort((a,b)=>b.pri-a.pri)[0],[w,h]=mapSvgWH();MAP.vb={x:G.x-w*k/2,y:G.y-h*k/2,w:w*k,h:h*k};if(rest){applyVB();renderLabels()}else previewVB()};
  window.vis=()=>{const S=scList().syms;if(!S.length)return 0;/* (piksele płótna w miejscu symbolu – czy naprawdę narysowany) */const q=S.find(q=>q.x>30&&q.y>30&&q.x<SC.W-30&&q.y<SC.H-30);return q&&SC.cx.getImageData(q.x*SC.D*SC.q|0,q.y*SC.D*SC.q|0,1,1).data[3]>200?q.size:0}});
 for(const k of [.23,.19,.17,.15,.135,.125]){await p.evaluate(k=>at(k,true),k);await p.waitForTimeout(500);await p.screenshot({path:pre+'_'+k+'.png'})}
 const run=(a,z)=>p.evaluate(async([a,z])=>{at(a,true);await new Promise(r=>setTimeout(r,400));const S=[],T=[];const n=45;for(let i=0;i<=n;i++){const t=performance.now();at(a*Math.pow(z/a,i/n));T.push(performance.now()-t);await new Promise(r=>requestAnimationFrame(r));S.push(vis())}
   await new Promise(r=>setTimeout(r,700));S.push(vis());let m=0;for(let i=1;i<S.length;i++)m=Math.max(m,Math.abs(S[i]-S[i-1]));return {skok_px:+m.toFixed(2),puste:S.filter(x=>!x).length,js_max:+Math.max(...T).toFixed(1),od:S[0],do:S[S.length-1],elementy:document.querySelectorAll('#mapSvg *').length}},[a,z]);
 console.log(C,'przyblizanie',JSON.stringify(await run(.28,.08)));console.log(C,'oddalanie',JSON.stringify(await run(.08,.28)));
 await p.evaluate(()=>{at(.16,true);clearTimeout(MAP.lvt);at(.128);clearTimeout(MAP.cmt)});await p.waitForTimeout(600);const A=PNG.sync.read(await p.screenshot({path:pre+'_przed.png'}));
 await p.evaluate(()=>{applyVB();renderLabels()});await p.waitForTimeout(600);const B=PNG.sync.read(await p.screenshot({path:pre+'_po.png'}));let n=0;for(let i=0;i<A.data.length;i+=4)if(Math.abs(A.data[i]-B.data[i])+Math.abs(A.data[i+1]-B.data[i+1])+Math.abs(A.data[i+2]-B.data[i+2])>90)n++;
 console.log('zamiana: rozne piksele %',(n*400/A.data.length).toFixed(3));
 await p.evaluate(()=>at(.145,true));await p.waitForTimeout(300);const q=await p.evaluate(()=>{const G=MAP.stopG.slice().sort((a,b)=>b.pri-a.pri)[0],M=document.getElementById('mapSvg').getScreenCTM();return [M.a*G.x+M.c*G.y+M.e,M.b*G.x+M.d*G.y+M.f,G.name]});
 await p.mouse.click(q[0],q[1]);await p.waitForTimeout(1200);console.log('dotkniecie',q[2],'->',await p.evaluate(()=>MAP.popAt&&MAP.popAt.name));
 console.log('bledy',errs.filter(e=>!/Failed to load/.test(e)));await b.close()})()

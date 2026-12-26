// Trasy po zamkniętych odcinkach: sieć dróg w wątku, podgląd pod kursorem, kliknięcie = podgląd, kolejka kliknięć, przeciąganie punktu, cofanie, zgodność po wyłączeniu.
// P=projekt.json LIBS=… node t/nm/zamkn.js   (SHOT=przedrostek zrzutów, CPU=4, BEZ=1 – brak pliku sieci dróg)
const {chromium}=require('playwright');const {nmPage}=require('./wsp.js');
(async()=>{const b=await chromium.launch();const {p,E,cdp}=await nmPage(b,{wait:1500});let bad=0;const ok=(n,v,x)=>{if(!v)bad++;console.log(v?'OK  ':'ŹLE ',n,x===undefined?'':JSON.stringify(x))},W=ms=>p.waitForTimeout(ms);
 const shot=n=>process.env.SHOT&&p.screenshot({path:process.env.SHOT+n+'.png'});
 let osrm=0;await p.route(/route\/v1\/driving/,q=>{osrm++;const c=q.request().url().match(/driving\/([^?]+)/)[1].split(';').map(x=>x.split(',').map(Number));q.fulfill({json:{code:'Ok',routes:[{geometry:{type:'LineString',coordinates:c}}]},headers:{'access-control-allow-origin':'*'}})});
 if(process.env.BEZ)await p.route(/roads_/,q=>q.fulfill({status:404,body:''}));
 if(process.env.CPU)await cdp.send('Emulation.setCPUThrottlingRate',{rate:+process.env.CPU});
 await p.evaluate(()=>{S.lines=[];S.stops=[];save();redraw();renderLines();window.__lt=[];new PerformanceObserver(l=>l.getEntries().forEach(e=>__lt.push(Math.round(e.duration)))).observe({entryTypes:['longtask']})});
 await p.evaluate(()=>newLine('bus'));await W(400);
 const t0=Date.now();await p.evaluate(()=>{if(!UI.ow)$('#owTr').click();document.querySelector('[data-m=draw]').click()});
 if(process.env.BEZ){await p.evaluate(()=>map.setView([54.35,18.62],16,{animate:false}));await W(500);const r=await p.evaluate(()=>map.getContainer().getBoundingClientRect().toJSON());await p.mouse.click(r.x+400,r.y+400);await W(500);await p.mouse.click(r.x+600,r.y+400);await W(3000);console.log(await p.evaluate(()=>[selLine().segs.length,busy,$('#status').textContent]),'osrm',osrm,'wyjątki',E);await b.close();return}
 await p.waitForFunction(()=>RN.ok);console.log('sieć gotowa po',Date.now()-t0,'ms; zacięcia',await p.evaluate(()=>__lt.splice(0)));
 // najdłuższa budowana droga połączona z siecią na obu końcach: klikamy przed nią i za nią
 const T=await p.evaluate(async()=>{const o=[];for(const c of RN.cl.filter(c=>c.l===0)){let L=0;for(let i=1;i<c.q.length;i++)L+=mdist(c.q[i-1],c.q[i]);if(L<150||L>600)continue;const a=c.q[0],z=c.q[c.q.length-1],r=await roadCall('route',{a,b:z,md:1,pa:1,pb:1}),r0=await roadCall('route',{a,b:z,md:0,pa:1,pb:1});if(r.pts&&r.cl>L*.95&&r0.pts&&r0.len>L*1.3)o.push({L:Math.round(L),ob:Math.round(r0.len),a,z,m:c.q[c.q.length>>1]})}o.sort((x,y)=>y.L-x.L);return o});ok('są zamknięte drogi z objazdem',T.length>0,T.slice(0,3).map(t=>[t.L,t.ob]));
 const XY=ll=>p.evaluate(ll=>{const r=map.getContainer().getBoundingClientRect(),c=map.latLngToContainerPoint(ll);return[r.x+c.x,r.y+c.y]},ll),st=()=>p.evaluate(()=>{const l=selLine();return{n:l.segs.length,wp:l.wp.length,busy,t:$('#status').textContent}}),pv=()=>p.evaluate(()=>RP.l.getLayers().filter(x=>x.getLatLngs).flatMap(x=>x.getLatLngs()).map(q=>q.map(c=>[+c.lat.toFixed(6),+c.lng.toFixed(6)])));
 const at=(x,y)=>p.waitForFunction(([x,y])=>{const r=map.getContainer().getBoundingClientRect(),c=RP.ll&&map.latLngToContainerPoint(RP.ll);return c&&Math.hypot(r.x+c.x-x,r.y+c.y-y)<1.5&&!RP.run&&!RP.next},[x,y]);
 const t=T[0];await p.evaluate(t=>map.fitBounds([t.a,t.z],{paddingTopLeft:[140,130],paddingBottomRight:[map.getSize().x-$('#side').getBoundingClientRect().left+100,150],animate:false}),t);await W(700);
 const A=await XY(t.a),Z=await XY(t.z),M=await XY(t.m);
 await p.mouse.move(A[0]+3,A[1]+3);await W(150);await p.mouse.click(A[0],A[1]);await p.waitForFunction(()=>selLine().wp.length===1);
 await p.mouse.move(M[0],M[1],{steps:4});await p.mouse.move(Z[0],Z[1],{steps:6});await at(Z[0],Z[1]);const v=await pv();await shot('1');ok('podgląd pod kursorem',v.length===1&&v[0].length>1,v.map(x=>x.length));
 await p.evaluate(()=>__lt.push('|'));let k0=Date.now();await p.mouse.click(Z[0],Z[1]);await p.waitForFunction(()=>selLine().segs.length===1&&!busy);console.log('kliknięcie → odcinek',Date.now()-k0,'ms');
 const g=await p.evaluate(()=>selLine().segs[0].pts.map(q=>q.map(c=>+c.toFixed(6))));ok('odcinek = podgląd',JSON.stringify(g)===JSON.stringify(v[0]),[g.length]);ok('po zamkniętej',/po zamkniętych/.test((await st()).t),(await st()).t);
 // szybkie kliknięcia: żadne nie przepada
 const pts=[[-60,-70],[-140,-40],[-220,60],[-300,90]];for(const d of pts)await p.mouse.click(Z[0]+d[0],Z[1]+d[1],{delay:0});await W(100);await p.waitForFunction(()=>!busy&&!DQ.length);await W(300);const s1=await st();ok('5 szybkich kliknięć = 5 odcinków',s1.n===5,s1);await shot('2');
 ok('ciągłość',await p.evaluate(()=>{const s=selLine().segs;return s.every((x,i)=>!i||mdist(s[i-1].pts[s[i-1].pts.length-1],x.pts[0])<1)}));
 await p.keyboard.press('Backspace');await W(300);ok('Backspace cofa odcinek, podgląd od nowego końca',(await st()).n===4&&(await pv()).length===1);
 // przeciąganie punktu z podglądem
 await p.evaluate(()=>document.querySelector('[data-m=edit]').click());await W(400);const h=await XY(await p.evaluate(()=>selLine().wp[2]));await p.mouse.move(h[0],h[1]);await p.mouse.down();for(let i=1;i<=10;i++){await p.mouse.move(h[0]-i*6,h[1]+i*5);await W(16)}await W(500);const e=await pv();await shot('3');await p.mouse.up();await W(500);
 const g2=await p.evaluate(()=>[1,2].map(i=>selLine().segs[i].pts.map(q=>q.map(c=>+c.toFixed(6)))));ok('przeciąganie: dwa odcinki jak w podglądzie',JSON.stringify(e)===JSON.stringify(g2),e.map(x=>x.length));ok('podgląd zniknął',(await pv()).length===0);
 // wyłączone: zwykłe trasowanie, bez podglądu i czerwonych dróg
 const o0=osrm;await p.evaluate(()=>{$('#owTr').click();document.querySelector('[data-m=draw]').click()});await p.mouse.move(M[0]+40,M[1]+90);await W(200);ok('wyłączone: bez podglądu i zamkniętych dróg',(await pv()).length===0&&await p.evaluate(()=>!map.hasLayer(closedL)));await p.mouse.click(M[0]+40,M[1]+90);await W(900);ok('wyłączone: OSRM',osrm>o0&&o0===0,[o0,osrm]);
 // przyciąganie wyłączone → włącza się razem z ignorowaniem
 ok('włącza przyciąganie',await p.evaluate(()=>{$('#strictTr').click();$('#owTr').click();return UI.strict&&UI.ow}));
 console.log('zacięcia',await p.evaluate(()=>__lt));
 // zmiana miasta: nowa sieć
 await p.evaluate(()=>{S.city='krynica';map.setView([49.421,20.959],15,{animate:false})});await p.waitForFunction(()=>RN.ok&&RN.k==='krynica');ok('zmiana miasta',true);
 console.log(bad?'BŁĘDÓW '+bad:'wszystko OK','| wyjątki:',E);await b.close()})()

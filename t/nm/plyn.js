// Płynność NetworkMakera na dużym projekcie i słabym procesorze: czas startu, przesuwanie, przybliżanie, wybór linii, ukrywanie, karta Przystanki, cofnij.
// python3 t/nm/projekt.py P.json 90; P=P.json [CPU=6] [VP=1440x900] [PROF=przybliżanie] [SHOT=zrzut.png] node t/nm/plyn.js
const {chromium}=require('playwright');const fs=require('fs');const {nmPage}=require('./wsp.js');
const slad=ev=>{const cnt={};ev.forEach(e=>{if(e.name==='UpdateLayoutTree'||e.name==='FunctionCall')cnt[e.pid+':'+e.tid]=(cnt[e.pid+':'+e.tid]||0)+1});const T=Object.entries(cnt).sort((a,b)=>b[1]-a[1])[0][0];
 const X=ev.filter(e=>e.ph==='X'&&e.pid+':'+e.tid===T).sort((a,b)=>a.ts-b.ts||b.dur-a.dur),st=[],self={},num={};X.forEach(e=>{e.s=e.dur||0;while(st.length&&st[st.length-1].ts+(st[st.length-1].dur||0)<=e.ts)st.pop();if(st.length)st[st.length-1].s-=e.dur||0;st.push(e)});
 X.forEach(e=>{self[e.name]=(self[e.name]||0)+e.s/1000;num[e.name]=(num[e.name]||0)+1});console.log(Object.entries(self).sort((a,b)=>b[1]-a[1]).slice(0,16).map(([k,v])=>'      '+v.toFixed(0).padStart(6)+' ms '+k+' ×'+num[k]).join('\n'))};
(async()=>{const b=await chromium.launch();const {p,E,cdp}=await nmPage(b);const CPU=+(process.env.CPU||6),PR=process.env.PROF||'',TRC=process.env.TR||'';   // TR=nazwa – ślad przeglądarki (układ, style, malowanie), czas własny zdarzeń głównego wątku
 const br=await b.newBrowserCDPSession();
 await p.evaluate(()=>{window.__lt=[];new PerformanceObserver(l=>l.getEntries().forEach(e=>__lt.push(Math.round(e.duration)))).observe({entryTypes:['longtask']})});
 await cdp.send('Emulation.setCPUThrottlingRate',{rate:CPU});
 const mark=async(n,f,ms=900)=>{const pr=PR&&n.includes(PR);if(pr){await cdp.send('Profiler.enable');await cdp.send('Profiler.setSamplingInterval',{interval:500});await cdp.send('Profiler.start')}
  await p.evaluate(()=>{__lt.length=0;window.__fr=[];let l=performance.now();window.__go=1;const k=()=>{const n=performance.now();__fr.push(n-l);l=n;if(__go)requestAnimationFrame(k)};requestAnimationFrame(k)});
  const tr=TRC&&n.includes(TRC),ev=[];if(tr){br.removeAllListeners('Tracing.dataCollected');br.on('Tracing.dataCollected',e=>ev.push(...e.value));await br.send('Tracing.start',{traceConfig:{includedCategories:['devtools.timeline','disabled-by-default-devtools.timeline','blink','cc']},transferMode:'ReportEvents'})}
  const t0=Date.now();await f();await p.waitForTimeout(ms);if(tr){const done=new Promise(r=>br.once('Tracing.tracingComplete',r));await br.send('Tracing.end');await done;slad(ev)}
  const r=await p.evaluate(()=>{__go=0;const f=__fr.slice().sort((a,b)=>a-b);return {klatek:f.length,mediana:+f[f.length>>1].toFixed(1),p95:+f[Math.floor(f.length*.95)].toFixed(0),max:Math.round(f[f.length-1]),dlugie:__lt.slice().sort((a,b)=>b-a).slice(0,6),suma:__lt.reduce((a,b)=>a+b,0)}});
  if(pr){const {profile}=await cdp.send('Profiler.stop');const by={},self={};const id=new Map(profile.nodes.map(n=>[n.id,n]));const dt=profile.timeDeltas;profile.samples.forEach((s,i)=>{self[s]=(self[s]||0)+dt[i]});
   for(const s in self){const n=id.get(+s),c=n.callFrame,k=c.functionName+' '+c.url.split('/').pop()+':'+(c.lineNumber+1);by[k]=(by[k]||0)+self[s]/1000}
   console.log(Object.entries(by).sort((a,b)=>b[1]-a[1]).slice(0,28).map(([k,v])=>'      '+v.toFixed(0)+' ms '+k).join('\n'))}
  console.log(n.padEnd(26),JSON.stringify(r),(Date.now()-t0-ms)+' ms')};
 const box=await p.evaluate(()=>{const r=document.querySelector('#map').getBoundingClientRect();return [r.left+r.width*.6,r.top+r.height*.5]});const [cx,cy]=box;
 const drag=async(dx,dy)=>{await p.mouse.move(cx,cy);await p.mouse.down();for(let i=1;i<=20;i++){await p.mouse.move(cx+dx*i/20,cy+dy*i/20);await p.waitForTimeout(12)}await p.mouse.up()};
 const only=process.env.O?new RegExp(process.env.O):/./;const M=(n,f,ms)=>only.test(n)?mark(n,f,ms):0;
 await M('przesuwanie',async()=>{await drag(-260,120);await drag(260,-120)});
 await M('przesuwanie daleko',async()=>{for(let i=0;i<3;i++)await drag(-420,0)});
 await M('przybliżanie kółkiem',async()=>{await p.mouse.move(cx,cy);for(let i=0;i<8;i++){await p.mouse.wheel(0,-120);await p.waitForTimeout(60)}},1500);
 await M('oddalanie kółkiem',async()=>{await p.mouse.move(cx,cy);for(let i=0;i<12;i++){await p.mouse.wheel(0,120);await p.waitForTimeout(60)}},1500);
 await M('zaznaczenie linii',async()=>{await p.evaluate(()=>{S.sel=S.lines[4].id;renderLines();redraw()})});
 await M('inna linia',async()=>{await p.evaluate(()=>{S.sel=S.lines[40].id;renderLines();redraw()})});
 await M('ruch myszy nad mapą',async()=>{for(let i=0;i<40;i++){await p.mouse.move(cx-200+i*10,cy-100+(i%7)*20);await p.waitForTimeout(16)}});
 await M('ukrycie linii',async()=>{await p.evaluate(()=>{S.lines[8].hidden=true;save();renderLines();redraw()})});
 await M('cofnij',async()=>{await p.evaluate(()=>{document.querySelector('#hUndo').click()})});
 await M('karta Przystanki',async()=>{await p.evaluate(()=>{[...document.querySelectorAll('.tabs button')].find(b=>/Przystanki/.test(b.textContent)).click()})});
 await M('szukanie przystanku',async()=>{const i=p.locator('#t2c input:visible, #p2 input:visible, .stf:visible').first();if(await i.count()){await i.pressSequentially('Dwor',{delay:60})}});
 await M('karta Linie',async()=>{await p.evaluate(()=>{[...document.querySelectorAll('.tabs button')].find(b=>/Linie/.test(b.textContent)).click()})});
 if(process.env.SHOT)await p.screenshot({path:process.env.SHOT});console.log('błędy',E);await b.close()})()

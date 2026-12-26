// Płynność przybliżania i oddalania (t/zoom/zfps.js): ciągły gest w czasie rzeczywistym (przybliżenie, chwila przerwy, oddalenie) – odstępy między klatkami,
// praca wątku głównego i rastra na klatkę, najdłuższe zadanie. S – sceny po przecinku (nic, przystanek, linia, tramwaje, pojazdy), V=tel|kom, C=miasto, CPU=mnożnik,
// PG=strona (np. kopia starej wersji), TOP=1 – najdroższe zdarzenia i funkcje, Z=krotność przybliżenia (domyślnie 14), K0 – skala początkowa [j./px]
const {chromium}=require('playwright');const fs=require('fs'),path=require('path');
const E=process.env,V=E.V||'tel',C=E.C||'gda',Z=+(E.Z||14);
const VP=V==='tel'?{viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true}:{viewport:{width:1440,height:900},deviceScaleFactor:+(E.DPR||1)};
(async()=>{const tile=fs.readFileSync(path.join(__dirname,'tile.png'));const b=await chromium.launch({args:['--enable-gpu-rasterization','--ignore-gpu-blocklist']});
 const run=async S=>{const ctx=await b.newContext({...VP,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
  await ctx.route(/cartocdn/,async r=>{await new Promise(s=>setTimeout(s,60));r.fulfill({status:200,contentType:'image/png',body:tile,headers:{'access-control-allow-origin':'*'}})});
  await ctx.route(/workers\.dev|allorigins|multimediagdansk|ztm\.gda|zbiorkom/,r=>r.abort());
  const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));
  await p.goto(`http://localhost:${E.PORT||8765}/${E.PG||''}?miasto=${C}#mapa`);await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(1500);
  const st=await p.evaluate(async([S,K0])=>{
    const G=MAP.stopG.slice().sort((a,b)=>b.pri-a.pri)[0];MAP.hl.clear();
    if(S==='przystanek'){MAP.stopHL=G.name;MAP.labels.filter(q=>q.name===G.name).forEach(X=>X.lines.forEach(i=>MAP.hl.add(i)))}
    if(S==='linia'){const r=MAP.routes.find(r=>r.t==='tram')||MAP.routes[0];MAP.hl.add(r.id)}
    if(S==='tramwaje')MAP.routes.filter(r=>r.t==='tram').forEach(r=>MAP.hl.add(r.id));
    if(S==='pojazdy'){window.vehTick=async()=>{};VEH.on=true}
    if(MAP.hl.size)applyHL();
    const [w,h]=mapSvgWH(),k=+K0||.17;window.P0=[G.x,G.y];MAP.vb={x:G.x-w*k/2,y:G.y-h*k/2,w:w*k,h:h*k};applyVB();renderLabels();
    if(S==='pojazdy'){const R=MAP.routes.filter(r=>r.t!=='rail'),L=[];for(let i=0;i<350;i++){const r=R[i%R.length],g=MAP.data.routes[r.id];const c=g&&g.g&&g.g[0];if(!c)continue;const q=c[(i*37)%c.length];L.push({id:'v'+i,r,q})}
      window.VT=L.length;try{const u=q=>[-q[1]/1000,q[0]/(1000*Math.cos(54.45*Math.PI/180))];VEH.list=L.map((o,i)=>{const [lat,lon]=u(o.q);return {v:{id:o.id,rid:o.r.id,line:o.r.n,lat,lon,delay:i%5*60,num:String(1000+i)},r:o.r,ang:i*13%360,dl:i%5,an:null}});drawVehs()}catch(e){window.VE=String(e)}}
    await new Promise(r=>setTimeout(r,1500));return {k:unitsPerPx(),hl:MAP.hl.size,G:G.name,veh:S!=='pojazdy'?0:typeof vhList==='function'?vhList().length:document.querySelectorAll('#mapVehs>*').length,ve:window.VE}},[S,E.K0]);
  if(E.PELNA)await p.evaluate(()=>Object.defineProperty(SC,'slow',{get:()=>false,set(){}}));   /* PELNA=1 – bez obniżania rozdzielczości płótna w ruchu */
  if(E.JS)await p.evaluate(E.JS);   /* JS=… – kod wykonany przed pomiarem (próby: wyłączenie części rysowania) */
  if(+E.CPU>1){const c=await ctx.newCDPSession(p);await c.send('Emulation.setCPUThrottlingRate',{rate:+E.CPU})}
  const file=`/tmp/t/zfps_${process.pid}_${S}.json`;await b.startTracing(p,{path:file,categories:['devtools.timeline','blink.user_timing','disabled-by-default-devtools.timeline',...(E.TOP?['disabled-by-default-v8.cpu_profiler']:[])]});
  const R=await p.evaluate(async Z=>{const D=1400,F=[];let last=0,ph='';const nx=()=>new Promise(r=>requestAnimationFrame(t=>{if(last&&ph)F.push([ph,t-last]);last=t;r(t)}));
    const go=async(n,z)=>{ph='';const t0=await nx();ph=n;let done=0;for(;;){const t=await nx(),u=Math.min(1,(t-t0)/D),e=u*u*(3-2*u);zoomMap(Math.pow(z,e-done),P0[0]+unitsPerPx()*30,P0[1]);done=e;if(u>=1)break}
      ph=n+'_koniec';const t1=performance.now();while(performance.now()-t1<700)await nx();ph=''};
    performance.mark('A');await go('in',1/Z);performance.mark('B');await go('out',Z);performance.mark('C');return F},Z);
  await b.stopTracing();const ev=JSON.parse(fs.readFileSync(file)).traceEvents;fs.unlinkSync(file);
  const q=(n)=>{const a=R.filter(x=>x[0]===n).map(x=>x[1]).sort((x,y)=>x-y);if(!a.length)return '-';const g=f=>a[Math.min(a.length-1,Math.floor(a.length*f))];return `kl.${a.length} śr ${(a.reduce((x,y)=>x+y,0)/a.length).toFixed(0)} p50 ${g(.5).toFixed(0)} p95 ${g(.95).toFixed(0)} max ${a[a.length-1].toFixed(0)}`};
  const N=R.filter(x=>x[0]==='in'||x[0]==='out').length,sum={};let lt=0,mx=0;const main=ev.find(e=>e.name==='FireAnimationFrame');
  for(const e of ev){if(e.ph!=='X'||!e.dur)continue;const d=e.dur/1000;if(main&&e.tid===main.tid&&e.pid===main.pid&&/RunTask/.test(e.name)){sum.main=(sum.main||0)+d;if(d>50)lt++;if(d>mx)mx=d}
    if(/^(FunctionCall|TimerFire|FireAnimationFrame|Layout|UpdateLayoutTree|PrePaint|Paint|Commit|Layerize|RasterTask|GPUTask|ParseHTML|Decode Image|ImageDecodeTask)$/.test(e.name))sum[e.name]=(sum[e.name]||0)+d}
  console.log(`${V} ${C} ${S} ${JSON.stringify(st)}\n  in: ${q('in')} | koniec: ${q('in_koniec')}\n  out: ${q('out')} | koniec: ${q('out_koniec')}\n  na klatkę: ${Object.entries(sum).sort((a,b)=>b[1]-a[1]).map(([k,v])=>k+' '+(v/N).toFixed(1)).join(', ')}; długie ${lt}, najdłuższe ${mx.toFixed(0)}  błędy ${errs.slice(0,3)}`);
  if(E.LONG&&main){const mk=n=>(ev.find(e=>e.name===n&&/user_timing/.test(e.cat))||{}).ts,A=mk('A'),MT=ev.filter(e=>e.ph==='X'&&e.tid===main.tid&&e.pid===main.pid&&e.dur);
    MT.filter(e=>e.name==='RunTask'&&e.dur>5e4).sort((a,b)=>b.dur-a.dur).slice(0,+E.LONG).sort((a,b)=>a.ts-b.ts).forEach(T=>{const K=MT.filter(e=>e!==T&&e.ts>=T.ts&&e.ts+e.dur<=T.ts+T.dur&&e.dur>2000&&!/RunTask|RunMicro|v8|V8|EvaluateScript/.test(e.name)).sort((a,b)=>b.dur-a.dur).slice(0,9);
      console.log('  @'+((T.ts-A)/1000).toFixed(0)+' '+(T.dur/1000).toFixed(0)+' ms: '+K.map(e=>e.name+' '+(e.dur/1000).toFixed(0)+(e.args&&e.args.elementCount!=null?'['+e.args.elementCount+' el]':'')+(e.args&&e.args.data&&e.args.data.functionName?'('+e.args.data.functionName+':'+e.args.data.lineNumber+')':'')).join(', '))})}
  if(E.TOP){const nodes=new Map(),self={};for(const e of ev){if(e.name!=='ProfileChunk')continue;const cp=e.args.data.cpuProfile||{};(cp.nodes||[]).forEach(n=>nodes.set(e.pid+':'+e.id+':'+n.id,n));(cp.samples||[]).forEach((s,i)=>{const n=nodes.get(e.pid+':'+e.id+':'+s);if(!n)return;const f=n.callFrame.functionName||'(anon) '+(n.callFrame.lineNumber||'');self[f]=(self[f]||0)+(e.args.data.timeDeltas||[])[i]/1000})}
    console.log('  JS: '+Object.entries(self).filter(x=>!/idle|program/.test(x[0])).sort((a,b)=>b[1]-a[1]).slice(0,16).map(([k,v])=>k+' '+v.toFixed(0)).join(', '))}
  await ctx.close()};
 for(const S of (E.S||'nic,przystanek,linia,tramwaje,pojazdy').split(','))await run(S);await b.close()})();

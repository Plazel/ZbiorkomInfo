// Miganie przy przybliżaniu/oddalaniu (t/zoom/zflick.js): nagranie klatek (screencast) w trakcie kilku ruchów kółkiem i gestu dwoma palcami,
// w każdej klatce liczba pikseli ciemnego tekstu nazw (kolor --fg) i kolorów symboli przystanków. Spadek > 40 % względem sąsiednich klatek = mignięcie.
// Wynik: liczba mignięć nazw i symboli. Argument: mobile (390×844 DPR 2, dotyk) albo desktop (1440×900, kółko).
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');const {PNG}=require(process.env.PNGJS||'pngjs');
(async()=>{const mode=process.argv[2]||'mobile',mob=mode==='mobile',tile=fs.readFileSync(path.join(__dirname,'tile.png'));
 const b=await chromium.launch();const ctx=await b.newContext({viewport:mob?{width:390,height:844}:{width:1440,height:900},deviceScaleFactor:mob?2:1,isMobile:mob,hasTouch:mob,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
 const TZ=process.env.TZ_DIR;await ctx.route(/cartocdn/,async r=>{await new Promise(z=>setTimeout(z,+(process.env.LAT||120)));let body=tile;if(TZ){const m=r.request().url().match(/\/(\d+)\/\d+\/\d+/);try{body=fs.readFileSync(path.join(TZ,m[1]+'.png'))}catch(e){}}r.fulfill({status:200,contentType:'image/png',body,headers:{'access-control-allow-origin':'*'}})});
 const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));
 await p.goto('http://localhost:'+(process.env.PORT||8765)+'/?miasto=gda#mapa');await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(2500);
 await p.evaluate(()=>{const [x,y]=proj(54.3530,18.6460);const s=.02,el=document.getElementById('mapRot'),bw=el.clientWidth,bh=el.clientHeight;MAP.vb={x:x-bw*s/2,y:y-bh*s/2,w:bw*s,h:bh*s};applyVB();renderLabels()});
 await p.evaluate(L=>{if(!L)return;L.split(',').forEach(i=>MAP.hl.add(i));applyHL();renderLabels()},process.env.LN||'');   /* LN=2,6,11 – z zaznaczonymi liniami */
 /* VE=1 – z włączonymi pojazdami (co drugi stoi, co drugi jedzie); „symbole” to wtedy piksele w kolorze pojazdów (#ff00c8) */
 if(process.env.VE)await p.evaluate(()=>{window.vehTick=async()=>{};const o=vehSty;window.vehSty=(it,on)=>({...o(it,on),bg:'#ff00c8',fg:'#fff'});VEH.on=true;const R=MAP.routes.filter(r=>r.t!=='rail'),v=MAP.vb,L=[];for(let i=0;i<60;i++){const X=v.x+v.w*(.5+.45*Math.sin(i*7.1)),Y=v.y+v.h*(.45+.4*Math.cos(i*3.7));L.push({v:{id:'v'+i,lat:-Y/1000,lon:X/(1000*Math.cos(54.45*Math.PI/180)),label:'x'},r:R[i*7%R.length],ang:i*47%360,dl:0,an:null})}VEH.list=L;drawVehs();
   setInterval(()=>{const t=performance.now();L.forEach((it,i)=>{if(i%2||it.X===undefined)return;it.an={f:[it.X,it.Y],t0:t};it.X+=.1});VH.anT=t+VEH_AN+40;vhSoon()},1700)});
 await p.waitForTimeout(2500);
 const c=await ctx.newCDPSession(p);const frames=[];c.on('Page.screencastFrame',async f=>{frames.push({t:f.metadata.timestamp,d:f.data});try{await c.send('Page.screencastFrameAck',{sessionId:f.sessionId})}catch(e){}});
 await c.send('Page.startScreencast',{format:'png',everyNthFrame:1});
 const box=await p.locator('#mapSvg').boundingBox();const cx=box.x+box.width/2,cy=box.y+box.height*.45;
 if(mob){const T=pts=>pts.map((q,i)=>({x:q[0],y:q[1],id:i}));
   for(const [a,z] of (process.env.BIG?[[60,330],[60,330],[330,60],[330,60],[330,60],[60,330]]:[[120,200],[200,120],[120,170],[170,120]])){await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:T([[cx-a/2,cy],[cx+a/2,cy]])});
     for(let i=1;i<=20;i++){const d=a+(z-a)*i/20;await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:T([[cx-d/2,cy],[cx+d/2,cy]])});await p.waitForTimeout(16)}
     await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(700)}}
 else{await p.mouse.move(cx,cy);const W=process.env.BIG?[-300,-300,-300,300,300,300,300,300,-300,-300]:[-100,-100,100,100,-100,100];for(const dy of W){await p.mouse.wheel(0,dy);await p.waitForTimeout(+(process.env.GAP||500))}}
 await p.waitForTimeout(800);await c.send('Page.stopScreencast');await p.waitForTimeout(300);frames.sort((x,y)=>x.t-y.t);   /* (nagranie oddaje czasem klatki w złej kolejności – pozorne mignięcia) */
 const fg=await p.evaluate(()=>{const e=document.querySelector('#mapLabels text.msn');return e?getComputedStyle(e).fill:scCss().n.fill});
 const [fr,fgc,fb]=fg.match(/\d+/g).map(Number);
 const S=process.env.VE?[[0xff,0,0xc8]]:[[0xd7,0x19,0x20],[0x2f,0x63,0xad],[0x1d,0x8a,0x3e]];
 const G=40,small=[];const res=frames.map(f=>{const png=PNG.sync.read(Buffer.from(f.d,'base64'));let t=0,s=0;const D=png.data;
   {const g=new Float64Array(G*G),n=new Float64Array(G*G);for(let y=0;y<png.height;y+=2)for(let x=0;x<png.width;x+=2){const i=(y*png.width+x)*4,k=Math.floor(y*G/png.height)*G+Math.floor(x*G/png.width);g[k]+=D[i]*.3+D[i+1]*.59+D[i+2]*.11;n[k]++}for(let k=0;k<G*G;k++)g[k]/=n[k]||1;small.push(g)}
   for(let i=0;i<D.length;i+=16){const r=D[i],g=D[i+1],bb=D[i+2];if(Math.abs(r-fr)<30&&Math.abs(g-fgc)<30&&Math.abs(bb-fb)<30)t++;for(const q of S)if(Math.abs(r-q[0])<14&&Math.abs(g-q[1])<14&&Math.abs(bb-q[2])<14){s++;break}}return {t,s}});
 const dips=k=>{let n=0;const at=[];for(let i=1;i<res.length-1;i++){const a=res[i-1][k],c2=res[i+1][k],v=res[i][k],ref=Math.min(a,c2);if(ref>50&&v<ref*.6){n++;at.push(i)}}return [n,at.slice(0,12)]};
 const dif=(a,b)=>{let m=0;for(let k=0;k<a.length;k++)m=Math.max(m,Math.abs(a[k]-b[k]));return m};const fl=[];for(let i=1;i<small.length-1;i++){const a=dif(small[i-1],small[i]),c2=dif(small[i],small[i+1]),e=dif(small[i-1],small[i+1]);if(a>25&&c2>25&&e<Math.min(a,c2)*.5)fl.push(i+':'+a.toFixed(0))}
 console.log('whole-frame flashes',fl.length,fl.slice(0,15).join(' '));
 if(process.env.SAVE){fs.mkdirSync('/tmp/t/zfl',{recursive:true});frames.forEach((f,i)=>fs.writeFileSync(`/tmp/t/zfl/${String(i).padStart(3,'0')}.png`,Buffer.from(f.d,'base64')))}
 {const md=k=>res.map(r=>r[k]).sort((x,y)=>x-y)[res.length>>1];console.log('mediana pikseli: nazwy',md('t'),'symbole',md('s'))}console.log(mode,'frames',frames.length,'names dips',JSON.stringify(dips('t')),'symbol dips',JSON.stringify(dips('s')),'errors',errs.slice(0,3));
 if(process.env.DUMP)console.log(res.map(r=>r.t+'/'+r.s).join(' '));await b.close()})();

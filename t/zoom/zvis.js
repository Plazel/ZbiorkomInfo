// Klatki przybliżania z kafelkami oznaczonymi poziomem (z i kolor) – widać, który poziom prześwituje (t/zoom/zvis.js)
// Kafelki: katalog TZ_DIR (domyślnie /tmp/t/tz) z plikami <z>.png – np. kwadraty 512 px w innym kolorze i z napisem „z<numer>” dla każdego poziomu.
const {chromium}=require('playwright');const fs=require('fs');
(async()=>{const out=process.env.OUT||'/tmp/t/zv';fs.rmSync(out,{recursive:true,force:true});fs.mkdirSync(out,{recursive:true});
 const b=await chromium.launch();const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:2,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
 await ctx.route(/cartocdn/,async r=>{const m=r.request().url().match(/\/(\d+)\/(\d+)\/(\d+)(@2x)?\.png/);await new Promise(s=>setTimeout(s,150+Math.random()*350));
   r.fulfill({status:200,contentType:'image/png',body:fs.readFileSync((process.env.TZ_DIR||'/tmp/t/tz')+'/'+m[1]+'.png'),headers:{'access-control-allow-origin':'*'}})});
 const p=await ctx.newPage();await p.goto('http://localhost:8765/?miasto=gda#mapa');await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(3000);
 const box=await p.locator('#mapSvg').boundingBox();const c=await ctx.newCDPSession(p);let n=0;
 c.on('Page.screencastFrame',f=>{fs.writeFileSync(`${out}/${String(n++).padStart(3,'0')}.jpg`,Buffer.from(f.data,'base64'));c.send('Page.screencastFrameAck',{sessionId:f.sessionId}).catch(()=>{})});
 await c.send('Page.startScreencast',{format:'jpeg',quality:70,maxWidth:390,maxHeight:844});
 const cx=box.x+box.width/2,cy=box.y+box.height*.45;
 const pinch=async(d0,d1,steps)=>{const tp=d=>[{x:cx-d/2,y:cy,id:0},{x:cx+d/2,y:cy,id:1}];await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:tp(d0)});
   for(let i=1;i<=steps;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:tp(d0+(d1-d0)*i/steps)});await p.waitForTimeout(16)}await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]})};
 await pinch(60,300,60);await p.waitForTimeout(900);await pinch(60,240,40);await p.waitForTimeout(900);
 // przesuwanie jednym palcem
 await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:cx,y:cy,id:0}]});for(let i=1;i<=40;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x:cx-i*6,y:cy-i*3,id:0}]});await p.waitForTimeout(16)}
 await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(900);
 await pinch(300,60,50);await p.waitForTimeout(1200);
 await c.send('Page.stopScreencast');console.log('frames',n);await b.close()})();

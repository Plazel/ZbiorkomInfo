// Kropka położenia: rozmiar na ekranie w każdej klatce przybliżania/oddalania (t/zoom/zme.js) – stały 22×22 px, okrągła
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');
(async()=>{const port=process.env.PORT||8765,tile=fs.readFileSync(path.join(__dirname,'tile.png'));
 const b=await chromium.launch();const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block',
   geolocation:{latitude:54.3520,longitude:18.6466},permissions:['geolocation']});
 await ctx.route(/cartocdn/,r=>r.fulfill({status:200,contentType:'image/png',body:tile,headers:{'access-control-allow-origin':'*'}}));
 const p=await ctx.newPage();await p.goto(`http://localhost:${port}/?miasto=gda#mapa`);await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});
 await p.tap('#mapMeBtn');await p.waitForFunction(()=>!!document.querySelector('#mapMe path,#mapMe circle'),null,{timeout:20000});await p.waitForTimeout(2500);
 const out=process.env.OUT||'/tmp/t/zme';fs.rmSync(out,{recursive:true,force:true});fs.mkdirSync(out,{recursive:true});let n=0;const cd=await ctx.newCDPSession(p);
 cd.on('Page.screencastFrame',f=>{fs.writeFileSync(`${out}/${String(n++).padStart(3,'0')}.png`,Buffer.from(f.data,'base64'));cd.send('Page.screencastFrameAck',{sessionId:f.sessionId}).catch(()=>{})});
 await cd.send('Page.startScreencast',{format:'png',maxWidth:1170,maxHeight:2532});
 const box=await p.locator('#mapSvg').boundingBox();const c=await ctx.newCDPSession(p);
 const m=await p.evaluate(()=>{const r=document.querySelector('#mapMe').getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]});const cx=m[0],cy=m[1];
 const pinch=async(d0,d1,steps)=>{const tp=d=>[{x:cx-d/2,y:cy,id:0},{x:cx+d/2,y:cy,id:1}];await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:tp(d0)});
   for(let i=1;i<=steps;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:tp(d0+(d1-d0)*i/steps)});await p.waitForTimeout(8)}await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]})};
 for(let i=0;i<3;i++){await pinch(60,340,15);await pinch(340,60,15)}
 await p.mouse.move(cx,cy);for(let i=0;i<12;i++){await p.mouse.wheel(0,i<6?-400:400);await p.waitForTimeout(30)}await p.waitForTimeout(800);
 await cd.send('Page.stopScreencast');fs.writeFileSync(out+'/c.json',JSON.stringify({cx,cy,dpr:3}));console.log('frames',n);
 await p.screenshot({path:'/tmp/t/zme.png',clip:{x:cx-40,y:cy-40,width:80,height:80}});await b.close()})();

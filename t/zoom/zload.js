// Czas do ostrego podkładu po geście: od końca szczypania do chwili, gdy bieżący poziom jest widoczny i pełny (t/zoom/zload.js)
// Atrapa sieci: kafelek 150–450 ms, najwyżej 6 naraz (jak jedno połączenie telefonu). PORT – serwer strony.
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');
(async()=>{const port=process.env.PORT||8765,tile=fs.readFileSync(path.join(__dirname,'tile.png'));
 const b=await chromium.launch();const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
 let act=0;const wait=[];const slot=()=>act<6?(act++,Promise.resolve()):new Promise(r=>wait.push(r));const free=()=>{const n=wait.shift();n?n():act--};
 await ctx.route(/cartocdn/,async r=>{await slot();await new Promise(s=>setTimeout(s,+(process.env.LAT||250)));free();r.fulfill({status:200,contentType:'image/png',body:tile,headers:{'access-control-allow-origin':'*'}})});
 const p=await ctx.newPage();await p.goto(`http://localhost:${port}/?miasto=gda#mapa`);await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});
 const ready=()=>p.evaluate(()=>{const C=TL.cur;if(!C||!C.vr||C.hid||!MAP.vbC||MAP.zAnim)return false;
   const el=document.getElementById('mapRot'),bw=el.clientWidth,bh=el.clientHeight,v=MAP.vb,sc=Math.max(v.w/bw,v.h/bh),ox=v.x-(bw*sc-v.w)/2,oy=v.y-(bh*sc-v.h)/2;
   let z=Math.max(2,Math.min(19,Math.round(Math.log2(360*PJC/(256*sc)))));const cnt=zz=>{const r=tlRange(zz,ox/PJC,(ox+bw*sc)/PJC,-oy/1000,-(oy+bh*sc)/1000,0);return (r[1]-r[0]+1)*(r[3]-r[2]+1)};while(z>2&&cnt(z)>120)z--;
   if(C.z!==z)return false;const [x0,x1,y0,y1]=C.vr;for(let x=x0;x<=x1;x++)for(let y=y0;y<=y1;y++){const t=C.t.get(x+'/'+y);if(!t||!t.ok)return false}return true});
 const until=async()=>{const t0=Date.now();while(!(await ready())){if(Date.now()-t0>15000)return 15000;await p.waitForTimeout(20)}return Date.now()-t0};
 console.log('first view',await until(),'ms');await p.waitForTimeout(1500);
 const box=await p.locator('#mapSvg').boundingBox();const c=await ctx.newCDPSession(p);const cx=box.x+box.width/2,cy=box.y+box.height*.45;
 const pinch=async(d0,d1,steps)=>{const tp=d=>[{x:cx-d/2,y:cy,id:0},{x:cx+d/2,y:cy,id:1}];await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:tp(d0)});
   for(let i=1;i<=steps;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:tp(d0+(d1-d0)*i/steps)});await p.waitForTimeout(16)}await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]})};
 const res=[];
 for(const [a,z] of JSON.parse(process.env.G||'[[60,180],[60,180],[180,60]]')){await pinch(a,z,30);res.push(await until());await p.waitForTimeout(400)}
 console.log('after gestures ms',res.join(' '),'| mean',Math.round(res.reduce((s,x)=>s+x,0)/res.length));await b.close()})();

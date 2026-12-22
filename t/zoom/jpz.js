const {chromium}=require('playwright');const fs=require('fs');const TILE=fs.readFileSync(__dirname+'/tile.png');
(async()=>{const b=await chromium.launch();const W=+(process.env.W||1300),H=+(process.env.H||850);const touch=W<600;
 const ctx=await b.newContext({viewport:{width:W,height:H},timezoneId:'Europe/Warsaw',serviceWorkers:'block',deviceScaleFactor:touch?3:1,isMobile:touch,hasTouch:touch});
 await ctx.route(/cartocdn|openstreetmap|geoportal|arcgisonline/,async r=>{await new Promise(s=>setTimeout(s,300));r.fulfill({status:200,contentType:'image/png',body:TILE,headers:{'access-control-allow-origin':'*'}})});
 const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push('PE '+e.message));p.on('console',m=>{if(m.type()==='error'&&!/TUNNEL|Failed to load/.test(m.text()))errs.push(m.text())});
 await p.goto('http://localhost:8765/?miasto=gda#polaczenia');await p.waitForFunction(()=>{try{return JP.open&&!!JP.vbC}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(2500);
 console.log('tiles on:',await p.evaluate(()=>JTL.on+' imgs='+document.querySelectorAll('#jpTiles img').length));
 await p.evaluate(()=>{window.__E=[];window.__C=[];window.__F=[];window.__LT=[];let last=performance.now();new PerformanceObserver(l=>l.getEntries().forEach(e=>__LT.push(Math.round(e.duration)))).observe({entryTypes:['longtask']});
  const chk=t=>{__F.push(t-last);last=t;const v=JP.vbC,m=document.getElementById('jpMap').getBoundingClientRect(),W=m.width,H=m.height,ox=v.cx-W*v.s/2,oy=v.cy-H*v.s/2;let worst=0;const R=[];
   for(const L of JTL.lv.values())for(const [k,tt] of L.t){if(!tt.ok||!tt.img.isConnected)continue;const i=k.indexOf('/'),x=+k.slice(0,i),y=+k.slice(i+1);const r=tt.img.getBoundingClientRect();R.push(r);
     const ex=m.left+(tLon(x,L.z)*PJC-ox)/v.s,ey=m.top+(-tLat(y,L.z)*1000-oy)/v.s;if(r.right<m.left||r.left>m.right||r.bottom<m.top||r.top>m.bottom)continue;worst=Math.max(worst,Math.abs(r.left-ex),Math.abs(r.top-ey))}
   let miss=0;for(let a=0;a<8;a++)for(let c=0;c<6;c++){const x=m.left+W*(a+.5)/8,y=m.top+H*(c+.5)/6;if(!R.some(r=>x>=r.left&&x<=r.right&&y>=r.top&&y<=r.bottom))miss++}
   __E.push(worst);(window.__S=window.__S||[]).push(v.s);__C.push(miss);requestAnimationFrame(chk)};requestAnimationFrame(chk)});
 const box=await p.locator('#jpMap').boundingBox();
 if(!touch){await p.mouse.move(box.x+box.width*.6,box.y+box.height*.4);
  for(let r=0;r<2;r++){for(let i=0;i<12;i++){await p.mouse.wheel(0,-100);await p.waitForTimeout(60)}await p.waitForTimeout(400);for(let i=0;i<12;i++){await p.mouse.wheel(0,100);await p.waitForTimeout(60)}await p.waitForTimeout(400)}}
 else{const c=await ctx.newCDPSession(p);const cx=box.x+box.width/2,cy=box.y+box.height/2;
  const pinch=async(d0,d1)=>{const tp=d=>[{x:cx-d/2,y:cy,id:0},{x:cx+d/2,y:cy,id:1}];await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:tp(d0)});for(let i=1;i<=25;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:tp(d0+(d1-d0)*i/25)});await p.waitForTimeout(16)}await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(300)};
  for(let r=0;r<3;r++)await pinch(50,240);for(let r=0;r<3;r++)await pinch(240,50)}
 await p.waitForTimeout(800);
 const R=await p.evaluate(()=>{const E=__E.slice().sort((a,b)=>a-b),F=__F.slice(2);return {frames:E.length,misMed:E[E.length>>1].toFixed(2),misMax:E[E.length-1].toFixed(2),uncovFrames:__C.filter(x=>x>0).length,maxFrame:Math.max(...F).toFixed(0),lt:__LT,s:JP.vb.s.toFixed(4),smin:Math.min(...__S).toFixed(4),smax:Math.max(...__S).toFixed(4)}});
 console.log(JSON.stringify(R));await p.screenshot({path:`/tmp/t/jp_${W}.png`});console.log('errors',errs);await b.close()})();

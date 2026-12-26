// Ustawienia mapy na telefonie: ⋮ → Ustawienia – panel widoczny (t/setmob.js)
const {chromium}=require('playwright');
(async()=>{const b=await chromium.launch();const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:2,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});
 const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));
 for(const h of (process.env.H||'#mapa,#odjazdy,').split(',')){
 await p.goto('about:blank');await p.goto('http://localhost:8765/?miasto=gda'+h);await p.waitForTimeout(4000);
 await p.tap('#topMore');await p.waitForTimeout(400);
 const st=await p.evaluate(()=>{const b=document.getElementById('setBtn'),r=b.getBoundingClientRect();return {vis:!!b.offsetParent,r:[r.x,r.y,r.width,r.height].map(Math.round),menu:!document.getElementById('topMoreMenu').hidden}});
 await p.tap('#setBtn').catch(e=>console.log('tap err',e.message.split('\n')[0]));await p.waitForTimeout(600);
 const r=await p.evaluate(()=>{const P=document.getElementById('setPanel'),R=P.getBoundingClientRect(),cs=getComputedStyle(P);const ctx=[...P.querySelectorAll('[data-ctx]')].filter(x=>!x.hidden).map(x=>x.dataset.ctx);
   const top=document.elementFromPoint(R.x+R.width/2,R.y+Math.min(40,R.height/2));return {hidden:P.hidden,rect:[R.x,R.y,R.width,R.height].map(Math.round),disp:cs.display,vis:cs.visibility,op:cs.opacity,z:cs.zIndex,ctx,top:top&&(top.id||top.className)}});
 console.log(h||'(home)',JSON.stringify(st),JSON.stringify(r));await p.screenshot({path:'/tmp/t/setmob'+(h.replace('#','')||'home')+'.png'})}
 console.log('errors',errs);await b.close()})();

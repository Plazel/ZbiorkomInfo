const {open}=require('./common');
const sel=(process.env.SEL||'').split(',').filter(Boolean);
(async()=>{const {b,p,errs}=await open({vp:{width:+(process.env.W||1440),height:+(process.env.H||900)},dpr:+(process.env.DPR||1)});
 for(const l of sel){await p.evaluate(id=>{const r=IDX.routes.find(r=>r.n===id&&r.c==='gda'||r.n===id);if(r){MAP.hl.add(r.id)}},l)}
 if(sel.length){await p.evaluate(()=>applyHL());await p.waitForTimeout(1500)}
 const box=await p.locator('#mapSvg').boundingBox();const cx=box.x+box.width*.55,cy=box.y+box.height*.5;
 await p.mouse.move(cx,cy);
 await p.evaluate(()=>{window.__F=[];window.__LT=[];let last=performance.now();const f=t=>{__F.push(t-last);last=t;window.__raf=requestAnimationFrame(f)};window.__raf=requestAnimationFrame(f);
   new PerformanceObserver(l=>l.getEntries().forEach(e=>__LT.push(Math.round(e.duration)))).observe({entryTypes:['longtask']})});
 const mode=process.env.MODE||'notch';
 if(mode==='notch'){for(let r=0;r<2;r++){for(let i=0;i<10;i++){await p.mouse.wheel(0,-100);await p.waitForTimeout(+(process.env.GAP||90))}await p.waitForTimeout(400);for(let i=0;i<10;i++){await p.mouse.wheel(0,100);await p.waitForTimeout(+(process.env.GAP||90))}await p.waitForTimeout(400)}}
 else{for(let r=0;r<2;r++){for(let i=0;i<60;i++){await p.mouse.wheel(0,-12);await p.waitForTimeout(16)}for(let i=0;i<60;i++){await p.mouse.wheel(0,12);await p.waitForTimeout(16)}}}
 await p.waitForTimeout(500);
 const R=await p.evaluate(()=>{cancelAnimationFrame(__raf);const F=__F.slice(2).sort((a,b)=>a-b);const q=x=>F[Math.floor(F.length*x)].toFixed(1);return {n:F.length,med:q(.5),p90:q(.9),p99:q(.99),max:F[F.length-1].toFixed(0),over33:F.filter(x=>x>33).length,over50:F.filter(x=>x>50).length,lt:__LT}});
 console.log(JSON.stringify(R));if(errs.filter(e=>!/TUNNEL/.test(e)).length)console.log(errs);await b.close()})();

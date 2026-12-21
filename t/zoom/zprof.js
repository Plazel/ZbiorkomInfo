const {open}=require('./common');
const sel=(process.env.SEL||'').split(',').filter(Boolean);
(async()=>{const {b,p,errs}=await open({vp:{width:+(process.env.W||1440),height:+(process.env.H||900)},dpr:+(process.env.DPR||1)});
 for(const l of sel){await p.evaluate(id=>{const r=IDX.routes.find(r=>r.n===id);if(r)MAP.hl.add(r.id)},l)}
 if(sel.length){await p.evaluate(()=>applyHL());await p.waitForTimeout(1500)}
 const box=await p.locator('#mapSvg').boundingBox();await p.mouse.move(box.x+box.width*.55,box.y+box.height*.5);
 await p.evaluate(()=>{window.__T={};for(const n of ['applyVB','renderLabels','previewVB','drawBase','updatePar','clipLines','drawVehs','symsZoom','parUnder','renderStopSyms','layoutHL','bmLabels','drawTiles','tlUpdate','tlPrune']){const f=window[n];if(typeof f!=='function')continue;window[n]=function(){const t=performance.now();try{return f.apply(this,arguments)}finally{const d=performance.now()-t;const o=__T[n]||(__T[n]={c:0,s:0,m:0});o.c++;o.s+=d;o.m=Math.max(o.m,d)}}}});
 for(let r=0;r<2;r++){for(let i=0;i<10;i++){await p.mouse.wheel(0,-100);await p.waitForTimeout(90)}await p.waitForTimeout(400);for(let i=0;i<10;i++){await p.mouse.wheel(0,100);await p.waitForTimeout(90)}await p.waitForTimeout(400)}
 console.log(await p.evaluate(()=>Object.entries(__T).map(([k,o])=>`${k}: n=${o.c} sum=${o.s.toFixed(0)} max=${o.m.toFixed(0)}`).join('\n')));await b.close()})();

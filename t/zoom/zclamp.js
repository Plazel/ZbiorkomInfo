const {open}=require('./common');
(async()=>{const {b,p}=await open({vp:{width:1200,height:800}});
 const box=await p.locator('#mapSvg').boundingBox();
 for(const [fx,fy] of [[.5,.5],[.9,.15]]){await p.evaluate(()=>{MAP.vb={...MAP.base};applyVB();renderLabels()});await p.waitForTimeout(400);
  await p.mouse.move(box.x+box.width*fx,box.y+box.height*fy);
  for(let i=0;i<14;i++){await p.mouse.wheel(0,100);await p.waitForTimeout(40)}
  // sample vb during, then after settle
  const before=await p.evaluate(()=>new Promise(r=>{const f=()=>{if(!MAP.zAnim)r({...MAP.vb});else requestAnimationFrame(f)};f()}));
  await p.waitForTimeout(600);const after=await p.evaluate(()=>({...MAP.vb}));
  console.log(fx,fy,'w before',before.w.toFixed(1),'after',after.w.toFixed(1),'cx shift',((after.x+after.w/2)-(before.x+before.w/2)).toFixed(1),'base w',(await p.evaluate(()=>MAP.base.w)).toFixed(1))}
 await b.close()})();

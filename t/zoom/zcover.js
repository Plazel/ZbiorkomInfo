const {open}=require('./common');
(async()=>{const touch=!!process.env.TOUCH;const {b,p,errs}=await open({vp:{width:+(process.env.W||1200),height:+(process.env.H||800)},dpr:+(process.env.DPR||1),tileDelay:+(process.env.TD||400),touch});
 const box=await p.locator('#mapSvg').boundingBox();
 await p.waitForTimeout(1500);
 await p.evaluate(()=>{window.__C=[];const area=document.querySelector('.mapArea').getBoundingClientRect();
  const chk=()=>{const R=[];document.querySelectorAll('#mapTiles img').forEach(i=>{const r=i.getBoundingClientRect();R.push(r)});let miss=0,tot=0;
   for(let a=0;a<10;a++)for(let c=0;c<8;c++){const x=area.left+area.width*(a+.5)/10,y=area.top+area.height*(c+.5)/8;tot++;if(!R.some(r=>x>=r.left&&x<=r.right&&y>=r.top&&y<=r.bottom))miss++}
   __C.push(miss/tot);(window.__S=window.__S||[]).push(unitsPerPx());requestAnimationFrame(chk)};requestAnimationFrame(chk)});
 if(!touch){await p.mouse.move(box.x+box.width*.7,box.y+box.height*.3);
  for(let r=0;r<2;r++){for(let i=0;i<12;i++){await p.mouse.wheel(0,-100);await p.waitForTimeout(50)}await p.waitForTimeout(300);for(let i=0;i<12;i++){await p.mouse.wheel(0,100);await p.waitForTimeout(50)}await p.waitForTimeout(300)}}
 else{const c=await p.context().newCDPSession(p);const cx=box.x+box.width/2,cy=box.y+box.height/2;
  const pinch=async(d0,d1,steps)=>{const tp=d=>[{x:cx-d/2,y:cy,id:0},{x:cx+d/2,y:cy,id:1}];await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:tp(d0)});
   for(let i=1;i<=steps;i++){await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:tp(d0+(d1-d0)*i/steps)});await p.waitForTimeout(16)}await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(300)};
  for(let r=0;r<3;r++){await pinch(60,300,30)}for(let r=0;r<3;r++){await pinch(300,60,30)}}
 await p.waitForTimeout(800);
 const C=await p.evaluate(()=>__C);const bad=C.filter(x=>x>0);console.log('s min',Math.min(...await p.evaluate(()=>__S)).toFixed(4),'s max',Math.max(...await p.evaluate(()=>__S)).toFixed(4));console.log('frames',C.length,'frames with uncovered base',bad.length,'max uncovered',(Math.max(0,...C)*100).toFixed(0)+'%','end',(C[C.length-1]*100).toFixed(0)+'%','scale',await p.evaluate(()=>unitsPerPx().toFixed(4)));
 console.log(errs.filter(e=>!/TUNNEL/.test(e)));await b.close()})();

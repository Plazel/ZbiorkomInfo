const {open}=require('./common');
(async()=>{const {b,p,errs}=await open({vp:{width:+(process.env.W||1200),height:+(process.env.H||800)},dpr:+(process.env.DPR||1),tileDelay:60});
 const box=await p.locator('#mapSvg').boundingBox();await p.mouse.move(box.x+box.width*.3,box.y+box.height*.6);
 await p.evaluate(()=>{window.__E=[];window.__J=[];let prevVB=null;
  const chk=()=>{const svg=document.getElementById('mapSvg'),M=svg.getScreenCTM();
   // max misalignment of visible tiles of the top (current) level
   let worst=0,n=0;for(const L of TL.lv.values()){for(const [k,t] of L.t){if(!t.ok||!t.img.isConnected)continue;const i=k.indexOf('/'),x=+k.slice(0,i),y=+k.slice(i+1),z=L.z;
     const X0=tLon(x,z)*PJC,Y0=-tLat(y,z)*1000;const r=t.img.getBoundingClientRect();const pt=new DOMPoint(X0,Y0).matrixTransform(M);
     if(r.right<0||r.left>innerWidth||r.bottom<0||r.top>innerHeight)continue;{const d=Math.max(Math.abs(r.left-pt.x),Math.abs(r.top-pt.y));if(d>2&&__J.length<8)__J.push({d:+d.toFixed(1),z,cur:L===TL.cur,tr:L.el.style.transform,anim:t.img.getAnimations().length,w:r.width.toFixed(1),exp:(((tLon(x+1,z)-tLon(x,z))*PJC)*M.a).toFixed(1),vb:svg.getAttribute("viewBox")});worst=Math.max(worst,d)};n++}}
   __E.push([worst,n]);requestAnimationFrame(chk)};requestAnimationFrame(chk)});
 const vbs=async()=>p.evaluate(()=>({...MAP.vb}));
 const res=[];
 for(let r=0;r<3;r++){for(let i=0;i<6;i++){await p.mouse.wheel(0,-100);await p.waitForTimeout(70)}
   const a=await p.evaluate(()=>new Promise(r=>{const f=()=>{if(!MAP.zAnim&&!MAP.raf)r({...MAP.vb});else requestAnimationFrame(f)};f()}));await p.waitForTimeout(500);const c=await vbs();res.push(Math.abs(a.x-c.x)+Math.abs(a.y-c.y)+Math.abs(a.w-c.w))}
 for(let i=0;i<10;i++){await p.mouse.wheel(0,100);await p.waitForTimeout(70)}await p.waitForTimeout(600);
 const E=await p.evaluate(()=>__E);const w=E.map(e=>e[0]).sort((a,b)=>a-b);
 console.log('settle jump (map units):',res.map(x=>x.toExponential(1)).join(' '),'| tile misalign px: median',w[w.length>>1].toFixed(2),'p99',w[Math.floor(w.length*.99)].toFixed(2),'max',w[w.length-1].toFixed(2),'frames',E.length,'levels',await p.evaluate(()=>TL.lv.size),'tilesDOM',await p.evaluate(()=>document.querySelectorAll('#mapTiles img').length));
 console.log(JSON.stringify(await p.evaluate(()=>__J),null,0));console.log(errs.filter(e=>!/TUNNEL/.test(e)));await b.close()})();

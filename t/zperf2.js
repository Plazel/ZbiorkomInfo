(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1000);document.querySelector('nav.rail [data-nav=map]').click();await W(3000);
const run=async(veh,K)=>{if(veh&&!VEH.on){document.querySelector('[data-mv=veh]').click();await W(4000)}if(!veh&&VEH.on){document.querySelector('[data-mv=veh]').click();await W(1500)}
 const b=MAP.base;const cx=b.x+b.w*.52,cy=b.y+b.h*.55;const sb=baseUPP();const [Wd,Hd]=mapSvgWH();const w=K*Wd,h=K*Hd;MAP.vb={x:cx-w/2,y:cy-h/2,w,h};applyVB();renderLabels();await W(1500);
 const n=VEH.list.length,nd=document.querySelectorAll('#mapVehs > g').length;const ts=[];let last=performance.now();const t0=last;
 await new Promise(res=>{let i=0;const f=()=>{const now=performance.now();ts.push(now-last);last=now;zoomMap(i<30?0.97:1.03);if(++i<60)requestAnimationFrame(f);else res()};requestAnimationFrame(f)});
 ts.sort((a,b)=>a-b);return {veh,K,n,nd,med:ts[30].toFixed(1),p90:ts[54].toFixed(1),max:ts[59].toFixed(1),tot:(performance.now()-t0).toFixed(0)}};
const o=[];o.push(await run(true,.3));const IC={...ICONS};Object.keys(ICONS).forEach(k=>ICONS[k]="<svg viewBox=\"0 0 24 24\"></svg>");VEH.dom=null;document.getElementById("mapVehs").innerHTML="";o.push(await run(true,.3));Object.assign(ICONS,IC);return o})()

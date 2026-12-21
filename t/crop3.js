(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1200);document.querySelector('nav.rail [data-nav=map]').click();await W(4000);
const gi=MAP.stopG.findIndex(G=>G.ps.some(p=>[...p.rs].some(r=>r.id==='kS1'))&&/Wrzeszcz/.test(G.name));const G=MAP.stopG[gi];
openStopPop(G.name,'',{clientX:700,clientY:400},gi,true);await W(2500);
const r3=[G.name,[...MAP.hl],MAP.stopHL,document.querySelectorAll('.mcrop').length,[...document.querySelectorAll('.mcropT')].map(t=>t.textContent)];
const e=MAP.data.routes.kS1._ends[0];const [Wd,Hd]=mapSvgWH();const k=baseUPP()*.12;MAP.vb={x:e.x-Wd*k/2,y:e.y-Hd*k/2,w:Wd*k,h:Hd*k};applyVB();renderLabels();await W(1500);const pp=document.getElementById('mapPop');if(pp)pp.style.display='none';const m=[...document.querySelectorAll('.mcrop')].map(g=>{const r=g.getBoundingClientRect();return [Math.round(r.x),Math.round(r.y)]});r3.push(m);const a=document.querySelector('.mcrop'+'');
return r3})()

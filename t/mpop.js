(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));const R={};await W(1200);document.querySelector('nav.rail [data-nav=map]').click();await W(3500);
const gi=MAP.stopG.findIndex(G=>G.subs&&G.subs.some(x=>x.name==='Brama Wyżynna'));R.gi=gi;await openStopPop('Brama Wyżynna','',{clientX:200,clientY:400},gi,true);await W(3500);
const p=document.getElementById('mapPop');const ml=document.getElementById('mapList');R.rows=[...p.querySelectorAll('.mr')].length;R.vis=[...p.querySelectorAll('.mr')].filter(r=>r.style.display!=='none').length;R.ml=getComputedStyle(ml).display;
R.go=p.querySelector('.mpGo').getBoundingClientRect().bottom<=p.getBoundingClientRect().bottom+1;
p.style.height='80%';await W(400);R.vis2=[...p.querySelectorAll('.mr')].filter(r=>r.style.display!=='none').length;R.go2=p.querySelector('.mpGo').getBoundingClientRect().bottom<=p.getBoundingClientRect().bottom+1;
return R})()

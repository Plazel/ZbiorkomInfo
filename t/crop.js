(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1200);document.querySelector('nav.rail [data-nav=map]').click();await W(4000);
const names=()=>new Set((MAP.stopG||[]).map(g=>g.name));const has=n=>[...names()].filter(x=>x.includes(n));const R={};
R.gda={lebork:has('Lębork'),reda:has('Reda'),sopot:has('Sopot '),sopotK:has('Kamienny'),orl:has('Orłowo')};
const M=MAP.data.routes.kS1;R.s1=[M._cropC,M.d.map(d=>d.length),M._full&&M._full.d.map(d=>d.length),JSON.stringify(M._ends)];
// stop click: Gdańsk Wrzeszcz
const gi=MAP.stopG.findIndex(G=>G.name==='Gdańsk Wrzeszcz');await openStopPop('Gdańsk Wrzeszcz','',{clientX:700,clientY:400},gi,true);await W(2500);
R.hl=[...MAP.hl].slice(0,12);R.stopHL=MAP.stopHL;R.marks=document.querySelectorAll('#mapLabels .mcrop').length;R.mt=[...document.querySelectorAll('.mcropT')].map(t=>t.textContent);R.s1b=[MAP.data.routes.kS1._cropC];
closeStopPop();await W(500);MAP.hl.clear();MAP.hl.add('kS1');MAP.stopHL=null;applyHL();await W(1500);R.sel=[MAP.data.routes.kS1._cropC,MAP.data.routes.kS1.d.map(d=>d.length),document.querySelectorAll('#mapLabels .mcrop').length];
return R})()

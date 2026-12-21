(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1200);document.querySelector('nav.rail [data-nav=map]').click();await W(4000);
const G=MAP.stopG.find(g=>g.name==='Lębork');const rs=[...new Set(G.ps.flatMap(p=>[...p.rs].map(r=>r.id+':'+r.t+':'+(r.cat||'')+':'+(MAP.data.routes[r.id]._cropC||'-'))))];
const red=MAP.stopG.find(g=>g.name==='Reda');return {rs,red:[...new Set(red.ps.flatMap(p=>[...p.rs].map(r=>r.id+':'+(MAP.data.routes[r.id]._cropC||'-'))))]}})()

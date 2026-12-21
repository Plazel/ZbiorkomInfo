(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));document.querySelector('nav.rail [data-nav=map]').click();await W(3000);
if(__VEH__){document.querySelector('[data-mv=veh]').click();await W(4000)}
const S=Object.values(IDX.stops).find(s=>s[0]==='Dworzec Główny'&&s[4]==='gda');const [x,y]=proj(S[2],S[3]);const [Wd,Hd]=mapSvgWH();const k=.02*baseUPP()*1.0;MAP.vb={x:x-Wd*k/2,y:y-Hd*k/2,w:Wd*k,h:Hd*k};applyVB();renderLabels();await W(2000);return VEH.list.length})()

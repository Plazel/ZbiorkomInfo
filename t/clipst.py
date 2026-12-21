from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900})
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    print(pg.evaluate("""async()=>{const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [W,H]=mapSvgWH();const k=.06*baseUPP();
 MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,800));
 openStopPop(S.name,null,{clientX:200,clientY:300},MAP.stopG.indexOf(S),true);await new Promise(r=>setTimeout(r,2500));
 const st=q=>{let n=0,c=0,v=0,da=0,op=0;document.querySelectorAll(q).forEach(e=>{const cs=getComputedStyle(e);if(cs.display==='none')return;v++;n+=e.points.numberOfItems;if(e.hasAttribute('stroke-dasharray')||cs.strokeDasharray!=='none')da++;if(cs.opacity!=='1')op++});return [v,n,da,op]};
 const u=document.querySelector('#mapLinesU polyline');
 return {U:st('#mapLinesU polyline'),Lon:st('#mapLines polyline.on'),Loff:st('#mapLines polyline:not(.on)'),ucss:u&&['stroke-width','opacity','stroke-dasharray','vector-effect','stroke-linejoin'].map(p=>getComputedStyle(u).getPropertyValue(p)).join(' | '),ug:getComputedStyle(document.getElementById('mapLinesU')).opacity}}"""))
    b.close()

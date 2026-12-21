from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900})
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    print(pg.evaluate("""async()=>{const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [W,H]=mapSvgWH();const k=.06*baseUPP();
 MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,800));
 openStopPop(S.name,null,{clientX:200,clientY:300},MAP.stopG.indexOf(S),true);await new Promise(r=>setTimeout(r,2500));
 const svg=document.getElementById('mapSvg');const o={};
 for(const g of svg.children){const els=g.querySelectorAll('*');let pts=0,op=0,flt=0,vis=0;els.forEach(e=>{const cs=getComputedStyle(e);if(cs.display==='none'||cs.visibility==='hidden')return;vis++;if(e.points)pts+=e.points.numberOfItems;if(cs.opacity!=='1')op++;if(cs.filter!=='none')flt++});
   const cs=getComputedStyle(g);o[g.id||g.tagName]=[els.length,vis,pts,op,flt,cs.opacity,cs.filter,cs.display]}
 return o}"""))
    b.close()

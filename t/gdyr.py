import sys
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900})
    pg.goto('http://localhost:8765/?miasto=tri#mapa');pg.wait_for_timeout(8000)
    info=pg.evaluate("""()=>{const rail=IDX.routes.filter(r=>r.t==='rail'||/^k/.test(r.id)).map(r=>r.id).filter(id=>MAP.d&&MAP.d[id]||1);
      MAP.hl=new Set(rail.filter(id=>document.querySelector('[data-id="'+id+'"]')));applyHL();
      const g=[...MAP.stopG].filter(g=>/Cisowa|Wzgórze|Redłowo|Chylonia/.test(g.name)).map(g=>[g.name,g.x,g.y]);return [MAP.hl.size,[...MAP.hl].join(','),g]}""")
    print(info)
    for nm,(gn) in [('cisowa','Gdynia Cisowa'),('maks','Gdynia Wzgórze Świętego')]:
        for k in (.012,.004):
            pg.evaluate("""([n,k])=>{const G=[...MAP.stopG].find(g=>g.name.startsWith(n));const [W,H]=mapSvgWH();MAP.vb={x:G.x-W*k/2,y:G.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();drawBase()}""",[gn,k])
            pg.wait_for_timeout(2500);pg.screenshot(path=f'/tmp/t/gr_{nm}_{k}.png')
    b.close()

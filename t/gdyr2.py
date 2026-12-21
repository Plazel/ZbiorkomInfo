import sys
from playwright.sync_api import sync_playwright
ids=sys.argv[1].split(',');gn=sys.argv[2];k=float(sys.argv[3]);out=sys.argv[4]
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1200,'height':800})
    pg.goto('http://localhost:8765/?miasto=tri#mapa');pg.wait_for_timeout(8000)
    pg.evaluate("ids=>{MAP.hl=new Set(ids);applyHL()}",ids);pg.wait_for_timeout(1500)
    pg.evaluate("""([n,k])=>{const G={x:10723.5,y:-54550.5};const [W,H]=mapSvgWH();MAP.vb={x:G.x-W*k/2,y:G.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();drawBase()}""",[gn,k])
    pg.wait_for_timeout(1500);pg.evaluate("""([n,k])=>{const G={x:10723.5,y:-54550.5};const [W,H]=mapSvgWH();MAP.vb={x:G.x-W*k/2,y:G.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();drawBase()}""",[gn,k]);pg.wait_for_timeout(1500);print(pg.evaluate('JSON.stringify(MAP.vb)'));pg.screenshot(path=out)
    b.close()

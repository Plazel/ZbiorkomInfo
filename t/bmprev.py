import sys
from playwright.sync_api import sync_playwright
VIEWS=[('srodmiescie',54.3505,18.6505,.012),('wrzeszcz',54.381,18.606,.022),('zblizenie',54.3525,18.6480,.005)]
with sync_playwright() as p:
    b=p.chromium.launch()
    for th in ('light','dark'):
        pg=b.new_page(viewport={'width':1440,'height':900});errs=[]
        pg.on('pageerror',lambda e:errs.append(str(e)))
        pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(6000)
        pg.evaluate("t=>{document.documentElement.dataset.theme=t;window.drawTiles=()=>false;TILES.ok=false}",th)
        for nm,la,lo,k in VIEWS:
            pg.evaluate("""([la,lo,k])=>{const [W,H]=mapSvgWH();const x=lo*PJC,y=-la*1000;MAP.vb={x:x-W*k/2,y:y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();drawBase()}""",[la,lo,k])
            pg.wait_for_timeout(1200);pg.evaluate("drawBase()");pg.wait_for_timeout(300)
            pg.screenshot(path=f'/tmp/t/bm_{th}_{nm}.png')
        print(th,errs[:3]);pg.close()
    b.close()

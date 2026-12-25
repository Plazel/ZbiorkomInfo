# (nieaktualny od 25.12.2026: ikony przystanków są na płótnie #mapStops – obrót sprawdza t/zoom/zstops.js)
# symbole przystanków na obróconej mapie: ikona (g.sic) w środku swojego kwadratu (Strzyża PKM, obrót 0/23/140). W trybie bez GPU wolne (~3 min).
from playwright.sync_api import sync_playwright
import sys
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':900,'height':800},timezone_id='Europe/Warsaw')
    pg.set_default_timeout(400000)
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(5000)
    pg.click('nav.rail [data-nav=map]');pg.wait_for_timeout(3500)
    pg.evaluate("()=>{const q=proj(54.38145,18.59185);const x=q[0]??q.x,y=q[1]??q.y;const v=MAP.vb,k=v.w*.0035;MAP.vb={x:x-k/2,y:y-k*v.h/v.w/2,w:k,h:k*v.h/v.w};applyVB();renderLabels()}");pg.wait_for_timeout(2500)
    bad=0
    for deg in (0,23,140):
        pg.evaluate(f"()=>{{setMapRot({deg},true);return 1}}");pg.wait_for_timeout(1500)
        r=pg.evaluate("""()=>{const out=[];document.querySelectorAll('#mapSvg g.sic, #mapSvg g[stroke="#fff"][stroke-width="3.4"]').forEach(g=>{const R=[];let e=g.previousElementSibling;while(e&&e.tagName==='rect'){R.push(e.getBoundingClientRect());e=e.previousElementSibling}if(!R.length)return;
          const x0=Math.min(...R.map(r=>r.left)),x1=Math.max(...R.map(r=>r.right)),y0=Math.min(...R.map(r=>r.top)),y1=Math.max(...R.map(r=>r.bottom));const a=g.getBoundingClientRect();
          out.push(Math.round(10*Math.hypot((a.left+a.right)/2-(x0+x1)/2,(a.top+a.bottom)/2-(y0+y1)/2))/10)});return [out.length,Math.max(0,...out)]}""")
        print(deg,r,flush=True);pg.screenshot(path=f'/tmp/t/rot{deg}.png')
        if r[0]==0 or r[1]>1.5: bad+=1
    print(errs);b.close();sys.exit(1 if bad or errs else 0)

# tOSM przy dużym przybliżeniu (budynki): czas drawBase i całego kroku – przed poprawką 197 s na wczytanie budynków, po ~1,6 s
from playwright.sync_api import sync_playwright
import time
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':412,'height':860},device_scale_factor=2,is_mobile=True,has_touch=True,timezone_id='Europe/Warsaw');pg.set_default_timeout(600000)
    pg.add_init_script("localStorage.setItem('zi.mapBase','tosm')")
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(6000)
    for k in (.05,.01,.003,.001):
        t=time.time()
        r=pg.evaluate(f"""async()=>{{const v=MAP.vb;const q=proj(54.352,18.646);const W=MAP.base.w*{k};MAP.vb={{x:q[0]-W/2,y:q[1]-W*v.h/v.w/2,w:W,h:W*v.h/v.w}};applyVB();renderLabels();
          await new Promise(r=>setTimeout(r,1500));const o=[];for(let i=0;i<3;i++){{const t=performance.now();drawBase();o.push(Math.round(performance.now()-t))}}return [o,!!MAP.bm.bd]}}""")
        print(k,r,round(time.time()-t,1),flush=True)
    b.close()

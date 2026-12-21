from playwright.sync_api import sync_playwright
import json
with sync_playwright() as p:
    b=p.chromium.launch()
    for W,H in ((2576,1313),(1440,900),(1920,1080)):
        pg=b.new_page(viewport={'width':W,'height':H},timezone_id='Europe/Warsaw');errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
        pg.goto('http://localhost:8765/?miasto=gda#msip');pg.wait_for_timeout(5000)
        pg.evaluate("""async()=>{const r=IDX.routes.find(x=>x.n==='6');const L=await loadRoute(r.id);const d=L.dirs[0];const ps=d.pats[0].map(i=>d.stops[i][0]);
          window.ACC_ADMIN=true;gdChoose({r,ps,off:ps.map((_,i)=>i*2),t0:600,head:d.head,fromStop:true,tst:true,p:12})}""");pg.wait_for_timeout(2500)
        print(W,H,pg.evaluate("()=>{const s=document.getElementById('gdSip');const cs=getComputedStyle(s);const rows=[...s.querySelectorAll('.gsN,.gsStop,li')].filter(e=>e.offsetParent).length;return [s.clientWidth,s.clientHeight,cs.getPropertyValue('--gs'),rows]}"),errs)
        pg.screenshot(path=f'/tmp/t/ms{W}.png');pg.close()
    b.close()

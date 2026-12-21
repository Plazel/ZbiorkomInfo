import sys,json
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1300,'height':1000},timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/index.html?miasto=gda#polaczenia');pg.wait_for_timeout(5000)
    pg.evaluate("""()=>{jpSet('from',jpPoint(54.3655,18.6237,'Moja lokalizacja'));jpSet('to',jpPoint(54.3509,18.6466));}""")
    pg.wait_for_timeout(5000)
    pg.evaluate("""()=>{const d=document.querySelector('.jpDet:not([hidden])')||document.querySelector('.jpDet');d.hidden=false;const m=d.querySelector('[data-mid]');if(m)m.click()}""")
    pg.wait_for_timeout(300)
    r=pg.evaluate("""()=>{const d=document.querySelector('.jpDet:not([hidden])');const out=[];d.querySelectorAll('.jpStep,.jpMid li').forEach(st=>{const ic=st.querySelector('.ic');const k=ic.firstElementChild||ic;const a=k.getBoundingClientRect();const bs=getComputedStyle(st,'::before');const sb=st.getBoundingClientRect();
      out.push([st.className.slice(0,30),(a.left+a.width/2-sb.left).toFixed(1),bs.left,bs.width,(st.querySelector('.tx')||{}).textContent?.slice(0,40)])});return out}""")
    for x in r: print(x)
    d=pg.query_selector('.jpDet:not([hidden])');d.screenshot(path='/tmp/t/jp.png');print(errs)
    b.close()

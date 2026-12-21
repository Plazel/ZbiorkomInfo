from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch()
    for W,H,m in ((1440,900,False),(390,844,True)):
        pg=b.new_page(viewport={'width':W,'height':H},is_mobile=m,has_touch=m);errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
        for h in ('','#aktualnosci','#polaczenia','#mapa','#odjazdy'):
            pg.goto('about:blank');pg.goto('http://localhost:8765/?miasto=gda'+h);pg.wait_for_timeout(4500)
            r=pg.evaluate("()=>{const v=e=>e&&getComputedStyle(e).display!=='none'&&e.getBoundingClientRect().width>0;return [NAV_CUR,document.documentElement.classList.contains('gsOff'),v(document.querySelector('.gsWrap')),v(document.getElementById('gsMob'))]}")
            print(W,h or 'tt',r)
            pg.screenshot(path=f'/tmp/t/gs_{W}_{h[1:] or "tt"}.png',clip={'x':0,'y':0,'width':W,'height':70})
        print(errs);pg.close()
    b.close()

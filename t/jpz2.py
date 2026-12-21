from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900},device_scale_factor=2,timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/index.html?miasto=gda#polaczenia');pg.wait_for_timeout(5000)
    pg.evaluate("""()=>{jpSet('from',jpPoint(54.3790,18.6070,'A'));jpSet('to',jpPoint(54.3509,18.6466));}""")
    pg.wait_for_timeout(7000)
    r=pg.evaluate("""()=>{const J=JP.res[JP.sel];if(!J)return 'nores';const l=J.legs.find(l=>l.t!=='walk');const p=l?jpLegPts(JP.N,l)[0]:proj(JP.from.lat,JP.from.lon);JP.vb={cx:p[0],cy:p[1],s:.0012};jpDraw();return JP.vb}""")
    print(r);pg.wait_for_timeout(1500);pg.evaluate("jpDraw()");pg.wait_for_timeout(300)
    pg.query_selector('#jpCv').screenshot(path='/tmp/t/jpz2.png');print(errs);b.close()

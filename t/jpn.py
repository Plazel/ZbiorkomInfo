from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':390,'height':844},device_scale_factor=3,timezone_id='Europe/Warsaw',has_touch=True,is_mobile=True)
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.clock.install(time='2026-12-21T02:30:00+01:00');pg.goto('http://localhost:8765/index.html?miasto=gda#polaczenia');pg.wait_for_timeout(5000)
    pg.evaluate("""()=>{jpSet('from',jpPoint(54.3655,18.6237,'Moja lokalizacja'));jpSet('to',jpPoint(54.3509,18.6466));}""")
    pg.wait_for_timeout(6000)
    pg.evaluate("""()=>{const d=document.querySelector('.jpDet');d.hidden=false;const m=d.querySelector('[data-mid]');if(m)m.click()}""");pg.wait_for_timeout(400)
    print(pg.evaluate("()=>[JP.to.label,document.getElementById('jpTo').value,[...document.querySelectorAll('.jpDet [data-pt]')].map(e=>e.textContent)]"))
    d=pg.query_selector('.jpDet:not([hidden])');d.screenshot(path='/tmp/t/jpn.png');print(errs);b.close()

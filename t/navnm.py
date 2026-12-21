from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':412,'height':900},device_scale_factor=2.6,is_mobile=True,has_touch=True);errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#polaczenia');pg.wait_for_timeout(6000)
    pg.evaluate("()=>{document.querySelectorAll('[data-nav=tm],[data-nav=dbd],[data-nav=takt]').forEach(b=>{b.hidden=false;b.classList.remove('navOff')});document.querySelectorAll('[data-nav=tm],[data-nav=dbd],[data-nav=takt]').forEach(b=>b.classList.add('navOver'));document.querySelector('[data-nav=more]').hidden=false;navMoreOpen()}")
    pg.wait_for_timeout(600)
    print(pg.evaluate("()=>[...document.querySelectorAll('#navMore button>span:last-of-type')].map(s=>[s.textContent,getComputedStyle(s).fontSize,s.getBoundingClientRect().height|0])"))
    pg.screenshot(path='/tmp/t/navnm.png');print(errs);b.close()

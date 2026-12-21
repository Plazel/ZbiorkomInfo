from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},device_scale_factor=2,has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw')
    pg=c.new_page();pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(6000)
    print(pg.evaluate("()=>[...document.querySelectorAll('#mapModal button')].filter(b=>b.offsetParent&&b.getBoundingClientRect().right>300&&b.getBoundingClientRect().top<300).map(b=>[b.id,b.title,b.getBoundingClientRect().top|0])"))
    pg.screenshot(path='mbtn.png',clip={'x':290,'y':50,'width':100,'height':200});b.close()

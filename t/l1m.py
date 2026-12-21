from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900},timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#lS1');pg.wait_for_timeout(6000)
    pg.evaluate("()=>showLineOnMap(['S1'])");pg.wait_for_timeout(5000)
    pg.screenshot(path='/tmp/t/l1m.png');print(errs);b.close()

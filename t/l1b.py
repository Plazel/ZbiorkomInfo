from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900},timezone_id='Europe/Warsaw')
    pg.goto('http://localhost:8765/?miasto=gda#tS1-0-0');pg.wait_for_timeout(7000)
    print(pg.evaluate("()=>document.querySelector('main, #app').innerText.slice(0,700)"))
    pg.screenshot(path='/tmp/t/l1t.png');b.close()

from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1400,'height':900});errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=waw');pg.wait_for_timeout(6000)
    pg.click('#cityBtn');pg.wait_for_timeout(500)
    pos=lambda: pg.evaluate("()=>[...document.querySelectorAll('#cityMenu .cmBody>.cmg:not(.cmOff)')].map(g=>g.querySelector('span').textContent+':'+Math.round(g.getBoundingClientRect().left))")
    a=pos();h0=pg.evaluate("document.getElementById('cityMenu').offsetHeight")
    pg.click('#cmExp');pg.wait_for_timeout(300);b1=pos();h1=pg.evaluate("document.getElementById('cityMenu').offsetHeight")
    pg.screenshot(path='/tmp/t/cm.png')
    pg.click('#cmExp');pg.wait_for_timeout(300);c=pos()
    print(a==b1,b1==c,h0,h1);print(c)
    print(errs);b.close()

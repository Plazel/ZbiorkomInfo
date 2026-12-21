from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900},timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#lS1');pg.wait_for_timeout(7000)
    print(pg.evaluate("""()=>[document.querySelector('#hc')?.textContent, document.querySelector('#dirs')?.innerText.slice(0,500)]"""))
    pg.screenshot(path='/tmp/t/l1.png')
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(6000)
    pg.evaluate("()=>{try{mapShowLine('S1')}catch(e){}}");pg.wait_for_timeout(2500)
    print(pg.evaluate("""()=>{const L=[...document.querySelectorAll('#mapSvg polyline')].filter(x=>x.dataset&&/S1/.test(x.dataset.id||x.id||''));return L.map(x=>x.getAttribute('points').split(' ').length)}"""))
    pg.screenshot(path='/tmp/t/l1m.png');print(errs);b.close()

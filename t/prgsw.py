from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1400,'height':900},timezone_id='Europe/Prague');errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(8000)
    pg.evaluate("()=>{try{vehMode(true)}catch(e){}}");pg.wait_for_timeout(6000)
    pg.evaluate("()=>setCity('prg')");pg.wait_for_timeout(8000);pg.evaluate("()=>{try{vehMode(true)}catch(e){}}");pg.wait_for_timeout(15000)
    print(pg.evaluate("()=>{const L=VEH.list||[];return [city,L.length,L.filter(it=>String(it.r.id||'v')[0]==='v').length,L.filter(it=>vehSty(it).bg==='#7d858e').length]}"))
    print(errs);b.close()

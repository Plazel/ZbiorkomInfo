from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw')
    pg=c.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    pg.evaluate("()=>{if(!VEH.on)document.querySelector('[data-mv=veh]').click()}");pg.wait_for_timeout(5000)
    S=lambda:pg.evaluate("()=>[location.hash,(history.state||{})._i,!!(history.state||{}).runV,!!RUN.d,VEH.on]")
    op=lambda:(pg.evaluate("()=>{const it=VEH.list.find(x=>x.r);vehOpen(it)}"),pg.wait_for_timeout(3500))
    print('start',S());op();print('kurs',S())
    pg.go_back();pg.wait_for_timeout(1500);print('wstecz przegl.',S())
    op();print('kurs',S());pg.evaluate("()=>document.getElementById('gdBackTop').click()");pg.wait_for_timeout(1500);print('strzałka',S())
    op();print('kurs',S());pg.evaluate("()=>runExit()");pg.wait_for_timeout(1500);print('runExit',S())
    pg.go_back();pg.wait_for_timeout(1500);print('wstecz dalej',S())
    print(errs);b.close()

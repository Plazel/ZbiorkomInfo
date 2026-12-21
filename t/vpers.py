from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw')
    pg=c.new_page();pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    pg.evaluate("()=>{if(!VEH.on)document.querySelector('[data-mv=veh]').click()}");pg.wait_for_timeout(1500)
    pg2=c.new_page();pg2.goto('http://localhost:8765/?miasto=gda#mapa');pg2.wait_for_timeout(6000)
    print('nowa karta:',pg2.evaluate("()=>VEH.on"))
    pg2.evaluate("()=>document.querySelector('[data-mv=veh]').click()");pg2.wait_for_timeout(800)
    pg2.reload();pg2.wait_for_timeout(6000);print('po wyłączeniu i przeładowaniu:',pg2.evaluate("()=>VEH.on"))
    b.close()

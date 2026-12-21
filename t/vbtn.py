from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw',color_scheme='dark')
    pg=c.new_page();pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    q="[data-mv=veh]"
    st=lambda: pg.evaluate("q=>{const e=document.querySelector(q);const c=getComputedStyle(e),s=getComputedStyle(e.querySelector('svg'));return [e.outerHTML.slice(0,160),c.backgroundColor,c.color,s.color,e.getAttribute('aria-pressed'),e.matches(':hover'),e.matches(':focus')]}",q)
    print(st())
    r=pg.evaluate("q=>{const r=document.querySelector(q).getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]}",q)
    pg.touchscreen.tap(*r);pg.wait_for_timeout(800);print(st())
    pg.screenshot(path='vbtn.png',clip={'x':0,'y':0,'width':390,'height':60})
    pg.touchscreen.tap(*r);pg.wait_for_timeout(800);print(st())
    pg.screenshot(path='vbtn2.png',clip={'x':0,'y':0,'width':390,'height':60})
    b.close()

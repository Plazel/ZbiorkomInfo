# ustawienia mapy: bez „Trasy linii po kliknięciu przystanku” i „Scalaj przystanki…”; wybór podkładu CARTO / Ortofotomapa / tOSM / Schemat
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1300,'height':850},timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('ztm.mapMerge','false');localStorage.setItem('ztm.mapStopRoutes','false')")
    pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(5000)
    pg.click('nav.rail [data-nav=map]');pg.wait_for_timeout(4000)
    pg.evaluate("()=>document.getElementById('setBtn')?document.getElementById('setBtn').click():0")
    pg.evaluate("()=>{const b=[...document.querySelectorAll('button')].find(x=>x.onclick&&x.id&&/set/i.test(x.id)&&x.closest('#topMoreMenu,header'));}")
    r=pg.evaluate("""()=>{const P=document.querySelector('#setPanel [data-ctx=map]');return {txt:P.innerText,seg:[...P.querySelectorAll('[data-mbase]')].map(b=>b.textContent+':'+b.getAttribute('aria-pressed'))}}""")
    print(r)
    out=[]
    for k in ('tosm','orto','schema','carto'):   # (schemat: MAP.bgK zostaje przy ostatnim zwykłym podkładzie, zi.mapBase też; MAP.view = 'schema')
        pg.evaluate(f"()=>document.querySelector('[data-mbase={k}]').click()");pg.wait_for_timeout(2500)
        out.append(pg.evaluate("()=>[MAP.view,MAP.bgK,MAP.orto,localStorage.getItem('zi.mapBase'),getComputedStyle(document.getElementById('mapBase')).filter,document.getElementById('mapAttr').innerText,document.querySelector('[data-mbase][aria-pressed=true]').dataset.mbase]"))
        pg.screenshot(path=f'/tmp/t/mb_{k}.png')
    print(out)
    pg.evaluate("()=>document.querySelector('[data-mbase=tosm]').click()");pg.reload();pg.wait_for_timeout(5000)
    print('po przeładowaniu',pg.evaluate("()=>[MAP.bgK,MAP.orto]"))
    print(pg.evaluate("()=>{const k=SYM_K2;return typeof k}"),errs);b.close()

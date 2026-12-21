from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},device_scale_factor=2,has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw')
    pg=c.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    pg.evaluate("""async()=>{const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [W,H]=mapSvgWH();const k=.03*baseUPP();
 MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,800));
 const p=S.ps.find(q=>q.pole==='01');openStopPop(S.name,'01',{clientX:100,clientY:300},MAP.stopG.indexOf(S),false)}""");pg.wait_for_timeout(3500)
    print(pg.evaluate("()=>{const el=document.getElementById('mapPop');const R=[...el.querySelectorAll('.mr')];return {h:el.getBoundingClientRect().height|0,rows:R.length,shown:R.filter(r=>r.style.display!=='none').length,go:!!el.querySelector('.mpGoI'),sy:(MAP.stopG.find(g=>g.name==='Brama Wyżynna').ps.filter(q=>['01','02'].includes(q.pole)).map(q=>q.pole+':'+q.sy.map(x=>x.t).join('')))}}"))
    pg.screenshot(path='mpop2.png');print(errs);b.close()

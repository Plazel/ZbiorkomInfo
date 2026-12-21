from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1100,'height':800},device_scale_factor=2,timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    for nm,kz in (('Odrzańska',.012),('Brama Wyżynna',.02)):
        pg.evaluate("""async([nm,kz])=>{const S=[...MAP.stopG].find(g=>g.name===nm);const [W,H]=mapSvgWH();const k=kz*baseUPP();
 MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,600));
 openStopPop(S.name,null,{clientX:120,clientY:120},MAP.stopG.indexOf(S),true);await new Promise(r=>setTimeout(r,2500))}""",[nm,kz])
        print(nm,pg.evaluate("()=>document.querySelectorAll('#mapSvg rect.mkStop').length"))
        pg.screenshot(path=f'/tmp/t/sr_{nm[:4]}.png')
    print(errs);b.close()

from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},device_scale_factor=2,timezone_id='Europe/Warsaw',has_touch=True,is_mobile=True)
    pg=c.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    pg.evaluate("()=>{if(!VEH.on)document.querySelector('[data-mv=veh]').click()}");pg.wait_for_timeout(5000)
    xy=pg.evaluate("""()=>{const L=VEH.list;const it=L.find(a=>L.every(b=>b===a||Math.abs(b.v.lat-a.v.lat)+Math.abs(b.v.lon-a.v.lon)>.006));const [x,y]=proj(it.v.lat,it.v.lon);const [W,H]=mapSvgWH();const k=.02*baseUPP();MAP.vb={x:x-W*k/2,y:y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();drawVehs();
      window.__id=String(it.v.id);return null}""");pg.wait_for_timeout(1500)
    xy=pg.evaluate("""()=>{const q=vhList().find(q=>String(q.it.v.id)===window.__id);if(!q)return null;const A=document.querySelector('.mapArea').getBoundingClientRect();return [A.left+q.x,A.top+q.y]}""")
    print(xy)
    pg.screenshot(path='vt0.png',clip={'x':xy[0]-60,'y':xy[1]-60,'width':120,'height':120})
    pg.touchscreen.tap(xy[0],xy[1])
    for t in (80,300,1200,3000):
        pg.wait_for_timeout(t);pg.screenshot(path=f'vt{t}.png',clip={'x':xy[0]-60,'y':xy[1]-60,'width':120,'height':120})
    print(pg.evaluate("()=>[!!RUN.d,document.querySelectorAll('#mapVeh').length,VH.al,!!VH.keep]"),errs)
    b.close()

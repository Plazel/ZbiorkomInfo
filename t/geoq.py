# szybkie położenie: atrapa geolokalizacji (przybliżone po 300 ms, GPS po 5 s) – czas do pierwszej tablicy (Odjazdy), pierwszego
# przybliżenia mapy i pierwszej pozycji mSIP. Przed zmianą: tablica i mapa dopiero po odczycie GPS (~5 s).
from playwright.sync_api import sync_playwright
FAKE="""(()=>{const P=(acc,lat,lon)=>({coords:{latitude:lat,longitude:lon,accuracy:acc,heading:null,speed:null},timestamp:Date.now()});
 const geo={getCurrentPosition(ok,err,o){setTimeout(()=>ok(P(o&&o.enableHighAccuracy?8:60,54.3815,18.5917)),o&&o.enableHighAccuracy?5000:300)},
  watchPosition(ok,err,o){const id=Math.random();setTimeout(()=>ok(P(8,54.3815,18.5917)),5000);return id},clearWatch(){}};
 Object.defineProperty(navigator,'geolocation',{get:()=>geo});
 const q=navigator.permissions.query.bind(navigator.permissions);navigator.permissions.query=d=>d&&d.name==='geolocation'?Promise.resolve({state:'granted'}):q(d);
 window.__T0=performance.now();})()"""
with sync_playwright() as p:
    b=p.chromium.launch()
    def page():
        pg=b.new_page(viewport={'width':1300,'height':850},timezone_id='Europe/Warsaw');pg.set_default_timeout(400000);pg.add_init_script(FAKE)
        pg.add_init_script("localStorage.removeItem('ztm.here')");return pg
    # 1) tablica Odjazdów
    pg=page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(4500)
    pg.evaluate("()=>{localStorage.removeItem('ztm.here');const f=window.depNearest;window.__dn=null;window.depNearest=function(...a){if(window.__dn==null)window.__dn=performance.now()-window.__t;return f.apply(this,a)}}")
    pg.evaluate("()=>{window.__t=performance.now();document.querySelector('nav.rail [data-nav=dep]').click()}");pg.wait_for_timeout(6500)
    print('tablica: pierwsze depNearest po ms',pg.evaluate("()=>Math.round(window.__dn)"),errs,flush=True)
    # 2) mapa
    pg=page();pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(4500)
    pg.evaluate("()=>{localStorage.removeItem('ztm.here');const f=window.mapZoomTo;window.__mz=null;window.mapZoomTo=function(...a){if(window.__mz==null)window.__mz=performance.now()-window.__t;return f.apply(this,a)};window.__t=performance.now();document.querySelector('nav.rail [data-nav=map]').click()}")
    pg.wait_for_timeout(2500);pg.evaluate("()=>{window.__t=performance.now();document.getElementById('mapMeBtn').click()}");pg.wait_for_timeout(6000)
    print('mapa: pierwsze przybliżenie po ms',pg.evaluate("()=>window.__mz==null?null:Math.round(window.__mz)"),flush=True)
    # 3) mSIP
    pg=page();pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(4500)
    pg.evaluate("()=>{localStorage.removeItem('ztm.here');window.__t=performance.now();window.__gp=null;const iv=setInterval(()=>{if(GUIDE.pos&&window.__gp==null){window.__gp=performance.now()-window.__t;clearInterval(iv)}},20);openGuide()}")
    pg.wait_for_timeout(6000);print('mSIP: pierwsza pozycja po ms',pg.evaluate("()=>window.__gp==null?null:Math.round(window.__gp)"),flush=True)
    # 4) rozgrzanie przy starcie: położenie zapisane bez otwierania sekcji
    pg=page();pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(2500)
    print('rozgrzanie: ztm.here po starcie',pg.evaluate("()=>!!store.get('ztm.here',null)"),flush=True)
    b.close()

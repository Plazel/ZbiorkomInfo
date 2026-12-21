from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch()
    for W,H in ((2576,1313),(1440,900),(390,844)):
        pg=b.new_page(viewport={'width':W,'height':H},device_scale_factor=2 if W<500 else 1)
        pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(6000)
        r=pg.evaluate("""async()=>{let cnt=0;window.__r=[];const od=drawTiles;window.drawTiles=function(...a){const r=od.apply(this,a);if(!r)__r.push([TILES.bad,!!TILES.ok,a[1]]);return r};const of=BM_ORDER.forEach;BM_ORDER.forEach=function(...a){cnt++;return of.apply(this,a)};
          const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [W,H]=mapSvgWH();
          const fr=()=>new Promise(r=>requestAnimationFrame(r));
          for(let rep=0;rep<3;rep++){for(const [a,b] of [[1,.01],[.01,1]]){MAP.vbC={...MAP.vb};for(let i=0;i<=40;i++){const k=Math.exp(Math.log(a)+(Math.log(b)-Math.log(a))*i/40)*baseUPP();MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};previewVB();await fr()}applyVB();await new Promise(r=>setTimeout(r,150))}}
          return [cnt,__r.slice(0,3),__r.length]}""")
        print(W,H,'fallbacks to own base:',r);pg.close()
    b.close()

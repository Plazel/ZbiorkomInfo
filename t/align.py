from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':900,'height':700})
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    pg.evaluate("""async()=>{const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [W,H]=mapSvgWH();const k=.03*baseUPP();
 MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,1500));
 openStopPop(S.name,null,{clientX:100,clientY:100},MAP.stopG.indexOf(S),true);await new Promise(r=>setTimeout(r,2000))}""")
    pg.screenshot(path='al0.png')
    # mid-gesture: pan by 30% without settling
    pg.evaluate("()=>{MAP.vbC={...MAP.vb};for(let i=0;i<10;i++){MAP.vb.x+=MAP.vb.w*.03;previewVB()}}");pg.wait_for_timeout(60)
    pg.screenshot(path='al1.png')
    pg.evaluate("()=>{for(let i=0;i<10;i++){MAP.vb.x-=MAP.vb.w*.03;MAP.vb.y-=MAP.vb.h*.02;MAP.vb.w*=1.04;MAP.vb.h*=1.04;previewVB()}}");pg.wait_for_timeout(60)
    pg.screenshot(path='al2.png')
    b.close()

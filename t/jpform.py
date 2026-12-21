from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch()
    for W,H,m in ((412,900,True),(1440,900,False)):
        pg=b.new_page(viewport={'width':W,'height':H},device_scale_factor=2 if m else 1,is_mobile=m,has_touch=m);errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
        pg.goto('http://localhost:8765/?miasto=gda#polaczenia');pg.wait_for_timeout(6000)
        pg.evaluate("document.documentElement.dataset.theme='dark'")
        r=pg.evaluate("()=>{const g=e=>document.querySelector(e).getBoundingClientRect();const a=g('#jpSwap'),h=g('.jpHd h2'),f=document.querySelector('#jpFrom').closest('.jpPt').getBoundingClientRect(),go=g('#jpGo');return {swapMidY:Math.round(a.top+a.height/2),h2MidY:Math.round(h.top+h.height/2),fieldL:Math.round(f.left),fieldR:Math.round(f.right),goL:Math.round(go.left),goR:Math.round(go.right),swapR:Math.round(a.right)}}")
        print(W,r,errs)
        pg.query_selector('.jpSide').screenshot(path=f'/tmp/t/jpform_{W}.png')
        pg.evaluate("()=>{jpSet('from',jpPoint(54.36,18.62,'X'));jpSet('to',jpPoint(54.35,18.64,'Y'));document.getElementById('jpSwap').click()}")
        print(pg.evaluate("()=>[jpFrom.value,jpTo.value]"));pg.close()
    b.close()

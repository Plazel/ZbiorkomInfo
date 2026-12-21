from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},device_scale_factor=2,has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw')
    pg=c.new_page();pg.goto('http://localhost:8765/?miasto=gda#t6-0-0');pg.wait_for_timeout(6000)
    pg.evaluate("()=>document.getElementById('expBtn').click()");pg.wait_for_timeout(2000)
    print(pg.evaluate("""()=>{const s=document.querySelector('.pdfPvSide');const P=s.querySelector('.expPanel');const cs=getComputedStyle(P);const o={side:[s.clientHeight,s.scrollHeight,getComputedStyle(s).maxHeight],panel:[cs.display,cs.flexDirection,cs.gap,cs.rowGap,cs.justifyContent,cs.alignContent,P.clientHeight]};
      o.kids=[...P.children].map(k=>{const r=k.getBoundingClientRect(),c=getComputedStyle(k);return [k.tagName,k.className,k.hidden,Math.round(r.top),Math.round(r.height),c.margin,c.padding,c.minHeight]});return o}"""))
    b.close()

from playwright.sync_api import sync_playwright
import sys
with sync_playwright() as p:
    b=p.chromium.launch();c=b.new_context(viewport={'width':390,'height':844},device_scale_factor=2,has_touch=True,is_mobile=True,timezone_id='Europe/Warsaw')
    pg=c.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda#t6-0-0');pg.wait_for_timeout(6000)
    pg.evaluate("()=>document.getElementById('expBtn').click()");pg.wait_for_timeout(2500)
    pg.screenshot(path=sys.argv[1] if len(sys.argv)>1 else 'pvm.png')
    print(pg.evaluate("""()=>{const h=document.querySelector('.pdfPv .depHead');const r=e=>{const q=e.getBoundingClientRect();return [Math.round(q.left),Math.round(q.top),Math.round(q.width),Math.round(q.height)]};return {head:r(h),h2:r(h.querySelector('h2')),x:r(h.querySelector('.depX')),dl:r(h.querySelector('.pdfPvDl'))}}"""),errs)
    b.close()

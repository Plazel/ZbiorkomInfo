from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1400,'height':1000},timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_timeout(4000)
    for h in ('#t2-0-0','#t2-1-0'):
        pg.evaluate(f"location.hash='{h}'");pg.wait_for_timeout(2500)
        print(h,pg.evaluate("()=>{const v=[...document.querySelectorAll('.side tr.r.var')].map(t=>t.textContent.trim().slice(0,22));const notes=[...document.querySelectorAll('.notes li, .notes p')].map(e=>e.textContent.trim().slice(0,60));const letters=[...document.querySelectorAll('#grid .col')].map(c=>c.querySelectorAll('sub,.nt,i').length);return {per:document.querySelector('.wkGrp, #wk, .weekSel')?.textContent?.slice(0,60),var:v,notes,letters}}"))
        pg.screenshot(path=f'/tmp/t/l2{h[-3]}.png',full_page=True)
    print(errs);b.close()

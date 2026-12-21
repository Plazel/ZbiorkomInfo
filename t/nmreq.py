from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1400,'height':900})
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.goto('http://localhost:8765/networkmaker/');pg.wait_for_timeout(6000)
    pg.evaluate("()=>{[...document.querySelectorAll('body *')].forEach(e=>{if(/Logowanie/.test(e.textContent)&&getComputedStyle(e).position==='fixed')e.remove()});document.documentElement.classList.remove('nmGate');document.documentElement.classList.add('nmReady');document.getElementById('nmGate')?.remove()}");pg.wait_for_timeout(500)
    print(pg.evaluate("()=>[typeof S, S&&S.stops&&S.stops.length, S&&S.lines&&S.lines.length]"))
    r=pg.evaluate("""()=>{if(!S.stops.length)return 'brak';const s=S.stops[0];const d=popup(s);document.body.append(d);d.style.cssText='position:fixed;left:20px;top:80px;background:#fff;z-index:99999;padding:10px;border:1px solid #888';
      const rb=d.querySelector('.reqB');rb.click();return [s.name,s.req,rb.getAttribute('aria-pressed'),!!d.querySelector('.popT .reqMk')]}""")
    print(r);pg.wait_for_timeout(300);pg.screenshot(path='/tmp/t/nmreq.png')
    # stops tab
    print(pg.evaluate("()=>{const t=[...document.querySelectorAll('.tabs button')].find(b=>/Przystanki/.test(b.textContent));if(t)t.click();return document.querySelectorAll('#stops .reqB, .reqB').length}"))
    pg.screenshot(path='/tmp/t/nmreq2.png');print(errs);b.close()

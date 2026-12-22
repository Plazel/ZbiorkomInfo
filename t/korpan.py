# Koraliki: panel bez wyboru wariantu (KOR_PAT_UI=false), pełne nazwy z miejscowością (Gdańsk – Kowale) bez paska miast
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
  b=p.chromium.launch(executable_path='/opt/pw-browsers/chromium');pg=b.new_page(viewport={'width':1500,'height':900},timezone_id='Europe/Warsaw')
  errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
  pg.goto('http://localhost:8765/?miasto=gda');pg.wait_for_function('typeof IDX!=="undefined"&&IDX&&IDX.routes&&IDX.routes.length',timeout=60000)
  rid=pg.evaluate("()=>{const id=Object.keys(IDX.stops).find(k=>/^Kowale /.test(IDX.stops[k][0]));const r=IDX.routes.find(r=>(r.sn||[]).includes(IDX.stops[id][0]));return r&&r.id}")
  print('linia',rid)
  for town in (True,False):
    print(town,pg.evaluate("""async([rid,town])=>{const r=IDX.routes.find(x=>x.id===rid),L=await loadRoute(rid);KOR_OPT={pat:0,vars:false,town};await korLoad(L.dirs[0].stops.map(x=>x[0]));
      const d=document.createElement('div');d.innerHTML=korSVG(r,L,0,-1);return [...d.querySelectorAll('text[transform]')].map(t=>t.textContent).filter(t=>/Kowal|Szko/.test(t))}""",[rid,town]))
  pg.evaluate(f"location.hash='#l{rid}'");pg.wait_for_timeout(3000)
  pg.click('#korBtn');pg.wait_for_timeout(2500)
  print('panel:',pg.evaluate("()=>{const p=document.querySelector('#korPanel');const s=p.querySelector('#korPat');return {sel_visible:!!(s&&s.offsetParent),ssel:[...p.querySelectorAll('.korPatW *')].filter(e=>e.offsetParent).length,heads:[...p.querySelectorAll('.expFmt>span')].map(e=>e.textContent)}}"))
  pg.screenshot(path='/tmp/t/korpan.png')
  print('błędy:',errs);b.close()

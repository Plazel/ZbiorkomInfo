# Koraliki: długi symbol linii (Krynica-Bardejov) w całości; pełne nazwy z miejscowością przy wyłączonym pasku miast
import asyncio,sys
from playwright.async_api import async_playwright
CASES=[('km','kmBK',0),('km','kmBK',1)]+[tuple(a.split(':')) for a in sys.argv[1:]]
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/opt/pw-browsers/chromium');pg=await b.new_page(viewport={'width':1500,'height':900},timezone_id='Europe/Warsaw')
    errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    await pg.goto('http://localhost:8765/?miasto=km');await pg.wait_for_function('typeof IDX!=="undefined"&&IDX&&IDX.routes&&IDX.routes.length',timeout=60000)
    for c,rid,*rest in CASES:
      di=int(rest[0]) if rest else 0
      for town in (True,False):
        r=await pg.evaluate('''async([c,rid,di,town])=>{const r=IDX.routes.find(x=>x.id===rid);if(!r)return null;const L=await loadRoute(rid);
          KOR_OPT={pat:0,vars:false,town};await korLoad(L.dirs[di].stops.map(x=>x[0]));const sv=korSVG(r,L,di,-1);
          document.body.innerHTML='<div id="kk" style="background:#fff;width:fit-content">'+sv+'</div>';const s=document.querySelector('.korSvg');
          const sym=s.querySelector('rect'),txt=s.querySelector('text');return {rect:[+sym.getAttribute('width')],txt:txt.getBBox().width,labs:[...s.querySelectorAll('text[transform]')].map(t=>t.textContent).slice(0,40)}}''',[c,rid,di,town])
        print(rid,di,'pasek' if town else 'bez paska',r)
        await pg.locator('#kk').screenshot(path=f'/tmp/t/korsym_{rid}_{di}_{int(town)}.png')
        await pg.goto('http://localhost:8765/?miasto=km');await pg.wait_for_function('typeof IDX!=="undefined"&&IDX&&IDX.routes&&IDX.routes.length',timeout=60000)
    print('błędy:',errs);await b.close()
asyncio.run(main())

from playwright.sync_api import sync_playwright
import sys
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1300,'height':1000},timezone_id='Europe/Warsaw')
    pg.goto('http://localhost:8765/index.html?miasto=gda#polaczenia');pg.wait_for_timeout(5000)
    print(pg.evaluate("""()=>{const o={};const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');document.body.append(svg);
      const all={walk:IC_WALK,...Object.fromEntries(['bus','tram','trol','rail','metro','ferry','night'].filter(k=>ICONS[k]).map(k=>[k,ICONS[k]]))};
      for(const [k,h] of Object.entries(all)){const d=document.createElement('div');d.innerHTML=h;const s=d.firstElementChild;document.body.append(s);const bb=s.getBBox();const vb=s.viewBox.baseVal;
        const sw=parseFloat(s.getAttribute('stroke-width')||0);o[k]=[vb.x,vb.width,+(bb.x+bb.width/2).toFixed(2),+(bb.y+bb.height/2).toFixed(2),vb.height,sw];s.remove()}return o}"""))
    b.close()

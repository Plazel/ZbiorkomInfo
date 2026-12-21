from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':412,'height':900},device_scale_factor=2.6,is_mobile=True,has_touch=True)
    pg.goto('http://localhost:8765/?miasto=gda#aktualnosci');pg.wait_for_timeout(7000)
    r=pg.evaluate("""()=>{const r=IDX.routes.find(x=>x.n==='N0');const r3=IDX.routes.find(x=>x.n==='3'&&x.t==='tram');if(!r)return 'brak N0';
      const d=document.createElement('div');d.className='alertBox';d.id='tst';d.style.cssText='position:fixed;top:80px;left:10px;z-index:99999;background:var(--bg);padding:10px;font-size:18px';
      const mk=x=>chip(x,'small inl'+(x.n.length===3?' l3':''),true).outerHTML;
      d.innerHTML='<p>tramwaje linii '+mk(r)+' oraz '+mk(r3)+'.</p>';document.body.append(d);
      const q=[...d.querySelectorAll('.chip')].map(c=>{const s=getComputedStyle(c);return [c.className,s.width,s.height,s.borderRadius]});return JSON.stringify([r.t,r.nt,q])}""")
    print(r)
    pg.locator('#tst').screenshot(path='/tmp/t/n0chip.png');b.close()

import asyncio, json
from playwright.async_api import async_playwright
SCAN=open('/tmp/t/fscan.js').read()
VIEWS=[('board','#',None),('line','#l2',None),('stop','#t2-0-0',None),('stoppage','#sBrama%20Wy%C5%BCynna',None),
 ('map','',"document.querySelector('nav.rail [data-nav=map]').click()"),('dep','',"document.querySelector('nav.rail [data-nav=dep]').click()"),
 ('jp','',"document.querySelector('nav.rail [data-nav=jp]').click()"),('news','',"(()=>{const b=document.querySelector('nav.rail [data-nav=news]');b.hidden=false;b.click()})()"),
 ('msip','',"(async()=>{window.ACC_ADMIN=true;document.querySelector('nav.rail [data-nav=guide]').hidden=false;gdOpenT(true);await new Promise(r=>setTimeout(r,1500));const r=IDX.routes.find(x=>x.n==='N1'&&inCity(x));await gdShowLine(r);await new Promise(r=>setTimeout(r,1500));const bb=[...document.querySelectorAll('#gdPick button')].find(x=>/:/.test(x.textContent));if(bb)bb.click()})()")]
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch();R={}
        for W,H,mob in ((1440,900,False),(390,844,True)):
            for name,h,js in VIEWS:
                c=await b.new_context(viewport={'width':W,'height':H},is_mobile=mob,has_touch=mob,timezone_id='Europe/Warsaw')
                pg=await c.new_page();await pg.goto('http://localhost:8765/?miasto=gda'+h);await pg.wait_for_timeout(3500)
                if js: await pg.evaluate(js);await pg.wait_for_timeout(3500)
                R[f'{name}@{W}']=await pg.evaluate(SCAN);await c.close()
        json.dump(R,open('/tmp/t/fs.json','w'),ensure_ascii=False,indent=1)
        for k,v in R.items():
            print('==',k,len(v))
            for x in v[:25]: print('  ',x['row'],'|',' ; '.join(x['sizes']))
        await b.close()
asyncio.run(main())

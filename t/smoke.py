import asyncio
from playwright.async_api import async_playwright
U=['/?miasto=gda','/?miasto=gda#mapa','/?miasto=gda#odjazdy','/?miasto=gda#polaczenia','/?miasto=gda#l2','/?miasto=gda#t2-0-0','/?miasto=gda#c2_4','/?miasto=krk#','/?miasto=km#','/?miasto=gda#sBrama%20Wy%C5%BCynna','/?miasto=gda#msip','/?miasto=prg#mapa']
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch()
        for W,H,mob in ((1440,900,False),(390,844,True)):
            for u in U:
                c=await b.new_context(viewport={'width':W,'height':H},is_mobile=mob,has_touch=mob,timezone_id='Europe/Warsaw')
                pg=await c.new_page();E=[]
                pg.on('pageerror',lambda e:E.append(str(e)[:200]))
                pg.on('console',lambda m:E.append('c:'+m.text[:160]) if m.type=='error' and 'CORS' not in m.text and 'Failed to load' not in m.text else None)
                await pg.goto('http://localhost:8765'+u);await pg.wait_for_timeout(4500)
                txt=await pg.evaluate("(document.querySelector('#app')||{}).innerText?.length||0")
                print(W,u,'errs:',E[:3],'app:',txt)
                await c.close()
        await b.close()
asyncio.run(main())

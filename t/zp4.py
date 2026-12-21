import asyncio, json, sys
from playwright.async_api import async_playwright
JS=open('/tmp/t/zperf3.js').read()
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(args=['--enable-gpu-rasterization','--ignore-gpu-blocklist'])
        for vp,dpr in (((1440,900),1),((390,844),3)):
            c=await b.new_context(viewport={'width':vp[0],'height':vp[1]},device_scale_factor=dpr,timezone_id='Europe/Warsaw')
            pg=await c.new_page();await pg.goto('http://localhost:8765/?miasto=gda');await pg.wait_for_timeout(3500)
            r=await pg.evaluate(JS.replace('.3)','.02)'))
            print(vp,dpr,json.dumps(r))
            await c.close()
        await b.close()
asyncio.run(main())

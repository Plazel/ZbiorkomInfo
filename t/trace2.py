import asyncio, json, sys
from playwright.async_api import async_playwright
JS=open('/tmp/t/zsetup.js').read()
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(args=['--enable-gpu-rasterization','--ignore-gpu-blocklist'])
        res={}
        for veh in (False,True):
            c=await b.new_context(viewport={'width':1440,'height':900},timezone_id='Europe/Warsaw')
            pg=await c.new_page();await pg.goto('http://localhost:8765/?miasto=gda');await pg.wait_for_timeout(3500)
            await pg.evaluate(JS.replace('__VEH__','true' if veh else 'false'))
            await pg.evaluate("MAP.baseMs=__BMS__");await b.start_tracing(page=pg,path=f'/tmp/t/tr_{veh}.json',categories=['devtools.timeline','disabled-by-default-devtools.timeline'])
            await pg.evaluate("""new Promise(res=>{let i=0;const f=()=>{zoomMap(i<40?0.98:1.02);if(++i<80)requestAnimationFrame(f);else res()};requestAnimationFrame(f)})""")
            await b.stop_tracing()
            await c.close()
            ev=json.load(open(f'/tmp/t/tr_{veh}.json'))['traceEvents']
            agg={}
            for e in ev:
                if e.get('ph')=='X' and e.get('dur'):
                    agg[e['name']]=agg.get(e['name'],0)+e['dur']/1000
            res[veh]=sorted(agg.items(),key=lambda x:-x[1])[:14]
        for k,v in res.items(): print(k,[(n,round(d)) for n,d in v])
        await b.close()
asyncio.run(main())

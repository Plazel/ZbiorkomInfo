import sys, asyncio, json
from playwright.async_api import async_playwright
# usage: shot.py url out.png [w h] [js]
async def main():
    url,out=sys.argv[1],sys.argv[2]
    w=int(sys.argv[3]) if len(sys.argv)>3 else 1440; h=int(sys.argv[4]) if len(sys.argv)>4 else 900
    js=sys.argv[5] if len(sys.argv)>5 else ''
    async with async_playwright() as p:
        b=await p.chromium.launch()
        mob = w<700
        c=await b.new_context(viewport={'width':w,'height':h},timezone_id='Europe/Warsaw',locale='pl-PL',is_mobile=mob,has_touch=mob,device_scale_factor=2 if mob else 1)
        pg=await c.new_page(); errs=[]
        pg.on('pageerror',lambda e:errs.append(str(e)))
        pg.on('console',lambda m: errs.append('console:'+m.text) if m.type=='error' else None)
        await pg.goto(url); await pg.wait_for_timeout(4000)
        if js:
            r=await pg.evaluate(js); print('JS:',json.dumps(r,ensure_ascii=False)[:3000]); await pg.wait_for_timeout(1500)
        await pg.screenshot(path=out)
        print('ERRS:',[e for e in errs if 'Failed to load resource' not in e and 'CORS policy' not in e][:10])
        await b.close()
asyncio.run(main())

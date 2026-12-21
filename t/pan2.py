import asyncio, json, sys
from playwright.async_api import async_playwright
STOP=len(sys.argv)>1 and sys.argv[1]=='stop'
JS="""async()=>{const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [x,y]=[S.x,S.y];const [W,H]=mapSvgWH();const k=.06*baseUPP();
 MAP.vb={x:x-W*k/2,y:y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,1200));
 if(%s){const gi=MAP.stopG.indexOf(S);openStopPop(S.name,null,{clientX:200,clientY:300},gi,true);await new Promise(r=>setTimeout(r,2500))}
 document.head.insertAdjacentHTML('beforeend','<style>#mapLabels{display:none!important}</style>');MAP.vbC={...MAP.vb};const ts=[];let t0=performance.now();
 await new Promise(res=>{let i=0;const f=t=>{ts.push(t);MAP.vb.x+=MAP.vb.w*.006;MAP.vb.y+=MAP.vb.h*.002;previewVB();if(++i<120)requestAnimationFrame(f);else res()};requestAnimationFrame(f)});
 const d=ts.slice(1).map((t,i)=>t-ts[i]).sort((a,b)=>a-b);return {hl:MAP.hl.size,med:d[d.length>>1].toFixed(1),p90:d[Math.floor(d.length*.9)].toFixed(1),max:d[d.length-1].toFixed(1)}}"""%('true' if STOP else 'false')
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch()
        for vp,dpr in (((1440,900),1),((390,844),3)):
            c=await b.new_context(viewport={'width':vp[0],'height':vp[1]},device_scale_factor=dpr,timezone_id='Europe/Warsaw')
            pg=await c.new_page();await pg.goto('http://localhost:8765/?miasto=gda#mapa');await pg.wait_for_timeout(5000)
            if '--trace' in sys.argv:
                await b.start_tracing(page=pg,categories=['devtools.timeline','disabled-by-default-devtools.timeline'])
            r=await pg.evaluate(JS);print(vp,dpr,'stop' if STOP else '-',json.dumps(r))
            if '--trace' in sys.argv:
                raw=await b.stop_tracing();ev=json.loads(raw)['traceEvents'];agg={}
                for e in ev:
                    if e.get('ph')=='X' and e.get('dur'):agg[e['name']]=agg.get(e['name'],0)+e['dur']/1000
                print(sorted(((round(v),k) for k,v in agg.items()),reverse=True)[:14])
            await c.close()
        await b.close()
asyncio.run(main())

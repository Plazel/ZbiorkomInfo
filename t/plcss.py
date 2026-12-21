from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1440,'height':900})
    pg.goto('http://localhost:8765/?miasto=gda#mapa');pg.wait_for_timeout(5000)
    print(pg.evaluate("""async()=>{const S=[...MAP.stopG].find(g=>g.name==='Brama Wyżynna');const [W,H]=mapSvgWH();const k=.06*baseUPP();
 MAP.vb={x:S.x-W*k/2,y:S.y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels();await new Promise(r=>setTimeout(r,800));
 openStopPop(S.name,null,{clientX:200,clientY:300},MAP.stopG.indexOf(S),true);await new Promise(r=>setTimeout(r,2500));
 const on=[...document.querySelectorAll('#mapLines polyline.on')];const e=on[0],cs=getComputedStyle(e);
 const off=document.querySelector('#mapLines polyline:not(.on)'),co=getComputedStyle(off);
 const f=c=>['stroke-width','stroke-linejoin','stroke-linecap','vector-effect','shape-rendering','opacity','filter','paint-order','mix-blend-mode','will-change','stroke-dasharray'].map(p=>p+':'+c.getPropertyValue(p)).join('; ');
 return {n:on.length,pts:on.map(x=>x.points.numberOfItems).reduce((a,b)=>a+b,0),on:f(cs),off:f(co),attrs:[...e.attributes].map(a=>a.name+'='+a.value.slice(0,40)).join(' ')}}"""))
    b.close()

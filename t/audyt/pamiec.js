// Pamięć przy długim używaniu: te same kroki w kółko, po każdej rundzie sprzątanie i pomiar sterty JS, elementów i nasłuchów. Przyrost od 2. rundy powinien
// być bliski zera (rundy 0–1 zapełniają pamięci podręczne). NODE_PATH=$(npm root -g) node t/audyt/pamiec.js [VP=390x844] [R=6] [K=linie,przystanki,sekcje,mapa,okna,miasta] [PG=stara.html]
const {chromium}=require('playwright');const {ctxOf}=require('./audyt.js');const PG=process.env.PG,R=+process.env.R||6;
const K={
 linie:['#l6','#t6-0-3','#t2-1-4','#l127','#t127-0-2','#l6-b','#c6_12',''],
 przystanki:['#sBrama%20Wy%C5%BCynna','#sWrzeszcz%20PKP','#sDworzec%20G%C5%82%C3%B3wny',''],
 sekcje:['#odjazdy','#polaczenia','#aktualnosci','#takty','#msip',''],
 mapa:[()=>document.querySelector('nav.rail [data-nav=map]').click(),()=>{MAP.hl=new Set(['6','2']);applyHL();renderLabels()},()=>{const v=MAP.vb;mapGo({x:v.x+v.w*.3,y:v.y+v.h*.3,w:v.w*.35,h:v.h*.35})},()=>openStopPop('Brama Wyżynna','',{clientX:300,clientY:300}),()=>closeStopPop(),()=>{MAP.hl=new Set();applyHL();renderLabels()},()=>document.querySelector('nav.rail [data-nav=tt]').click()],
 okna:['#t2-0-0',()=>document.getElementById('expBtn').click(),()=>{const x=document.querySelector('.pdfPv .depX');x&&x.click()},()=>document.getElementById('topMore').click(),()=>document.body.click(),()=>document.getElementById('cityBtn').click(),()=>document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true})),''],
 miasta:[()=>cityPick('krk'),()=>cityPick('gda'),()=>cityPick('ns'),()=>cityPick('gda')]};
(async()=>{const b=await chromium.launch({args:['--js-flags=--expose-gc']});let bad=0;const L=(process.env.K||Object.keys(K).join()).split(',');
 const one=async k=>{const c=await ctxOf(b,process.env.VP||'1440x900','light','pl'),p=await c.newPage();if(PG)await p.route(u=>u.host==='localhost:8765'&&u.pathname==='/',r=>r.fulfill({path:PG,contentType:'text/html'}));
  const er=[];p.on('pageerror',e=>er.push(e.message.slice(0,120)));await p.goto('http://localhost:8765/?miasto=gda');await p.waitForSelector('.chips');await p.waitForTimeout(3500);const s=await c.newCDPSession(p);await s.send('Performance.enable');
  const M=[];for(let i=0;i<=R;i++){for(const x of K[k]){if(typeof x==='string')await p.evaluate(h=>{if(h)location.hash=h;else{const l=document.querySelector('nav.rail [data-nav=tt]');l.click();if(location.hash&&/^#[ltsc]/.test(location.hash))location.hash=''}},x);else await p.evaluate(x).catch(e=>er.push(String(e).slice(0,160)));await p.waitForTimeout(k==='miasta'?700:k==='mapa'?600:420)}
   for(let g=0;g<3;g++){await s.send('HeapProfiler.collectGarbage');await p.waitForTimeout(40)}
   const m=Object.fromEntries((await s.send('Performance.getMetrics')).metrics.map(q=>[q.name,q.value]));M.push([m.JSHeapUsedSize/1048576,m.Nodes,m.JSEventListeners])}
  const n=R-1,d=[0,1,2].map(j=>(M[R][j]-M[1][j])/n);const zle=d[0]>.6||d[1]>60||d[2]>12;if(zle||er.length)bad++;
  console.log((zle?'ROŚNIE ':'ok     ')+k.padEnd(11)+' na rundę: '+d[0].toFixed(2)+' MB, '+d[1].toFixed(0)+' elementów, '+d[2].toFixed(1)+' nasłuchów | '+M.map(m=>m[0].toFixed(1)+'/'+m[1]+'/'+m[2]).join('  ')+(er.length?' BŁĘDY '+er.slice(0,2).join(' ¦ '):''));await c.close()};
 const Q=[...L];await Promise.all([0,1,2].map(async()=>{while(Q.length)await one(Q.shift())}));console.log('niezaliczone',bad);await b.close()})()

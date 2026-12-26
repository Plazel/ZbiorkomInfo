// Wspólne: strona NetworkMakera z projektem z pliku P, bez bramki logowania; Leaflet z npm (LIBS), kafelki – obrazek zastępczy
const fs=require('fs');
exports.nmPage=async(b,o={})=>{const [w,h]=(process.env.VP||'1440x900').split('x').map(Number);const TILE=fs.readFileSync(__dirname+'/../audyt/tile.png');const L=process.env.LIBS||'/tmp/lib/node_modules';
 const c=await b.newContext({viewport:{width:w,height:h},deviceScaleFactor:+(process.env.DPR||1),serviceWorkers:'block',timezoneId:'Europe/Warsaw',...(o.ctx||{})});
 await c.route(u=>!/localhost/.test(u.host),r=>{const u=r.request().url();if(/leaflet\.(js|css)/.test(u))return r.fulfill({status:200,contentType:/css/.test(u)?'text/css':'text/javascript',body:fs.readFileSync(L+'/leaflet/dist/'+u.split('/').pop()),headers:{'access-control-allow-origin':'*'}});
  if(/cartocdn|openstreetmap|arcgis|geoportal/.test(u))return r.fulfill({status:200,contentType:'image/png',body:TILE,headers:{'access-control-allow-origin':'*'}});if(/fonts\.g/.test(u))return r.continue().catch(()=>{});return r.abort()});
 if(process.env.HTML)await c.route(u=>/localhost/.test(u.host)&&/networkmaker\/$/.test(u.pathname),r=>r.fulfill({status:200,contentType:'text/html; charset=utf-8',body:fs.readFileSync(process.env.HTML,'utf8')}));   // (inna wersja strony do porównania)
 const P=fs.readFileSync(process.env.P,'utf8');await c.addInitScript(j=>{if(!sessionStorage.__n){sessionStorage.__n=1;try{localStorage.setItem('gdn-net',j)}catch(e){}localStorage.setItem('ztm.lang','"pl"')}},P);
 const p=await c.newPage();p.setDefaultTimeout(+(process.env.TMO||60000));const E=[];p.on('pageerror',e=>E.push(e.message+' '+(e.stack||'').split('\n')[1]));const cdp=await c.newCDPSession(p);
 if(o.cpu0)await cdp.send('Emulation.setCPUThrottlingRate',{rate:o.cpu0});const t=Date.now();await p.goto('http://localhost:8765/networkmaker/');await p.waitForFunction(()=>typeof S!=='undefined'&&typeof redraw==='function'&&document.querySelectorAll('#lines .card,#lineList .card,.card').length>0);
 console.log('start',Date.now()-t,'ms');await p.evaluate(()=>{document.getElementById('nmGate')?.remove();[...document.querySelectorAll('body *')].forEach(e=>{if(/Logowanie/.test(e.textContent)&&getComputedStyle(e).position==='fixed')e.remove()});document.documentElement.classList.remove('nmGate');document.documentElement.classList.add('nmReady');window.dispatchEvent(new Event('resize'))});   // (bez resize mapa ma rozmiar 0×0 i niczego nie rysuje)
 await p.waitForFunction(()=>map.getSize().x>0);
 await p.waitForTimeout(o.wait??3500);return {c,p,E,cdp}};

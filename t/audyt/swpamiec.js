// Pamięć urządzenia (service worker): z każdego pliku danych zostaje jedna, najnowsza kopia; bez internetu zapisane rozkłady działają, a niewczytana linia ich nie kasuje;
// po powrocie internetu strona wczytuje się sama. NODE_PATH=$(npm root -g) node t/audyt/swpamiec.js   (PG=, SW= – inna wersja strony / sw.js)
const {chromium}=require('playwright');const fs=require('fs'),http=require('http'),path=require('path');const R=path.resolve(__dirname,'../..');let down=false;
const srv=http.createServer((q,r)=>{if(down){q.socket.destroy();return}const p=decodeURIComponent(new URL(q.url,'http://x').pathname);let f=p==='/'?(process.env.PG||R+'/index.html'):p==='/sw.js'&&process.env.SW||path.join(R,p);
 fs.readFile(f,(e,b)=>{if(e){r.writeHead(404);r.end();return}r.writeHead(200,{'Content-Type':/html$/.test(f)?'text/html':/js$/.test(f)?'text/javascript':/json$/.test(f)?'application/json':'application/octet-stream',Date:new Date().toUTCString()});r.end(b)})});
const keys=p=>p.evaluate(async()=>{const c=await caches.open('zbiorkominfo-v5');return (await c.keys()).map(q=>q.url.replace(location.origin,''))});
(async()=>{await new Promise(z=>srv.listen(8791,z));const b=await chromium.launch(),c=await b.newContext({viewport:{width:1200,height:800}}),p=await c.newPage(),E=[];let bad=0;p.on('pageerror',e=>E.push(e.message));const T=(n,v,x)=>{if(!v)bad++;console.log(v?'ok  ':'BŁĄD',n,x===undefined?'':JSON.stringify(x))};
 await p.addInitScript(()=>{Object.defineProperty(navigator,'connection',{get:()=>({saveData:true}),configurable:true})});
 const B='http://localhost:8791/?miasto=gda',up=()=>p.waitForFunction(()=>{try{return IDX&&!document.documentElement.classList.contains('booting')}catch(e){return false}});
 await p.goto(B);await up();
 /* stan sprzed poprawki: kilka kopii tego samego pliku i numerów wersji */
 await p.evaluate(async()=>{const c=await caches.open('zbiorkominfo-v5');for(const g of ['2026-12-01 01:00','2026-12-09 01:00','2026-12-05 01:00'])await c.put('/data/map.json?g='+encodeURIComponent(g),new Response('{}'));await c.put('/version.json?t=1',new Response('{}'));await c.put('/version.json?t=2',new Response('{}'))});
 await p.evaluate(async()=>{for(const r of await navigator.serviceWorker.getRegistrations())await r.unregister();await navigator.serviceWorker.register('sw.js');await navigator.serviceWorker.ready});await p.waitForTimeout(1200);
 let K=await keys(p);T('porządek przy instalacji',K.filter(x=>/map\.json/.test(x)).length===1&&K.some(x=>/map\.json.*12-09/.test(x))&&!K.some(x=>/version\.json/.test(x)),K.filter(x=>/map|version/.test(x)));
 await p.reload();await up();await p.waitForTimeout(600);
 await p.evaluate(async()=>{for(const g of ['A','B','C']){await (await fetch('data/miasta.json?g='+g)).text();await new Promise(r=>setTimeout(r,150))}await (await fetch('version.json?t=5',{cache:'no-store'})).text()});await p.waitForTimeout(300);
 K=await keys(p);T('jedna kopia po trzech aktualizacjach',K.filter(x=>/miasta\.json/.test(x)).length===1&&K.some(x=>/miasta\.json\?g=C/.test(x))&&!K.some(x=>/version/.test(x)),K.filter(x=>/miasta|version/.test(x)));
 /* linia zapisana na urządzeniu, potem brak internetu */
 const ln=await p.evaluate(()=>{const a=IDX.routes.find(r=>r.id==='2'),o=IDX.routes.find(r=>r.rp&&r.rp!==a.rp&&inCity(r));return [a.id,o.id,a.rp,o.rp]});
 await p.evaluate(id=>{location.hash='#l'+id},ln[0]);await p.waitForSelector('#dirs');await p.waitForTimeout(400);await p.evaluate(()=>{location.hash=''});await p.waitForTimeout(400);
 const n0=(await keys(p)).filter(x=>/\/data\//.test(x)).length;down=true;await c.setOffline(true);await p.reload();await up();
 T('start bez internetu',await p.evaluate(()=>!!document.querySelector('#app>#board')));
 await p.evaluate(id=>{location.hash='#l'+id},ln[0]);await p.waitForSelector('#dirs',{timeout:5000}).catch(()=>{});T('zapisana linia bez internetu',await p.evaluate(()=>!!document.getElementById('dirs')));
 let nav=0;p.on('framenavigated',()=>nav++);await p.evaluate(id=>{location.hash='#l'+id},ln[1]);await p.waitForTimeout(1800);const n1=(await keys(p)).filter(x=>/\/data\//.test(x)).length;
 T('niezapisana linia: komunikat, zapisane dane zostają',n1>=n0&&await p.evaluate(()=>!!document.querySelector('#app>.loading.err')),{przed:n0,po:n1});
 down=false;await c.setOffline(false);await p.waitForSelector('#dirs',{timeout:6000}).catch(()=>{});T('po powrocie internetu linia wczytuje się sama',await p.evaluate(()=>!!document.getElementById('dirs')));
 T('bez błędów',!E.length,E);console.log('niezaliczone:',bad);await b.close();srv.close()})();

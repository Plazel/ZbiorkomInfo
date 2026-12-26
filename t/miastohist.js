// zmiana miasta: Rozkłady nowego miasta i historia od nowa (strzałka przy logo nieaktywna, cofanie nie wraca do starego miasta)
// NODE_PATH=$(npm root -g) [VP=390x844] [PG=index.html] [S=wzorzec] node t/miastohist.js
const {chromium}=require('playwright'),fs=require('fs');
const [w,h]=(process.env.VP||'390x844').split('x').map(Number),PG=process.env.PG||'',S=new RegExp(process.env.S||'.'),png=fs.readFileSync(__dirname+'/zoom/tile.png');
(async()=>{const b=await chromium.launch();let bad=0;
 const st=p=>p.evaluate(()=>({m:city,sek:NAV_CUR,hash:location.hash,i:history.state&&history.state._i||0,strz:!document.getElementById('gdBackTop').disabled,okna:OVL.stack.length,h1:(document.querySelector('#app #board')||document.createElement('i')).getAttribute('aria-label')||'',nazwa:cityName.textContent,ukr:document.body.classList.contains('ovl'),url:new URL(location.href).searchParams.get('miasto'),kurs:!!RUN.d||!!GUIDE.run,zazn:MAP.hl?MAP.hl.size:0,panel:['mapModal','toolsDr','guideModal','jpModal'].filter(i=>!document.getElementById(i).hidden)}));
 const nav=(p,n)=>p.evaluate(n=>document.querySelector(`[data-nav=${n}]`).click(),n);
 const pick=async(p,c)=>{await p.evaluate(()=>document.getElementById('cityBtn').click());await p.waitForTimeout(350);await p.evaluate(c=>document.querySelector(`#cityMenu [data-city=${c}]`).click(),c)};
 const run=async(name,prep,o={})=>{if(!S.test(name))return;const c=await b.newContext({viewport:{width:w,height:h},hasTouch:w<700,isMobile:w<700,timezoneId:'Europe/Warsaw',geolocation:o.geo,permissions:o.geo?['geolocation']:[]});
  await c.route(/cartocdn/,r=>r.fulfill({body:png,contentType:'image/png'}));await c.route(/workers\.dev|tristar|zbiorkom\.live|allorigins|corsproxy|ckan/,r=>r.abort());
  if(o.slow)await c.route(/data\/ix\/byd/,async r=>{await new Promise(z=>setTimeout(z,o.slow));r.continue()});if(o.fail)await c.route(/data\/ix\/byd|data\/index\.json/,r=>r.abort());
  const p=await c.newPage(),err=[];p.on('pageerror',e=>err.push(e.message.slice(0,160)));if(o.init)await p.addInitScript(o.init);
  await p.goto(`http://localhost:8765/${PG}?miasto=gda`);await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'));await p.waitForTimeout(700);
  try{await prep(p);const a=await st(p);const to=o.to||'byd';if(!o.self)await pick(p,to);else await o.self(p);
   let mid=null;if(o.mid){await p.waitForTimeout(o.mid);mid=await st(p)}
   await p.waitForTimeout(o.wait||1300);const z=await st(p);const sek=o.sek||'tt';const e=[];
   if(o.fail){if(z.m!=='gda'||z.sek!=='tt'||z.hash||z.strz||z.i||!await p.evaluate(()=>/Nie udało się/.test(app.textContent)&&cityName.textContent==='Gdańsk'))e.push(JSON.stringify(z))}else{
   if(z.m!==to)e.push('miasto '+z.m);if(z.sek!==sek)e.push('sekcja '+z.sek);if(z.strz)e.push('strzałka aktywna');if(z.i)e.push('_i='+z.i);if(z.okna)e.push('okna');if(z.kurs)e.push('kurs');if(z.zazn)e.push('zaznaczone linie');if(z.url!==to)e.push('adres '+z.url);
   if(sek==='tt'){if(z.hash)e.push('hash '+z.hash);if(!/Rozkłady jazdy/.test(z.h1))e.push('h1 '+z.h1);if(z.ukr)e.push('ukryte');if(z.panel.length)e.push('panele '+z.panel)}
   if(o.check)e.push(...await o.check(p,mid));}
   /* po zmianie: linia i cofnięcie – do listy nowego miasta, strzałka znów nieaktywna */
   if(sek==='tt'&&!o.fail&&!e.length){await p.evaluate(()=>{location.hash='#l'+IDX.routes.find(r=>inCityOf(r,city)).id});await p.waitForTimeout(700);const l=await st(p);if(!l.strz||l.i!==1)e.push('po linii '+JSON.stringify([l.strz,l.i]));await p.evaluate(()=>document.getElementById('gdBackTop').click());await p.waitForTimeout(700);const y=await st(p);if(y.strz||y.hash||y.m!==to||!/Rozkłady/.test(y.h1))e.push('po cofnięciu '+JSON.stringify(y))}
   if(err.length)e.push('BŁĘDY JS '+[...new Set(err)].join(' | '));if(e.length)bad++;console.log((e.length?'ŹLE ':'ok  ')+name+'  przed: '+a.sek+' '+a.hash+' _i='+a.i+(e.length?'  → '+e.join('; '):''))}
  catch(x){bad++;console.log('ŹLE '+name+' wyjątek '+x.message.slice(0,300))}
  await c.close()};
 await run('lista',async p=>{});
 await run('linia-przystanek',async p=>{for(const h of ['#l2','#t2-0-3','#t2-1-4']){await p.evaluate(h=>{location.hash=h},h);await p.waitForTimeout(600)}});
 await run('strona-przystanku',async p=>{await p.evaluate(()=>{location.hash='#s'+encodeURIComponent('Brama Wyżynna')});await p.waitForTimeout(900)});
 await run('mapa-linia',async p=>{await nav(p,'map');await p.waitForTimeout(1500);await p.evaluate(()=>showLineOnMap('2'));await p.waitForTimeout(900)});
 await run('linia-na-mapie',async p=>{await p.evaluate(()=>{location.hash='#l2'});await p.waitForTimeout(600);await p.evaluate(()=>showLineOnMap('2'));await p.waitForTimeout(1500)});
 await run('mapa-tablica',async p=>{await nav(p,'map');await p.waitForTimeout(1500);await p.evaluate(()=>{const s=Object.keys(IDX.stops).find(k=>IDX.stops[k][0]==='Brama Wyżynna');return showStopOnMap(s)});await p.waitForTimeout(1200)});
 await run('mapa-kurs',async p=>{await nav(p,'map');await p.waitForTimeout(1500);await p.evaluate(async()=>{const r=IDX.routes.find(r=>r.id==='2'),L=await loadRoute('2');const d=L.dirs[0],m=(Date.now()-mid0())/60000;const C=[];for(const [k,sh] of depDayKeys())planOf(d,k).forEach(([t,pi])=>C.push([t+sh,pi]));C.sort((a,b)=>Math.abs(a[0]-m)-Math.abs(b[0]-m));const [t0,pi]=C[0],ps=tids(d,pi);RUN.fromMap=true;await openRunOnMap({r,di:0,ps,off:d.prof[pi][1],t0,head:sName(ps[ps.length-1]),sch:true,t:t0},[])});await p.waitForTimeout(1200)});
 await run('polaczenia',async p=>{await nav(p,'jp');await p.waitForTimeout(900)});
 await run('aktualnosci',async p=>{await nav(p,'news');await p.waitForTimeout(700)});
 await run('msip',async p=>{await nav(p,'guide');await p.waitForTimeout(900)});
 await run('odjazdy-menu',async p=>{await nav(p,'dep');await p.waitForTimeout(700)});
 await run('odjazdy-komunikat',async p=>{await p.evaluate(()=>{location.hash='#l2'});await p.waitForTimeout(600);await nav(p,'dep');await p.waitForFunction(()=>DEP.st&&(DEP.st.k||DEP.st)==='ask'||/innym mieście/.test(depEl().textContent),null,{timeout:12000})},{geo:{latitude:53.1235,longitude:18.0084},sek:'dep',wait:3000,self:async p=>{await p.evaluate(()=>[...depEl().querySelectorAll('button')].find(b=>b.textContent.trim()==='Tak').click())}});
 await run('powolne-dane',async p=>{await p.evaluate(()=>{location.hash='#l2'});await p.waitForTimeout(600)},{slow:1500,mid:400,wait:2600,check:async(p,m)=>/Bydgoszcz/.test(m.nazwa)&&m.sek==='tt'&&!m.strz?[]:['w trakcie wczytywania: '+JSON.stringify(m)]});
 await run('brak-danych',async p=>{await p.evaluate(()=>{location.hash='#l2'});await p.waitForTimeout(600)},{fail:true,to:'byd',wait:1500,check:async p=>[]});
 await b.close();console.log('bad',bad)})();

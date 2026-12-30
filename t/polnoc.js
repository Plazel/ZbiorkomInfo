// Trwający kurs przy przejściu przez północ: mSIP i widok kursu na mapie nie mogą przeskoczyć o dobę.
// NODE_PATH=$(npm root -g) node t/polnoc.js  [HTML=stara.html]  – serwer repozytorium na :8765; „niezaliczone: 0”
const {chromium}=require('playwright');let bad=0;const ok=(n,w,x)=>{if(!w)bad++;console.log(w?'ok ':'ZLE',n,x===undefined?'':x)};
(async()=>{const b=await chromium.launch({args:['--host-resolver-rules=MAP zi.test 127.0.0.1']});const p=await(await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block',viewport:{width:390,height:844}})).newPage();p.setDefaultTimeout(60000);
  const er=[];p.on('pageerror',e=>er.push(e.message));await p.route('**/*',r=>/^http:\/\/zi\.test:8765/.test(r.request().url())?r.continue():r.abort());
  await p.clock.install({time:new Date('2026-12-29T23:58:30+01:00')});await p.goto('http://zi.test:8765/'+(process.env.HTML||'')+'?miasto=gda#mapa');await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&typeof MAP!=='undefined'&&MAP.data);
  // kurs, który o północy jest w trasie
  const w=await p.evaluate(async()=>{for(const r of IDX.routes.filter(inCity)){if(!/^N|^\d{1,2}$/.test(r.n))continue;const d=(await lineRunsToday(r)).find(x=>x.t<1438&&x.t0+x.off[x.off.length-1]>1450);if(d){window.K=d;return d.r.n+' '+d.head+' '+d.t0}}return null});ok('kurs przez północ',!!w,w);
  const stan=()=>p.evaluate(()=>({t:K.t0,min:[...document.querySelectorAll('#gdSip .tl')].map(e=>parseInt(e.textContent)||0)}));
  await p.evaluate(()=>{GUIDE.open=true;GUIDE.run={...K,r:K.r,fromStop:true};openRunOnMap({...K,t:K.t0+K.off[0],sch:K.t0+K.off[0],k:0},[])});await p.waitForFunction(()=>RUN.d&&document.querySelector('#runPanel li'));
  const mapa=()=>p.evaluate(()=>({t0:RUN.d.t0,g:GUIDE.run.t0,zost:RUN.d.t0+RUN.d.off[RUN.d.off.length-1]-(Date.now()-mid0())/60000,min:document.querySelectorAll('#runPanel li:not([hidden])').length}));
  const a=await mapa();await p.clock.runFor(150000);const c=await mapa();ok('do końca kursu na mapie',Math.abs(a.zost-c.zost-2.5)<.3,JSON.stringify([a,c]));ok('mSIP od nowego dnia',c.g===a.g-1440);
  ok('zapis mKomputera',await p.evaluate(()=>{MK.run={...K,r:K.r,t0:1430,p:0};mkSaveRun();const k=store.get('ztm.mkRun');MK.run=null;return k.t0===1430&&k.dz===+mid0()}));
  ok('błędy strony',!er.length,er.join(' | '));console.log('niezaliczone:',bad);await b.close();process.exit(bad?1:0)})().catch(e=>{console.error(e);process.exit(1)});

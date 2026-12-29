// Wzorzec Aktualności i utrudnień ze strony (PorownajKomunikaty.kt): OUT=katalog [A=gda,waw,…] [T=2026-12-29T16:20] node t/android/komunikaty.js – serwer repozytorium na :8765.
// Odpowiedzi serwerów zapisywane w katalogu (curl) i podawane obu stronom; brak odpowiedzi = brak u obu.
const {chromium}=require('playwright');const fs=require('fs'),cp=require('child_process');const O=process.env.OUT,A=(process.env.A||'gda,waw,krk,poz,ldz,lub,wro,ber,prg,byd,ns,wej,km').split(','),T=process.env.T?new Date(process.env.T+'+01:00'):new Date();
fs.mkdirSync(O,{recursive:true});const net={};
const czek={},pobierz=u=>czek[u]=czek[u]||new Promise(ok=>{const f=O+'/n'+Object.keys(czek).length;cp.execFile('curl',['-sS','-f','-m','12','-o',f,u],e=>{net[u]=!e&&fs.existsSync(f)?f:null;ok(net[u])})});
(async()=>{const b=await chromium.launch({args:['--host-resolver-rules=MAP zi.test 127.0.0.1']}),out={T:T.getTime(),cities:{},net:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(90000);
    await p.route('**/*',async r=>{const u=r.request().url();if(/^http:\/\/zi\.test:8765/.test(u))return r.continue();if(!/alerts|serviceAlerts|ServiceAlerts|konto\/konfig/.test(u))return r.abort();const f=await pobierz(u);if(!f)return r.abort();r.fulfill({status:200,headers:{'access-control-allow-origin':'*'},body:fs.readFileSync(f)})});
    await p.clock.setFixedTime(T);await p.goto('http://zi.test:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async()=>{const g=alertGrp(city);const w=async g=>g?(await ztmAlerts(g)).map(a=>({t:(a.o0||a).title,i:!!alertInfo(a),...(g.startsWith('rail')?{}:{x:(a.o0||a).text||''}),l:(a.lines||[]).map(String)})):[];
      const l=await w(g),k=typeof RAIL_AL!=='undefined'&&g&&RAIL_AL[g]?await w('rail:'+g):[];return {g,l,k,news:g==='waw'?0:l.filter(a=>a.i).length}});await x.close()}));
  Object.entries(net).forEach(([u,f])=>out.net[u]=f&&f.slice(O.length+1));fs.writeFileSync(O+'/wzorzec.json',JSON.stringify(out));await b.close();
  Object.entries(out.cities).forEach(([c,v])=>console.log(c,'aktualności',v.l.filter(a=>a.i).length,'utrudnienia',v.l.filter(a=>!a.i).length,'kolej',v.k.length))})().catch(e=>{console.error(e);process.exit(1)});

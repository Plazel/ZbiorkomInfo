// Dzień zmiany czasu (28.03.2027 i 31.10.2027): tablica przystanku ma te same godziny co w zwykłą niedzielę. Dane przesunięte o pełne tygodnie, zegar ustawiony
// na 10:20 czasu lokalnego. A=gda S="Brama Wyżynna" P=8765 NODE_PATH=$(npm root -g) node t/dst.js
const {chromium}=require('playwright');const E=process.env,C=E.A||'gda',S=E.S||'Brama Wyżynna',P=E.P||8765;
const add=(s,n)=>{const d=new Date(Date.UTC(+s.slice(0,4),+s.slice(4,6)-1,+s.slice(6)+n));return d.toISOString().slice(0,10).replace(/-/g,'')};
const sh=(t,n)=>t.replace(/"(202[67][01]\d[0-3]\d)"/g,(m,d)=>'"'+add(d,n)+'"').replace(/"x(202[67][01]\d[0-3]\d)"/g,(m,d)=>'"x'+add(d,n)+'"');
(async()=>{const b=await chromium.launch();const run=async(n,iso)=>{const p=await (await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
 if(n)await p.route(/\/data\/(ix\/|rp\/|index\.json)/,async r=>{const x=await r.fetch();await r.fulfill({response:x,body:sh(await x.text(),n)})});
 await p.clock.install({time:new Date(iso)});await p.goto(`http://localhost:${P}/?miasto=${C}`,{waitUntil:'domcontentloaded'});
 await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes&&IDX.routes.filter(inCity).length,null,{timeout:40000});
 const o=await p.evaluate(async([S,c])=>{const g=[];for(const [k,s] of depDayKeys())g.push(...await depFor({n:S,c},k,s));const nowM=(Date.now()-mid0())/60000,naw=(Date.now()-new Date().setHours(0,0,0,0))/60000;
   return {dzis:ymd(new Date()),godz:new Date().toTimeString().slice(0,5),nowM:Math.round(nowM),dawniej:Math.round(naw),dep:g.filter(x=>x.t>=nowM&&x.t<nowM+90).sort((a,b)=>a.t-b.t||NUM_COL.compare(a.r.n,b.r.n)).map(x=>x.r.n+' '+fmtT(x.t))}},[S,C]);
 return {...o,er}};
 const [a,m,l]=await Promise.all([run(0,'2026-12-27T10:20:00+01:00'),run(91,'2027-03-28T10:20:00+02:00'),run(308,'2027-10-31T10:20:00+01:00')]);
 const eq=(x,y)=>JSON.stringify(x.dep)===JSON.stringify(y.dep);for(const x of [a,m,l])console.log(x.dzis,x.godz,'minuta',x.nowM,'(od północy:',x.dawniej+')','odjazdów',x.dep.length,x.dep.slice(0,5).join(', '),x.er.slice(0,2));
 console.log('marzec =',eq(a,m),'październik =',eq(a,l));await b.close()})();

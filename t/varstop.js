// Przystanki tylko na wariantach linii (t/varstop.js): odjazdy depFor, okienko przystanku na mapie i strona przystanku dla Godętowa,
// Bożepola Wielkiego, Lęborka. Przed danymi z polem sv: policzyć je z data/rp do data/ix/tri.json (opis w CLAUDE.md) i potem git checkout.
const {chromium}=require('playwright');(async()=>{const b=await chromium.launch();const ctx=await b.newContext({viewport:{width:1440,height:900},timezoneId:'Europe/Warsaw'});const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));
await p.goto('http://localhost:8765/?miasto=all#mapa');await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(1500);
const r=await p.evaluate(async()=>{const o={};for(const n of ['Godętowo','Bożepole Wielkie','Lębork','Reda','Luzino']){let a=[];for(const [k,sh] of depDayKeys())a.push(...await depFor({n,c:city,poles:[]},k,sh));const now=todayType().min;const f=a.filter(d=>d.t>=now).sort((x,y)=>x.t-y.t);o[n]=a.length+' next: '+f.slice(0,4).map(d=>d.r.n+' '+Math.floor(d.t/60%24)+':'+String(Math.round(d.t%60)).padStart(2,'0')+' →'+d.head).join(', ')}return o});console.log(r);
// popup via map
const gi=await p.evaluate(()=>MAP.stopG.findIndex(G=>G.subs&&G.subs.some(s=>s.name==='Bożepole Wielkie')||G.ps.some(q=>q.name==='Bożepole Wielkie')));
await p.evaluate(gi=>{const G=MAP.stopG[gi];openStopPop('Bożepole Wielkie','',{clientX:700,clientY:400},gi,false)},gi);await p.waitForTimeout(2500);
console.log('popup:',await p.evaluate(()=>document.querySelector('#mapPop .mpB').innerText.slice(0,200)));await p.screenshot({path:'/tmp/t/godpop.png'});
await p.goto('http://localhost:8765/?miasto=all#s'+encodeURIComponent('Godętowo'));await p.waitForTimeout(5000);
console.log('stop page:',(await p.evaluate(()=>document.querySelector('#app').innerText)).slice(0,300).replace(/\n/g,' | '));await p.screenshot({path:'/tmp/t/godsp.png'});
console.log('errs',errs);await b.close()})();

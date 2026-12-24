// Gdańsk 6: odnoga Chełm Witosa w obu kierunkach także przy „Ukryj trasy kursów z/do zajezdni” (H=1) – lista przystanków (tydzień 28.12) i mapa.
// NODE_PATH=$(npm root -g) U=http://localhost:8765 O=/tmp/t H=1 node t/odnoga6.js
const {chromium}=require('playwright');const U=process.env.U||'http://localhost:8765',O=process.env.O||'/tmp/t',H=process.env.H==='1';
(async()=>{const b=await chromium.launch(),c=await b.newContext({viewport:{width:1300,height:900},timezoneId:'Europe/Warsaw'});const E=[];
await c.addInitScript(h=>{localStorage.setItem('ztm.hideDepot',JSON.stringify(h))},H);
const page=async h=>{const p=await c.newPage();p.on('pageerror',x=>E.push(x.message));await p.goto(U+'/index.html?miasto=gda'+h);await p.waitForFunction('window.IDX||typeof IDX!=="undefined"&&IDX');await p.waitForTimeout(3000);return p};
await Promise.all([0,1].map(async D=>{const p=await page('#t6-'+D+'-0');await p.evaluate(()=>{WEEK=1;route()});await p.waitForTimeout(2000);
 console.log('lista, kierunek',D,JSON.stringify(await p.evaluate(()=>[...document.querySelectorAll('.side tr')].map(x=>x.innerText.replace(/\s+/g,' ').trim()).filter(x=>/Witosa|Sikor|Ciesz|Strzy/.test(x)))));
 await p.screenshot({path:`${O}/o6_l${D}.png`});await p.close()}));
const p=await page('#mapa');await p.waitForFunction('MAP.data&&MAP.data.routes["6"]&&MAP.vb',null,{timeout:40000});
console.log('mapa: warianty',await p.evaluate(()=>{const M=MAP.data.routes['6'];return JSON.stringify(lineLets('6').map(l=>[M.lt[l],M.vr.filter(e=>e.l===l&&!(hideDepot&&e.dp)).map(e=>'kier.'+e.d)]))}));
await p.evaluate(()=>{MAP.hl=new Set(['6']);MAP.varOf={};applyHL();const [x,y]=[18617.0,-54338.5];const M=MAP.data.routes['6'],s=M.sn['2217']||M.sn['2218'];MAP.vb={x:s[0]-6,y:s[1]-3,w:12,h:9};applyVB();renderLabels()});await p.waitForTimeout(2500);
for(const [v,d] of [['main','both'],['1','both'],['2','both']]){await p.evaluate(([v,d])=>{const b=document.querySelector(`#mapVar [data-v="${v}"]`);b&&b.click()},[v,d]);await p.waitForTimeout(1800);console.log('panel',v,await p.evaluate(()=>(document.querySelector('#mapVar')||{innerText:''}).innerText.replace(/\s+/g,' ')));await p.screenshot({path:`${O}/o6_m${v}.png`})}
console.log('błędy',E);await b.close()})()

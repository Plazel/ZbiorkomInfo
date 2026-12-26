// Takty (lista kierunków) i Łączenie linii na ekranie: 6 + 11 w Gdańsku – oba kierunki, komputer i telefon. Zrzuty /tmp/t/takty_*.png
const {chromium}=require('playwright');(async()=>{const b=await chromium.launch();
await Promise.all([[1440,900],[390,844]].map(async([w,h])=>{const c=await b.newContext({viewport:{width:w,height:h},timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await c.newPage(),E=[];p.on('pageerror',e=>E.push(e.message));
await p.goto('http://localhost:8765/?miasto=gda');await p.waitForFunction(()=>{try{return IDX.routes.length>0}catch(e){return false}});await p.waitForTimeout(2500);
await p.evaluate(()=>{ACC.user={name:'t',id:'t',role:'admin',mk:{}};ACC.mode='admin';window.ACC_ADMIN=true;store.set('ztm.takt.gda',{lines:['6','11']});openTool('takt')});await p.waitForSelector('#tkDir',{state:'attached'});await p.waitForTimeout(800);
const R=await p.evaluate(async()=>{const s=document.getElementById('tkDir');const o={opcje:[...s.options].map(x=>x.text)};s.value='1';s.dispatchEvent(new Event('change'));await new Promise(r=>setTimeout(r,800));
 o.wybrany=document.getElementById('tkDir').selectedOptions[0].text;o.przyst=document.getElementById('tkStop').options.length;o.tekst=document.getElementById('tkMain').innerText.replace(/\s+/g,' ').slice(0,500);
 const I=n=>IDX.routes.find(r=>r.n===n&&r.t==='tram'&&areaOf(r)==='tri').id;
 o.jeden=[];for(const [x,y] of [['5','10'],['7','1'],['8','1']]){const L=[await loadRoute(I(x)),await loadRoute(I(y))];o.jeden.push([x+'+'+y,...L.map(l=>l.dirs.map(d=>d.pats[0].map(i=>sName(d.stops[i][0])).join(', ')))])}return o});
await p.screenshot({path:`/tmp/t/takty_${w}.png`});
await p.goto('http://localhost:8765/?miasto=gda&x=1#c6_11');await p.waitForSelector('#dirs .dir',{timeout:12000}).catch(async()=>console.log('BRAK łączenia:',p.url(),await p.evaluate(()=>document.getElementById('app').innerText.slice(0,300))));await p.waitForTimeout(800);
R.lacz=await p.evaluate(()=>[...document.querySelectorAll('#dirs .dir')].map(d=>d.querySelector('.dirname').textContent+' '+d.querySelectorAll('.slist button').length));await p.screenshot({path:`/tmp/t/lacz_${w}.png`});
if(w!==1440)delete R.jeden;console.log(w,JSON.stringify(R,null,1),'błędy',E)}));await b.close()})()

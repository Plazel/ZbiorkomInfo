// Okna, panele i stany po kliknięciu – te same sprawdzenia co audyt.js + zrzuty. [VP=…] [TH=…] [F=filtr] [LANG_=de]
const {chromium}=require('playwright');const {ctxOf,CHECK}=require('./audyt.js');const fs=require('fs');const O='/tmp/t/o';fs.mkdirSync(O,{recursive:true});
const G='?miasto=gda';const js=(p,f,a)=>p.evaluate(f,a);
const S={
 menu:[G,async p=>{await p.click('#topMore')}],
 ustaw_rozk:[G,async p=>{await p.click('#topMore');await p.waitForTimeout(200);await p.click('#setBtn')}],
 ustaw_mapa:[G+'#mapa',async p=>{await p.click('#topMore');await p.waitForTimeout(200);await p.click('#setBtn')}],
 ustaw_odj:[G+'#odjazdy',async p=>{await p.click('#topMore');await p.waitForTimeout(200);await p.click('#setBtn')}],
 ustaw_msip:[G+'#msip',async p=>{await p.click('#topMore');await p.waitForTimeout(200);await p.click('#setBtn')}],
 konto:[G,async p=>{await p.click('#topMore');await p.waitForTimeout(200);await p.click('#accTop')}],
 miasto:[G,async p=>{await p.click('#cityBtn')}],
 szukaj:[G,async p=>{if(await p.isVisible('#gsMob'))await p.click('#gsMob');await p.fill('#gsIn','Dworzec')}],
 szukaj_nic:[G,async p=>{if(await p.isVisible('#gsMob'))await p.click('#gsMob');await p.fill('#gsIn','qqqq')}],
 eksport:[G+'#t2-0-0',async p=>{await p.click('#expBtn');await p.waitForTimeout(3500)}],
 okres:[G+'#t2-0-0',async p=>{await js(p,()=>{const b=[...document.querySelectorAll('.lhead button')].find(b=>/Obecnie|Aktuell/i.test(b.textContent));b.click()})}],
 wariant:[G+'#t2-0-0',async p=>{await p.click('td .m, .col .m').catch(()=>{});}],
 laczenie:[G+'#c2_4',async p=>{}],
 linianic:[G+'#t999-0-0',async p=>{}],
 brygada:[G+'#l6-b',async p=>{await p.click('.bgSum')}],
 mapa_linie:[G+'#mapa',async p=>{await js(p,()=>{MAP.hl=new Set(['2','6'].map(n=>IDX.routes.find(r=>r.n===n).id));applyHL()})}],
 mapa_przyst:[G+'#mapa',async p=>{await js(p,()=>{const s=Object.entries(IDX.stops).find(([k,s])=>s[0]==='Brama Wyżynna'&&s[4]==='gda');const [x,y]=proj(s[1][2],s[1][3]);const [W,H]=mapSvgWH();const k=.02*baseUPP()*2;MAP.vb={x:x-W*k/2,y:y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels()});await p.waitForTimeout(1200);await js(p,()=>{const gi=Object.keys(MAP.stopG).find(k=>MAP.stopG[k].subs.some(x=>x.name==='Brama Wyżynna'));openStopPop('Brama Wyżynna','',{clientX:innerWidth/2,clientY:400},gi,true)});await p.waitForTimeout(1500)}],
 kurs:[G+'#t2-0-0',async p=>{await js(p,()=>{const m=document.querySelector('.col td .nx, .col .next, .col .m');(m||document.querySelector('.col [data-t]')).click()});await p.waitForTimeout(1500)}],
 tablica:[G+'#odjazdy',async p=>{await js(p,()=>depStopBoard('Brama Wyżynna'));await p.waitForTimeout(1500)}],
 wybor_przyst:[G+'#odjazdy',async p=>{await js(p,()=>{[...document.querySelectorAll('button')].find(b=>/Wybierz przystanek|Haltestelle wählen/i.test(b.textContent)&&b.offsetParent).click()})}],
 planer:[G+'#polaczenia',async p=>{const I=p.locator('.jpSide input[type=text], .jpSide input[type=search]');await I.nth(0).fill('Brama Wyżynna');await p.waitForTimeout(500);await p.keyboard.press('Enter');await I.nth(1).fill('Jelitkowo');await p.waitForTimeout(500);await p.keyboard.press('Enter');await p.waitForTimeout(300);await js(p,()=>document.getElementById('jpGo').click());await p.waitForTimeout(3500)}],
 takty:[G+'#takty',async p=>{const i=p.locator('#tdTakt input').first();await i.fill('2+6');await p.keyboard.press('Enter');await p.waitForTimeout(1500)}],
 pers:[G,async p=>{await p.click('#topMore');await p.waitForTimeout(200);await js(p,()=>{const b=[...document.querySelectorAll('#topMoreMenu button')].find(b=>/ersonal/.test(b.textContent+b.title));b&&b.click()})}],
 ...(process.env.ADM?{hub_ed:[G+'#hub',async p=>{await js(p,()=>{const b=document.getElementById('hubEdT')||[...document.querySelectorAll('header.top button')].find(b=>/Edytuj|ersonaliz/.test(b.title+(b.getAttribute('aria-label')||'')));b&&b.click()})}],
  konta_dod:[G+'#konta',async p=>{await js(p,()=>[...document.querySelectorAll('#tdAdm button')].find(b=>/Dodaj konto/.test(b.textContent)).click())}],
  ...Object.fromEntries(['voice','spec','skip','perm','comp','exp','ann','ok'].map((k,i)=>['mk_'+i,[G+'#mkomputer-ustawienia',async p=>{const B=p.locator('[data-mka]');if(await B.count()>i)await B.nth(i).click()}]])),
  mk6:[G+'#mkomputer',async p=>{for(const k of ['6'])await p.locator('.mkEnter button',{hasText:/^6$/}).first().click()}]}:{})};
(async()=>{const b=await chromium.launch();const agg={};const f=process.env.F&&process.env.F.split(',');const jobs=[];for(const vp of (process.env.VP||'1440x900,390x844').split(','))for(const k in S)if(!f||f.includes(k))jobs.push([vp,k]);
 const th=process.env.TH||'light',lang=process.env.LANG_||'pl';
 await Promise.all([1,2,3,4].map(async()=>{while(jobs.length){const [vp,k]=jobs.shift();const ctx=await ctxOf(b,vp,th,lang,!!process.env.ADM);const p=await ctx.newPage();p.setDefaultTimeout(6000);const E=[];p.on('pageerror',e=>E.push('PE '+e.message+(e.stack||'').split('\n')[1]));
  try{await p.goto('http://localhost:8765/'+S[k][0],{timeout:30000});await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'),null,{timeout:20000});await p.waitForTimeout(1300);await S[k][1](p)}catch(e){E.push('KROK '+e.message.split('\n')[0])}
  await p.waitForTimeout(700);const id=k+'_'+vp.split('x')[0]+'_'+th+(lang==='pl'?'':'_'+lang);await p.screenshot({path:O+'/'+id+'.png'}).catch(()=>{});const R=await p.evaluate(CHECK).catch(()=>[]);E.forEach(e=>R.push(['ERR',e,'']));
  for(const [a,s,x] of R){if(a==='tiny'||a==='contrast'&&/chip/.test(s)||a==='covered'&&/chip|rail/.test(s+x))continue;const q=a+' | '+s;(agg[q]=agg[q]||{x,w:new Set()}).w.add(id)}await ctx.close()}}));
 for(const [q,v] of Object.entries(agg).sort())console.log(q,'|',String(v.x).replace(/\s+/g,' ').slice(0,90),'|',[...v.w].slice(0,3).join(' ')+(v.w.size>3?' +'+(v.w.size-3):''));await b.close()})();

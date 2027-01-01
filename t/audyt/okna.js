// Okna, panele i stany po kliknięciu – te same sprawdzenia co audyt.js + zrzuty. [VP=…] [TH=…] [F=filtr] [LANG_=de]
const {chromium}=require('playwright');const {ctxOf,CHECK}=require('./audyt.js');const fs=require('fs');const O='/tmp/t/o';fs.mkdirSync(O,{recursive:true});
const G='?miasto=gda';const js=(p,f,a)=>p.evaluate(f,a);
// mKomputer w trakcie jazdy: linia 6, kurs z listy „Kursy bez brygady”, trzeci przystanek
const mkGo=async p=>{await p.waitForSelector('.mkEnter');await js(p,async()=>{const r=IDX.routes.find(x=>x.n==='6'),L=await lineRunsToday(r),d=L[L.length>>1];MK.inbox=[{id:'a',t:Date.now(),s:'Objazd przez Hallera do odwołania.',ack:1},{id:'b',t:Date.now()-9e6,s:'Druga wiadomość',r:1}];MK.run={r,ps:d.ps,off:d.off,t0:d.t0,head:d.head,p:5,duty:'6/03'};MK.man=Date.now();mkRender()});await p.waitForTimeout(1500)};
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
 okres:[G+'#t2-0-0',async p=>{await js(p,()=>{document.querySelector('.lhead [data-wkgo="1"]').click()})}],
 wariant:[G+'#t2-0-0',async p=>{await p.click('td .m, .col .m').catch(()=>{});}],
 laczenie:[G+'#c2_4',async p=>{}],
 linianic:[G+'#t999-0-0',async p=>{}],
 brygada:[G+'#l6-b',async p=>{await p.click('.bgSum')}],
 mapa_linie:[G+'#mapa',async p=>{await js(p,()=>{MAP.hl=new Set(['2','6'].map(n=>IDX.routes.find(r=>r.n===n).id));applyHL()})}],
 mapa_przyst:[G+'#mapa',async p=>{await js(p,()=>{const s=Object.entries(IDX.stops).find(([k,s])=>s[0]==='Brama Wyżynna'&&s[4]==='gda');const [x,y]=proj(s[1][2],s[1][3]);const [W,H]=mapSvgWH();const k=.02*baseUPP()*2;MAP.vb={x:x-W*k/2,y:y-H*k/2,w:W*k,h:H*k};applyVB();renderLabels()});await p.waitForTimeout(1200);await js(p,()=>{const gi=Object.keys(MAP.stopG).find(k=>MAP.stopG[k].subs.some(x=>x.name==='Brama Wyżynna'));openStopPop('Brama Wyżynna','',{clientX:innerWidth/2,clientY:400},gi,true)});await p.waitForTimeout(1500)}],
 kurs:[G+'#t2-0-0',async p=>{await js(p,()=>{const m=document.querySelector('.col td .nx, .col .next, .col .m');(m||document.querySelector('.col [data-t]')).click()});await p.waitForTimeout(1500)}],
 tablica:[G+'#odjazdy',async p=>{await js(p,()=>depStopBoard('Brama Wyżynna'));await p.waitForTimeout(1500)}],
 planer:[G+'#polaczenia',async p=>{const I=p.locator('.jpSide input[type=text], .jpSide input[type=search]');await I.nth(0).fill('Brama Wyżynna');await p.waitForTimeout(500);await p.keyboard.press('Enter');await I.nth(1).fill('Jelitkowo');await p.waitForTimeout(500);await p.keyboard.press('Enter');await p.waitForTimeout(300);await js(p,()=>document.getElementById('jpGo').click());await p.waitForTimeout(3500)}],
 kurs_mapa:[G+'#sBrama%20Wy%C5%BCynna',async p=>{await p.waitForSelector('.miniBoard .mr.tap');await p.locator('.miniBoard .mr.tap').first().click();await p.waitForFunction(()=>RUN&&RUN.d);await p.waitForTimeout(1500)}],
 tablica_dane:[G+'#odjazdy',async p=>{await js(p,async()=>{depCfg.stops=[{n:'Dworzec Główny',c:'gda',poles:[]}];depCfg.stops2=innerWidth>760?[{n:'Wrzeszcz PKP',c:'gda',poles:[]}]:[];depCfg.split=innerWidth>760;depOk();await depLoadData()});await p.waitForTimeout(1500)}],
 msip_jazda:[G+'#msip',async p=>{await js(p,async()=>{const r=IDX.routes.find(x=>x.n==='6'),L=await loadRoute(r.id),d=L.dirs[0],ps=d.pats[0].map(i=>d.stops[i][0]);window.ACC_ADMIN=true;gdChoose({r,ps,off:ps.map((_,i)=>i*2),t0:600,head:d.head,fromStop:true,tst:true,p:12})});await p.waitForTimeout(2000)}],
 msip_wybor:[G+'#msip',async p=>{await js(p,async()=>{await gdShowLine(IDX.routes.find(x=>x.n==='6'))});await p.waitForTimeout(1500)}],
 takty:[G+'#takty',async p=>{const i=p.locator('#tdTakt input').first();await i.fill('2+6');await p.keyboard.press('Enter');await p.waitForTimeout(1500)}],
 pers:[G,async p=>{await p.click('#topMore');await p.waitForTimeout(200);await js(p,()=>{const b=[...document.querySelectorAll('#topMoreMenu button')].find(b=>/ersonal/.test(b.textContent+b.title));b&&b.click()})}],
 ...(process.env.ADM?{hub_ed:[G+'#hub',async p=>{await js(p,()=>{const b=document.getElementById('hubEdT')||[...document.querySelectorAll('header.top button')].find(b=>/Edytuj|ersonaliz/.test(b.title+(b.getAttribute('aria-label')||'')));b&&b.click()})}],
  konta_dod:[G+'#konta',async p=>{await js(p,()=>[...document.querySelectorAll('#tdAdm button')].find(b=>/Dodaj konto/.test(b.textContent)).click())}],
  ...Object.fromEntries(['voice','spec','skip','perm','comp','exp','ann','ok'].map((k,i)=>['mk_'+i,[G+'#zarzadzanie',async p=>{const B=p.locator('[data-mka]');if(await B.count()>i)await B.nth(i).click()}]])),
  ...(process.env.MK?{mk_bryg:[G+'#mkomputer',async p=>{await p.locator('.mkEnter button',{hasText:/^6$/}).first().click();await p.locator('.mkLb').first().click();await p.waitForTimeout(1500)}],
  mk_kurs:[G+'#mkomputer',async p=>{await mkGo(p,0)}],...Object.fromEntries([['mk_menu',['menu']],['mk_spec',['spec']],['mk_poczta',['inbox']],['mk_wyglad',['menu','>set','>look']],['mk_zapow',['menu','>set','>ann']],['mk_zmiana',['rc']]].map(([k,K])=>[k,[G+'#mkomputer',async p=>{await mkGo(p);for(const a of K)await js(p,a=>{if(a==='rc')mkAct('rc');else if(a[0]==='>')mkMenu(a.slice(1));else document.querySelector(`[data-mk=${a}]`).click()},a);await p.waitForTimeout(400)}]])),
  mk6:[G+'#mkomputer',async p=>{for(const k of ['6'])await p.locator('.mkEnter button',{hasText:/^6$/}).first().click()}]}:{})}:{})};
module.exports={S};if(require.main===module)(async()=>{const b=await chromium.launch();const agg={};const f=process.env.F&&process.env.F.split(',');const jobs=[];for(const vp of (process.env.VP||'1440x900,390x844').split(','))for(const k in S)if(!f||f.includes(k))jobs.push([vp,k]);
 const th=process.env.TH||'light',lang=process.env.LANG_||'pl';
 await Promise.all([1,2,3,4].map(async()=>{while(jobs.length){const [vp,k]=jobs.shift();const ctx=await ctxOf(b,vp,th,lang,!!process.env.ADM);const p=await ctx.newPage();p.setDefaultTimeout(6000);const E=[];p.on('pageerror',e=>E.push('PE '+e.message+(e.stack||'').split('\n')[1]));
  try{await p.goto('http://localhost:8765/'+S[k][0],{timeout:30000});await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'),null,{timeout:20000});await p.waitForTimeout(1300);await S[k][1](p)}catch(e){E.push('KROK '+e.message.split('\n')[0])}
  await p.waitForTimeout(700);const id=k+'_'+vp.split('x')[0]+'_'+th+(lang==='pl'?'':'_'+lang);await p.screenshot({path:O+'/'+id+'.png'}).catch(()=>{});const R=await p.evaluate(CHECK).catch(()=>[]);E.forEach(e=>R.push(['ERR',e,'']));
  for(const [a,s,x] of R){if(a==='tiny'||a==='contrast'&&/chip/.test(s)||a==='covered'&&/chip|rail/.test(s+x))continue;const q=a+' | '+s;(agg[q]=agg[q]||{x,w:new Set()}).w.add(id)}await ctx.close()}}));
 for(const [q,v] of Object.entries(agg).sort())console.log(q,'|',String(v.x).replace(/\s+/g,' ').slice(0,90),'|',[...v.w].slice(0,3).join(' ')+(v.w.size>3?' +'+(v.w.size-3):''));await b.close()})();

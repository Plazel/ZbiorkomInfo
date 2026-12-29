// „Widok domyślny” (ustawienia): sekcja po otwarciu strony bez adresu sekcji; odświeżenie zostawia otwartą sekcję, adres linii i sekcji ma pierwszeństwo.
// NODE_PATH=$(npm root -g) node t/start.js   (serwer :8765; konto udawane) – „niezaliczone: 0”, zrzuty /tmp/t/start_*.png
const {chromium}=require('playwright');const {ctxOf}=require('./audyt/audyt.js');let zle=0;const ok=(n,v,x='')=>{if(!v)zle++;console.log(v?'  ok ':'ŹLE  ',n,x)};
const U='http://localhost:8765/?miasto=gda';
(async()=>{const b=await chromium.launch();const H={'access-control-allow-origin':'*','access-control-allow-headers':'*','access-control-allow-methods':'*'};
 const sek=p=>p.evaluate(()=>MAP.open?'map':DEP.open?'dep':TD.view||'tt');
 const idz=async(p,u=U)=>{await p.goto(u);await p.waitForFunction(()=>{try{return !!IDX&&!document.documentElement.classList.contains('booting')}catch(e){return false}},null,{timeout:40000});await p.waitForTimeout(2200);return sek(p)};
 await Promise.all([['390x844',true],['390x844',false],['1440x900',true],['1440x900',false]].map(async([vp,konto])=>{const id=vp+(konto?' konto':' bez konta'),ctx=await ctxOf(b,vp,'light','pl',konto);let D={t:1,st:{},hub:{},hubUI:{}};
  await ctx.route(/workers\.dev\/konto\/dane/,r=>{if(r.request().method()==='PUT')D=JSON.parse(r.request().postData());return r.fulfill({status:200,contentType:'application/json',headers:H,body:JSON.stringify(D)})});
  let p=await ctx.newPage();const E=[];const nowa=async u=>{await p.close();p=await ctx.newPage();p.on('pageerror',e=>E.push(e.message));return idz(p,u)};
  const pocz=vp[0]==='3'&&konto?'hub':'tt';ok(id+' bez wyboru jak dotąd',await nowa()===pocz);
  const panel=async()=>{await p.click('#topMore');await p.waitForTimeout(250);await p.click('#setBtn');await p.waitForTimeout(350)};
  await panel();let w=await p.evaluate(()=>[...document.querySelectorAll('#startSet [data-startv]')].filter(x=>x.offsetParent).map(x=>x.textContent+(x.getAttribute('aria-pressed')==='true'?'*':'')).join(' '));
  ok(id+' wybór',w===(konto?(pocz==='hub'?'Home* Rozkłady Tablica Mapa':'Home Rozkłady* Tablica Mapa'):'Rozkłady* Tablica Mapa'),w);await p.screenshot({path:`/tmp/t/start_${vp}_${konto?1:0}.png`});
  for(const v of ['map','dep',...(konto?['hub']:[]),'tt']){if(await sek(p)!=='tt'&&await sek(p)!=='hub')await nowa(U+'#l6');if(await p.evaluate(()=>document.getElementById('setPanel').hidden))await panel();   /* (Odjazdy mają własne okno ustawień) */
   await p.click(`#startSet [data-startv="${v}"]`);await p.waitForTimeout(1100);const s=await nowa();ok(id+' start: '+v,s===v,s);if(konto){const m=Object.values(D.stM||{}).map(x=>x['ztm.start']).concat((D.st||{})['ztm.start']).filter(Boolean).join();ok(id+' zapis na koncie',m===v,m)}}
  // ostatnia sekcja była inna niż wybrana; odświeżenie zostawia otwartą sekcję
  await p.evaluate(()=>document.querySelector('nav.rail [data-nav="map"]').click());await p.waitForTimeout(1500);await p.reload();await p.waitForTimeout(3500);ok(id+' odświeżenie zostaje na mapie',await sek(p)==='map');
  ok(id+' nowe otwarcie po mapie → Rozkłady',await nowa()==='tt');
  await p.evaluate(()=>store.set('ztm.start','map'));await p.waitForTimeout(1200);ok(id+' adres sekcji ma pierwszeństwo',await nowa(U+'#odjazdy')==='dep');const L=await nowa(U+'#l6');ok(id+' adres linii ma pierwszeństwo',L==='tt',L);
  if(vp[0]==='1'){await nowa(U+'#odjazdy');await p.evaluate(()=>depOpenDlg('view'));await p.waitForTimeout(500);const q=await p.evaluate(()=>[...document.querySelectorAll('#depDlg [data-startv]')].filter(x=>x.offsetParent&&x.getAttribute('aria-pressed')==='true').map(x=>x.textContent).join());ok(id+' w ustawieniach tablicy',q==='Mapa',q);await p.screenshot({path:`/tmp/t/start_dep_${konto?1:0}.png`})}
  ok(id+' bez błędów',!E.length,E.join(' | '));await ctx.close()}));
 console.log('niezaliczone:',zle);await b.close()})();

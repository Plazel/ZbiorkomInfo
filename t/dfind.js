// Odjazdy – ekran wyszukiwania przystanku, zmiana miasta, automatyczne dopasowanie miasta, odświeżanie gestem (Rozkłady/Odjazdy/Aktualności)
// NODE_PATH=$(npm root -g) node t/dfind.js   (serwer :8765; zrzuty /tmp/t/df_*.png)
const {chromium}=require('playwright'),{ctxOf}=require('./audyt/audyt.js');
const GDA=[54.3552,18.6440],SOP=[54.4416,18.5601],KRK=[50.0614,19.9372],OLS=[53.7784,20.4801],GDY=[54.5189,18.5305];
(async()=>{const b=await chromium.launch(),errs=[];let bad=0;
 const T=(n,ok,x)=>{if(!ok)bad++;console.log(ok?'OK  ':'BŁĄD',n,x===undefined?'':JSON.stringify(x))};
 const open=async(pos,{vp='390x844',th='light',url='/?miasto=gda',ls={},ms=400,lang='pl'}={})=>{const ctx=await ctxOf(b,vp,th,lang,false);
  await ctx.addInitScript(([pos,ls,ms])=>{if(!sessionStorage.__g){sessionStorage.__g=1;for(const k in ls)localStorage.setItem(k,JSON.stringify(ls[k]))}window.__pos=pos;
   const G={getCurrentPosition(ok,er,o){setTimeout(()=>window.__pos?ok({coords:{latitude:__pos[0],longitude:__pos[1],accuracy:15}}):er&&er({code:1}),o&&o.enableHighAccuracy?ms*2:ms)},watchPosition(ok){this.getCurrentPosition(ok);return 1},clearWatch(){}};
   Object.defineProperty(navigator,'geolocation',{value:G,configurable:true})},[pos,ls,ms]);
  const p=await ctx.newPage();p.on('pageerror',e=>errs.push(e.message));await p.goto('http://localhost:8765'+url);await p.waitForFunction(()=>IDX&&!document.documentElement.classList.contains('booting'),null,{timeout:30000});return p};
 const dep=p=>p.evaluate(()=>{openDep()}),st=p=>p.evaluate(()=>({st:DEP.st&&DEP.st.k,c:DEP.st&&DEP.st.c,city,stops:depCfg.stops.map(s=>s.n),h:(document.querySelector('.depMsg')||{}).innerText||''}));
 const shot=(p,n)=>p.screenshot({path:'/tmp/t/df_'+n+'.png'});

 const ONLY=process.env.G;   // G=1 – tylko gest
 const saved={'ztm.dep.c.gda':{tv:1,stops:[{n:'Brama Wyżynna',c:'gda',poles:[]}],stops2:[]}};
 if(!ONLY){
 {const p=await open(GDA,{ls:saved,ms:1500});await dep(p);await p.waitForTimeout(700);let s=await st(p);T('pierwsze otwarcie: wyszukiwanie, bez ostatniej tablicy',s.st==='wait'&&!s.stops.length,s);await shot(p,'wait');
  await p.waitForFunction(()=>!DEP.st,null,{timeout:9000});await p.waitForTimeout(2500);s=await st(p);T('znaleziony przystanek',s.stops.length>0,s);await shot(p,'ok');
  await p.evaluate(()=>{closeDep();openDep()});await p.waitForTimeout(200);s=await st(p);T('powrót w trakcie korzystania: tablica od razu',!s.st&&s.stops.length,s);
  await p.reload();await p.waitForFunction(()=>IDX&&DEP.okC);await dep(p);await p.waitForTimeout(200);T('odświeżenie strony: tablica zostaje',!(await st(p)).st);await p.context().close()}
 {const p=await open(null,{ls:saved,th:'dark'});await dep(p);await p.waitForTimeout(1500);const s=await st(p);T('brak zgody → nie znaleziono',s.st==='none',s);await shot(p,'none');
  await p.evaluate(()=>gsGo({k:'s',n:'Brama Wyżynna',a:'gda'}));await p.waitForTimeout(1500);T('wybór ręczny z wyszukiwarki',!(await st(p)).st);await p.context().close()}
 {const p=await open(KRK,{ls:saved});await dep(p);await p.waitForTimeout(3500);let s=await st(p);T('inne miasto → pytanie',s.st==='ask'&&s.c==='krk',s);await shot(p,'ask');
  await p.click('.depYN button:nth-child(2)');await p.waitForTimeout(2500);s=await st(p);T('Nie → miasto bez zmian, brak przystanku',s.st==='none'&&s.city==='gda',s);
  await p.click('#topLoc');await p.waitForTimeout(3000);T('przycisk lokalizacji pyta ponownie',(await st(p)).st==='ask');
  await p.click('.depYN button:nth-child(1)');await p.waitForFunction(()=>city==='krk'&&!DEP.st,null,{timeout:15000});await p.waitForTimeout(1500);s=await st(p);T('Tak → Kraków i najbliższy przystanek',s.stops.length>0,s);await shot(p,'tak');await p.context().close()}
 {const p=await open(KRK,{ls:saved,vp:'1440x900'});await dep(p);await p.waitForTimeout(3500);await shot(p,'ask_pc');await p.context().close()}
 {const p=await open(KRK,{vp:'1440x900',th:'dark',lang:'de'});await dep(p);await p.waitForTimeout(3500);await shot(p,'ask_de');await p.context().close()}
 {const p=await open(OLS,{ls:saved});await dep(p);await p.waitForTimeout(3500);const s=await st(p);T('miasto nieobsługiwane → nie znaleziono',s.st==='none',s);await p.context().close()}
 {const p=await open(SOP,{});await dep(p);await p.waitForTimeout(3000);const s=await st(p);T('Sopot przy wybranym Gdańsku → pytanie',s.st==='ask'&&s.c==='sop',s);await p.context().close()}
 {const p=await open(SOP,{url:'/?miasto=all'});await dep(p);await p.waitForTimeout(3000);const s=await st(p);T('Sopot przy Trójmieście → tablica',!s.st&&s.stops.length,s);await p.context().close()}
 for(const [n,pos,c] of [['Kraków',KRK,'krk'],['Gdynia',GDY,'gdy'],['Olsztyn (nieobsługiwany)',OLS,null],['Gdańsk',GDA,'gda']]){const p=await open(pos,{ls:{'ztm.autoCity':true}});await p.waitForTimeout(3500);const x=await p.evaluate(()=>[city,document.getElementById('cityName').textContent,location.search]);T('automatyczne dopasowanie: '+n,c?x[0]===c:x[0]!==undefined,x);if(c==='krk')await shot(p,'auto');await p.context().close()}
 {const p=await open(KRK,{ls:{'ztm.autoCity':true},url:'/?miasto=gda#odjazdy',ms:900});await p.waitForTimeout(6000);const s=await st(p);T('start w Odjazdach z dopasowaniem: bez pytania',s.city==='krk'&&!s.st&&s.stops.length>0,s);await p.context().close()}
 {const p=await open(KRK,{});await p.click('#topMore').catch(()=>{});await p.waitForTimeout(300);await p.evaluate(()=>document.getElementById('setBtn').click());await p.waitForTimeout(400);await shot(p,'set');await p.click('label[for=autoCitySw]');await p.waitForTimeout(3500);T('włączenie przełącznika zmienia miasto od razu',await p.evaluate(()=>city==='krk'&&store.get('ztm.autoCity')===true));await p.context().close()}
 }
 // gest odświeżania
 /* pole odświeżania: ikona zawsze w całości w swoim pasie, pas nie nachodzi na treść – przy ciągnięciu, cofnięciu palca w górę i przewijaniu w trakcie wczytywania */
 const M=()=>{const s=document.querySelector('.gePtr');if(!s)return null;const r=s.getBoundingClientRect(),id=NAV_CUR==='dep'?'depPanels':NAV_CUR==='news'?'tdNews':'app',c=document.getElementById(id).getBoundingClientRect(),i=s.firstChild.getBoundingClientRect();return {h:Math.round(r.height),over:Math.round(r.bottom-c.top),icon:Math.abs((i.top+i.bottom)/2-(r.top+r.bottom)/2)<1,bg:getComputedStyle(s).backgroundColor,go:s.classList.contains('go')}};
 const pull=async(p,sel,n)=>{const c=await p.context().newCDPSession(p),q=await p.evaluate(s=>{const r=document.querySelector(s).getBoundingClientRect();return [r.left+r.width/2,Math.max(r.top+20,140)]},sel);const t=(type,y)=>c.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{x:q[0],y}]});
  const L=[],mv=async(a,b)=>{for(let i=1;i<=10;i++){await t('touchMove',q[1]+a+(b-a)*i/10);await p.waitForTimeout(16);L.push(await p.evaluate(M))}};
  await t('touchStart',q[1]);await mv(0,120);await shot(p,'ptr_'+n);await mv(120,40);await shot(p,'ptrup_'+n);await mv(40,120);await t('touchEnd');L.push(await p.evaluate(M));const go=L[L.length-1];
  /* przewinięcie w trakcie wczytywania */
  await t('touchStart',400);await t('touchMove',380);for(let y=370;y>=340;y-=10){await t('touchMove',y);await p.waitForTimeout(16);L.push(await p.evaluate(M))}await shot(p,'ptrscr_'+n);await t('touchEnd');
  for(let i=0;i<14;i++){L.push(await p.evaluate(M));await p.waitForTimeout(50)}await p.waitForTimeout(3000);
  const bad=L.filter(x=>x&&(x.over>0||!x.icon)),z=await p.evaluate(()=>[!document.querySelector('.gePtr'),document.getElementById('depPanels').style.transform,scrollY]);T('gest: '+n,!bad.length&&go&&go.go&&go.h===52&&z[0]&&!z[1],[go,bad.slice(0,3),z])};
 /* (Rozkłady przeładowują całą stronę – t/ptrupd.js; tu bez połączenia z version.json, żeby zmierzyć samo pole) */
 {const p=await open(GDA,{ls:saved});await p.route('**/version.json*',r=>r.abort());await pull(p,'#app','rozklady');await p.evaluate(()=>{location.hash='#l'+IDX.routes.find(r=>r.n==='6').id});await p.waitForTimeout(2500);await pull(p,'#app','linia');
  await p.evaluate(()=>openTool('news'));await p.waitForTimeout(1500);await pull(p,'#tdNews','aktualnosci');await dep(p);await p.waitForTimeout(3500);await pull(p,'#depPanels','odjazdy');await p.context().close()}
 console.log('błędy strony:',errs,'niezaliczone:',bad);await b.close()})();

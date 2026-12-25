// Okna (dialogi, menu, panele) na wielu rozmiarach ekranu: ramka okna w całości na ekranie i nad dolną nawigacją, każdy przycisk i pole
// osiągalne (po przewinięciu wnętrza okna widoczne w całości). NODE_PATH=$(npm root -g) node t/oknaciete.js [VP=…] [F=filtr] [SH=1 zrzuty] [LANG_=de] [KB=300 – klawiatura ekranowa]
const {chromium}=require('playwright');const {ctxOf}=require('./audyt/audyt.js');const O='/tmp/t/ok';require('fs').mkdirSync(O,{recursive:true});
const G='?miasto=gda',KO='?miasto=gda#konta';
const P30=Array.from({length:30},(_,i)=>'Jan'+String.fromCharCode(97+i%26)+' Kowalski').join('\n');
const S={
 konta_puste:[KO,()=>admBulkDlg()],
 konta_lista:[KO,t=>{admBulkDlg();const T=document.querySelector('.admBulkT');T.value=t;T.dispatchEvent(new Event('input',{bubbles:true}))},P30],
 konta_tabela:[KO,t=>{admBulkDlg();const T=document.querySelector('.admBulkT');T.value=t;T.dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('[data-bm=tab]').click()},P30],
 konta_gotowe:[KO,()=>admBulkDone(Array.from({length:30},(_,i)=>({fn:'Jan',ln:'Kowalski'+i,login:'kowalski'+i,pw:'ABCD-1234',err:i%7?'':'Nie udało się utworzyć konta.',why:i%7?'':'server'})))],
 osoba:[KO,()=>admWhoDlg(ACC.admin[2])], usun_adm:[KO,()=>admDelAdminDlg(ACC.admin[0])], logowanie:[KO,()=>admAuthDlg(ACC.admin[1],'pw')], kod:[KO,()=>admAuthDlg(ACC.admin[1],'code')],
 hasla:[KO,()=>{ACC.user.mk={...ACC.user.mk,pw:{on:true,min:8,mix:true,dig:true,spec:true}};admPwDlg()}], haslo_wlasne:[KO,()=>{ACC.user.mk={...ACC.user.mk,pw:{on:true,min:8,mix:true,dig:true,spec:true}};accPwChange();document.querySelector('#accPwGen').click()}], konta_kody_stale:[KO,()=>admBulkDone(Array.from({length:12},(_,i)=>({fn:'Jan',ln:'Kowalski'+i,login:'kowalski'+i,pw:'abcdefgh1234'})),'Dodaj konto',null,'code')],
 wiadomosc:[KO,()=>admMsgDlg(ACC.admin[1])], status:[KO,()=>admStatusDlg(ACC.admin[1])], pytanie:[KO,()=>{uiAsk('Usuń konta','Czy na pewno chcesz usunąć wybrane konta? '.repeat(6),'Usuń')}],
 kody_stale:[KO,()=>{admPermAsk(Array.from({length:40},(_,i)=>({id:'x'+i,name:'kowalski'+i,fn:'Jan',ln:'Kowalski',role:'driver'})))}],
 kierowcy:[KO,()=>msgPickDlg()], linie:[KO,()=>batchPickDlg(IDX.routes.filter(r=>(r.a||r.c||'gda')).slice(0,120),()=>{})],
 slupki:[KO,()=>batchStopDlg(Object.entries(IDX.stops).slice(0,150).map(([id,s])=>({key:id,name:s[0],pole:s[1]||'',lines:IDX.routes.slice(0,3)})),()=>{})],
 dostep:[KO,()=>compUDlg({},ACC.admin,Object.keys(typeof COMP_N!=='undefined'?COMP_N:{}),()=>{},()=>{})],
 haslo:[KO,()=>accPwChange()], postep:[KO,()=>{progDlg('Trwa tworzenie kont…')}],
 konto:[G,()=>accOpen()],  personal:[G,()=>persOpen()], personal_zal:[KO,()=>persOpen()], laczenie:[G,()=>openComboDlg()],
 brygada:[G,()=>bgPop(IDX.routes.find(r=>r.n==='6'),'1')], brygady:[G,()=>bgLineDlg(IDX.routes.find(r=>r.n==='6'))],
 tablica:[G+'#odjazdy',()=>depOpenDlg('stops')], tablica2:[G+'#odjazdy',()=>depOpenDlg([...document.querySelectorAll('#depDlg [data-tab]')].pop().dataset.tab)],
 tlo:['?miasto=gda#hub',()=>hubBgDlg()], miasto:[G,()=>document.getElementById('cityBtn').click()],
 komunikat:[G,()=>{const g=alertGrp(city);ALERT_BY[g]={list:[{t:'Zmiana tras linii 2, 6, 11 i 12',title:'Zmiana tras linii 2, 6, 11 i 12',lines:['2','6'],b:'Tekst komunikatu o zmianie trasy. '.repeat(150),body:'Tekst komunikatu. '.repeat(150),text:'Tekst komunikatu. '.repeat(150)}]};alertShow(0,g)}],
 eksport:[G+'#t2-0-0',()=>document.getElementById('expBtn').click()],
 menu:[G,()=>document.getElementById('topMore').click()], ustaw:[G,()=>{document.getElementById('topMore').click();document.getElementById('setBtn').click()}],
 ustaw_mapa:[G+'#mapa',()=>{document.getElementById('topMore').click();document.getElementById('setBtn').click()}], ustaw_odj:[G+'#odjazdy',()=>{document.getElementById('topMore').click();document.getElementById('setBtn').click()}],
 ustaw_msip:[G+'#msip',()=>{document.getElementById('topMore').click();document.getElementById('setBtn').click()}],
 menu_konto:[KO,()=>{document.getElementById('topMore').click();document.getElementById('accTop').click()}], jezyk:[G,()=>{document.getElementById('topMore').click();document.querySelector('#topMoreMenu .langWrap button').click()}],
 wiecej:[KO,()=>navMoreOpen()]};
const SEL='.depDlg:not([hidden])>.depBox,.progDlg>.progBox,#cityMenu:not([hidden]),#topMoreMenu:not([hidden]),#setPanel:not([hidden]),#accMenu:not([hidden]),#navMore:not([hidden]),.expPanel:not([hidden])';
const CHECK=(SEL)=>{const R=[],kb=window.__kb||0,W=innerWidth,H=innerHeight-kb,vis=e=>e.getClientRects().length&&getComputedStyle(e).visibility==='visible';
 const B=[...document.querySelectorAll(SEL)].filter(vis);if(!B.length)return ['BRAK OKNA'];
 const n=document.querySelector('nav.rail'),nr=n&&vis(n)?n.getBoundingClientRect():null;
 for(const b of B){const r=b.getBoundingClientRect(),nm=(b.id?'#'+b.id:'.'+[...b.classList].join('.'));const cx=r.left+20,low=nr&&nr.width>nr.height&&document.elementFromPoint(W/2,Math.min(nr.top+30,H-3))?.closest('nav.rail')?nr.top:H;
  if(!(b.id==='accMenu'&&b.closest('#topMoreMenu')&&W<=760)&&b.parentElement.id!=='coDlg'&&!b.closest('.pdfPvSide')&&(r.top<-1||r.left<-1||r.right>W+1||r.bottom>Math.min(low,H)+1))R.push(nm+' poza ekranem '+[r.left,r.top,r.right,r.bottom].map(Math.round)+' / '+W+'x'+Math.round(Math.min(low,H)));
  let dn=0;const bad=[];for(const e of b.querySelectorAll('button,input:not([type=hidden]),select,textarea,a[href],h2,p,label')){if(!vis(e)||e.closest('.sselList'))continue;const s0=getComputedStyle(e);if(+s0.opacity===0)continue;e.scrollIntoView({block:'nearest',inline:'nearest'});const q=e.getBoundingClientRect();if(q.width<2||q.height<2)continue;let L=0,T=0,RR=W,BB=Math.min(low,H);
    for(let a=e.parentElement;a&&a!==document.body;a=a.parentElement){const c=getComputedStyle(a);if(/auto|scroll|hidden|clip/.test(c.overflowX+c.overflowY)){const z=a.getBoundingClientRect();L=Math.max(L,z.left);T=Math.max(T,z.top);RR=Math.min(RR,z.right);BB=Math.min(BB,z.bottom)}if(c.position==='fixed')break}
    const tall=q.height>BB-T;if(q.left<L-2||q.right>RR+2||(!tall&&(q.top<T-2||q.bottom>BB+2))||BB-T<Math.min(24,q.height)||(/BUTTON|INPUT|SELECT/.test(e.tagName)&&!tall&&s0.pointerEvents!=='none'&&!b.contains(document.elementFromPoint(q.left+q.width/2,q.top+q.height/2))))bad.push((e.id||e.className||e.tagName)+' „'+(e.textContent||e.placeholder||'').trim().slice(0,20)+'” '+[q.left,q.top,q.right,q.bottom].map(Math.round)+' w '+[L,T,RR,BB].map(Math.round));dn++}
  if(bad.length)R.push(nm+' ucięte '+bad.length+'/'+dn+': '+bad.slice(0,3).join('; '));
  for(const a of [b,...b.querySelectorAll('*')]){const c=getComputedStyle(a);if(vis(a)&&/hidden|clip/.test(c.overflowY)&&a.scrollHeight>a.clientHeight+3&&a.clientHeight>10&&!/svg|BUTTON|SPAN|CANVAS/i.test(a.tagName))R.push(nm+' nieprzewijalne '+(a.id||a.className)+' '+a.scrollHeight+'>'+a.clientHeight)}
  b.querySelectorAll('.seg,button').forEach(a=>{if(vis(a)&&a.scrollWidth>a.clientWidth+2&&getComputedStyle(a).overflowX!=='visible'&&getComputedStyle(a).textOverflow!=='ellipsis')R.push(nm+' ucięty napis „'+a.textContent.trim().slice(0,30)+'” '+a.scrollWidth+'>'+a.clientWidth)});
  // (przewijanie w bok – dozwolone tylko w ramkach tabel; tytuł i treść okna od tej samej krawędzi; przyciski okna widoczne bez przewijania)
  for(const a of [b,...b.querySelectorAll('*')]){const c=getComputedStyle(a);if(vis(a)&&/auto|scroll/.test(c.overflowX)&&a.scrollWidth>a.clientWidth+1&&a.clientWidth>10&&!/INPUT|TEXTAREA|TABLE/.test(a.tagName)&&!a.matches('.cmTabs')&&!a.querySelector(':scope>table'))R.push(nm+' przewijanie w bok '+(a.id||a.className)+' '+a.scrollWidth+'>'+a.clientWidth)}
  b.querySelectorAll('*').forEach(e=>{if(e.scrollTop)e.scrollTop=0});b.scrollTop=0}
 for(const b of B){const nm=(b.id?'#'+b.id:'.'+[...b.classList].join('.')),h=b.querySelector('.depHead h2'),y=b.querySelector('.depBody');if(h&&y&&vis(y)){const l=h.getBoundingClientRect().left,k=y.getBoundingClientRect().left+parseFloat(getComputedStyle(y).paddingLeft)+y.clientLeft;if(Math.abs(l-k)>1&&parseFloat(getComputedStyle(y).paddingLeft)>0)R.push(nm+' marginesy '+Math.round(l)+' / '+Math.round(k))}
  const P=[...b.querySelectorAll('.depBody>.accRow:last-child>.accBtn.pri')].filter(vis).pop();if(P){const q=P.getBoundingClientRect(),z=b.getBoundingClientRect();if(q.bottom>z.bottom+1)R.push(nm+' przyciski dopiero po przewinięciu')}}
 if(document.documentElement.scrollTop&&0)R.push('strona');return R};
(async()=>{const b=await chromium.launch();const f=process.env.F&&process.env.F.split(',');let bad=0,n=0;
 const VP=(process.env.VP||'320x568,360x640,390x844,412x915,568x320,844x390,768x1024,820x1180,1000x600,1024x600,1180x820,1280x720,1366x768,1440x900,1920x1080').split(',');
 // okna układane samym CSS: jedno otwarcie i zmiana rozmiaru ekranu; menu i panele ustawiane skryptem – otwierane od nowa w każdym rozmiarze
 const JSP=/^(miasto|menu|ustaw|jezyk|wiecej)/,jobs=[];for(const k in S)if(!f||f.includes(k)){if(JSP.test(k))VP.forEach(v=>jobs.push([k,[v]]));else jobs.push([k,VP])}
 await Promise.all([1,2,3,4,5,6].map(async()=>{while(jobs.length){const [k,vps]=jobs.shift(),u=S[k][0],adm=/konta|hub/.test(u);let ctx;try{ctx=await ctxOf(b,vps[0],process.env.TH||'light',process.env.LANG_||'pl',adm);const p=await ctx.newPage();p.setDefaultTimeout(30000);
    await p.goto('http://localhost:8765/'+u,{timeout:60000});await p.waitForFunction(a=>!document.documentElement.classList.contains('booting')&&typeof IDX!=='undefined'&&IDX&&(!a||(typeof ACC!=='undefined'&&ACC.user)),adm,{timeout:60000});
    if(u===KO)await p.waitForFunction(()=>Array.isArray(ACC.admin));await p.waitForTimeout(500);
    const e=await p.evaluate(([s,a])=>{try{(0,eval)('('+s+')')(a);return ''}catch(e){return 'BŁĄD '+e.message}},[S[k][1].toString(),S[k][2]]);if(e){bad++;console.log(k,e)}await p.waitForTimeout(/brygad/.test(k)?2500:k==='eksport'?3000:500);
    for(const vp of vps){const [w,h]=vp.split('x').map(Number);if(vps.length>1){await p.setViewportSize({width:w,height:h});await p.waitForTimeout(250)}
     if(process.env.KB){await p.evaluate(kb=>{window.__kb=kb;const v=visualViewport;Object.defineProperty(v,'height',{get:()=>innerHeight-kb,configurable:true});v.dispatchEvent(new Event('resize'))},+process.env.KB);await p.waitForTimeout(150)}
     if(process.env.SH)await p.screenshot({path:`${O}/${k}_${vp}.png`});
     const R=await p.evaluate(([c,s])=>(0,eval)('('+c+')')(s),[CHECK.toString(),SEL]);n++;if(R.length){bad++;console.log(k,vp,R.join(' || ').slice(0,420))}}}catch(e){bad++;console.log(k,'BŁĄD TESTU',e.message.split('\n')[0])}
  if(ctx)await ctx.close()}}));console.log('sprawdzone',n,'bad',bad);await b.close()})();

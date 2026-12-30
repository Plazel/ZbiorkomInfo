// Nazwy przystanków w innych językach strony zostają bez zmian, a teksty interfejsu dalej są tłumaczone. NODE_PATH=$(npm root -g) node t/nazwyjez.js [PORT=8765] [V=1]
// 1) każda nazwa z data/ix (wszystkie miasta × 6 języków) przez trEl w zwykłym elemencie; 2) słowa interfejsu równe nazwom przystanków tam, gdzie są interfejsem;
// 3) prawdziwe widoki: strona przystanku, rozkład linii, okno wyboru miasta; 4) komunikaty „Wszystkie linie między przystankami”
const {chromium}=require('playwright');const fs=require('fs');const B='http://localhost:'+(process.env.PORT||8765)+'/';const LG=['en','de','sk','cs','nl','no'];
(async()=>{let bad=0;const zle=(o,x)=>{bad++;console.log('ŹLE',o,x===undefined?'':JSON.stringify(x))};const b=await chromium.launch();
 const N={};for(const f of fs.readdirSync('data/ix')){const j=JSON.parse(fs.readFileSync('data/ix/'+f));const s=new Set(Object.values(j.stops||{}).map(x=>x[0]));for(const r of j.routes||[])for(const e of r.ends||[])s.add(e);N[f.slice(0,-5)]=[...s]}
 const c=await b.newContext({serviceWorkers:'block',timezoneId:'Europe/Warsaw'});const p=await c.newPage();const E=[];p.on('pageerror',e=>E.push(e.message));await p.goto(B+'?miasto=gda');await p.waitForFunction('typeof IDX!=="undefined"&&IDX');
 const R=await p.evaluate(async([N,LG])=>{const o={};for(const l of LG){await i18nLoad(l);LANG=l;I18N_EN_FB=['nl','no'].includes(l);const m=[];let n=0;for(const [f,a] of Object.entries(N)){const IX=IDX;IDX={stops:Object.fromEntries(a.map((x,i)=>[i,[x]]))};const e=document.createElement('b');for(const x of a){n++;const t=trEl(x,e);if(t!==x)m.push(f+': '+x+' → '+t)}IDX=IX}
   o[l]={n,m,ui:['Polska','Koło','Pola','Nowy Sącz','Zamek'].map(x=>trS(x))}}LANG='pl';return o},[N,LG]);
 for(const l of LG){console.log(l,'nazw',R[l].n,'zmienionych',R[l].m.length,'| interfejs:',R[l].ui.join(', '));if(R[l].m.length)zle(l,process.env.V?R[l].m:R[l].m.slice(0,5));if(R[l].ui[0]==='Polska'&&l!=='cs')zle(l+' interfejs',R[l].ui)}
 await c.close();
 // prawdziwe widoki
 const W=[['poz','#sZamek','h1','Zamek'],['tri','#sCmentarz','h1','Cmentarz'],['waw','#s'+encodeURIComponent('Głosków Lipowa'),'h1','Głosków Lipowa'],['poz','#s'+encodeURIComponent('Kobylnica/Stacja'),'h1','Kobylnica/Stacja'],['wro','#s'+encodeURIComponent('Kuźniki (Stacja Kolejowa)'),'h1','Kuźniki (Stacja Kolejowa)']];
 const J=[];for(const l of ['en','de','no'])for(const w of W)J.push([l,...w]);
 await Promise.all([1,2,3].map(async()=>{while(J.length){const [l,m,h,q,naz]=J.shift();const c=await b.newContext({serviceWorkers:'block',timezoneId:'Europe/Warsaw',viewport:{width:1300,height:900}});await c.addInitScript(l=>localStorage.setItem('ztm.lang',JSON.stringify(l)),l);const p=await c.newPage();p.on('pageerror',e=>E.push(l+m+h+e.message));
  await p.goto(B+'?miasto='+(m==='tri'?'gdy':m)+h);await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'),null,{timeout:20000}).catch(()=>{});await p.waitForTimeout(2500);
  const t=await p.evaluate(()=>{const h=document.querySelector('#app h1');return{h:h?h.textContent.trim():'',x:document.querySelector('#app').innerText.slice(0,3000)}});if(!t.h.startsWith(naz))zle(l+' '+m+' '+h,t.h);const o=/Station(?= (Kolejowa|Paliw|Energ))|Voice(k|c)|Gl?inen|GLinien/.exec(t.x);if(o)zle(l+' '+m+h+' treść',o[0]);
  if(h==='#sZamek'){await p.evaluate(()=>document.getElementById('cityBtn').click());await p.waitForTimeout(400);const k=await p.evaluate(()=>[document.querySelector('#cityMenu [data-cty=pl]').textContent,document.querySelector('#cityMenu [data-city=ns]').textContent,document.documentElement.lang]);console.log(l,'wybór miasta:',k.join(', '));if(k[0]==='Polska'||l==='de'&&k[1]!=='Neu Sandez')zle(l+' wybór miasta',k)}
  await c.close()}}));
 // zmiana języka w otwartym widoku i powrót na polski
 {const c=await b.newContext({serviceWorkers:'block',timezoneId:'Europe/Warsaw'}),p=await c.newPage();await p.goto(B+'?miasto=poz#sZamek');await p.waitForTimeout(3500);const r=[];for(const l of ['de','en','pl']){await p.evaluate(l=>setLang(l),l);await p.waitForTimeout(700);r.push(await p.evaluate(()=>document.querySelector('#app h1').textContent.trim()))}console.log('zmiana języka:',r.join(' | '));if(r.some(x=>!x.startsWith('Zamek')))zle('zmiana języka',r);await c.close()}
 if(E.length)zle('błędy strony',E.slice(0,4));console.log('niezaliczone:',bad);await b.close()})();

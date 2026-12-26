/* Odjazdy: za długie kierunki przewijają się w jednym tempie (P=port, V=1 – położenia). W 200 chwilach cyklu przesunięcie każdego = min(przesunięcie najdłuższego, własny koniec)
   („odchył” px), tempo ruchu stałe („tempo” – największa różnica od 32 px/s), po odświeżeniu, zmianie odjazdów i układu żaden nie przeskakuje („skok” px); na końcu widać cały tekst */
const {chromium}=require('playwright');const P=process.env.P||8765;(async()=>{const b=await chromium.launch();let bad=0;
await Promise.all([[1400,1,'dwa panele'],[390,0,'telefon'],[1000,0,'okno'],[800,1,'dwa wąskie']].map(async([w,split,n])=>{const x=await b.newContext({viewport:{width:w,height:850},hasTouch:w<500,timezoneId:'Europe/Warsaw',serviceWorkers:'block'});const p=await x.newPage(),er=[];p.on('pageerror',e=>er.push(e.message));p.setDefaultTimeout(60000);
await p.clock.setFixedTime(new Date('2026-12-28T15:00:00+01:00'));await p.goto(`http://localhost:${P}/?miasto=gda#odjazdy`);await p.waitForTimeout(3500);
await p.evaluate(async split=>{depCfg.stops=[{n:'Dworzec Główny',c:'gda',poles:[]}];depCfg.stops2=split?[{n:'Wrzeszcz PKP',c:'gda',poles:[]}]:[];depCfg.split=!!split;depOk();depCfg.title=depCfg.title2='';await depLoadData()},split);await p.waitForTimeout(1500);
const r=await p.evaluate(()=>{clearInterval(DEP.timer);clearTimeout(DEP.timer);DEP.run++;
 const N=['Gdańsk Lotnisko im. Lecha Wałęsy – Terminal Pasażerski i Dworzec Autobusowy oraz Parking','Orunia Górna-Gdańsk Południe – Pętla Tramwajowa przy Alei Havla','Nowy Port Zajezdnia przez Brzeźno, Letnicę, Stadion','Jelitkowo'];
 const put=k=>{for(const L of DEP.data)L.forEach((d,i)=>{d.head=N[(i+k)%4]});depRender()};put(0);
 const M=()=>[...document.querySelectorAll('#depPanels .mq')],sh=s=>-new DOMMatrix(getComputedStyle(s).transform).m41,ov=s=>s.offsetWidth-s.parentElement.clientWidth+4;
 const an=()=>M().map(s=>s.getAnimations()[0]);const S=M(),A=an(),O=S.map(ov),mx=Math.max(...O),C=A[0].effect.getTiming().duration,st=new Set(A.map(a=>a.startTime)).size;
 let od=0,te=0,pr=null,poz=[],kon=0;for(let i=0;i<200;i++){A.forEach(a=>{a.currentTime=C*i/200});const X=S.map(sh),t=Math.max(...X);X.forEach((v,j)=>{od=Math.max(od,Math.abs(v-Math.min(t,O[j])))});
  if(pr)X.forEach((v,j)=>{const q=Math.abs(v-pr[j])/(C/200)*1000;te=Math.max(te,q-32)});pr=X;if(i%10===0)poz.push(X.slice(0,3).map(Math.round).join('/'));if(t>=mx-.01)kon=Math.max(kon,...S.map((s,j)=>Math.abs(s.getBoundingClientRect().right+4-s.parentElement.getBoundingClientRect().right)))}
 /* przeskoki: dowolna chwila cyklu, odświeżenie bez zmian i z innymi odjazdami (krótszy najdłuższy / dłuższy) */
 const now=()=>document.timeline.currentTime,T=()=>{const m=M();return m.length?Math.max(...m.map(sh)):0};let sk=0,sz=0,sr=0;
 for(let i=0;i<40;i++){put(0);DEP.mq.t=now()-C*i/40;depLayout();const X=M().map(sh);depRender();M().map(sh).forEach((v,j)=>{sk=Math.max(sk,Math.abs(v-X[j]))});depLayout();M().map(sh).forEach((v,j)=>{sr=Math.max(sr,Math.abs(v-X[j]))});
  const a=T(),sv=N[0];N[0]='Klukowo';put(0);if(!M().length){N[0]=sv;continue}/* (wszystko się mieści – nic się nie przewija) */const o1=Math.max(...M().map(ov));sz=Math.max(sz,Math.abs(T()-Math.min(a,o1)));const c=T();N[0]=sv;put(0);sz=Math.max(sz,Math.abs(T()-c))}
 const Z=()=>{put(0);DEP.mq.t=now()-(1600+(Math.min(...O)+30)/.032);depLayout()};Z();return {wiersze:document.querySelectorAll('#depPanels .dRow').length,przewijane:S.length,cykl_s:+(C/1000).toFixed(1),poczatki:st,odchyl:+od.toFixed(2),tempo:+te.toFixed(2),koniec:+kon.toFixed(1),skok:[sk,sr,sz].map(v=>+v.toFixed(2)),poz}});
await p.screenshot({path:`/tmp/t/kier_${w}.png`});const {poz,...q}=r;
const zle=!q.przewijane||q.poczatki!==1||q.odchyl>.1||q.tempo>.5||q.koniec>1||q.skok.some(v=>v>.5)||er.length;if(zle)bad++;console.log(n,JSON.stringify(q),er.slice(0,2));if(process.env.V)console.log(poz.join('  '));await x.close()}));
console.log('bad',bad);await b.close()})()

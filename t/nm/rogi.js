// NetworkMaker: zaokrąglenia jak w ZbiorkomInfo – elementy z ostrymi rogami w głównym widoku, menu i oknach (skaner z t/rogi.js). „ostre: 0”
// P=projekt.json LIBS=…/node_modules NODE_PATH=$(npm root -g) [SH=katalog – zrzuty] [TH=dark] [HTML=stara.html] node t/nm/rogi.js
const {chromium}=require('playwright');const {nmPage}=require('./wsp.js');const {SKAN}=require('../rogi.js');const fs=require('fs');
// celowo proste: panele przy krawędziach okna, zakładki i wiersze list, mapa, tabele
const PR='#top,#side,#side *:is(.tabs,.tabs button,.bar,.bar2,.pane,#diag,#sideFoot),#tools,#routeOpts,.mback,.mh,.mf,.ntBar,#map,.leaflet-pane,.leaflet-pane *:not(.leaflet-popup-content-wrapper,.leaflet-tooltip,.tb,.tn,.badge),table,thead,tbody,tr,td,th,.ttSide,.ttLn,.ttH,.ttH b,.st,.ttSeg button,.tfly button,#amFly button,.nmMenu button,.fsMenu button,.lmM .b,.subB,#sideRz,.eh,.ttRail::before,.schBar,iframe,.chk+.chk';
const M=(id)=>`document.querySelector('${id}').click()`;
const S={glowny:'0',linia:'S.sel=S.lines[0].id;redraw();renderLines()',wariant:"S.sel=S.lines[0].id;redraw();renderLines();document.querySelector('#lines .card.sel .lmB')?.click()",przystanki:"[...document.querySelectorAll('#side .tabs button')][1].click()",infra:"[...document.querySelectorAll('#side .tabs button')][2]?.click()",
 pytanie:"askConfirm('Czy na pewno?')",edycja:'lineDlg(S.lines[0])',tekst:'S.sel=S.lines[0].id;redraw();txDlg()',notatki:'notesDlg()',kategorie:'catDlg()',
 rozklady:"[...document.querySelectorAll('button')].find(b=>/^Rozkłady/.test((b.title||b.dataset.tipT||b.getAttribute('aria-label')||b.textContent).trim()))?.click()",
 menuPlik:"[...document.querySelectorAll('.dd>button,.dd>.b')][0]?.click()",menuEdycja:"[...document.querySelectorAll('.dd>button,.dd>.b')][1]?.click()",menuWidok:"[...document.querySelectorAll('.dd>button,.dd>.b')][2]?.click()",menuDalej:"[...document.querySelectorAll('.dd>button,.dd>.b')][3]?.click()",
 zrodla:"document.querySelector('.srcW .srcB').click()",postep:"typeof nmBusy==='function'&&nmBusy('Trwa wczytywanie…')",
 przystanek:"(()=>{const s=S.stops[5];map.setView(s.ll,16,{animate:false});setTimeout(()=>stopL.eachLayer(l=>{if(l._map&&!window.__o&&map.distance(l.getLatLng(),s.ll)<1){window.__o=1;l.fire('mouseover');l.fire('click',{latlng:l.getLatLng(),originalEvent:new MouseEvent('click')})}}),500)})()"};
(async()=>{const b=await chromium.launch(),f=process.env.F&&process.env.F.split(','),J=Object.keys(S).filter(k=>!f||f.includes(k)),A={};let err=0;if(process.env.SH)fs.mkdirSync(process.env.SH,{recursive:true});const log=console.log;
 await Promise.all([1,2,3].map(async()=>{while(J.length){const k=J.shift();console.log=()=>{};const {c,p,E}=await nmPage(b,{wait:900});console.log=log;
  if(process.env.TH==='dark')await p.evaluate(()=>{document.documentElement.classList.add('dk');document.body.classList.add('dark')});
  await p.evaluate(x=>{(0,eval)(x)},S[k]).catch(e=>{err++;log('KROK',k,e.message.split('\n')[0])});await p.waitForTimeout(1300);
  for(const [t,q,x] of await p.evaluate(([c,a])=>(0,eval)('('+c+')')(a),[SKAN.toString(),PR])){const w=t+' | '+q;(A[w]=A[w]||{x,w:[]}).w.push(k)}
  if(process.env.SH)await p.screenshot({path:`${process.env.SH}/nm_${k}${process.env.TH?'_'+process.env.TH:''}.png`});if(E.length){err+=E.length;log('BŁĄD',k,E[0])}await c.close()}}));
 const L=Object.entries(A).sort();for(const [k,v] of L)log(k,'|',v.x,'|',v.w.slice(0,4).join(' ')+(v.w.length>4?' +'+(v.w.length-4):''));
 log('ostre:',L.filter(([k])=>!/^pelna/.test(k)).length,'błędy:',err);await b.close()})();

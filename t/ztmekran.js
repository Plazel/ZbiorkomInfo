// Godziny WYŚWIETLONE w rozkładzie linii (każdy przystanek, każda kolumna) = strona ZTM (pamięć z t/ztmstrona.py pobierz).
// NODE_PATH=$(npm root -g) U=http://localhost:8765 Z=<katalog pamięci> node t/ztmekran.js 3 8 210
const {chromium}=require('playwright'),fs=require('fs');const U=process.env.U||'http://localhost:8765',Z=process.env.Z;
const nz=n=>n.replace(/\s*\(n\/ż\)/,'');
(async()=>{const b=await chromium.launch();await Promise.all(process.argv.slice(2).map(async l=>{const p=await b.newPage({viewport:{width:1400,height:900},timezoneId:'Europe/Warsaw'}),E=[];p.on('pageerror',e=>E.push(e.message));
await p.goto(U+'/index.html?miasto=gda#t'+l+'-0-0');await p.waitForFunction(()=>document.querySelector('.col .mins'),null,{timeout:40000});
const R=await p.evaluate(async l=>{const L=await loadRoute(l),o=[],w=ms=>new Promise(z=>setTimeout(z,ms));
 for(const wk of [0,1])for(let di=0;di<L.dirs.length;di++){const d=L.dirs[di],TW=endTw(d);for(let si=0;si<d.stops.length;si++){if(TW.of.has(si))continue;
  WEEK=wk;history.replaceState(history.state,'','#t'+l+'-'+di+'-'+si);route();
  for(let i=0;i<60;i++){await w(15);const a=document.querySelector('.side tr.cur,.side tr.on,.side tr[aria-current]');if(document.querySelector('#grid'))break}
  await w(25);const G=wkCols(L.dirs),C=[...document.querySelectorAll('#grid .col')];
  o.push({wk,h:d.head,nm:[si,...(TW.tw.get(si)||[])].map(i=>{const s=IDX.stops[d.stops[i][0]];return s[0]+' '+s[1]}),n:C.length,g:G.map(g=>g.dates),c:C.map(c=>({t:c.innerText.slice(0,40).replace(/\s+/g,' '),m:[...c.querySelectorAll('tr.h')].flatMap(r=>[...r.querySelectorAll('.mins [data-tr]')].map(x=>+r.querySelector('.hr').textContent*60+parseInt(x.textContent)))}))})}}
 return o},l);
let ok=0,dep=0,bad=[],days=new Set(),skip=0;for(const x of R){const ex=day=>{const F=JSON.parse(fs.readFileSync(`${Z}/${l}_${day}.json`)),kd={};F.stops.forEach(s=>{const d=s.u.match(/^rozklad-[^-]*-\d+-(\d)/)[1];(kd[d]=kd[d]||{})[s.kier]=(kd[d][s.kier]||0)+1});const top=d=>Object.entries(kd[d]).sort((a,b)=>b[1]-a[1])[0][0];
  return F.kursy.filter(k=>top(k.d)===x.h).flatMap(k=>k.rows.slice(0,-1).filter(q=>x.nm.includes(nz(q[0]))).map(q=>q[1]%1440)).sort((a,b)=>a-b)};   /* (oczekiwane – ze stron kursów: nie każdy słupek wyjazdu z zajezdni ma u ZTM własną tabliczkę) */
 const zn=g=>g.find(d=>fs.existsSync(`${Z}/${l}_${d}.json`));if(x.n&&x.n<x.g.length&&x.c.every(c=>!/^Soboty, niedziele/.test(c.t)))x.g=x.g.filter(g=>!zn(g)||ex(zn(g)).length);   // (dni bez odjazdów z tego przystanku nie mają kolumny)
 if(x.n===x.g.length-1){const i=x.c.findIndex(c=>/^Soboty, niedziele/.test(c.t));if(i>=0)x.g.splice(i,2,x.g[i].concat(x.g[i+1]))}   // (soboty i niedziele z tymi samymi godzinami = jedna kolumna)
 if(x.n!==x.g.length&&x.n){bad.push(['kolumny',x.h,x.nm,x.n,x.g,x.c.map(c=>c.t)]);continue}
 x.c.forEach((c,i)=>{const day=x.g[i].find(d=>fs.existsSync(`${Z}/${l}_${d}.json`));if(!day){skip++;return}days.add(day);const e=ex(day),m=c.m.map(q=>q%1440).sort((a,b)=>a-b);dep+=m.length;
  if(e.join()===m.join())ok++;else bad.push([day,x.h,x.nm.join('+'),'ZTM',e.length,'ekran',m.length,e.filter(q=>!m.includes(q)).slice(0,5),m.filter(q=>!e.includes(q)).slice(0,5)])})}
console.log(l,'tablice zgodne',ok,'odjazdy na ekranie',dep,'dni',[...days].join(),'bez pobranego dnia',skip,'różne',bad.length,JSON.stringify(bad.slice(0,+process.env.N||12)),'błędy',E)}));await b.close()})()

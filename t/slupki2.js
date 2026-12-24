// Kraniec z dwoma słupkami (endTw/depsTw): jeden wiersz „01 / 02” i wspólny rozkład. Wszystkie linie z data/rp: kursy z krańca = suma kursów
// z jego słupków, każdy wiersz drugiego słupka ukryty, żaden kurs nie zgubiony. P=port, CZ=k/n – część obszarów (równolegle)
const {chromium}=require('playwright');const E=process.env,fs=require('fs');(async()=>{const b=await chromium.launch();
const p=await(await b.newContext({viewport:{width:900,height:900},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.goto(`http://localhost:${E.P||8765}/?miasto=gda#l3`);await p.waitForSelector('.slist li',{timeout:40000});
const [k,n]=(E.CZ||'0/1').split('/').map(Number),F=fs.readdirSync('data/rp').filter((_,i)=>i%n===k),IX=fs.readdirSync('data/ix').map(x=>'data/ix/'+x);
console.log(E.CZ||'',await p.evaluate(async([F,IX])=>{const N={};for(const f of IX){const j=await(await fetch(f)).json();Object.assign(N,j.stops||{})}const old=IDX.stops;IDX.stops=Object.assign({},old,N);
 let dirs=0,ends=0,last=0,deps=0,bad=[],sep=0,ex=[],emp=0;for(const f of F){const J=await(await fetch('data/rp/'+f)).json();for(const id in J)for(const d of J[id].dirs||[]){dirs++;let T;try{T=endTw(d)}catch(e){bad.push(id+' '+e.message);continue}
  const e0=d.pats[0],nm=i=>(IDX.stops[d.stops[i][0]]||[])[0],en=new Set([nm(e0[0]),nm(e0[e0.length-1])]);const o=new Set();d.pats.forEach((q,z)=>{if(z)q.slice(1,-1).forEach(i=>{if(d.stops[i][1]&&en.has(nm(i))&&!T.of.has(i))o.add(i)})});sep+=o.size;
  for(const [e,L] of T.tw){ends++;if(twLast(d,e))last++;ex.push(id+'/'+d.d+' '+twNum(d,e).replace(/<[^>]*>/g,''));const pl=d.plans||[];
   const cnt=i=>pl.reduce((s,P)=>s+P.filter(t=>{const q=d.pats[d.prof[t[1]][0]];return q.slice(0,-1).includes(i)}).length,0);const s=cnt(e)+L.reduce((a,i)=>a+cnt(i),0);
   let g=0;d.plans&&d.plans.forEach((P,pi)=>{const day=Object.keys(d.tp).find(x=>d.tp[x]===pi);const q=tripsOf;g+=P.length?[e,...L].reduce((a,i)=>a+P.filter(t=>d.pats[d.prof[t[1]][0]].slice(0,-1).includes(i)).length,0):0});deps+=s;if(g!==s)bad.push(id);if(!s)emp++;
   const x=d.pats.some(q=>q.slice(0,-1).includes(e)&&L.some(i=>q.slice(0,-1).includes(i)));if(x)bad.push(id+'/'+d.d+' kurs przez oba słupki')}}}
 IDX.stops=old;return JSON.stringify({dirs,krance:ends,koncowe:last,osobno:sep,bezKursow:emp,bad:bad.slice(0,15),nbad:bad.length,ex:ex.slice(0,12)})},[F,IX]),er);await b.close()})()

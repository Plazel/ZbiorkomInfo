// „Łącz linie tego samego koloru” w schematach NetworkMakera: linie jednego koloru jadą jednym pasem wszędzie, gdzie jadą razem (ocena z t/scalanie.mjs).
// PROJ=katalog [N=a,b] [STYL=classic,map] [V=1 – lista miejsc] node t/nm/scal.js   (projekty: t/nm/sieci.py) – „niezaliczone: 0”
const {chromium}=require('playwright');const fs=require('fs'),path=require('path'),W=require('./wsp.js');
(async()=>{const {ocen,punkty}=await import(path.join(__dirname,'../scalanie.mjs')),b=await chromium.launch(),D=process.env.PROJ,V=+process.env.V||0;let zl=0;
 for(const n of (process.env.N||'gdatram').split(',')){process.env.P=D+'/'+n+'.json';const {c,p}=await W.nmPage(b,{wait:300});
  for(const st of (process.env.STYL||'classic,map').split(','))for(const mc of [true,false]){const r=await p.evaluate(async([st,mc])=>{UI.schStyle=st;UI.schMc=mc;let k=null;const o=schRun;schRun=async function(D,...a){const R=await o.call(this,D,...a);k={L:D.lines.map((l,i)=>({id:l.g0,k:l.color,d:R.lines[i]?R.lines[i].d:'',w:l.w})),S:R.stops.map(s=>({n:s.n,l:s.ls,b:s.S.map(x=>x.flat())}))};return R};try{await buildSchema(()=>{})}finally{schRun=o}return k},[st,mc]);
   const [q,F,all]=ocen(r.L.map(l=>({...l,P:l.d?punkty(l.d):[]})),r.S),ok=!all||(mc?q<=8:q>=60);if(!ok)zl++;
   console.log(ok?'OK ':'ŹLE',n,st,mc?'łączenie włączone':'wyłączone','osobno',q.toFixed(1)+'%','miejsc',F.length);if(V&&mc)F.slice(0,12).forEach(x=>console.log('   ',x.join(' · ')))}
  await c.close()}
 await b.close();console.log('niezaliczone:',zl);process.exit(zl?1:0)})()

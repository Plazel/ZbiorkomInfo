// Schematy sieci NetworkMakera: zrzuty i czas. PROJ=katalog z projektami (t/nm/sieci.py), OUT=katalog, [N=gdatram,gdy] [STYL=cur,classic,map] [HTML=inna wersja strony] [MC=1] node t/nm/schemat.js
const {chromium}=require('playwright');const fs=require('fs'),path=require('path');const W=require('./wsp.js');
const shot=exports.shot=async(b,html,png,o={})=>{const h=fs.readFileSync(html,'utf8'),svg=h.slice(h.indexOf('<svg id="sv"'),h.indexOf('</svg></div>')+6),css=(h.match(/<style>([\s\S]*?)<\/style>/)||[])[1].match(/:root\{[^}]*\}/)[0];
 const v=svg.match(/viewBox="([^"]+)"/)[1].split(' ').map(Number),R=o.r||v,w=o.w||2000,k=w/R[2],H=Math.round(R[3]*k),q=await b.newPage({viewport:{width:w,height:Math.min(H,5000)}});
 await q.setContent('<style>'+css+'body{margin:0;background:#fff}svg{display:block}</style>'+svg.replace(/viewBox="[^"]+"/,`viewBox="${R.join(' ')}" width="${w}" height="${H}"`).replace(/<image [^>]*>/g,''));await q.screenshot({path:png});await q.close();return v};
if(require.main===module)(async()=>{const D=process.env.PROJ,O=process.env.OUT;fs.mkdirSync(O,{recursive:true});const names=process.env.N?process.env.N.split(','):fs.readdirSync(D).filter(f=>/\.json$/.test(f)).map(f=>f.replace('.json',''));
 const b=await chromium.launch();
 for(const n of names){process.env.P=path.join(D,n+'.json');const {c,p,E}=await W.nmPage(b,{wait:600});
  for(const st of (process.env.STYL||'cur').split(',')){
   const r=await p.evaluate(async([st,mc])=>{UI.schStyle=st==='cur'?'':st;UI.schMc=mc;UI.dark=false;document.body.classList.remove('dark');const t=performance.now();const h=await(typeof schCore==='function'?buildSchema(()=>{}):buildSchema(1,async()=>{}));   /* (dawna wersja: odstęp, postęp) */return{h,t:performance.now()-t,dbg:window.__SCH||null}},[st,process.env.MC==='1']);
   if(!r.h){console.log(n,st,'brak');continue}
   const f=path.join(O,n+'_'+st);fs.writeFileSync(f+'.html',r.h);
   const m=await shot(b,f+'.html',f+'.png');
   console.log(n,st,Math.round(r.t)+' ms',m.map(Math.round).join(' '),r.dbg?JSON.stringify(r.dbg):'')}
  if(E.length)console.log('BŁĘDY',E);await c.close()}
 await b.close()})()

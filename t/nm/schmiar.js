// Pomiar poprawności schematów NetworkMakera (na gotowym SVG, więc działa też na dawnej wersji strony: HTML=plik):
//  skos  – % długości linii poza kierunkami co 45° (bez łuków; styl „Mapa” pomijany)
//  obok  – % wspólnych odcinków (dwa kolejne przystanki tych samych linii), na których linie nie leżą obok siebie (pusta przerwa między nimi; inne linie tej samej ulicy pomiędzy – dobrze)
//  obce  – przystanki linii, których symbol nie leży na jej przebiegu;  brak – przystanki bez symbolu;  wstecz – przystanki w złej kolejności na linii
// PROJ=katalog [N=a,b] [STYL=cur,classic,map] [HTML=inna wersja] [MC=1] node t/nm/schmiar.js
const {chromium}=require('playwright');const fs=require('fs'),path=require('path');const W=require('./wsp.js');
(async()=>{const D=process.env.PROJ,names=process.env.N?process.env.N.split(','):fs.readdirSync(D).filter(f=>/\.json$/.test(f)).map(f=>f.replace('.json',''));const b=await chromium.launch();
 for(const n of names){process.env.P=path.join(D,n+'.json');const {c,p,E}=await W.nmPage(b,{wait:600});
  for(const st of (process.env.STYL||'cur').split(',')){
   const r=await p.evaluate(async([st,mc])=>{UI.schStyle=st==='cur'?'':st;UI.schMc=mc;UI.dark=false;const t0=performance.now();
    const h=await(typeof schCore==='function'?buildSchema(()=>{}):buildSchema(1,async()=>{}));if(!h)return null;const ms=Math.round(performance.now()-t0);
    const box=document.createElement('div');box.style.cssText='position:absolute;left:0;top:0;visibility:hidden';box.innerHTML=h.slice(h.indexOf('<svg id="sv"'),h.indexOf('</svg></div>')+6);document.body.append(box);
    const num=s=>(s.match(/-?\d+(\.\d+)?/g)||[]).map(Number),byN=new Map();
    // symbole przystanków: punkty belki (nowa wersja – ścieżka, dawna – prostokąt z obrotem, strzałka – wielokąt)
    box.querySelectorAll('.sp').forEach(g=>{const ti=g.querySelector('title').textContent.replace(/ – przystanek w jednym kierunku$/,''),P=[];const m=g.getCTM().inverse();
     g.querySelectorAll('path,rect,polygon,circle').forEach(e=>{const q=e.getBBox(),M=m.multiply(e.getCTM()),pt=(x,y)=>[M.a*x+M.c*y+M.e,M.b*x+M.d*y+M.f];if(e.tagName==='path'){const L=e.getTotalLength();for(let s=0;s<=L;s+=3){const z=e.getPointAtLength(s);P.push(pt(z.x,z.y))}}
      else{const k=Math.max(1,Math.ceil(Math.max(q.width,q.height)/4));for(let i=0;i<=k;i++)P.push(q.width>q.height?pt(q.x+q.width*i/k,q.y+q.height/2):pt(q.x+q.width/2,q.y+q.height*i/k))}});
     const o=byN.get(ti)||[];o.push({P,ls:(g.dataset.ls||'').split(' ')});byN.set(ti,o)});
    const LN=[...box.querySelectorAll('.ln')].map(g=>{const e=g.querySelector('.lc'),L=e.getTotalLength(),S=[];for(let s=0;s<=L;s+=5){const q=e.getPointAtLength(s);S.push([q.x,q.y])}return{id:g.dataset.l,i:+g.dataset.i,S,w:+e.getAttribute('stroke-width'),l:null}});
    let tot=0,sk=0;LN.forEach(l=>{for(let i=2;i<l.S.length-1;i++){const a=l.S[i-1],c=l.S[i],d=l.S[i+1],z=l.S[i-2],t=(u,v)=>Math.atan2(v[1]-u[1],v[0]-u[0]),df=(x,y)=>Math.abs(Math.atan2(Math.sin(x-y),Math.cos(x-y)));const T=t(a,c);if(df(T,t(c,d))>.01||df(T,t(z,a))>.01)continue;tot++;const k=T/(Math.PI/4);if(Math.abs(k-Math.round(k))>.03)sk++}});
    const lines=orderedLines().filter(l=>!l.hidden&&l.stops.length>1),U=units(true),UU=new Map();U.forEach(u=>u.members.forEach(m=>UU.set(m.id,u)));
    const nmu=u=>u.members[0].name.replace(NUMRE,'$1');let br=0,ob=0,ws=0,ile=0;const seg=new Map(),zle=[];
    // przebieg linii o danym id może być rozłożony na kilka ścieżek (warianty) – przystanki sprawdzane na ścieżce o tym samym tytule
    const tl=new Map();[...box.querySelectorAll('.ln')].forEach((g,k)=>{tl.set(g.querySelector('title').textContent+'|'+g.dataset.l+'|'+(tl.has(g.querySelector('title').textContent+'|'+g.dataset.l+'|')?k:''),k)});
    lines.forEach(l=>{const t='Linia '+l.num+': '+routeText(l);let best=null;[...tl.entries()].filter(([k])=>k.startsWith(t+'|'+(l.par||l.id)+'|')||k.startsWith(t+'|'+l.id+'|')).forEach(([,k])=>{const X=LN[k];const us=[];l.stops.forEach(id=>{const u=UU.get(id);if(u&&us[us.length-1]!==u)us.push(u)});
      let miss=0,off=0,back=0,last=0;const at=[],bad=[];us.forEach(u=>{const c=byN.get(nmu(u));if(!c){miss++;at.push(null);bad.push(nmu(u)+' (brak)');return}
       const hit=[];X.S.forEach((q,i)=>{if(c.some(o=>o.P.some(p=>Math.hypot(p[0]-q[0],p[1]-q[1])<=X.w/2+5)))hit.push(i)});if(!hit.length){off++;at.push(null);bad.push(nmu(u));return}
       const f=hit.find(i=>i>=last-2);if(f===undefined){back++;at.push(null);bad.push(nmu(u)+' (kolejność)');return}
       let e=f;while(hit.includes(e+1))e++;const m=(f+e)>>1;at.push(m);last=m});
      const v=miss+off+back;if(!best||v<best.v)best={v,miss,off,back,at,us,X,n:us.length,bad}});
     if(!best){if(l.dir!=='B')zle.push(l.num+': brak linii');return}   /* (POWRÓT bez własnych przystanków nie jest rysowany) */
     if(l.dir==='B'&&best.back>best.n/2)return;ile+=best.n;br+=best.miss;ob+=best.off;ws+=best.back;if(best.bad.length)zle.push(l.num+(l.par?'w':'')+': '+best.bad.slice(0,4).map(x=>{const c=byN.get(x.replace(/ \((brak|kolejność)\)$/,''));return x+(c?' '+c.map(o=>'@'+o.P[0].map(Math.round).join(',')).join(''):'')}).join(', '));
     for(let i=1;i<best.us.length;i++){if(best.at[i]==null||best.at[i-1]==null)continue;const a=best.us[i-1].key,c=best.us[i].key,k=a<c?a+'|'+c:c+'|'+a;let o=seg.get(k);if(!o)seg.set(k,o=new Map());const g=l.par||l.id;if(!o.has(g))o.set(g,{X:best.X,q:best.X.S[(best.at[i]+best.at[i-1])>>1],n:nmu(best.us[i-1])+' – '+nmu(best.us[i])})}});
    let par=0,far=0;const fl=[];seg.forEach(o=>{const A=[...o.values()];if(A.length<2)return;for(let i=1;i<A.length;i++){let d=1e9,z0=null;const q0=A[i].q;A.forEach((z,j)=>{if(j!==i)z.X.S.forEach(q=>{const v=Math.hypot(q[0]-q0[0],q[1]-q0[1]);if(v<d){d=v;z0=q}})});par++;
     // (między nimi mogą jechać inne linie tej samej ulicy – odstęp jest wtedy cały zajęty liniami)
     let wolne=false;if(d>A[i].X.w+4&&z0)for(let t=0;t<=d;t+=3){const x=q0[0]+(z0[0]-q0[0])*t/d,y=q0[1]+(z0[1]-q0[1])*t/d;if(!LN.some(l=>l.S.some(q=>Math.hypot(q[0]-x,q[1]-y)<l.w/2+3.5))){wolne=true;break}}
     if(wolne){far++;fl.push(A[i].n+' '+Math.round(d)+' @'+q0.map(Math.round).join(','))}}});box.remove();
    return{ms,skos:(100*sk/tot).toFixed(1),par,far,fl:fl.slice(0,8),ile,br,ob,ws,zle:zle.slice(0,12)}},[st,process.env.MC==='1']);
   if(!r){console.log(n,st,'brak');continue}
   console.log(`${n} ${st}: ${r.ms} ms, skos ${r.skos} %, obok ${r.far}/${r.par}, przystanki ${r.ile}: brak ${r.br}, obce ${r.ob}, wstecz ${r.ws}`);if(process.env.V)console.log('  ',r.fl.join('; '),'\n  ',r.zle.join(' | '))}
  if(E.length)console.log('BŁĘDY',E);await c.close()}
 await b.close()})()

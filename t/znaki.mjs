/* Schematy na mapie: znaki przystanków i położenie krańców względem mapy (bez przeglądarki).
   node t/znaki.mjs [katalog=data/schemat] [miasto_zestaw,…] [V=1 – lista miejsc]
   złożone  – znaki z kilku prostokątów (ma ich być najwyżej ok. 1 %, tylko na największych skrzyżowaniach);
   dwa razy – ten sam przystanek (nazwa, do 300 m) w dwóch miejscach schematu (Jelitkowo); 
   obrócone – krańce, od których połowa przystanków z okolicy (300–1500 m) leży na schemacie w kierunku innym niż na mapie o ponad 60°;
   obcy id  – dwa miejsca schematu z jednym identyfikatorem, choć linia staje przy dwóch różnych przystankach o tej nazwie (dotknięcie „3 Maja” w Gdyni otwierało tablicę w Sopocie) */
import fs from 'node:fs';import path from 'node:path';import {fileURLToPath} from 'node:url';
const R=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..'),dir=process.argv[2]||R+'/data/schemat',only=(process.argv[3]||'').split(',').filter(Boolean),V=process.env.V;
const IX=JSON.parse(fs.readFileSync(R+'/data/index.json','utf8')),I=IX.stops,MP={};fs.readdirSync(R+'/data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(MP,JSON.parse(fs.readFileSync(R+'/data/'+f,'utf8')).routes));
/* inny przystanek o tej samej nazwie (dalej niż 1 km), przy którym staje linia tego znaku */
const inny=(l,id)=>{const g=I[id];return((MP[l]||{}).vr||[]).some(v=>v.s.some(x=>{const q=I[x];return q&&q[0]===g[0]&&Math.hypot((q[2]-g[2])*111320,(q[3]-g[3])*65000)>1000}))};const med=a=>a.sort((x,y)=>x-y)[a.length>>1];
let zZ=0,zL=0,zD=0,zK=0,zO=0,zB=0;
fs.readdirSync(dir).filter(f=>/^\w+(-o)?\.json$/.test(f)&&!/^(spis|odcisk)/.test(f)&&(!only.length||only.some(o=>f.replace('.json','').startsWith(o)))).sort().forEach(f=>{const D=JSON.parse(fs.readFileSync(path.join(dir,f),'utf8'));if(!D.S)return;
 const P=D.S.filter(s=>s.id&&I[s.id]).map(s=>{let x=0,y=0,w=0;s.b.forEach(b=>{const l=Math.hypot(b[2]-b[0],b[3]-b[1])+1;x+=(b[0]+b[2])/2*l;y+=(b[1]+b[3])/2*l;w+=l});const g=I[s.id],k=Math.cos(g[2]*Math.PI/180);return{n:s.n,T:s.T,m:s.b.length,x:x/w,y:y/w,X:g[3]*111320*k,Y:-g[2]*111320}});
 const zl=D.S.filter(s=>s.b.length>1);let dw=[],kr=0,ob=[];const ile=new Map();D.S.forEach(q=>q.id&&ile.set(q.id,(ile.get(q.id)||0)+1));const obcy=D.S.filter(q=>ile.get(q.id)>1&&I[q.id]&&q.l.some(i=>D.L[i]&&inny(D.L[i][0],q.id))).map(q=>q.n);zB+=obcy.length;const N=new Map();P.forEach(p=>(N.get(p.n)||N.set(p.n,[]).get(p.n)).push(p));
 N.forEach((a,n)=>{for(let i=1;i<a.length;i++)if(a.slice(0,i).some(b=>Math.hypot(a[i].X-b.X,a[i].Y-b.Y)<300))dw.push(n)});
 P.forEach(p=>{if(!p.T)return;const o=[];P.forEach(q=>{const d=Math.hypot(p.X-q.X,p.Y-q.Y);if(q===p||d<300||d>1500)return;let a=Math.abs(Math.atan2(q.Y-p.Y,q.X-p.X)-Math.atan2(q.y-p.y,q.x-p.x))*180/Math.PI;if(a>180)a=360-a;o.push(a)});if(o.length<3)return;kr++;const m=med(o);if(m>60)ob.push([Math.round(m),p.n])});
 zZ+=D.S.length;zL+=zl.length;zD+=dw.length;zK+=kr;zO+=ob.length;ob.sort((a,b)=>b[0]-a[0]);
 console.log(f.replace('.json','').padEnd(18),'przystanki',String(D.S.length).padStart(5),' złożone',String(zl.length).padStart(3),' dwa razy',String(dw.length).padStart(2),' krańce',String(kr).padStart(3),' obrócone',String(ob.length).padStart(3),obcy.length?' OBCY ID '+obcy.length+': '+obcy.slice(0,5).join(', '):'');
 if(V){if(zl.length)console.log('   złożone:',zl.map(s=>s.n+' '+s.b.length).slice(0,+V*20).join(', '));if(dw.length)console.log('   dwa razy:',dw.join(', '));if(ob.length)console.log('   obrócone:',ob.slice(0,+V*20).map(o=>o[1]+' '+o[0]+'°').join(', '))}});
console.log('RAZEM przystanki',zZ,'złożone',zL,'('+(100*zL/zZ).toFixed(2)+' %)  dwa razy',zD,' krańce',zK,' obrócone',zO,'('+(100*zO/Math.max(1,zK)).toFixed(1)+' %)  obcy id',zB);

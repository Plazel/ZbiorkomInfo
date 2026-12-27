// Pętla na krańcu: linia dojeżdża do jednego przystanku, a w przeciwną stronę odjeżdża z innego, do 700 m dalej (10 w Nowym Porcie: Zajezdnia → Władysława IV) – na schemacie ma być narysowana bez przerwy.
//   node t/krance.mjs [katalog=data/schemat] [miasto_zestaw,…]     V=1 – lista krańców. „urwane: 0”
import fs from 'node:fs';import {wejscie} from '../schematy.mjs';
const R=new URL('..',import.meta.url).pathname,js=f=>JSON.parse(fs.readFileSync(f,'utf8')),K=process.argv[2]||R+'data/schemat',V=+process.env.V||0,hyp=Math.hypot;
const I=js(R+'data/index.json'),M={},CW=js(R+'reczne/schemat_litery.json');fs.readdirSync(R+'data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js(R+'data/'+f).routes));
const F=(process.argv[3]?process.argv[3].split(','):fs.readdirSync(K).filter(f=>/_.*\.json$/.test(f)).map(f=>f.slice(0,-5))).sort();
/* końce narysowanego przebiegu (zapis z przyrostami w dziesiątych) */
const konce=d=>{const t=d.match(/[Mla]|-?\d+/g)||[];let i=0,c='',x=0,y=0,a=null;while(i<t.length){if(/[Mla]/.test(t[i]))c=t[i++];if(c==='M'){x=+t[i];y=+t[i+1];i+=2;a=a||[x/10,y/10]}else if(c==='l'){x+=+t[i];y+=+t[i+1];i+=2}else{x+=+t[i+5];y+=+t[i+6];i+=7}}return[a,[x/10,y/10]]};
let T=0,Z=0,zb=0;for(const f of F){const [k,o]=f.split('-'),[c,z]=k.split('_'),w=wejscie(I,M,CW,c,z,o==='o');if(!w)continue;const D=js(K+'/'+f+'.json'),L=w.D.lines,U=w.D.units;if(D.L.length!==L.length){console.log(f,'inne linie niż w danych – pominięty');continue}
 const PR=new Map();L.forEach((l,i)=>{const p=PR.get(l.g0)||PR.set(l.g0,[-1,-1]).get(l.g0);if(p[l.b?1:0]<0)p[l.b?1:0]=i});
 let n=0,bl=0;PR.forEach(([i,j])=>{if(i<0||j<0)return;for(const [a,b] of[[i,j],[j,i]]){const A=L[a].st,B=L[b].st,x=A[A.length-1],y=B[0],d=hyp(x[1]-y[1],x[2]-y[2]);if(x[0]===y[0]||d>700||U[x[0]].d||U[y[0]].d||A.some(q=>q[0]===y[0])||B.some(q=>q[0]===x[0]))continue;n++;
  const e=konce(D.L[a][2])[1],m=Math.min(1e9,...D.S.filter(s=>s.n===U[y[0]].name||s.n.split(' / ').includes(U[y[0]].name)).flatMap(s=>s.b.map(q=>{let m=1e9;for(let i=0;i<q.length;i+=2)for(let k=0;k<=8;k++){const h=i+2<q.length?i+2:i,X=q[i]+(q[h]-q[i])*k/8,Y=q[i+1]+(q[h+1]-q[i+1])*k/8;m=Math.min(m,hyp(e[0]-X,e[1]-Y))}return m})));
  const zle=!(m<16);if(zle)bl++;if(V||zle)console.log('  ',zle?'URWANA':'ok    ',f,L[a].num,U[x[0]].name,'→',U[y[0]].name,Math.round(d)+' m',zle?`koniec ${m.toFixed(0)} od przystanku`:'')}});T+=n;Z+=bl;zb++}
console.log(`RAZEM ${zb} schematów, krańców z odjazdem z innego przystanku ${T}, urwane: ${Z}`);

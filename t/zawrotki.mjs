// Gotowe schematy (data/schemat): linie zawracające bez przystanku i numery poza swoją linią – node t/zawrotki.mjs [początek nazwy] [katalog]   (bez przeglądarki, kilka sekund)
// zawrotki – linia zmienia kierunek o ponad 150° na krótkim odcinku, a żaden jej przystanek tam nie leży (miejsca / linie; pojedyncze linie to zwykle prawdziwe pętle uliczne, kilka linii naraz = błąd układu, obejrzeć);
// numery – znaki z numerem stojące dalej niż 60 jednostek od swojej linii (powinno być 0)
import fs from 'node:fs';import {fileURLToPath} from 'node:url';
const D=(process.argv[3]||fileURLToPath(new URL('../data/schemat',import.meta.url)))+'/',hy=Math.hypot;
/* „M..l..a..” → punkty przebiegu w jednostkach schematu */
const pun=d=>{const t=d.match(/[Mla]|-?\d+/g)||[],r=[];let x=0,y=0,i=0,c='';while(i<t.length){if(/[Mla]/.test(t[i]))c=t[i++];if(c==='M'){x=+t[i++];y=+t[i++];r.push([x/10,y/10]);continue}if(c==='a')i+=5;x+=+t[i++];y+=+t[i++];r.push([x/10,y/10])}return r};
const seg=(x,y,a,b,c,d)=>{const dx=c-a,dy=d-b,l=dx*dx+dy*dy;let t=l?((x-a)*dx+(y-b)*dy)/l:0;t=t<0?0:t>1?1:t;return hy(x-a-t*dx,y-b-t*dy)};
const Z={scalony:[0,0,0,0,0],osobny:[0,0,0,0,0]};
for(const f of fs.readdirSync(D).filter(f=>/_/.test(f)&&(!process.argv[2]||f.startsWith(process.argv[2])))){const o=JSON.parse(fs.readFileSync(D+f)),P=o.L.map(l=>l[2]?pun(l[2]):[]),B=o.L.map(()=>[]),M=new Map(),N=[];o.S.forEach(s=>s.l.forEach(i=>B[i].push(s)));
 o.L.forEach(([id],i)=>{const R=P[i].filter((p,k,a)=>!k||hy(p[0]-a[k-1][0],p[1]-a[k-1][1])>.4),n=R.length;
  for(let k=1;k<n-1;k++){const a=R[k-1],b=R[k],ux=b[0]-a[0],uy=b[1]-a[1],l=hy(ux,uy);if(l<14)continue;let s=0;
   for(let j=k+1;j<n&&s<45;j++){const p=R[j-1],q=R[j],vx=q[0]-p[0],vy=q[1]-p[1],m=hy(vx,vy);
    if(m>14&&(ux*vx+uy*vy)/l/m<-.9){const X=(b[0]+p[0])/2,Y=(b[1]+p[1])/2,md=Math.min(...B[i].map(s=>Math.min(...s.b.map(b=>{if(b.length===2)return hy(b[0]-X,b[1]-Y);let m=1e9;for(let z=0;z+3<b.length;z+=2)m=Math.min(m,seg(X,Y,b[z],b[z+1],b[z+2],b[z+3]));return m}))));
     if(md>30){const w=Math.round(X/70)+','+Math.round(Y/70);(M.get(w)||M.set(w,{X:Math.round(X),Y:Math.round(Y),l:new Set()}).get(w)).l.add(id)}break}s+=m}}});
 const nr=o.N.flat();nr.forEach(([i,,x,y])=>{const id=o.L[i]?.[0];let m=1e9;o.L.forEach((l,j)=>{if(l[0]===id)for(let k=1;k<P[j].length&&m>60;k++)m=Math.min(m,seg(x,y,...P[j][k-1],...P[j][k]))});if(m>60)N.push(id+' '+Math.round(x)+','+Math.round(y))});
 const c=[...M.values()].reduce((a,m)=>a+m.l.size,0),T=Z[/-o\.json$/.test(f)?'osobny':'scalony'];[1,M.size,c,nr.length,N.length].forEach((v,i)=>T[i]+=v);
 if(M.size||N.length)console.log(f.replace('.json','').padEnd(16),M.size?'zawrotki '+[...M.values()].map(m=>m.X+','+m.Y+' ['+[...m.l].slice(0,6)+']').join('  '):'',N.length?'numery poza linią '+N.length+' z '+nr.length+': '+N.slice(0,5).join('  '):'')}
for(const k in Z)console.log('układ',k+':','schematów',Z[k][0],'| zawrotki: miejsc',Z[k][1],'linii',Z[k][2],'| numerów',Z[k][3],'poza linią',Z[k][4]);

// Linie rysowane tym samym kolorem jadą na schemacie jednym pasem („Scalaj kierunki” / „Łącz linie tego samego koloru”) wszędzie tam, gdzie jadą razem na mapie.
// node t/scalanie.mjs [miasto,…] [KATALOG]        – schematy mapy (data/schemat, układ wspólny); V=1 – lista miejsc
// NetworkMaker: t/nm/scal.js (ta sama ocena)
// Porównywane są odcinki między tymi samymi dwoma kolejnymi przystankami: „osobno” – % ich długości, na której linie jednego koloru leżą obok siebie zamiast na sobie; kilka procent to naprawdę inne drogi
// (torowisko obok jezdni, sąsiednia ulica). „niezaliczone: 0” (próg 8 %)
import fs from 'node:fs';import {fileURLToPath} from 'node:url';
const H=fileURLToPath(new URL('..',import.meta.url)),js=f=>JSON.parse(fs.readFileSync(f,'utf8')),V=+process.env.V||0;
/* przebieg → punkty co ok. 4 jednostki (także na łukach) */
export const punkty=d=>{const t=d.match(/[MLAla]|-?[\d.]+/g)||[],ab=/[LA]/.test(d),u=ab?1:.1,o=[];let x=0,y=0,i=0,c='';const lin=(X,Y)=>{const n=Math.max(1,Math.ceil(Math.hypot(X-x,Y-y)*u/4));for(let k=1;k<=n;k++)o.push([(x+(X-x)*k/n)*u,(y+(Y-y)*k/n)*u]);x=X;y=Y};
 while(i<t.length){if(/[A-Za-z]/.test(t[i]))c=t[i++];if(c==='M'){x=+t[i++];y=+t[i++];o.push([x*u,y*u]);continue}let r=0,s=0;if(c==='a'||c==='A'){r=+t[i];s=+t[i+4];i+=5}const X=+t[i++]+(ab?0:x),Y=+t[i++]+(ab?0:y);
  if(r){const dx=X-x,dy=Y-y,l=Math.hypot(dx,dy)||1,h=Math.sqrt(Math.max(0,r*r-l*l/4)),g=h*(s?1:-1),cx=(x+X)/2-dy/l*g,cy=(y+Y)/2+dx/l*g,a0=Math.atan2(y-cy,x-cx),w=2*Math.asin(Math.min(1,l/2/r))*(s?1:-1),n=Math.max(2,Math.ceil(Math.abs(w)*r*u/4));for(let k=1;k<n;k++)o.push([(cx+r*Math.cos(a0+w*k/n))*u,(cy+r*Math.sin(a0+w*k/n))*u]);o.push([X*u,Y*u]);x=X;y=Y;continue}lin(X,Y)}return o};
const seg=(p,b)=>{let m=1e9;for(let i=0;i+3<b.length||i===0;i+=2){const ax=b[i],ay=b[i+1],dx=(b[i+2]??ax)-ax,dy=(b[i+3]??ay)-ay,q=dx*dx+dy*dy,t=q?Math.max(0,Math.min(1,((p[0]-ax)*dx+(p[1]-ay)*dy)/q)):0;m=Math.min(m,Math.hypot(p[0]-ax-dx*t,p[1]-ay-dy*t))}return m};
/* L: [{id, k (kolor), P (punkty), w}], S: [{n, l (numery przebiegów), b (belki)}] → [% osobno, lista] */
export function ocen(L,S){const by=new Map();S.forEach((s,i)=>s.l.forEach(l=>(by.get(l)||by.set(l,[]).get(l)).push(i)));const O=new Map();
 L.forEach((q,li)=>{if(!q.P.length)return;const st=[];(by.get(li)||[]).forEach(i=>{let m=1e9,k=-1,in_=false;q.P.forEach((p,j)=>{const d=Math.min(...S[i].b.map(b=>seg(p,b)));if(d<5){if(!in_||d<m){m=d;k=j}in_=true}else if(in_){st.push([k,i]);in_=false;m=1e9}});if(in_)st.push([k,i])});
  st.sort((a,b)=>a[0]-b[0]);for(let j=1;j<st.length;j++){const [a,x]=st[j-1],[b,y]=st[j];if(x===y||b-a<3)continue;const k=q.k+'|'+Math.min(x,y)+'|'+Math.max(x,y);(O.get(k)||O.set(k,[]).get(k)).push({li,P:q.P.slice(a+1,b),x,y})}});
 let all=0,zle=0;const F=[];for(const [k,A] of O){if(new Set(A.map(a=>L[a.li].id)).size<2)continue;const B=A[0];for(const a of A.slice(1)){if(L[a.li].id===L[B.li].id)continue;let m=0;a.P.forEach(p=>{let d=1e9;B.P.forEach(q=>{d=Math.min(d,Math.hypot(p[0]-q[0],p[1]-q[1]))});if(d>3.2&&d<60)m++});all+=a.P.length;zle+=m;if(m>4)F.push([m*4,L[B.li].id,L[a.li].id,S[a.x].n,S[a.y].n,k.split('|')[0]])}}
 F.sort((a,b)=>b[0]-a[0]);return [all?100*zle/all:0,F,all]}
if(process.argv[1]===fileURLToPath(import.meta.url)){let zl=0;
 {const {kolory}=await import('../schematy.mjs'),I=js(H+'data/index.json'),K=kolory(I).K,KAT=process.argv[3]||H+'data/schemat',W=(process.argv[2]||'').split(',').filter(Boolean),n=new Map(I.routes.map(r=>[r.id,r.n]));
  for(const f of fs.readdirSync(KAT).filter(f=>/^[a-z]+_[a-z]+\.json$/.test(f)&&(!W.length||W.some(w=>f.startsWith(w))))){const o=js(KAT+'/'+f),[p,F,all]=ocen(o.L.map(([id,w,d])=>({id,w,k:K.get(id),P:punkty(d)})),o.S.map(s=>({n:s.n,l:s.l,b:s.b})));if(!all)continue;const ok=p<=8;if(!ok)zl++;
   console.log(ok?'OK ':'ŹLE',f.slice(0,-5).padEnd(14),'osobno',p.toFixed(1)+'%','miejsc',F.length);if(V)F.slice(0,V*12).forEach(x=>console.log('   ',x[0],n.get(x[1]),n.get(x[2]),x.slice(3).join(' · ')))}}
 console.log('niezaliczone:',zl)}

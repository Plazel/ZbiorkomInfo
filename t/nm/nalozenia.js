// Linie leżące jedna na drugiej na gotowym schemacie NetworkMakera (STYL=classic – okno NetworkMakera, cur – układ schematów na mapie).
//  nachodzi – łączna długość (jednostki rysunku), na której dwie linie jadące w tym samym kierunku leżą bliżej siebie niż ich szerokość (skrzyżowania pod kątem się nie liczą);  miejsc – ile osobnych skupisk;  % – część długości wszystkich linii
//  znaki – łączna rozpiętość wieloczęściowych znaków przystanków i ile z nich ma ponad 150 jednostek;  pole – powierzchnia rysunku (miejsca nie może przybywać bez potrzeby)
// PROJ=katalog [N=a,b] [STYL=cur|classic] [HTML=inna wersja] [V=ile najgorszych miejsc wypisać] node t/nm/nalozenia.js   (projekty: t/nm/sieci.py; 80 linii – ok. 40 s, 158 linii – ponad minuta)
const {chromium}=require('playwright');const fs=require('fs'),path=require('path');const W=require('./wsp.js');
const HT=fs.readFileSync(process.env.HTML||__dirname+'/../../networkmaker/index.html','utf8'),style=process.env.STYL||'classic';
const M=`D.__N=(()=>{const seen=new Set(),P=[],Q=4,CS=24,G=new Map(),S=[],key=(a,b)=>a+','+b;
 OUT.PA.forEach((p,li)=>{if(!p)return;const g=laneOf(li),k=g+'|'+p.d;if(seen.has(k))return;seen.add(k);P.push({g,p:p.p,w:laneW(g)})});
 P.forEach((l,i)=>{let c=0;for(let k=1;k<l.p.length;k++){const a=l.p[k-1],b=l.p[k],L=hyp(b[0]-a[0],b[1]-a[1]);if(L<1e-6)continue;const u=[(b[0]-a[0])/L,(b[1]-a[1])/L];for(let t=(Q-c%Q)%Q;t<L;t+=Q){const x=a[0]+u[0]*t,y=a[1]+u[1]*t,q=key(Math.floor(x/CS),Math.floor(y/CS));let z=G.get(q);if(!z)G.set(q,z=[]);z.push(S.length);S.push([x,y,u[0],u[1],i])}c+=L}});
 const B=new Map();S.forEach(([x,y,ux,uy,i])=>{const l=P[i],cx=Math.floor(x/CS),cy=Math.floor(y/CS),hit=new Set();for(let a=-1;a<=1;a++)for(let b=-1;b<=1;b++)for(const j of G.get(key(cx+a,cy+b))||[]){const [X,Y,U,V_,k]=S[j],m=P[k];if(m.g<=l.g||Math.abs(ux*U+uy*V_)<.9)continue;const dx=X-x,dy=Y-y;if(Math.abs(dx*ux+dy*uy)<=Q&&Math.abs(dy*ux-dx*uy)<(l.w+m.w)/2-1.2)hit.add(m.g)}hit.forEach(h=>{const k=[Math.round(x/3),Math.round(y/3),l.g,h].join();if(!B.has(k))B.set(k,[x,y,l.g,h])})});
 const pts=[...B.values()],used=new Uint8Array(pts.length),C=[];pts.forEach((p,i)=>{if(used[i])return;const c=[i];used[i]=1;for(let q=0;q<c.length;q++)pts.forEach((r,j)=>{if(!used[j]&&hyp(r[0]-pts[c[q]][0],r[1]-pts[c[q]][1])<60){used[j]=1;c.push(j)}});
  const X=c.reduce((t,k)=>t+pts[k][0],0)/c.length,Y=c.reduce((t,k)=>t+pts[k][1],0)/c.length,nm=OUT.ST.map(s=>[hyp(s.cx-X,s.cy-Y),s.name]).sort((a,b)=>a[0]-b[0]).slice(0,2).map(z=>z[1]).join(' / '),ls=new Set();c.forEach(k=>{ls.add(D.lines[pts[k][2]].num);ls.add(D.lines[pts[k][3]].num)});C.push([c.length*Q,Math.round(X)+','+Math.round(Y),nm,[...ls].join(',')])});
 const Z=OUT.ST.filter(s=>s.S.length>1).map(s=>{let m=0;const A=s.S.flat();A.forEach(a=>A.forEach(b=>{m=Math.max(m,hyp(a[0]-b[0],a[1]-b[1]))}));return m}),O=RES.box;
 return{tot:pts.length*Q,all:S.length*Q,C:C.sort((a,b)=>b[0]-a[0]),zs:Z.reduce((a,b)=>a+b,0),zn:Z.filter(x=>x>150).length,pole:(O[2]-O[0])*(O[3]-O[1])/1e6}})();`;
const load=()=>{const s=HT.slice(HT.indexOf('function schCore(D,prog){'),HT.indexOf('function schRun('));const b='prog(1);\nreturn RES}';if(s.split(b).length!==2)throw new Error('nie znaleziono miejsca pomiaru (prog(1))');return new Function('return '+s.replace(b,()=>M+b))()};
(async()=>{const D0=process.env.PROJ,names=process.env.N?process.env.N.split(','):fs.readdirSync(D0).filter(f=>/\.json$/.test(f)).map(f=>f.replace('.json',''));const core=load(),b=await chromium.launch();
 for(const n of names){process.env.P=path.join(D0,n+'.json');const {c,p}=await W.nmPage(b,{wait:300});
  const d=await p.evaluate(async()=>{UI.schStyle='';UI.schMc=false;let k=null;const o=schRun;schRun=function(D){k=JSON.stringify(D);throw 1};try{await buildSchema(()=>{})}catch(e){}schRun=o;return k});await c.close();if(!d){console.log(n,'brak danych');continue}
  const D=JSON.parse(d);D.style=style;const t=Date.now();core(D,()=>{});const q=D.__N;
  console.log(n,style,'nachodzi',q.tot,'miejsc',q.C.length,'('+(100*q.tot/(q.all||1)).toFixed(2)+' %) | znaki',Math.round(q.zs),'ponad 150:',q.zn,'| pole',q.pole.toFixed(1),Date.now()-t,'ms');
  if(process.env.V)q.C.slice(0,+process.env.V).forEach(z=>console.log('   ',z.join(' | ')))}
 await b.close()})()

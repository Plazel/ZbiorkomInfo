// Czy linie krzyżują się na schemacie tak jak na mapie. Bierze pary linii, które nie mają wspólnego przystanku: tyle samo przecięć co na mapie = dobrze,
// inna parzystość = koniec jednej linii leży po złej stronie drugiej (Ergo Arena na zachód od torów, 27.12.2026), dwa i więcej ponad mapę = zbędne przejście tam i z powrotem.
//   node t/krzyz.mjs [katalog=data/schemat] [miasto_zestaw,…]     V=1 – lista par
import fs from 'node:fs';
const R=new URL('..',import.meta.url).pathname,js=f=>JSON.parse(fs.readFileSync(f,'utf8')),K=process.argv[2]||R+'data/schemat',V=process.env.V;
const RT=new Map(js(R+'data/index.json').routes.map(r=>[r.id,r])),M={};fs.readdirSync(R+'data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js(R+'data/'+f).routes));
const F=(process.argv[3]?process.argv[3].split(','):fs.readdirSync(K).filter(f=>/_.*\.json$/.test(f)).map(f=>f.slice(0,-5))).sort();
// zapis linii w pliku: M x y, l dx dy, a … dx dy (dziesiąte części jednostki) → odcinki
const odc=d=>{const t=d.match(/[Mla]|-?\d+/g)||[],o=[];let i=0,c='',x=0,y=0;while(i<t.length){if(/[Mla]/.test(t[i]))c=t[i++];if(c==='a')i+=5;const u=+t[i],v=+t[i+1];i+=2;if(c==='M'){x=u;y=v}else{o.push([x,y,x+u,y+v]);x+=u;y+=v}}return o};
const mapa=g=>{const o=[];let x=g[0],y=g[1];for(let i=2;i+1<g.length;i+=2){o.push([x,y,x+g[i],y+g[i+1]]);x+=g[i];y+=g[i+1]}return o};
const s_=(a,x,y)=>(a[2]-a[0])*(y-a[1])-(a[3]-a[1])*(x-a[0]);
const ile=(A,B)=>{const P=[];for(const a of A)for(const b of B){if(Math.max(a[0],a[2])<Math.min(b[0],b[2])||Math.max(b[0],b[2])<Math.min(a[0],a[2])||Math.max(a[1],a[3])<Math.min(b[1],b[3])||Math.max(b[1],b[3])<Math.min(a[1],a[3]))continue;if(s_(a,b[0],b[1])*s_(a,b[2],b[3])<0&&s_(b,a[0],a[1])*s_(b,a[2],a[3])<0)P.push([Math.round((a[0]+a[2])/20),Math.round((a[1]+a[3])/20)])}return P};
let S=[0,0,0];
for(const f of F){const D=js(K+'/'+f+'.json'),sn=D.L.map(()=>new Set());D.S.forEach(s=>s.l.forEach(l=>sn[l].add(s.n)));const seen=new Set();
 const G=D.L.map(([id,,d],i)=>{const v=((M[id]||{}).vr||[]).find(v=>v.m);if(!d||!v||!RT.has(id)||seen.has(id))return null;seen.add(id);const a=odc(d);return a.length&&{n:RT.get(id).n,a,b:mapa(v.g),i}}).filter(Boolean);
 let par=0,zla=0,nad=0,W=[];for(let i=0;i<G.length;i++)for(let j=i+1;j<G.length;j++){const a=G[i],b=G[j];if([...sn[a.i]].some(x=>sn[b.i].has(x)))continue;const p=ile(a.a,b.a),m=ile(a.b,b.b).length;if(!p.length&&!m)continue;par++;if(p.length===m)continue;const z=(p.length-m)%2!==0;if(z)zla++;else if(p.length>m)nad++;else continue;W.push(a.n+'×'+b.n+' mapa '+m+' schemat '+p.length+' '+JSON.stringify(p.slice(0,3)))}
 S=[S[0]+par,S[1]+zla,S[2]+nad];if(V||process.argv[3])console.log(f.padEnd(18),'par',String(par).padStart(5),' zła strona',String(zla).padStart(4),' zbędne',String(nad).padStart(4));if(V)W.slice(0,+V>1?+V:12).forEach(w=>console.log('     ',w))}
console.log(`RAZEM krzyżujących się par ${S[0]}  zła strona ${S[1]} (${(S[1]/S[0]*100).toFixed(1)} %)  zbędne przecięcia ${S[2]} (${(S[2]/S[0]*100).toFixed(1)} %)`);

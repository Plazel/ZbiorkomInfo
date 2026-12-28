// Gotowe schematy (data/schemat): linie różnych kolorów narysowane jedna na drugiej – node t/nasobie.mjs [katalog] [miasto_zestaw,…]   V=1 – miejsca (współrzędne schematu)
// na sobie – ‰ długości linii, na której inna linia innego koloru leży bliżej niż 1/3 szerokości i biegnie w tę samą stronę (krótkie styki przy rozjazdach są zwykłe; porównywać z poprzednią wersją)
import fs from 'node:fs';import {fileURLToPath} from 'node:url';
const D=process.argv[2]||fileURLToPath(new URL('../data/schemat',import.meta.url)),V=+process.env.V||0,hy=Math.hypot;
const F=(process.argv[3]?process.argv[3].split(','):fs.readdirSync(D).filter(f=>/_.*\.json$/.test(f)).map(f=>f.slice(0,-5))).sort();
const pun=d=>{const t=d.match(/[Mla]|-?\d+/g)||[],r=[];let x=0,y=0,i=0,c='';while(i<t.length){if(/[Mla]/.test(t[i]))c=t[i++];if(c==='M'){x=+t[i++];y=+t[i++];r.push([x/10,y/10,1]);continue}if(c==='a')i+=5;x+=+t[i++];y+=+t[i++];r.push([x/10,y/10])}return r};
const I=JSON.parse(fs.readFileSync(fileURLToPath(new URL('../data/index.json',import.meta.url)),'utf8')),RT=new Map(I.routes.map(r=>[r.id,r]));let SU=0,SL=0;
/* wspólny pas linii jednego koloru – jak smLane w index.html */const pas=(id,z)=>{const r=RT.get(id)||{t:'',id},k=['tram','trol','rail'].includes(r.t)&&!r.nt;return z==='nocne'?'noc':!k&&!r.f?'szary':r.t==='rail'&&!r.k&&!r.f?'kolej':r.k?'k'+r.k:'l'+id};
for(const f of F){const R=JSON.parse(fs.readFileSync(D+'/'+f+'.json','utf8')),G=new Map(),P=[],Z=f.split('_')[1];let L=0;
 R.L.forEach(([id,w,d],li)=>{const q=pun(d);for(let i=1;i<q.length;i++){if(q[i][2])continue;const [a,b]=q[i-1],l=hy(q[i][0]-a,q[i][1]-b);if(l<1)continue;const ux=(q[i][0]-a)/l,uy=(q[i][1]-b)/l;L+=l;for(let s=3;s<l;s+=6)P.push([a+ux*s,b+uy*s,ux,uy,id,+w||8])}});
 P.forEach((p,i)=>{const k=Math.floor(p[0]/8)+','+Math.floor(p[1]/8);(G.get(k)||G.set(k,[]).get(k)).push(i)});
 let n=0;const M=new Map();P.forEach((p,i)=>{const X=Math.floor(p[0]/8),Y=Math.floor(p[1]/8);let hit=false;for(let x=X-1;x<=X+1&&!hit;x++)for(let y=Y-1;y<=Y+1&&!hit;y++)for(const j of G.get(x+','+y)||[]){const z=P[j];if(z[4]===p[4]||!f.endsWith('-o')&&pas(z[4],Z)===pas(p[4],Z))continue;if(Math.abs(p[2]*z[2]+p[3]*z[3])<.97)continue;const dx=z[0]-p[0],dy=z[1]-p[1];if(Math.abs(dx*p[2]+dy*p[3])>4)continue;if(Math.abs(dx*p[3]-dy*p[2])<2.2){hit=true;const m=Math.round(p[0]/80)*80+','+Math.round(p[1]/80)*80;const o=M.get(m)||[0,new Set()];o[0]+=6;o[1].add(p[4]).add(z[4]);M.set(m,o);break}}if(hit)n+=6});
 SU+=n;SL+=L;if(process.argv[3]||V)console.log(f.padEnd(16),`na sobie ${n} (${(n/L*1000).toFixed(1)} ‰)`);if(V)[...M].sort((a,b)=>b[1][0]-a[1][0]).slice(0,V*6).forEach(([m,o])=>console.log('     '+m+'  '+o[0]+'  '+[...o[1]].slice(0,6).join(' ')))}
console.log(`RAZEM ${F.length} schematów: na sobie ${SU} (${(SU/SL*1000).toFixed(1)} ‰)`);

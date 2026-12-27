// „Scalaj kierunki” wyłączone: każda linia schematu we własnym pasie (pliki data/schemat/*-o.json) – node t/pasy.mjs [miasto,…]  (bez przeglądarki, kilka sekund)
// na sobie – % długości, na której linia leży dokładnie na innej linii (układ osobny: < 1, wspólny: tyle, ile scalonych); brak – linie z układu wspólnego, których nie ma w osobnym (0);
// bez pliku – zestaw z liniami jednego koloru bez układu osobnego (0). „źle: 0”
import fs from 'node:fs';import {fileURLToPath} from 'node:url';import {wejscie,zestawy} from '../schematy.mjs';
const H=fileURLToPath(new URL('..',import.meta.url)),js=f=>JSON.parse(fs.readFileSync(H+f,'utf8')),W=process.argv[2]&&process.argv[2].split(','),I=js('data/index.json'),M={},CW=js('reczne/schemat_litery.json'),SP=js('data/schemat/spis.json');
fs.readdirSync(H+'data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js('data/'+f).routes));
/* „M..l..a..” → odcinki prostych i łuków [x0,y0,x1,y1] w jednostkach schematu */
const odc=d=>{const t=d.match(/[Mla]|-?\d+/g)||[],o=[];let x=0,y=0,i=0,c='';while(i<t.length){if(/[Mla]/.test(t[i]))c=t[i++];if(c==='M'){x=+t[i++];y=+t[i++];continue}if(c==='a')i+=5;const X=x+ +t[i++],Y=y+ +t[i++];o.push([x/10,y/10,X/10,Y/10]);x=X;y=Y}return o};
const naSobie=o=>{const G=new Map(),P=[];o.L.forEach(([id,w,d])=>odc(d).forEach(([a,b,c,e])=>{const l=Math.hypot(c-a,e-b),n=Math.floor(l/12);if(l<12)return;for(let i=0;i<=n;i++){const p={id,x:a+(c-a)*i/n,y:b+(e-b)*i/n,ux:(c-a)/l,uy:(e-b)/l,w},k=Math.floor(p.x/12)+','+Math.floor(p.y/12);P.push(p);(G.get(k)||G.set(k,[]).get(k)).push(p)}}));
 let n=0;for(const p of P){const X=Math.floor(p.x/12),Y=Math.floor(p.y/12);let z=false;for(let i=-1;i<2&&!z;i++)for(let j=-1;j<2&&!z;j++)for(const q of G.get((X+i)+','+(Y+j))||[])if(q.id!==p.id&&Math.abs((q.x-p.x)*-p.uy+(q.y-p.y)*p.ux)<p.w*.4&&Math.abs(p.ux*q.uy-p.uy*q.ux)<.1){z=true;break}if(z)n++}return 100*n/P.length};
let zle=0,n=0;for(const c of Object.keys(SP.m))if(!W||W.includes(c))for(const z of zestawy(I,c)){const k=c+'_'+z,w=wejscie(I,M,CW,c,z);if(!w||!SP.w[k])continue;const K=new Map();w.D.lines.forEach(l=>{if(l.color[0]!=='l')(K.get(l.color)||K.set(l.color,new Set()).get(l.color)).add(l.g0)});const ma=[...K.values()].some(s=>s.size>1);
 if(ma!==!!SP.w[k+'-o']){zle++;console.log('ŹLE',k,ma?'bez pliku układu osobnego':'zbędny plik układu osobnego');continue}if(!ma)continue;n++;
 const A=js(`data/schemat/${k}.json`),B=js(`data/schemat/${k}-o.json`),id=o=>new Set(o.L.filter(l=>l[2]).map(l=>l[0])),b=id(B),brak=[...id(A)].filter(i=>!b.has(i)),a=naSobie(A),q=naSobie(B),ok=q<1&&!brak.length;if(!ok)zle++;
 console.log(ok?'OK ':'ŹLE',k.padEnd(14),'na sobie: wspólny',a.toFixed(1)+'%, osobny',q.toFixed(2)+'%','linii',b.size,brak.length?'brak '+brak.slice(0,5):'','rozmiar rysunku ×'+(((B.box[2]-B.box[0])*(B.box[3]-B.box[1]))/((A.box[2]-A.box[0])*(A.box[3]-A.box[1]))).toFixed(2))}
console.log('układów osobnych',n,'źle:',zle);

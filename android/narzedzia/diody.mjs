// Kroje i piktogramy Tablicy Kierunkowej ze strony (dpbInit w index.html) → android/core/src/main/resources/diody.txt.
// Aplikacja nie rysuje liter sama: bierze gotowe znaki stąd, a w core/Diody.kt jest tylko ich rozmieszczenie. Po zmianie krojów na stronie uruchomić ponownie:
//   node android/narzedzia/diody.mjs        (test: t/android/diody.mjs + PorownajDiody)
import fs from 'fs';import path from 'path';import {fileURLToPath} from 'url';
const R=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..');
export function silnik(){const h=fs.readFileSync(R+'/index.html','utf8'),a=h.indexOf('function dpbInit(){'),b=h.indexOf('return DPB}',a);if(a<0||b<0)throw new Error('brak dpbInit');
  let s=h.slice(a,b+11);const k='return { W, H, render, PICTOS, luminance, FONTS, dispFont };';if(s.split(k).length!==2)throw new Error('zmienione zakończenie dpbInit');
  s=s.replace(k,'return { W, H, render, PICTOS, luminance, FONTS, dispFont, NUM, SQ, numG, DISP_SK };');return new Function('let DPB=null;'+s+';return dpbInit()')()}
const hex=b=>{let o='';for(let i=0;i<b.px.length;i+=4){let v=0;for(let j=0;j<4;j++)v=v<<1|(b.px[i+j]?1:0);o+=v.toString(16)}return o};
const cp=k=>{const c=[...k];if(c.length!==1)throw new Error('znak '+k);return c[0].codePointAt(0)};
if(process.argv[1]&&path.resolve(process.argv[1])===fileURLToPath(import.meta.url)){const D=silnik(),out=[];
  // kroje napisów liczone na żądanie: te same wielkości, które wypróbowuje render()
  const F=['L','M','S','T'],add=(h,dx,f)=>{const k=D.dispFont(h,dx,f);if(!F.includes(k))F.push(k)};
  for(const h of [9,8,7,6])for(const f of [.45,.39,.33])add(h,1,f);
  for(let h=21;h>=15;h--)for(const f of [.5,.45,.42])add(h,2,f);
  for(let h=21;h>=13;h--)for(const f of [.45,.39,.33,.27])add(h,1,f);
  const gl=(G,mt)=>Object.entries(G).map(([k,b])=>[cp(k),b.w,b.h,...(mt?[b.mt||0]:[]),hex(b)].join(':')).join(',');
  for(const k of F){const f=D.FONTS[k];out.push([k,f.cap,f.gap,f.space,Object.entries(f.marks).map(([m,x])=>[m,x.dx||0,x.x||0,x.p.join('/')].join(':')).join(';'),gl(f.glyphs),gl(f.lc,true)].join('|'))}
  // znaki numeru linii: także wielkie litery liczone na żądanie (numG)
  for(const k in D.DISP_SK)D.numG(k);
  out.push(['NUM',D.NUM.gap,gl(D.NUM.glyphs)].join('|'),['SQ',D.NUM.gap,gl(D.SQ)].join('|'),['PIC',0,Object.entries(D.PICTOS).map(([k,b])=>[k,b.w,b.h,hex(b)].join(':')).join(',')].join('|'));
  const p=R+'/android/core/src/main/resources/diody.txt';fs.writeFileSync(p,out.join('\n')+'\n');console.log('kroje:',F.length,'plik:',(fs.statSync(p).size/1024).toFixed(0)+' KB')}

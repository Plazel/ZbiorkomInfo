// Wzorzec Tablicy Kierunkowej ze strony (render() i dbdRS z index.html): OUT=plik.json [N=4000] node t/android/diody.mjs, potem android/uruchom.sh PorownajDiody plik.json
import fs from 'fs';import {silnik} from '../../android/narzedzia/diody.mjs';
const D=silnik(),N=+(process.env.N||4000);let z=7;const r=n=>{z=(z*1103515245+12345)&0x7fffffff;return Math.floor(z/0x7fffffff*n)%n},w=a=>a[r(a.length)];
const h=fs.readFileSync(new URL('../../index.html',import.meta.url),'utf8');const m=/const dbdMode=[\s\S]*?\nfunction dbdRS[\s\S]*?digits:con\?'dark':'auto'\}\)\}/.exec(h);if(!m)throw new Error('brak dbdRS');
const dbdRS=new Function(m[0]+';return dbdRS')();
// nazwy przystanków wszystkich miast, znaki z klawiatury diakrytycznej i trudne przypadki
const ST=[];for(const f of fs.readdirSync(new URL('../../data/ix/',import.meta.url))){const S=Object.values(JSON.parse(fs.readFileSync(new URL('../../data/ix/'+f,import.meta.url))).stops);for(let i=0;i<S.length;i+=37)ST.push(S[i][0])}
const X=['Jelitkowo','ŻÓŁĆ','Ľubeľa ďáblické ť','ij ıȷ įÍÏ','NÁMESTIE','przez Politechnikę','☃ x','☃','„Leśnik” – 2','Straße ẞß','mWMw','I','ąę','gjpqy','Őű Åå','1','N.1 (F)','a+b/c?!','Đ đ Ħ',"L'Ľ",'Teufelsbrück (F)'],L=['6','','71','N3','n12','T-8','N.1','112','R31','a','6a','S1','ŻA','Ł','8a7','M2','108','I','1','☃','K7P','ß'];
const P=Object.keys(D.PICTOS),out=[];
for(let i=0;i<N;i++){const tx=()=>r(5)?w(ST).slice(0,48):w(X),s={line:r(4)?w(L):String(r(999)),color:w(['#d2001a','#ffd500','#0063b5','#000000','#f5a300','#8a939c']),digits:w(['auto','contrast']),mode:w(['white','amber','color','color','flap']),box:'on',top:r(12)?tx():'',bottom:r(2)?tx():'',align:w(['center','left']),
    picto:r(3)?'none':w(P),rows2:w(['small','equal']),long:w(['fit','fit','scroll']),case:w(['upper','mixed','lower']),flap:'std',ink:'white',every:6,xt:[],xb:[]},sx=r(3)?0:r(900);
  const o=D.render(Object.assign(dbdRS(s),{sx})),pal=[null];let g='';for(let k=0;k<D.W*D.H;k++){const c=o.grid[k]||null;let q=pal.indexOf(c);if(q<0)q=pal.push(c)-1;g+=q}
  const pf='Pominięto nieobsługiwane znaki: ',n=o.notes.find(t=>t.startsWith(pf));out.push({s,sx,pal,g,f:o.floats,l:o.areaL,pom:n?n.slice(pf.length).split(' '):[]})}
fs.writeFileSync(process.env.OUT,JSON.stringify(out));console.log('tablic',out.length);

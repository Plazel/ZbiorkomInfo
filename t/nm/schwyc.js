// Wycinek zapisanego schematu: node t/nm/schwyc.js plik.html wynik.png x y szer wys [px=1400]  (albo samo plik.html wynik.png – całość)
const {chromium}=require('playwright');const {shot}=require('./schemat.js');
(async()=>{const [h,o,x,y,w,v,px]=process.argv.slice(2);const b=await chromium.launch();console.log((await shot(b,h,o,{w:+(px||(x?1400:2000)),r:x?[+x,+y,+w,+v]:null})).map(Math.round).join(' '));await b.close()})()

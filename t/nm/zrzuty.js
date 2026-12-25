// Zrzuty mapy NetworkMakera w kilku miejscach i powiększeniach (porównanie wersji): P=projekt.json [HTML=inna_wersja.html] OUT=katalog/przedrostek node t/nm/zrzuty.js
// PL="54.352,18.646,12.3;…" – widoki, SEL=numer linii do zaznaczenia
const {chromium}=require('playwright');const {nmPage}=require('./wsp.js');
(async()=>{const b=await chromium.launch();const {p,E}=await nmPage(b,{wait:2500});const V=(process.env.PL||'54.36,18.62,11.5;54.355,18.645,14;54.352,18.646,16;54.38,18.605,17.5').split(';').map(x=>x.split(',').map(Number));
if(process.env.SEL)await p.evaluate(n=>{const l=S.lines.find(x=>String(x.num)===n);S.sel=l.id;redraw()},process.env.SEL);
for(let i=0;i<V.length;i++){await p.evaluate(v=>{map.setView([v[0],v[1]],v[2],{animate:false})},V[i]);await p.waitForTimeout(+(process.env.W||2500));
 const n=await p.evaluate(()=>{let a=0,o=0;lineL.eachLayer(l=>{l._lid?a++:o++});return{linie:a,inne:o,czeka:typeof LAY!=='undefined'?!!LAY.busy:null}});
 await p.locator('#map').screenshot({path:process.env.OUT+i+'.png'});console.log(i,JSON.stringify(n))}
console.log('błędy',E);await b.close()})()

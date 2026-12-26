// Przycisk „Opcje łączeń”: w wierszu nagłówka „Łączenia linii”, przy prawej krawędzi sekcji, szara ramka, okno się otwiera.
const {chromium}=require('playwright');const OUT=process.env.OUT||'/tmp/t';
(async()=>{const b=await chromium.launch();let bad=0;const J=[];
for(const [w,h] of [[1440,900],[820,1100],[360,740],[390,844]])for(const th of ['light','dark'])for(const lg of (th=='light'?['pl','de','nl','no']:['pl']))J.push(async()=>{
 const c=await b.newContext({viewport:{width:w,height:h},timezoneId:'Europe/Warsaw',colorScheme:th});
 const p=await c.newPage();const err=[];p.on('pageerror',e=>err.push(e.message));
 await p.addInitScript(([t,l])=>{for(const k of ['theme','lang'])localStorage.setItem('ztm.'+k,JSON.stringify(k=='theme'?t:l))},[th,lg]);
 await p.goto('http://localhost:8765/index.html?miasto=krk');
 await p.waitForSelector('#coBtn',{state:'attached',timeout:60000});await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'));await p.waitForTimeout(1500);
 await p.$eval('#combo',e=>e.scrollIntoView({block:'center'}));await p.waitForTimeout(300);
 const r=await p.evaluate(()=>{const R=s=>{const e=document.querySelector(s);if(!e)return null;const r=e.getBoundingClientRect();return [r.left,r.top,r.right,r.bottom].map(x=>+x.toFixed(1))};const s=getComputedStyle(coBtn);
  return {btn:R('#coBtn'),h2:R('#combo .shead h2'),shead:R('#combo .shead'),sec:R('#combo'),gr:R('#groups'),h1:R('#board'),chips:R('#board .chips'),fl:(()=>{const g=document.createRange();g.selectNodeContents(document.querySelector('#combo .shead h2'));const q=g.getClientRects()[0];return (q.top+q.bottom)/2})(),bw:s.borderTopWidth,bc:s.borderTopColor,rad:s.borderRadius,txt:coBtn.textContent,over:document.documentElement.scrollWidth-innerWidth}});
 await (await p.$('#combo')).screenshot({path:`${OUT}/cobtn_${w}_${th}_${lg}.png`});
 await p.click('#coBtn');const dl=await p.evaluate(()=>!!document.querySelector('.coBox'));
 const hid=await p.evaluate(()=>{document.documentElement.classList.add('co-combo');const a=groups.getBoundingClientRect().top-combo.getBoundingClientRect().top;return [a,coBtn.offsetWidth]});const ok=hid[1]===0&&(w<761||Math.abs(hid[0]-15)<=1)&&Math.abs(r.btn[2]-r.sec[2])<=.5&&r.btn[0]>r.h2[2]&&r.gr[0]===r.chips[0]&&(w>760?r.gr[2]<=r.btn[0]-10&&Math.abs(r.gr[1]-r.sec[1]-15)<=1&&r.btn[1]-r.gr[1]<=6:Math.abs((r.btn[1]+r.btn[3]-r.h2[1]-r.h2[3])/2)<=2&&r.gr[1]>=r.btn[3])&&!/, 0\)/.test(r.bc)&&r.btn[2]<=w&&dl&&!err.length&&r.over<=0;if(!ok)bad++;
 console.log(ok?'ok ':'ZLE',w,th,lg,JSON.stringify(r),'wył.',hid,'okno',dl,err);await c.close();});
while(J.length)await Promise.all(J.splice(0,5).map(f=>f()));
console.log('bad',bad);await b.close()})();

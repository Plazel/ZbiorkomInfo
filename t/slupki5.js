// Kurs stający na dwóch słupkach jednego przystanku: oba wiersze na liście, odjazdy z każdego; tablica – kurs raz; linia 3 – kraniec „01 / 02” bez zmian.
// NODE_PATH=$(npm root -g) U=http://localhost:8767 O=/tmp/t node t/slupki5.js
const {chromium}=require('playwright');const U=process.env.U||'http://localhost:8765',O=process.env.O||'/tmp/t';
(async()=>{const b=await chromium.launch(),c=await b.newContext({viewport:{width:1300,height:900},timezoneId:'Europe/Warsaw'}),E=[];
const go=async(h,n)=>{const p=await c.newPage();p.on('pageerror',x=>E.push(h+' '+x.message));await p.goto(U+'/index.html?miasto=gda'+h);await p.waitForTimeout(6500);
 const r=await p.evaluate(()=>{if(/^#t/.test(location.hash)){WEEK=1;route()}return new Promise(z=>setTimeout(()=>z({lista:[...document.querySelectorAll('.side tr')].map(x=>x.innerText.replace(/\s+/g,' ').trim()).filter(x=>/Siedlce|Wrzeszcz PKP|Ujeścisko|Dom Zdrojowy|Oliwa 0|Warneńska|Krynicka/.test(x)),godz:[...document.querySelectorAll('.col .mins')].slice(0,6).map(x=>x.innerText.replace(/\s+/g,' ')),brk:document.querySelectorAll('.brk,.seg-break').length,app:document.querySelector('#app').innerText.length}),1800))});
 await p.screenshot({path:`${O}/s5_${n}.png`});await p.close();return [h,JSON.stringify(r)]};
const A=[['#t168-0-12','a'],['#t168-0-13','b'],['#t115-1-0','c'],['#t115-1-1','d'],['#t149-0-0','e'],['#t3-0-8','f'],['#t131-1-7','g'],['#lines=168+110','h']];
for(let i=0;i<A.length;i+=4)for(const x of await Promise.all(A.slice(i,i+4).map(a=>go(...a))))console.log(...x);
const p=await c.newPage();p.on('pageerror',x=>E.push(x.message));await p.goto(U+'/index.html?miasto=gda');await p.waitForTimeout(4000);
console.log('tablica Siedlce',await p.evaluate(async()=>{const X=await depFor({n:'Siedlce',c:'gda',poles:[]},'@20261228|w0',0),q=X.filter(x=>x.r.n==='168'),k=new Set(q.map(x=>x.di+'|'+x.t0+'|'+x.off));const Y=await depFor({n:'Siedlce',c:'gda',poles:['06']},'@20261228|w0',0);const W=await depFor({n:'Warneńska',c:'gda',poles:[]},'@20261228|w0',0);return [q.length,k.size,'słupek 06:',Y.filter(x=>x.r.n==='168').length,'Warneńska → Warneńska:',W.filter(x=>x.head==='Warneńska').length]}));
console.log('błędy',E);await b.close()})()

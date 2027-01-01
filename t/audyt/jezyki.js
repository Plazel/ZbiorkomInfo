// Teksty niedotłumaczone: w każdym języku widoczne napisy z polskimi znakami/słowami (bez nazw przystanków i linii) – porównanie z wersją polską
const {chromium}=require('playwright');const {ctxOf}=require('./audyt.js');
const H=['','#mapa','#odjazdy','#polaczenia','#t2-0-0','#l6-b','#sBrama%20Wy%C5%BCynna','#msip','#dboard','#takty','#hub','#aktualnosci',...(process.env.ADM?['#konta','#zarzadzanie','#wiadomosci']:[])];
const LG=(process.env.LG||'pl,en,de,sk,cs,nl,no').split(',');
(async()=>{const b=await chromium.launch();const R={};const jobs=[];for(const l of LG)for(const h of H)jobs.push([l,h]);
 await Promise.all([1,2,3,4].map(async()=>{while(jobs.length){const [l,h]=jobs.shift();const ctx=await ctxOf(b,'1440x900','light',l,!!process.env.ADM);const p=await ctx.newPage();try{await p.goto('http://localhost:8765/?miasto=gda'+h);await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'),null,{timeout:20000}).catch(()=>{});await p.waitForTimeout(1800);
  R[l+h]=await p.evaluate(()=>{const S=new Set();const w=document.createTreeWalker(document.body,5);let n;while(n=w.nextNode()){if(n.nodeType===3){const t=n.data.trim();if(/\p{L}{3}/u.test(t)&&!/SCRIPT|STYLE|TEXTAREA|NOSCRIPT/.test(n.parentElement.tagName))S.add(t)}else for(const a of['aria-label','title','placeholder','data-tip-t']){const t=n.getAttribute&&n.getAttribute(a);if(t&&/\p{L}{3}/u.test(t))S.add('@'+a+' '+t.trim())}}return [...S]})}catch(e){console.log('FAIL',l,h)}await ctx.close()}}));
 const stops=new Set(Object.values(JSON.parse(require('fs').readFileSync('data/index.json')).stops).map(x=>x[0]));
 for(const l of LG.slice(1)){const u=new Set();for(const h of H){const P=new Set(R[LG[0]+h]||[]);for(const t of R[l+h]||[])if(P.has(t)&&!/ – |: \S+$/.test(t)){const c=t.replace(/^@\S+ /,'');if(!stops.has(c)&&(/[ąćęłńóśźż]/i.test(c)||l==='en'||l==='no'))u.add(t)}}console.log('==',l,u.size);console.log([...u].map(x=>x.slice(0,90)).join(' ¦ ').slice(0,3500))}
 await b.close()})();

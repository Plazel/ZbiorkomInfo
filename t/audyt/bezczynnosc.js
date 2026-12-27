// Praca strony, gdy nikt jej nie dotyka: ile czasu procesora na sekundę, przeliczeń stylu i układu, żądań sieci – każda sekcja, karta widoczna i schowana.
// NODE_PATH=$(npm root -g) node t/audyt/bezczynnosc.js [H=wzorzec sekcji] [VP=390x844] [MS=6000] [CPU=4] [ADM=1] [M=gda] – mierzyć osobno, nie obok innych testów
const {chromium}=require('playwright');const {ctxOf}=require('./audyt.js');
const S=['','#mapa','#mapa+poj','#odjazdy','#polaczenia','#t2-0-0','#l6-b','#sBrama%20Wy%C5%BCynna','#msip','#dboard','#takty','#hub','#aktualnosci',...(process.env.ADM?['#konta','#mkomputer','#mkomputer-ustawienia','#wiadomosci','#networkmaker']:[])];
(async()=>{const b=await chromium.launch(),MS=+(process.env.MS||6000),re=new RegExp(process.env.H||'.*');
 for(const h of S.filter(x=>re.test(x||'start'))){const c=await ctxOf(b,process.env.VP||'390x844','light','pl',!!process.env.ADM);const p=await c.newPage();const net=[];p.on('request',r=>net.push(r.url().replace(/^https?:\/\//,'').replace(/\?.*/,'').slice(0,60)));
  await p.addInitScript(()=>{let hid=false;Object.defineProperty(document,'hidden',{get:()=>hid,configurable:true});Object.defineProperty(document,'visibilityState',{get:()=>hid?'hidden':'visible',configurable:true});window.__hide=v=>{hid=v;document.dispatchEvent(new Event('visibilitychange',{bubbles:true}))}});
  await p.goto('http://localhost:8765/?miasto='+(process.env.M||'gda')+h.replace('+poj',''));await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'),null,{timeout:30000});
  if(/poj/.test(h))await p.evaluate(()=>{const x=document.querySelector('[data-mv=veh]');if(x&&x.getAttribute('aria-pressed')!=='true')x.click()});
  await p.waitForTimeout(7000);const s=await c.newCDPSession(p);await s.send('Performance.enable');await s.send('Emulation.setCPUThrottlingRate',{rate:+(process.env.CPU||4)});
  const M=async()=>Object.fromEntries((await s.send('Performance.getMetrics')).metrics.map(m=>[m.name,m.value]));const out=[];
  for(const hid of [false,true]){await p.evaluate(v=>__hide(v),hid);await p.waitForTimeout(400);const n0=net.length,a=await M();await p.waitForTimeout(MS);const z=await M(),d=k=>(z[k]-a[k]);const N={};net.slice(n0).forEach(u=>N[u]=(N[u]||0)+1);
   out.push(`${hid?'schowana':'widoczna'} praca ${(d('TaskDuration')*1000/MS*1000).toFixed(0)} ms/s (js ${(d('ScriptDuration')*1e6/MS).toFixed(0)}, styl ${(d('RecalcStyleDuration')*1e6/MS).toFixed(0)}/${d('RecalcStyleCount')}, układ ${(d('LayoutDuration')*1e6/MS).toFixed(0)}/${d('LayoutCount')}) sieć ${JSON.stringify(N)}`)}
  console.log((h||'start').padEnd(24),out.join('\n'.padEnd(26)));await c.close()}
 await b.close()})();

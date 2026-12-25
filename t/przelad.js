// Przeładowanie strony klatka po klatce: jaka część obrazu różni się od widoku sprzed przeładowania (pusta strona = kilkadziesiąt %), czas do gotowości.
// V="hash|hash" WH=390,844 CPU=4 OUT=katalog/przedrostek node t/przelad.js
const {chromium}=require('playwright'),fs=require('fs'),{execFileSync}=require('child_process');(async()=>{const b=await chromium.launch();const [w,h]=(process.env.WH||'390,844').split(',').map(Number),mob=w<700;let bad=0;
for(const v of (process.env.V||'|#t6-0-3|#odjazdy|#mapa').split('|')){const c=await b.newContext({viewport:{width:w,height:h},timezoneId:'Europe/Warsaw',...(mob?{isMobile:true,hasTouch:true}:{})});const p=await c.newPage();p.on('pageerror',e=>{bad++;console.log('WYJĄTEK',e.message)});
 const cdp=await c.newCDPSession(p),rdy=()=>p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&!document.documentElement.classList.contains('booting'),null,{timeout:50000});
 await p.goto((process.env.U||'http://localhost:8765/')+'?miasto=gda'+v);await rdy();await p.waitForTimeout(2500);if(process.env.Y)await p.evaluate(y=>{scrollTo(0,+y);document.body.scrollTop=+y},process.env.Y);await p.waitForTimeout(300);
 const F=[];await cdp.send('Emulation.setCPUThrottlingRate',{rate:+(process.env.CPU||4)});cdp.on('Page.screencastFrame',f=>{F.push([f.metadata.timestamp,f.data]);cdp.send('Page.screencastFrameAck',{sessionId:f.sessionId}).catch(()=>{})});await cdp.send('Page.startScreencast',{format:'png',everyNthFrame:1});await p.waitForTimeout(400);
 const t0=Date.now()/1e3;await p.reload({waitUntil:'commit'});await rdy();const t1=Date.now()/1e3;await p.waitForTimeout(1200);await cdp.send('Page.stopScreencast');const y=await p.evaluate(()=>scrollY||document.body.scrollTop);
 const D=fs.mkdtempSync('/tmp/prz');F.forEach((f,i)=>fs.writeFileSync(D+'/'+String(i).padStart(3,'0')+'.png',Buffer.from(f[1],'base64')));
 const r=JSON.parse(execFileSync('python3',['-c',`
import sys,json,glob
from PIL import Image,ImageChops
f=sorted(glob.glob(sys.argv[1]+'/*.png'));a=Image.open(f[0]).convert('L');o=[]
for x in f:
    b=Image.open(x).convert('L');b=b if b.size==a.size else b.resize(a.size);d=ImageChops.difference(a,b).point(lambda v:255 if v>40 else 0);o.append(round(sum(d.histogram()[255:])*100/(a.size[0]*a.size[1]),2))
print(json.dumps(o))`,D]).toString());
 const mx=Math.max(...r);if(mx>+(process.env.MAX||4))bad++;console.log(v||'lista linii','| gotowa po',(t1-t0).toFixed(2),'s | klatek',F.length,'| największa różnica obrazu',mx+' %','| przewinięcie',y,'|',F.map((f,i)=>Math.round((f[0]-t0)*1e3)+'ms:'+r[i]).join(' '));
 if(process.env.OUT){const i=r.indexOf(mx);fs.copyFileSync(D+'/'+String(i).padStart(3,'0')+'.png',process.env.OUT+(v||'home').replace(/\W/g,'')+'.png')}fs.rmSync(D,{recursive:true});await c.close()}
console.log(bad?'ŹLE '+bad:'OK');await b.close()})()

// Przeciągnięcie w dół w Rozkładach: przeładowanie całej strony i najnowsza wersja. Tylko ekran wyboru linii (na linii, przystanku i łączeniu – bez gestu). Przypadki: ta sama wersja, nowsza (dwa razy – także ponowna próba), brak połączenia
const {chromium}=require('playwright');(async()=>{const b=await chromium.launch();let bad=0;const er=[];
const one=async(n,h)=>{const ctx=await b.newContext({viewport:{width:390,height:844},hasTouch:true,isMobile:true,timezoneId:'Europe/Warsaw',serviceWorkers:n==='nowsza'?'block':'allow'});const p=await ctx.newPage();p.on('pageerror',e=>er.push(n+': '+e.message));
 let nav=0,newer=false,off=false,ver=0,html=0;p.on('framenavigated',f=>{if(f===p.mainFrame())nav++});
 await ctx.route('**/version.json*',async r=>{ver++;if(off)return r.abort();const x=await(await r.fetch()).json();return r.fulfill({json:{b:x.b+(newer?5:0)}})});
 if(n==='nowsza')await ctx.route(u=>u.pathname==='/',async r=>{html++;const q=await r.fetch();let t=await q.text();if(newer==='nowa')t=t.replace(/const APP_BUILD=(\d+)/,(m,x)=>'const APP_BUILD='+(+x+5));return r.fulfill({response:q,body:t})});
 const rdy=()=>p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&!document.documentElement.classList.contains('booting')&&document.querySelector('#app').children.length&&!document.querySelector('#app .loading'),null,{timeout:30000});
 await p.goto('http://localhost:8765/?miasto=gda'+h);await rdy();await p.waitForTimeout(1500);
 const pull=async()=>{const c=await ctx.newCDPSession(p);const t=(type,y)=>c.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{x:200,y}]});await p.evaluate(()=>{window.__stara=1;scrollTo(0,0)});nav=0;ver=0;await t('touchStart',200);for(let y=210;y<=320;y+=10){await t('touchMove',y);await p.waitForTimeout(12)}await t('touchEnd')};
 const res=async()=>{await p.waitForTimeout(2500);await rdy();return p.evaluate(()=>({stara:!!window.__stara,b:APP_BUILD,hash:location.hash,c:city,ptr:!!document.querySelector('.gePtr'),dlg:!!document.querySelector('.updDlg')}))};
 const T=(o,x)=>{if(!o)bad++;console.log(o?'OK  ':'BŁĄD',n,h,JSON.stringify(x),'przeładowań',nav)};
 if(n==='brak połączenia'){off=true;await pull();await p.waitForTimeout(1500);const r=await res();T(r.stara&&!nav&&!r.ptr,r)}
 else if(n==='bez gestu'){await pull();const r=await res();T(r.stara&&!nav&&!ver&&!r.ptr,r)}
 else if(n==='ta sama'){await pull();const r=await res();T(!r.stara&&nav===1&&r.hash===h&&r.c==='gda'&&!r.ptr,r)}
 else{const b0=await p.evaluate(()=>APP_BUILD);newer=true;await pull();await p.waitForSelector('.updDlg',{timeout:5000});await p.screenshot({path:'/tmp/t/ptrupd.png'});let r=await res();T(!r.stara&&r.b===b0&&!r.dlg,r);   /* (serwer jeszcze ze starą stroną) */
  newer='nowa';await pull();r=await res();T(!r.stara&&r.b===b0+5&&r.hash===h&&!r.dlg,r)}
 await ctx.close()};
await Promise.all([one('ta sama',''),one('nowsza',''),one('brak połączenia','')]);
await Promise.all(['#l3','#t3-0-8','#sBrama%20Wy%C5%BCynna','#c2_6'].map(h=>one('bez gestu',h)));console.log('błędy',er,'niezaliczone',bad);await b.close()})()

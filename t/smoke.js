// Test dymny (jak t/smoke.py, bez Pythona): główne widoki na komputerze i telefonie bez błędów strony. NODE_PATH=$(npm root -g) node t/smoke.js
const {chromium}=require('playwright');const U=['/?miasto=gda','/?miasto=gda#mapa','/?miasto=gda#odjazdy','/?miasto=gda#polaczenia','/?miasto=gda#l2','/?miasto=gda#t2-0-0','/?miasto=gda#aktualnosci','/?miasto=km#','/?miasto=km#mapa','/?miasto=gda#sBrama%20Wy%C5%BCynna','/?miasto=gda#msip','/?miasto=prg#mapa'];
(async()=>{const b=await chromium.launch(),J=[];for(const [w,h,m] of [[1440,900,false],[390,844,true]])for(const u of U)J.push([w,h,m,u]);let bad=0;
 const one=async([w,h,m,u])=>{const c=await b.newContext({viewport:{width:w,height:h},isMobile:m,hasTouch:m,timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await c.newPage(),E=[];p.on('pageerror',e=>E.push(String(e.message).slice(0,200)));
  p.on('console',x=>{if(x.type()==='error'&&!/CORS|Failed to load|ERR_/.test(x.text()))E.push('c:'+x.text().slice(0,160))});await p.goto('http://localhost:'+(process.env.PORT||8765)+u);await p.waitForTimeout(4500);
  const t=await p.evaluate(()=>document.body.innerText.length);if(E.length||t<60)bad++;console.log(w,u,'tekst:',t,E.length?'BŁĘDY '+JSON.stringify(E.slice(0,3)):'ok');await c.close()};
 await Promise.all([0,1,2].map(async()=>{while(J.length)await one(J.shift())}));console.log('niezaliczone:',bad);await b.close()})();

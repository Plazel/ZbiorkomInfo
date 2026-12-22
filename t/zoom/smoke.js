const {chromium}=require('playwright');const fs=require('fs');const TILE=fs.readFileSync(__dirname+'/tile.png');
(async()=>{const b=await chromium.launch();
 for(const vp of [{width:1440,height:900},{width:390,height:844,m:1}]){const ctx=await b.newContext({viewport:{width:vp.width,height:vp.height},timezoneId:'Europe/Warsaw',serviceWorkers:'block',isMobile:!!vp.m,hasTouch:!!vp.m,deviceScaleFactor:vp.m?3:1});
  await ctx.route(/cartocdn|openstreetmap|geoportal|arcgisonline/,r=>r.fulfill({status:200,contentType:'image/png',body:TILE,headers:{'access-control-allow-origin':'*'}}));
  const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push('PE '+e.message));p.on('console',m=>{if(m.type()==='error'&&!/TUNNEL|Failed to load resource/.test(m.text()))errs.push(m.text())});
  for(const h of ['','#mapa','#odjazdy','#polaczenia','#t2-0-0','#mapa']){await p.goto('http://localhost:8765/?miasto=gda'+h);await p.waitForTimeout(3500)}
  await p.goto('about:blank');await p.goto('http://localhost:8765/?miasto=gda#mapa');await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(2000);
  // map: rotate, zoom, theme, orto
  await p.evaluate(()=>{setMapRot(35);zoomMap(.3);});await p.waitForTimeout(800);
  await p.screenshot({path:`/tmp/t/rot_${vp.width}.png`});
  await p.evaluate(()=>{document.documentElement.setAttribute('data-theme','dark')});await p.waitForTimeout(800);
  const st1=await p.evaluate(()=>TL.st+' '+document.querySelectorAll('#mapTiles img').length);
  await p.evaluate(()=>{MAP.orto=true;drawBase()});await p.waitForTimeout(800);const st2=await p.evaluate(()=>TL.st+' '+document.querySelectorAll('#mapTiles img').length+' filter='+document.getElementById('mapTiles').style.filter);
  await p.evaluate(()=>{MAP.orto=false;MAP.bgK='tosm';drawBase()});const st4=await p.evaluate(()=>'tosm TL.on='+TL.on+' cv='+document.getElementById('mapBase').width);await p.evaluate(()=>{MAP.bgK='carto';drawBase()});console.log(st4,await p.evaluate(()=>'carto TL.on='+TL.on));await p.evaluate(()=>{MAP.view='schema';drawBase()});const st3=await p.evaluate(()=>document.getElementById('mapTiles').hidden);
  console.log(vp.width,'dark:',st1,'| orto:',st2,'| schema hidden:',st3,'| errors:',errs);await ctx.close()}
 await b.close()})();

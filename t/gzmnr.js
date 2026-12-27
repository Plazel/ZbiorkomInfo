// GZM – numery taborowe pojazdów na żywo (serwer :8765, NODE_PATH=$(npm root -g)). PB=plik z oficjalnego źródła vehiclePositions, ZB=ten sam moment z zbiorkom.live
// (https://api.zbiorkom.live/api6-open/gzm/gtfsRealtime/default/vehiclePositions); każdy numer ze strony musi być na liście zbiorkom.live; zrzut /tmp/t/gzmnr.png
const {chromium}=require('playwright'),fs=require('fs');fs.mkdirSync('/tmp/t',{recursive:true});
(async()=>{const b=await chromium.launch(),p=await b.newPage({viewport:{width:390,height:844},deviceScaleFactor:2,colorScheme:'dark',timezoneId:'Europe/Warsaw'}),errs=[];p.on('pageerror',e=>errs.push(e.message));
 const pb=fs.readFileSync(process.env.PB),zb=fs.readFileSync(process.env.ZB).toString('latin1');
 await p.route(u=>!/localhost/.test(u.host),r=>/transportgzm/.test(r.request().url())&&/vehiclePositions/.test(r.request().url())?r.fulfill({status:200,body:pb,headers:{'access-control-allow-origin':'*'}}):r.abort());
 await p.goto('http://localhost:8765/?miasto=gzm#mapa');await p.waitForFunction(()=>typeof MAP!=='undefined'&&MAP.vb&&IDX,null,{timeout:40000});
 const czyste=await p.evaluate(()=>['125_12500700_trip_7_7289366','108_108001233_trip_7_1','125_125001045','120_1200045_trip_7_2','1045','abc',''].map(gzVehNum));
 const V=await p.evaluate(async()=>(await gdVehicles()||[]).map(v=>[v.line,v.label,v.id]));
 const zle=V.filter(v=>!/^\d{1,5}$/.test(v[1])||!zb.includes(v[2].split('_')[0].slice(1)+'_'+v[1]+'"')&&!zb.includes('_'+v[1]));
 console.log(JSON.stringify(czyste),'\npojazdów',V.length,'źle',zle.length,JSON.stringify(zle),V.map(v=>v[0]+':'+v[1]).join(' '));
 await p.evaluate(()=>vehMode(true));await p.waitForFunction(()=>VEH.list&&VEH.list.length,null,{timeout:20000});
 await p.evaluate(()=>{vehOpen(VEH.list.find(i=>i.v.line==='T15')||VEH.list[0])});await p.waitForFunction(()=>/Pojazd/.test((document.getElementById('runPanel')||{}).textContent||''),null,{timeout:20000}).catch(()=>console.log('brak panelu'));
 await p.waitForTimeout(1500);console.log(await p.evaluate(()=>(document.getElementById('runPanel')||{}).innerText));await p.screenshot({path:'/tmp/t/gzmnr.png'});console.log('błędy',errs);await b.close()})();

const {chromium}=require('playwright');const fs=require('fs');
const TILE=fs.readFileSync(__dirname+'/tile.png');
async function open(opts={}){const b=await chromium.launch({args:['--enable-gpu-rasterization','--ignore-gpu-blocklist']});
  const ctx=await b.newContext({viewport:opts.vp||{width:1440,height:900},deviceScaleFactor:opts.dpr||1,timezoneId:'Europe/Warsaw',serviceWorkers:'block',hasTouch:!!opts.touch,isMobile:!!opts.touch});
  await ctx.route(/cartocdn|openstreetmap|geoportal|arcgisonline/,async r=>{await new Promise(s=>setTimeout(s,opts.tileDelay??120));r.fulfill({status:200,contentType:'image/png',body:TILE,headers:{'access-control-allow-origin':'*'}})});
  if(opts.html){const h=fs.readFileSync(opts.html);await ctx.route(u=>u.hostname==='localhost'&&(u.pathname==='/'||u.pathname==='/index.html'),r=>r.fulfill({status:200,contentType:'text/html; charset=utf-8',body:h}))}   // (inna wersja strony)
  const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));p.on('console',m=>{if(m.type()==='error')errs.push(m.text())});
  await p.goto('http://localhost:'+(process.env.PORT||8765)+'/'+(opts.q||'?miasto=gda')+'#mapa');await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});await p.waitForTimeout(2500);
  return {b,p,errs}}
module.exports={open};

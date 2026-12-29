// Wzorzec tablic odjazdów i pojazdów ze strony do porównania z rdzeniem aplikacji (PorownajTablice.kt).
// OUT=katalog A=gda,waw N=12 (przystanków na miasto) [T=2026-12-29T16:20] node t/android/tablica.js – serwer repozytorium na :8765.
// Gdańsk i Bydgoszcz: odpowiedzi serwerów na żywo zmyślone z rozkładu (opóźnienia losowe, ale stałe); inne miasta – prawdziwe, zapisane w katalogu.
const {chromium}=require('playwright');const fs=require('fs'),cp=require('child_process'),crypto=require('crypto'),path=require('path');
const OUT=process.env.OUT||'/tmp/t/tablice',N=+(process.env.N||12),A=(process.env.A||'gda,waw,krk,poz,ldz,km').split(','),T=process.env.T?new Date(process.env.T+'+01:00'):new Date();
fs.mkdirSync(OUT,{recursive:true});const NET={};
const get=u=>NET[u]||(NET[u]=new Promise(r=>{const f=crypto.createHash('sha1').update(u).digest('hex')+'.bin';cp.execFile('curl',['-sf','-m','25','-o',path.join(OUT,f),u],e=>r(e?null:f))}));
(async()=>{const b=await chromium.launch({args:['--host-resolver-rules=MAP zi.test 127.0.0.1']}),out={T:T.getTime(),cities:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(110000);
    await p.route('**/*',async r=>{const u=r.request().url();if(/^http:\/\/zi\.test:8765/.test(u))return r.continue();
      if(!/^https:\/\/(api\.zbiorkom\.live|gtfs\.ztp\.krakow\.pl|www\.ztm\.poznan\.pl)\//.test(u))return r.abort();
      const f=await get(u);if(!f)return r.abort();return r.fulfill({body:fs.readFileSync(path.join(OUT,f)),headers:{'access-control-allow-origin':'*'}})});
    await p.clock.setFixedTime(T);await p.goto('http://zi.test:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async({N,c})=>{const fake={},base=mid0().getTime(),nowM=(Date.now()-base)/60000,hash=s=>{let h=7;for(const q of s)h=(h*31+q.charCodeAt(0))>>>0;return h};
      const cnt={};IDX.routes.filter(inCity).forEach(r=>rSA(r).forEach(n=>cnt[n]=(cnt[n]||0)+1));const names=Object.keys(cnt).sort((a,b)=>cnt[b]-cnt[a]||(a<b?-1:1)),S=[];
      for(let i=0;i<N;i++)S.push(names[i<N/2?i*3%names.length:Math.floor(names.length*i/N)]);
      const st=S.map((n,i)=>({n,c,poles:i%4===3?[...new Set(Object.values(IDX.stops).filter(s=>s[0]===n&&s[1]).map(s=>s[1]))].sort().slice(0,1):[]}));
      const tri=['gda','sop','gdy','all'].includes(c),iso=m=>new Date(base+Math.round(m*60000)).toISOString();
      if(tri||c==='byd'){const V=new Map(),M=await bydMap();
        for(const s of st){let L=[];for(const [k,sh] of depDayKeys())L.push(...await depFor(s,k,sh));L=L.filter(d=>d.t>nowM-10&&d.t<nowM+70).sort((a,b)=>a.t-b.t);
          if(c==='byd'){Object.entries(IDX.stops).filter(([id,X])=>id[0]==='b'&&X[0]===s.n&&(!s.poles.length||s.poles.includes(X[1]))).forEach(([id,X])=>{const i=M[String(parseInt(id.slice(1),10))];if(i==null)return;
              fake['byd'+i]={d:L.filter(d=>d.sid===id).map(d=>({sLinea:d.r.n,sDestino:d.head,iMinHastaPaso:Math.round(d.t+hash(d.r.id+d.t0)%7-1-nowM)})).filter(e=>e.iMinHastaPaso>=0)}});continue}
          ztmIds(s).forEach(([sid])=>{fake['dep'+sid]={departures:L.filter(d=>String(d.sid)===sid).map(d=>{const h=hash(d.r.id+d.t0),dl=(h%9-2)*50;
              const vid='V'+h%100000;if(d.r.op&&/^ZTM/.test(d.r.op)&&h%5&&d.t0<nowM&&d.t0+d.off[d.off.length-1]>nowM&&!V.has(vid)){const j=d.off.findIndex(o=>d.t0+o+dl/60>nowM);if(j>0){const a=IDX.stops[d.ps[j-1]],b=IDX.stops[d.ps[j]],f=(nowM-dl/60-d.t0-d.off[j-1])/Math.max(.1,d.off[j]-d.off[j-1]);
                  if(a[2]&&b[2])V.set(vid,{vehicleId:h%100000,vehicleCode:String(1000+h%2000),generated:iso(nowM-.1),routeShortName:d.r.n,headsign:d.head,scheduledTripStartTime:iso(d.t0),lat:a[2]+(b[2]-a[2])*f,lon:a[3]+(b[3]-a[3])*f,delay:dl+20,direction:90,vehicleService:'0'+(h%9+1)+'-01'})}}
              return {theoreticalTime:iso(d.t),estimatedTime:h%6?iso(d.t+(dl+40)/60):null,status:h%6?'REALTIME':'SCHEDULED',routeShortName:d.r.n,headsign:d.head,scheduledTripStartTime:iso(d.t0),delayInSeconds:dl}}).filter(e=>Date.parse(e.estimatedTime||e.theoreticalTime)>base+nowM*60000-60000)}})}
        fake.gps={vehicles:[...V.values()]};
        const f0=window.fetch;window.fetch=async(u,o)=>{u=String(u);const d=u.includes('?url=')?decodeURIComponent(u.split('?url=')[1]):u;let m;const J=j=>new Response(JSON.stringify(j||{}),{status:j?200:404});
          if(m=/departures\?stopId=(\d+)/.exec(d))return J(fake['dep'+m[1]]);if(/gpsPositions/.test(d))return J(fake.gps);if(m=/byd\?p=(\d+)/.exec(d))return J(fake['byd'+m[1]]);return f0(u,o)}}
      depRender=()=>{};const res=[];
      for(const s of st){let sch=[];for(const [k,sh] of depDayKeys())sch.push(...await depFor(s,k,sh));sch=sch.filter(d=>d.t>nowM-2&&d.t<nowM+300).sort((a,b)=>a.t-b.t);
        const row=d=>[d.r.n,(Math.floor(d.t*10+.501)/10).toFixed(1),d.head,d.pole||'',d.live?'L'+d.delay:'',brdTime(d,nowM,c).replace(/<span.*/,'>>>')].join('|');
        depCfg.stops=[s];depCfg.stops2=[];depCfg.split=false;await depLoadData();res.push({s,sch:sch.map(d=>row(d)+'|'+d.t0+'|'+d.k),live:DEP.data[0].filter(d=>d.t>nowM-1&&d.t<nowM+120).map(row),src:DEP.src})}
      const V=await gdVehicles();let veh=null;if(V){veh=[];for(const v of V){const dl=v.trip?await vehDelay(v.trip):v.delay;const r=IDX.routes.find(q=>q.n===v.line&&inCity(q));veh.push([v.id,v.label||'',v.line,v.head,v.lat.toFixed(5),v.lon.toFixed(5),dl==null?'':Math.round(dl)].join('#'))}}
      return {st:res,veh,fake,mode:V&&V.mode}},{N,c});
    console.log(c,out.cities[c].st.map(s=>s.live.filter(x=>x.split('|')[4]).length).join(' '),'pojazdy',out.cities[c].veh&&out.cities[c].veh.length);await x.close()}));
  out.net={};for(const u in NET)out.net[u]=await NET[u];
  fs.writeFileSync(path.join(OUT,'wzorzec.json'),JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

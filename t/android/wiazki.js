// Wzorzec ze strony do porównania układu linii na mapie (parCore) z rdzeniem aplikacji (Wiazki.kt).
// OUT=plik.json A=gda,poz,km  NODE_PATH=$(npm root -g) node t/android/wiazki.js – serwer repozytorium na :8765; potem android/uruchom.sh PorownajWiazki plik.json
const {chromium}=require('playwright');const fs=require('fs');const OUT=process.env.OUT||'/tmp/t/wiazki.json',A=(process.env.A||'gda,gdy,poz,km,krk,waw').split(',');
(async()=>{const b=await chromium.launch(),out=[];
  for(const c of A){const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block',viewport:{width:390,height:700}}),p=await x.newPage();p.setDefaultTimeout(400000);
    await p.route(u=>!/^http:\/\/localhost:8765/.test(u.href),r=>r.abort());await p.goto('http://localhost:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    const r=await p.evaluate(async c=>{await openMap();for(let i=0;i<400&&!(MAP.data&&MAP.vb&&MAP.drawn==='geo');i++)await new Promise(r=>setTimeout(r,50));
      const R=IDX.routes.filter(r=>inCity(r)&&MAP.data.routes[r.id]&&MAP.data.routes[r.id].g.length),by=n=>R.find(r=>r.n===n),S=[];
      // zestawy: jedna linia, kilka, tramwaje, linie najgęstszych przystanków, wszystkie autobusy (raz)
      const cnt={};R.forEach(r=>rSA(r).forEach(n=>(cnt[n]||(cnt[n]=new Set())).add(r.id)));const top=Object.entries(cnt).sort((a,b)=>b[1].size-a[1].size||(a[0]<b[0]?-1:1));
      S.push(['jedna',[(by('6')||by('2')||R[0]).id]]);S.push(['dwie',R.slice(3,5).map(r=>r.id)]);const tr=R.filter(r=>r.t==='tram');if(tr.length)S.push(['tramwaje',tr.map(r=>r.id)]);
      for(const i of [0,3,12,40])if(top[i])S.push([top[i][0],[...top[i][1]]]);S.push(['co ósma',R.filter((r,i)=>i%8===0).map(r=>r.id)]);
      const o=[];for(const [n,ids] of S){MAP.hl=new Set(ids);MAP.stopHL=null;MAP.varOf={};const C=parCourses();if(!C.length)continue;const cs=C.map(c=>({id:c.id,c:parFlat(c.src),g:c.g,m:c.m,o:c.o,pale:c.pale,ds:c.ds})),E=PARC.make(cs);
        // środek: punkt z największą liczbą przebiegów w pobliżu
        const g=new Map();cs.forEach((q,i)=>{const s=new Set();for(let j=0;j<q.c.length;j+=2)s.add(Math.floor(q.c[j]/3)+','+Math.floor(q.c[j+1]/3));s.forEach(k=>g.set(k,(g.get(k)||0)+1))});const k0=[...g].sort((a,b)=>b[1]-a[1]||(a[0]<b[0]?-1:1))[0][0].split(',').map(Number),cx=k0[0]*3+1.5,cy=k0[1]*3+1.5;
        const G=[];let lv=null;for(const k of [.35,.2,.09,.04,.021,.0105,.005]){const w=390*k*2.2,h=700*k*2.2,win={x:cx-w/2,y:cy-h/2,w,h},r=E.geo(k,win,lv);lv=r.lv;G.push({k,win:[win.x,win.y,w,h],lv,ox:r.ox,oy:r.oy,ms:Math.round(r.ms),out:r.out.map(a=>a&&[...a]),same:r.same,str:r.str})}
        o.push({n,cs:cs.map(q=>({...q,c:[...q.c]})),G})}
      return o},c);out.push({c,s:r});console.log(c,r.map(s=>s.n+' '+s.cs.length).join(', '));await x.close()}
  fs.writeFileSync(OUT,JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

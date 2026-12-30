// Wzorzec połączeń, kolorów linii, sekcji i wyszukiwania ze strony (PorownajPolaczenia.kt).
// OUT=plik.json A=gda,waw N=20 (par na miasto) [T=2026-12-29T16:20] node t/android/polaczenia.js – serwer repozytorium na :8765
const {chromium}=require('playwright');const fs=require('fs');
const OUT=process.env.OUT||'/tmp/t/pol.json',N=+(process.env.N||20),A=(process.env.A||'gda,waw,krk,byd,km,ns').split(','),T=process.env.T||'2026-12-29T16:20:00';
(async()=>{const b=await chromium.launch(),out={T,cities:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(110000);
    await p.route(u=>!/^http:\/\/localhost:8765/.test(u.href),r=>r.abort());await p.clock.setFixedTime(new Date(T));
    await p.goto('http://localhost:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async({N,c})=>{const R=IDX.routes.filter(inCity),hx=v=>{const d=document.createElement('i');d.style.color=v;document.body.appendChild(d);const m=getComputedStyle(d).color.match(/\d+/g);d.remove();return '#'+m.slice(0,3).map(x=>(+x).toString(16).padStart(2,'0')).join('')};
      const col={};R.forEach(r=>{if(r.f||r.t==='rail')col[r.id]=hx(colOf(r))+hx(txtOf(r))});
      const sec=sections(R).map(s=>[s.name||s[0],(s.lines||s[1]).map(r=>r.id)]);
      /* kolejność znaków linii przy krańcach */MAP.routes=sections().flatMap(s=>s.lines);const kol=[...R].sort(lineOrd()).map(r=>r.id);
      const q={};for(const s of ['1','brama','dw','sp','Politechnika 01','os','rynek','x']){GUIDE.open=false;q[s]=gsItemsAll(s).filter(x=>x.k==='l'||x.k==='s').map(x=>x.k+'|'+(x.r?x.r.id:x.n)+'|'+(x.p||'')+'|'+(x.a||''))}
      /* połączenia: te same kroki co jpSearch, bez okna */
      const nm=[...new Set(jpRoutes().flatMap(r=>rSA(r)))].sort(),pt=n=>{const s=Object.values(IDX.stops).find(s=>s[0]===n);return {kind:'stop',name:n,label:n,lat:s[2],lon:s[3]}},res=[];let sd=7;const rnd=()=>(sd=(sd*1103515245+12345)%2147483648)/2147483648;
      window.jpDraw=()=>{};openJP();await new Promise(r=>setTimeout(r,700));
      for(let i=0;i<N;i++){const f=pt(nm[Math.floor(rnd()*nm.length)]),t=pt(nm[Math.floor(rnd()*nm.length)]);if(i%4===3){f.kind='pt';f.label='A';f.lat+=.003;t.kind='pt';t.label='B';t.lon-=.004}
        const pref=['fast','few','walk'][i%3],risky=i%5===4,mode=i%2?'arr':'dep',time=['08:10','16:45','23:30','05:00','12:00'][i%5];
        store.set('ztm.jp',{pref,risky,modes:i%7===6?{tram:true,trol:true,bus:true,rail:false}:{tram:true,trol:true,bus:true,rail:true}});JP.from=f;JP.to=t;JP.mode=mode;JP.skip=9;document.getElementById('jpTime').value=time;JP.res=[];JP.busy=false;await jpSearch();
        const N0=JP.N,L=N0.dep;const zn=P=>P?P.length+':'+Math.round(P.reduce((a,q,i)=>i?a+Math.hypot(q[0]-P[i-1][0],q[1]-P[i-1][1]):0,0)*100):'-',pie=[];for(const J of JP.res||[]){const a=(JP.acA||[]).find(x=>x[0]===J.acc[1]),e=(JP.acE||[]).find(x=>x[0]===J.egr[1]),o=[];if(J.acc[0]>0)o.push(zn(a&&a[3]));for(const l of J.legs)if(l.t==='walk'){const w=await pieWalk(N0,l.a,l.b);o.push(zn(w&&w[2]))}if(J.egr[0]>0)o.push(zn(e&&e[3]));pie.push(o.join(' '))}
        res.push({pie,f,t,pref,risky,rail:i%7!==6,mode,time,day:document.getElementById('jpDate').value,w:JP.walkOnly,j:(JP.res||[]).map(J=>[J.tm.dep,J.tm.arr,J.tm.walk,J.rec?1:0,J.legs.map(l=>l.t==='walk'?'w'+l.m:N0.trips[l.T].r.id+':'+N0.trips[l.T].di+':'+N0.trips[l.T].b+':'+(l.bc-N0.trips[l.T].c0)+':'+(l.ec-N0.trips[l.T].c0+1)).join(' ')].join('|'))})}
      return {col,sec,kol,q,res}},{N,c});
    console.log(c,Object.keys(out.cities[c].col).length,out.cities[c].res.map(r=>r.j.length).join(' '));await x.close()}));
  fs.writeFileSync(OUT,JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

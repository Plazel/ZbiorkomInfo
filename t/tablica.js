// Tablice i strona przystanku względem danych linii: dla N przystanków każdego miasta odjazdy z depFor (tablica Odjazdów) = wszystkie odjazdy z plików linii
// liczone tu niezależnie (każdy postój kursu, na którym można wsiąść – oprócz ostatniego i przejazdu na drugi słupek tego samego krańca).
// A=gda,krk T=2026-12-28T14:20 N=150 P=8765 NODE_PATH=$(npm root -g) node t/tablica.js
const {chromium}=require('playwright');const E=process.env,A=(E.A||'gda').split(','),T=E.T||'2026-12-28T14:20',P=E.P||8765,N=+(E.N||150);
(async()=>{const b=await chromium.launch();await Promise.all(A.map(async c=>{const p=await (await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage();const er=[];p.on('pageerror',e=>er.push(e.message));
await p.clock.setFixedTime(new Date(T+':00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}`,{waitUntil:'domcontentloaded'});
try{await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes&&IDX.routes.filter(inCity).length,null,{timeout:40000})}catch(e){console.log(c,'BRAK LINII');return}
if(await p.evaluate(()=>city)!==c){console.log(c,'NIEZNANE MIASTO – strona otworzyła',await p.evaluate(()=>city));return}
const o=await p.evaluate(async([N])=>{const R=IDX.routes.filter(inCity),td=ymd(new Date()),nm=s=>IDX.stops[s][0],all={},pk={},ex=[];
 for(const r of R){const L=(pk[r.rp]=pk[r.rp]||await (await fetch('data/rp/'+r.rp+'.json')).json())[r.id];if(!L||!L.d0)continue;
  const add=(n,ds,sh)=>L.dirs.forEach(d=>{const i=Math.round((dOf(ds)-dOf(L.d0))/864e5),k=i<0||i>=d.dt.length?-1:d.dt[i];if(k<0)return;d.plans[k].forEach(([t0,pi])=>{const [pat,off,nb]=d.prof[pi],ps=d.pats[pat];
    ps.forEach((x,j)=>{const S=nm(d.stops[x][0]);const tw=IDX.stops[d.stops[x][0]][4];if(['gda','gdy','sop'].includes(city)&&tw!==city&&tw!=='oth')return;if(ps.slice(j).every(y=>nm(d.stops[y][0])===S))return;
     /* dwa słupki jednego przystanku pod rząd – jeden postój (pierwszy słupek) */ if(j&&nm(d.stops[ps[j-1]][0])===S)return;
     /* tylko dla wysiadających (pickup_type=1) – to nie odjazd */ if(nb&&nb.includes(j))return;
     const m=t0+off[j]+sh;(all[S]=all[S]||[]).push(r.n+' '+m)})})});
  add(0,dAdd(td,-1),-1440);add(0,td,0);add(0,dAdd(td,1),1440)}
 const names=Object.keys(all).sort(),st=Math.max(1,Math.floor(names.length/N)),pick=names.filter((_,i)=>i%st===0);let n=0,miss=0,extra=0;const ml={},t=pick.slice(0,N);
 const cnt=a=>{const m=new Map();a.forEach(x=>m.set(x,(m.get(x)||0)+1));return m};
 await Promise.all(t.map(async S=>{const g=[];for(const [k,sh] of depDayKeys())g.push(...await depFor({n:S,c:city},k,sh));
  const W=cnt(all[S].filter(x=>+x.split(' ').pop()>=0&&+x.split(' ').pop()<1440)),G=cnt(g.filter(x=>x.t>=0&&x.t<1440).map(x=>x.r.n+' '+x.t));
  W.forEach((v,k)=>{n+=v;const q=v-(G.get(k)||0);if(q>0){miss+=q;ml[k.split(' ')[0]]=(ml[k.split(' ')[0]]||0)+q;if(ex.length<6)ex.push('brak '+S+' '+k)}});G.forEach((v,k)=>{const q=v-(W.get(k)||0);if(q>0){extra+=q;if(ex.length<10)ex.push('nadmiar '+S+' '+k)}})}));
 return {przyst:t.length,odjazdy:n,brak:miss,nadmiar:extra,linie:ml,ex}},[N]);
console.log(c,JSON.stringify(o),er.length?er.slice(0,3):'')}));await b.close()})();

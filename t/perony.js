/* Perony pociągów (25.12.2026): tablica Odjazdów i strona przystanku – przy każdym pociągu jego własny peron (prof[pi][3]), wybór peronu, trasa linii „peron 4 / 6”, bez zmian kolumn dni.
   P=port (strona i dane po zmianie), Z=katalog zrzutów. Zegar: DATA=2026-12-28 */
const {chromium}=require('playwright');const P=process.env.P||8765,Z=process.env.Z||'/tmp/t',DT=process.env.DATA||'2026-12-28';
const M=[['poz','Poznań Główny'],['krk','Kraków Główny'],['waw','Warszawa Gdańska'],['gdy','Gdynia Główna'],['gda','Gdańsk Główny'],['km','Krynica-Zdrój']];
(async()=>{const b=await chromium.launch();let bad=0;
await Promise.all(M.map(async([c,st],i)=>{const p=await(await b.newContext({viewport:{width:i%2?390:1300,height:850},timezoneId:'Europe/Warsaw',serviceWorkers:'block'})).newPage(),er=[];p.on('pageerror',e=>er.push(e.message));p.setDefaultTimeout(60000);
 await p.clock.setFixedTime(new Date(DT+'T14:20:00+01:00'));await p.goto(`http://localhost:${P}/?miasto=${c}#s${encodeURIComponent(st)}`);await p.waitForSelector('#spAllBox .spTable');await p.waitForTimeout(500);await p.screenshot({path:`${Z}/peron_${c}.png`});
 const o=await p.evaluate(async([c,st])=>{const W=[],ds=todayType().ds;let dn=0;const per=new Set();
  for(const r of IDX.routes.filter(r=>inCityOf(r,city)&&rSA(r).includes(st))){const L=await loadRoute(r.id);if(!L.d0)continue;const i=Math.round((dOf(ds)-dOf(L.d0))/864e5);
   L.dirs.forEach(d=>{const k=d.dt[i];if(!(k>=0))return;d.plans[k].forEach(([t0,pi])=>{const [q,off,nb,pf]=d.prof[pi];d.pats[q].forEach((s,j)=>{const S=IDX.stops[d.stops[s][0]];if(S[0]!==st||S[5]!=='rail'||(nb||[]).includes(j)||j===off.length-1)return;
     const pl=pf&&pf[j]!==undefined?pf[j]:S[1];if(pf&&pf[j]!==undefined)dn++;per.add(pl);W.push(r.n+'|'+(t0+off[j])+'|'+pl)})})})}
  const K=depDayKeys()[1],G=(await depFor({n:st,c:city,poles:[]},...K)).filter(x=>x.r.t==='rail'),g=new Set(G.map(x=>x.r.n+'|'+x.t+'|'+x.pole));
  const one=[...per].filter(Boolean).sort()[0],F=(await depFor({n:st,c:city,poles:[one]},...K)).filter(x=>x.r.t==='rail');
  return {pociagi:W.length,inny:dn,brak:[...W].filter(x=>!g.has(x)).slice(0,4),nadmiar:[...g].filter(x=>!W.includes(x)).slice(0,4),peron:one,filtr:F.length-[...W].filter(x=>x.endsWith('|'+one)).length,obce:F.filter(x=>x.pole!==one).length,
   wybor:[...per].filter(x=>x&&!document.querySelector('#spPoleSel')?.textContent.includes(x))}},[c,st]);
 /* lista trasy: stacja z kilkoma peronami w jednym wierszu */
 const l=await p.evaluate(async st=>{for(const r of IDX.routes.filter(r=>r.t==='rail'&&inCityOf(r,city)&&rSA(r).includes(st))){const L=await loadRoute(r.id);for(const [di,d] of L.dirs.entries())if(d.prof.some(x=>x[3]))for(let i=0;i<d.stops.length;i++)if(/\//.test(railNum(d,i)))return [r.id,di,i,railNum(d,i),L.dirs.map(d=>wkCols([d]).map(g=>g.k).join()).join(' ; ')]}return null},st);
 if(l){await p.evaluate(h=>location.hash=h,'#l'+l[0]);await p.waitForTimeout(2500);l.push(await p.evaluate(()=>[...document.querySelectorAll('.slist .num')].filter(e=>/\//.test(e.textContent)).map(e=>e.closest('li').innerText.replace(/\s+/g,' ')).slice(0,3)),await p.evaluate(()=>[...document.querySelectorAll('.slist li')].filter(e=>e.scrollWidth>e.clientWidth+1).length));await p.screenshot({path:`${Z}/peronl_${c}.png`})}
 if(o.brak.length||o.nadmiar.length||o.filtr||o.obce||er.length)bad++;console.log(c,st,JSON.stringify(o),JSON.stringify(l),er.slice(0,2))}));console.log('bad',bad);await b.close()})();

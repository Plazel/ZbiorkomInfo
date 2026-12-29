// Wzorzec ze strony do porównania z rdzeniem aplikacji: rozkłady przystanków i widoki linii odczytane z ekranu (DOM).
// OUT=plik.json T=2026-12-28T14:20 A=gda,waw N=40 (linii na miasto) node t/android/wzorzec.js – serwer repozytorium na :8765
const {chromium}=require('playwright');const fs=require('fs');
const OUT=process.env.OUT||'/tmp/t/wzorzec.json',T=process.env.T||'2026-12-28T14:20:00',N=+(process.env.N||40),A=(process.env.A||'gda,gdy,waw,krk,byd').split(',');
(async()=>{const b=await chromium.launch(),out={T,cities:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(110000);
    await p.route(u=>!/^http:\/\/localhost:8765/.test(u.href),r=>r.abort());await p.clock.setFixedTime(new Date(T+(T.length>16?'':':00')));
    await p.goto('http://localhost:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async N=>{const tx=e=>{if(!e)return '';if(e.querySelector('svg')){e=e.cloneNode(true);e.querySelectorAll('svg').forEach(x=>x.remove())}return e.textContent.replace(/\s+/g,' ').trim()},wait=()=>new Promise(r=>setTimeout(r));
      const R=IDX.routes.filter(inCity),S=[],step=Math.max(1,R.length/N);for(let i=0;i<R.length;i+=step)S.push(R[Math.floor(i)]);
      for(const q of ['3','6','2','8','171','S2','P2','700','760','M1','K7','RX1','4'])  {const r=R.find(r=>r.n===q);if(r&&!S.includes(r))S.push(r)}
      const out={stops:[],lines:[]};
      /* (kolory, komunikaty, objazdy i brygady nie wchodzą do porównania) */
      window.dtCxl=async()=>null;window.dtFor=async()=>null;window.lineWarnLive=()=>{};
      for(let k=0;k<S.length;k++){const r=S[k],L=await loadRoute(r.id);
        for(const w of [0,1]){WEEK=w;
          await renderLine(r.id);const d=[...document.querySelectorAll('#dirs .dir:not(.fanDir)')].map(e=>({h:tx(e.querySelector('.dirname')),r:[...e.querySelectorAll('ul.slist>li')].map(li=>li.dataset.si===undefined?'#'+tx(li):[li.dataset.si,tx(li.querySelector('.nm')),tx(li.querySelector('.num')),(li.classList.contains('end')?'e':'')+(li.classList.contains('var')?'v':'')+(li.classList.contains('noDep')?'n':'')+(li.querySelector('.hand')?'h':'')].join('|'))}));
          out.lines.push({id:r.id,w,d,wk:tx(document.querySelector('.wkRng')),fan:[...document.querySelectorAll('.fanD summary .nm')].map(tx)});
          for(let di=0;di<L.dirs.length;di++){const n=L.dirs[di].stops.length;const P=[0,Math.floor(n/2),n-2,(k*7+w*3)%n].filter((v,i,a)=>v>=0&&v<n&&a.indexOf(v)===i);
            const D0=L.dirs[di],J=D0.cz?D0.pats[D0.cz[0]].slice(-1)[0]:-1;   /* (stacja przesiadki S2 – zawsze) */
            for(const si of (w?P.slice(1,2):P).concat(J<0||(w?P.slice(1,2):P).includes(J)?[]:[J])){for(const q in FAN)delete FAN[q];await renderStop(r.id,di,si);const g=document.getElementById('grid');if(!g){out.stops.push({id:r.id,w,di,si,line:1});continue}
              out.stops.push({id:r.id,w,di,si,hd:tx(document.querySelectorAll('.fromto2 .ftN')[1]),
                c:[...g.querySelectorAll('.col')].map(c=>({t:tx(c.querySelector('.dl')),d:tx(c.querySelector('.dd')),u:tx(c.querySelector('.untl:not(.no)')),x:tx(c.querySelector('.xnote')),n:c.dataset.td||'',e:tx(c.querySelector('.empty')),
                  r:[...c.querySelectorAll('tr.h')].map(t=>tx(t.querySelector('.hr'))+(t.classList.contains('gp')?'g':'')+':'+[...t.querySelectorAll('.mins>span')].map(s=>s.classList.contains('fq')?tx(s):tx(s)+(s.classList.contains('tw1')?'~1':s.classList.contains('tw2')?'~2':'')+(s.classList.contains('nx')?'!':'')).join(' '))})),
                n:[...g.querySelectorAll('.notes p')].map(tx).filter(t=>!/^Źródło|na żądanie – zgłoś|kursuje w dwóch częściach/.test(t)),m:tx(g.querySelector('.noRun')),
                r:[...document.querySelectorAll('#sl tr.r')].map(t=>[t.dataset.si,tx(t.querySelector('.n')),tx(t.querySelector('.p')),tx(t.querySelector('.m')),(t.classList.contains('cur')?'c':'')+(t.classList.contains('end')?'e':'')+(t.classList.contains('var')?'v':'')+(t.classList.contains('noDep')?'n':'')+(t.querySelector('.hand')?'h':'')].join('|')),
                f:[...document.querySelectorAll('.fanSel option')].map(o=>tx(o)+(o.selected?'*':''))})}}}
        if(k%8===0)await wait()}
      return out},N);console.log(c,out.cities[c].lines.length,out.cities[c].stops.length);await x.close()}));
  fs.writeFileSync(OUT,JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

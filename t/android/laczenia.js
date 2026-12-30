// Wzorzec łączeń linii ze strony (PorownajLaczenia.kt): lista łączeń miasta, wspólne przystanki i rozkłady odczytane z ekranu (DOM).
// OUT=plik.json A=gda,waw N=25 (łączeń na miasto) [T=2026-12-29T16:20] TZ=Europe/Warsaw node t/android/laczenia.js – serwer repozytorium na :8765
const {chromium}=require('playwright');const fs=require('fs');const A=(process.env.A||'gda,gdy,sop,all,waw,krk,poz,km,ns,byd,prg,ham,fl').split(','),N=+(process.env.N||12),T=process.env.T||'2026-12-29T16:20';
(async()=>{const b=await chromium.launch(),out={T,cities:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(280000);p.on('pageerror',e=>console.log(c,'PE',e.message));
    await p.route(u=>!/^http:\/\/localhost:8765/.test(u.href),r=>r.abort());await p.clock.setFixedTime(new Date(T+':00'));
    await p.addInitScript(()=>{try{localStorage.setItem('ztm.custom',JSON.stringify([['3','8'],['2','6'],{c:'tri',l:['12','6']},{c:'tri',l:['2','6'],u:1},{c:'waw',l:['9','7']},{c:'ns',l:['5','1']}]))}catch(e){}});
    await p.goto('http://localhost:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async N=>{const tx=e=>{if(!e)return '';if(e.querySelector('svg')){e=e.cloneNode(true);e.querySelectorAll('svg').forEach(x=>x.remove())}return e.textContent.replace(/\s+/g,' ').trim()};
      const chips=()=>[...document.querySelectorAll('#groups .group')].map(g=>[...g.querySelectorAll('.chip')].map(c=>c.textContent.trim()).join('+'));
      {const k0=comboOkKnown;comboOkKnown=()=>true;renderGroups();comboOkKnown=k0}const wsz=chips();const {v,tr}=autoGroups();for(const g of [...tr,...v])await comboOk(g);renderGroups();const dobre=chips();
      const out={wsz,dobre,k:[]};const G=dobre.slice(0,N).map(g=>g.split('+').map(n=>BYNAME[n].id));let z=7;const R=n=>{z=(z*1103515245+12345)&0x7fffffff;return Math.floor(z/0x7fffffff*n)%n};
      const rs=IDX.routes.filter(inCity),byN={};rs.forEach(r=>r.sn.forEach(n=>(byN[n]=byN[n]||[]).push(r)));const W=Object.keys(byN).filter(n=>byN[n].length>2);
      for(let i=0;i<N&&W.length;i++){const L=byN[W[R(W.length)]],m=new Set();for(let k=0;k<2+R(3);k++)m.add(L[R(L.length)].id);if(m.size>1)G.push([...m])}
      for(const ids of G){const key=ids.join('_'),C=await buildCombo(key),q={ids,d:[],s:[]};WEEK=0;await renderCombo(key);
        q.d=[...document.querySelectorAll('#dirs .dir')].map(e=>({m:[...e.querySelectorAll('.members .chip')].map(x=>x.textContent.trim()).join('+'),l:[...e.querySelectorAll('ul.slist>li')].map(li=>li.classList.contains('seg-break')?'#':tx(li.querySelector('.nm'))+(li.querySelector('.hand')?' (ż)':''))}));
        for(let ci=0;ci<C.dirs.length;ci++)for(const w of [0,1]){const n=C.dirs[ci].common.length,i=w?R(n):R(n-1);WEEK=w;await renderComboStop(key,ci,i);const g=document.getElementById('grid');
          q.s.push({ci,i,w,wk:tx(document.querySelector('.wkRng')),hd:tx(document.querySelectorAll('.fromto2 .ftN')[1]),
            c:[...g.querySelectorAll('.col')].map(c=>({t:tx(c.querySelector('.dl')),d:tx(c.querySelector('.dd')),u:tx(c.querySelector('.untl:not(.no)')),x:tx(c.querySelector('.xnote')),n:c.dataset.td||'',e:tx(c.querySelector('.empty')),
              r:[...c.querySelectorAll('tr.h')].map(t=>tx(t.querySelector('.hr'))+(t.classList.contains('gp')?'g':'')+':'+[...t.querySelectorAll('.mins>span')].map(s=>tx(s)+'/'+(s.dataset.k||'').split(' L')[1]+(s.classList.contains('nx')?'!':'')).join(' '))})),
            n:[...g.querySelectorAll('.notes p')].map(tx).filter(t=>!/^Źródło/.test(t)),m:tx(g.querySelector('.noRun')),
            r:[...document.querySelectorAll('#sl tr')].map(t=>t.classList.contains('brk')?'#':[tx(t.querySelector('.n')),tx(t.querySelector('.m')),(t.classList.contains('cur')?'c':'')+(t.querySelector('.hand')?'h':'')].join('|'))})}
        out.k.push(q)}
      return out},N);console.log(c,out.cities[c].wsz.length,out.cities[c].dobre.length,out.cities[c].k.length);await x.close()}));
  fs.writeFileSync(process.env.OUT,JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

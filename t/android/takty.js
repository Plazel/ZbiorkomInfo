// Wzorzec Taktów i łączenia linii ze strony (PorownajTakty.kt): OUT=plik.json A=gda,waw N=40 [T=2026-12-29T16:20] node t/android/takty.js – serwer repozytorium na :8765
const {chromium}=require('playwright');const fs=require('fs');const A=(process.env.A||'gda,gdy,waw,krk,poz,km,ns,prg').split(','),N=+(process.env.N||40),T=process.env.T?new Date(process.env.T+'+01:00'):new Date();
(async()=>{const b=await chromium.launch({args:['--host-resolver-rules=MAP zi.test 127.0.0.1']}),out={T:T.getTime(),cities:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(110000);await p.route('**/*',r=>/^http:\/\/zi\.test:8765/.test(r.request().url())?r.continue():r.abort());
    await p.clock.setFixedTime(T);await p.goto('http://zi.test:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async({N,c})=>{let z=11;const R=n=>{z=(z*1103515245+12345)&0x7fffffff;return Math.floor(z/0x7fffffff*n)%n};const rs=IDX.routes.filter(inCity),D=winDays().map(x=>x.ds);const res={dni:D,k:[],p:[]};TK.city=c;
      const el=document.createElement('div');el.innerHTML='<div id="tkStats"></div><ol id="tkList"></ol>';document.body.append(el);
      const wynik=()=>{tkList();const li=[...document.querySelectorAll('#tkList li')].filter(l=>l.children.length>2),st=[...document.querySelectorAll('#tkStats b')].map(b=>b.textContent.replace(' min','').replace('–','null')),t=[...document.querySelectorAll('#tkStats span')].map(s=>s.textContent);
        return {l:li.map(l=>{const g=l.children[3].textContent;const pl=l.children[2].querySelector('.spPole');const head=pl?l.children[2].textContent.slice(0,-pl.textContent.length).trim():l.children[2].textContent;return l.children[0].textContent+' '+l._n+' '+head+(l._p!==undefined?' '+l._p:'')+' '+(g==='pierwszy'?'null':parseInt(g))+(l.classList.contains('hl')?' *':'')+(l.classList.contains('out')?' -':'')}),
          s:st.length?[st[0],st[1],st[2],st[3],(/do (\d\d:\d\d)/.exec(t[3])||[0,'null'])[1],st[4],st[5]].join('|'):''}};
      /* numer linii i słupek przy wierszu – z danych, nie z rysunku */
      const chip0=chip;window.chip=chip0;const ap=Element.prototype.appendChild;const L0=document.getElementById('tkList');L0.appendChild=function(li){const i=L0.children.length;li._i=i;return ap.call(L0,li)};
      const lista=()=>{const all=TK.mode==='s'?tkStopDeps():(()=>{const C=TK.C,DD=C.dirs[TK.dir],o=[];DD.members.forEach(m=>{const L=C.Ls[m.li];depsAtKey(L.dirs[m.di],TK.stop,dayKeyOf(TK.date,L),m.at?m.at[TK.stop]:undefined).forEach(x=>o.push({...x,r:C.rs[m.li]}))});return o})();all.sort((a,b)=>a.t-b.t);return all.filter((x,i)=>!(i&&all[i-1].t===x.t&&all[i-1].r===x.r))};
      const razem=()=>{const w0=lista();const old=wynik;tkList();[...document.querySelectorAll('#tkList li')].forEach((l,i)=>{if(w0[i]){l._n=w0[i].r.n;if(TK.mode==='s')l._p=w0[i].pole}});const f=tkList;window.tkList=()=>{};try{return old()}finally{window.tkList=f}};
      const byN={};rs.forEach(r=>rSA(r).forEach(n=>(byN[n]=byN[n]||[]).push(r)));const wsp=Object.keys(byN).filter(n=>byN[n].length>1),grupy=[];
      Object.keys(CORRIDORS).concat(LOOP_PAIRS).forEach(k=>{const l=k.split('_');if(l.every(id=>rs.some(r=>r.id===id)))grupy.push(l)});
      while(grupy.length<N&&wsp.length){const L=byN[wsp[R(wsp.length)]],m=new Set(),q=R(6)?2+R(3):1;for(let i=0;i<q;i++)m.add(L[R(L.length)].id);grupy.push([...m])}
      for(const ids of grupy){const C=ids.length===1?singleCombo(rs.find(r=>r.id===ids[0]),await loadRoute(ids[0])):await buildCombo(ids.join('_'));const op=['gt','lt','eq'][R(3)],x=[5,10,15][R(3)];
        const k={ids,op,x,d:C.dirs.map(d=>`[${d.members.map(m=>C.rs[m.li].id+'/'+m.di+'/'+(m.at?'['+Object.keys(m.at).sort().map(n=>n+'='+m.at[n]).join(', ')+']':'')).join(', ')}] [${d.common.join(', ')}] [${(d.breaks||d.common.map(()=>false)).join(', ')}]`),t:[]};
        for(let i=0;i<3&&C.dirs.length;i++){const di=R(C.dirs.length),n=C.dirs[di].common[R(C.dirs[di].common.length-1)],ds=D[R(D.length)],h=R(2);Object.assign(TK,{mode:'l',C,dir:di,stop:n,date:ds,hl:true,op,x,from:h?'06:00':'',to:h?'20:30':'',spoles:[]});k.t.push({di,n,ds,a:h?360:null,b:h?1230:null,...razem()})}
        res.k.push(k)}
      const S=depStopIndex(c);for(let i=0;i<N;i++){const s=S[R(S.length)],poles=R(3)&&s.poles.length>1?[s.poles[R(s.poles.length)]]:[],ds=D[R(D.length)];const RR=rs.filter(r=>rSA(r).includes(s.n));
        Object.assign(TK,{mode:'s',sname:s.n,spoles:poles,date:ds,SL:await Promise.all(RR.map(async r=>[r,await loadRoute(r.id)])),hl:true,op:'gt',x:15,from:'',to:''});res.p.push({n:s.n,poles,ds,...razem()})}
      return res},{N,c});await x.close();console.log(c,'gotowe')}));
  fs.writeFileSync(process.env.OUT,JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

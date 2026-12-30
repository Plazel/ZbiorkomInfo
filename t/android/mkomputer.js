// Wzorzec logiki mKomputera ze strony: dzisiejsze kursy linii, brygady, zmiany trasy (sieć połączeń, przeliczony kurs), komunikaty.
// OUT=plik.json A=gda,waw,krk,poz,byd N=8 T=2026-12-29T14:20 node t/android/mkomputer.js – serwer repozytorium na :8765; porównanie: PorownajMkomputer.kt
const {chromium}=require('playwright');const fs=require('fs');const OUT=process.env.OUT||'/tmp/t/mkomputer.json',N=+(process.env.N||8),A=(process.env.A||'gda,gdy,waw,krk,poz,byd,ns,km').split(','),T=new Date((process.env.T||'2026-12-29T14:20')+':00+01:00');
(async()=>{const b=await chromium.launch({args:['--host-resolver-rules=MAP zi.test 127.0.0.1']}),out={T:T.getTime(),cities:{}};
  await Promise.all(A.map(async c=>{const x=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'}),p=await x.newPage();p.setDefaultTimeout(110000);
    await p.route('**/*',r=>/^http:\/\/zi\.test:8765/.test(r.request().url())?r.continue():r.abort());
    await p.clock.setFixedTime(T);await p.goto('http://zi.test:8765/?miasto='+c);await p.waitForFunction(()=>typeof IDX!=='undefined'&&IDX&&IDX.routes.length&&document.querySelector('#board'));
    out.cities[c]=await p.evaluate(async({N,c})=>{const R=IDX.routes.filter(inCity),L=[];for(let i=0;i<N;i++)L.push(R[Math.floor(R.length*(i+.3)/N)]);const nm=id=>(IDX.stops[id]||[''])[0],res=[];
      const ST=mkNetGrp(c)==='tri'?await dtStreets():null;ACC.user={role:'driver',mk:{}};window.MK_OVR=MK_OVR_GET();
      for(const r of L){const K=await lineRunsToday(r),o={id:r.id,n:r.n,kursy:K.map(d=>[d.di,d.t0,d.t,d.from,d.head].join('|'))};
        const src=BG_SRC[r.op];if(src)try{const Pl=await bgPlan(src,ymd(new Date()));const li0=Pl?Pl.L.indexOf(r.n):-1;o.br=li0<0?[]:Pl.B.filter(b=>b[2].some(t=>t[0]===li0)).map(b=>[String(bgLabel(src,b,Pl)),...b[2].map(t=>[Pl.L[t[0]],t[1],Pl.S[t[2]].replace(/\s+\d{2}$/,''),t[3],Pl.S[t[4]].replace(/\s+\d{2}$/,'')].join('|'))].join('\n')).sort()}catch(e){}
        const d=K[K.length>>1];if(d&&d.ps.length>6){const n=d.ps.length,a=n>>2,bk=Math.min(n-2,a+4),run={r,ps:d.ps,off:d.off,t0:d.t0,head:d.head,p:2*a-1};o.run=K.length>>1;o.a=a;o.bk=bk;
          const wyn=X=>{const q=mkRcRoute(run,{ps:X});return q?{ps:q.ps.map(String),off:q.off.map(v=>+v.toFixed(3)),p:q.p,head:q.head,wroc:mkRemap(q,q._orig).p}:null};
          // trasa administratora: bez dwóch przystanków, z jednym obcym i z nowym krańcem
          const obcy=Object.keys(IDX.stops).find(k=>IDX.stops[k]&&Math.abs(IDX.stops[k][2]-IDX.stops[d.ps[a]][2])<.01&&!d.ps.map(String).includes(k)),TY=v=>typeof d.ps[0]==='number'?+v:v;
          o.adm=[];o.admW=[];if(obcy){const P1=d.ps.filter((_,i)=>i!==a+1&&i!==a+2);P1.splice(a+1,0,TY(obcy));o.adm=[P1.map(String),d.ps.slice(0,bk).concat([TY(obcy)]).map(String)];o.admW=[wyn(P1),wyn(d.ps.slice(0,bk).concat([TY(obcy)]))];}
          const G=await dtGraph(mkNetGrp(c),dtKind(r));if(G){const byN=new Map();for(const id of G.keys()){const X=IDX.stops[id];if(X){if(!byN.has(X[0]))byN.set(X[0],[]);byN.get(X[0]).push(id)}}
            const G2={get:u=>{const X=IDX.stops[u],s=new Set(G.get(u)||[]);if(X)(byN.get(X[0])||[]).forEach(v=>{const Y=IDX.stops[v];if(v!==u&&Y&&distM(X[2],X[3],Y[2],Y[3])<300){s.add(v);(G.get(v)||[]).forEach(w=>s.add(w))}});return s}};
            const reach=()=>{const u0=String(d.ps[a]),seen=new Set([u0]),Q0=[u0],M=[],nn=new Set();while(Q0.length){const u=Q0.shift(),q=nm(u);if(q&&!nn.has(q)&&u!==u0){nn.add(q);M.push(q)}for(const v of G2.get(u))if(!seen.has(v)){seen.add(v);Q0.push(v)}}return M};
            const M=reach();o.osiag=M.length+'|'+M.slice(0,40).join('|');o.end=M[Math.min(M.length-1,7)];o.ul=ST?[ST[String(d.ps[a+1])]||'Grunwaldzka']:['Grunwaldzka'];
            const zl=pt=>{const o2=[];pt.forEach(id=>{if(o2.length&&nm(o2[o2.length-1])===nm(id)){if(o2.length>1)o2[o2.length-1]=id}else o2.push(id)});return o2},onSt=id=>o.ul.some(v=>dtOnSt(id,ST,v)),dl=pt=>{let s=0;for(let i=1;i<pt.length;i++){const A=IDX.stops[pt[i-1]],B=IDX.stops[pt[i]];s+=distM(A[2],A[3],B[2],B[3])}return Math.round(s)};
            let p4=null;Object.entries(IDX.stops).forEach(([id,X])=>{if(X&&X[0]===o.end&&G.has(id)){const q=dtPath(G2,String(d.ps[a]),id,new Set(),o.ul,ST);if(q&&(!p4||q.length<p4.length))p4=q}});
            const av=new Set(d.ps.slice(a+1,bk).map(String).filter(id=>!onSt(id)));const p5=dtPath(G2,String(d.ps[a]),String(d.ps[bk]),av,o.ul,ST)||dtPath(G2,String(d.ps[a]),String(d.ps[bk]),new Set([...av].slice(1,-1)),o.ul,ST);
            o.p4=p4&&zl(p4);o.p5=p5&&zl(p5)}
          MK.run=run;GUIDE.run=run;o.mow=[MK_MSG[2],MK_RC_END(nm(d.ps[bk]))].map(m=>{const cl=mkCityL(),l2=mkL2(),s=[];if(m[MK_L.indexOf(cl)])s.push([m[MK_L.indexOf(cl)],cl]);if(l2!==cl&&m[MK_L.indexOf(l2)])s.push([m[MK_L.indexOf(l2)],l2]);return mkSplitNames(s).map(x=>x.join('#')).join('|')});o.kier=gdNameSaid(d.head||'',gdNameLang())}
        res.push(o)}
      return res},{N,c});console.log(c,out.cities[c].map(o=>o.n+':'+o.kursy.length+(o.br?'/'+o.br.length:'')+(o.p4?'e':'')+(o.p5?'p':'')).join(' '));await x.close()}));
  fs.writeFileSync(OUT,JSON.stringify(out));await b.close()})().catch(e=>{console.error(e);process.exit(1)});

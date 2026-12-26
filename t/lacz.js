// Wspólny odcinek linii (buildCombo: Takty i Łączenie linii) – w każdym mieście każda para tramwajów/metra:
// waga przebiegu = liczba jego kursów (numer w planie to profil, nie przebieg) i kierunki par. HTML=stara wersja do porównania, A=miasta
const {chromium}=require('playwright');const fs=require('fs');(async()=>{const b=await chromium.launch();
const read=async(h,A)=>{const c=await b.newContext({timezoneId:'Europe/Warsaw',serviceWorkers:'block'});const p=await c.newPage();p.setDefaultTimeout(400000);
 if(h)await p.route('**/index.html*',r=>r.fulfill({body:fs.readFileSync(h,'utf8'),contentType:'text/html; charset=utf-8'}));
 await p.goto('http://localhost:8765/index.html?miasto='+A);await p.waitForFunction(()=>{try{return IDX.routes.length>0}catch(e){return false}});await p.waitForTimeout(1200);
 const R=await p.evaluate(async()=>{const T=IDX.routes.filter(r=>r.t==='tram'&&areaOf(r)===(city==='gda'?'tri':city)).slice(0,22);const o={city,n:T.length,P:{}};
  for(let i=0;i<T.length;i++)for(let j=i+1;j<T.length;j++){const C=await buildCombo(T[i].id+'_'+T[j].id);
   o.P[T[i].n+'+'+T[j].n]=C.dirs.map(d=>d.common[0]+' → '+d.common[d.common.length-1]+' ('+d.common.length+')')}
  o.sh=0;return o});R.p=p;R.c=c;return R};
// udział kursów każdej z linii (kierunek z większym), które jadą od „a” do „b” w tej kolejności
const share=(R,k,dir)=>R.p.evaluate(async([k,dir])=>{const [a,z]=dir.replace(/ \(\d+\)$/,'').split(' → ');const out=[];
 for(const n of k.split('+')){const r=IDX.routes.find(r=>r.n===n&&r.t==='tram'&&areaOf(r)===(city==='gda'?'tri':city));const L=await loadRoute(r.id);let m=0;
  L.dirs.forEach(d=>{let t=0,h=0;const ok=d.pats.map(q=>{const N=q.map(i=>sName(d.stops[i][0]));const i=N.indexOf(a);return i>=0&&N.lastIndexOf(z)>i});
   (d.plans||[]).forEach(P=>(P||[]).forEach(x=>{t++;if(ok[d.prof[x[1]][0]])h++}));if(t)m=Math.max(m,h/t)});out.push(Math.round(m*100))}return out},[k,dir]);
await Promise.all((process.env.A||'gda,byd,poz,krk,waw').split(',').map(async A=>{const [N,O]=await Promise.all([read(null,A),process.env.HTML?read(process.env.HTML,A):null]);const out=[];
 const cnt=(R,k)=>Object.values(R.P).filter(d=>d.length===k).length;
 out.push([A,N.city,'linie',N.n,'nowa 0/1/2:',cnt(N,0),cnt(N,1),cnt(N,2),O?'stara: '+[0,1,2].map(k=>cnt(O,k)).join(' '):''].join(' '));
 for(const k in N.P){const n=N.P[k],o=O?O.P[k]:[];if(o.length>n.length||n.length===1){const sh=[];for(const d of o)sh.push(d+' '+(await share(N,k,d)).join('/')+' %');out.push('   '+k+'  nowa: '+(n.join(' | ')||'-')+'  stara: '+sh.join(' | '))}}
 console.log(out.join('\n'))}));
await b.close()})()

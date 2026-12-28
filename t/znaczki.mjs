// Znaczki kierunku (<<<<<) na gotowych schematach mapy: tylko na odcinkach, którymi linia jeździ w jedną stronę, i na wszystkich dłuższych takich odcinkach.
// node t/znaczki.mjs [miasto,…] [KATALOG]   V=1 – lista miejsc. Sprawdzane niezależnie od funkcji, które je liczą (schOne): z rysunku i z tras w data/map*.json.
// złe – znaczek tam, gdzie druga trasa tej samej linii leży na tej samej kresce w przeciwną stronę albo (gdy powrót nie jest narysowany) linia jedzie między tymi przystankami także z powrotem;
// brak – ponad 90 jednostek kreski jeżdżonej w jedną stronę bez znaczka; na – znaczek na przystanku albo numerze; gęsto – grupy bliżej niż 30 jednostek na jednej linii. „niezaliczone: 0”
import fs from 'node:fs';import {fileURLToPath} from 'node:url';import {punkty} from './scalanie.mjs';
const H=fileURLToPath(new URL('..',import.meta.url)),js=f=>JSON.parse(fs.readFileSync(f,'utf8')),V=+process.env.V||0,I=js(H+'data/index.json'),M={},KAT=process.argv[3]||H+'data/schemat',W=(process.argv[2]||'').split(',').filter(Boolean);
fs.readdirSync(H+'data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js(H+'data/'+f).routes));const nr=new Map(I.routes.map(r=>[r.id,r.n])),nz=x=>I.stops[x]&&I.stops[x][0],hy=Math.hypot;
const doB=(p,b)=>{const dx=b[2]-b[0],dy=b[3]-b[1],q=dx*dx+dy*dy,t=q?Math.max(0,Math.min(1,((p[0]-b[0])*dx+(p[1]-b[1])*dy)/q)):0;return hy(p[0]-b[0]-dx*t,p[1]-b[1]-dy*t)};
let zl=0,SG=0;for(const f of fs.readdirSync(KAT).filter(f=>/^[a-z]+_[a-z]+(-o)?\.json$/.test(f)&&(!W.length||W.some(w=>f.startsWith(w)))).sort()){const o=js(KAT+'/'+f);if(!o.J){zl++;console.log('ŹLE',f,'bez znaczków');continue}
 const L=o.L.map(([id,w,d])=>{const P=punkty(d),S=[0];for(let i=1;i<P.length;i++)S.push(S[i-1]+hy(P[i][0]-P[i-1][0],P[i][1]-P[i-1][1]));return{id,w,P,S}}),by=new Map();L.forEach((l,i)=>{if(l.P.length)(by.get(l.id)||by.set(l.id,[]).get(l.id)).push(i)});
 const kier=(P,i)=>{const a=P[Math.max(0,i-1)],b=P[Math.min(P.length-1,i+1)],l=hy(b[0]-a[0],b[1]-a[1])||1;return[(b[0]-a[0])/l,(b[1]-a[1])/l]},NB=o.N.flat();let g=0;const Z=[],B=[],NA=[],GE=[],GR=new Map();
 const naSt=(li,i)=>{const l=L[li];let a=null,b=null;const S=o.S.filter(s=>s.l.includes(li));const t=e=>{const p=l.P[e];return S.find(s=>s.b.some(q=>doB(p,q)<s.r+1))};for(let e=i;e>=0&&!a;e--)a=t(e);for(let e=i;e<l.P.length&&!b;e++)b=t(e);return[a&&a.n,b&&b.n]};
 /* którakolwiek trasa linii (także rzadsza, nienarysowana) jedzie między tymi przystankami w drugą stronę */const wst=(li,i)=>{const [a,b]=naSt(li,i);return !!a&&!!b&&M[L[li].id].vr.some(v=>v.s.some((x,k)=>k&&nz(v.s[k-1])===b&&nz(x)===a))};
 for(const [li,...A] of o.J){const l=L[li],para=by.get(l.id).length>1;for(const x of A){g++;const s=[].concat(x)[0];let i=l.S.findIndex(v=>v>=s);if(i<0)i=l.P.length-1;const p=l.P[i],u=kier(l.P,i);(GR.get(li)||GR.set(li,[]).get(li)).push(p);
   if(o.S.some(q=>Math.abs(q.b[0][0]-p[0])<250&&q.b.some(b=>doB(p,b)<q.r+3))||NB.some(b=>Math.abs(b[2]-p[0])<b[1]/2&&Math.abs(b[3]-p[1])<11))NA.push(nr.get(l.id)+' '+p.map(Math.round));
   if(para){for(const lj of by.get(l.id))if(lj!==li){const q=L[lj].P;for(let j=0;j<q.length;j++)if(hy(q[j][0]-p[0],q[j][1]-p[1])<3){const v=kier(q,j);if(v[0]*u[0]+v[1]*u[1]<-.8){Z.push(nr.get(l.id)+' '+p.map(Math.round));break}}}}
   else{const [a,b]=naSt(li,i);if(a&&b&&wst(li,i))Z.push(nr.get(l.id)+' '+a+' – '+b)}}}
 for(const [li,A] of GR)for(let i=1;i<A.length;i++)if(hy(A[i][0]-A[i-1][0],A[i][1]-A[i-1][1])<30)GE.push(nr.get(L[li].id)+' '+A[i].map(Math.round));
 /* braki: tylko linie z obiema trasami narysowanymi */
 for(const [id,Q] of by)if(Q.length>1){const G=Q.flatMap(li=>GR.get(li)||[]);for(const li of Q){const l=L[li];let od=0,ile=0,pop=null;for(let i=0;i<l.P.length;i++){const p=l.P[i],u=kier(l.P,i);const jest=Q.some(lj=>lj!==li&&L[lj].P.some((q,j)=>hy(q[0]-p[0],q[1]-p[1])<4&&(v=>v[0]*u[0]+v[1]*u[1]<-.6)(kier(L[lj].P,j))))||l.P.some((q,j)=>Math.abs(l.S[j]-l.S[i])>20&&hy(q[0]-p[0],q[1]-p[1])<4)||G.some(q=>hy(q[0]-p[0],q[1]-p[1])<48)||o.S.some(q=>q.b.some(b=>doB(p,b)<q.r+3))||NB.some(b=>Math.abs(b[2]-p[0])<b[1]/2+4&&Math.abs(b[3]-p[1])<15);
    if(jest||i===l.P.length-1){if(ile>90&&!wst(li,od))B.push(nr.get(id)+' '+l.P[od].map(Math.round)+' ('+Math.round(ile)+')');ile=0;pop=null}else{if(!pop)od=i;else ile+=l.S[i]-l.S[i-1];pop=p}}}}
 SG+=g;const ok=!Z.length&&!NA.length&&GE.length<=g*.005&&B.length<=Math.max(2,g*.03);if(!ok)zl++;if(!ok||V)console.log(ok?'OK ':'ŹLE',f.slice(0,-5).padEnd(15),'grup',g,'złe',Z.length,'brak',B.length,'na',NA.length,'gęsto',GE.length);
 if(V)[['złe',Z],['brak',B],['na',NA],['gęsto',GE]].forEach(([n,a])=>a.slice(0,8).forEach(x=>console.log('    ',n,x)))}
console.log('grup razem',SG,'niezaliczone:',zl);

// Dwie wersje schCore (rdzenia schematów) dają ten sam wynik? Po zmianie, która ma dotyczyć tylko jednego stylu – dla pozostałych stylów i dla schematów ZbiorkomInfo (schematy.mjs).
// Zegar jest sztuczny, więc próby z limitem czasu działają w obu wersjach tak samo (dlatego trwa to dłużej niż zwykłe liczenie: 1–5 min na sieć; osobne sieci można puścić obok siebie).
// node t/nm/zgodne.js stara.html nowa.html km_dzienne,gda_szyny[,…]      – zestawy ze schematy.mjs (miasto_zestaw, „-o” – każda linia osobno)
// node t/nm/zgodne.js stara.html nowa.html wejscie.json …                – zapisane wejście schCore
const fs=require('fs'),path=require('path'),cr=require('crypto');const [A,B,...F]=process.argv.slice(2),R=path.join(__dirname,'../..');
const rdz=f=>{const s=fs.readFileSync(f,'utf8'),a=s.indexOf('function schCore(D,prog){'),b=s.indexOf('\nconst SCHC=new Map();');let k=s.slice(a,b);return new Function(k.slice(0,k.lastIndexOf('}')+1)+';return schCore')()};
(async()=>{const we=[],js=f=>JSON.parse(fs.readFileSync(f,'utf8'));let zle=0;
 for(const x of F){if(/\.json$/.test(x)){we.push([path.basename(x),fs.readFileSync(x,'utf8')]);continue}
  const {wejscie}=await import(path.join(R,'schematy.mjs')),I=js(R+'/data/index.json'),M={},CW=js(R+'/reczne/schemat_litery.json');fs.readdirSync(R+'/data').filter(f=>/^map(_\w+)?\.json$/.test(f)).forEach(f=>Object.assign(M,js(R+'/data/'+f).routes));
  for(const k of x.split(',')){const [c,z]=k.replace(/-o$/,'').split('_'),w=wejscie(I,M,CW,c,z,k.endsWith('-o'));if(!w){console.log(k,'brak');zle++;continue}we.push([k,JSON.stringify(w.D)])}}
 for(const [n,D] of we){const h=[A,B].map(f=>{let t=0;const o=performance.now,d=Date.now;performance.now=Date.now=()=>(t+=.02);try{return cr.createHash('sha1').update(JSON.stringify(rdz(f)(JSON.parse(D),()=>{}))).digest('hex').slice(0,10)}finally{performance.now=o;Date.now=d}});
  const ok=h[0]===h[1];if(!ok)zle++;console.log(n,ok?'identyczne':'RÓŻNE',h.join(' '))}
 console.log('niezaliczone:',zle)})()

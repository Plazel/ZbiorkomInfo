// Słowniki wymowy ze strony dla aplikacji (android/core/src/main/resources/mowa.json) i – z argumentem „wzorzec” – zapowiedzi strony dla wszystkich nazw
// przystanków, do porównania programem PorownajMowe. Uruchamiać po każdej zmianie GD_TRN, TOWNS, GD_TRI albo GD_TOWNS_X w index.html.
//   node t/android/mowa.mjs                      – zapisuje mowa.json
//   node t/android/mowa.mjs wzorzec plik.json [gda,km,…]
import fs from 'node:fs';import vm from 'node:vm';
const H=fs.readFileSync('index.html','utf8');
const wytnij=(n,k)=>{const a=H.indexOf('const '+n+'='),b=H.indexOf(k,a);if(a<0||b<0)throw new Error(n);return H.slice(a,b+k.length)};
const C=['TOWNS','GD_TRI','GD_TOWNS_X'].map(n=>wytnij(n,'];')).join('\n')+'\n'+wytnij('GD_TRN','};')+'\n;({towns:TOWNS,tri:GD_TRI,townsX:GD_TOWNS_X,trn:GD_TRN})';
const D=vm.runInNewContext(C);
if(process.argv[2]!=='wzorzec'){fs.writeFileSync('android/core/src/main/resources/mowa.json',JSON.stringify(D));console.log('mowa.json: miejscowości',D.towns.length,'tłumaczenia',Object.keys(D.trn).length)}
else{
  // funkcje zapowiedzi wycięte ze strony i uruchomione bez przeglądarki
  const od=(a,b)=>{const i=H.indexOf(a),j=H.indexOf(b,i);if(i<0||j<0)throw new Error(a);return H.slice(i,j)};
  const kod=`let city='gda',LANG='pl',IDX=null;const window={},MK_OVR=null;const store={get:(k,d)=>k==='ztm.gdExtra'?EXTRA:d};let EXTRA=true;const GUIDE={run:null};\n`+
    wytnij('TOWNS','];')+'\n'+od('const TOWN_RE=','const townName=')+od('const GD_TXT=','// the language of a town')+od('const GD_ZONE_TXT=','let GD_ZONES')+od('const GD_CITY_LANG=','const GD_LOC=')+
    'const gdLang=()=>L_;const gdNameLang=()=>GD_CITY_LANG[city]||"pl";let L_="pl";\n'+od('/*TRN*/','const gdPiperOk')+od('const GD_STOPW=','const GD_GONG=')+'const gdGongId=()=>GONG;let GONG="poz";\n'+
    `;({ustaw:(c,ix,l,g,en)=>{city=c;IDX=ix;L_=l;GONG=g;MK_OVR_.en=en;window.MK_OVR=en?MK_OVR_:null;PRG_METRO=null;delete gdTownsKM.c},segs:(k,n,o,q,z,r)=>{GUIDE.run=r;return gdSegs(k,n,o,q,z)}})`;
  const W=vm.runInNewContext(kod.replace('MK_OVR=null;','MK_OVR_={en:false};').replace(/window\.MK_OVR&&MK_OVR\.en/g,'window.MK_OVR&&window.MK_OVR.en'));
  const out={};
  for(const c of (process.argv[4]||'gda,gdy,km,ns,ldz,waw,krk,prg,bts,ber,fl,brn').split(',')){
    const g=['gda','sop','gdy'].includes(c)?'tri':c,ix=JSON.parse(fs.readFileSync('data/ix/'+g+'.json'));out[c]=[];
    const N=[...new Set(Object.values(ix.stops).map(x=>x[0]))];
    for(const [l,gong,en] of [['pl','poz',false],['en','word',false],['de','poz',true],['cs','word',false],['sk','poz',false],['nl','word',true]]){W.ustaw(c,ix,l,gong,en);
      const w=[];N.forEach((n,i)=>{const r=i%4===3?{r:{t:'rail',n:'S1'}}:{r:{t:'tram',n:'A'}};w.push(W.segs(i%2?'at':'next',n,i%5===0,i%3===0,i%7===0,r).map(x=>x[1]+':'+x[0]).join('|'))});out[c].push([l,gong,en,w])}
    out[c].unshift(N)}
  fs.writeFileSync(process.argv[3],JSON.stringify(out));console.log(Object.entries(out).map(([c,x])=>c+' '+x[0].length).join(', '))}

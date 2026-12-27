// Serwer kont (proxy/worker.js) na atrapie KV: usuwanie administratora z kontami zwalnia loginy, a eksport wczytany z powrotem przywraca logowanie hasłem i kodem.
// node t/worker.mjs [ścieżka do innej wersji worker.js]
import {readFileSync,writeFileSync,mkdtempSync} from 'fs';import {tmpdir} from 'os';import {join} from 'path';import {pathToFileURL} from 'url';
const src=process.argv[2]||new URL('../proxy/worker.js',import.meta.url).pathname,f=join(mkdtempSync(join(tmpdir(),'wk-')),'worker.mjs');writeFileSync(f,readFileSync(src));
const W=(await import(pathToFileURL(f).href)).default;
const M=new Map(),KV={async get(k,t){const v=M.has(k)?M.get(k).v:null;return v!=null&&t==='json'?JSON.parse(v):v},async put(k,v,o){M.set(k,{v:String(v),m:(o||{}).metadata})},async delete(k){M.delete(k)},
  async list({prefix}){return {keys:[...M].filter(([k])=>k.startsWith(prefix)).map(([name,x])=>({name,metadata:x.m})),list_complete:true}}};
const env={KONTA:KV,ADMIN_TOKEN:'glowny-kod-testowy-1'};let bad=0;
const ok=(n,c,x)=>{console.log((c?'ok   ':'BŁĄD ')+n+(c||x===undefined?'':' – '+JSON.stringify(x)));if(!c)bad++};
const q=async(m,p,b,tok)=>{const r=await W.fetch(new Request('https://x.test'+p,{method:m,headers:{...(tok?{Authorization:'Bearer '+tok}:{}),...(b?{'Content-Type':'application/json'}:{})},body:b?JSON.stringify(b):undefined}),env,{waitUntil(){}});return {s:r.status,j:await r.json().catch(()=>null)}};
const A=env.ADMIN_TOKEN,login=(l,p)=>q('POST','/konto/login',{login:l,password:p});
const [adm]=(await q('POST','/admin/konta/zbiorczo',{accounts:[{name:'szefa',role:'admin'}]},A)).j;
let s=(await login('szefa',adm.password)).j.session;ok('logowanie administratora',!!s);
ok('własne hasło',(await q('POST','/konto/haslo',{new:'haslo-szefa-1'},s)).j.ok);
const [u1,u2]=(await q('POST','/admin/konta/zbiorczo',{accounts:[{name:'nowaka'},{name:'lisb'}]},s)).j;
let s1=(await login('nowaka',u1.password)).j.session;await q('POST','/konto/haslo',{new:'haslo-nowaka-1'},s1);await q('PUT','/konto/dane',{a:1},s1);
const kod=(await q('POST','/admin/konta',{name:'kodowy'},s)).j.token;ok('konto z kodem',!!kod);
const X=(await q('GET','/admin/konta/'+adm.id+'/eksport',null,A)).j;ok('eksport: 4 konta',X&&X.accounts.length===4,X&&X.accounts.length);
ok('bez zgody nie usuwa',(await q('DELETE','/admin/konta/'+adm.id,null,A)).s===409);
ok('usunięcie z kontami',(await q('DELETE','/admin/konta/'+adm.id+'?wszystko=1',null,A)).j.ok);
const left=[...M.keys()].filter(k=>!/^(cnt:|msg:|cfg:|lf:)/.test(k));ok('nic nie zostaje po usuniętych kontach',!left.length,left);
const [n1]=(await q('POST','/admin/konta/zbiorczo',{accounts:[{name:'lisb'}]},A)).j;ok('login usuniętego konta znów wolny',n1.login==='lisb',n1.login);
const I=(await q('POST','/admin/import',X,A)).j;ok('wczytanie eksportu',I.imported===4,I);
ok('hasło po wczytaniu działa',!!(await login('nowaka','haslo-nowaka-1')).j.session);
ok('kod po wczytaniu działa',!!(await q('POST','/konto/login',null,kod)).j.session);
ok('login zajęty w międzyczasie – dalej tego, kto go ma',M.get('l:lisb').v===n1.id);
await q('DELETE','/admin/konta/'+u2.id,null,(await login('szefa','haslo-szefa-1')).j.session);ok('usunięcie wczytanego konta nie zabiera loginu innemu',(M.get('l:lisb')||{}).v===n1.id);
ok('dane po wczytaniu',(await q('GET','/konto/dane',null,(await login('nowaka','haslo-nowaka-1')).j.session)).j.a===1);
console.log(bad?'niezaliczone: '+bad:'wszystko dobrze');process.exit(bad?1:0);

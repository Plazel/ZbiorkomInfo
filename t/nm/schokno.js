// Okno „Schemat interaktywny” od środka: postęp, style, przełączniki, zaznaczanie linii, pobieranie, ciemny motyw, szybkie przełączanie stylów.
// P=projekt.json OUT=katalog [VP=390x844] node t/nm/schokno.js  („błędy” mają być puste)
const {chromium}=require('playwright');const fs=require('fs');const W=require('./wsp.js');
(async()=>{const O=process.env.OUT;fs.mkdirSync(O,{recursive:true});const b=await chromium.launch(),{c,p,E}=await W.nmPage(b,{wait:600,ctx:{acceptDownloads:true}}),T=process.env.TAG||'';
 const bad=[],ok=(v,t)=>{console.log(v?'ok ':'ŹLE',t);if(!v)bad.push(t)};
 await p.evaluate(()=>{window.__pr=[];const o=nmBusy;nmBusy=function(...a){const z=o(...a),s=z.set;z.set=f=>{window.__pr.push(Math.round(f));return s.call(z,f)};return z}});
 const fr=async()=>{for(let i=0;i<600;i++){const f=p.frames().find(f=>f.parentFrame());if(f&&!(await p.evaluate(()=>!!document.querySelector('.nmBusy,.nmbusy'))))try{if(await f.evaluate(()=>!!document.querySelector('#sv .ln')))return f}catch(e){}await p.waitForTimeout(100)}throw new Error('brak schematu')};
 const inf=f=>f.evaluate(()=>({ln:document.querySelectorAll('#sv .ln').length,sp:document.querySelectorAll('#sv .sp').length,lb:document.querySelectorAll('#sv .lb').length,vb:document.querySelector('#sv').getAttribute('viewBox'),head:(document.querySelector('header,.hd,h1')||document.body).textContent.slice(0,120),nan:/NaN|undefined|Infinity/.test(document.querySelector('#sv').outerHTML)}));
 p.evaluate(()=>{openSchema()});await p.waitForTimeout(250);await p.screenshot({path:O+'/'+T+'postep.png'});let f=await fr(),i=await inf(f);console.log(JSON.stringify(i));ok(i.ln>0&&!i.nan,'schemat się otwiera');
 const pr=await p.evaluate(()=>window.__pr);ok(pr.every((v,k)=>!k||v>=pr[k-1]),'postęp tylko rośnie: '+pr.filter((v,k)=>!k||v!==pr[k-1]).join(' '));
 await p.waitForTimeout(400);await p.screenshot({path:O+'/'+T+'start.png'});
 // dwa style; dawniej zapisany „Aktualny” (puste albo 'cur') = klasyczny
 {const q=await p.evaluate(()=>[...document.querySelectorAll('.schSt [data-s]')].map(b=>b.textContent+(b.classList.contains('on')?'*':'')).join());ok(q==='Klasyczny*,Mapa','style w oknie: '+q)}
 // zaznaczenie linii z listy i na rysunku
 const cl=()=>f.evaluate(()=>{const s=[...document.querySelectorAll('#sv .ln')],id=document.querySelector('.lg.on')?.dataset.l;return{on:document.querySelectorAll('.lg.on').length,top:document.querySelectorAll('#ltop .ln').length,grey:s.filter(g=>g.dataset.l!==id).slice(0,5).map(g=>{const e=g.querySelector('.lc');return e&&getComputedStyle(e).stroke}),sel:id&&getComputedStyle(document.querySelector('#ltop .ln .lc')).stroke}});
 await f.evaluate(()=>document.querySelector('.lg').click());let s=await cl();ok(s.on===1&&s.top>=1&&(i.ln<2||s.grey.every(g=>g===s.grey[0]&&g!==s.sel)),'zaznaczenie linii z listy '+JSON.stringify(s));await p.waitForTimeout(200);await p.screenshot({path:O+'/'+T+'zazn.png'});
 await f.evaluate(()=>{document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}))});ok((await cl()).on===0,'Esc zdejmuje zaznaczenie');
 // pobieranie
 for(const k of['svg','html']){const d=p.waitForEvent('download',{timeout:20000});await f.evaluate(k=>{document.querySelector('#bdl').click();document.querySelector('[data-dl='+k+']').click()},k);const x=await(await d).path(),t=fs.readFileSync(x,'utf8');ok(t.length>5000&&!/NaN|var\(--(?!.*<style)/.test(k==='svg'?t:''),'pobranie '+k+' '+t.length+' B');fs.writeFileSync(O+'/'+T+'pobrany.'+k,t)}
 // okno podglądu prawie na cały ekran; przy zmianie stylu to samo okienko postępu co przy pierwszym rysowaniu – NAD oknem schematu, na środku, bez migania
 {const w=await p.evaluate(()=>{const r=document.querySelector('.schBox').getBoundingClientRect();return [r.width/innerWidth,r.height/innerHeight,document.documentElement.scrollWidth-innerWidth]});ok(w[0]>.93&&w[1]>.9&&w[2]<=0,'szerokość okna '+w.map(x=>x.toFixed(2)).join(' '))}
 const okn=()=>p.evaluate(()=>{const B=[...document.querySelectorAll('.nmBusy')];if(!B.length)return null;const e=B[0],q=e.firstElementChild||e,r=q.getBoundingClientRect(),t=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);return{ile:B.length,wierzch:!!t&&e.contains(t),tekst:e.textContent.trim().slice(0,60),srodek:Math.abs(r.left+r.width/2-innerWidth/2)<3}});
 {const v=[...await p.$$eval('.schSt [data-s]',b=>b.map(x=>x.dataset.s))],bl=[];for(const a of v)for(const z of v){if(a===z)continue;for(const s of[a,z]){if(await p.evaluate(s=>document.querySelector('.schSt [data-s='+s+']').classList.contains('on'),s)){if(s===z)bl.push(a+'→'+z+' już wybrany');continue}
   await p.evaluate(()=>SCHC.clear());await p.click('.schSt [data-s='+s+']');await p.waitForTimeout(120);const q=await okn();if(!q||q.ile!==1||!q.wierzch||!q.srodek)bl.push(s+' '+JSON.stringify(q));if(s===z&&a==='map'&&z==='classic')await p.screenshot({path:O+'/'+T+'postep_klasyczny.png'});f=await fr()}}
  ok(!bl.length,'okienko postępu przy każdym przejściu między stylami '+JSON.stringify(bl.slice(0,4)));if(await p.evaluate(()=>!document.querySelector('.schSt [data-s=classic]').classList.contains('on'))){await p.click('.schSt [data-s=classic]');await p.waitForTimeout(150);f=await fr()}}
 // style i przełączniki
 for(const st of['map','classic']){const v0=await inf(f);await p.click('.schSt [data-s='+st+']');await p.waitForTimeout(150);for(let k=0;k<300;k++){f=await fr();const v=await inf(f).catch(()=>v0);if(v.vb!==v0.vb)break;await p.waitForTimeout(100)}const v=await inf(f);ok(v.ln>0&&!v.nan&&v.vb!==v0.vb,'styl '+st+' '+JSON.stringify(v));await p.waitForTimeout(500);await p.screenshot({path:O+'/'+T+'styl_'+st+'.png'})}
 for(const k of['mc','det','note']){await p.click('[data-o='+k+']');await p.waitForTimeout(1500);f=await fr();const v=await inf(f);ok(v.ln>0&&!v.nan,'przełącznik '+k+' linie '+v.ln);if(k==='mc')await p.screenshot({path:O+'/'+T+'mc.png'})}
 await p.click('[data-o=mc]');await p.waitForTimeout(1200);f=await fr();
 // szybkie przełączanie: ma zostać ostatni styl
 await p.evaluate(()=>{const q=s=>document.querySelector('.schSt [data-s='+s+']').click();q('map');q('classic');q('map');q('classic')});await p.waitForTimeout(6000);f=await fr();
 const last=await p.evaluate(async()=>{const h=await buildSchema();return h.match(/viewBox="([^"]+)"/)[1]}),now=await p.evaluate(()=>document.querySelector('iframe').srcdoc.match(/viewBox="([^"]+)"/)[1]);ok(last===now,'po szybkim przełączaniu ostatni styl');
 // „Generuj ponownie”
 await f.evaluate(()=>document.querySelector('#bregen').click());await p.waitForTimeout(1500);f=await fr();ok((await inf(f)).ln>0,'ponowne generowanie');
 // ciemny motyw
 const dk=await p.evaluate(async()=>{document.body.classList.add('dark');const h=await buildSchema();document.body.classList.remove('dark');return h});fs.writeFileSync(O+'/'+T+'ciemny.html',dk);const q=await c.newPage();await q.setContent(dk);await q.waitForTimeout(500);await q.screenshot({path:O+'/'+T+'ciemny.png'});
 console.log('błędy strony',E.filter(e=>!/sandboxed/.test(e)),   /* (skrypty testu wstrzykiwane do ramki schematu) */
  'ŹLE:',bad);await b.close()})()

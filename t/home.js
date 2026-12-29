// Sekcja Home (dawniej Hub): nazwa, adres (#home, dawny #hub), brak widżetów niezwiązanych z transportem, zachowane dane konta.
// NODE_PATH=$(npm root -g) node t/home.js   (serwer :8765; konto udawane) – „niezaliczone: 0”, zrzuty w /tmp/t/home_*.png
const {chromium}=require('playwright');const {ctxOf}=require('./audyt/audyt.js');
const NT=/Kalendarz|Zegar|Pogoda|Notatki|Przypomnienia|°C/;let zle=0;const ok=(n,v,x='')=>{if(!v)zle++;console.log(v?'  ok ':'ŹLE  ',n,x)};
const dane=st=>({t:1,st:{},hub:{gda:{stops:[{n:'Brama Wyżynna',poles:[],id:'aa1'},{n:'Opera Bałtycka',poles:[],id:'aa2'}],mini:[]}},hubUI:{style:st,bg:'none',widgets:['clock','weather','cal','notes','rem','alerts','fav'].map(t=>({t})),notes:[{k:'p',h:'moja notatka'}],rem:[{d:'2030-01-01',h:'12:00',t:'przypomnienie'}],
  h2:{order:['weather','near','stops','alerts','fav','rem','notes','cal','aclock'],off:[]}}});
(async()=>{const b=await chromium.launch();
 for(const st of ['a','b','c'])for(const vp of ['1440x900','390x844','1000x640'])await (async()=>{const ctx=await ctxOf(b,vp,'light','pl',true);let D=dane(st),zap=0;
  await ctx.route(/workers\.dev\/konto\/dane/,r=>{const H={'access-control-allow-origin':'*','access-control-allow-headers':'*','access-control-allow-methods':'*'};if(r.request().method()==='PUT'){zap++;D=JSON.parse(r.request().postData())}return r.fulfill({status:200,contentType:'application/json',headers:H,body:JSON.stringify(D)})});
  await ctx.route(/open-meteo/,r=>{ok('bez pytania o pogodę',false,st+vp);r.abort()});
  const p=await ctx.newPage(),E=[];p.on('pageerror',e=>E.push(e.message));
  await p.goto('http://localhost:8765/?miasto=gda#hub');await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'));await p.waitForTimeout(3000);
  const q=async()=>p.evaluate(()=>({h:location.hash,v:TD.view,t:document.getElementById('tdHub').innerText,w:document.documentElement.scrollWidth-innerWidth,b:document.querySelector('nav.rail [data-nav="hub"] span').textContent,ti:document.title,all:document.body.innerText,n:JSON.stringify([ACC.data.hubUI.notes,ACC.data.hubUI.rem,ACC.data.hubUI.widgets.map(x=>x.t)])}));
  const s=await q(),id=st+' '+vp;ok(id+' adres i widok',s.h==='#home'&&s.v==='hub',s.h+' '+s.v);ok(id+' nazwa',s.b==='Home'&&!/\bHub/.test(s.all+s.ti),(s.all+s.ti).match(/.{20}\bHub.{20}/)||'');
  ok(id+' bez widżetów spoza transportu',!NT.test(s.t),(s.t.match(NT)||[''])[0]);ok(id+' treść',/Brama Wyżynna|Moje przystanki/i.test(s.t),s.t.slice(0,200).replace(/\n/g,' / '));ok(id+' bez przewijania w bok',s.w<=0,s.w);
  await p.screenshot({path:`/tmp/t/home_${st}_${vp}.png`});
  if(!vp.startsWith('390')){await p.click('#hubEdB');await p.waitForTimeout(500);await p.click('#h2AddW, #hubAddW');await p.waitForTimeout(250);const m=await p.evaluate(()=>[...document.querySelectorAll('.hubPop [data-wadd]')].map(x=>x.textContent).join(', '));ok(id+' „Dodaj widżet”',m&&!NT.test(m),m);
   await p.screenshot({path:`/tmp/t/home_${st}_${vp}_e.png`});await p.keyboard.press('Escape');await p.evaluate(()=>{document.querySelectorAll('.hubPop').forEach(x=>x.remove());accSave()});await p.waitForTimeout(1500);await p.click('#hubEdB')}
  const k=await q();ok(id+' notatki, przypomnienia i układ zostają w danych konta',/moja notatka/.test(k.n)&&/przypomnienie/.test(k.n)&&/cal/.test(k.n)&&(!zap||/moja notatka/.test(JSON.stringify(D))&&/"cal"/.test(JSON.stringify(D))),'zapisów '+zap);
  ok(id+' bez błędów',!E.length,E.join(' | '));await ctx.close()})();
 {const ctx=await ctxOf(b,'1440x900','light','de',false);const p=await ctx.newPage();await p.goto('http://localhost:8765/?miasto=gda#home');await p.waitForTimeout(3500);const t=await p.evaluate(()=>[document.body.innerText,[...document.querySelectorAll('[title],[data-tip-t]')].map(x=>x.title+' '+(x.dataset.tipT||'')).join('|')].join(' '));ok('de, bez konta: bez „Hub”',!/\bHub/.test(t),(t.match(/.{20}\bHub.{20}/)||[''])[0]);await ctx.close()}
 console.log('niezaliczone:',zle);await b.close()})();

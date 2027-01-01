// Przegląd całej strony: każdy widok × komputer/telefon × jasny/ciemny; błędy konsoli, przewijanie w bok, ucięte teksty,
// elementy poza ekranem, nakładanie, kontrast, zaokrąglenia, przyciski bez nazwy, „undefined/NaN”, polskie teksty w innym języku.
// NODE_PATH=$(npm root -g) node t/audyt/audyt.js [V=filtr] [VP=1440x900,390x844] [TH=light,dark] [LANG_=en] [ADM=1] [OUT=/tmp/t/a]
const {chromium}=require('playwright');const fs=require('fs');const TILE=fs.readFileSync(__dirname+'/tile.png');
const OUT=process.env.OUT||'/tmp/t/a';fs.mkdirSync(OUT,{recursive:true});
const ACCS=[{id:'1',name:'jkowalski',fn:'Jan',ln:'Kowalski',role:'admin',la:Date.now()-3e5,no:1},{id:'2',name:'anowak',fn:'Anna',ln:'Nowak',role:'driver',la:Date.now()-9e7,no:2},{id:'3',name:'pwisniewska-dlugoszewska',fn:'Pelagia Bernadetta',ln:'Wiśniewska-Długoszewska',role:'user',no:3}];
const V=[['home','?miasto=gda'],['mapa','?miasto=gda#mapa'],['odj','?miasto=gda#odjazdy'],['pol','?miasto=gda#polaczenia'],['linia','?miasto=gda#t2-0-0'],['linia127','?miasto=gda#t127-0-0'],['brygady','?miasto=gda#l6-b'],
 ['przyst','?miasto=gda#sBrama%20Wy%C5%BCynna'],['msip','?miasto=gda#msip'],['dboard','?miasto=gda#dboard'],['takty','?miasto=gda#takty'],['hub','?miasto=gda#hub'],['akt','?miasto=gda#aktualnosci'],
 ['gdy','?miasto=gdy'],['km','?miasto=km'],['ns','?miasto=ns'],['waw','?miasto=waw'],['krk','?miasto=krk#mapa'],['prg','?miasto=prg#odjazdy'],['ber','?miasto=ber'],['osl','?miasto=osl'],['bts','?miasto=bts'],
 ...(process.env.ADM?[['konta','?miasto=gda#konta'],['mkadm','?miasto=gda#zarzadzanie'],...(process.env.MK?[['mk','?miasto=gda#mkomputer']]:[]),['wiad','?miasto=gda#wiadomosci'],['nm','?miasto=gda#networkmaker']]:[])];
const CHECK=()=>{const R=[];const W=innerWidth,H=innerHeight;const sel=e=>{let s=e.tagName.toLowerCase()+(e.id?'#'+e.id:'')+(e.classList.length?'.'+[...e.classList].slice(0,3).join('.'):'');const p=e.parentElement;if(p&&!e.id)s=(p.id?'#'+p.id:'.'+[...p.classList].slice(0,2).join('.'))+'>'+s;return s};
 const vis=e=>{if(!e.getClientRects().length)return false;if(e.closest('[inert]'))return false;const c=getComputedStyle(e);if(c.visibility!=='visible'||+c.opacity===0)return false;for(let q=e;q;q=q.parentElement)if(+getComputedStyle(q).opacity<.05)return false;return true};
 const add=(k,e,x)=>R.push([k,typeof e==='string'?e:sel(e),x||'']);
 if(document.documentElement.scrollWidth>W+1)add('hscroll','document',document.documentElement.scrollWidth+'>'+W);
 const parse=c=>{const m=c.match(/[\d.]+/g);if(!m)return[0,0,0,0];const n=m.map(Number);if(/^color\(srgb/.test(c))return[n[0]*255,n[1]*255,n[2]*255,n[3]??1];return[n[0],n[1],n[2],n[3]??1]};
 const lum=c=>{const f=c.slice(0,3).map(v=>{v/=255;return v<=.03928?v/12.92:((v+.055)/1.055)**2.4});return .2126*f[0]+.7152*f[1]+.0722*f[2]};
 const bgOf=e=>{let st=[];for(let q=e;q;q=q.parentElement){const s=getComputedStyle(q);if(s.backgroundImage!=='none')return null;const c=parse(s.backgroundColor);if(c[3]>0)st.push(c);if(c[3]>=1)break}let b=[255,255,255];for(const c of st.reverse())b=[0,1,2].map(i=>c[i]*c[3]+b[i]*(1-c[3]));return b};
 const inScroll=(e)=>{for(let q=e.parentElement;q&&q!==document.body;q=q.parentElement){const o=getComputedStyle(q);if(/auto|scroll|hidden|clip/.test(o.overflowX))return true}return false};
 for(const e of document.body.querySelectorAll('*')){if(/^(SCRIPT|STYLE|OPTION|TEMPLATE|NOSCRIPT)$/.test(e.tagName))continue;const svg=e.namespaceURI.includes('svg');if(svg){continue}if(!vis(e))continue;const r=e.getBoundingClientRect(),c=getComputedStyle(e);
  const own=[...e.childNodes].filter(n=>n.nodeType===3).map(n=>n.data.trim()).join(' ').trim();
  if(r.right>W+2&&r.width>4&&r.left<W&&!inScroll(e)&&c.position!=='fixed')add('offright',e,Math.round(r.right-W)+'px '+own.slice(0,30));
  if(own){if(/\bundefined\b|\bNaN\b|\[object|\bnull\b/.test(own))add('badtext',e,own.slice(0,80));
   if(/hidden|clip/.test(c.overflowX)&&e.scrollWidth>e.clientWidth+1&&c.textOverflow!=='ellipsis'&&r.width>2)add('clipx',e,own.slice(0,40)+' '+e.scrollWidth+'>'+e.clientWidth);
   if(/hidden|clip/.test(c.overflowX)&&e.scrollWidth>e.clientWidth+1&&c.textOverflow==='ellipsis'&&r.width>2)add('ellipsis',e,own.slice(0,50));
   if(/hidden|clip/.test(c.overflowY)&&e.scrollHeight>e.clientHeight+3&&e.clientHeight>4&&!c.webkitLineClamp.match(/\d/))add('clipy',e,own.slice(0,40)+' '+e.scrollHeight+'>'+e.clientHeight);
   if(c.whiteSpace!=='nowrap'||1){const rg=document.createRange();rg.selectNodeContents(e);const t=rg.getBoundingClientRect();if(c.overflowX==='visible'&&t.width>r.width+3&&c.display!=='inline'&&r.width>0)add('overflow',e,own.slice(0,40)+' '+Math.round(t.width)+'>'+Math.round(r.width))}
   const b=bgOf(e);if(b&&r.top<H*3){let f=parse(c.color);let op=1;for(let q=e;q;q=q.parentElement)op*=+getComputedStyle(q).opacity;const a=f[3]*op;f=[0,1,2].map(i=>f[i]*a+b[i]*(1-a));const l1=lum(f),l2=lum(b),k=(Math.max(l1,l2)+.05)/(Math.min(l1,l2)+.05);const fs=parseFloat(c.fontSize);if(k<3&&!e.closest('[disabled],[aria-disabled=true]'))add('contrast',e,k.toFixed(2)+' '+own.slice(0,30));if(fs<9.5)add('tiny',e,fs+' '+own.slice(0,30))}}
  /* zaokrąglenia sprawdza t/rogi.js */
  if(/^(BUTTON|A)$/.test(e.tagName)&&!e.textContent.trim()&&!e.getAttribute('aria-label')&&!e.title&&!e.dataset.tipT)add('noname',e,e.outerHTML.slice(0,90));
  if(e.tagName==='IMG'&&e.complete&&!e.naturalWidth&&e.src)add('img',e,e.src.slice(0,80));
  if(e.tagName==='INPUT'&&!/checkbox|radio|hidden|range|file/.test(e.type)&&!e.getAttribute('aria-label')&&!e.labels?.length&&!e.placeholder&&!e.title)add('noname',e,e.outerHTML.slice(0,90))}
 /* nakładanie klikalnych elementów */
 const K=[...document.querySelectorAll('button,a[href],input,select')].filter(e=>vis(e)).map(e=>[e,e.getBoundingClientRect()]).filter(([,r])=>r.width>3&&r.height>3&&r.bottom>0&&r.top<H&&r.right>0&&r.left<W);
 for(const [e,r] of K){const x=r.left+r.width/2,y=r.top+r.height/2;if(x<0||y<0||x>=W||y>=H)continue;const t=document.elementFromPoint(x,y);if(t&&t!==e&&!e.contains(t)&&!t.contains(e)&&!(e.labels&&[...e.labels].some(l=>l.contains(t)))){let sc=false;for(let q=e.parentElement;q;q=q.parentElement){const s=getComputedStyle(q);if(/auto|scroll|hidden/.test(s.overflow+s.overflowX+s.overflowY)){const R0=q.getBoundingClientRect();if(x<R0.left||x>R0.right||y<R0.top||y>R0.bottom){sc=true;break}}}if(!sc)add('covered',e,'by '+sel(t))}}
 const ids={};document.querySelectorAll('[id]').forEach(e=>{ids[e.id]=(ids[e.id]||0)+1});for(const k in ids)if(ids[k]>1)add('dupid','#'+k,ids[k]);
 return R};
module.exports={CHECK,ACCS};
async function ctxOf(b,vp,th,lang,adm){const [w,h]=vp.split('x').map(Number),m=w<700;const ctx=await b.newContext({viewport:{width:w,height:h},deviceScaleFactor:1,isMobile:m,hasTouch:m,timezoneId:'Europe/Warsaw',locale:'pl-PL',serviceWorkers:'block'});
 if(process.env.MK)await ctx.route(/localhost:8765\/(\?.*)?$/,async r=>{const a=await r.fetch();await r.fulfill({response:a,body:(await a.text()).replace('window.MK_ON=false','window.MK_ON=true')})});   /* MK=1 – strona z włączonym mKomputerem (na stronie jest wyłączony, MK_ON) */
 if(process.env.PG)await ctx.route(/localhost:8765\/(\?.*)?$/,r=>r.fulfill({body:require('fs').readFileSync(process.env.PG),contentType:'text/html'}));   /* PG=plik – inna wersja strony (porównanie) */
 await ctx.route(u=>!/localhost/.test(u.host),async r=>{const u=r.request().url();
  if(/cartocdn|tile\.openstreetmap|geoportal|arcgisonline/.test(u))return r.fulfill({status:200,contentType:'image/png',body:TILE,headers:{'access-control-allow-origin':'*'}});
  if(/workers\.dev\/(konto|admin)/.test(u)){const p=new URL(u).pathname;const H={'access-control-allow-origin':'*','access-control-allow-headers':'*','access-control-allow-methods':'*'};if(r.request().method()==='OPTIONS')return r.fulfill({status:204,headers:H});
   const j=o=>r.fulfill({status:200,contentType:'application/json',headers:H,body:JSON.stringify(o)});
   if(p==='/konto/konfig')return j({comp:null,ok:[],ann:[]});if(!adm)return r.fulfill({status:401,headers:H,body:'{}'});
   if(p==='/konto')return j({...ACCS[0]});if(p==='/konto/dane')return j({});if(p==='/konto/login')return j({session:'s'});if(p==='/admin/konta')return j(ACCS);if(p==='/konto/tm/pliki')return j({files:[]});
   if(/statusy/.test(p))return j({});return j([])}
  if(/fonts\.g(oogleapis|static)/.test(u))return r.continue().catch(()=>{});
  {const L=process.env.LIBS||'/tmp/lib/node_modules',m={'jspdf.umd.min.js':'jspdf/dist/jspdf.umd.min.js','svg2pdf.umd.min.js':'svg2pdf.js/dist/svg2pdf.umd.min.js','jszip.min.js':'jszip/dist/jszip.min.js','leaflet.css':'leaflet/dist/leaflet.css','leaflet.js':'leaflet/dist/leaflet.js','vfs_fonts.min.js':'pdfmake/build/vfs_fonts.js'}[u.split('/').pop()];
   /* biblioteki z CDN podstawiane z npm (npm i jspdf@2.5.1 svg2pdf.js@2.2.3 jszip@3.10.1 leaflet@1.9.4 pdfmake@0.2.10 w LIBS) */
   if(m&&fs.existsSync(L+'/'+m))return r.fulfill({status:200,contentType:/css$/.test(m)?'text/css':'text/javascript',body:fs.readFileSync(L+'/'+m),headers:{'access-control-allow-origin':'*'}});
   if(/\.ttf/.test(u)&&fs.existsSync(L+'/rc.ttf'))return r.fulfill({status:200,contentType:'font/ttf',body:fs.readFileSync(L+'/rc.ttf'),headers:{'access-control-allow-origin':'*'}})}return r.abort()});
 await ctx.addInitScript(([th,lang,adm])=>{try{if(!sessionStorage.__i){sessionStorage.__i=1;localStorage.setItem('ztm.theme',JSON.stringify(th));localStorage.setItem('ztm.lang',JSON.stringify(lang));localStorage.setItem('ztm.tools','true');if(adm){localStorage.setItem('ztm.token','"s"');localStorage.setItem('ztm.sess','1')}}}catch(e){}},[th,lang,adm]);return ctx}
module.exports.ctxOf=ctxOf;module.exports.V=V;
if(require.main===module)(async()=>{const b=await chromium.launch();const agg={};const lang=process.env.LANG_||'pl';const f=process.env.V?new Set(process.env.V.split(',')):null;
 for(const vp of (process.env.VP||'1440x900,390x844').split(','))for(const th of (process.env.TH||'light,dark').split(',')){
  const jobs=V.filter(v=>!f||f.has(v[0]));
  const work=async()=>{while(jobs.length){const [n,u]=jobs.shift();const ctx=await ctxOf(b,vp,th,lang,!!process.env.ADM);const p=await ctx.newPage();const E=[];p.on('pageerror',e=>E.push('PE '+e.message+' '+(e.stack||'').split('\n')[1]));p.on('console',m=>{if(m.type()==='error'&&!/TUNNEL|Failed to load|CORS|ERR_/.test(m.text()))E.push(m.text().slice(0,200))});p.on('response',r=>{if(/localhost/.test(r.url())&&r.status()>=400)E.push(r.status()+' '+r.url())});
   try{await p.goto('http://localhost:8765/'+u,{timeout:60000});await p.waitForFunction(()=>!document.documentElement.classList.contains('booting'),null,{timeout:30000}).catch(()=>E.push('booting>30s'));await p.waitForTimeout(3500);
   const R=await p.evaluate(CHECK);const id=`${n}_${vp}_${th}${lang==='pl'?'':'_'+lang}`;await p.screenshot({path:`${OUT}/${id}.png`});
   for(const e of E)R.push(['ERR',e,'']);for(const [k,s,x] of R){const key=k+' | '+s;(agg[key]=agg[key]||{n:0,w:new Set(),x}).n++;agg[key].w.add(id)}}catch(e){console.log('FAIL',n,vp,e.message.split('\n')[0])}
   await ctx.close()}};await Promise.all([work(),work(),work()])}
 const L=Object.entries(agg).sort();for(const [k,v] of L)console.log(k,'| n='+v.n,'|',String(v.x).replace(/\s+/g,' ').slice(0,110),'|',[...v.w].slice(0,4).join(' ')+(v.w.size>4?' +'+(v.w.size-4):''));await b.close()})();

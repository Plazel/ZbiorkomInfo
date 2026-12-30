// Zaokrąglenia (30.12.2026, jak w aplikacji): elementy z własnym tłem albo ramką, które mają ostre rogi, i tło dziecka wystające poza zaokrąglony róg rodzica.
// NODE_PATH=$(npm root -g) node t/rogi.js [F=widok|o_okno|okna|s_stan|stany,…] [VP=1440x900,390x844] [TH=light|dark] [ADM=1] [SH=katalog – zrzuty] [HTML=inna wersja strony] – „ostre: 0” poza listą PROSTE
const {chromium}=require('playwright');const {ctxOf,V}=require('./audyt/audyt.js');const fs=require('fs');
const ST=require('./audyt/okna.js').S;   // (stany po kliknięciu: kurs, tablica, planer, mSIP, mKomputer)
const okna=fs.readFileSync(__dirname+'/oknaciete.js','utf8');const G='?miasto=gda',KO='?miasto=gda#konta';
if(process.env.HTML)process.env.PG=process.env.HTML;
const P30=eval(okna.match(/const P30=(.*);/)[1]);const S=eval('('+okna.slice(okna.indexOf('const S={')+8,okna.indexOf('const SEL=')).trim().replace(/;\s*$/,'')+')');
// celowo proste: paski na całą szerokość ekranu, wiersze i pasy tabel, tablice (Odjazdy, mSIP, dBoard), arkusze wydruku
const PROSTE=process.env.WSZ?'#_':'nav.rail,header.top,.ps,.ps *,.pdfPvPg,#dbdCv,table,thead,tbody,tr,td,th,.slist *,.mapArea,.jpMap,#tdHub,.seg>button:not(:first-child):not(:last-child),.col:not(:first-child)>h3,#depModal,.depStatus,#depPanels,#depModal .dP,.dHead,.dTitle,.dRow,.gnTop,.gnRow,.gnMapS';
const SKAN=(PR)=>{const R=[],W=innerWidth,H=innerHeight,par=c=>{const m=c.match(/[\d.]+/g);if(!m)return 0;return /^rgb\(|^color\(srgb [\d. ]+\)$/.test(c)?1:+(m[3]??1)};
 const sel=e=>{const f=q=>q.tagName.toLowerCase()+(q.id?'#'+q.id:'')+(q.classList.length?'.'+[...q.classList].slice(0,4).join('.'):'');const p=e.parentElement;return (p&&!e.id?(p.id?'#'+p.id:p.classList.length?'.'+[...p.classList].slice(0,2).join('.'):p.tagName.toLowerCase())+' > ':'')+f(e)};
 const vis=e=>e.checkVisibility({opacityProperty:true,visibilityProperty:true});
 const nieb=e=>{for(let q=e.parentElement;q;q=q.parentElement){const c=getComputedStyle(q);if(par(c.backgroundColor)>0)return c.backgroundColor}return 'rgb(255, 255, 255)'};
 for(const e of document.body.querySelectorAll('*')){if(/^(SCRIPT|STYLE|OPTION|TEMPLATE|NOSCRIPT|IMG|CANVAS)$/.test(e.tagName)||e.namespaceURI.includes('svg')||!vis(e)||e.matches(PR))continue;
  const r=e.getBoundingClientRect(),c=getComputedStyle(e);if(r.width<5||r.height<5||r.right<0||r.left>W)continue;
  const b=['Top','Right','Bottom','Left'].map(k=>parseFloat(c['border'+k+'Width'])>0&&c['border'+k+'Style']!=='none'&&par(c['border'+k+'Color'])>0),ram=b.filter(Boolean).length;
  const tlo=par(c.backgroundColor)>0.02&&c.backgroundColor!==nieb(e)&&c.backgroundClip!=='text';const q0=[c.borderTopLeftRadius,c.borderTopRightRadius,c.borderBottomRightRadius,c.borderBottomLeftRadius].map(parseFloat),rg=[0,1,2,3].filter(i=>b[i]&&b[(i+3)%4]&&!q0[i]).length;   /* (róg dwóch widocznych ramek bez zaokrąglenia, np. przycisk doklejony do pola) */
  if(!tlo&&ram<4&&!rg)continue;
  const pelny=r.width>=W-2;const q=[c.borderTopLeftRadius,c.borderTopRightRadius,c.borderBottomLeftRadius,c.borderBottomRightRadius].map(parseFloat);
  // róg elementu zasłonięty przez zaokrąglonego przodka z overflow – w porządku; inaczej tło wystaje
  let par0=null;for(let a=e.parentElement;a&&a!==document.body;a=a.parentElement){const s=getComputedStyle(a),z=a.getBoundingClientRect(),rr=parseFloat(s.borderTopLeftRadius),rb=parseFloat(s.borderBottomRightRadius);if(Math.max(rr,rb)<3)continue;if(Math.abs(z.width-r.width)<=6||Math.abs(z.left-r.left)<=3||Math.abs(z.right-r.right)<=3){const rog=(Math.abs(z.left-r.left)<=2.5&&Math.abs(z.top-r.top)<=2.5&&rr>q[0]+3)||(Math.abs(z.right-r.right)<=2.5&&Math.abs(z.bottom-r.bottom)<=2.5&&rb>q[3]+3);if(rog&&s.overflowX==='visible'){R.push(['wystaje',sel(e)+' w '+sel(a),Math.round(r.width)+'x'+Math.round(r.height)]);par0=a}else if(s.overflowX!=='visible'&&(Math.abs(z.left-r.left)<=2.5||Math.abs(z.right-r.right)<=2.5))par0=a}if(par0)break}
  if(rg&&!par0&&ram<4){R.push(['rog',sel(e),Math.round(r.width)+'x'+Math.round(r.height)]);continue}
  if(Math.max(...q)>=1||par0)continue;if(pelny){R.push(['pelna',sel(e),Math.round(r.width)+'x'+Math.round(r.height)]);continue}
  R.push([ram===4?'ramka':'tlo',sel(e),Math.round(r.width)+'x'+Math.round(r.height)+' '+c.backgroundColor])}
 return R};
module.exports={SKAN,PROSTE};
if(require.main===module)(async()=>{const b=await chromium.launch(),agg={},f=process.env.F&&process.env.F.split(','),th=process.env.TH||'light',jobs=[];let err=0;
 for(const vp of (process.env.VP||'1440x900,390x844').split(',')){for(const [n,u] of V)if(!f||f.includes(n))jobs.push([vp,n,u,null]);for(const k in S)if(!f||f.includes('o_'+k)||f.includes('okna'))jobs.push([vp,'o_'+k,S[k][0],S[k]]);for(const k in ST)if(!f||f.includes('s_'+k)||f.includes('stany'))jobs.push([vp,'s_'+k,ST[k][0],{fn:ST[k][1]}])}
 if(process.env.SH)fs.mkdirSync(process.env.SH,{recursive:true});
 await Promise.all([1,2,3,4,5,6].map(async()=>{while(jobs.length){const [vp,n,u,s]=jobs.shift(),adm=!!process.env.ADM||/konta|hub/.test(u);const ctx=await ctxOf(b,vp,th,process.env.LANG_||'pl',adm);const p=await ctx.newPage();
  try{await p.goto('http://localhost:8765/'+u,{timeout:60000});await p.waitForFunction(a=>!document.documentElement.classList.contains('booting')&&typeof IDX!=='undefined'&&IDX&&(!a||(typeof ACC!=='undefined'&&ACC.user)),adm,{timeout:60000});
   if(s&&s.fn){await p.waitForTimeout(1300);await s.fn(p).catch(e=>{err++;console.log('KROK',n,vp,e.message.split('\n')[0])});await p.waitForTimeout(900)}
   else if(s){if(u===KO)await p.waitForFunction(()=>Array.isArray(ACC.admin));await p.waitForTimeout(500);await p.evaluate(([s,a])=>(0,eval)('('+s+')')(a),[s[1].toString(),s[2]]);await p.waitForTimeout(/brygad|eksport/.test(n)?2500:600)}else await p.waitForTimeout(2200);
   for(const [k,q,x] of await p.evaluate(([c,a])=>(0,eval)('('+c+')')(a),[SKAN.toString(),PROSTE])){const w=k+' | '+q;(agg[w]=agg[w]||{x,n:0,w:new Set()}).n++;agg[w].w.add(n+'_'+vp.split('x')[0])}
   if(process.env.SH)await p.screenshot({path:`${process.env.SH}/${n}_${vp.split('x')[0]}_${th}.png`})}catch(e){err++;console.log('BŁĄD',n,vp,e.message.split('\n')[0])}await ctx.close()}}));
 const L=Object.entries(agg).sort();for(const [k,v] of L)console.log(k,'|',v.x,'| n='+v.n,'|',[...v.w].slice(0,3).join(' ')+(v.w.size>3?' +'+(v.w.size-3):''));
 console.log('ostre:',L.filter(([k])=>!/^pelna/.test(k)).length,'pełna szerokość:',L.filter(([k])=>/^pelna/.test(k)).length,'błędy:',err);await b.close()})();

// NetworkMaker: menu „⋯” linii w całości w widocznej części listy (dla każdej widocznej karty) i pasek górny mieszczący się na ekranie.
// P=projekt.json LIBS=…/node_modules NODE_PATH=… node t/nm/menu.js [VPS=844x390,…] [HTML=stara.html]
const {chromium}=require('playwright');const {nmPage}=require('./wsp.js');
(async()=>{const b=await chromium.launch();const {p,E}=await nmPage(b,{wait:1200});let bad=0;
 for(const [w,h] of (process.env.VPS||'667x375,740x360,844x390,915x412,1000x600,1024x768,1180x820,1440x900').split(',').map(v=>v.split('x').map(Number))){await p.setViewportSize({width:w,height:h});await p.waitForTimeout(400);
  const r=await p.evaluate(async()=>{const W=ms=>new Promise(z=>setTimeout(z,ms)),P=document.getElementById('p1'),o=[];P.scrollTop=0;let n=0;
   for(const B of [...document.querySelectorAll('.lmB')]){const a=P.getBoundingClientRect(),q=B.getBoundingClientRect();if(q.top<a.top||q.bottom>a.bottom)continue;n++;B.click();await W(230);const m=B.closest('.lmW').querySelector('.lmM').getBoundingClientRect(),z=P.getBoundingClientRect();
    if(m.height<z.height-4&&(m.top<z.top-1||m.bottom>z.bottom+1))o.push(n+': '+Math.round(m.top)+'-'+Math.round(m.bottom)+' lista '+Math.round(z.top)+'-'+Math.round(z.bottom));if(m.left<0||m.right>innerWidth+1)o.push(n+' w poziomie');B.click();await W(130);P.scrollTop=0}
   const T=[...document.getElementById('top').children].filter(e=>e.getClientRects().length&&e.getBoundingClientRect().right>innerWidth).map(e=>e.id||e.className);return {n,o,T,sw:document.documentElement.scrollWidth}});
  const zle=r.o.length||r.T.length||r.sw>w+1||!r.n;if(zle)bad++;console.log(zle?'ŹLE':'ok ',w+'x'+h,'kart',r.n,r.o.join(' ¦ '),r.T.length?'pasek poza: '+r.T:'',r.sw>w+1?'strona '+r.sw:'')}
 if(E.length){bad++;console.log(E.slice(0,3))}console.log('niezaliczone',bad);await b.close()})()

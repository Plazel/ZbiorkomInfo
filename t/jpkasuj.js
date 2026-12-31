// Połączenia na stronie: skasowanie punktu w polu usuwa wyniki i trasę z mapy (31.12.2026). VP=390x844. Serwer :8765, NODE_PATH=$(npm root -g). „niezaliczone: 0”
const {open}=require('./zoom/common.js');const [w,h]=(process.env.VP||'1440x900').split('x').map(Number);
(async()=>{const {b,p,errs}=await open({q:'?miasto=gda',tileDelay:0,vp:{width:w,height:h}});let bad=0;const T=(n,ok,x)=>{if(!ok)bad++;console.log(ok?'OK  ':'BŁĄD',n,x===undefined?'':JSON.stringify(x))},W=ms=>p.waitForTimeout(ms);p.setDefaultTimeout(40000);
 await p.evaluate(()=>{openJP()});await p.waitForSelector('#jpFrom',{state:'visible'});await W(800);
 const st=()=>p.evaluate(()=>({f:JP.from&&JP.from.label,t:JP.to&&JP.to.label,n:JP.res.length,sel:JP.sel,li:document.getElementById('jpRes').children.length,msg:document.getElementById('jpMsg').textContent}));
 const szukaj=async()=>{await p.evaluate(()=>{jpSet('from',jpStopPoint('Brama Wyżynna'));jpSet('to',jpStopPoint('Oliwa'))});await p.waitForFunction(()=>!JP.busy&&JP.res.length>0);await W(300)};
 const obraz=()=>p.evaluate(()=>{const c=document.getElementById('jpCv'),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data;let n=0;for(let i=3;i<d.length;i+=4)if(d[i]>200)n++;return n});
 for(const id of ['jpTo','jpFrom']){await szukaj();const a=await st(),i0=await obraz();T('wyniki',a.n>0&&a.li>0,a);await p.fill('#'+id,'');await W(500);const o=await st(),i1=await obraz();T('po skasowaniu '+id,o.n===0&&o.li===0&&o.sel===-1&&!o.msg&&(id==='jpTo'?!o.t&&!!o.f:!o.f&&!!o.t),o);T('trasa zniknęła z mapy',i1<i0*.6,[i0,i1])}
 {const E=errs.filter(e=>!/404/.test(e));T('bez błędów strony',!E.length,E)}   /* (404 – /rt, pośrednika danych na żywo lokalnie nie ma) */
 ;console.log('niezaliczone:',bad);await b.close();process.exit(bad?1:0)})();

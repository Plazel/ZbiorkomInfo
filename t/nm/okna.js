// NetworkMaker: okna (modal, .pop) w całości na ekranie i z przyciskami w kadrze. LIBS=… P=projekt.json node t/nm/okna.js
const {chromium}=require('playwright');const {nmPage}=require('./wsp.js');
const D={pytanie:()=>{askConfirm('Czy na pewno? '.repeat(40))},rozklady:()=>{modal({title:'Rozkłady jazdy',body:'<p>x</p>'.repeat(80),cls:'ttModal'})},szerokie:()=>{modal({title:'Schemat',body:'<p>x</p>'.repeat(80),wide:true})},linia:()=>{lineDlg(S.lines[0])},tekst:()=>{txDlg()},notatki:()=>{notesDlg()},kategorie:()=>{catDlg()}};
(async()=>{const b=await chromium.launch(),{p,E}=await nmPage(b,{wait:500});let bad=0,n=0;
 const V=(process.env.VPS||'568x320,844x390,1000x600,1024x768,1280x720,1440x900').split(',').map(v=>v.split('x').map(Number));
 for(const z of [1,1.5])for(const k in D){await p.evaluate(z=>{document.querySelectorAll('.mback').forEach(x=>x.remove());document.documentElement.style.setProperty('--z',z)},z);
  const e=await p.evaluate(s=>{try{(0,eval)('('+s+')')();return ''}catch(e){return e.message}},D[k].toString());await p.waitForTimeout(200);if(e){bad++;console.log(k,e);continue}
  for(const [w,h] of V){await p.setViewportSize({width:w,height:h});await p.waitForTimeout(150);
   const R=await p.evaluate(()=>{const x=[...document.querySelectorAll('.mbox')].pop();if(!x)return 'brak okna';const o=[];for(const e of [x,...x.querySelectorAll('.mx,.mf .b')]){const r=e.getBoundingClientRect();if(r.top<-1||r.left<-1||r.right>innerWidth+1||r.bottom>innerHeight+1)o.push((e.className)+' '+[r.left,r.top,r.right,r.bottom].map(Math.round))}return o.join('; ')});
   n++;if(R){bad++;console.log(k,'z='+z,w+'x'+h,R)}if(process.env.SH&&z===1)await p.screenshot({path:`/tmp/t/ok/nm_${k}_${w}.png`})}}
 console.log('NM sprawdzone',n,'bad',bad,E);await b.close()})();

(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1500);document.querySelector('nav.rail [data-nav=jp]').click();await W(2500);
const set=async(id,v)=>{const i=document.getElementById(id);i.focus();i.value=v;i.dispatchEvent(new Event('input',{bubbles:true}));await W(900);const o=document.querySelector('.jpAc li, [role=listbox]:not([hidden]) li, .lnAc:not([hidden]) li');if(o){o.dispatchEvent(new MouseEvent('mousedown',{bubbles:true}));o.click()}await W(500)};
const ins=[...document.querySelectorAll('#jpModal input')].map(i=>i.id);
await set(ins.find(x=>/from|Fr|A$/i.test(x))||ins[0],'Chałubińskiego');await set(ins.find(x=>/to|B$/i.test(x))||ins[1],'Żabianka');
const go=document.querySelector('#jpGo');if(go)go.click();await W(6000);
const m=document.querySelector('.jpMid');if(m){const r=m.previousElementSibling.querySelector('[data-mid]');r&&r.click()}await W(400);
const st=document.querySelector('.jpDet:not([hidden])');if(st)st.scrollIntoView();return {ins,res:document.querySelectorAll('.jpOpt').length,meta:document.querySelector('.jpMeta')?.textContent}})()

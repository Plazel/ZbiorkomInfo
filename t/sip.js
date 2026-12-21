(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1500);document.documentElement.dataset.theme='dark';window.ACC_ADMIN=true;
document.querySelector('nav.rail [data-nav=guide]').hidden=false;gdOpenT(true);await W(1500);const r=IDX.routes.find(x=>x.n==='2'&&inCity(x));await gdShowLine(r);await W(2000);
const b=document.querySelector('#gdPick button, #gdPick li');const items=[...document.querySelectorAll('#gdPick button')].map(x=>x.textContent.trim()).slice(0,6);
const bb=[...document.querySelectorAll('#gdPick [data-k], #gdPick button')].find(x=>/:/.test(x.textContent));if(bb)bb.click();await W(2500);
const t=document.getElementById('gdTTop');return {items,tt:t&&[t.hidden,t.getAttribute('aria-pressed')],sip:!document.getElementById('gdSip').hidden,tr:[...document.querySelectorAll('.gnTrR')].slice(0,2).map(r=>[...r.children].map(c=>c.className+':'+getComputedStyle(c).fontSize))}})()

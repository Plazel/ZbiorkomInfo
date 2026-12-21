(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));const R={};await W(1200);
ACC.user={name:'t',id:'t',role:'admin',mk:{}};ACC.mode='admin';window.ACC_ADMIN=true;
// Zarządzanie search
openTool('mkadm');await W(800);const gi=document.getElementById('gsIn');R.ph=gi.placeholder;gi.value='mikro';gi.dispatchEvent(new Event('input'));await W(200);
R.items=[...document.querySelectorAll('#gsList li')].map(l=>l.textContent);const it=GS[0];gsGo(it);await W(500);R.view=MKA.view;R.hit=!!document.querySelector('.mkaHit');
gi.value='pojazd';gi.dispatchEvent(new Event('input'));await W(100);R.items2=GS.map(x=>x.t);gsShow([]);
// search disabled
for(const v of ['hub','news','jp','dbd']){const b=document.querySelector(`nav.rail [data-nav=${v}]`);if(b)b.hidden=false}
document.querySelector('nav.rail [data-nav=jp]').click();await W(1500);R.jp=[gi.disabled,gi.placeholder];
// mk test toggle
document.querySelector('nav.rail [data-nav=mk]').hidden=false;document.querySelector('nav.rail [data-nav=mk]').click();await W(1500);
const t=document.getElementById('gdTTop');R.mk0=[TD.view,t.hidden,t.getAttribute('aria-pressed'),MK.test,gi.disabled];t.click();await W(1500);R.mk1=[TD.view,MK.test,t.getAttribute('aria-pressed')];t.click();await W(1200);R.mk2=[MK.test,t.getAttribute('aria-pressed')];
document.querySelector('nav.rail [data-nav=guide]').hidden=false;document.querySelector('nav.rail [data-nav=guide]').click();await W(1500);R.gd0=[GUIDE.open,GUIDE.tmode,t.hidden,location.hash];t.click();await W(800);R.gd1=[GUIDE.tmode,t.getAttribute('aria-pressed'),location.hash,document.querySelector('nav.rail [data-nav=guide]').getAttribute('aria-current')];
document.querySelector('nav.rail [data-nav=tt]').click();await W(1200);R.tt=[t.hidden,NAV_CUR];
R.railTest=document.querySelectorAll('[data-nav=gdt],[data-nav=mkt]').length;
return R})()

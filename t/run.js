(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));const R={};await W(1200);document.querySelector('nav.rail [data-nav=map]').click();await W(3000);
document.querySelector('[data-mv=veh]').click();await W(5000);R.n=VEH.list.length;R.pressed=document.querySelector('[data-mv=veh]').getAttribute('aria-pressed');
const it=VEH.list.find(x=>x.r&&x.r.t==='tram')||VEH.list[0];await vehOpen(it);await W(3500);const rp=document.getElementById('runPanel');R.run=!!(RUN&&RUN.d);R.rp=!!rp&&!rp.hidden;
R.st=JSON.stringify(history.state).slice(0,200);const g=rp.querySelector('.shGrab');const r=g.getBoundingClientRect();const x=r.left+r.width/2;let y=r.top+r.height/2;
const ev=(t,yy)=>rp.dispatchEvent(new PointerEvent(t,{bubbles:true,pointerId:7,clientX:x,clientY:yy,pointerType:'touch',isPrimary:true}));
g.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true,pointerId:7,clientX:x,clientY:y,pointerType:'touch',isPrimary:true,button:0}));
for(let i=1;i<=10;i++){ev('pointermove',y+i*60);await W(16)}ev('pointerup',y+600);await W(1500);
R.st0=JSON.stringify(history.state).slice(0,200);R.after=[!!(RUN&&RUN.d),document.getElementById('runPanel')?.hidden,document.getElementById('mapModal').classList.contains('run'),VEH.on];return R})()

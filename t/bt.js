(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1500);ACC.user={name:'t',id:'t',role:'admin',mk:{}};ACC.mode='admin';window.ACC_ADMIN=true;
openTool('mkadm');await W(1000);document.querySelector('[data-mka=batch]').click();await W(1500);
const ov=[...document.querySelectorAll('#tdMkAdm *')].filter(e=>e.offsetWidth&&(e.scrollWidth>e.clientWidth+1)&&getComputedStyle(e).overflow!=='auto').slice(0,10).map(e=>e.tagName+'.'+e.className+' '+e.scrollWidth+'>'+e.clientWidth);
const p=[...document.querySelectorAll('#tdMkAdm button')].find(b=>/Wybierz lini/.test(b.textContent));if(p){p.click();await W(1200)}
return ov})()

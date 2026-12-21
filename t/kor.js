(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1500);const bs=[...document.querySelectorAll('#app button')].map(b=>(b.title||b.getAttribute('aria-label')||b.textContent).trim()).filter(Boolean);
const b=[...document.querySelectorAll('#app button')].find(b=>/trasy|koralik/i.test(b.title||b.getAttribute('aria-label')||''));if(b)b.click();await W(3500);
const d=document.querySelector('.pdfPv');const r=d&&d.querySelector('.depBox,.pvBox,div')?.getBoundingClientRect();
const box=[...document.querySelectorAll('.pdfPv *')].filter(e=>e.getBoundingClientRect().right>innerWidth+1).slice(0,8).map(e=>e.className+':'+Math.round(e.getBoundingClientRect().right));
return {bs,found:!!b,over:box,iw:innerWidth}})()

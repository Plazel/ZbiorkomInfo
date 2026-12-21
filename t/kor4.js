(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1500);const b=[...document.querySelectorAll('#app button')].find(b=>/koralik/i.test(b.title||b.getAttribute('aria-label')||''));b.click();await W(3500);
const B=document.querySelector(".pdfPvBox").getBoundingClientRect(),P=document.querySelector(".pdfPvPg").getBoundingClientRect();return [B.left,B.top,B.right,B.bottom,P.right]})()

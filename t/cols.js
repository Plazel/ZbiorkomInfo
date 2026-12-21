(async()=>{await new Promise(r=>setTimeout(r,1500));return [...document.querySelectorAll('.col h3')].map(h=>h.textContent.trim()).concat([document.querySelector('#weekSel')?.textContent])})()

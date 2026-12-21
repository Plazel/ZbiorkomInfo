(()=>{const out=[];const seen=new Set();
const vis=e=>{const r=e.getBoundingClientRect();if(!r.width||!r.height)return false;const c=getComputedStyle(e);return c.visibility!=='hidden'&&c.display!=='none'&&+c.opacity>0};
const leaves=row=>{const L=[];row.querySelectorAll('*').forEach(e=>{if(e.closest('svg'))return;const own=[...e.childNodes].some(n=>n.nodeType===3&&n.textContent.trim().length>1);if(!own||!vis(e))return;L.push(e)});
  if([...row.childNodes].some(n=>n.nodeType===3&&n.textContent.trim().length>1))L.push(row);return L};
const path=e=>{const p=[];while(e&&e!==document.body&&p.length<4){p.unshift(e.tagName.toLowerCase()+(e.id?'#'+e.id:'')+(e.classList.length?'.'+[...e.classList].slice(0,2).join('.'):''));e=e.parentElement}return p.join('>')};
document.querySelectorAll('body *').forEach(row=>{if(row.closest('svg')||!vis(row))return;const c=getComputedStyle(row);const isRow=row.tagName==='TR'||(c.display.includes('flex')&&!c.flexDirection.startsWith('column'))||(c.display.includes('grid')&&c.gridTemplateColumns.split(' ').length>1&&c.gridAutoFlow!=='column');if(!isRow)return;
  const r=row.getBoundingClientRect();if(r.height>90)return;const L=leaves(row).filter(e=>{const q=e.getBoundingClientRect();return q.top<r.bottom&&q.bottom>r.top});if(L.length<2)return;
  // same line: leaves whose vertical centres are within the row and overlap each other
  const fs=L.map(e=>parseFloat(getComputedStyle(e).fontSize));const mx=Math.max(...fs),mn=Math.min(...fs);if(mx/mn<1.28)return;
  const k=path(row);if(seen.has(k))return;seen.add(k);
  out.push({row:k,sizes:L.map((e,i)=>Math.round(fs[i]*10)/10+'px "'+e.textContent.trim().slice(0,22)+'"').slice(0,5)})});
return out})()

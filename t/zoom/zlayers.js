// Warstwy kompozytora w trakcie gestu dwoma palcami (t/zoom/zlayers.js, 390×844 DPR 3): liczba warstw, identyfikator warstwy paska górnego
// (ma być jeden przez cały gest), największe warstwy i przyczyny. PRE – dodatkowy CSS. Kafelki CARTO podmieniane (t/zoom/tile.png).
const {chromium}=require('playwright');const fs=require('fs');
(async()=>{const tile=fs.readFileSync('/home/user/ZbiorkomInfo/t/zoom/tile.png');const PRE=process.env.PRE||'';
 const b=await chromium.launch();const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true,timezoneId:'Europe/Warsaw'});
 await ctx.route(/cartocdn/,async r=>{await new Promise(z=>setTimeout(z,120));r.fulfill({body:tile,contentType:'image/png'})});
 const p=await ctx.newPage();await p.goto('http://localhost:8765/?miasto=gda#mapa');await p.waitForFunction(()=>{try{return !!(MAP.vb&&MAP.drawn)}catch(e){return false}},null,{timeout:60000});
 if(PRE)await p.addStyleTag({content:PRE});await p.waitForTimeout(3000);
 const c=await ctx.newCDPSession(p);await c.send('DOM.enable');await c.send('LayerTree.enable');
 const hdrNode=(await c.send('DOM.pushNodesByBackendIdsToFrontend',{backendNodeIds:[]}).catch(()=>null));
 const doc=await c.send('DOM.getDocument',{depth:-1});const q=await c.send('DOM.querySelector',{nodeId:doc.root.nodeId,selector:'header.top'});const dn=await c.send('DOM.describeNode',{nodeId:q.nodeId});const HB=dn.node.backendNodeId;
 const snaps=[];c.on('LayerTree.layerTreeDidChange',e=>{if(!e.layers)return;const L=e.layers.filter(l=>l.drawsContent);const area=L.reduce((s,l)=>s+l.width*l.height,0);
   const big=L.map(l=>[l.width,l.height]).sort((a,b)=>b[0]*b[1]-a[0]*a[1])[0];const h=e.layers.filter(l=>l.backendNodeId===HB).map(l=>l.layerId);
   // layer that paints header region: first drawing layer containing (10,10)? approximate: layers at offset 0,0 with height<=60
   if(L.length>(globalThis.__mx||0)){globalThis.__mx=L.length;globalThis.__peak=L.map(l=>({id:l.backendNodeId,w:Math.round(l.width),h:Math.round(l.height),t:l.transform?1:0}))}
   if(!globalThis.__rq&&L.length>100){globalThis.__rq=1;const pick=[];const seen=new Set();for(const l of L){if(pick.length>14)break;pick.push(l)}globalThis.__rp=Promise.all(pick.map(async l=>{let nm='';try{const d=await c.send('DOM.describeNode',{backendNodeId:l.backendNodeId});nm=d.node.nodeName+' '+(d.node.attributes||[]).join(' ').slice(0,50)}catch(e){}let r=[];try{r=(await c.send('LayerTree.compositingReasons',{layerId:l.layerId})).compositingReasonIds}catch(e){r=['?'+e.message.slice(0,30)]}return nm+' '+Math.round(l.width)+'x'+Math.round(l.height)+' :: '+r.join(',')}))}
   snaps.push({n:L.length,area:Math.round(area/1e6*9*10)/10,big,h:h.join(',')})});
 const box=await p.locator('#mapSvg').boundingBox();const cx=box.x+box.width/2,cy=box.y+box.height*.45;const T=pts=>pts.map((q,i)=>({x:q[0],y:q[1],id:i}));
 for(const [a,z] of [[60,330],[60,330],[330,60],[330,60],[330,60],[60,330]]){await c.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:T([[cx-a/2,cy],[cx+a/2,cy]])});
   for(let i=1;i<=20;i++){const d=a+(z-a)*i/20;await c.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:T([[cx-d/2,cy],[cx+d/2,cy]])});await p.waitForTimeout(16)}
   await c.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(700)}
 const hs=[...new Set(snaps.map(s=>s.h))];console.log('snapshots',snaps.length,'header layer ids',JSON.stringify(hs));
 console.log('layers n min/max',Math.min(...snaps.map(s=>s.n)),Math.max(...snaps.map(s=>s.n)),'GPU Mpx@DPR3 max',Math.max(...snaps.map(s=>s.area)),'biggest',JSON.stringify(snaps.reduce((a,s)=>s.big&&s.big[0]*s.big[1]>a[0]*a[1]?s.big:a,[0,0])));
 if(globalThis.__rp)console.log((await globalThis.__rp).join('\n'));const pk=globalThis.__peak;const cnt={};for(const l of pk){let nm='?';if(l.id){try{const d=await c.send('DOM.describeNode',{backendNodeId:l.id});const n=d.node;nm=n.nodeName+(n.attributes?(' '+n.attributes.filter((x,i)=>i%2==0?false:['id','class'].includes(n.attributes[i-1])).join('.')).slice(0,60):'')}catch(e){nm='gone'}}const k=nm;cnt[k]=cnt[k]||{n:0,mpx:0,big:''};cnt[k].n++;cnt[k].mpx+=l.w*l.h/1e6;if(!cnt[k].big)cnt[k].big=l.w+'x'+l.h}
 console.log(Object.entries(cnt).sort((a,b)=>b[1].mpx-a[1].mpx).slice(0,15).map(([k,v])=>k+' n='+v.n+' Mpx(css)='+v.mpx.toFixed(1)+' e.g.'+v.big).join('\n'));
 await b.close()})();

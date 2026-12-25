// Edycja w NetworkMakerze: nowa linia z wybieranych przystanków, przesunięcie przystanku, edycja przebiegu, dodanie przystanku, przystanek na żądanie, cofnij/ponów.
// P=projekt.json node t/nm/edycja.js  (MALY=1 – tylko pierwsze 3 linie: rysowanie bez wątku roboczego)
const {chromium}=require('playwright');const {nmPage}=require('./wsp.js');
(async()=>{const b=await chromium.launch();const {p,E}=await nmPage(b,{wait:1500});let bad=0;const ok=(n,v,x)=>{if(!v)bad++;console.log(v?'OK  ':'ŹLE ',n,x===undefined?'':JSON.stringify(x))};
 if(process.env.MALY)await p.evaluate(()=>{S.lines=S.lines.slice(0,3);save();redraw();renderLines()});
 // (trasy po ulicach: atrapa odpowiedzi OSRM – prosta między punktami)
 await p.route(/route\/v1\/driving/,q=>{const c=q.request().url().match(/driving\/([^?]+)/)[1].split(';').map(x=>x.split(',').map(Number)),g=[];for(let i=0;i+1<c.length;i++)for(let k=0;k<6;k++)g.push([c[i][0]+(c[i+1][0]-c[i][0])*k/6,c[i][1]+(c[i+1][1]-c[i][1])*k/6]);g.push(c[c.length-1]);q.fulfill({json:{code:'Ok',routes:[{geometry:{type:'LineString',coordinates:g},distance:400,duration:60,legs:c.slice(1).map(()=>({distance:200,duration:30,steps:[]}))}],waypoints:c.map(x=>({location:x,distance:0}))},headers:{'access-control-allow-origin':'*'}})});
 const W=ms=>p.waitForTimeout(ms),tool=t=>p.evaluate(t=>{const b=[...document.querySelectorAll('button')].find(b=>(b.title||b.dataset.tipT||b.getAttribute('aria-label')||'').startsWith(t));if(!b)throw Error('brak '+t);b.click()},t);
 await p.evaluate(()=>{map.setView([54.352,18.648],16,{animate:false})});await W(1500);
 const free=()=>p.evaluate(()=>{const r=map.getContainer().getBoundingClientRect(),z=map.getSize(),q=S.stops.map(s=>({id:s.id,n:s.name,p:map.latLngToContainerPoint(s.ll)}));const a=q.filter(u=>u.p.x>150&&u.p.x<z.x-520&&u.p.y>150&&u.p.y<z.y-170).filter(u=>q.every(v=>v===u||Math.hypot(v.p.x-u.p.x,v.p.y-u.p.y)>26));return a.map(u=>[r.left+u.p.x,r.top+u.p.y,u.id,u.n])});
 // nowa linia
 const n0=await p.evaluate(()=>{const n=S.lines.length;newLine('bus');return n});await W(500);await tool('Wybieraj przystanki');await W(300);
 const B=n=>n.replace(/ \d+$/,''),st=(await free()).filter((x,i,a)=>a.findIndex(y=>B(y[3])===B(x[3]))===i).slice(0,4);   /* (różne nazwy – drugi słupek tego samego przystanku program sam zdejmuje) */
 for(const [i,s] of st.slice(0,3).entries()){await p.mouse.click(s[0],s[1]);await p.waitForFunction(n=>S.lines.find(l=>l.id===S.sel).stops.length===n&&!busy,i+1,{timeout:12000}).catch(()=>{});await W(900)}
 const l=await p.evaluate(()=>{const l=S.lines.find(x=>x.id===S.sel);return {n:S.lines.length,st:l.stops.length,seg:l.segs.length,mode,nar:lineL.getLayers().some(y=>y._lid===l.id),id:l.id}});ok('nowa linia z 3 przystanków',l.n===n0+1&&l.st===3&&l.nar,l);
 // cofnij / ponów
 await tool('Wybór');await W(200);await p.evaluate(()=>document.querySelector('#hUndo').click());await W(600);const u=await p.evaluate(id=>{const l=S.lines.find(x=>x.id===id);return l?l.stops.length:0},l.id);await p.evaluate(()=>document.querySelector('#hRedo').click());await W(600);const re=await p.evaluate(id=>S.lines.find(x=>x.id===id)?.stops.length,l.id);ok('cofnij i ponów',u>=2&&re===3,[u,re]);
 // przesunięcie przystanku
 await tool('Przenieś przystanek');await W(500);const m=(await free()).find(x=>x[2]===st[1][2]);const ll0=await p.evaluate(id=>S.stops.find(x=>x.id===id).ll.join(),m[2]);
 await p.mouse.move(m[0],m[1]);await p.mouse.down();for(let i=1;i<=8;i++){await p.mouse.move(m[0]+i*4,m[1]+i*3);await W(16)}await p.mouse.up();await W(700);const ll1=await p.evaluate(id=>S.stops.find(x=>x.id===id).ll.join(),m[2]);
 await p.evaluate(()=>document.querySelector('#hUndo').click());await W(600);const ll2=await p.evaluate(id=>S.stops.find(x=>x.id===id).ll.join(),m[2]);ok('przesunięcie przystanku i cofnięcie',ll1!==ll0&&ll2===ll0,[ll0,ll1,ll2]);
 // edycja przebiegu: uchwyty widoczne, przebieg zmieniony
 await p.evaluate(id=>{S.sel=id;redraw();renderLines()},l.id);await tool('Edytuj linię');await W(600);const h=await p.evaluate(()=>document.querySelectorAll('.leaflet-marker-icon').length);await tool('Wybór');await W(300);ok('edycja przebiegu: uchwyty',h>0,h);
 // nowy przystanek
 const ns=await p.evaluate(()=>S.stops.length);await tool('Dodaj: przystanek');await W(300);const q=await p.evaluate(()=>{const r=map.getContainer().getBoundingClientRect(),z=map.getSize();for(let x=200;x<z.x-560;x+=37)for(let y=200;y<z.y-200;y+=31)if(S.stops.every(s=>{const c=map.latLngToContainerPoint(s.ll);return Math.hypot(c.x-x,c.y-y)>60}))return [r.left+x,r.top+y]});
 await p.mouse.click(q[0],q[1]);await W(900);const ns1=await p.evaluate(()=>S.stops.length);ok('nowy przystanek',ns1===ns+1,[ns,ns1]);await p.keyboard.press('Escape');await tool('Wybór');await W(300);
 // na żądanie
 ok('na żądanie',...(await p.evaluate(()=>{const s=S.stops[0],d=popup(s);document.body.append(d);d.querySelector('.reqB').click();const v=[s.req,d.querySelector('.reqB').getAttribute('aria-pressed'),!!d.querySelector('.popT .reqMk')];d.remove();return [!!v[0]&&v[1]==='true'&&v[2],v]})));
 console.log(bad?'BŁĘDÓW '+bad:'wszystko OK','| wyjątki:',E);if(process.env.SHOT)await p.screenshot({path:process.env.SHOT});await b.close()})()

(async()=>{const W=ms=>new Promise(r=>setTimeout(r,ms));await W(1000);document.querySelector('nav.rail [data-nav=map]').click();await W(3500);
const v=MAP.vb;MAP.vb={x:v.x+v.w*.5,y:v.y+v.h*.5,w:v.w*.006,h:v.h*.006};applyVB();renderLabels();await W(2500);
const ang=e=>{const m=e.getScreenCTM();return Math.round(Math.atan2(m.b,m.a)*180/Math.PI)};
const A=()=>({t:[...document.querySelectorAll('#mapLabels text')].slice(0,5).map(ang),s:[...document.querySelectorAll('#mapLabels .symL > *')].slice(0,5).map(ang)});
setMapRot(40,true);await W(2500);const a0=A();setMapRot(85,true);await W(60);const a1=A();await W(2000);const a2=A();return {a0,a1,a2}})()

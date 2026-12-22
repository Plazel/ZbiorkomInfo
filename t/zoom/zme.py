# rozmiar niebieskiej kropki położenia (#1a73e8) w klatkach nagrania t/zoom/zme.js – tylko plamka pod środkiem (bez symboli przystanków obok)
# python3 t/zoom/zme.py /tmp/t/zme
import sys,glob,json
from PIL import Image
d=sys.argv[1];c=json.load(open(d+'/c.json'));R=[]
blue=lambda p:p[2]>180 and p[0]<80 and 80<p[1]<160
for f in sorted(glob.glob(d+'/*.png')):
    im=Image.open(f).convert('RGB');k=im.width/390;x0,y0=int(c['cx']*k),int(c['cy']*k);px=im.load()
    seed=next(((x,y) for r in range(int(6*k)) for x in range(x0-r,x0+r+1) for y in (y0-r,y0+r) if blue(px[x,y])),None)
    if not seed:continue
    st=[seed];seen={seed}
    while st:
        x,y=st.pop()
        for q in ((x+1,y),(x-1,y),(x,y+1),(x,y-1)):
            if q not in seen and abs(q[0]-x0)<60*k and abs(q[1]-y0)<60*k and blue(px[q]):seen.add(q);st.append(q)
    xs=[p[0] for p in seen];ys=[p[1] for p in seen];R.append(((max(xs)-min(xs)+1)/k,(max(ys)-min(ys)+1)/k))
ws=[r[0] for r in R];hs=[r[1] for r in R]
print('frames',len(R),'w %.1f-%.1f h %.1f-%.1f px, max |w-h| %.1f'%(min(ws),max(ws),min(hs),max(hs),max(abs(a-b) for a,b in R)))

# Arkusz klatek z t/klatki.js: każdy krok w osobnym wierszu(ach), czas od dotknięcia pod klatką; tylko klatki różne od poprzedniej.
import sys,os,glob
from PIL import Image,ImageDraw,ImageChops
OUT=sys.argv[1] if len(sys.argv)>1 else '/tmp/t/kl';only=sys.argv[2:] ;K=int(os.environ.get('K','9'));TW=int(os.environ.get('TW','170'))
for d in sorted(glob.glob(OUT+'/*/'),key=os.path.getmtime):
    n=os.path.basename(d[:-1])
    if only and n not in only: continue
    L=[];prev=None
    for f in sorted(glob.glob(d+'*.jpg')):
        im=Image.open(f).convert('RGB');t=int(f.rsplit('_',1)[1][:-4]);s=im.resize((60,int(60*im.height/im.width)))
        if prev is not None and max(e[1] for e in ImageChops.difference(s,prev).getextrema())<10: continue
        prev=s;L.append((t,im))
    if len(L)>K: ix=sorted({0,len(L)-1,*[round(i*(len(L)-1)/(K-1)) for i in range(K)]});L=[L[i] for i in ix]
    if not L: print(n,'brak zmian');continue
    h=int(TW*L[0][1].height/L[0][1].width);S=Image.new('RGB',(len(L)*(TW+6),h+16),'#888');D=ImageDraw.Draw(S)
    for i,(t,im) in enumerate(L): S.paste(im.resize((TW,h)),(i*(TW+6),0));D.text((i*(TW+6)+4,h+2),f'{n} {t} ms',fill='white')
    S.save(f'{OUT}/_{n}.png');print(n,len(L),[t for t,_ in L])

import sys
import os
p=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','index.html');s=open(p).read()
rules=sys.stdin.read().strip()
if '<style id="fx2612">' not in s:
    assert s.count('</head>')==1
    s=s.replace('</head>','<style id="fx2612">\n/* (poprawki 12.2026 – zbiorcze) */\n</style>\n</head>')
i=s.index('<style id="fx2612">'); j=s.index('</style>',i)
s=s[:j]+rules+'\n'+s[j:]
open(p,'w').write(s)

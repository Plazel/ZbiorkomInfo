#!/usr/bin/env python3
"""Ikony strony (index.html) → android/app/src/main/assets/ikony/*.svg; aplikacja rysuje te same kształty (Ikony.kt).
Użycie: python3 android/narzedzia/ikony.py (z katalogu repozytorium)"""
import re, os
S = open('index.html', encoding='utf-8').read(); OUT = 'android/app/src/main/assets/ikony'; os.makedirs(OUT, exist_ok=True)
W = {}
b = S[S.index('const ICONS={'):]; b = b[:b.index('\n};')]
for m in re.finditer(r"^ (\w+):'(<svg.*?</svg>)'", b, re.M): W[m[1]] = m[2]
nav = S[S.index('<nav class="rail"'):]; nav = nav[:nav.index('</nav>')]
for k in ('tt', 'map', 'dep', 'jp', 'news', 'guide'): W['nav_' + k] = re.search(r'data-nav="%s"[^>]*>(<svg.*?</svg>)' % k, nav, re.S)[1]
def by(i): return re.search(r'<button[^>]*id="%s"[^>]*>(<svg.*?</svg>)' % i, S, re.S)[1]
for n, i in dict(szukaj='gsMob', wiecej='topMore', namierz='topLoc', calosc='mapReset', zamien='jpSwap').items(): W[n] = by(i)
W['slupek'] = re.search(r"const POLE='(<svg.*?</svg>)'", S)[1]
W['zadanie'] = re.search(r"const HAND='(<svg.*?</svg>)'", S)[1]
W['pieszo'] = re.search(r"const IC_WALK='(<svg.*?</svg>)'", S)[1]
W['sniezynka'] = re.search(r"const SNOW_SVG='(<svg.*?</svg>)'", S)[1].replace(' style="vertical-align:-.15em"', '')
L = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="%s" stroke-linecap="round" stroke-linejoin="round">%s</svg>'
for n, (w, d) in {
    'wstecz': (2, '<path d="M20 12H4M11 5l-7 7 7 7"/>'), 'lewo': (2.2, '<path d="M15 5l-7 7 7 7"/>'), 'prawo': (2.2, '<path d="M9 5l7 7-7 7"/>'), 'dol': (2.2, '<path d="M5 9l7 7 7-7"/>'), 'gora': (2.2, '<path d="M5 15l7-7 7 7"/>'),
    'zamknij': (2.2, '<path d="M6 6l12 12M18 6L6 18"/>'), 'zaznacz': (2.4, '<path d="M4.5 12.5l5 5 10-11"/>'), 'gwiazda': (1.8, '<path d="M12 3.5l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 17l-5.4 3 1.2-6-4.5-4.2 6.1-.7z"/>'),
    'gwiazda1': (1.8, '<path d="M12 3.5l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 17l-5.4 3 1.2-6-4.5-4.2 6.1-.7z" fill="currentColor"/>'),
    'pinezka': (2, '<path d="M12 2.5a6.5 6.5 0 0 1 6.5 6.5c0 4.8-6.5 12.5-6.5 12.5S5.5 13.8 5.5 9A6.5 6.5 0 0 1 12 2.5z"/><circle cx="12" cy="9" r="2.3" fill="currentColor" stroke="none"/>'),
    'uwaga': (2, '<path d="M12 3.5L22 20.5H2z"/><path d="M12 10v5M12 17.8v.01"/>'), 'info': (1.8, '<circle cx="12" cy="12" r="9"/><path d="M12 11.2v5.3M12 7.6v.01"/>'), 'okno': (2, '<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>'),
    'kalendarz': (1.8, '<rect x="3.5" y="5" width="17" height="15.5" rx="1"/><path d="M3.5 9.5h17M8 2.8v4M16 2.8v4"/>'), 'zegar': (1.8, '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/>'), 'blyskawica': (1.8, '<path d="M13 2.5L5 13.5h6l-1 8 8-11h-6z"/>'), 'przesiadka': (1.8, '<circle cx="5" cy="12" r="2.5"/><circle cx="19" cy="12" r="2.5"/><path d="M7.5 12h9"/>'),
    'kierunek': (2, '<path d="M8 4v15M4.5 7.5L8 4l3.5 3.5M16 20V5M12.5 16.5L16 20l3.5-3.5"/>'), 'motyw': (1.8, '<circle cx="12" cy="12" r="9"/><path d="M12 3a9 9 0 0 1 0 18z" fill="currentColor"/>'), 'ustawienia': (1.8, '<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2.2"/><circle cx="9" cy="17" r="2.2"/>'),
    'aktualizuj': (1.8, '<path d="M12 3.5v11M7.5 10.5l4.5 4.5 4.5-4.5M4 20h16"/>'), 'odswiez': (1.8, '<path d="M20 12a8 8 0 1 1-2.4-5.7L20 8.5M20 3.5v5h-5"/>'), 'miasto': (1.9, '<path d="M4 20.5V9l6-3v14.5M10 20.5V3.5l10 4v13M2.5 20.5h19M13.5 10.5h3M13.5 14.5h3"/>'), 'polnoc': (2, '<path d="M12 3l5 9H7z" fill="currentColor"/><path d="M7 12l5 9 5-9"/>'),
    'lista': (1.8, '<path d="M8 6h12M8 12h12M8 18h12M4 6v.01M4 12v.01M4 18v.01"/>'), 'dodaj': (2, '<path d="M12 5v14M5 12h14"/>'), 'usun': (1.8, '<path d="M4 6.5h16M9 6V3.8h6V6M6.5 6.5l.8 14h9.4l.8-14M10 10.5v6M14 10.5v6"/>'),
}.items(): W[n] = L % (w, d)
for n, t in W.items():
    t = re.sub(r'<title>.*?</title>', '', t); h = re.match(r'<svg[^>]*>', t)[0]
    t = re.sub(r'\s(class|role|aria-label|aria-hidden|width|height)="[^"]*"', '', h) + t[len(h):]
    open(f'{OUT}/{n}.svg', 'w', encoding='utf-8').write(t + '\n')
print(len(W), 'ikon')

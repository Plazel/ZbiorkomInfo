#!/usr/bin/env python3
"""Notices of changes and disruptions for the cities whose operators publish no GTFS-RT alerts, taken from their own public
pages and feeds (the build, hourly). Each city: data/alerts_<city>.json, as bvg_utrudnienia.py writes Berlin's:
{"t", "url", "alerts": [{"id", "lines", "title", "text" (plain, one paragraph a line, "• " items), "start", "end", "url"}]}.
Sources (all open, no key, nothing behind a check):
  prg – PID, RSS "Operativní mimořádnosti" and "Plánované výluky" (pid.cz/rss-kanal, CC BY 4.0): their lines and periods given;
        only notices touching Prague's own lines, in force now or within three days
  poz – ZTM Poznań, RSS of its notices (www.ztm.poznan.pl/feed/?post_type=komunikaty), the last two weeks'
  byd – ZDMiKP Bydgoszcz, RSS of "Aktualności komunikacyjne", the last two weeks'
  ns  – MPK Nowy Sącz, the notices its home page shows in its bar of notices (each read from its page)
  wej – MZK Wejherowo, "Wiadomości i komunikaty": the notices (komunikaty) of the last month
  ldz – MPK Łódź, "Utrudnienia w ruchu" (mpk.lodz.pl/rozklady/utrudnienia.jsp): each row's lines, the disruption and the change
        of the service (objazd) as the operator writes them – the GTFS-RT copy kept elsewhere (zbiorkom.live) comes without lines
  wro – MPK Wrocław, "Zmiany w komunikacji" (mpk.wroc.pl): each notice's lines and period as the list gives them, its text from its page;
        those in force now or within three days (the GTFS-RT alerts of Wrocław come empty)
A source that does not answer leaves its old file. Usage: python3 utrudnienia_miast.py [data folder]"""
import datetime, email.utils, html, json, os, re, sys, urllib.request

UA = {'User-Agent': 'ZbiorkomInfo/1.0 (rozklady; github.com/Plazel/ZbiorkomInfo)'}
NOW = datetime.datetime.now(datetime.timezone.utc)
PL_MONTHS = ['stycznia', 'lutego', 'marca', 'kwietnia', 'maja', 'czerwca', 'lipca', 'sierpnia', 'września', 'października', 'listopada', 'grudnia']


def get(u):
    return urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=40).read().decode('utf-8', 'replace')


def marks(h):
    """bold and links kept through the plain text: **bold**, [text](https://…) – the page draws them again"""
    h = re.sub(r'(?is)<a\b[^>]*href="(https?://[^"]+)"[^>]*>(.*?)</a>', lambda m: (lambda t: '[%s](%s)' % (t, m.group(1)) if t else '')(re.sub(r'<[^>]+>', '', m.group(2)).strip()), h)
    h = re.sub(r'(?is)<(strong|b)\b[^>]*>(.*?)</\1>', lambda m: (lambda t: ' **%s** ' % t.strip() if t.strip() else ' ')(re.sub(r'<[^>]+>', '', m.group(2))), h)
    return h


def plain(h):
    """HTML as plain text: a paragraph, heading or list item a line"""
    h = re.sub(r'(?is)<(script|style|table|img|figure)\b.*?(</\1>|/?>)', ' ', h)
    h = re.sub(r'(?i)<li[^>]*>', '\n• ', h); h = re.sub(r'(?i)</p>|<br\s*/?>|</li>|</h\d>|</div>|</tr>', '\n', h)
    h = marks(h)
    h = html.unescape(re.sub(r'<[^>]+>', '', h))
    L = [re.sub(r'\s+([.,;:)])', r'\1', re.sub(r'\*\*\s*\*\*', ' ', re.sub(r'[ \t\u00a0]+', ' ', x))).strip() for x in h.split('\n')]
    L = [x for x in L if x and x != '•' and not re.match(r'^(Artykuł .* pochodzi z serwisu|Przeczytaj więcej|Czytaj dalej)', x)]
    return '\n'.join(L)[:3000]


def iso(dt): return dt.astimezone(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ') if dt else None


def rss_items(x):
    out = []
    for it in re.findall(r'(?s)<item>(.*?)</item>', x):
        f = lambda t: (re.search(r'(?s)<%s[^>]*>(.*?)</%s>' % (t, t), it) or [None, ''])[1]
        cd = lambda v: re.sub(r'(?s)^\s*<!\[CDATA\[(.*)\]\]>\s*$', r'\1', v or '')
        out.append({'title': html.unescape(cd(f('title'))).strip(), 'link': cd(f('link')).strip(), 'pub': cd(f('pubDate')).strip(),
                    'desc': cd(f('description')), 'content': cd(f('content:encoded')), 'raw': it})
    return out


def pub_dt(s):
    try: return email.utils.parsedate_to_datetime(s)
    except Exception: return None


def prague_page(url, text):
    h = get(url)
    row = lambda k: (lambda m: plain(m.group(1)).replace('\n', ' ').strip() if m else '')(re.search(r'(?is)<th[^>]*>\s*%s\s*</th>\s*<td[^>]*>(.*?)</td>' % k, h))
    kind, why = row('Druh události'), row('Důvod')
    m = re.search(r'(?is)<h2>\s*Popis události\s*</h2>(.*?)(?:<p>\s*Více informací|<div class="block-side|<aside|<nav|</article>|<footer|<h2)', h)
    desc = plain(m.group(1)) if m else ''
    # (the description ends where the page's own side panel begins: "Informace", the tabs "Vše / Mimořádnosti / …", the list of other changes)
    D = []
    for x in desc.split('\n'):
        t = x.strip()
        if t in ('Informace', 'Aktuálně', 'Související') or re.match(r'^\[(Vše|Mimořádnosti|Výluky|Trvalé změny|Připravované změny)\]\(', t): break
        D.append(x)
    desc = '\n'.join(x for x in D if x.strip() and x.strip() not in ('/',) and 'přímo do vašeho e' not in x and not re.match(r'^\*?\*?Více informací', x))
    desc = re.sub(r'\]\((https?://[^)]+)\)\[/\]\(\1\)', '/](\\1)', desc)   # ("mapa.pid.cz" and "/" linked apart: one link)
    head = '\n'.join(x for x in ('**Druh události:** ' + kind if kind else '', '**Důvod:** ' + why if why else '') if x)
    body = desc if desc and desc not in text else text
    return '\n'.join(x for x in (head, body if body != text or not desc else text) if x).strip()[:3000] or text


def prague(data):
    try: names = {r['n'] for r in json.load(open(os.path.join(data, 'index.json'), encoding='utf-8'))['routes'] if 'prg' in r.get('c', [])}
    except Exception: names = set()
    res = []
    for feed in ('rss-mimoradnosti', 'rss-vyluky'):
        for it in rss_items(get('https://pid.cz/feed/%s/' % feed)):
            lines = re.findall(r'<line>\s*([^<\s]+)\s*</line>', it['raw'])
            if names and not (set(lines) & names): continue   # (regional lines only: not Prague's)
            a = re.search(r'<dateFrom>(\d+)</dateFrom>', it['raw']); b = re.search(r'<dateTo>(\d+)</dateTo>', it['raw'])
            s0 = datetime.datetime.fromtimestamp(int(a.group(1)), datetime.timezone.utc) if a else None
            e0 = datetime.datetime.fromtimestamp(int(b.group(1)), datetime.timezone.utc) if b else None
            if (e0 and e0 < NOW) or (s0 and s0 > NOW + datetime.timedelta(days=3)): continue
            text = plain(it['content']) or plain(it['desc'])
            text = '\n'.join(re.sub(r';?\s*Dotčené linky:.*$', '', x) for x in text.split('\n') if not re.match(r'^(Linky:|Dotčené linky:)', x) and 'přímo do vašeho e' not in x)
            text = '\n'.join(x for x in text.split('\n') if x.strip() and not re.match(r'^[\d.: ]+-\s*([\d.: ]+|do odvolání)$', x.strip()))   # (the period alone: shown from start and end)
            if feed == 'rss-vyluky' and s0 and s0 > NOW: continue   # (planned closures: only those already in force)
            # (the feed gives no more than the period and the lines: the kind of the event, its cause and its description read
            # from the notice's own page – "Druh události", "Důvod", "Popis události")
            if it['link']:
                try: text = prague_page(it['link'], text)
                except Exception: pass
            res.append({'id': feed[4:] + ':' + re.sub(r'\D', '', it['link'])[-9:], 'lines': [l for l in lines if l in names] or lines,
                        'title': it['title'], 'text': text, 'start': iso(s0), 'end': iso(e0), 'url': it['link']})
    return 'https://pid.cz/zmeny/', res


def past(title, text):
    """a notice all of whose dates are gone ("1 listopada", "31.10-01.11.2026") is over"""
    t = re.sub(r'\[([^\]]*)\]\([^)]*\)', r'\1', (title + ' ' + text[:1500]).replace('**', ''))   # (the bold and links' marks: no part of the dates)
    t = re.sub(r'[ \t]+', ' ', t); ds = []; y = NOW.year
    for d, m, yy in re.findall(r'\b(\d{1,2})\.(\d{1,2})\.(\d{4})?', t):
        try: ds.append(datetime.date(int(yy or y), int(m), int(d)))
        except ValueError: pass
    for d, mo, yy in re.findall(r'\b(\d{1,2})\s+(%s)(?:\s+(\d{4}))?' % '|'.join(PL_MONTHS), t):
        try: ds.append(datetime.date(int(yy or y), PL_MONTHS.index(mo) + 1, int(d)))
        except ValueError: pass
    ds = [d for d in ds if abs((d - NOW.date()).days) < 200]
    if re.search(r'do odwołania|do odwolania', t): return False
    # (a change "od 26 października" with no end given goes on)
    since = re.search(r'\bod(?: dnia)?\s+(\d{1,2})(?:\.(\d{1,2})\.|\s+(%s))' % '|'.join(PL_MONTHS), t)
    if since and not re.search(r'\bdo(?: dnia)?\s+\d{1,2}(?:\.\d{1,2}|\s+(?:%s))' % '|'.join(PL_MONTHS), t): return False
    return bool(ds) and max(ds) < NOW.date()


def recent_rss(url, page, days=14, n=8):
    res = []
    for it in rss_items(get(url))[:n]:
        d = pub_dt(it['pub'])
        if d and d < NOW - datetime.timedelta(days=days): continue
        if past(it['title'], plain(it['content'] or it['desc'])): continue
        res.append({'id': it['link'], 'lines': [], 'title': it['title'], 'text': plain(it['content'] or it['desc']), 'start': None, 'end': None, 'url': it['link']})
    return page, res


def lines_in(title, text, data, area):
    # numery linii wymienione w komunikacie („dla linii 1, 2, 19”, „na liniach nr 26 i 37”, „Linie nr: 1, 2, 26, 37.”) –
    # tylko istniejące w danym mieście (bez godzin, dat i numerów domów)
    try: names = {r['n'] for r in json.load(open(os.path.join(data, 'index.json'), encoding='utf-8'))['routes'] if area in r.get('c', [])}
    except Exception: names = set()
    out = []
    # („linie komunikacyjne nr 19, 33, 39 i 49”; „l **inia 42**” – pogrubienie rozcinające wyraz w komunikacie MPK Nowy Sącz)
    tx = re.sub(r'\b([Ll])\s*\*\*\s*(ini(?:a|i|e|ach|om|ami)\b)', r'\1\2', (title or '') + '\n' + (text or ''))
    for m in re.finditer(r'(?i)\blini(?:a|i|e|ach|om|ami)\b\W*(?:(?:komunikacyjn|autobusow|tramwajow)\w+\W*)?(?:nr\.?|numer(?:ach|y)?\b)?\W*((?:[A-Z]?\d{1,3}[A-Z]?(?:\s*(?:,|i|oraz|\*\*)\s*)*)+)', tx):
        for n in re.findall(r'\b[A-Z]?\d{1,3}[A-Z]?\b', m.group(1)):
            if (not names or n in names) and n not in out: out.append(n)
    return out


def nowy_sacz(data):
    home = get('https://www.mpk.nowysacz.pl/')
    res = []
    for u, t in re.findall(r'<div[^>]*class="hcb_item[^"]*"[^>]*>\s*<a href="([^"]+)"[^>]*>(.*?)</a>', home)[:6]:
        try: a = get(u)
        except Exception: continue
        # (the notice's own text only: what follows it in the section – the share buttons, the "virtual stop" form with every
        # stop, the lines' routes – is the page's, not the notice's)
        i = a.find('class="gp_content'); e = min([x for x in (a.find('<div class="kom_social', i), a.find('</section>', i)) if x > i] or [i])
        body = a[i:e] if i >= 0 else ''
        d = re.search(r'class="gp_date">(\d{1,2})\.(\d{2})\.(\d{4})<', a)
        tt = html.unescape(re.sub(r'<[^>]+>', '', t)).strip(); tx = plain(body[body.find('>') + 1:])
        if past(tt, tx): continue
        # (a change made for good – lines back on their routes, a new timetable – is news for two weeks, not a disruption)
        pub = datetime.date(int(d.group(3)), int(d.group(2)), int(d.group(1))) if d else None
        if pub and (NOW.date() - pub).days > 14 and re.search(r'powr[óo]t|wracaj|przywr[óo]c|stał\w* (?:tras|rozkład)|zmiana rozkładu|nowy rozkład', tt + ' ' + tx[:400], re.I): continue
        res.append({'id': u, 'lines': lines_in(tt, tx, data, 'ns'), 'title': tt, 'text': tx,
                    'start': None, 'end': None, 'url': u})
    return 'https://www.mpk.nowysacz.pl/komunikaty/', res


def wejherowo(data):
    page = get('https://mzkwejherowo.pl/wiadomosci-i-komunikaty')
    res = []
    for h, inner in re.findall(r'(?s)<a[^>]+href="(/komunikaty/[^"]+)"[^>]*>(.*?)</a>', page)[:6]:
        t = re.sub(r'\s+', ' ', re.sub(r'<[^>]+>', ' ', inner)).strip()
        m = re.search(r'(\d{1,2}) (%s) (\d{4})' % '|'.join(PL_MONTHS), t)
        if m:
            d = datetime.datetime(int(m.group(3)), PL_MONTHS.index(m.group(2)) + 1, int(m.group(1)), tzinfo=datetime.timezone.utc)
            if d < NOW - datetime.timedelta(days=31): continue
            t = t[:m.start()].strip()
        u = 'https://mzkwejherowo.pl' + h
        try: a = get(u)
        except Exception: continue
        m2 = re.search(r'<(div|article)[^>]*class="[^"]*\bprose\b[^"]*"[^>]*>', a); body = a[m2.end():] if m2 else ''
        body = body[:body.find('</article>')] if '</article>' in body else body[:20000]
        tx = plain(body)
        if past(t, tx): continue
        res.append({'id': u, 'lines': lines_in(t, tx, data, 'wej'), 'title': t, 'text': tx, 'start': None, 'end': None, 'url': u})
    return 'https://mzkwejherowo.pl/wiadomosci-i-komunikaty', res


def wroclaw(data):
    import time, zoneinfo
    WAW = zoneinfo.ZoneInfo('Europe/Warsaw'); base = 'https://mpk.wroc.pl/strefa-pasazera/zaplanuj-podroz/zmiany-w-komunikacji'
    cards, seen = [], set()
    for n in range(1, 7):   # (the list in pages of eight; it stops where a page brings nothing new)
        try: page = get(base if n == 1 else base + '/p/%d' % n)
        except Exception:
            if n == 1: raise
            break
        new = 0
        for c in re.split(r'<div class="message__card', page)[1:]:
            m = re.search(r'href="(https://mpk\.wroc\.pl/komunikat/[^"]+)"[^>]*>(.*?)</a>', c, re.S)
            if not m or m.group(1) in seen: continue
            seen.add(m.group(1)); new += 1
            if 'inactive__text' in c: continue   # (marked by the operator as no longer in force)
            d = re.search(r'date__value">\s*(\d{2})\.(\d{2})\.(\d{4})(?:\s*-\s*(\d{2})\.(\d{2})\.(\d{4}))?', c)
            st = datetime.datetime(int(d.group(3)), int(d.group(2)), int(d.group(1)), tzinfo=WAW) if d else None
            en = datetime.datetime(int(d.group(6)), int(d.group(5)), int(d.group(4)), 23, 59, tzinfo=WAW) if d and d.group(4) else None
            if en and en < NOW or st and st > NOW + datetime.timedelta(days=3): continue
            lines = [x.strip() for x in re.findall(r'message__number">\s*([^<]+?)\s*<', c)]
            cards.append((m.group(1), html.unescape(re.sub(r'<[^>]+>', '', m.group(2))).strip(), lines, st, en))
        if not new: break
        time.sleep(.3)
    res = []
    for u, t, lines, st, en in cards[:40]:
        try: a = get(u); time.sleep(.3)
        except Exception: continue
        i = a.find('class="main__inner"'); body = a[a.find('>', i) + 1:a.find('</section>', i)] if i >= 0 else ''
        tx = plain(re.sub(r'(?i)<br\s*/?>|\s+', ' ', body))   # (its paragraphs broken over lines – <br> in the middle of a sentence: one line each)
        t = re.sub(r'^\d{1,2}\.\d{1,2}(?:\.\d{4})?\s*r?\.?\s*(?:\(\w+\))?\s*[-–]\s*', '', t) or t   # (the date in front of the title: the period is given apart)
        res.append({'id': u, 'lines': lines, 'title': t, 'text': tx, 'start': iso(st), 'end': iso(en), 'url': u})
    return base, res


def lodz_lines(t):
    """MPK Łódź writes the variants of a line together: "87AB", "87A/B", "88ABC" – written out as separate lines, so that the page
    shows each as its own sign: 87A oraz 87B, 88A, 88B oraz 88C"""
    def ex(m):
        n, vs = m.group(1), re.sub(r'[/,]', '', m.group(2))
        L = [n + v for v in vs]
        return L[0] if len(L) == 1 else ', '.join(L[:-1]) + ' oraz ' + L[-1]
    return re.sub(r'(?<![\w/])(N?\d{1,3})((?:[A-D](?:\s*/\s*|,)?){2,4})(?![\w/])', lambda m: ex(m) if len(re.sub(r'[^A-D]', '', m.group(2))) >= 2 else m.group(0), t)


def lodz(data):
    import zoneinfo
    WAW = zoneinfo.ZoneInfo('Europe/Warsaw'); u = 'https://www.mpk.lodz.pl/rozklady/utrudnienia.jsp'
    raw = urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=40).read()
    m = re.search(rb'charset=([\w-]+)', raw); page = raw.decode((m.group(1).decode() if m else 'iso-8859-2'), 'replace')
    t = page[page.find('id="tJams"'):]; t = t[:t.find('</table>')]
    res = []
    rows = re.split(r'(?i)<tr\b', t)
    for i, r in enumerate(rows):
        lc = re.search(r'(?is)<td class="lines"[^>]*>(.*?)</td>', r)
        if not lc: continue
        lines = [x.strip() for x in re.findall(r'>\s*([0-9A-Z]{1,4})\s*<', '>' + lc.group(1) + '<')]
        info = [plain(x) for x in re.findall(r'(?is)<td class="info"[^>]*>(.*?)(?=<td|$)', r)]
        dates = re.findall(r'(\d{4})-(\d{2})-(\d{2})&nbsp;o godzinie&nbsp;(\d{1,2}):(\d{2})', rows[i + 1] if i + 1 < len(rows) else '')
        st = datetime.datetime(*map(int, dates[0]), tzinfo=WAW) if dates else None
        txt = lodz_lines('\n'.join(x for x in info if x))
        if not lines or not txt: continue
        title = ('Utrudnienia w ruchu: linia ' if len(lines) == 1 else 'Utrudnienia w ruchu: linie ') + ', '.join(lines)
        res.append({'id': 'ldz-' + '-'.join(lines) + '-' + (iso(st) or str(i)), 'lines': lines, 'title': title[:200], 'text': txt, 'start': iso(st), 'end': None, 'url': u})
    return u, res


SOURCES = {
    'ldz': lodz,
    'prg': prague,
    'poz': lambda d: recent_rss('https://www.ztm.poznan.pl/feed/?post_type=komunikaty', 'https://www.ztm.poznan.pl/pl/komunikaty/'),
    'byd': lambda d: recent_rss('https://zdmikp.bydgoszcz.pl/pl/transport/aktualnosci-komunikacyjne?format=feed&type=rss',
                                'https://zdmikp.bydgoszcz.pl/pl/transport/aktualnosci-komunikacyjne'),
    'ns': nowy_sacz,
    'wej': wejherowo,
    'wro': wroclaw,
}


def fetch(data, log=print, only=None):
    for city, f in SOURCES.items():
        if only and city not in only: continue
        try: page, res = f(data)
        except Exception as e:
            log('utrudnienia %s: brak odpowiedzi (%s)' % (city, e)); continue
        out = os.path.join(data, 'alerts_%s.json' % city)
        try: same = json.load(open(out, encoding='utf-8')).get('alerts') == res
        except Exception: same = False
        if not same:   # (unchanged: the file left as it was, so that the hourly run commits nothing)
            json.dump({'t': NOW.strftime('%Y-%m-%dT%H:%MZ'), 'url': page, 'alerts': res}, open(out, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        log('utrudnienia %s: %d komunikatów' % (city, len(res)))


if __name__ == '__main__':
    fetch(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), 'data'))

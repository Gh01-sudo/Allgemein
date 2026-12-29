"""Preise der PC-Werkbank erneuern: abfragen, prüfen, eintragen.

  python3 aktualisieren.py             nur abfragen und Bericht zeigen (ändert nichts)
  python3 aktualisieren.py --schreiben unauffällige Preise in index.html eintragen, Verlauf fortschreiben
  … --annehmen id,id                   auffällige Preise nach eigener Prüfung trotzdem übernehmen

Quellen: hardwaredealz.com (quellen.json), Office-Partner und Reichelt (shops.json), Alternate, dazu die Shops der
Fertig-PCs und Laptops. Je Shop eine Abfrage nach der anderen mit fester Pause; bitte das Tempo nicht erhöhen.
Meldet eine Seite eine Bot-Prüfung, wird dieser Shop für den Lauf übersprungen, nicht umgangen.
Antworten liegen einen Tag im Temp-Ordner; ein zweiter Aufruf am selben Tag fragt nichts doppelt ab."""
import concurrent.futures as C, datetime, hashlib, json, os, re, subprocess, sys, time
import abfrage

H = os.path.dirname(os.path.abspath(__file__)); APP = os.path.join(H, '..', 'index.html')
HEUTE = datetime.date.today(); ISO = HEUTE.isoformat(); TAG = HEUTE.strftime('%d.%m.%Y')
MONATE = 'Januar Februar März April Mai Juni Juli August September Oktober November Dezember'.split()
SPRUNG = .20      # größere Änderungen legt das Skript vor, statt sie einzutragen
EINZEL = .12      # strengere Grenze, wenn es nur ein einziges Angebot gibt
AUSREISSER = .85  # billigstes Angebot mehr als 15 % unter dem zweiten: nicht glaubhaft
PAUSE = {'alternate.de': 5}
lies = lambda f: json.load(open(os.path.join(H, f), encoding='utf-8'))
wirt = lambda u: re.sub(r'https?://(www\.)?([^/]+).*', r'\2', u)


def laden(url):
    """Seite holen, mit Tages-Zwischenspeicher. Ergebnis: Text oder None bei Fehler/Bot-Prüfung."""
    f = abfrage.D + hashlib.sha1(url.encode()).hexdigest() + '.html'
    if not os.path.exists(f):
        r = subprocess.run(['curl', '-sSfL', '-m', '30', '-A', abfrage.UA, '-o', f + '.neu', url], capture_output=True, text=True)
        time.sleep(PAUSE.get(wirt(url), 1.2))
        if r.returncode: return None
        os.replace(f + '.neu', f)
    t = open(f, errors='ignore').read()
    return None if 'Just a moment' in t[:3000] else t


def angebot(t):
    """Preis und Lieferbarkeit aus der Produktseite (schema.org-Daten zuerst)."""
    m = re.search(r'"@type"\s*:\s*"Product".*?"price"\s*:\s*"?([\d.]+)', t, re.S) or re.search(r'itemprop="price" content="([\d.]+)"', t) \
        or re.search(r'"price"\s*:\s*"?([\d.]+)', t) or re.search(r'(?:product|og):price:amount"? content="([\d.]+)', t)
    if not m: return None, False
    g = re.search(r'class="availability-text"[^>]*availability-(\w+)', t)   # Alternate: Ampel am Preis; nur Grün ist sofort lieferbar
    st = re.search(r'"availability"\s*:\s*"[^"]*?(InStock|LimitedAvailability|OutOfStock|SoldOut|PreOrder|BackOrder|Discontinued)', t) \
        or re.search(r'schema\.org/(InStock|LimitedAvailability|OutOfStock|SoldOut|PreOrder|BackOrder|Discontinued)', t)
    da = g[1] == 'GREEN' if g else st[1] in ('InStock', 'LimitedAvailability') if st else False
    return float(m[1]), da


def seiten(urls):
    """{url: (Preis, lieferbar) oder None}; Shops laufen nebeneinander, Seiten eines Shops nacheinander."""
    je = {}
    for u in urls: je.setdefault(wirt(u), []).append(u)
    def shop(us):
        o = {}
        fehl = 0
        for u in us:
            t = laden(u); o[u] = angebot(t) if t else None; fehl = 0 if t else fehl + 1
            if fehl >= 3: print(f'! {wirt(u)}: drei Fehler nacheinander, Rest übersprungen', file=sys.stderr); break
        return o
    o = {}
    with C.ThreadPoolExecutor(10) as e:
        for r in e.map(shop, je.values()): o.update(r)
    return o


class App:
    def __init__(self): self.s = open(APP, encoding='utf-8').read()
    def obj(self, n): return json.loads(re.search(r'const %s=(\{.*?\});' % n, self.s, re.S)[1])
    def setz(self, n, o):
        self.s = re.sub(r'const %s=\{.*?\};' % n, lambda m: f'const {n}=' + json.dumps(o, ensure_ascii=False, separators=(',', ':')) + ';', self.s, count=1, flags=re.S)
    def muster(self, id):
        if id.startswith('m-'): return r'(\["[^"]+", "' + re.escape(id[2:]) + r'", "[^"]*", "[^"]*", )(\d+)'
        return r'(\{id:"' + re.escape(id) + r'",[^\n]*?price:)(\d+)'
    def preis(self, id):
        m = re.search(self.muster(id), self.s); return int(m[2]) if m else None
    def neu(self, id, p): self.s = re.sub(self.muster(id), lambda m: m[1] + str(p), self.s, count=1)
    def chips(self):
        """{Chip: [Modelle]} – Chip-Einträge sind Platzhalter und kosten so viel wie ihr günstigstes bestätigtes Modell."""
        o = {}
        for c, m in re.findall(r'\n \["([^"]+)", "([^"]+)", "', self.s): o.setdefault(c, []).append('m-' + m)
        return o
    def geraete(self):
        o = []
        for n in ('LAPTOPS', 'PREBUILT', 'CONSOLES'):
            i = self.s.index(f'const {n}=['); 
            for z in self.s[i:self.s.index('\n];', i)].split('\n'):
                m = re.match(r'\s*\{id:"([^"]+)"', z)
                if m and 'link:"' in z: o.append((m[1], int(re.search(r'price:(\d+)', z)[1]), re.search(r'link:"([^"]+)"', z)[1], 'chk:true' in z))
        return o


def teile(app):
    """Bestes glaubhaftes Angebot je Teil: {id: dict(p, src, url, n)}; dazu aktuelle Alternate-Preise."""
    Q, SH, ALT, SRC = lies('quellen.json'), lies('shops.json'), app.obj('ALT'), app.obj('SRC')
    basis = 'https://www.alternate.de'
    urls = {u for v in SH.values() for u in [v[1]]} | {basis + ALT[k][1] for k in ALT if k not in Q}
    with C.ThreadPoolExecutor(2) as e:
        fs = e.submit(seiten, urls)
        hw = {k: [abfrage.get(v['kat'], i) for i in v['ids']] for k, v in Q.items()}
        S = fs.result()
    aus, alt, offen = {}, {}, []
    chips = app.chips()
    for id in sorted(set(Q) | set(SH) | set(ALT)):
        if app.preis(id) is None or id in chips: continue
        c, ok = [], False
        for r in hw.get(id, []):
            if not r: continue
            ok = True
            c += [(x['price'], 'h', '', x['shop'] or '') for x in r['offers'] if x['shop'] != 'it-market.com' and not re.search(r'\.(at|ch|pl)$', x['shop'] or '')]
            if id in ALT and r['alt'] and r['alturl'] and r['alturl'].split('?')[0].split('/')[-1] == ALT[id][1].split('/')[-1]:
                alt[id] = [round(r['alt']), ALT[id][1], 1 if r['altst'] in (0, 1) else 0]
        if id in SH:
            r = S.get(SH[id][1])
            if r:
                ok = True
                if r[0] and r[1]: c.append((r[0], SH[id][0], SH[id][1]))
        if id in ALT and id not in Q:
            r = S.get(basis + ALT[id][1])
            if r:
                ok = True
                if r[0]: alt[id] = [round(r[0]), ALT[id][1], int(r[1])]
        if id in alt and alt[id][2] and not any(abs(x[0] - alt[id][0]) < 1 for x in c): c.append((alt[id][0], 'a', ''))
        c.sort()
        # Ausreißer verwerfen; bei selbst geprüften Quellen erst ab 25 % Abstand
        if len(c) > 1 and c[0][0] < c[1][0] * AUSREISSER and not (c[0][0] >= c[1][0] * .75 and (c[0][1] != 'h' or re.match(r'(reichelt|office-partner|alternate)', c[0][3]))): c = c[1:]
        if c: aus[id] = dict(p=round(c[0][0]), src=c[0][1], url=c[0][2], n=len(c))
        elif ok: aus[id] = None       # abgefragt, aber nicht lieferbar
        else: offen.append(id)        # Abruf fehlgeschlagen: alter Stand bleibt
    return aus, alt, offen


def main():
    schreiben = '--schreiben' in sys.argv
    ja = set(sys.argv[sys.argv.index('--annehmen') + 1].split(',')) if '--annehmen' in sys.argv else set()
    app = App(); est, src = app.obj('EST'), app.obj('SRC'); hist = app.obj('HIST'); tage = json.loads(re.search(r'const HDAYS=(\[.*?\]);', app.s)[1])
    aus, alt, offen = teile(app)
    G = app.geraete(); D = seiten([g[2] for g in G if 'pcgameshardware' not in g[2] and 'playstation' not in g[2]])
    gut, auff, weg, zur = [], [], [], []
    for id, v in aus.items():
        alt_p = app.preis(id)
        if v is None:
            if id not in est: weg.append(id)
            continue
        d = v['p'] / alt_p - 1
        grenze = EINZEL if v['n'] < 2 else SPRUNG
        if id in est: grenze = max(grenze, .30)   # Schätzpreise dürfen stärker abweichen
        if abs(d) > grenze and id not in ja: auff.append((id, alt_p, v)); continue
        gut.append((id, alt_p, v)); id in est and zur.append(id)
    dev = []
    for id, p, u, chk in G:
        r = D.get(u)
        if r and r[0]: dev.append((id, p, round(r[0]), r[1], chk))
    print(f'# Preisabfrage {TAG}\n')
    print(f'- {len(gut)} Teile mit glaubhaftem Angebot, davon {sum(a != v["p"] for _, a, v in gut)} mit neuem Preis')
    print(f'- wieder lieferbar: {", ".join(zur) or "–"}\n- nicht mehr lieferbar: {", ".join(weg) or "–"}\n- Abruf fehlgeschlagen: {", ".join(offen) or "–"}')
    print(f'\n## Auffällig, nicht übernommen ({len(auff)})')
    for id, a, v in auff: print(f'- {id}: {a} → {v["p"]} € ({v["p"]/a*100-100:+.0f} %, {v["n"]} Angebote, Quelle {v["src"]}) {v["url"]}')
    print('\n## Größte übernommene Änderungen')
    for id, a, v in sorted(gut, key=lambda x: -abs(x[2]['p'] / x[1] - 1))[:15]:
        if a != v['p']: print(f'- {id}: {a} → {v["p"]} € ({v["p"]/a*100-100:+.0f} %)')
    dg = [x for x in dev if x[3] or not x[4]]
    print(f'\n## Fertig-PCs, Laptops, Konsolen\n- {len(dev)} von {len(G)} Seiten gelesen')
    for id, a, n, da, chk in dev:
        if abs(n - a) > 1 or not da: print(f'- {id}: {a} → {n} €{"" if da else ", Lieferbarkeit nicht bestätigt"}{"  AUFFÄLLIG" if abs(n/a-1) > SPRUNG else ""}')
    if not schreiben: print('\nNichts geschrieben (dafür --schreiben).'); return
    if tage[-1] != ISO:
        tage.append(ISO)
        for v in hist.values(): v.append(0)
    SH = lies('shops.json')
    for id, a, v in gut:
        app.neu(id, v['p']); est.pop(id, None)
        hist.setdefault(id, [0] * len(tage))[-1] = v['p']
        if v['src'] == 'h': src.pop(id, None)
        else: src[id] = [v['src'], v['url']]
    # Auffällige Preise nicht übernehmen, den alten aber auch nicht als heute geprüft ausweisen
    for id, a, v in auff: est.setdefault(id, 3); src.pop(id, None)
    for id in weg: est[id] = 3; src.pop(id, None)
    for c, ms in app.chips().items():
        p = [app.preis(m) for m in ms if m not in est and app.preis(m)]
        if not p or not app.preis(c): continue
        app.neu(c, min(p))
        hist[c] = [min([hist[m][i] for m in ms if hist.get(m) and hist[m][i]], default=0) for i in range(len(tage))]
    A = app.obj('ALT'); A.update(alt)
    for n, o in (('EST', est), ('SRC', src), ('ALT', A), ('HIST', hist)): app.setz(n, o)
    app.s = re.sub(r'const HDAYS=\[.*?\];', lambda m: 'const HDAYS=' + json.dumps(tage) + ';', app.s, count=1)
    # Stand überall in der App; Gerätezeilen einzeln, damit nur Bestätigtes das neue Datum trägt
    m = re.search(r'PRICE_DATE=new Date\("(\d+)-(\d+)-(\d+)T', app.s); y, mo, d = m.groups(); vor = f'{d}.{mo}.{y}'; vorl = f'{int(d)}. {MONATE[int(mo)-1]}'
    bes = {x[0]: x[2] for x in dev if x[3] and x[4] and abs(x[2] / x[1] - 1) <= SPRUNG}
    z = app.s.split('\n')
    for i, l in enumerate(z):
        g = re.match(r'\s*\{id:"([^"]+)"', l)
        if g and 'priceNote:' in l:
            if g[1] in bes: l = re.sub(r'(price:)\d+', lambda q: q[1] + str(bes[g[1]]), l, count=1); l = re.sub(r'(priceNote:"[^"]*?)\d\d\.\d\d\.20\d\d', lambda q: q[1] + TAG, l, count=1)
        elif 'data-fix' not in l: l = l.replace(vor, TAG).replace(vorl + f' {y}', f'{HEUTE.day}. {MONATE[HEUTE.month-1]} {HEUTE.year}').replace(vorl, f'{HEUTE.day}. {MONATE[HEUTE.month-1]}')
        z[i] = l
    app.s = '\n'.join(z).replace(m[0], f'PRICE_DATE=new Date("{ISO}T')
    open(APP, 'w', encoding='utf-8').write(app.s); print(f'\nGeschrieben: index.html, Stand {TAG}.')


if __name__ == '__main__': main()

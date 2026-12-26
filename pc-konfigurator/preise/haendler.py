# Angebote bei Reichelt und Office-Partner suchen (robots.txt erlaubt beides). Bitte das Tempo nicht erhöhen.
# Aufruf: python3 haendler.py "MSI MAG B850 Tomahawk Max WiFi" ["nächster Suchbegriff" …]
# Ausgabe: Shop, Preis, lieferbar, Name, Herstellernummer, Link. Nur dasselbe Modell (Herstellernummer!) übernehmen.
import html,re,subprocess,sys,time,urllib.parse as U
def get(u):
    r=subprocess.run(['curl','-sSfL','-m','30','-A','pc-price-check/1.0',u],capture_output=True,text=True,errors='ignore')
    if r.returncode:print(f'Abruf fehlgeschlagen: {u} ({r.stderr.strip()})',file=sys.stderr,flush=True)
    return r.stdout
T=lambda s:re.sub(r'\s+',' ',html.unescape(re.sub(r'<[^>]+>',' ',s))).strip()
def f(r,b,d=''):
    m=re.search(r,b,re.S);return html.unescape(m[1]).strip() if m else d
def office(q):
    for b in re.split(r'<(?:div|article|li)[^>]*class="[^"]*listing-box(?:\s[^"]*)?"',get('https://www.office-partner.de/search?sSearch='+U.quote_plus(q)))[1:]:
        p=f(r'id="product-\d+-price"\s*>\s*([\d.]+,\d\d)',b)
        if p:yield 'Office-Partner',float(p.replace('.','').replace(',','.')),'delivery__status-available' in b,T(f(r'listing-box__product-name">(.*?)</div>',b)),f(r'Herstellernr\.:.*?content">([^<]+)',b),'https://www.office-partner.de'+f(r'listing-box__link" href="([^"]+)"',b)
def reichelt(q):
    for b in re.split(r'<div[^>]*class="[^"]*al_gallery_article(?!_)',get('https://www.reichelt.de/de/de/shop/suche/'+U.quote(q)))[1:]:
        p=f(r'itemprop="price" content="([\d.]+)"',b)
        if p:yield 'Reichelt',float(p),'in den Warenkorb' in b,f(r'itemprop="name" content="([^"]+)"',b),f(r'itemprop="productID" content="([^"]+)"',b),U.urljoin('https://www.reichelt.de',f(r'href="([^"?#]*/produkt/[^"?#]+)"',b))
if __name__=='__main__':
    for q in sys.argv[1:]:
        for shop in (office,reichelt):
            for o in shop(q):print(*o,sep='\t')
        time.sleep(1.5)

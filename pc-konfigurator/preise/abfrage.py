# Tagespreise von hardwaredealz.com (robots.txt erlaubt Produktseiten). Bitte das Tempo nicht erhöhen.
# Aufruf: python3 abfrage.py [Teil-ID …]
import json,re,html,subprocess,time,os,sys
UA='pc-price-check/1.0';H=os.path.dirname(os.path.abspath(__file__));D=os.path.join(__import__('tempfile').gettempdir(),'pcw-preise-'+time.strftime('%Y%m%d'),'');os.makedirs(D,exist_ok=True);dec=json.JSONDecoder()
def get(cat,id):
    f=D+f'{id}.json'
    if os.path.exists(f):return json.load(open(f))
    s=subprocess.run(['curl','-sSfL','-m','30','-A',UA,f'https://www.hardwaredealz.com/hardware/{cat}/x/preisvergleich.{id}'],capture_output=True,text=True,errors='ignore').stdout;time.sleep(.5)
    if '"product":{' not in s:s=html.unescape(s)
    def g(k):
        i=s.find(k)
        try:return dec.raw_decode(s[i+len(k):])[0] if i>=0 else None
        except Exception:return None
    p=g('"product":')
    if not p or p.get('product_id')!=id:return None
    o=[dict(price=x['price'],ship=x.get('shipping'),shop=(x.get('shop_details') or {}).get('name'),date=(x.get('updated_at') or '')[:10]) for x in g('"offers":') or [] if x.get('market')=='de' and x.get('price') and x.get('is_active')]
    d={}
    for a in p.get('attributes') or []:
        at=a.get('attribute') or {};c=(at.get('category') or {}).get('name');d.setdefault(str(c),[]).append(a.get('value') if a.get('value') is not None else at.get('name'))
    r=dict(id=id,name=p['name'],upd=p['updated_at'][:10],offers=sorted(o,key=lambda x:x['price']),alt=p.get('alternate_price'),alturl=p.get('alternate_url'),altst=p.get('alternate_status'),attrs=d)
    json.dump(r,open(f,'w'),ensure_ascii=False);return r
if __name__=='__main__':
    Q=json.load(open(os.path.join(H,'quellen.json')));bad=0
    for k in sys.argv[1:] or Q:
        o=[];miss=[]
        for i in Q[k]['ids']:
            r=get(Q[k]['kat'],i)
            if not r:miss.append(i);continue
            o+=[(x['price'],x['shop']) for x in r['offers'] if not re.search(r'\.(at|ch|pl)$',x['shop'] or '')]
        # Fehlgeschlagener Abruf ist nicht dasselbe wie „kein Angebot“
        if miss:bad+=1;print(f'{k}: Abruf fehlgeschlagen für Produkt {", ".join(map(str,miss))}',file=sys.stderr,flush=True)
        o.sort(key=lambda x:x[0]);print(k,*(o[0] if o else ('Abruf fehlgeschlagen' if miss else 'kein Angebot',)),len(o),sep='\t',flush=True)
    sys.exit(1 if bad else 0)

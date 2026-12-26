/* PC-Werkbank – Oberflächentests (Playwright)
   Aufruf:  node pc-konfigurator/tests/run.js            (prüft pc-konfigurator/index.html)
            node pc-konfigurator/tests/run.js datei.html  (andere Datei)
   Voraussetzung: Node.js und das Paket „playwright“ mit Chromium. */
const {chromium}=require('playwright');
const path=require('path');
const FILE=path.resolve(process.argv[2]||path.join(__dirname,'..','index.html'));
const URL='file://'+FILE;
let pass=0,fail=0;const fails=[];
const ok=(name,cond,info)=>{if(cond){pass++;console.log('  ✓',name);}else{fail++;fails.push(name);console.log('  ✗',name,info!==undefined?'→ '+JSON.stringify(info).slice(0,300):'');}};

(async()=>{
  const b=await chromium.launch();
  const ctx=await b.newContext({viewport:{width:1300,height:1000},acceptDownloads:true});
  const p=await ctx.newPage();
  const errs=[];p.on('pageerror',e=>errs.push(e.message));
  const set=(id,v)=>p.$eval('#sl-'+id,(el,v)=>{el.value=v;el.dispatchEvent(new Event('input',{bubbles:true}));},String(v));
  const picks=()=>p.evaluate(()=>{const st=JSON.parse(localStorage.getItem('pcwerkbank.v1'));return Object.fromEntries(Object.entries(st.picks).map(([k,v])=>[k,v.id]));});
  const problems=()=>p.evaluate(()=>[...document.querySelectorAll('#summary .issues li')].map(l=>l.textContent.replace(/\s+/g,' ')).filter(t=>/^(Konflikt|Achtung)/.test(t)));

  console.log('Start');
  await p.goto(URL);await p.waitForTimeout(400);
  ok('lädt ohne JavaScript-Fehler',errs.length===0,errs);
  ok('Startkonfiguration hat 8 Teile',Object.keys(await picks()).length>=8,await picks());
  ok('Hero zeigt einen Preis',/€/.test(await p.textContent('#heroPrice')));
  ok('Kopfleiste zeigt FPS',/FPS/.test(await p.textContent('#hud')));

  console.log('Ansichten');
  for(const v of ['dash','ov','cmp','su','chk','up','konfig']){await p.click('#tab-'+v);await p.waitForTimeout(250);}
  ok('alle fünf Ansichten ohne Fehler',errs.length===0,errs);

  console.log('Regler-Kombinationen (Budget, Auflösung, Gaming/Kreativ, Größe)');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  const kept0=await p.evaluate(()=>JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks);
  await p.click('#tab-dash');
  await set('quiet',70);await p.waitForTimeout(200);
  const kept1=await p.evaluate(()=>JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks);
  ok('Regler ändern behaltene Teile nicht',Object.keys(kept0).every(c=>kept0[c].src!=='user'||(kept1[c]&&kept1[c].id===kept0[c].id&&kept1[c].src==='user')));
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  if(await p.isEnabled('#slots [data-act=releaseAll]')){await p.click('#slots [data-act=releaseAll]');await p.waitForTimeout(300);}
  await p.click('#tab-dash');
  let combos=0;const bad=[];
  for(const mix of [0,50,100])for(const res of [0,1,3])for(const bud of [8050,1500,2500])for(const size of [0,2]){
    await set('mix',mix);await set('res',res);await set('budget',bud);await set('size',size);await set('quiet',50);await set('ram',1);await set('storage',1);
    combos++;const pr=await problems();if(pr.length)bad.push({mix,res,bud,size,pr});
  }
  ok(`${combos} Kombinationen ohne Konflikt oder Warnung`,bad.length===0,bad.slice(0,3));
  ok('keine JavaScript-Fehler bei den Reglern',errs.length===0,errs);

  console.log('Budget bindend und Behalten');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  if(await p.isEnabled('#slots [data-act=releaseAll]')){await p.click('#slots [data-act=releaseAll]');await p.waitForTimeout(300);}
  const overB=[];
  for(const bud of [900,1300,1800,2600,4000]){await p.fill('#budget',String(bud));await p.waitForTimeout(800);
    const sm=await p.textContent('#summary');if(/drüber/.test(sm))overB.push(bud);}
  ok('Budget wird nie überschritten (900–4000 €)',overB.length===0,overB);
  await p.click('#slots [data-act=keep][data-cat=gpu]');await p.waitForTimeout(200);
  const g1=(await picks()).gpu;
  await p.fill('#budget','2200');await p.waitForTimeout(800);
  const pk=await p.evaluate(()=>JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks);
  ok('behaltenes Teil bleibt bei Budgetänderung',pk.gpu.id===g1&&pk.gpu.src==='user',pk.gpu);
  ok('Leiste zeigt behaltene Teile',/1 von 8/.test(await p.textContent('.slot-bar')));
  await p.click('#slots [data-act=release][data-cat=gpu]');await p.waitForTimeout(300);
  ok('Freigeben macht das Teil wieder automatisch',(await p.evaluate(()=>JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks.gpu.src))==='auto');
  await p.selectOption('#bBasis','alt');await p.selectOption('#bReserve','5');await p.fill('#budget','2500');await p.waitForTimeout(900);
  const hs=await p.textContent('#heroPriceSub');
  ok('Budget für Alternate-Einkauf mit Reserve eingehalten',/bei Alternate/.test(hs)&&/unter Budget 2\.375/.test(hs),hs);
  await p.selectOption('#bBasis','best');await p.selectOption('#bReserve','0');
  await p.fill('#budget','');await p.waitForTimeout(800);

  console.log('Vergleiche');
  await p.click('#tab-dash');await p.waitForTimeout(600);
  ok('Preis-FPS-Diagramm aller Systeme',await p.$$eval('#dSysPlot circle',x=>x.length)>10);
  ok('Ranking zeigt den eigenen PC',(await p.textContent('#dRank')).includes('Dein Selbstbau'));
  const first=await p.$('#dPrebuilt tr[data-presel]');
  if(first){await first.click();await p.waitForTimeout(200);}
  ok('Detailvergleich Fertig-PC',(await p.textContent('#dPreDetail')).includes('Detailvergleich'));
  ok('Spieletabelle mit Upscaling-Schaltern',await p.$$eval('#dApps [data-gups]',x=>x.length)===3);
  await p.click('#tab-cmp');await p.waitForTimeout(250);
  for(const i of [1,2]){await p.locator('[data-cmppick]').nth(i).check();await p.waitForTimeout(150);}
  ok('zwei Teile Seite an Seite',(await p.textContent('#cSide')).includes('2 im Vergleich'));

  console.log('Aufrüst-Berater, Bauanleitung, Einkauf');
  await p.click('#tab-up');await p.waitForTimeout(300);
  await p.selectOption('#upCpu','o-r5-5600');await p.selectOption('#upGpu','o-rtx3060');await p.waitForTimeout(150);
  ok('Aufrüst-Berater empfiehlt Upgrades',await p.$$eval('#upOut tbody tr',x=>x.length)>=3);
  await p.click('#tab-ov');await p.waitForTimeout(300);
  const s1=await p.textContent('#bgStep');await p.click('[data-act=bgNext]');await p.waitForTimeout(100);
  ok('Bauanleitung blättert weiter',s1!==await p.textContent('#bgStep'));
  ok('Bauanleitung hebt Bauteil hervor',await p.$$eval('#bgPc .has-focus',x=>x.length)===1);
  ok('Einkaufsliste mit Geizhals-Links',await p.$$eval('#shopOut a[href*="geizhals"]',x=>x.length)>=8);
  console.log('Zweite SSD');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  await p.click('#slots [data-act=pick][data-cat=ssd2]');await p.click('#plist [data-id=crucial-p310-2]');await p.waitForTimeout(250);
  ok('zweite SSD gewählt',(await picks()).ssd2==='crucial-p310-2');
  await p.click('#slots [data-act=remove][data-cat=ssd2]');await p.waitForTimeout(150);

  console.log('Vergleich: Score, Unterschied, Filter');
  await p.click('#tab-cmp');await p.waitForTimeout(250);
  ok('„Für dich“-Spalte vorhanden',await p.$$eval('th[data-sort="fit"]',x=>x.length)===1);
  ok('Unterschied zu deinem Teil',await p.$$eval('th[data-sort="dprice"]',x=>x.length)===1);
  await p.check('#cQuiet');await p.waitForTimeout(150);const nq=await p.$$eval('#cTable tbody tr',x=>x.length);await p.uncheck('#cQuiet');await p.waitForTimeout(150);
  ok('Filter „nur leise“ wirkt',nq>0&&nq<await p.$$eval('#cTable tbody tr',x=>x.length));
  console.log('PDF');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  await p.click('#hero [data-act="openPdf"]');await p.waitForTimeout(150);
  ok('PDF-Dialog mit 15 Abschnitten',await p.$$eval('[data-pdfsec]',x=>x.length)===15);
  await p.click('[data-act="pdfAll"]');
  try{const [d]=await Promise.all([p.waitForEvent('download',{timeout:60000}),p.click('#pdfGo')]);const fp=await d.path();const sz=require('fs').statSync(fp).size;ok('PDF wird erzeugt ('+Math.round(sz/1024)+' KB)',sz>50000&&sz<3e6,sz);}
  catch(e){ok('PDF wird erzeugt',false,String(e).slice(0,120));}
  await p.click('[data-act="closePdf"]');

  console.log('Sparen & Upgrade, Prüfstand');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  if(await p.isEnabled('#slots [data-act=releaseAll]')){await p.click('#slots [data-act=releaseAll]');await p.waitForTimeout(300);}
  await p.click('#tab-su');await p.waitForTimeout(400);
  ok('Engpass-Analyse mit Messzeilen',await p.$$eval('.eng-r',x=>x.length)>=5);
  ok('Upgrade-Roadmap mit Diagramm',await p.$$eval('.road-ch circle',x=>x.length)>=2);
  const pr0=await p.textContent('#heroPrice');
  await p.$eval('#suSave',el=>{el.value=el.max;el.dispatchEvent(new Event('input',{bubbles:true}));});await p.waitForTimeout(500);
  const nPlan=await p.$$eval('.su-save tbody tr',x=>x.length);
  ok('Spar-Planer schlägt Tausche vor',nPlan>=1,nPlan);
  ok('Spar-Regler bleibt auf dem Höchstwert',await p.$eval('#suSave',el=>+el.value===+el.max&&+el.max>0));
  const suPrice=()=>p.$eval('.su-tbl.wi tbody tr:nth-child(2) td:nth-child(2)',x=>x.textContent);
  const planPrice=await p.$eval('.su-save .su-kpis>div:nth-child(2) b',x=>x.textContent);
  const before=await p.evaluate(()=>Object.values(JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks).map(v=>v.id).join());
  await p.click('[data-act=suSaveAll]');await p.waitForTimeout(400);
  const after=await p.evaluate(()=>Object.values(JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks).map(v=>v.id).join());
  ok('Spar-Plan wird übernommen',before!==after);
  ok('Preis nach Übernahme wie angekündigt',planPrice===await suPrice(),[planPrice,await suPrice()]);
  const wi0=await p.$eval('#wiPart',x=>x.value);await p.click('[data-act=wiStep][data-d="1"]');await p.waitForTimeout(300);
  ok('Was-wäre-wenn blättert und vergleicht',(await p.$eval('#wiPart',x=>x.value))!==wi0&&await p.$$eval('.su-tbl.wi tbody tr',x=>x.length)>=6);
  await p.selectOption('#wiCat','psu');await p.waitForTimeout(300);
  ok('Was-wäre-wenn: Kategorie wechseln',(await p.textContent('.su-what')).includes('Netzteil'));
  await p.click('#tab-dash');await p.waitForTimeout(500);
  {const n=()=>p.$$eval('#dPrebuilt tbody tr',x=>x.length),a=await n();await p.click('#dPrebuilt [data-devf=nov]');await p.waitForTimeout(400);const b=await n();await p.click('#dPrebuilt [data-devf=nov]');await p.waitForTimeout(400);ok('Geräte ohne bestätigten Preis sind ausgeblendet und einblendbar',b>a&&await n()===a,a+' / '+b);}
  await p.click('#tab-chk');await p.waitForTimeout(400);
  ok('Prüfstand mit Zählern und Grenzen',await p.$$eval('.ck',x=>x.length)===4&&await p.$$eval('.lim dt',x=>x.length)>=6);
  await p.click('.ck.info');await p.waitForTimeout(200);
  ok('Prüfstand nennt die geprüften Preisquellen',await p.$$eval('#srcCard tbody tr',x=>x.length===10&&x.every(r=>/[1-9]/.test(r.lastElementChild.textContent))));
  ok('Prüfstand-Filter wirkt',(await p.textContent('.chk-list h2')).includes('Hinweise'));
  const j=await p.$('.pt [data-act=jump]');if(j){await j.click();await p.waitForTimeout(600);}
  ok('Sprung zum Teil öffnet den Konfigurator',!j||await p.isVisible('#viewKonfig'));

  console.log('Speichern und Code');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  await p.click('#hero [data-act="openSave"]');await p.waitForTimeout(200);
  ok('Speichern-Dialog öffnet',await p.isVisible('#saveDlg'));
  await p.keyboard.press('Escape');
  await p.selectOption('#bBasis','alt');await p.selectOption('#bReserve','5');await p.waitForTimeout(300);
  await p.evaluate(()=>Object.defineProperty(navigator,'clipboard',{value:{writeText:()=>Promise.reject(new Error('gesperrt'))},configurable:true}));
  await p.click('#hero [data-act="shareLink"]');await p.waitForTimeout(200);
  ok('Link ohne Zwischenablage sichtbar zum Kopieren',await p.isVisible('#heroFallback'));
  const link=await p.inputValue('#heroFallback');
  const p2=await (await b.newContext()).newPage();p2.on('pageerror',e=>errs.push(e.message));await p2.goto(link);await p2.waitForTimeout(500);
  ok('Link überträgt Budget-Grundlage und Reserve',await p2.inputValue('#bBasis')==='alt'&&await p2.inputValue('#bReserve')==='5');

  const code=o=>'#cfg='+encodeURIComponent('PCW1:'+Buffer.from(JSON.stringify(Object.assign({v:1,r:{},f:'gaming',b:null,a:true},o))).toString('base64'));
  const p3=await (await b.newContext()).newPage();p3.on('pageerror',e=>errs.push(e.message));
  await p3.goto(URL+code({p:{constructor:'u:name',cpu:'u:r5-7600'},r:{size:'constructor'}}));await p3.waitForTimeout(500);
  ok('Fehlerhafter Link macht nichts kaputt',!/NaN/.test(await p3.textContent('#heroPrice'))&&await p3.$$eval('#dSliders .sl',x=>x.length)===8);
  await p3.evaluate(()=>{const o=Storage.prototype.setItem;Storage.prototype.setItem=function(k,v){if(k==='pcwerkbank.saves')throw new Error('voll');return o.call(this,k,v);};});
  await p3.evaluate(h=>{location.hash=h;},code({p:{cpu:'u:r7-9800x3d',ram:'u:gs-2x48-6000'}}));await p3.waitForTimeout(700);
  ok('Fehlgeschlagene Sicherung wird gemeldet, alter Code steht bereit',/nicht im Browser sichern/.test(await p3.textContent('#heroToast'))&&/^PCW1:/.test(await p3.inputValue('#heroFallback')));
  await p3.click('#tab-chk');await p3.waitForTimeout(300);
  ok('Ersatz für auslaufenden RAM hat mindestens gleich viel Speicher',await p3.$$eval('.pt [data-act=take][data-cat=ram]',x=>x.length>0&&x.every(b=>/(96|128) GB/.test(b.textContent))),await p3.$$eval('.pt [data-act=take][data-cat=ram]',x=>x.map(b=>b.textContent)));
  await p3.click('#tab-konfig');await p3.fill('#budget','6000');await p3.waitForTimeout(700);await p3.click('#slots [data-act=releaseAll]');await p3.fill('#budget','1500');await p3.waitForTimeout(700);
  await p3.click('#tab-su');await p3.waitForTimeout(300);
  ok('Roadmap nennt das Budget als Grenze',/Budget ausgeschöpft/.test(await p3.textContent('.su-road')));

  console.log('Büro-Profil und Preis-Herkunft');
  await p.click('#tab-konfig');await p.waitForTimeout(200);
  if(await p.isEnabled('#slots [data-act=releaseAll]')){await p.click('#slots [data-act=releaseAll]');await p.waitForTimeout(300);}
  await p.click('#profileSeg [data-profile=office]');await p.waitForTimeout(300);await p.fill('#budget','2500');await p.waitForTimeout(800);
  const of=await picks();ok('Büro-PC ohne Grafikkarte trotz hohem Budget',of.gpu==='none',of);
  ok('jedes Teil nennt seine Preis-Herkunft',await p.$$eval('#slots .slot .links',x=>x.length>=5&&x.every(l=>/Preis (geprüft|nicht bestätigt)/i.test(l.textContent))));

  console.log('Handy (390 px)');
  const m=await b.newPage({viewport:{width:390,height:844}});m.on('pageerror',e=>errs.push(e.message));
  await m.goto(URL);await m.waitForTimeout(400);
  const widths=[];for(const v of ['konfig','dash','ov','cmp','su','chk','up']){await m.click('#tab-'+v);await m.waitForTimeout(300);widths.push(await m.evaluate(()=>document.documentElement.scrollWidth));}
  ok('kein horizontales Scrollen in allen Ansichten',widths.every(w=>w<=390),widths);

  ok('insgesamt keine JavaScript-Fehler',errs.length===0,errs);
  await b.close();
  console.log(`\n${pass} bestanden, ${fail} fehlgeschlagen`);
  if(fail){console.log('Fehlgeschlagen:',fails.join(' | '));process.exit(1);}
})().catch(e=>{console.error(e);process.exit(1);});

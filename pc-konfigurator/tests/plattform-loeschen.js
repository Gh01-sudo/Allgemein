// Plattformwahl AMD/Intel, Alles löschen, Daten und Fakten. Aufruf: node pc-konfigurator/tests/plattform-loeschen.js
const {chromium}=require('playwright'),path=require('path');
const URL='file://'+path.join(__dirname,'../index.html');
let pass=0,fail=0;const ok=(n,c,i)=>{c?pass++:fail++;console.log((c?'  ✓ ':'  ✗ ')+n+(c?'':' → '+JSON.stringify(i||'').slice(0,400)));};
(async()=>{
  const b=await chromium.launch(),errs=[];
  const neu=async()=>{const c=await b.newContext({viewport:{width:1300,height:950}}),p=await c.newPage();p.on('pageerror',e=>errs.push(e.message));await p.goto(URL);await p.waitForTimeout(700);
    p.st=()=>p.evaluate(()=>JSON.parse(localStorage.getItem('pcwerkbank.v1')));p.marke=async()=>/^(r\d|r9)-/.test((await p.st()).picks.cpu.id)?'AMD':'Intel';
    p.konflikt=()=>p.evaluate(()=>[...document.querySelectorAll('#summary .issues li')].map(x=>x.textContent).filter(t=>/^\s*Konflikt/.test(t)));return p;};
  await Promise.all([(async()=>{
    const p=await neu(),a=await p.st();
    ok('Vergleich nennt beide Plattformen',/AMD/.test(await p.innerText('#platOut'))&&await p.locator('.plat-c').count()===2);
    ok('Vergleich verändert die Auswahl nicht',JSON.stringify((await p.st()).picks)===JSON.stringify(a.picks));
    ok('Daten und Fakten haben vier Gruppen ohne kaputte Werte',await p.locator('#kFacts h3').count()===4&&!/NaN|undefined|Infinity|null/.test(await p.innerText('#kFacts')),await p.innerText('#kFacts'));
    await p.click('#platSeg [data-v=Intel]');await p.waitForTimeout(700);const i=await p.st();
    ok('Intel: Prozessor und Mainboard gewechselt, Rest unverändert',await p.marke()==='Intel'&&i.picks.board.id!==a.picks.board.id&&Object.keys(a.picks).every(c=>c==='cpu'||c==='board'||i.picks[c]&&i.picks[c].id===a.picks[c].id),i.picks);
    ok('Intel: kein Konflikt',!(await p.konflikt()).length,await p.konflikt());
    ok('Hinweis nennt ersetzte behaltene Teile',/Ersetzt, obwohl behalten/.test(await p.innerText('#undoBar')));
    await p.reload();await p.waitForTimeout(600);ok('Plattform bleibt nach dem Neuladen',(await p.st()).plat==='Intel'&&await p.marke()==='Intel');
    await p.click('#slots [data-act=pick][data-cat=cpu]');await p.waitForTimeout(300);
    ok('Teileauswahl blendet die andere Plattform aus',!/AMD Ryzen/.test(await p.evaluate(()=>[...document.querySelectorAll('#plist .opt')].map(x=>x.textContent).join()))&&/anderen Plattform ausgeblendet/.test(await p.innerText('#plist')));
    await p.uncheck('#pCompat');await p.waitForTimeout(200);await p.locator('#plist .opt',{hasText:'Ryzen 7 9800X3D'}).first().click();await p.waitForTimeout(600);
    ok('von Hand gewähltes AMD-Teil stellt die Plattform um',(await p.st()).plat==='AMD'&&!(await p.konflikt()).length,[(await p.st()).plat,await p.konflikt()]);
  })(),(async()=>{
    const p=await neu(),a=await p.st();
    await p.click('#platSeg [data-v=Intel]');await p.waitForTimeout(600);await p.click('[data-act=undoBar]');await p.waitForTimeout(400);
    ok('Plattformwechsel lässt sich rückgängig machen',JSON.stringify((await p.st()).picks)===JSON.stringify(a.picks));
    await p.evaluate(()=>{localStorage.setItem('pcwerkbank.saves','[{"id":"x","name":"Test","saved":"heute","picks":{}}]');});
    await p.click('.controls [data-act=openClear]');await p.waitForTimeout(150);
    ok('Löschen zeigt, was betroffen ist',/8 Teile/.test(await p.innerText('#clrParts'))&&/1 gespeichert/.test(await p.innerText('#clrSaves'))&&!(await p.isChecked('[data-clr=saves]')));
    await p.keyboard.press('Escape');ok('Abbrechen löscht nichts',Object.keys((await p.st()).picks).length===8&&await p.isHidden('#clearDlg'));
    await p.click('.controls [data-act=openClear]');await p.click('[data-act=clrAll]');await p.click('#clearGo');await p.waitForTimeout(400);
    const c=await p.st(),sv=()=>p.evaluate(()=>localStorage.getItem('pcwerkbank.saves'));
    ok('Alles gelöscht',!Object.keys(c.picks).length&&c.budget===null&&c.plat==='any'&&await sv()===null,c);
    await p.click('[data-act=undoBar]');await p.waitForTimeout(400);ok('Rückgängig stellt Teile und Gespeichertes wieder her',JSON.stringify((await p.st()).picks)===JSON.stringify(a.picks)&&/Test/.test(await sv()));
    await p.click('.controls [data-act=openClear]');await p.click('#clearGo');await p.waitForTimeout(300);
    for(const v of ['dash','ov','cmp','su','chk','up','konfig']){await p.click('#tab-'+v);await p.waitForTimeout(150);}
    ok('alle Ansichten laufen auch ohne Teile',!errs.length,errs);
    await p.reload();await p.waitForTimeout(500);ok('bleibt nach dem Neuladen leer',!Object.keys((await p.st()).picks).length);
    await p.click('.empty-start [data-act=buildSelf]');await p.waitForTimeout(300);ok('Selbst auswählen öffnet die Teileliste ohne Automatik',await p.isVisible('#picker')&&!(await p.st()).auto);
    await p.locator('#plist .opt').first().click();await p.waitForTimeout(300);ok('ohne Automatik wird nichts ergänzt',Object.keys((await p.st()).picks).length===1);
  })(),(async()=>{
    const p=await neu();
    await p.click('#platSeg [data-v=Intel]');await p.waitForTimeout(600);
    await p.click('#hero [data-act="openSave"]');await p.fill('#saveName','Neu');await p.click('#saveForm [type=submit]');await p.keyboard.press('Escape');await p.click('[data-act=undoBar]');await p.waitForTimeout(400);
    ok('Rückgängig löscht keine inzwischen gespeicherte Konfiguration',/"Neu"/.test(await p.evaluate(()=>localStorage.getItem('pcwerkbank.saves'))||''));
    await p.click('#platSeg [data-v=Intel]');await p.waitForTimeout(500);const da=await p.isVisible('#undoBar');await p.click('#slots [data-act=keep]');await p.waitForTimeout(300);
    ok('Rückgängig verschwindet, sobald danach etwas geändert wird',da&&!await p.isVisible('#undoBar'),da);
    await p.evaluate(()=>{const s=JSON.parse(localStorage.getItem('pcwerkbank.v1'));s.auto=false;s.plat='any';s.picks={board:{id:'msi-b860-gp',src:'user'}};localStorage.setItem('pcwerkbank.v1',JSON.stringify(s));});
    await p.reload();await p.waitForTimeout(700);await p.click('#platOut [data-act=buildPlat][data-v=AMD]');await p.waitForTimeout(600);
    ok('„Auf AMD setzen“ ersetzt ein behaltenes Intel-Mainboard',(await p.st()).plat==='AMD'&&await p.marke()==='AMD'&&!(await p.konflikt()).length&&/Ersetzt, obwohl behalten/.test(await p.innerText('#undoBar')),await p.st());
  })(),...['AMD','Intel'].map(async m=>{
    const p=await neu();await p.click('.controls [data-act=openClear]');await p.click('#clearGo');await p.waitForTimeout(200);await p.click(`.empty-start [data-v=${m}]`);await p.waitForTimeout(500);
    const bad=[];for(const prof of ['gaming','office','creator']){await p.click('#prof-'+prof);for(const bud of [900,1300,2200,4000]){await p.fill('#budget',String(bud));await p.waitForTimeout(1000);
      const s=await p.st(),t=await p.innerText('#summary');if(await p.marke()!==m||(await p.konflikt()).length||/drüber/.test(t))bad.push([prof,bud,s.picks.cpu.id,await p.konflikt(),/drüber/.test(t)]);}}
    ok(m+': 3 Einsätze × 4 Budgets, immer die richtige Marke, ohne Konflikt, im Budget',!bad.length,bad);
  })]);
  ok('keine JavaScript-Fehler',!errs.length,errs);
  await b.close();console.log(`\n${pass} bestanden, ${fail} fehlgeschlagen`);process.exit(fail?1:0);
})().catch(e=>{console.error(e);process.exit(1);});

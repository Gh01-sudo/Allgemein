/* Prüft „Besser“ und „Günstiger“: an jedem Teil, in der Teileauswahl, beim Übernehmen, mit und ohne Budget; dazu die Roadmap.
   Aufruf: node pc-konfigurator/tests/alternativen.js */
const {chromium}=require('playwright'),path=require('path');
const URL='file://'+path.join(__dirname,'../index.html');
let pass=0,fail=0;const ok=(n,c,i)=>{c?pass++:fail++;console.log((c?'  ✓ ':'  ✗ ')+n+(c?'':' → '+JSON.stringify(i||'').slice(0,400)));};
const zahl=t=>+t.replace(/[^\d]/g,'');
(async()=>{
  const b=await chromium.launch(),errs=[];
  const neu=async(w=1300)=>{const c=await b.newContext({viewport:{width:w,height:950}}),p=await c.newPage();p.on('pageerror',e=>errs.push(e.message));await p.goto(URL);await p.waitForTimeout(700);
    p.st=()=>p.evaluate(()=>JSON.parse(localStorage.getItem('pcwerkbank.v1')));
    p.konflikt=()=>p.evaluate(()=>[...document.querySelectorAll('#summary .issues li')].map(x=>x.textContent).filter(t=>/^\s*Konflikt/.test(t)));
    p.reihen=()=>p.evaluate(()=>[...document.querySelectorAll('.alts')].map(a=>({cat:(a.querySelector('[data-cat]')||{dataset:{}}).dataset.cat,r:[...a.querySelectorAll('.up-tip')].map(t=>t.innerText.replace(/\s+/g,' '))})));return p;};
  await Promise.all([(async()=>{
    const p=await neu(),R=await p.reihen(),n=await p.evaluate(()=>Object.keys(JSON.parse(localStorage.getItem('pcwerkbank.v1')).picks).length);
    ok('Jedes gewählte Teil hat beide Zeilen',R.length===n&&R.every(x=>x.r.length===2&&/^besser/i.test(x.r[0])&&/^günstiger/i.test(x.r[1])),[n,R]);
    ok('Jede Zeile nennt ein Teil mit Preisunterschied oder einen Grund',R.every(x=>x.r.every(t=>/€/.test(t)||/schon das|Kostet nichts/.test(t))),R);
    ok('Günstiger ist immer billiger',R.every(x=>!/Übernehmen/.test(x.r[1])||/−[\d.]+ €/.test(x.r[1])),R.map(x=>x.r[1]));
    ok('Keine kaputten Werte',!/NaN|undefined|Infinity/.test(JSON.stringify(R)));
    const cats=[...new Set(R.map(x=>x.cat).filter(Boolean))],bad=[];
    for(const k of [0,1])for(const c of cats){await p.evaluate(()=>{});const vor=await p.st(),pv=zahl(await p.innerText('#heroPrice'));
      const h=await p.evaluateHandle(([c,k])=>[...document.querySelectorAll('.alts')].map(a=>a.querySelectorAll('.up-tip')[k].querySelector(`[data-act=take][data-cat="${c}"]`)).find(Boolean),[c,k]);const el=h.asElement();if(!el)continue;
      const id=await el.getAttribute('data-id');await el.click();await p.waitForTimeout(800);const s=await p.st(),pn=zahl(await p.innerText('#heroPrice'));
      if(!s.picks[c]||s.picks[c].id!==id)bad.push('nicht übernommen '+c+' '+id);if(k&&pn>=pv&&!/Budget/.test(await p.innerText('#heroPrice')))bad.push('nicht billiger '+c+' '+pv+' → '+pn);
      if(Object.keys(vor.picks).some(x=>x!==c&&s.picks[x]&&s.picks[x].id!==vor.picks[x].id))bad.push('anderes Teil geändert '+c);const f=await p.konflikt();if(f.length)bad.push(c+' '+f[0]);}
    ok('Übernehmen: für '+cats.length+' Teile besser und günstiger, ohne Konflikt, nur dieses Teil',!bad.length,bad);
  })(),(async()=>{
    const p=await neu(),bad=[];
    for(const c of ['cpu','gpu','board','ram','ssd','psu','case','cooler']){await p.click(`#slots [data-act=pick][data-cat=${c}]`);await p.waitForTimeout(200);const t=await p.innerText('#plist');
      if(!/Bessere Wahl/i.test(t)||!/Günstigere Wahl/i.test(t))bad.push(c);await p.keyboard.press('Escape');await p.waitForTimeout(80);}
    ok('Teileauswahl zeigt bei allen acht Kernteilen beide Kästen',!bad.length,bad);
    await p.click('#slots [data-act=releaseAll]');await p.fill('#budget','1500');await p.waitForTimeout(900);const R=await p.reihen();
    ok('Mit Budget: teurere Vorschläge nennen die Überschreitung',R.some(x=>/über deinem Budget/.test(x.r[0])),R.map(x=>x.r[0]));
    ok('Mit Budget: günstigere Vorschläge ohne diesen Hinweis',!R.some(x=>/über deinem Budget/.test(x.r[1])));
    /* Bei Alternate kann ein sonst billigeres Teil teurer sein: dann muss die Überschreitung auch bei „Günstiger“ stehen */
    await p.selectOption('#bBasis','alt');const st=[];
    for(const v of ['1300','1600','2000','2600']){await p.fill('#budget',v);await p.waitForTimeout(900);
      const drin=await p.evaluate(()=>/über (deinem|dem) Budget/.test(document.querySelector('#summary').innerText));if(drin)continue;
      const ziele=await p.evaluate(()=>[...document.querySelectorAll('.alts')].map(a=>{const t=a.querySelectorAll('.up-tip')[1],k=t.querySelector('[data-act=take]');return k&&{c:k.dataset.cat,id:k.dataset.id,h:/über deinem Budget/.test(t.innerText)};}).filter(Boolean));
      st.push(...ziele.map(z=>[v,z.c,z.id,z.h]));}
    ok('Budget bei Alternate: „Günstiger“ nennt eine Überschreitung',st.some(x=>x[3]),st);
  })(),(async()=>{
    const p=await neu(390);ok('Handy: kein seitliches Scrollen',await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));
    await p.click('#slots [data-act=releaseAll]');const bad=[];
    for(const v of ['1000','1500','2200','3000']){await p.click('#tab-konfig');await p.fill('#budget',v);await p.waitForTimeout(800);await p.click('#tab-su');await p.waitForTimeout(250);const t=await p.textContent('.su-road');if(/am oberen Ende/.test(t))bad.push(v);}
    ok('Roadmap behauptet bei kleinen Budgets nicht, das obere Ende sei erreicht',!bad.length,bad);
  })()]);
  ok('keine JavaScript-Fehler',!errs.length,errs);
  await b.close();console.log(`\n${pass} bestanden, ${fail} fehlgeschlagen`);process.exit(fail?1:0);
})().catch(e=>{console.error(e);process.exit(1);});

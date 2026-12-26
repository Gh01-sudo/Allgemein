// Regressionstests zu Preisen, Vergleichen und Gehäuseplatz. Aufruf: node pc-konfigurator/tests/preise-vergleich.js
const {chromium}=require('playwright'),fs=require('fs'),path=require('path');
let pass=0,fail=0;const ok=(n,c,i)=>{c?pass++:fail++;console.log((c?'  ✓ ':'  ✗ ')+n+(c?'':' → '+JSON.stringify(i)));};
(async()=>{
  const src=fs.readFileSync(path.join(__dirname,'../index.html'),'utf8'),i=src.lastIndexOf('})();\n</script>');
  const html=src.slice(0,i)+'window.__t={state,DB,ALT,SRC,PREBUILT,get,resolve,render,gpuRoom,osPrice,periSum,winAdd,systemsList,upgradeSteps,checkAll,signEur,budgetSum,budgetCap,devF};\n'+src.slice(i);
  const b=await chromium.launch(),p=await b.newPage({viewport:{width:1300,height:950}}),errs=[];p.on('pageerror',e=>errs.push(e.message));
  await p.route('http://werkbank.test/',r=>r.fulfill({contentType:'text/html; charset=utf-8',body:html}));await p.goto('http://werkbank.test/');await p.waitForTimeout(400);
  const T=(f,a)=>p.evaluate(f,a);

  let r=await T(()=>{const t=__t;return Object.values(t.DB).flat().filter(x=>{const a=t.ALT[x.id];return a&&a[2]&&x.chk&&!x.generic&&a[0]<x.price&&a[0]>=x.price*.85;}).map(x=>x.id);});
  ok('kein geprüfter Bestpreis über einem lieferbaren Alternate-Preis (außer Ausreißern)',r.length===0,r);

  r=await T(()=>{const t=__t,q=t.resolve(t.state.picks),g=n=>t.get('os',n);const linux=t.DB.os.find(x=>x.ed==='Linux');
    const a=Object.assign({},q,{os:linux}),x=t.PREBUILT.find(x=>x.noOs&&x.chk);const L=t.systemsList(a,1000);
    return {linux:L.find(y=>y.id===x.id).price-x.price,ohne:t.systemsList(Object.assign({},q,{os:null}),1000).find(y=>y.id===x.id).price-x.price,win:g('win11-pro').price,
      peri:t.systemsList(Object.assign({},q,{os:linux,monitor:t.DB.monitor[0],kbm:null}),1000)[0].price-1000+t.DB.monitor[0].price};});
  ok('PCs ohne System werden mit dem gewählten Betriebssystem gerechnet',r.linux===0&&r.ohne===r.win,r);
  ok('Monitor zählt im Vergleich mit Fertig-PCs nicht mit',Math.abs(r.peri)<.01,r);

  // Filter „günstiger als deiner“
  await p.click('#tab-dash');await p.waitForTimeout(400);await p.click('#dPrebuilt [data-devf="pre"][data-v="cheaper"]');await p.waitForTimeout(400);
  r=await T(()=>{const t=__t,q=t.resolve(t.state.picks),L=t.systemsList(q,Object.values(q).reduce((s,x)=>s+(x&&x.price||0),0));const me=L[0].price;
    const names=[...document.querySelectorAll('#dPrebuilt tbody tr:not(.me) td:first-child b')].map(x=>x.textContent);const want=L.filter(x=>x.kind==='pre'&&x.price<=me).map(x=>x.name);
    const teurer=L.filter(x=>x.kind==='pre'&&x.price>me).map(x=>x.name);return {n:names.length,want:want.length,falsch:names.filter(n=>teurer.includes(n)&&!want.includes(n))};});
  ok('„günstiger als deiner“ zeigt nur wirklich günstigere PCs',r.n>0&&r.n===r.want&&!r.falsch.length,r);

  // Gehäuseplatz mit Radiator in der Front
  await p.click('#tab-konfig');
  r=await T(()=>{const t=__t;let c,k;for(c of t.DB['case'].filter(x=>x.radFrontOnly&&x.gpuFrontRad)){k=t.DB.cooler.find(x=>x.kind==='aio'&&c.radFrontOnly.includes(x.rad));if(k)break;}
    if(!k)return null;const g=t.DB.gpu.filter(x=>!x.generic&&!x.none&&x.len).sort((a,b)=>Math.abs(a.len-(c.gpuFrontRad+10))-Math.abs(b.len-(c.gpuFrontRad+10)))[0];
    Object.assign(t.state.picks,{'case':{id:c.id},cooler:{id:k.id},gpu:{id:g.id}});t.render();return {max:c.gpuFrontRad,voll:c.gpu,len:g.len,room:t.gpuRoom(c,k),air:t.gpuRoom(c,t.DB.cooler.find(x=>x.kind!=='aio'))};});
  ok('Front-Radiator verkürzt den Platz für die Grafikkarte',r&&r.room===r.max&&r.air===r.voll&&r.max<r.voll,r);
  await p.waitForTimeout(300);const body=await T(()=>document.body.textContent);
  ok('Kennzahl „GPU-Platz“ rechnet mit dem Radiator',body.includes(`GPU-Platz +${Math.max(0,r.max-r.len)} mm`),r);
  ok('Zeichnung rechnet mit dem Radiator',body.includes(`Platz bis ${r.max} mm`)&&!body.includes(`Platz bis ${r.voll} mm`),r);
  await p.click('#tab-cmp');await p.waitForTimeout(300);await p.locator('#cChips button',{hasText:'Grafikkarte'}).click();await p.waitForTimeout(500);
  const own=await T(()=>{const t=__t,g=t.get('gpu',t.state.picks.gpu.id);return [...document.querySelectorAll('#cTable tr')].filter(x=>x.textContent.includes(g.name)).map(x=>x.textContent.replace(/\s+/g,' ')).join(' # ');});
  const w=r.max-r.len;ok('Teilevergleich „Platz im Gehäuse“ rechnet mit dem Radiator',w>=0?own.includes('+'+w+' mm'):own.includes('passt nicht'),{w,own:own.slice(0,300)});

  // Vorzeichen und Budget
  r=await T(()=>[__t.signEur(5),__t.signEur(-5),__t.signEur(0)]);ok('Preisunterschiede mit richtigem Vorzeichen',/^\+5/.test(r[0])&&/^−5/.test(r[1])&&/^±0/.test(r[2]),r);
  ok('nirgends „+-“ im Quelltext der Ausgabe',!(await T(()=>/\+[-−]\d/.test(document.body.textContent))));
  r=await T(()=>{const t=__t,q=t.resolve(t.state.picks);t.state.budget=Math.ceil(t.budgetSum(q))+20;const cap=t.budgetCap(),s=t.budgetSum(q);return {cap,s,zuTeuer:t.upgradeSteps(q).filter(x=>s+x.d>cap+1).map(x=>x.o.name+' '+x.d)};});
  ok('Upgrades sprengen das Budget nicht',!r.zuTeuer.length,r);
  r=await T(()=>{const n={};document.querySelectorAll('svg [id^=pv]').forEach(x=>n[x.id]=(n[x.id]||0)+1);return Object.entries(n).filter(x=>x[1]>1);});ok('SVG-IDs der Zeichnungen sind eindeutig',!r.length,r);
  ok('keine JavaScript-Fehler',!errs.length,errs);
  await b.close();console.log(`\n${pass} bestanden, ${fail} fehlgeschlagen`);process.exit(fail?1:0);
})().catch(e=>{console.error(e);process.exit(1);});

// Prüft die Anbindung des Gyms: welche Station das Männchen zu welcher Übung nimmt.
const {chromium}=require('playwright');const serve=require('./server.cjs');
(async()=>{const s=await serve(0);const b=await chromium.launch();const c=await b.newContext({viewport:{width:360,height:780},deviceScaleFactor:1,hasTouch:true,isMobile:true});const p=await c.newPage();p.on('console',m=>console.log('Konsole',m.text()));p.on('pageerror',e=>console.log('Fehler',e.message));await p.goto(`http://localhost:${s.address().port}/`);await p.waitForSelector('.screen');
const click=q=>p.evaluate(q=>document.querySelector(q).click(),q);await click('[data-a=ichbinimgym]');let last='';
await p.evaluate(()=>{window.n=0;const f=()=>{window.n++;requestAnimationFrame(f)};f()});
const until=async ms=>{const t0=Date.now(),n0=await p.evaluate(()=>window.n);while(Date.now()-t0<ms){const t=await p.evaluate(()=>document.getElementById('station')?.textContent);if(t!==last){last=t;console.log('  ',((Date.now()-t0)/1000).toFixed(1)+' s',t)}await p.waitForTimeout(200)}console.log('   Bilder/s',((await p.evaluate(()=>window.n)-n0)/ms*1000).toFixed(0))};
for(const k of [0,1,2,3]){await click('#nav [data-v=training]');if(k)await p.evaluate(()=>document.querySelectorAll('.v-training .ukopf [data-a=uebung]')[1].click());console.log(await p.evaluate(()=>document.querySelector('.v-training .t').textContent));await click('#nav [data-v=gym]');await until(16000)}
await b.close();s.close()})();

// Integration test: launch a disposable FloatingMic profile with --settings
// and WebView2 remote debugging on loopback. Never use a personal profile.
import assert from 'node:assert/strict';
const port=Number(process.argv[2]);
assert.ok(port>0 && port<65536,'Pass a test WebView2 port');
const pages=async()=>await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
async function page(suffix) {
  const target=(await pages()).find(p=>p.url.endsWith(suffix));
  assert.ok(target,suffix);
  const ws=new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((resolve,reject)=>{ws.onopen=resolve;ws.onerror=reject;});
  let id=0;
  function send(method,params={}) {
    return new Promise((resolve,reject)=>{
      const message=++id;
      ws.onmessage=e=>{
        const data=JSON.parse(e.data);
        if(data.id!==message)return;
        if(data.error || data.result.exceptionDetails) reject(Error(JSON.stringify(data)));
        else resolve(data.result);
      };
      ws.send(JSON.stringify({id:message,method,params}));
    });
  }
  const run=async expression=>(await send('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true})).result.value;
  const theme=value=>send('Emulation.setEmulatedMedia',{features:[{name:'prefers-color-scheme',value}]});
  return {run,theme,close:()=>ws.close()};
}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const settings=await page('settings.html'),engine=await page('renderer.html');
const {run}=settings;
const {modelLang,uiLang}=await run('floatingMic.getSettings()');
const key=k=>`document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key:'${k}',bubbles:true,cancelable:true}))`;
try {
  await run(`speechTab.click();managePacks.parentElement.open=true;packSearch.value='';packSearch.dispatchEvent(new Event('input'))`);
  await wait(420);
  for(const lang of ['en','fa']) for(const theme of ['light','dark']) {
    await settings.theme(theme);
    await run(`floatingMic.updateSettings({uiLang:'${lang}',modelLang:'fa'})`);
    await run(`modelLang.click()`);
    await wait(175);
    const info=await run(`(()=>{const p=document.querySelector('[role=listbox]');return [document.documentElement.dir,getComputedStyle(p).backgroundColor,document.activeElement.dataset.value,p.querySelectorAll('[aria-selected=true]').length,modelLang.getAttribute('aria-expanded')];})()`);
    assert.deepEqual(info,[lang==='fa'?'rtl':'ltr',theme==='light'?'rgb(255, 255, 255)':'rgb(32, 32, 32)','fa',1,'true']);
    await run(`${key('ArrowDown')};${key('Enter')}`);
    await wait(140);
    assert.equal(await run(`floatingMic.getSettings().then(s=>s.modelLang)`),'en');
    assert.equal(await run(`document.activeElement===modelLang && modelLang.value==='en'`),true);
    await run('packList.click()');await wait(170);
    assert.equal(await run(`(()=>{const p=document.querySelector('[role=listbox]'),r=p.getBoundingClientRect();return p.children.length===38&&p.scrollHeight>p.clientHeight&&r.top>=0&&r.bottom<=innerHeight&&p.clientHeight<=320})()`),true);
    await run(`${key('End')};${key('Escape')}`);await wait(120);
    assert.equal(await run(`packList.getAttribute('aria-expanded')`),'false');
    await run(`modelLang.click();document.body.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true}))`);
    assert.equal(await run(`modelLang.getAttribute('aria-expanded')`),'false');
    await wait(120);
    await engine.run('floatingMic.showMenu()');await wait(650);
    const tray=await page('about:blank');
    try {
      await tray.theme(theme);
      const result=await tray.run(`[document.documentElement.dir,document.querySelectorAll('[role=menuitem]').length,document.activeElement.dataset.value,document.visibilityState]`);
      assert.deepEqual(result,[info[0],7,'toggle','visible']);
      await tray.run(key('ArrowDown'));
      assert.equal(await tray.run('document.activeElement.dataset.value'),'settings');
      await tray.run(key('Escape'));await wait(180);
      assert.equal(await tray.run('document.querySelectorAll("[role=menu]").length'),0);
    }finally{tray.close();}
    console.log(lang,theme,'OK');
  }
} finally {
  await run(`floatingMic.updateSettings(${JSON.stringify({uiLang,modelLang})})`);
  settings.close();engine.close();
}

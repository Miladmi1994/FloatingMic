(() => {
  if (location.origin !== 'https://floatingmic.local' || window !== top) return;
  const pending = new Map(), events = new Map();
  let sequence = 0;
  function call(cmd, data = null) {
    return new Promise((resolve, reject) => {
      const id = ++sequence;
      pending.set(id, {resolve, reject});
      window.ipc.postMessage(JSON.stringify({id, cmd, data}));
    });
  }
  window.fmReceive = ({id, event, data, error}) => {
    if (event) return events.get(event)?.(data);
    const p = pending.get(id);
    pending.delete(id);
    if (error) p?.reject(new Error(error)); else p?.resolve(data);
  };
  const api = {
    compact: true,
    async readAsset(name) {
      if (name.endsWith('.tzf') && name !== 'fa.tzf') {
        const id = await call('modelId',name.slice(0,-4));
        if (!id) throw Error('Language not installed');
        const response = await fetch('https://fmpack.localhost/'+encodeURIComponent(id),{cache:'no-store'});
        if (!response.ok) throw Error('Invalid model');
        return response.arrayBuffer();
      }
      const r = await fetch('model/' + encodeURIComponent(name));
      if (!r.ok) throw Error(`Missing ${name}`);
      return r.arrayBuffer();
    },
    moveBy: (x,y) => call('moveBy',[x,y]),
  };
  for (const k of ['listPacks','importPack','downloadPack','pausePack','cancelPack','removePack','getSettings','updateSettings','checkUpdate','downloadUpdate','cancelUpdate',
    'installUpdate','pasteText','liveType','liveCancel','liveEnd','liveAbandon','setHovered',
    'setState','setMode','toggleTheme','toggleLanguage','toggleInsertMode','dragMove','dragEnd','showMenu','captureShortcut','nextMessage']) {
    api[k] = value => call(k, value);
  }
  for (const k of ['PackProgress','SettingsUpdated','UpdateProgress','Toggle','Cancel','Visibility','Theme','Edge','Language','InsertMode','NextMessage']) {
    api['on'+k] = cb => events.set(k,cb);
  }
  window.floatingMic = Object.freeze(api);
  document.addEventListener('DOMContentLoaded', () => document.body.classList.add('native'));
})();

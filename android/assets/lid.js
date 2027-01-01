// Pick one installed language per message. Keep the complete audio prefix
// for the recognizer; only the small detection window is copied here.
((root)=>{
  let lidModule = null;
  root.detectLanguage=async function(read,pcm,codes) {
    const variants=new Map([['fa','fa']]);
    for (const code of codes) {
      if(code==='auto') continue;
      const key=code.startsWith('ku-')?code:code.split(/[-_]/)[0];
      if(!variants.has(key) || code===key) variants.set(key,code);
    }
    const languages=[...variants.keys()];
    if(languages.length===1 || pcm.length<4000) return 'fa';
    if (!lidModule) {
      lidModule = read('tinyasr.wasm')
        .then(b => WebAssembly.compile(b))
        .catch(e => { lidModule = null; throw e; });
    }
    const [mod,model,vad]=await Promise.all([lidModule,read('auto.tzf'),read('silero_vad.onnx')]);
    const instance=await WebAssembly.instantiate(mod,{env:{now:()=>performance.now()/1000}});
    const x=instance.exports;
    function put(bytes){
      const p=x.tinylid_alloc(bytes.byteLength);
      new Uint8Array(x.memory.buffer,p,bytes.byteLength).set(new Uint8Array(bytes));
      return p;
    }
    const m=x.tinylid_load(put(model),model.byteLength);
    if(!m) throw Error('Invalid TinyLID model');
    try {
      if(x.tinylid_set_vad(m,put(vad),vad.byteLength)!==0) throw Error('Invalid VAD');
      const samples=pcm.slice(-16000*6), p=put(samples.buffer);
      const candidates=put(new TextEncoder().encode(languages.join(',')+'\0'));
      const out=x.tinylid_alloc(32);
      if(x.tinylid_detect(m,p,samples.length,candidates,out,32,0)!==1) return 'fa';
      const code=new TextDecoder().decode(new Uint8Array(x.memory.buffer,out,32)).split('\0')[0];
      return variants.get(code) || 'fa';
    } finally { x.tinylid_free(m); }
  };
})(globalThis);

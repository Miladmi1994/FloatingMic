// Run only against a disposable profile and an empty test editor. Inject
// prerecorded speech + stationary motor noise via a virtual MediaStream.
import fs from 'node:fs';
import assert from 'node:assert/strict';
const [port,wav]=process.argv.slice(2);
assert.ok(Number.isInteger(Number(port)) && +port>0 && +port<65536 && wav);
const audio=fs.readFileSync(wav).toString('base64');
const pages=await (await fetch(`http://127.0.0.1:${Number(port)}/json/list`)).json();
const socket=new WebSocket(pages.find(page=>page.url.endsWith('/renderer.html')).webSocketDebuggerUrl);
const expression=`(async()=>{
  if (capturing || preferences.copyClipboard) throw Error('Use an idle test profile with clipboard disabled');
  const ctx=ensureAudioCtx(), voice=ctx.createBufferSource(), out=ctx.createMediaStreamDestination();
  voice.buffer=await ctx.decodeAudioData(Uint8Array.from(atob('${audio}'),c=>c.charCodeAt(0)).buffer);
  voice.connect(out);
  const fan=ctx.createOscillator(), gain=ctx.createGain();
  fan.frequency.value=125; gain.gain.value=.042; fan.connect(gain).connect(out);
  const media=navigator.mediaDevices, saved=media.getUserMedia, lang=modelLang;
  media.getUserMedia=async()=>out.stream;
  try {
    modelLang='en';await startRecording();
    fan.start();voice.start(ctx.currentTime+.9);
    await new Promise(resolve=>voice.onended=resolve);
    const ended=performance.now();
    const elapsed=await new Promise(resolve=>{
      const timer=setInterval(()=>{
        const delta=performance.now()-ended;
        if(!capturing || delta>8500){clearInterval(timer);resolve(Math.round(delta));}
      },50);
    });
    const stopped=!capturing;
    if(!stopped) await stopAndTranscribe();
    return {stopped,elapsed,track:out.stream.getAudioTracks()[0].readyState,usingWorklet};
  } finally {media.getUserMedia=saved;modelLang=lang;fan.stop();stopCapture();}
})()`;
const timeout=setTimeout(()=>process.exit(1),45000);
socket.onopen=()=>socket.send(JSON.stringify({id:1,method:'Runtime.evaluate',params:{expression,awaitPromise:true,returnByValue:true}}));
socket.onmessage=e=>{
  clearTimeout(timeout);socket.close();
  const report=JSON.parse(e.data);
  console.log(e.data);
  const result=report.result.result.value;
  assert.ok(result?.stopped && result.elapsed>1000 && result.elapsed<8500 && result.track==='ended');
};

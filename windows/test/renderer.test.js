'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const path=require('node:path');

// Run the actual renderer; substitute only the desktop host, clock and DOM.
function renderer(prefs={}) {
  let now=100, stops=0;
  const noop=()=>{}, calls=[];
  const node={dataset:{},style:{setProperty:noop},setAttribute:noop,removeAttribute:noop,addEventListener:noop};
  const host={compact:true,onToggle:noop,onTheme:noop,onEdge:noop,onLanguage:noop,onInsertMode:noop,
    getSettings:async()=>({uiLang:'fa',modelLang:'fa'}),liveType:async d=>{calls.push(d);return {typed:true};}};
  const context=vm.createContext({console,performance:{now:()=>now},setTimeout:noop,clearTimeout:noop,
    document:{getElementById:()=>node,querySelectorAll:()=>[],body:node,documentElement:node},
    window:{floatingMic:host,AudioPipeline:require('../audio-pipeline'),TinyEngine:require('../engine'),
      LiveTyping:require('../live-typing'),LiveDiff:require('../live-diff'),SpeechText:require('../speech-text'),Strings:require('../strings')},
    SpeechText:require('../speech-text'),EmojiCommands:require('../emoji-commands'),EnglishTerms:require('../english-terms'),
    PunctuationCommands:require('../punctuation-commands'),prefs,stopped:()=>{stops++;}});
  const run=src=>vm.runInContext(src,context);
  for(const file of ['../../android/assets/dictation.js','../renderer.js']) run(fs.readFileSync(path.join(__dirname,file),'utf8'));
  run(`state='recording'; speech=prefs;capturing=true; resampler=window.AudioPipeline.createResampler(16000,16000);
       stopAndTranscribe=()=>{stopped();state='transcribing';capturing=false;};`);
  return {run,calls,get stops(){return stops;},
    text(t){run(`applyEvents([{type:'replace',words:[{text:${JSON.stringify(t)}}]}])`);},
    feed(n,level){for(let i=0;i<n;i++) {now+=32;run(`onCaptureBlock(new Float32Array(512),${typeof level==='function'?level(i):level})`);}}};
}
test('renderer: steady fan only stops after text and a sustained pause',()=>{
  const r=renderer();r.feed(120,.035);assert.equal(r.stops,0);
  r.text('سلام');r.feed(120,i=>i%2?.052:.036);assert.equal(r.stops,0);
  r.feed(80,.035);assert.equal(r.stops,0);
  r.feed(45,.035);assert.equal(r.stops,1);
});
test('renderer: silent room, soft voice, pause edit and next message',()=>{
  const r=renderer({voiceEdits:'pause=مکث دیکته'});
  r.text('سلام');r.feed(140,0);r.feed(110,i=>i%2?.008:.012);assert.equal(r.stops,0);
  r.text('سلام مکث دیکته');r.feed(150,.025);assert.equal(r.stops,0);
  r.run('resetLive();vad.reset()');assert.equal(r.run('lastText'),0);
  r.feed(160,.025);assert.equal(r.stops,0);
});
test('renderer: Silero endpoint releases the held tail without closing a quiet session',()=>{
  const r=renderer();
  r.run(`applyEvents([{type:'partial',open:[{text:'سلام'}]}])`);
  assert.equal(r.run('liveTargetText'),'');
  r.run(`applyEvents([{type:'eou'}])`);
  assert.equal(r.run('liveTargetText'),'سلام');
  assert.equal(r.stops,0);
});
test('renderer: custom stop with emoji, retraction, live text and hard limit',()=>{
  const r=renderer({autoStop:true,stopCommand:'تمام'});
  r.text('سلام تمام ❤️');assert.equal(r.run('liveTargetText'),'سلام');
  r.feed(10,0);r.text('سلام تمام شد');r.feed(40,0);assert.equal(r.stops,0);
  r.text('سلام تمام ❤️');r.feed(30,0);assert.equal(r.stops,1);
  const cap=renderer();cap.run('wholeBuf=new Float32Array(16000*MAX_SECONDS);wholeLen=wholeBuf.length-512');
  cap.feed(1,0);assert.equal(cap.stops,1);
});

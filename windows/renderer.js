// Renderer: mic capture -> 16 kHz float32 -> TinyASR live session (on-device)
// -> words typed into the foreground app as they are recognised.
// Interface language and transcription model (fa.tzf / en.tzf) are separate
// settings; the bar chip flips both, the menu sets each alone. A recording
// keeps the model it started with even if the setting changes mid-way.
//
// Live typing (Gboard-style): the main process captures the target
// window + selection on hover (before a click can take activation)
// and restores focus to it before every injection, so the first paste
// replaces any selection exactly like Ctrl+V and Backspace
// corrections land in the target, not the overlay. Committed words
// and the STABLE prefix of each partial (live-typing.js: words that
// survive into the next partial, holding back the still-forming tail
// word) are diffed against the provisional text already typed
// (live-diff.js): Backspace the changed suffix, paste the new suffix.
// Paste updates are coalesced
// latest-wins with a 90 ms floor (was a flat 300 ms). A VAD endpoint
// (speaker pause) flushes the held tail immediately. On stop, the final
// text (emoji commands, then punctuation commands, then conservative
// sentence-tone ؟/! — punctuation-commands.js) is diffed in the same
// way. In replace mode (default) main selects cursor-to-end-of-
// document (Ctrl+Shift+End, matching Android)
// just before the first insert so the dictation replaces that tail;
// insert mode keeps the following text. The user's
// clipboard is snapshotted by the main process before the first insert
// and restored after the final one.
//
// Audio path: AudioWorklet 128-sample quanta (audio-worklet.js) -> ~32 ms
// transferable blocks (buffer pool) -> stateful resampler -> message buffer
// -> 1024-sample (64 ms) transferable frames -> engine Worker session.
// ScriptProcessor(4096) (256 ms/callback on the UI thread) remains only
// as a fallback at 1024 samples if the worklet module fails to load.
//
// Resource model (battery/idle vs latency):
//  - Idle: collapsed thin tab, NO animation, NO timers, mic closed.
//  - The model is kept WARM in its Worker for 5 minutes after last use
//    and pre-warmed when the bar is hover-expanded (intent signal), so
//    repeat dictation recognises from the first syllable instead of
//    paying the ~0.5 s cold load. After the warm window (or a language
//    switch) the Worker is terminate()d and the model freed wholesale.
//  - Record: capture starts immediately; audio captured before a cold
//    model is ready waits in the message buffer and streams in after.
//  - If the Worker/session is unavailable, falls back to whole-recording
//    transcription on stop (inline engine, disposed right after).
'use strict';

const api = window.floatingMic;
const bar = document.getElementById('bar');
const mic = document.getElementById('micBtn');
const compact = !!api.compact;
let preferences = {}, speech = {}, candidate = '', since = 0, lastVoice = 0;
let switchingMessage = false;
let lastText = 0, lastHypothesis = '';
function checkCommand() {
  if (!speech.autoStop || state !== 'recording') return;
  const raw=liveText();
  const next=window.SpeechText.strip(raw,speech.stopCommand)!==raw ? raw : '';
  if (candidate!==next) { candidate=next; since=performance.now(); }
}
if (compact) {
  bar.removeAttribute('title');
  bar.removeAttribute('role');
  mic.removeAttribute('aria-hidden');
  mic.tabIndex = 0;
}
const statusEl = document.getElementById('status');
const timerEl = document.getElementById('timer');
const themeBtn = document.getElementById('themeBtn');
const langBtn = document.getElementById('langBtn');
const modeBtn = document.getElementById('modeBtn');
const waveBars = Array.from(document.querySelectorAll('#wave i'));
const BAR_WEIGHTS = [0.42, 0.62, 0.82, 0.95, 1, 0.95, 0.82, 0.62, 0.42];

let state = 'idle'; // idle | recording | transcribing | done | error
let hovered = false;
let currentMode = 'collapsed';
let uiLang = 'fa';
let modelLang = 'fa';
let recordingLang = 'fa'; // model snapshot for the recording in progress
let insertMode = 'replace'; // replace-to-document-end (default) | insert
let statusKey = 'ready';  // strings.js key behind the status label
let customTitle = false;  // bar.title holds a transcript/error, not the hint
const t = (key) => window.Strings.t(uiLang, key);
const modelFile = (lang) => lang + '.tzf';

// ---- layout mode (main process owns window size/position) ------------------
// Collapsing first plays a short CSS slide/fade toward the edge (the
// .collapsing class) while the window is still expanded, then the main
// process springs the window down to the thin tab. The timer exists only
// for that transition and always clears itself.
let collapseTimer = null;
function syncMode() {
  if (compact) return;
  let mode;
  if (state === 'recording') mode = 'recording';
  else if (state === 'transcribing') mode = 'busy';
  else if (state === 'done' || state === 'error' || hovered) mode = 'expanded';
  else mode = 'collapsed';
  if (mode === 'collapsed' && currentMode !== 'collapsed' &&
      !document.body.classList.contains('collapsing')) {
    document.body.classList.add('collapsing');
    clearTimeout(collapseTimer);
    collapseTimer = setTimeout(() => {
      collapseTimer = null;
      syncMode();
      document.body.classList.remove('collapsing');
    }, 170);
    return;
  }
  if (mode !== 'collapsed') {
    clearTimeout(collapseTimer);
    collapseTimer = null;
    document.body.classList.remove('collapsing');
  }
  document.body.dataset.mode = mode;
  if (mode !== currentMode) { currentMode = mode; api.setMode(mode); }
}

function setState(s, key) {
  state = s;
  document.body.dataset.state = s;
  if (key) { statusKey = key; statusEl.textContent = t(key); }
  api.setState(s);
  syncMode();
}

// Apply interface language (labels, direction) + model chip. Called on
// startup and whenever main broadcasts a language change.
function applyLanguage(langs) {
  if (langs) {
    uiLang = window.Strings.normalizeLang(langs.uiLang, uiLang);
    modelLang = langs.modelLang || modelLang;
  }
  document.documentElement.lang = uiLang;
  document.documentElement.dir = window.Strings.dir(uiLang);
  document.title = t('appName');
  statusEl.textContent = t(statusKey);
  langBtn.textContent = ['fa','en'].includes(modelLang) ? window.Strings.chip(modelLang) : modelLang;
  langBtn.lang = modelLang;
  langBtn.title = t('langToggle');
  langBtn.setAttribute('aria-label', t('langToggle'));
  themeBtn.title = t('themeToggle');
  themeBtn.setAttribute('aria-label', t('themeToggle'));
  applyInsertMode(insertMode); // relabel the mode chip in the new language
  bar.setAttribute('aria-label', t('recordLabel'));
  mic.setAttribute('aria-label', t('recordLabel'));
  if (!compact && !customTitle) bar.title = t('barTitle');
  // Warm model for the other language is useless weight: drop it (a
  // recording in progress keeps its snapshot; it unloads when done).
  if (typeof onModelLangChanged === 'function') onModelLangChanged();
}

// Insert-mode chip: تا آخر (replace to end of document) / درج (insert).
// Main persists it and snapshots it at recording start, so flipping
// it mid-recording (menu) applies from the next dictation.
function applyInsertMode(mode) {
  insertMode = ['append','insert'].includes(mode) ? mode : 'replace';
  if (mode === 'append') {
    modeBtn.textContent=modeBtn.title=uiLang==='fa'?'افزودن به آخر':'Append';
    modeBtn.setAttribute('aria-label',modeBtn.title);
    return;
  }
  modeBtn.textContent = t(insertMode === 'insert'
    ? 'modeChipInsert' : 'modeChipReplace');
  modeBtn.title = t('modeToggle') + ' — ' +
    t(insertMode === 'insert' ? 'modeInsert' : 'modeReplace');
  modeBtn.setAttribute('aria-label', modeBtn.title);
}

bar.addEventListener('mouseenter', () => {
  hovered = true;
  syncMode();
  schedulePrewarm(); // hover-expand = intent: warm the model before click
  // Main captures the target window + selection now, before the click
  // can take activation away from the app being dictated into.
  api.setHovered(true);
});
bar.addEventListener('mouseleave', () => {
  hovered = false;
  cancelPrewarm();
  syncMode();
  api.setHovered(false);
});

// Brief post-action feedback, then back to idle (collapses if not hovered).
// This one-shot is the only timer that can exist outside recording, and it
// always clears itself.
let feedbackId = null;
function feedback(s, text, ms) {
  setState(s, text);
  clearTimeout(feedbackId);
  feedbackId = setTimeout(() => {
    feedbackId = null;
    if (state === s) setState('idle', 'ready');
  }, ms || 2200);
}

// ---- engine lifecycle: warm Worker, cold-load only when needed ------------

const WARM_IDLE_MS = 5 * 60 * 1000; // keep model warm after last use
const PREWARM_HOVER_MS = 350;       // hover dwell before pre-warming
const FRAME_SAMPLES = 1024;         // 64 ms @16 kHz per session.push

let worker = null;
let workerLang = null;
let workerReady = null;   // Promise<boolean streaming> for the loaded model
let streaming = false;    // session API available on the warm engine
let sessionActive = false; // a recording session is accepting audio
let finishWaiter = null;
let resultWaiter = null;
let startedWaiter = null;
let warmTimer = null;
let prewarmTimer = null;
let framePool = [];       // recycled ArrayBuffers (FRAME_SAMPLES * 4 bytes)
// Replay from the same bounded message buffer used for final transcription.
// A slow model load must not evict the first words of the message.
let sentSamples = 0;

function onModelLangChanged() {
  if (worker && workerLang !== modelLang &&
      state !== 'recording' && state !== 'transcribing') {
    unloadEngine();
    if (hovered) schedulePrewarm();
  }
}

function schedulePrewarm() {
  cancelPrewarm();
  if (modelLang==='auto') return;
  if (state === 'recording' || state === 'transcribing') return;
  if (worker && workerLang === modelLang) return; // already warm/loading
  prewarmTimer = setTimeout(() => {
    prewarmTimer = null;
    if (hovered && state !== 'recording' && state !== 'transcribing') {
      ensureEngine(modelLang).catch(() => {});
      scheduleWarmUnload();
    }
  }, PREWARM_HOVER_MS);
}
function cancelPrewarm() {
  if (prewarmTimer !== null) { clearTimeout(prewarmTimer); prewarmTimer = null; }
}

// After the warm window the model is freed wholesale (idle = no engine).
function scheduleWarmUnload() {
  if (warmTimer !== null) clearTimeout(warmTimer);
  warmTimer = setTimeout(() => {
    warmTimer = null;
    if (state !== 'recording' && state !== 'transcribing') unloadEngine();
    else scheduleWarmUnload();
  }, WARM_IDLE_MS);
}
function cancelWarmUnload() {
  if (warmTimer !== null) { clearTimeout(warmTimer); warmTimer = null; }
}

// Load (or reuse) the Worker + model for `lang`. Resolves streaming?
function ensureEngine(lang) {
  if (worker && workerLang === lang && workerReady) return workerReady;
  if (worker) unloadEngine();
  cancelWarmUnload();
  workerLang = lang;
  const w = new Worker('engine-worker.js');
  worker = w;
  workerReady = (async () => {
    const [relaxed, plain, model, vad] = await Promise.all([
      api.readAsset('tinyasr-relaxed.wasm'),
      api.readAsset('tinyasr.wasm'),
      api.readAsset(modelFile(lang)),
      api.readAsset('silero_vad.onnx'),
    ]);
    if (worker !== w) throw new Error('engine superseded');
    const ready = new Promise((resolve, reject) => {
      w.onmessage = (ev) => {
        const msg = ev.data || {};
        if (msg.type === 'ready') resolve(!!msg.streaming);
        else if (msg.type === 'load-error') reject(new Error(msg.message));
        else if (msg.type === 'started') {
          if (startedWaiter) { const s = startedWaiter; startedWaiter = null; s(!!msg.streaming); }
        } else if (msg.type === 'events' && msg.generation===liveGeneration) applyEvents(msg.events);
        else if (msg.type === 'recycle') {
          if (msg.buffer && msg.buffer.byteLength === FRAME_SAMPLES * 4 &&
              framePool.length < 16) framePool.push(msg.buffer);
        } else if (msg.type === 'finished') {
          if (finishWaiter) { const f = finishWaiter; finishWaiter = null; f.resolve(msg.events); }
        } else if (msg.type === 'result') {
          if (resultWaiter) { const r = resultWaiter; resultWaiter = null; r.resolve(msg.text); }
        } else if (msg.type === 'error') {
          const err = new Error(msg.message);
          if (finishWaiter) { const f = finishWaiter; finishWaiter = null; f.reject(err); }
          else if (resultWaiter) { const r = resultWaiter; resultWaiter = null; r.reject(err); }
          else console.warn('engine worker error:', err);
        }
      };
      w.onerror = (e) => reject(new Error(e.message || 'worker error'));
    });
    w.postMessage(
      { type: 'load', relaxed, plain, model, vad, lang },
      [relaxed, plain, model, vad] // transfer: renderer keeps no copy
    );
    streaming = await ready;
    return streaming;
  })();
  // Avoid unhandled rejection if nobody ends up awaiting it (prewarm);
  // a failed load drops the Worker so the next attempt starts clean.
  workerReady.catch(() => { if (worker === w) unloadEngine(); });
  return workerReady;
}

// Begin a live session for a recording. Warm path: one 'start' message,
// sub-ms session create. Cold path: load creates the first session.
async function beginSession(lang) {
  const generation=liveGeneration;
  const wasWarm = !!(worker && workerLang === lang && workerReady);
  const canStream = await ensureEngine(lang);
  if (generation!==liveGeneration) return false;
  if (!canStream || !worker) { sessionActive = false; return false; }
  if (wasWarm) {
    const started = new Promise((resolve) => { startedWaiter = resolve; });
    worker.postMessage({ type: 'start' });
    streaming = await started;
    if (generation!==liveGeneration) return false;
  }
  sessionActive = !!streaming;
  if (sessionActive) drainAudio(false);
  return sessionActive;
}

function unloadEngine() {
  cancelWarmUnload();
  cancelPrewarm();
  if (worker) { worker.terminate(); worker = null; }
  workerLang = null;
  workerReady = null;
  streaming = false;
  sessionActive = false;
  finishWaiter = null;
  resultWaiter = null;
  startedWaiter = null;
  framePool = [];
}

// Move buffered 16 kHz audio to the Worker in FRAME_SAMPLES frames,
// reusing recycled transferable buffers. flushTail also sends the final
// partial frame (on stop, so the last <64 ms is not lost).
function drainAudio(flushTail) {
  if (!worker || !sessionActive) return;
  while (wholeLen - sentSamples >= FRAME_SAMPLES || (flushTail && sentSamples < wholeLen)) {
    const buffer = framePool.pop() || new ArrayBuffer(FRAME_SAMPLES * 4);
    const view = new Float32Array(buffer);
    const frame = wholeBuf.subarray(sentSamples, Math.min(wholeLen, sentSamples + FRAME_SAMPLES));
    view.set(frame);
    sentSamples += frame.length;
    worker.postMessage(
      { type: 'audio', generation:liveGeneration, pcm: buffer, length: frame.length }, [buffer]);
  }
}

function requestFinish() {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      finishWaiter = null;
      reject(new Error('live session finish timed out'));
    }, 20000);
    finishWaiter = {
      resolve: (events) => { clearTimeout(timer); resolve(events); },
      reject: (err) => { clearTimeout(timer); reject(err); },
    };
    worker.postMessage({ type: 'finish' });
  });
}

async function transcribeWhole(pcm, lang) {
  try {
    await ensureEngine(lang);
    if (!worker) throw new Error('worker gone');
    return await new Promise((resolve, reject) => {
      resultWaiter = { resolve, reject };
      const buf = pcm.buffer.slice(pcm.byteOffset, pcm.byteOffset + pcm.byteLength);
      worker.postMessage({ type: 'transcribe', pcm: buf }, [buf]);
    });
  } catch (workerErr) {
    // Fallback: inline engine, loaded now and disposed immediately after.
    console.warn('worker engine unavailable, inline fallback:', workerErr);
    unloadEngine();
    const [relaxed, plain, model, vad] = await Promise.all([
      api.readAsset('tinyasr-relaxed.wasm'),
      api.readAsset('tinyasr.wasm'),
      api.readAsset(modelFile(lang)),
      api.readAsset('silero_vad.onnx'),
    ]);
    const engine = window.TinyEngine.createEngine({
      wasmCandidates: [new Uint8Array(relaxed), new Uint8Array(plain)],
      modelBytes: new Uint8Array(model),
      vadBytes: new Uint8Array(vad),
      lang,
      beam: 0,
    }).init();
    try {
      return engine.transcribe(pcm).text;
    } finally {
      engine.dispose();
    }
  }
}

// ---- live typing -------------------------------------------------------------
// Stable-prefix + coalesced paste (live-typing.js). The coalescer sends
// at most one diff per 90 ms and collapses partials that arrive while a
// paste is in flight into one follow-up of the newest text.

let committedWords = [];
let partialWords = [];
let liveTypedText = '';   // provisional text currently in the target app
let liveGeneration = 0;
let liveTargetText = '';  // newest text we want there
const stableTracker = window.LiveTyping.createStableTracker({
  holdWords: 1, holdMs: 320,
});
let heldTimer = null;

const liveCoalescer = window.LiveTyping.createCoalescer({
  minIntervalMs: 90,
  send: async (target) => {
    const diff = window.LiveDiff.diffUpdate(liveTypedText, target);
    if (!diff.backspaces && !diff.insert) { liveTypedText = target; return true; }
    const generation = liveGeneration;
    let res = await api.liveType(diff);
    for(let retry=0;res?.retry && retry<4;retry++) {
      await new Promise(resolve=>setTimeout(resolve,100));
      if (generation!==liveGeneration) return false;
      res=await api.liveType(diff);
    }
    if (generation !== liveGeneration || !res) return false;
    if (res.retry) return 'retry';
    if (!res.typed) return false;
    liveTypedText = target;
    return true;
  },
});

function resetLive() {
  liveGeneration++;
  sentSamples=0;
  detection=null; voicedSamples=0;
  candidate = ''; lastVoice = 0;
  lastText=0; lastHypothesis='';
  committedWords = [];
  partialWords = [];
  liveTypedText = '';
  liveTargetText = '';
  stableTracker.reset();
  liveCoalescer.reset();
  if (heldTimer !== null) { clearTimeout(heldTimer); heldTimer = null; }
}

function wordsText(words) {
  const text = window.TinyEngine.wordsToText(words);
  // A trailing "..." is the library's "speaker goes on" marker, not text.
  return text.replace(/(\.\.\.|…)\s*$/, '').trim();
}
function liveText() { // full text incl. held tail (final / fallback)
  return wordsText(committedWords.concat(partialWords));
}

// Push the stable-prefix text to the coalescer. flush=true (VAD endpoint,
// final) releases the held tail and skips the coalescing interval.
function publishLive(flush) {
  const display = stableTracker.observe(
    committedWords, partialWords, Date.now(), !!flush);
  liveTargetText = Dictation.process(wordsText(display),recordingLang,speech,false);
  if (heldTimer !== null) { clearTimeout(heldTimer); heldTimer = null; }
  if (flush) {
    liveCoalescer.flush(liveTargetText);
  } else {
    liveCoalescer.push(liveTargetText);
    // If the held tail stops changing (pause mid-phrase, no endpoint
    // yet), release it after the tracker's hold window.
    if (display.length < committedWords.length + partialWords.length &&
        state === 'recording') {
      heldTimer = setTimeout(() => {
        heldTimer = null;
        if (state === 'recording') publishLive(false);
      }, 340);
    }
  }
}

function applyEvents(events) {
  if (switchingMessage) return;
  let sawCommit = false;
  (events || []).forEach((e) => {
    if (e.type === 'commit') {
      committedWords.push(...(e.words || []));
      partialWords = [];
      sawCommit = true;
    } else if (e.type === 'replace') {
      committedWords = e.words || [];
      partialWords = [];
      sawCommit = true;
    } else if (e.type === 'partial') {
      partialWords = (e.open || []).concat(e.tail || []);
    }
    if (e.type==='eou' && state==='recording') onVadEndpoint();
  });
  if (sawCommit) stableTracker.partialReset();
  if (state === 'recording') {
    const raw=liveText();
    if(raw!==lastHypothesis) {
      lastHypothesis=raw;
      const editState={};
      const visible=Dictation.edits(raw,speech.voiceEdits,editState);
      lastText=visible && !editState.paused ? performance.now() : 0;
    }
    checkCommand(); publishLive(false);
  }
}

// VAD endpoint (speaker paused): show the held tail now, no interval wait.
function onVadEndpoint() {
  if (state === 'recording' && partialWords.length) publishLive(true);
}

// Diff the provisional text to `finalText` right now (no coalescing wait).
async function finaliseLive(finalText) {
  if (heldTimer !== null) { clearTimeout(heldTimer); heldTimer = null; }
  liveTargetText = finalText;
  return liveCoalescer.flush(finalText);
}

// ---- recording --------------------------------------------------------------

let stream = null;
let audioCtx = null;       // kept suspended between recordings (warm)
let workletReady = null;   // Promise<boolean> module loaded on audioCtx
let sourceNode = null;
let processor = null;      // AudioWorkletNode, or ScriptProcessor fallback
let usingWorklet = false;
let captureRate = 16000;
let resampler = null;
const vad = window.AudioPipeline.createVad({
  endpointSilenceMs: 650, longSilenceMs: 2500,
});
let startedAt = 0;
let timerId = null;
let flushWaiter = null;    // resolves when the worklet flush block lands
let capturing = false;     // true from start until stopCapture (incl. flush)
let sessionReady = false;  // live session accepting audio for THIS recording
const MAX_SECONDS = 300;
// Whole-recording PCM (16 kHz) for the final-only fallback: one growable
// buffer, appended per block — no per-chunk array churn.
let wholeBuf = new Float32Array(16000 * 30);
let wholeLen = 0;
let detection=null, voicedSamples=0;
function identify() {
  if (detection) return detection;
  const generation=liveGeneration, prefix=wholeBuf.slice(Math.max(0,wholeLen-96000),wholeLen);
  detection=(async()=>{
    const codes=(await api.listPacks()).filter(p=>p.installed).flatMap(p=>p.langs);
    let code=await detectLanguage(name=>api.readAsset(name),prefix,codes).catch(()=>'fa');
    if (generation!==liveGeneration) return;
    // A verified pack may have been removed or damaged since detection.
    // Retain the captured audio and use the built-in model in automatic mode.
    if(code!=='fa') {
      try { await ensureEngine(code); } catch { code='fa'; }
      if(generation!==liveGeneration) return;
    }
    recordingLang=code;
    if(state==='recording') {
      const ok=await beginSession(code);
      if(generation===liveGeneration) sessionReady=ok;
    }
  })().catch(()=>{if(generation===liveGeneration && recordingLang==='auto') recordingLang='fa';});
  return detection;
}
function appendWhole(pcm) {
  if (wholeLen + pcm.length > wholeBuf.length) {
    const next = new Float32Array(
      Math.max(wholeBuf.length * 2, wholeLen + pcm.length));
    next.set(wholeBuf.subarray(0, wholeLen));
    wholeBuf = next;
  }
  wholeBuf.set(pcm, wholeLen);
  wholeLen += pcm.length;
}

// Waveform: RAF exists only while recording.
let micLevel = 0;
let micLevelTarget = 0;
let waveRafId = null;
function waveFrame() {
  // Fast attack, slow release: bars follow the voice, nothing moves on
  // its own when the room is quiet.
  micLevel += (micLevelTarget - micLevel) * (micLevelTarget > micLevel ? 0.5 : 0.08);
  micLevelTarget *= 0.92;
  for (let i = 0; i < waveBars.length; i++) {
    const s = Math.min(1, 0.12 + micLevel * BAR_WEIGHTS[i]);
    waveBars[i].style.transform = 'scaleY(' + s.toFixed(3) + ')';
  }
  waveRafId = requestAnimationFrame(waveFrame);
}
function startWave() {
  if (compact) return;
  micLevel = 0; micLevelTarget = 0;
  if (waveRafId === null) waveRafId = requestAnimationFrame(waveFrame);
}
function stopWave() {
  if (waveRafId !== null) { cancelAnimationFrame(waveRafId); waveRafId = null; }
  micLevel = 0; micLevelTarget = 0;
  waveBars.forEach((b) => { b.style.transform = ''; }); // back to static CSS heights
}

// One capture block (~32 ms worklet / ~64 ms fallback) at captureRate.
function onCaptureBlock(data, rms) {
  if (!capturing) return;
  micLevelTarget = Math.min(1, Math.sqrt(rms) * 1.7);
  const dtMs = data.length * 1000 / captureRate;
  const events = vad.push(rms, dtMs);
  const now = performance.now();
  if (vad.voiced) lastVoice = now;
  if (candidate && !window.SpeechText.remaining(now-since,now-lastVoice)) stopAndTranscribe();
  if (vad.steadyNoise && lastText && now-Math.max(lastText,lastVoice)>=3000) stopAndTranscribe();
  if (events.includes('endpoint')) onVadEndpoint();
  const pcm16k = resampler.process(data);
  if (pcm16k.length) {
    appendWhole(pcm16k);
    if(recordingLang==='auto' && !detection && vad.voiced) {
      voicedSamples+=pcm16k.length;
      if(voicedSamples>=24000) identify();
    }
    drainAudio(false);
  }
  // Hard cap from captured audio itself (not the UI timer, which the
  // browser may throttle when the bar is occluded).
  if (wholeLen >= 16000 * MAX_SECONDS) stopAndTranscribe();
}

function ensureAudioCtx() {
  if (audioCtx && audioCtx.state !== 'closed') return audioCtx;
  audioCtx = new (window.AudioContext || window.webkitAudioContext)({
    sampleRate: 16000, latencyHint: 'interactive',
  });
  workletReady = (async () => {
    if (!audioCtx.audioWorklet) return false;
    try {
      await audioCtx.audioWorklet.addModule('audio-worklet.js');
      return true;
    } catch (e) {
      console.warn('AudioWorklet unavailable, ScriptProcessor fallback:', e);
      return false;
    }
  })();
  return audioCtx;
}

async function startRecording() {
  if (state === 'recording' || state === 'transcribing') return;
  clearTimeout(feedbackId); feedbackId = null;
  cancelPrewarm();
  cancelWarmUnload();
  recordingLang = modelLang;
  speech = {...preferences};
  capturing = true;
  sessionReady = false;
  streaming = false;
  sessionActive = false;
  resetLive();
  vad.reset();
  wholeLen = 0;
  // Mic + worklet module load in parallel; model session begins in
  // parallel too (warm: instant; cold: audio waits in the message buffer).
  ensureAudioCtx();
  captureRate = audioCtx.sampleRate;
  resampler = window.AudioPipeline.createResampler(captureRate, 16000);
  const generation=liveGeneration;
  const sessionPromise = recordingLang==='auto' ? Promise.resolve(false) : beginSession(recordingLang).catch((e) => {
    console.warn('live session unavailable:', e);
    return false;
  });
  try {
    const [micStream, hasWorklet] = await Promise.all([
      navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: false, noiseSuppression: true, autoGainControl: true },
      }),
      workletReady,
    ]);
    stream = micStream;
    usingWorklet = !!hasWorklet;
  } catch (e) {
    console.error(e);
    bar.title = t('micDeniedTitle') + ' (' + e.name + ')';
    customTitle = true;
    capturing = false;
    feedback('error', 'micDenied', 4000);
    scheduleWarmUnload();
    return;
  }
  await audioCtx.resume().catch(() => {});
  sourceNode = audioCtx.createMediaStreamSource(stream);
  if (usingWorklet) {
    processor = new AudioWorkletNode(audioCtx, 'floating-mic-capture', {
      numberOfInputs: 1, numberOfOutputs: 0, channelCount: 1,
    });
    processor.port.onmessage = (ev) => {
      const msg = ev.data || {};
      if (msg.type !== 'block') return;
      const data = new Float32Array(msg.buffer, 0, msg.length);
      onCaptureBlock(data, msg.rms || 0);
      // Return the buffer to the worklet pool (zero steady-state alloc).
      processor.port.postMessage(
        { type: 'recycle', buffer: msg.buffer }, [msg.buffer]);
      if (flushWaiter) { const w = flushWaiter; flushWaiter = null; w(); }
    };
    sourceNode.connect(processor);
  } else {
    // Fallback only: 1024 samples = 64 ms (was 4096 = 256 ms).
    processor = audioCtx.createScriptProcessor(1024, 1, 1);
    processor.onaudioprocess = (ev) => {
      const data = ev.inputBuffer.getChannelData(0);
      onCaptureBlock(new Float32Array(data),
                     window.AudioPipeline.rmsOf(data));
    };
    sourceNode.connect(processor);
    processor.connect(audioCtx.destination); // required; output is silent
  }
  startedAt = Date.now();
  timerEl.textContent = '0:00';
  setState('recording');
  startWave();
  sessionPromise.then((ok) => {
    if (generation!==liveGeneration) return;
    sessionReady = !!ok && capturing;
    if (sessionReady) drainAudio(false);
    else if (!capturing) sessionActive = false;
  });
  timerId = setInterval(() => {
    const sec = Math.floor((Date.now() - startedAt) / 1000);
    timerEl.textContent = Math.floor(sec / 60) + ':' + String(sec % 60).padStart(2, '0');
  }, 500);
}

// Flush the worklet's partial block (last <32 ms) before stopping, so
// the tail of the last word reaches the engine. Bounded wait.
async function flushCapture() {
  if (!usingWorklet || !processor) return;
  const landed = new Promise((resolve) => {
    flushWaiter = resolve;
    setTimeout(() => { if (flushWaiter === resolve) flushWaiter = null; resolve(); }, 80);
  });
  processor.port.postMessage({ type: 'flush' });
  await landed;
}

function stopCapture() {
  capturing = false;
  stopWave();
  clearInterval(timerId); timerId = null;
  if (processor) {
    if (processor.port) processor.port.onmessage = null;
    processor.onaudioprocess = null;
    try { processor.disconnect(); } catch (_) {}
    processor = null;
  }
  if (sourceNode) { try { sourceNode.disconnect(); } catch (_) {} sourceNode = null; }
  if (stream) { stream.getTracks().forEach((t) => t.stop()); stream = null; }
  // Keep the context (and loaded worklet module) warm but suspended:
  // reopening the audio device is part of start latency.
  if (audioCtx && audioCtx.state === 'running') {
    audioCtx.suspend().catch(() => {});
  }
}

function mergedPcm16k() {
  const pcm = wholeBuf.slice(0, wholeLen);
  wholeLen = 0;
  return pcm;
}

// Cancel: settle any in-flight live update, then main removes the
// provisional text and puts back the originally selected text it
// replaced (when captured), restoring the user's clipboard. With
// nothing typed yet the target's selection is still intact and main
// leaves it untouched.
async function clearProvisional() {
  // The native queue serializes cancel behind any already submitted write.
  // Drop delayed partials instead of inserting new text while cancelling.
  resetLive();
  await api.liveCancel();
}

async function stopAndTranscribe() {
  if (state !== 'recording') return;
  setState('transcribing', 'transcribing');
  await flushCapture(); // tail block lands while state blocks new typing
  stopCapture();
  if(recordingLang==='auto' || detection) await identify();
  drainAudio(true); // final partial frame, queued before 'finish'
  sessionActive = false;
  const pcm = mergedPcm16k();
  if (pcm.length < 16000 * 0.3) {
    await clearProvisional();
    feedback('error', 'tooShort');
    scheduleWarmUnload();
    return;
  }
  try {
    let rawText = '';
    if (sessionReady && worker) {
      try {
        const events = await requestFinish();
        applyEvents(events);
        rawText = liveText();
      } catch (e) {
        console.warn('live finish failed, whole-recording fallback:', e);
        rawText = await transcribeWhole(pcm, recordingLang);
      }
    } else {
      rawText = await transcribeWhole(pcm, recordingLang);
    }
    // Final-text pipeline: emoji commands first (so «ایموجی علامت
    // سوال» is ❓), then punctuation commands (bare «علامت سوال» is
    // ؟), then domain English terms (Persian model), then conservative
    // sentence tone (explicit marks win).
    const text = Dictation.process(String(rawText || '').trim(),recordingLang,speech,true);
    if (!text) {
      await clearProvisional();
      feedback('error', 'noSpeech');
      return;
    }
    bar.title = text;
    customTitle = true;
    if (liveTypedText || liveTargetText || liveCoalescer.pending || liveCoalescer.broken) {
      // Correct the provisional text in place (emoji commands included),
      // then give the user their clipboard back.
      const ok = await finaliseLive(text);
      if (ok) {
        await api.liveEnd(text);
        feedback('done', 'pasted', 2600);
      } else {
        await api.liveAbandon(text);
        feedback(speech.copyClipboard ? 'done' : 'error', speech.copyClipboard ? 'inClipboard' : 'convertError', 2600);
      }
    } else {
      const res = await api.pasteText(text);
      feedback(res.pasted || speech.copyClipboard ? 'done' : 'error', res.pasted ? 'pasted' : speech.copyClipboard ? 'inClipboard' : 'convertError', 2600);
    }
  } catch (e) {
    console.error(e);
    bar.title = t('errorTitle') + e.message;
    customTitle = true;
    await clearProvisional().catch(() => {});
    feedback('error', 'convertError', 4000);
  } finally {
    scheduleWarmUnload(); // keep warm for the next dictation, then free
  }
}

let starting = false;
async function toggle() {
  if (starting) return;
  if (state === 'recording') stopAndTranscribe();
  else if (state !== 'transcribing') {
    starting = true;
    try { await startRecording(); } finally { starting = false; }
  }
}

// Keep pointer capture on the microphone so an ordinary click still reaches it.
let suppressClick = false;
if (compact) {
  let press = null;
  mic.addEventListener('pointerdown', e => {
    if (e.button !== 0 || !e.isPrimary) return;
    suppressClick = false;
    mic.setPointerCapture(e.pointerId);
    press = {id:e.pointerId, x:e.screenX, y:e.screenY,
      offset:[e.clientX/innerWidth-.5, e.clientY/innerHeight-.5]};
  });
  mic.addEventListener('pointermove', e => {
    if (press?.id !== e.pointerId || !(e.buttons & 1)) return;
    if (!suppressClick && Math.hypot(e.screenX-press.x,e.screenY-press.y)<5) return;
    if (press.lastX===e.screenX && press.lastY===e.screenY) return;
    press.lastX=e.screenX;
    press.lastY=e.screenY;
    suppressClick = true;
    mic.style.cursor = 'grabbing';
    api.dragMove(press.offset);
  });
  function release(e) {
    if (press?.id !== e.pointerId) return;
    if (e.type==='pointerup' && Math.hypot(e.screenX-press.x,e.screenY-press.y)>=5) suppressClick=true;
    if (suppressClick) api.dragEnd(press.offset);
    press = null;
    mic.style.cursor = '';
  }
  for (const event of ['pointerup','pointercancel','lostpointercapture']) mic.addEventListener(event,release);
}

let drag = null;
mic.addEventListener('click', ev => {
  ev.stopPropagation();
  if (suppressClick) { suppressClick = false; return; }
  if (ev.button === 0) toggle();
});
bar.addEventListener('pointerdown', (ev) => {
  if (compact || ev.button !== 0 || ev.target.closest('button')) return;
  drag = { x: ev.screenX, y: ev.screenY, moved: false };
  bar.setPointerCapture(ev.pointerId);
});
bar.addEventListener('pointermove', (ev) => {
  if (!drag) return;
  const dx = ev.screenX - drag.x;
  const dy = ev.screenY - drag.y;
  if (!drag.moved && Math.hypot(dx, dy) < 5) return;
  drag.moved = true;
  drag.x = ev.screenX;
  drag.y = ev.screenY;
  api.moveBy(dx, dy);
});
bar.addEventListener('pointerup', () => {
  if (!drag) return;
  const wasDrag = drag && drag.moved;
  drag = null;
  if (wasDrag) api.dragEnd(); // snap to nearest edge + persist
});
bar.addEventListener('pointercancel', () => { drag = null; });
bar.addEventListener('contextmenu', (ev) => {
  ev.preventDefault();
  api.showMenu(); // theme radio items live here (and in the tray menu)
});
themeBtn.addEventListener('pointerdown', (ev) => ev.stopPropagation());
themeBtn.addEventListener('click', (ev) => {
  ev.stopPropagation();
  api.toggleTheme(); // main persists + echoes back via onTheme
});
langBtn.addEventListener('pointerdown', (ev) => ev.stopPropagation());
langBtn.addEventListener('click', (ev) => {
  ev.stopPropagation();
  if (state === 'recording' || state === 'transcribing') return;
  api.toggleLanguage(); // main persists + echoes back via onLanguage
});
modeBtn.addEventListener('pointerdown', (ev) => ev.stopPropagation());
modeBtn.addEventListener('click', (ev) => {
  ev.stopPropagation();
  if (state === 'recording' || state === 'transcribing') return;
  api.toggleInsertMode(); // main persists + echoes via onInsertMode
});

// ---- init: settings only — no model, no timers, no animation at idle -------

api.onToggle(toggle);
api.onVisibility?.((visible) => {
  if (visible) void mic.offsetWidth;
  document.body.classList.toggle('mic-visible',visible);
});
api.onCancel?.(async () => {
  if (state !== 'recording') return;
  setState('transcribing','transcribing');
  stopCapture();
  liveGeneration++;
  sessionActive = sessionReady = false;
  wholeLen = 0;
  try { await clearProvisional(); }
  finally { resetLive(); setState('idle'); scheduleWarmUnload(); }
});
api.onNextMessage?.(async () => {
  if (!speech.continuous || state !== 'recording' || switchingMessage) return;
  switchingMessage = true;
  sessionActive = sessionReady = false;
  resetLive();
  wholeLen = 0;
  vad.reset();
  recordingLang=speech.modelLang;
  const generation=liveGeneration;
  startedAt = Date.now();
  try {
    await api.nextMessage();
    if (generation!==liveGeneration) return;
    if (state === 'recording' && recordingLang!=='auto') {
      const ok=await beginSession(recordingLang);
      if (generation===liveGeneration) sessionReady=ok;
    }
  } catch { if (generation===liveGeneration) sessionReady=false; }
  finally { switchingMessage = false; }
});
api.onTheme((theme) => { document.body.dataset.theme = theme; syncMode(); });
api.onEdge((edge) => { document.body.dataset.edge = edge; });
api.onLanguage((langs) => applyLanguage(langs));
api.onInsertMode((mode) => applyInsertMode(mode));
if (api.onSettingsUpdated) {
  api.onSettingsUpdated((s) => {
    preferences = {...preferences,...s};
    if (compact) document.documentElement.style.setProperty('--mic-opacity', (s.opacity ?? 95) / 100);
  });
}
api.getSettings().then((settings) => {
  preferences = settings;
  if (compact) document.documentElement.style.setProperty('--mic-opacity', (settings.opacity ?? 95) / 100);
  document.body.dataset.theme = settings.theme;
  document.body.dataset.edge = settings.edge;
  insertMode = settings.insertMode || 'replace';
  applyLanguage(settings); // also labels the mode chip
  syncMode();
}).catch(() => { applyLanguage(); syncMode(); });
syncMode();

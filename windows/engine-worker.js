// Engine Worker: TinyASR model lives here, kept WARM between dictations
// (renderer terminates it after an idle timeout or a language switch).
// Cold load (read 39 MB model + wasm instantiate + tinyasr_load) costs
// ~0.5 s before the first partial can exist; a warm session create is
// sub-millisecond, so repeat dictation starts recognising immediately —
// the Gboard behaviour. The renderer also pre-warms on hover-expand, the
// intent signal before a click.
//
// Protocol:
//   {type:'load', relaxed, plain, model, vad, lang}  (transferables)
//     -> {type:'ready', streaming, loadMs}
//   {type:'start'}   new live session on the warm engine
//     -> {type:'started', streaming}
//   {type:'audio', pcm}  16 kHz frame (transferable; buffer is recycled
//     back with {type:'recycle', buffer} after the push copies it into
//     wasm memory, so the renderer reuses a small pool, zero steady-state
//     allocation on the audio path)
//     -> {type:'events', events} when the session emits partial/commit
//   {type:'finish'}  -> {type:'finished', events}; engine stays warm
//   {type:'transcribe', pcm} -> {type:'result', text} (final-only fallback)
//   {type:'unload'}  dispose engine (renderer usually just terminate()s)
'use strict';
importScripts('engine.js');

let engine = null;
let session = null;
let streaming = false;

function startSession() {
  if (session) { try { session.free(); } catch (_) {} session = null; }
  streaming = false;
  if (!engine) return;
  try {
    session = engine.createSession();
    streaming = true;
  } catch (e) {
    session = null;
    console.warn('live session unavailable, final-only:', e);
  }
}

self.onmessage = (ev) => {
  const msg = ev.data || {};
  try {
    if (msg.type === 'load') {
      const t0 = performance.now();
      if (engine) { try { engine.dispose(); } catch (_) {} engine = null; }
      engine = self.TinyEngine.createEngine({
        wasmCandidates: [new Uint8Array(msg.relaxed), new Uint8Array(msg.plain)],
        modelBytes: new Uint8Array(msg.model),
        vadBytes: new Uint8Array(msg.vad),
        lang: msg.lang,
        beam: 0,
      }).init();
      startSession();
      self.postMessage({
        type: 'ready', streaming, loadMs: Math.round(performance.now() - t0),
      });
    } else if (msg.type === 'start') {
      startSession();
      self.postMessage({ type: 'started', streaming });
    } else if (msg.type === 'audio') {
      const pcm = new Float32Array(msg.pcm, 0,
        msg.length != null ? Math.min(msg.length, msg.pcm.byteLength / 4)
                           : undefined);
      let events = [];
      try {
        if (session) events = session.push(pcm);
      } finally {
        // Hand the buffer back for reuse before posting events, so the
        // renderer's pool refills even while it renders the partial.
        self.postMessage({ type: 'recycle', buffer: msg.pcm }, [msg.pcm]);
      }
      if (events.length) self.postMessage({ type: 'events', generation:msg.generation, events });
    } else if (msg.type === 'finish') {
      if (!session) throw new Error('no live session');
      const events = session.finish();
      session = null;
      streaming = false;
      self.postMessage({ type: 'finished', events });
    } else if (msg.type === 'transcribe') {
      if (!engine) throw new Error('engine not loaded');
      const { text } = engine.transcribe(new Float32Array(msg.pcm));
      self.postMessage({ type: 'result', text });
    } else if (msg.type === 'unload') {
      if (session) { try { session.free(); } catch (_) {} session = null; }
      if (engine) { try { engine.dispose(); } catch (_) {} engine = null; }
      streaming = false;
      self.postMessage({ type: 'unloaded' });
    }
  } catch (e) {
    self.postMessage({
      type: msg.type === 'load' ? 'load-error' : 'error',
      message: String((e && e.message) || e),
    });
  }
};

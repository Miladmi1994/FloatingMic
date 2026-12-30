// TinyASR engine wrapper — shared verbatim by the WebView2 renderer and the
// Node verification test. TinyASR C/WASM API:
//   tinyasr_alloc / tinyasr_load(model, vad) / tinyasr_file_new(M, lang, beam)
// opts.lang is the TinyASR language code for the loaded model ('fa' for
// fa.tzf, 'en' for en-fa); it must match the model file.
//   tinyasr_file_push(float32 16kHz chunks) / tinyasr_file_finish /
//   tinyasr_file_next -> JSON array of words ({w|word|text, ...})
// Live streaming uses the session API (tinyasr.h "Live audio"):
//   tinyasr_session_new(M, 'fa', tinyasr_clock(), beam, low_cpu, err, n)
//   tinyasr_session_push(session, pcm, n) / tinyasr_session_finish(session)
//     -> JSON events: {type:'commit',words} final words appended,
//        {type:'partial',open,tail} provisional words (replace previous
//        partial), {type:'replace',words}, {type:'eou',...}.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.TinyEngine = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  // wasmCandidates: array of Uint8Array, tried in order (relaxed-SIMD first,
  // plain as fallback — same order as transcribe.mjs).
  // modelBytes / vadBytes: Uint8Array of fa.tzf / silero_vad.onnx.
  function createEngine(opts) {
    var x = null;      // wasm exports
    var MEM = null;    // wasm memory
    var M = 0;         // tinyasr_models*
    var beam = opts.beam || 0;
    var langCode = /^[a-z]{2,3}([-_][\p{L}0-9]+)*$/u.test(opts.lang || '') ? opts.lang : 'fa';

    function mem() { return new Uint8Array(MEM.buffer); }
    function str(p) {
      if (!p) return null;
      var m = mem(), e = p;
      while (m[e]) e++;
      return new TextDecoder().decode(m.slice(p, e));
    }
    function put(bytes) {
      var p = x.tinyasr_alloc(bytes.length);
      mem().set(bytes, p); // re-read mem(): alloc may grow/detach the buffer
      return [p, bytes.length];
    }

    function init() {
      var lastErr = null;
      for (var i = 0; i < opts.wasmCandidates.length; i++) {
        try {
          var inst = new WebAssembly.Instance(
            new WebAssembly.Module(opts.wasmCandidates[i]),
            { env: { now: function () { return performance.now() / 1000; } } }
          );
          x = inst.exports;
          break;
        } catch (e) { lastErr = e; x = null; }
      }
      if (!x) throw new Error('TinyASR wasm failed to instantiate: ' + (lastErr && lastErr.message));
      MEM = x.memory;

      var model = put(opts.modelBytes);
      var vad = put(opts.vadBytes);
      var err = x.tinyasr_alloc(512);
      mem()[err] = 0;
      M = x.tinyasr_load(model[0], model[1], vad[0], vad[1], err, 512);
      if (!M) throw new Error('tinyasr_load failed: ' + (str(err) || 'unknown error'));
      return api;
    }

    // pcm: Float32Array, mono, 16 kHz. Returns { text, words }.
    function transcribe(pcm) {
      if (!M) throw new Error('engine not initialised');
      var lang = put(new TextEncoder().encode(langCode + '\0'));
      var err = x.tinyasr_alloc(512);
      mem()[err] = 0;
      var f = x.tinyasr_file_new(M, lang[0], beam, err, 512);
      var failure = f ? '' : str(err);
      x.tinyasr_dealloc(lang[0], lang[1]);
      x.tinyasr_dealloc(err, 512);
      if (!f) throw new Error('tinyasr_file_new failed: ' + (failure || 'unknown error'));
      var out = [];
      function drain() {
        for (var r; (r = x.tinyasr_file_next(f));) out.push(JSON.parse(str(r)));
      }
      try {
        for (var off = 0; off < pcm.length; off += 80000) {
          var ch = pcm.subarray(off, Math.min(off + 80000, pcm.length));
          pushPcm(f, ch, function (h, p, n) { x.tinyasr_file_push(h, p, n); });
          drain();
        }
        x.tinyasr_file_finish(f);
        drain();
      } finally {
        if (x.tinyasr_file_free) x.tinyasr_file_free(f);
      }
      var words = [];
      out.forEach(function (piece) {
        (Array.isArray(piece) ? piece : [piece]).forEach(function (w) {
          var t = (w && (w.w || w.word || w.text)) || '';
          if (t) words.push(t);
        });
      });
      return { text: words.join(' ').replace(/\s+/g, ' ').trim(), words: words, raw: out };
    }

    // Reusable wasm-side scratch for PCM pushes: live frames arrive every
    // ~64 ms, so alloc/dealloc per push is pure churn. Grows to the
    // largest frame seen, freed on dispose(). (MEM.buffer may detach on
    // growth inside alloc, so the view is rebuilt per push.)
    var scratch = 0;
    var scratchSamples = 0;
    function pushPcm(handle, pcm, pushFn) {
      if (pcm.length > scratchSamples) {
        if (scratch) x.tinyasr_dealloc(scratch, scratchSamples * 4);
        scratch = x.tinyasr_alloc(pcm.length * 4);
        scratchSamples = pcm.length;
      }
      new Float32Array(MEM.buffer, scratch, pcm.length).set(pcm);
      return pushFn(handle, scratch, pcm.length);
    }

    // Live session: push 16 kHz chunks as they are captured, get partial /
    // commit events back per push; finish() flushes the final commit.
    function createSession() {
      if (!M) throw new Error('engine not initialised');
      if (!x.tinyasr_session_new) throw new Error('streaming session API unavailable');
      var lang = put(new TextEncoder().encode(langCode + '\0'));
      var err = x.tinyasr_alloc(512);
      mem()[err] = 0;
      var clock = x.tinyasr_clock ? x.tinyasr_clock() : 0;
      var s = x.tinyasr_session_new(M, lang[0], clock, beam, 0, err, 512);
      var failure = s ? '' : str(err);
      x.tinyasr_dealloc(lang[0], lang[1]);
      x.tinyasr_dealloc(err, 512);
      if (!s) throw new Error('tinyasr_session_new failed: ' + (failure || 'unknown error'));
      var closed = false;
      function events(jsonPtr) {
        var json = str(jsonPtr);
        if (!json) return [];
        var parsed = JSON.parse(json);
        return Array.isArray(parsed) ? parsed : [parsed];
      }
      return {
        push: function (pcm) {
          if (closed || !pcm.length) return [];
          return events(pushPcm(s, pcm, function (h, p, n) {
            return x.tinyasr_session_push(h, p, n);
          }));
        },
        finish: function () {
          if (closed) return [];
          closed = true;
          try { return events(x.tinyasr_session_finish(s)); }
          finally { if (x.tinyasr_session_free) x.tinyasr_session_free(s); }
        },
        free: function () {
          if (closed) return;
          closed = true;
          if (x.tinyasr_session_free) x.tinyasr_session_free(s);
        },
      };
    }

    // Free the loaded models and drop every reference so the wasm instance
    // (and its memory) can be garbage-collected. Used by the renderer's
    // inline fallback path; the Worker path unloads via worker.terminate().
    function dispose() {
      try {
        if (x && scratch) x.tinyasr_dealloc(scratch, scratchSamples * 4);
        if (x && M && x.tinyasr_free) x.tinyasr_free(M);
      } catch (e) {}
      scratch = 0; scratchSamples = 0;
      M = 0; x = null; MEM = null; opts = null;
    }

    var api = { init: init, transcribe: transcribe, createSession: createSession, dispose: dispose, lang: langCode };
    return api;
  }

  // Words -> text: space-separated unless a word carries join=true
  // (punctuation/paragraph pieces from the library).
  function wordsToText(words) {
    var out = '';
    (words || []).forEach(function (w) {
      var t = (w && (w.text || w.w || w.word)) || '';
      if (!t) return;
      if (out && !(w && w.join)) out += ' ';
      out += t;
    });
    return out.replace(/[ \t]+/g, ' ').trim();
  }

  return { createEngine: createEngine, wordsToText: wordsToText };
});

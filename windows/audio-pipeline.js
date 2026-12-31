// Audio pipeline primitives for low-latency live typing, shared by the
// renderer (window.AudioPipeline) and the Node tests (module.exports),
// same UMD pattern as engine.js / live-diff.js.
//
// Capture path (Gboard-style small quanta end to end):
//   AudioWorklet 128-sample render quanta -> ~32 ms blocks (transferable,
//   buffer pool) -> stateful resampler -> ring buffer -> 512-sample
//   (32 ms @16 kHz) frames -> transferable -> engine Worker session.push.
// The old path was ScriptProcessor(4096) on the UI thread: 256 ms of
// audio per callback at 16 kHz, plus a fresh copy per hop.
//
// VAD here is a lightweight energy endpoint detector used ONLY to flush
// the held partial tail when the speaker pauses (endpointing). Audio is
// never gated on it — TinyASR's internal Silero VAD decides what is
// speech, and gating here would risk clipping word onsets.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.AudioPipeline = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  // ---- ring buffer -------------------------------------------------------
  // Fixed-capacity Float32 ring. Live audio: when full, the OLDEST samples
  // are overwritten (fresh speech beats stale speech) and the drop count
  // is reported so callers can notice a stalled consumer.
  function createRingBuffer(capacity) {
    var cap = Math.max(1, Math.floor(capacity) || 1);
    var buf = new Float32Array(cap);
    var head = 0; // index of oldest sample
    var size = 0;
    return {
      capacity: cap,
      available: function () { return size; },
      clear: function () { head = 0; size = 0; },
      // Returns number of samples dropped (overwritten / skipped).
      push: function (data) {
        var dropped = 0;
        var src = data;
        if (src.length > cap) { // keep only the newest `cap` samples
          dropped += src.length - cap;
          src = src.subarray(src.length - cap);
        }
        if (size + src.length > cap) {
          var over = size + src.length - cap;
          dropped += over;
          head = (head + over) % cap;
          size -= over;
        }
        var tail = (head + size) % cap;
        var first = Math.min(src.length, cap - tail);
        buf.set(src.subarray(0, first), tail);
        if (first < src.length) buf.set(src.subarray(first), 0);
        size += src.length;
        return dropped;
      },
      // Copy out up to n samples (fewer if less is buffered) into `out`
      // (allocated when omitted). Returns the filled view, or null if empty.
      read: function (n, out) {
        if (!size) return null;
        var count = Math.min(n, size);
        var dst = out && out.length >= count ? out.subarray(0, count)
                                             : new Float32Array(count);
        var first = Math.min(count, cap - head);
        dst.set(buf.subarray(head, head + first), 0);
        if (first < count) dst.set(buf.subarray(0, count - first), first);
        head = (head + count) % cap;
        size -= count;
        return dst;
      },
    };
  }

  // ---- stateful resampler --------------------------------------------------
  // Linear interpolation with phase + last-sample carry across chunks, so
  // block boundaries don't click or drift (the old per-chunk resampler
  // restarted its phase every 4096 samples). Exact pass-through when the
  // rates already match (the common case: AudioContext at 16 kHz).
  function createResampler(fromRate, toRate) {
    var ratio = fromRate / toRate;
    var pos = 0;    // fractional read position in the virtual stream
    var prev = 0;   // last sample of the previous chunk
    var havePrev = false;
    return {
      fromRate: fromRate,
      toRate: toRate,
      reset: function () { pos = 0; prev = 0; havePrev = false; },
      process: function (data) {
        if (!data.length) return new Float32Array(0);
        if (ratio === 1) return data;
        // Virtual stream = [prev] + data when continuing, so interpolation
        // at the seam uses the real previous sample. `pos` is measured in
        // that virtual stream; after consuming, rebase it to the next one.
        var base = havePrev ? 1 : 0;
        var total = base + data.length;
        var outLen = Math.max(0, Math.floor((total - 1 - pos) / ratio) + 1);
        var out = new Float32Array(outLen);
        for (var i = 0; i < outLen; i++) {
          var p = pos + i * ratio;
          var i0 = Math.floor(p);
          var frac = p - i0;
          var a = i0 === 0 && havePrev ? prev : data[i0 - base];
          var j = i0 + 1;
          var b = j < total ? (j === 0 ? prev : data[j - base]) : a;
          out[i] = a + (b - a) * frac;
        }
        pos = pos + outLen * ratio - total + 1; // rebase: next virtual[0]=last
        prev = data[data.length - 1];
        havePrev = true;
        return out;
      },
    };
  }

  // ---- energy VAD / endpoint detector --------------------------------------
  // Feed one RMS value per capture block (~32 ms). Adaptive noise floor:
  // Learn a stationary floor even during apparent speech. A fluctuating
  // voice resets the calibration window; no PCM is buffered or discarded.
  // Events: 'speech-start' (after minSpeechMs of voiced audio),
  //         'endpoint'     (endpointSilenceMs of quiet after speech),
  //         'long-silence' (longSilenceMs of quiet after speech, once).
  function createVad(opts) {
    opts = opts || {};
    var absThreshold = opts.absThreshold != null ? opts.absThreshold : 0.006;
    var floorMult = opts.floorMult != null ? opts.floorMult : 1.25;
    var minSpeechMs = opts.minSpeechMs != null ? opts.minSpeechMs : 64;
    var endpointSilenceMs = opts.endpointSilenceMs != null ? opts.endpointSilenceMs : 650;
    var longSilenceMs = opts.longSilenceMs != null ? opts.longSilenceMs : 2500;
    var floor = absThreshold / floorMult;
    var low=Infinity,high=0,stableMs=0,voiced=false;
    var voicedMs = 0;    // consecutive voiced time in current burst
    var silenceMs = 0;   // consecutive quiet time since last voiced block
    var inSpeech = false;
    var longFired = false;
    return {
      reset: function () {
        floor = absThreshold / floorMult;
        low=Infinity;high=stableMs=0;voiced=false;
        voicedMs = 0; silenceMs = 0; inSpeech = false; longFired = false;
      },
      get inSpeech() { return inSpeech; },
      get voiced() { return voiced; },
      get steadyNoise() { return floor>=absThreshold && stableMs>=720; },
      get noiseFloor() { return floor; },
      // rms: block RMS (0..1), dtMs: block duration. Returns event names[].
      push: function (rms, dtMs) {
        var events = [];
        low=Math.min(low,rms);high=Math.max(high,rms);
        if(high>low*1.24) { low=high=rms;stableMs=0; }
        stableMs+=dtMs;
        if(stableMs>=720) floor=(low+high)/2;
        var threshold = Math.max(absThreshold, floor * floorMult);
        voiced=rms>=threshold;
        if (voiced) {
          voicedMs += dtMs;
          silenceMs = 0;
          longFired = false;
          if (!inSpeech && voicedMs >= minSpeechMs) {
            inSpeech = true;
            events.push('speech-start');
          }
        } else {
          // Track the room only while quiet: fall fast, rise slowly.
          floor += (rms - floor) * (rms < floor ? 0.3 : 0.02);
          if (floor < 1e-5) floor = 1e-5;
          voicedMs = 0;
          if (inSpeech) {
            silenceMs += dtMs;
            if (silenceMs >= endpointSilenceMs && silenceMs - dtMs < endpointSilenceMs) {
              events.push('endpoint');
            }
            if (!longFired && silenceMs >= longSilenceMs) {
              longFired = true;
              events.push('long-silence');
            }
            if (silenceMs >= longSilenceMs) inSpeech = false;
          }
        }
        return events;
      },
    };
  }

  // RMS of a block (worklet computes its own; this is for fallback/tests).
  function rmsOf(data) {
    if (!data.length) return 0;
    var sum = 0;
    for (var i = 0; i < data.length; i++) sum += data[i] * data[i];
    return Math.sqrt(sum / data.length);
  }

  return {
    createRingBuffer: createRingBuffer,
    createResampler: createResampler,
    createVad: createVad,
    rmsOf: rmsOf,
  };
});

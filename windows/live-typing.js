// Live-typing stability + coalescing, shared by the renderer
// (window.LiveTyping) and the Node tests (module.exports).
//
// Gboard voice typing feels instant yet rarely rewrites text: it shows a
// fast partial in its own UI but only *commits* the stable prefix. Here
// the "UI" is another app reached by Backspace+paste, where every
// correction is visible flicker and a PowerShell round-trip, so the same
// split applies:
//   - committed words: typed immediately.
//   - partial words: a word is typed once it survives unchanged into the
//     next partial (common word-prefix of two consecutive partials) and
//     is no longer the last, still-forming word. The held tail is at
//     most ~1 word behind the voice.
//   - flush (VAD endpoint, pause, final): the whole partial is typed.
// Stable count is monotonic within a partial sequence, so typed text
// almost never needs backspacing; corrections land only on commit/replace
// or final, exactly like Gboard's commit step.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.LiveTyping = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  function wordText(w) {
    return (w && (w.text || w.w || w.word)) || '';
  }

  function createStableTracker(opts) {
    opts = opts || {};
    var holdWords = opts.holdWords != null ? opts.holdWords : 1;
    var holdMs = opts.holdMs != null ? opts.holdMs : 320;
    var prevPartial = [];  // word texts of previous partial
    var stable = 0;        // stable word count within current partial
    var heldSince = 0;     // when the current held tail first appeared
    var heldKey = '';
    return {
      reset: function () {
        prevPartial = []; stable = 0; heldSince = 0; heldKey = '';
      },
      // committed/partial: arrays of word objects ({text|w|word}) or
      // strings. Returns the word array that should be on screen now.
      // flush=true (endpoint/final) releases the held tail at once.
      observe: function (committed, partial, now, flush) {
        committed = committed || [];
        partial = partial || [];
        var texts = partial.map(function (w) {
          return typeof w === 'string' ? w : wordText(w);
        });
        if (flush) {
          stable = partial.length;
        } else {
          var common = 0;
          while (common < prevPartial.length && common < texts.length &&
                 prevPartial[common] === texts[common]) common++;
          var cap = Math.max(0, partial.length - holdWords);
          // Monotonic: never un-type a stable word because a later
          // partial briefly disagreed; commit/replace/final corrects it.
          stable = Math.min(Math.max(stable, Math.min(common, cap)),
                            partial.length);
          // A held tail that stops changing (speaker paused mid-word)
          // is released after holdMs so text doesn't sit invisible.
          var key = texts.slice(stable).join('\u0001');
          if (key !== heldKey) { heldKey = key; heldSince = now || 0; }
          if (key && now != null && now - heldSince >= holdMs) {
            stable = partial.length;
          }
        }
        prevPartial = texts;
        return committed.concat(partial.slice(0, stable));
      },
      // Call when committed grows / partial resets (commit, replace):
      // the new partial sequence starts its stability count from zero.
      partialReset: function () {
        prevPartial = []; stable = 0; heldSince = 0; heldKey = '';
      },
      get stableCount() { return stable; },
    };
  }

  // Latest-wins coalescer for paste/diff updates. At most one send in
  // flight and at most one send per minIntervalMs; targets that arrive
  // while a send is running or cooling down collapse into a single
  // follow-up send of the newest text (the old code waited a flat
  // 300 ms between sends even when the paste itself was fast).
  // send(target) -> Promise<boolean ok | 'retry'>. A temporary focus loss
  // leaves the latest target pending for the next partial or final flush.
  function createCoalescer(opts) {
    var send = opts.send;
    var minIntervalMs = opts.minIntervalMs != null ? opts.minIntervalMs : 90;
    var now = opts.now || function () { return Date.now(); };
    var setT = opts.setTimeout || setTimeout;
    var clearT = opts.clearTimeout || clearTimeout;
    var target = null;      // newest desired text (null = nothing pending)
    var sentText = null;    // last text confirmed on screen
    var inFlight = null;    // Promise of the running drain loop
    var timer = null;
    var wake = null;        // resolves the interval wait early (flush)
    var lastSentAt = -Infinity;
    var broken = false;
    var waiters = [];
    var generation = 0; // bumped by reset(): stale drains must not write

    function settle() {
      var ok = !broken && target === sentText;
      var ws = waiters; waiters = [];
      ws.forEach(function (w) { w(ok); });
    }
    function drain() {
      if (inFlight) return inFlight;
      var gen = generation;
      inFlight = (async function () {
        try {
          while (gen === generation && !broken &&
                 target !== null && target !== sentText) {
            var wait = minIntervalMs - (now() - lastSentAt);
            if (wait > 0 && lastSentAt !== -Infinity) {
              await new Promise(function (r) {
                wake = r;
                timer = setT(function () { wake = null; r(); }, wait);
              });
              if (timer !== null) { clearT(timer); timer = null; }
              wake = null;
              continue; // re-check: target may have moved on meanwhile
            }
            var t = target;
            lastSentAt = now();
            var ok = await send(t);
            if (gen !== generation) break;
            if (ok === 'retry') {
              if (target !== t) continue;
              break;
            }
            if (!ok) { broken = true; break; }
            sentText = t;
          }
        } catch (_) {
          if (gen === generation) broken = true;
        } finally {
          if (gen === generation) { inFlight = null; settle(); }
        }
        return !broken && target === sentText;
      })();
      return inFlight;
    }
    return {
      // Offer a new target text; sends as soon as interval/in-flight allow.
      push: function (text) {
        target = text;
        if (!broken && target !== sentText) drain();
      },
      // Send the newest target now (final/endpoint): skips the interval
      // wait for the *first* pending send by rewinding the clock.
      flush: function (text) {
        if (text != null) target = text;
        lastSentAt = -Infinity;
        if (wake) wake(); // cut the interval wait short
        if (broken || (!inFlight && target === sentText)) return Promise.resolve(!broken);
        var p = new Promise(function (r) { waiters.push(r); });
        drain();
        return p;
      },
      reset: function () {
        generation++;
        target = null; sentText = null; broken = false;
        lastSentAt = -Infinity;
        inFlight = null;
        if (timer !== null) { clearT(timer); timer = null; }
        if (wake) { var w = wake; wake = null; w(); }
        settle();
      },
      get broken() { return broken; },
      get sentText() { return sentText; },
      get targetText() { return target; },
      get pending() { return target !== null && target !== sentText; },
    };
  }

  return {
    createStableTracker: createStableTracker,
    createCoalescer: createCoalescer,
  };
});

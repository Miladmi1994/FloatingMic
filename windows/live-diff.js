// Live-typing diff: how to turn the provisional text already typed into
// the target app into the newest partial/final text, with the fewest
// keystrokes — keep the common prefix, Backspace the changed suffix,
// paste the new suffix. Shared by the renderer (window.LiveDiff) and the
// Node tests (module.exports), same UMD pattern as engine.js.
//
// Counts are grapheme clusters (Intl.Segmenter), which is what Backspace
// deletes in Chromium/Electron apps, browsers, Telegram and most modern
// Windows editors — including a whole emoji (😂, ❤️) per press. A few
// older editors delete one code point instead (e.g. ZWNJ separately), so
// a correction there can be off by a character; see README-WINDOWS.md.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.LiveDiff = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  var segmenter = null;
  try {
    segmenter = new Intl.Segmenter('fa', { granularity: 'grapheme' });
  } catch (_) { segmenter = null; }

  function graphemes(text) {
    var s = String(text || '');
    if (!s) return [];
    if (segmenter) {
      var out = [];
      var it = segmenter.segment(s);
      for (var part of it) out.push(part.segment);
      return out;
    }
    return Array.from(s); // code points: close enough without Segmenter
  }

  // diffUpdate(prevTyped, nextText) -> { backspaces, insert }
  // Applying it (Backspace x N, then paste `insert`) turns prevTyped into
  // nextText, assuming the cursor sits right after prevTyped.
  function diffUpdate(prevTyped, nextText) {
    var prev = graphemes(prevTyped);
    var next = graphemes(nextText);
    var common = 0;
    while (common < prev.length && common < next.length &&
           prev[common] === next[common]) common++;
    return {
      backspaces: prev.length - common,
      insert: next.slice(common).join(''),
    };
  }

  return { diffUpdate: diffUpdate, graphemes: graphemes };
});

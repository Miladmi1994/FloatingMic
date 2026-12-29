// Insertion bookkeeping for the main process (CommonJS, unit-tested).
//
// The renderer diffs provisional text against its own copy; the main
// process keeps an independent mirror of what it actually typed (only
// acked diffs count). That mirror is the safety boundary for the target
// app's document:
//   - a diff's Backspaces are clamped to the mirror length, so a buggy
//     or stale diff can never delete text that was already in the
//     document around the cursor / selection;
//   - the first insert lands on the target's selection (paste replaces
//     it) and every later diff only rewrites the dictated mirror;
//   - cancelling (no speech / too short / error) diffs the mirror back
//     to the originally selected text captured before recording, when
//     one was captured and an insert actually replaced it. If nothing
//     was typed yet the selection is still intact in the target app and
//     cancel must not touch it.
//   - insert mode (persisted setting, default 'replace'): 'replace'
//     selects from the cursor (extending any selection) to the end of
//     the document with Ctrl+Shift+End (matching Android) just before
//     the first insert, so the dictation replaces that document tail
//     instead of pushing it along;
//     the tail is copied first (capturedTail) so cancel can put it
//     back. 'insert' is the classic behaviour: insert at the cursor,
//     replace only an explicit selection, keep everything after.
'use strict';

const { diffUpdate, graphemes } = require('./live-diff');

// Selections longer than this are not captured for cancel-restore
// (re-pasting a huge selection on cancel would be worse than losing it;
// the dictation itself still replaces it like a normal paste).
const MAX_SELECTION_CHARS = 20000;

// A hover capture (taken before the click that may steal activation)
// stays usable while the pointer is still on the bar, or briefly after
// leaving it (tray / menu start). Older than that it may point at an
// app the user has since left, so it is dropped instead of yanking
// focus back to the wrong window.
const CAPTURE_KEEP_MS = 20000;

function clampDiff(mirrorText, diff) {
  const maxBackspaces = graphemes(mirrorText).length;
  const backspaces = Math.max(
    0, Math.min(maxBackspaces, Math.floor(diff && diff.backspaces) || 0));
  return { backspaces, insert: String((diff && diff.insert) || '') };
}

function applyDiffToMirror(mirrorText, diff) {
  const d = clampDiff(mirrorText, diff);
  const kept = graphemes(mirrorText);
  return kept.slice(0, kept.length - d.backspaces).join('') + d.insert;
}

const INSERT_MODES = ['replace', 'insert'];

// Persisted insert-mode setting; anything unknown (incl. settings
// files from before the setting existed) means the 'replace' default.
function normalizeInsertMode(mode) {
  return INSERT_MODES.includes(mode) ? mode : 'replace';
}

// What cancel should turn the provisional mirror back into.
// Replace mode: once the document tail was selected (tailPrepared) and
// copied (capturedTail), cancel restores that tail — whether the
// first paste already replaced it (tailReplaced: diff the mirror
// back to the tail) or the paste failed and the tail is still
// sitting selected in the target (re-pasting it over itself just
// collapses the selection, text unchanged). An empty capturedTail
// means the cursor was already at the document end (or the app would
// not copy, e.g. a password field — then there is nothing we can
// restore). Insert mode: the originally selected text, as before.
function cancelTarget(opts) {
  opts = opts || {};
  // No length cap here (unlike a captured selection): the tail now
  // runs to the end of the document and can be arbitrarily long;
  // capping it would silently lose the tail on cancel.
  if (opts.tailPrepared && typeof opts.capturedTail === 'string' &&
      opts.capturedTail) {
    return opts.capturedTail;
  }
  const landed = !!opts.landed;
  const selection = opts.selection;
  if (landed && typeof selection === 'string' && selection &&
      selection.length <= MAX_SELECTION_CHARS) {
    return selection;
  }
  return '';
}

function cancelDiff(mirrorText, opts) {
  return diffUpdate(mirrorText, cancelTarget(opts));
}

// At recording start: a fresh capture (foreground was a real app, e.g.
// hotkey start) always wins. Otherwise keep the pre-click capture only
// while it is still plausibly the user's target (see above).
function captureDecision(opts) {
  if (opts && opts.adopted) return 'fresh';
  if (!opts || !opts.hasCapture) return 'clear';
  if (opts.hovered) return 'keep';
  if (Number.isFinite(opts.captureAgeMs) &&
      opts.captureAgeMs <= CAPTURE_KEEP_MS) return 'keep';
  return 'clear';
}

// Electron getNativeWindowHandle() -> decimal HWND string for the
// PowerShell helper protocol (null when unavailable).
function hwndFromBuffer(buf) {
  if (!buf || !buf.length) return null;
  try {
    if (buf.length >= 8) return buf.readBigUInt64LE(0).toString();
    return String(buf.readUInt32LE(0));
  } catch (_) {
    return null;
  }
}

module.exports = {
  INSERT_MODES,
  normalizeInsertMode,
  MAX_SELECTION_CHARS,
  CAPTURE_KEEP_MS,
  clampDiff,
  applyDiffToMirror,
  cancelTarget,
  cancelDiff,
  captureDecision,
  hwndFromBuffer,
};

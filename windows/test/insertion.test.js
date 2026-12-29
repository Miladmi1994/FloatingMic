'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { diffUpdate, graphemes } = require('../live-diff.js');
const {
  clampDiff, applyDiffToMirror, cancelTarget, cancelDiff,
  captureDecision, hwndFromBuffer, MAX_SELECTION_CHARS,
  normalizeInsertMode, INSERT_MODES,
} = require('../insertion.js');

// Minimal target-app document: text + selection/cursor, applying
// keystrokes the way a real editor does — Backspace deletes the
// selection if there is one, else one grapheme before the cursor;
// paste replaces the selection / inserts at the cursor.
function makeDoc(text, selStart, selEnd) {
  return { text, selStart, selEnd: selEnd == null ? selStart : selEnd };
}
function applyKeys(doc, diff, insertText) {
  let { text, selStart, selEnd } = doc;
  for (let i = 0; i < diff.backspaces; i++) {
    if (selStart !== selEnd) {
      text = text.slice(0, selStart) + text.slice(selEnd);
      selEnd = selStart;
    } else if (selStart > 0) {
      const before = graphemes(text.slice(0, selStart));
      before.pop();
      const head = before.join('');
      text = head + text.slice(selStart);
      selStart = selEnd = head.length;
    }
  }
  if (insertText) {
    text = text.slice(0, selStart) + insertText + text.slice(selEnd);
    selStart = selEnd = selStart + insertText.length;
  }
  return { text, selStart, selEnd };
}

// Drive a dictation the way main+renderer do: renderer diffs its
// provisional copy, main clamps to its mirror and mirrors acked diffs.
function dictate(doc, selection, targets) {
  let provisional = '';
  let mirror = '';
  let landed = false;
  for (const target of targets) {
    const diff = clampDiff(mirror, diffUpdate(provisional, target));
    doc = applyKeys(doc, diff, diff.insert);
    mirror = applyDiffToMirror(mirror, diff);
    provisional = target;
    if (diff.backspaces || diff.insert) landed = true;
  }
  return { doc, mirror, landed, selection };
}

test('selected text is replaced by first insert, surroundings intact', () => {
  // "hello WORLD foo", WORLD selected (offsets 6..11)
  const { doc } = dictate(makeDoc('hello WORLD foo', 6, 11), 'WORLD',
    ['سلام', 'سلام دنیا', 'سلام دنیا چطوری']);
  assert.equal(doc.text, 'hello سلام دنیا چطوری foo');
  assert.equal(doc.selStart, doc.selEnd); // cursor after dictated text
});

test('correction backspaces only the dictated suffix, mid-document', () => {
  // Cursor in the middle, model revises a word, then finalises.
  const { doc } = dictate(makeDoc('before  after', 7), null,
    ['سلام دونیا', 'سلام دنیا', 'سلام دنیا.']);
  assert.equal(doc.text, 'before سلام دنیا. after');
});

test('cancel restores the originally selected text', () => {
  const r = dictate(makeDoc('hello WORLD foo', 6, 11), 'WORLD',
    ['سلام', 'سلام دنیا']);
  const diff = cancelDiff(r.mirror,
    { landed: r.landed, selection: r.selection });
  const doc = applyKeys(r.doc, diff, diff.insert);
  assert.equal(doc.text, 'hello WORLD foo');
});

test('cancel with nothing typed leaves the selection untouched', () => {
  const diff = cancelDiff('', { landed: false, selection: 'WORLD' });
  assert.deepEqual(diff, { backspaces: 0, insert: '' });
  assert.equal(cancelTarget({ landed: false, selection: 'WORLD' }), '');
});

test('cancel without captured selection just removes provisional', () => {
  const r = dictate(makeDoc('x  y', 2), null, ['سلام دنیا']);
  const diff = cancelDiff(r.mirror, { landed: r.landed, selection: null });
  assert.equal(applyKeys(r.doc, diff, diff.insert).text, 'x  y');
});

test('oversized selection is not restored on cancel', () => {
  const big = 'a'.repeat(MAX_SELECTION_CHARS + 1);
  assert.equal(cancelTarget({ landed: true, selection: big }), '');
});

test('clamp: a stale diff can never backspace surrounding text', () => {
  // Renderer bug/staleness asks for 100 backspaces; mirror has 4
  // graphemes, so at most those 4 may be deleted.
  const diff = clampDiff('سلام', { backspaces: 100, insert: 'x' });
  assert.equal(diff.backspaces, 4);
  const doc = applyKeys(makeDoc('keep سلام keep', 9), diff, diff.insert);
  assert.equal(doc.text, 'keep x keep');
  assert.equal(applyDiffToMirror('سلام', { backspaces: 100, insert: 'x' }), 'x');
});

test('mirror tracks acked diffs incl. emoji graphemes', () => {
  let mirror = '';
  mirror = applyDiffToMirror(mirror, { backspaces: 0, insert: 'آفرین ❤️❤️' });
  mirror = applyDiffToMirror(mirror, diffUpdate(mirror, 'آفرین ❤️'));
  assert.equal(mirror, 'آفرین ❤️');
});

test('captureDecision: fresh wins, hover/recent kept, stale dropped', () => {
  assert.equal(captureDecision({ adopted: true }), 'fresh');
  assert.equal(captureDecision(
    { adopted: false, hasCapture: true, hovered: true, captureAgeMs: 9e9 }),
    'keep');
  assert.equal(captureDecision(
    { adopted: false, hasCapture: true, hovered: false, captureAgeMs: 5000 }),
    'keep');
  assert.equal(captureDecision(
    { adopted: false, hasCapture: true, hovered: false, captureAgeMs: 60000 }),
    'clear');
  assert.equal(captureDecision(
    { adopted: false, hasCapture: false, hovered: true, captureAgeMs: 0 }),
    'clear');
});

test('hwndFromBuffer: 64-bit and 32-bit handles', () => {
  const b8 = Buffer.alloc(8);
  b8.writeBigUInt64LE(0x123456789n);
  assert.equal(hwndFromBuffer(b8), '4886718345');
  const b4 = Buffer.alloc(4);
  b4.writeUInt32LE(12345);
  assert.equal(hwndFromBuffer(b4), '12345');
  assert.equal(hwndFromBuffer(null), null);
  assert.equal(hwndFromBuffer(Buffer.alloc(0)), null);
});


// ---- replace-from-cursor-to-end-of-document mode ---------------------
// Ctrl+Shift+End in the target (matching Android): selection extends
// from the cursor (or the selection's active end) to the end of the
// document, across lines. The first paste then replaces that tail;
// later live diffs rewrite only the mirror, exactly like insert mode.
function selectToDocumentEnd(doc) {
  return { ...doc, selEnd: doc.text.length };
}

test('replace mode: dictation replaces cursor-to-document-end, next lines gone', () => {
  // Cursor mid-line; tail runs through the following line too.
  let doc = makeDoc('hello OLD TAIL\nnext line', 6);
  doc = selectToDocumentEnd(doc);
  const capturedTail = doc.text.slice(doc.selStart, doc.selEnd);
  assert.equal(capturedTail, 'OLD TAIL\nnext line');
  const r = dictate(doc, null, ['سلام', 'سلام دنیا']);
  assert.equal(r.doc.text, 'hello سلام دنیا');
});

test('replace mode: cancel restores the copied document tail', () => {
  let doc = makeDoc('hello OLD TAIL\nnext line', 6);
  doc = selectToDocumentEnd(doc);
  const capturedTail = doc.text.slice(doc.selStart, doc.selEnd);
  const r = dictate(doc, null, ['سلام دنیا']);
  const diff = cancelDiff(r.mirror, {
    landed: r.landed, selection: null,
    tailPrepared: true, tailReplaced: true, capturedTail,
  });
  assert.equal(applyKeys(r.doc, diff, diff.insert).text,
    'hello OLD TAIL\nnext line');
});

test('replace mode: cancel restores a tail longer than MAX_SELECTION_CHARS', () => {
  // End-of-document tail can be arbitrarily long; the selection cap
  // must not drop it, or cancel would lose the tail for good.
  const capturedTail = 'x'.repeat(MAX_SELECTION_CHARS + 1);
  const diff = cancelDiff('سلام', {
    landed: true, selection: null,
    tailPrepared: true, tailReplaced: true, capturedTail,
  });
  assert.equal(diff.insert, capturedTail);
});

test('replace mode: existing selection extends to document end, cancel restores all', () => {
  // "WORLD" selected; Ctrl+Shift+End extends over " foo\nnext" too.
  let doc = makeDoc('hello WORLD foo\nnext', 6, 11);
  doc = selectToDocumentEnd(doc);
  const capturedTail = doc.text.slice(doc.selStart, doc.selEnd);
  assert.equal(capturedTail, 'WORLD foo\nnext');
  const r = dictate(doc, 'WORLD', ['سلام']);
  assert.equal(r.doc.text, 'hello سلام');
  const diff = cancelDiff(r.mirror, {
    landed: r.landed, selection: 'WORLD',
    tailPrepared: true, tailReplaced: true, capturedTail,
  });
  assert.equal(applyKeys(r.doc, diff, diff.insert).text,
    'hello WORLD foo\nnext');
});

test('replace mode: cursor already at document end behaves like insert', () => {
  let doc = makeDoc('hello ', 6);
  doc = selectToDocumentEnd(doc);
  assert.equal(doc.selStart, doc.selEnd); // nothing selected
  const r = dictate(doc, null, ['سلام']);
  assert.equal(r.doc.text, 'hello سلام');
  // Cancel with an empty captured tail just removes the provisional.
  const diff = cancelDiff(r.mirror, {
    landed: r.landed, selection: null,
    tailPrepared: true, tailReplaced: true, capturedTail: '',
  });
  assert.equal(applyKeys(r.doc, diff, diff.insert).text, 'hello ');
});

test('replace mode: failed first paste, cancel re-pastes tail over itself', () => {
  // Tail selected + copied, but the paste never landed (mirror '').
  let doc = makeDoc('hello OLD\nnext', 6);
  doc = selectToDocumentEnd(doc);
  const diff = cancelDiff('', {
    landed: false, selection: null,
    tailPrepared: true, tailReplaced: false, capturedTail: 'OLD\nnext',
  });
  assert.deepEqual(diff, { backspaces: 0, insert: 'OLD\nnext' });
  assert.equal(applyKeys(doc, diff, diff.insert).text, 'hello OLD\nnext');
});

test('insert mode: following text is kept (classic behaviour)', () => {
  const r = dictate(makeDoc('hello OLD TAIL', 6), null, ['سلام ']);
  assert.equal(r.doc.text, 'hello سلام OLD TAIL');
});

test('normalizeInsertMode: replace is the default', () => {
  assert.deepEqual(INSERT_MODES, ['replace', 'insert']);
  assert.equal(normalizeInsertMode('replace'), 'replace');
  assert.equal(normalizeInsertMode('insert'), 'insert');
  assert.equal(normalizeInsertMode(undefined), 'replace'); // old settings
  assert.equal(normalizeInsertMode('bogus'), 'replace');
});

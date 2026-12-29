// Run: node --test test/*.test.js   (from windows/app-src)
'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { pasteTextPreservingClipboard } = require('../clipboard-paste.js');

function fakeClipboard(initial = {}) {
  const state = { text: '', html: '', rtf: '', image: null, ...initial };
  return {
    state,
    readText: () => state.text,
    readHTML: () => state.html,
    readRTF: () => state.rtf,
    readImage: () => state.image || { isEmpty: () => true },
    writeText: (t) => { state.text = t; state.html = ''; state.rtf = ''; state.image = null; },
    write: (d) => {
      state.text = d.text || ''; state.html = d.html || '';
      state.rtf = d.rtf || ''; state.image = d.image || null;
    },
    clear: () => { state.text = ''; state.html = ''; state.rtf = ''; state.image = null; },
  };
}
const noDelay = async () => {};

test('paste replaces selection semantics: transcript on clipboard at Ctrl+V, user clipboard restored after', async () => {
  const clipboard = fakeClipboard({ text: 'user copy', html: '<b>user copy</b>' });
  let atPaste = null;
  const res = await pasteTextPreservingClipboard('سلام 😂😂😂', {
    clipboard,
    delay: noDelay,
    sendPaste: async () => { atPaste = clipboard.readText(); return true; },
  });
  assert.equal(atPaste, 'سلام 😂😂😂'); // what Ctrl+V inserts at the cursor
  assert.deepEqual(res, { ok: true, pasted: true, clipboardRestored: true });
  assert.equal(clipboard.state.text, 'user copy');
  assert.equal(clipboard.state.html, '<b>user copy</b>');
});

test('empty original clipboard is cleared again after paste', async () => {
  const clipboard = fakeClipboard();
  const res = await pasteTextPreservingClipboard('متن', {
    clipboard, delay: noDelay, sendPaste: async () => true,
  });
  assert.equal(res.clipboardRestored, true);
  assert.equal(clipboard.state.text, '');
});

test('image clipboard is preserved', async () => {
  const img = { isEmpty: () => false, id: 'img1' };
  const clipboard = fakeClipboard({ image: img });
  await pasteTextPreservingClipboard('متن', {
    clipboard, delay: noDelay, sendPaste: async () => true,
  });
  assert.equal(clipboard.state.image, img);
  assert.equal(clipboard.state.text, '');
});

test('failed paste leaves transcript on clipboard for manual Ctrl+V', async () => {
  const clipboard = fakeClipboard({ text: 'old' });
  const res = await pasteTextPreservingClipboard('متن جدید', {
    clipboard, delay: noDelay, sendPaste: async () => false,
  });
  assert.deepEqual(res, { ok: true, pasted: false, clipboardRestored: false });
  assert.equal(clipboard.state.text, 'متن جدید');
});

test('user copying something new during the restore window is not overwritten', async () => {
  const clipboard = fakeClipboard({ text: 'old' });
  const res = await pasteTextPreservingClipboard('متن', {
    clipboard,
    sendPaste: async () => true,
    delay: async (ms) => { if (ms >= 400) clipboard.writeText('fresh user copy'); },
  });
  assert.equal(res.clipboardRestored, false);
  assert.equal(clipboard.state.text, 'fresh user copy');
});

test('empty text is a no-op', async () => {
  const clipboard = fakeClipboard({ text: 'old' });
  const res = await pasteTextPreservingClipboard('   ', {
    clipboard, delay: noDelay, sendPaste: async () => true,
  });
  assert.equal(res.ok, false);
  assert.equal(clipboard.state.text, 'old');
});


test('dictated newlines (خط جدید) survive the paste, spaces trimmed', async () => {
  const clipboard = fakeClipboard({ text: 'old' });
  let atPaste = null;
  const res = await pasteTextPreservingClipboard('  سلام\n', {
    clipboard,
    delay: noDelay,
    sendPaste: async () => { atPaste = clipboard.readText(); return true; },
  });
  assert.equal(atPaste, 'سلام\n');
  assert.equal(res.pasted, true);
  assert.equal(clipboard.state.text, 'old');
});

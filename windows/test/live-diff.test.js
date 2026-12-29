// Run: node --test test/*.test.js   (from windows/app-src)
'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { diffUpdate, graphemes } = require('../live-diff.js');

// Simulate applying a diff the way the target app would: Backspace deletes
// one grapheme cluster, then the insert is pasted at the cursor.
function applyDiff(prev, diff) {
  const kept = graphemes(prev).slice(0, graphemes(prev).length - diff.backspaces);
  return kept.join('') + diff.insert;
}

const cases = [
  // [already typed, new partial/final]
  ['', 'سلام'],
  ['سلام', 'سلام حاجی'],
  ['سلام.', 'سلام حاجی،'],               // punctuation revision
  ['سلام حاجی، امروز چی؟', 'سلام حاجی، امروز دوشنبه است.'],
  ['مدل گفتیم', 'مدل گفتار به متن'],
  ['سه تا قلب', '❤️❤️'],                  // emoji finalisation
  ['سه تا ایموجی خنده', '😂😂😂'],
  ['سلام حاجی', 'سلام حاجی'],             // no change
  ['سلام حاجی', ''],                      // provisional cleared
  ['می‌کنیم', 'می‌کنیم تا ببینیم'],       // ZWNJ word grows
  ['نمی‌خواهم', 'نمی‌خواهم بروم'],
  ['آفرین ❤️❤️', 'آفرین ❤️❤️❤️'],
  ['test', 'test سلام'],
];

for (const [prev, next] of cases) {
  test(`${JSON.stringify(prev)} -> ${JSON.stringify(next)}`, () => {
    const diff = diffUpdate(prev, next);
    assert.equal(applyDiff(prev, diff), next);
  });
}

test('append-only update needs no backspaces', () => {
  assert.deepEqual(diffUpdate('سلام', 'سلام حاجی'), { backspaces: 0, insert: ' حاجی' });
});

test('unchanged text is a no-op', () => {
  assert.deepEqual(diffUpdate('سلام', 'سلام'), { backspaces: 0, insert: '' });
});

test('emoji count as one grapheme each', () => {
  assert.equal(graphemes('😂😂❤️').length, 3);
  assert.deepEqual(diffUpdate('😂😂', '😂'), { backspaces: 1, insert: '' });
});

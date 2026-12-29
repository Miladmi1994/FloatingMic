// Run: node --test test/*.test.js   (from windows/app-src)
'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const Strings = require('../strings.js');
const { createEngine } = require('../engine.js');

test('both languages carry exactly the same keys', () => {
  assert.deepEqual(
    Object.keys(Strings.STRINGS.en).sort(),
    Object.keys(Strings.STRINGS.fa).sort()
  );
  for (const lang of Strings.LANGS) {
    for (const [key, value] of Object.entries(Strings.STRINGS[lang])) {
      assert.equal(typeof value, 'string', lang + '.' + key);
      assert.ok(value.length > 0, lang + '.' + key + ' empty');
    }
  }
});

test('t / dir / chip / normalizeLang', () => {
  assert.equal(Strings.t('fa', 'ready'), 'آماده');
  assert.equal(Strings.t('en', 'ready'), 'Ready');
  assert.equal(Strings.t('xx', 'ready'), 'آماده'); // unknown lang -> fa
  assert.equal(Strings.t('en', 'no-such-key'), 'no-such-key');
  assert.equal(Strings.dir('fa'), 'rtl');
  assert.equal(Strings.dir('en'), 'ltr');
  assert.equal(Strings.chip('fa'), 'فا');
  assert.equal(Strings.chip('en'), 'EN');
  assert.equal(Strings.normalizeLang('en'), 'en');
  assert.equal(Strings.normalizeLang('de'), 'fa');
  assert.equal(Strings.normalizeLang(null, 'en'), 'en');
});

test('engine language code: en kept, missing/invalid falls back to fa', () => {
  assert.equal(createEngine({ lang: 'en' }).lang, 'en');
  assert.equal(createEngine({ lang: 'fa' }).lang, 'fa');
  assert.equal(createEngine({}).lang, 'fa');
  assert.equal(createEngine({ lang: 'en; rm' }).lang, 'fa');
});

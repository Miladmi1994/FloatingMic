'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { applyEnglishTerms } = require('../english-terms.js');

test('replaces technical terms across domains while keeping ordinary Persian loanwords', () => {
  assert.equal(
    applyEnglishTerms('اینو کامیت و پوش کن ولی فلان مسئله کنسل شد'),
    'اینو commit و push کن ولی فلان مسئله کنسل شد'
  );
  assert.equal(
    applyEnglishTerms('طراحی فیگما و سئو سایت آماده است'),
    'طراحی Figma و SEO سایت آماده است'
  );
  assert.equal(
    applyEnglishTerms('جواب ام‌آرآی و سی‌تی اسکن رسید'),
    'جواب MRI و CT scan رسید'
  );
  assert.equal(
    applyEnglishTerms('پول ریکوئست روی گیت‌هاب مرج شد'),
    'pull request روی GitHub merge شد'
  );
});

test('supports custom additions, overrides, and exclusions', () => {
  const rules = 'فولدر=folder\n-پوش\nکامیت=COMMIT';
  assert.equal(
    applyEnglishTerms('این فولدر را کامیت و پوش کن', rules),
    'این folder را COMMIT و پوش کن'
  );
});

test('handles empty / non-string inputs safely', () => {
  assert.equal(applyEnglishTerms(''), '');
  assert.equal(applyEnglishTerms(null), null);
  assert.equal(applyEnglishTerms(undefined), undefined);
});

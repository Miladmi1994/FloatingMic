'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { applyEnglishTerms } = require('../english-terms.js');
test('every shared alias works in a Persian sentence', () => {
  const rows = require('node:fs').readFileSync(require('node:path').join(__dirname, '../../glossary/terms.txt'), 'utf8');
  for (const row of rows.trim().split(/\r?\n/)) {
    const [target, forms] = row.split('=');
    for (const form of forms.split('|')) {
      assert.equal(applyEnglishTerms(`این ${form} است.`), `این ${target} است.`, form);
    }
  }
});
test('mixed dictation: connected forms, long acronyms, variants and suffixes',()=>{
  assert.equal(applyEnglishTerms('چت جی پی تی و سی آی سی دی روی گیتهاب'),'ChatGPT و CI/CD روی GitHub');
  assert.equal(applyEnglishTerms('ایپی‌آی‌ها و پول ریکوست‌های من'),'API‌ها و pull request‌های من');
  assert.equal(applyEnglishTerms('گیت هاب و گیت‌هاب','-گیتهاب'),'گیت هاب و گیت‌هاب');
  assert.equal(applyEnglishTerms('این کار را پیش ببر، راست میگی؟'),'این کار را پیش ببر، راست میگی؟');
  assert.equal(applyEnglishTerms('گوگل پلی و گیت هاب اکشنز، ام آر آی'),'Google Play و GitHub Actions، MRI');
  assert.equal(applyEnglishTerms('گیت\nهاب، گیت‌هاب','گیتهاب=GH'),'Git\nهاب، GH');
});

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

'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
global.EmojiCommands = require('../emoji-commands');
global.PunctuationCommands = require('../punctuation-commands');
global.SpeechText = require('../speech-text');
global.EnglishTerms = require('../english-terms');
require('../../android/assets/dictation');
require('../../android/assets/lid');

for (const [input, expected, lang='fa', options={}] of [
  ['شماره موبایل صفر نه یک دو سه چهار پنج شش هفت هشت نه','شماره موبایل ۰۹۱۲ ۳۴۵ ۶۷۸۹'],
  ['شماره کارت ۰۰۰۰۱۲۳۴۵۶۷۸۹۰۱۲','شماره کارت ۰۰۰۰ ۱۲۳۴ ۵۶۷۸ ۹۰۱۲'],
  ['شماره کارت ۶۲۷۴ ۱۲۳۴ ۵۶۷۸ ۹۰۱۲','شماره کارت ۶۲۷۴ ۱۲۳۴ ۵۶۷۸ ۹۰۱۲'],
  ['شماره کارت صفر یک دو سه','شماره کارت ۰۱۲۳'],
  ['کد ۰۰ صفر دو سه','کد ۰۰۰۲۳'],
  ['کد 012 0 03','کد ۰۱۲۰۰۳'],
  ['کد 9999999999999999999','کد ۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹'],
  ['یک میلیون و پانصد هزار تومان','۱٬۵۰۰٬۰۰۰ تومان'],
  ['هزار و چهارصد و چهار','۱۴۰۴'],
  ['ساعت ده و نیم','ساعت ۱۰:۳۰'],
  ['ساعت بیست و سه و ده دقیقه','ساعت ۲۳:۱۰'],
  ['سه ممیز صفر پنج','۳.۰۵'],
  ['من یک کتاب دارم','من یک کتاب دارم'],
  ['نه ممنون','نه ممنون'],
  ['بیست و سه تا ایموجی خنده','😂'.repeat(23)],
  ['دو تا قلب و سه تا ستاره','❤️❤️ و ⭐⭐⭐'],
  ['پروژه من','FloatingMic','fa',{englishTermsCustom:'پروژه من=FloatingMic'}],
  ['سه ممیز صفر پنج','سه ممیز صفر پنج','fa',{spokenNumbers:false}],
  ['سلام تمام','سلام','fa',{autoStop:true,stopCommand:'تمام'}],
  ['سلام تمام','سلام تمام','fa',{autoStop:false,stopCommand:'تمام'}],
  ['one hundred and twenty five','125','en'],
  ['twenty-one dollars','21 dollars','en'],
  ['phone zero one two three','phone 0123','en'],
  ['two million three hundred thousand dollars','2,300,000 dollars','en'],
  ['one hundred','one hundred','fr'],
]) test(`live and final: ${input} → ${expected}`,()=>{
  for (const final of [false,true]) assert.equal(Dictation.process(input,lang,options,final),expected);
});

const edits = Object.entries(Dictation.defaults).map(e=>e.join('=')).join('\n');
for (const [input,expected] of [
  ['سلام مکث دیکته مخفی ادامه دیکته دوست من','سلام دوست من'],
  ['سلام مکث دیکته صدا','سلام'],
  ['سلام پیام بعدی خوبی','سلام\nخوبی'],
  ['سلام دنیا حذف کلمه آخر','سلام'],
  ['سلام دنیا حذف کلمه آخر برگردان ویرایش','سلام دنیا'],
  ['سلام پاک کن دیکته دوباره','دوباره'],
  ['سلام پاک کن دیکته',''],
]) test(`opt-in: ${input}`,()=>{
  assert.equal(Dictation.edits(input,''),input);
  assert.equal(Dictation.edits(input,edits),expected);
});

test('short or single-language audio skips detection',async()=>{
  const noFetch=()=>assert.fail('unexpected model load');
  assert.equal(await detectLanguage(noFetch,new Float32Array(1000),['fa','en']),'fa');
  assert.equal(await detectLanguage(noFetch,new Float32Array(24000),['auto','fa']),'fa');
});
test('pinned model catalog has safe, unique ids and SHA-256 digests',()=>{
  const {base,packs}=require('../../android/assets/packs.json');
  assert.match(base,/^https:\/\/huggingface\.co\/TelegramMessenger\/TinyASR\/resolve\/[0-9a-f]{40}\/models\/$/);
  assert.equal(packs.length,38);
  assert.equal(new Set(packs.map(p=>p.id)).size,packs.length);
  for(const p of packs){
    assert.match(p.id,/^[a-zA-Z0-9_-]+$/);
    assert.match(p.sha256,/^[a-f0-9]{64}$/);
    assert.ok(p.size>0 && p.size<96*1024*1024 && p.langs.length);
  }
});
test('both WebViews load the shared pipeline before use',()=>{
  for(const file of ['../renderer.html','../../android/assets/engine.html']){
    const html=fs.readFileSync(path.join(__dirname,file),'utf8');
    for(const script of ['dictation','lid','speech-text','english-terms','emoji-commands','punctuation-commands'])
      assert.ok(html.includes(`src="${script}.js"`),file+': '+script);
  }
});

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

const pairs=['شصت و سه','هفتاد و هفت','دوازده','سی و چهار','پنجاه و شش','هفتاد و هشت','نود','صفر پنج'];
const card='۶۳۷۷ ۱۲۳۴ ۵۶۷۸ ۹۰۰۵';
for(const sep of ['، ', ', ', ' ', ' و ', '. ', ' ... ', '،\n']) {
  test(`eight pairs separated by ${JSON.stringify(sep)}`,()=>{
    for(const prefix of ['', 'کارت بانکی ', 'شماره کارتم اینه ', 'لطفا '])
      for(const final of [false,true])
        assert.equal(Dictation.process(prefix+pairs.join(sep)+' هست','fa',{},final),prefix+card+' هست');
  });
}
test('short / incomplete / longer chains must not supply eight pairs',()=>{
  for(const words of [pairs.slice(0,7),[...pairs.slice(0,7),'پنج'],[...pairs,'ده']])
    assert.doesNotMatch(Dictation.numbers(words.join('، '),'fa'),/\d{4}( \d{4}){3}|[۰-۹]{4}( [۰-۹]{4}){3}/);
});
test('a three-digit group with a leading zero is not a pair',()=>{
  assert.equal(Dictation.numbers('077 05 15 27 18 46 75 09','fa'),'۰۷۷۰۵۱۵۲۷۱۸۴۶۷۵۰۹');
});
test('leading zero and exactly eight two-digit groups',()=>{
  assert.equal(Dictation.numbers('صفر یک 05 15 27 18 46 75 09','fa'),'۰۱۰۵ ۱۵۲۷ ۱۸۴۶ ۷۵۰۹');
  assert.equal(Dictation.numbers('صفر صفر 05 15 27 18 46 75 09','fa'),'۰۰۰۵ ۱۵۲۷ ۱۸۴۶ ۷۵۰۹');
});
for(const spokenNumbers of [false,true]) test('preserve technical tokens: '+spokenNumbers,()=>{
  const terms='user123@example.com UTF-8 v3.7 https://site.org/123?p=25 A_123 example.com/12 B2B';
  assert.equal(Dictation.process(terms+' عدد 123','fa',{spokenNumbers},true),terms+' عدد ۱۲۳');
  const url='https://www.site.com/123?a=12 www.site.com/a123 aaa123@example.com';
  assert.equal(Dictation.process('سلااام '+url+' 23','fa',{spokenNumbers,elongated:true},true),'سلام '+url+' ۲۳');
  const opaque='https://my-site.com/12/emoji/heart user123@colon.com http://example.com/comma/123';
  assert.equal(Dictation.process(opaque+' 23','fa',{spokenNumbers,elongated:true},true),opaque+' ۲۳');
  assert.equal(Dictation.process('user123@colon.com علامت سوال','fa',{spokenNumbers},true),'user123@colon.com؟');
  assert.equal(Dictation.process('hello comma bob123@colon.com','en',{spokenNumbers},true),'hello, bob123@colon.com');
  assert.equal(Dictation.process('سلام ویرگول v3.7','fa',{spokenNumbers},true),'سلام، v3.7');
});
test('a ninth pair after a card keyword cannot be dropped',()=>{
  assert.doesNotMatch(Dictation.numbers('کارت 63 77 12 34 56 78 90 05 و 10','fa'),/[۰-۹]{4}( [۰-۹]{4}){3}/);
});
for (const [input, expected, lang='fa', options={}] of [
  [pairs.join(' ').replaceAll(' و ','‌و'),card],
  [pairs.join(' ').replaceAll(' و ',' '),card],
  ['شماره کارتم اینه 6377123456789005','شماره کارتم اینه '+card],
  ['شماره کارت من اینه 6377123456789005','شماره کارت من اینه '+card],
  ['شماره کارت بانکی من اینه 6377123456789005','شماره کارت بانکی من اینه '+card],
  ['شماره کارت من اینه شش سه هفت هفت یک دو سه چهار پنج شش هفت هشت نه صفر صفر پنج','شماره کارت من اینه '+card],
  ['شماره کارتم اینه '+pairs.join('، '),'شماره کارتم اینه '+card],
  ['card number is 6377123456789005','card number is 6377 1234 5678 9005','en'],
  ['63 77 12 34 56 78 90 05','6377 1234 5678 9005','en'],
  ['سه ممیز پنج میلیون تومان','۳٬۵۰۰٬۰۰۰ تومان'],
  ['دو و نیم میلیون','۲٬۵۰۰٬۰۰۰'],
  ['یک و نیم ساعت','۱.۵ ساعت'],
  ['پنج صد تومان','۵۰۰ تومان'],
  ['دو میلیون پانصد هزار تومان','۲٬۵۰۰٬۰۰۰ تومان'],
  ['ساعت هشت سی','ساعت ۸:۳۰'],
  ['یک ماه گذشت','یک ماه گذشت'],['دو چشم دارد','دو چشم دارد'],['سه. قلب من','سه قلب من'],
  ['سه\nقلب من','سه\nقلب من'],['colon cancer','colon cancer','en'],['با گ شروع میشه','با گ شروع میشه'],
  ['وای فای قطعه','وای فای قطعه','fa',{englishTerms:false}],
  ['چه میشه','چه میشه'],
  ['سلام تمام ❤️','سلام','fa',{autoStop:true,stopCommand:'تمام'}],
  ['سلام بس کن! 👩‍💻','سلام','fa',{autoStop:true,stopCommand:'بس کن'}],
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
  // ZWNJ and glued-و compounds
  ['بیست‌وپنج هزار تومان','۲۵٬۰۰۰ تومان'],
  ['دویست‌وپنجاه هزار تومان','۲۵۰٬۰۰۰ تومان'],
  ['ساعت ده و بیست‌وپنج دقیقه','ساعت ۱۰:۲۵'],
  ['پنجاه‌وشش درصد','۵۶ درصد'],
  ['هزاروچهارصدوچهار','۱۴۰۴'],
  ['صفر نهصدودوازده سیصدوچهل‌وپنج شصت‌وهفت هشتادونه','۰۹۱۲ ۳۴۵ ۶۷۸۹'],
  // Non-number ZWNJ preservation
  ['نه‌تنها یک کتاب','نه‌تنها یک کتاب'],
  ['می‌روم','می‌روم'],
  // Colloquial Persian numbers, سی صد, و ربع
  ['پونصد هزار تومن','۵۰۰٬۰۰۰ تومن'],
  ['چارصد و پنجاه','۴۵۰'],
  ['هفصد و هشتاد','۷۸۰'],
  ['شیشصد و بیست','۶۲۰'],
  ['سی صد هزار تومن','۳۰۰٬۰۰۰ تومن'],
  ['یک و ربع میلیون','۱٬۲۵۰٬۰۰۰'],
  ['چارده درصد','۱۴ درصد'],
  ['هیفده درصد','۱۷ درصد'],
  // Leading-zero minutes
  ['ساعت هشت و صفر پنج','ساعت ۸:۰۵'],
  ['ساعت شش و صفر پنج دقیقه','ساعت ۶:۰۵'],
  // Phones with pauses and commas
  ['صفر نهصد و دوازده، سیصد و چهل و پنج، شصت و هفت، هشتاد و نه','۰۹۱۲ ۳۴۵ ۶۷۸۹'],
  ['شماره من ۰۹۱۲، ۳۴۵، ۶۷۸۹','شماره من ۰۹۱۲ ۳۴۵ ۶۷۸۹'],
  ['صفر نه یک دو، سه چهار پنج، شش هفت هشت نه','۰۹۱۲ ۳۴۵ ۶۷۸۹'],
  ['صفر نهصد و سی و پنج، دویست و چهل، صفر پنج، دوازده','۰۹۳۵ ۲۴۰ ۰۵۱۲'],
  ['شماره موبایلم صفر نهصد و دوازده، دویست و سی و چهار، پنجاه و شش، هفتاد و هشت','شماره موبایلم ۰۹۱۲ ۲۳۴ ۵۶۷۸'],
  ['تلفنم صفر بیست و یک، هشتاد و هشت، هفتاد و هفت، شصت و شش، پنجاه و پنج','تلفنم ۰۲۱ ۸۸۷۷ ۶۶۵۵'],
  ['شماره تلفن صفر بیست و یک ۲۲۳۳۴۴۵۵','شماره تلفن ۰۲۱ ۲۲۳۳ ۴۴۵۵'],
  // Cards: 4x4, 16x1, spoken 4-digit, mixed, extended context, commas
  ['۶۰۳۷، ۹۹۷۵، ۱۲۳۴، ۵۶۷۸','۶۰۳۷ ۹۹۷۵ ۱۲۳۴ ۵۶۷۸'],
  ['شماره کارت بانک ملت ۶۱۰۴، ۳۳۷۸، ۱۲۳۴، ۵۶۷۸','شماره کارت بانک ملت ۶۱۰۴ ۳۳۷۸ ۱۲۳۴ ۵۶۷۸'],
  ['شش صفر سه هفت، نه نه هفت پنج، یک دو سه چهار، پنج شش هفت هشت','۶۰۳۷ ۹۹۷۵ ۱۲۳۴ ۵۶۷۸'],
  ['شش هزار و سی و هفت، نه هزار و نهصد و هفتاد و پنج، هزار و دویست و سی و چهار، پنج هزار و ششصد و هفتاد و هشت','۶۰۳۷ ۹۹۷۵ ۱۲۳۴ ۵۶۷۸'],
  ['پنجاه بیست و دو، بیست و نه ده، یک دو سه چهار، پنج شش هفت هشت','۵۰۲۲ ۲۹۱۰ ۱۲۳۴ ۵۶۷۸'],
  ['کارت من ۵۰۲۲، ۲۹۱۰، ۱۲۳۴، ۵۶۷۸ هست','کارت من ۵۰۲۲ ۲۹۱۰ ۱۲۳۴ ۵۶۷۸ هست'],
  // Negative tests: national ID & non-phone 02 code
  ['کد ملی من صفر صفر یک دو سه چهار پنج شش هفت هشت','کد ملی من ۰۰۱۲۳۴۵۶۷۸'],
  ['کد ۰۲۱ ۸۸ ۷۷ ۶۶ ۵۵','کد ۰۲۱۸۸۷۷۶۶۵۵'],
  // Strip automatic ASR sentence-ending periods while keeping explicit commands, decimals, and technical dots
  ['سلام خوبی.','سلام خوبی'],
  ['سلام. فردا میام.','سلام فردا میام'],
  ['خط اول.\nخط دوم.','خط اول\nخط دوم'],
  ['تمام شد نقطه','تمام شد.'],
  ['سلام. نقطه','سلام.'],
  ['چرا دیر کردی نقطه','چرا دیر کردی.'],
  ['hello world.','hello world','en'],
  ['hello period','hello.','en'],
  ['3.14.','3.14','en'],
  ['سه ممیز پنج.','۳.۵'],
  ['v3.7 و example.com.','v3.7 و example.com'],
  ['bonjour tout le monde.','bonjour tout le monde','fr'],
]) test(`live and final: ${input} → ${expected}`,()=>{
  for (const final of [false,true]) assert.equal(Dictation.process(input,lang,options,final),expected);
});

test('auto-stripped period still allows final question tone',()=>{
  assert.equal(Dictation.process('چرا دیر کردی.','fa',{},false),'چرا دیر کردی');
  assert.equal(Dictation.process('چرا دیر کردی.','fa',{},true),'چرا دیر کردی؟');
});

test('edits preserves offsets when fold changes string length (Turkish İ)',()=>{
  assert.equal(Dictation.edits('İstanbul سلام حذف کلمه آخر', edits), 'İstanbul');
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
      assert.ok(html.includes(`src="${script}.js`),file+': '+script);
  }
});

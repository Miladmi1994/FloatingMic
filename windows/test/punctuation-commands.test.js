// Run: node --test test/*.test.js   (from windows/app-src)
'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const {
  applyPunctuationCommands, applySentenceTone, detectTone,
} = require('../punctuation-commands.js');
const { applyEmojiCommands } = require('../emoji-commands.js');

// The renderer final-text pipeline: emoji, then punctuation, then tone.
const pipeline = (text, lang) => applySentenceTone(
  applyPunctuationCommands(applyEmojiCommands(text)), lang || 'fa');

const casesFa = [
  // Every command, words never written, spacing correct.
  ['سلام علامت سوال', 'سلام؟'],
  ['سلام علامت تعجب', 'سلام!'],
  ['تمام شد نقطه', 'تمام شد.'],
  ['سلام نقطه خداحافظ', 'سلام. خداحافظ'],
  ['سلام ویرگول خداحافظ', 'سلام، خداحافظ'],
  ['یک نقطه ویرگول دو', 'یک؛ دو'],
  ['گفت دو نقطه سلام', 'گفت: سلام'],
  ['صبر کن سه نقطه', 'صبر کن…'],
  ['صبر کن سه نقطه ادامه بده', 'صبر کن… ادامه بده'],
  ['گفت پرانتز باز سلام پرانتز بسته ادامه', 'گفت (سلام) ادامه'],
  ['پرانتز سلام پرانتز', '(سلام)'], // bare پرانتز toggles by balance
  ['او گفت گیومه باز سلام گیومه بسته', 'او گفت «سلام»'],
  ['گیومه سلام گیومه', '«سلام»'], // bare گیومه toggles open/close
  ['گفت گیومه سلام گیومه و رفت', 'گفت «سلام» و رفت'],
  ['سلام خط تیره خداحافظ', 'سلام - خداحافظ'],
  ['خط اول خط جدید خط دوم', 'خط اول\nخط دوم'],
  ['خط اول سطر جدید خط دوم', 'خط اول\nخط دوم'],
  ['بند یک پاراگراف جدید بند دو', 'بند یک\n\nبند دو'],
  ['سلام خط جدید', 'سلام\n'], // trailing newline is kept
  ['خط جدید سلام', '\nسلام'],
  // ZWNJ forms + Arabic-script variants from ASR.
  ['یک نقطه‌ویرگول دو', 'یک؛ دو'],
  ['صبر سه‌نقطه ادامه', 'صبر… ادامه'],
  ['سلام علامت سؤال', 'سلام؟'],
  // Optional «بذار» tail / «یه … بذار» wrapper is consumed too.
  ['تمام شد نقطه بذار', 'تمام شد.'],
  ['سلام یه علامت سوال بذار', 'سلام؟'],
  // Already punctuated: never doubled, comma before terminal replaced.
  ['سلام. نقطه', 'سلام.'],
  ['سلام؟ علامت سوال', 'سلام؟'],
  ['سلام، نقطه', 'سلام.'],
  // Ordinary speech must NOT be converted.
  ['نقطه ضعف این کاره', 'نقطه ضعف این کاره'],
  ['این نقطه شروع کاره', 'این نقطه شروع کاره'],
  ['دو نقطه ضعف داریم', 'دو نقطه ضعف داریم'],
  ['خط جدید تلفن گرفتم', 'خط جدید تلفن گرفتم'],
  ['ویرگول رو بردار', 'ویرگول رو بردار'],
  ['امروز هوا خوب است', 'امروز هوا خوب است'],
  ['', ''],
];

for (const [input, expected] of casesFa) {
  test('fa punct: ' + JSON.stringify(input), () => {
    assert.equal(applyPunctuationCommands(input), expected);
  });
}

const casesEn = [
  ['hello question mark', 'hello?'],
  ['wow exclamation mark', 'wow!'],
  ['wow exclamation point', 'wow!'],
  ['hello period', 'hello.'],
  ['hello full stop', 'hello.'],
  ['hello comma world', 'hello, world'],
  ['one semicolon two', 'one; two'],
  ['note colon hello', 'note: hello'],
  ['wait ellipsis', 'wait…'],
  ['wait three dots', 'wait…'],
  ['wait dot dot dot go', 'wait… go'],
  ['say open parenthesis hello close parenthesis done',
   'say (hello) done'],
  ['parenthesis hello parenthesis', '(hello)'],
  ['say open quote hello close quote done', 'say “hello” done'],
  ['quote hello quote', '“hello”'],
  ['quotation mark hello quotation mark', '“hello”'],
  ['well hyphen known', 'well-known'],
  ['hello dash world', 'hello - world'],
  ['hello em dash world', 'hello — world'],
  ['line one new line line two', 'line one\nline two'],
  ['para one new paragraph para two', 'para one\n\npara two'],
  ['put a comma here', ', here'],
  ['hello. period', 'hello.'], // never doubled
  // Ordinary speech must NOT be converted.
  ['a period of time', 'a period of time'],
  ['that period was hard', 'that period was hard'],
  ['a dash of salt', 'a dash of salt'],
  ['quote me on that', 'quote me on that'],
  ['new line of products', 'new line of products'],
  ['the weather is nice today', 'the weather is nice today'],
];

for (const [input, expected] of casesEn) {
  test('en punct: ' + JSON.stringify(input), () => {
    assert.equal(applyPunctuationCommands(input), expected);
  });
}

test('non-string / empty input passes through', () => {
  assert.equal(applyPunctuationCommands(''), '');
  assert.equal(applyPunctuationCommands(null), null);
  assert.equal(applyPunctuationCommands(undefined), undefined);
  assert.equal(applySentenceTone('', 'fa'), '');
  assert.equal(applySentenceTone(null, 'fa'), null);
});

// ---- sentence tone: confident only, never double/override -----------

const toneCases = [
  // Confident Persian questions.
  ['چرا دیر کردی', 'چرا دیر کردی؟'],
  ['آیا فردا میای', 'آیا فردا میای؟'],
  ['مگه نگفتم', 'مگه نگفتم؟'],
  ['تو کجا بودی', 'تو کجا بودی؟'],
  ['چه خبر', 'چه خبر؟'],
  ['چطوری', 'چطوری؟'],
  ['کی میای', 'کی میای؟'],
  ['چند سالته', 'چند سالته؟'],
  ['میای یا نه', 'میای یا نه؟'],
  ['سلام. چرا دیر کردی', 'سلام. چرا دیر کردی؟'], // last sentence judged
  // Confident English questions.
  ['what time is it', 'what time is it?'],
  ['where are you going', 'where are you going?'],
  ['are you coming tomorrow', 'are you coming tomorrow?'],
  ['can you help me', 'can you help me?'],
  ['how beautiful is it', 'how beautiful is it?'],
  // Confident exclamations.
  ['آفرین', 'آفرین!'],
  ['وای چه خبر بدی', 'وای چه خبر بدی!'],
  ['چه خوبه', 'چه خوبه!'],
  ['چقدر زیباست', 'چقدر زیباست!'],
  ['تبریک میگم', 'تبریک میگم!'],
  ['زنده باد ایران', 'زنده باد ایران!'],
  ['wow that is great', 'wow that is great!'],
  ['what a beautiful day', 'what a beautiful day!'],
  ['how beautiful it is', 'how beautiful it is!'],
  ['oh no not again', 'oh no not again!'],
  ['congratulations my friend', 'congratulations my friend!'],
  // Ambiguous: nothing appended (conservative).
  ['فردا میای', 'فردا میای'],
  ['امروز هوا خوب است', 'امروز هوا خوب است'],
  ['سلام', 'سلام'],
  ['you are coming tomorrow', 'you are coming tomorrow'],
  ['the meeting is at five', 'the meeting is at five'],
  ['tell me what happened', 'tell me what happened'],
  // Already terminated: never doubled, explicit mark never overridden.
  ['چرا دیر کردی؟', 'چرا دیر کردی؟'],
  ['چرا دیر کردی.', 'چرا دیر کردی.'],
  ['آفرین!', 'آفرین!'],
  ['what time is it?', 'what time is it?'],
  ['wow!', 'wow!'],
  ['سلام،', 'سلام،'],
  ['آفرین 😂😂😂', 'آفرین 😂😂😂'], // emoji ending: no !
  ['آفرین ❤️', 'آفرین ❤️'],
];

for (const [input, expected] of toneCases) {
  test('tone: ' + JSON.stringify(input), () => {
    assert.equal(applySentenceTone(input, 'fa'), expected);
  });
}

test('detectTone returns the class or null', () => {
  assert.equal(detectTone('چرا رفتی'), 'question');
  assert.equal(detectTone('آفرین'), 'exclamation');
  assert.equal(detectTone('امروز رفتم'), null);
  assert.equal(detectTone('چرا رفتی؟'), null); // already terminated
  assert.equal(detectTone(''), null);
});

// ---- full pipeline: emoji vs punctuation disambiguation -------------

const pipelineCases = [
  ['سلام علامت سوال', 'سلام؟'], // bare: punctuation, not ❓
  ['ایموجی علامت سوال', '❓'], // with ایموجی: emoji
  ['سه تا ایموجی علامت سوال', '❓❓❓'],
  ['hello question mark', 'hello?'],
  ['question mark emoji', '❓'],
  ['سه تا ایموجی خنده علامت تعجب', '😂😂😂!'],
  ['چرا دیر کردی', 'چرا دیر کردی؟'], // tone after commands
  ['چرا دیر کردی نقطه', 'چرا دیر کردی.'], // explicit نقطه wins
  ['چرا دیر کردی علامت تعجب', 'چرا دیر کردی!'], // explicit ! wins
  ['آفرین سه تا قلب', 'آفرین ❤️❤️❤️'], // no tone after emoji
];

for (const [input, expected] of pipelineCases) {
  test('pipeline: ' + JSON.stringify(input), () => {
    assert.equal(pipeline(input), expected);
  });
}

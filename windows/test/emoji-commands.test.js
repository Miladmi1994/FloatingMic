// Run: node --test test/*.test.js   (from windows/app-src)
'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { applyEmojiCommands } = require('../emoji-commands.js');

const cases = [
  // The two headline examples.
  ['سه تا ایموجی خنده', '😂😂😂'],
  ['دو تا قلب', '❤️❤️'],
  // With/without «ایموجی» and «تا», in either order around the count.
  ['سه ایموجی خنده', '😂😂😂'],
  ['سه خنده', '😂😂😂'],
  ['سه تا خنده', '😂😂😂'],
  ['ایموجی خنده', '😂'],
  ['ایموجی قلب دو تا', '❤️❤️'],
  ['قلب دو تا', '❤️❤️'],
  ['یه ایموجی خنده', '😂'],
  ['یک دونه قلب', '❤️'],
  ['نه تا قلب', '❤️'.repeat(9)],
  // Digits: ASCII, Persian, Arabic-Indic, attached «تا».
  ['3 تا قلب', '❤️❤️❤️'],
  ['۳ تا قلب', '❤️❤️❤️'],
  ['٣ قلب', '❤️❤️❤️'],
  ['3تا قلب', '❤️❤️❤️'],
  ['۱۲ تا ستاره', '⭐'.repeat(12)],
  // ZWNJ forms.
  ['سه‌تا ایموجی خنده', '😂😂😂'],
  ['دو تا قلب‌شکسته', '💔💔'],
  // Number words incl. compounds.
  ['ده تا آتش', '🔥'.repeat(10)],
  ['بیست و پنج تا ستاره', '⭐'.repeat(25)],
  ['صد تا قلب', '❤️'.repeat(100)],
  ['۲۰۰ تا قلب', '❤️'.repeat(100)], // capped at MAX_COUNT
  // Multi-word names and aliases.
  ['دو تا قلب آبی', '💙💙'],
  ['ایموجی قلب شکسته', '💔'],
  ['چهار تا لایک', '👍👍👍👍'],
  ['دو تا دست زدن', '👏👏'],
  ['ایموجی رنگین کمان', '🌈'],
  ['سه تا ایموجی گل رز', '🌹🌹🌹'],
  ['سه تا ایموجی کتاب', '📚📚📚'],
  ['ایموجی ماشین دو تا', '🚗🚗'],
  ['دو تا گل خریدم', 'دو تا گل خریدم'],
  // Inside a sentence: surrounding text and punctuation preserved.
  ['سلام سه تا ایموجی خنده خداحافظ', 'سلام 😂😂😂 خداحافظ'],
  ['آفرین، دو تا قلب!', 'آفرین، ❤️❤️!'],
  ['سه تا ایموجی خنده و دو تا قلب', '😂😂😂 و ❤️❤️'],
  ['دو تا قلب و سه تا آتش و ایموجی ستاره', '❤️❤️ و 🔥🔥🔥 و ⭐'],
  // Arabic-script variants from ASR (ي/ك) still match.
  ['سه تا ايموجي خنده', '😂😂😂'],
  // Ordinary speech must NOT be converted.
  ['یه قلب دارم', 'یه قلب دارم'],
  ['یک ستاره در آسمان است', 'یک ستاره در آسمان است'],
  ['نه قلب من این را نمی‌خواهد', 'نه قلب من این را نمی‌خواهد'],
  ['سه تا کتاب خریدم', 'سه تا کتاب خریدم'],
  ['قلب من درد می‌کند', 'قلب من درد می‌کند'],
  ['امروز هوا خوب است', 'امروز هوا خوب است'],
  ['دو نفر آمدند', 'دو نفر آمدند'],
  ['', ''],
];

for (const [input, expected] of cases) {
  test(JSON.stringify(input), () => {
    assert.equal(applyEmojiCommands(input), expected);
  });
}

test('non-string / empty input passes through', () => {
  assert.equal(applyEmojiCommands(''), '');
  assert.equal(applyEmojiCommands(null), null);
  assert.equal(applyEmojiCommands(undefined), undefined);
});
const casesEn = [
  // Headline English forms.
  ['three laughing emojis', '😂😂😂'],
  ['two hearts', '❤️❤️'],
  ['three emoji hearts', '❤️❤️❤️'],
  ['emoji heart', '❤️'],
  ['heart three times', '❤️❤️❤️'],
  ['heart times three', '❤️❤️❤️'],
  ['a heart emoji', '❤️'],
  ['an emoji star', '⭐'],
  ['heart emoji', '❤️'],
  ['laughing emoji', '😂'],
  // Counts: digits, compounds, hyphenated, hundred, cap.
  ['3 hearts', '❤️❤️❤️'],
  ['twenty five stars', '⭐'.repeat(25)],
  ['twenty-five stars', '⭐'.repeat(25)],
  ['a hundred hearts', '❤️'.repeat(100)],
  ['200 hearts', '❤️'.repeat(100)],
  // Multi-word names, plurals, aliases.
  ['two blue hearts', '💙💙'],
  ['emoji broken heart two times', '💔💔'],
  ['four thumbs up emojis', '👍👍👍👍'],
  ['two claps', '👏👏'],
  ['emoji rainbow', '🌈'],
  ['three rose emojis', '🌹🌹🌹'],
  // Plain nouns / verbs need the word "emoji".
  ['three books', 'three books'],
  ['three book emojis', '📚📚📚'],
  ['three emoji books', '📚📚📚'],
  ['three likes', 'three likes'],
  ['three like emojis', '👍👍👍'],
  ['two cars', 'two cars'],
  // one/a/an need "emoji" too.
  ['one heart', 'one heart'],
  ['one emoji heart', '❤️'],
  ['a heart', 'a heart'],
  // Inside a sentence; ordinary speech untouched.
  ['hello, two hearts!', 'hello, ❤️❤️!'],
  ['three hearts and two fires', '❤️❤️❤️ and 🔥🔥'],
  ['I have three books at home', 'I have three books at home'],
  ['the heart is red', 'the heart is red'],
  ['two people came', 'two people came'],
  // Bilingual: either command converts in either transcript.
  ['سلام three hearts خداحافظ', 'سلام ❤️❤️❤️ خداحافظ'],
  ['hello سه تا قلب bye', 'hello ❤️❤️❤️ bye'],
];

for (const [input, expected] of casesEn) {
  test('en: ' + JSON.stringify(input), () => {
    assert.equal(applyEmojiCommands(input), expected);
  });
}



test('علامت سوال/تعجب need ایموجی here (bare = punctuation command)', () => {
  assert.equal(applyEmojiCommands('سلام علامت سوال'), 'سلام علامت سوال');
  assert.equal(applyEmojiCommands('ایموجی علامت سوال'), '❓');
  assert.equal(applyEmojiCommands('سه تا ایموجی علامت تعجب'), '❗❗❗');
  assert.equal(applyEmojiCommands('hello question mark'), 'hello question mark');
  assert.equal(applyEmojiCommands('question mark emoji'), '❓');
});

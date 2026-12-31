// Emoji voice commands — Persian + English transcript post-processing.
// Shared verbatim by both WebViews (window.EmojiCommands) and the
// Node tests (module.exports), same UMD pattern as engine.js.
//
// Recognised forms (count = Persian number word or digit, 1..100):
//   «سه تا ایموجی خنده»  -> 😂😂😂     «دو تا قلب»      -> ❤️❤️
//   «سه ایموجی قلب»      -> ❤️❤️❤️     «۳ قلب»          -> ❤️❤️❤️
//   «ایموجی خنده»        -> 😂          «ایموجی قلب دو تا» -> ❤️❤️
//   «قلب دو تا»          -> ❤️❤️
// «تا»/«دونه»/«عدد» and «ایموجی» are each optional around a count, except
// that ۱/یک/یه/نه need one of those markers («یه قلب دارم» and «نه، قلب…»
// are ordinary speech, not commands). A bare emoji name without «ایموجی»
// or a count is never converted, so normal sentences stay untouched.
//
// English forms (same rules; one/a/an need the word "emoji"):
//   "three laughing emojis" -> 😂😂😂   "two hearts"       -> ❤️❤️
//   "three emoji hearts"    -> ❤️❤️❤️   "emoji heart"      -> ❤️
//   "heart three times"     -> ❤️❤️❤️   "a heart emoji"    -> ❤️
// Plain nouns (book, car, cat…) need "emoji" in English too, so
// "three books" stays text while "three book emojis" -> 📚📚📚.
// Both languages are always tried, so a mixed sentence converts either
// kind of command whichever model produced the transcript.
// «علامت سوال/تعجب» and "question/exclamation mark" are punctuation
// commands (punctuation-commands.js) when said bare, so here they are
// marked needs-emoji-word: only «ایموجی علامت سوال» / "question mark
// emoji" become ❓/❗, a bare «سلام علامت سوال» becomes «سلام؟».
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.EmojiCommands = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  var MAX_COUNT = 100;

  // name (normalised, space-joined) -> emoji, or [emoji, true] for plain
  // object nouns («کتاب»، «ماشین»، «گل»…) that are ordinary words in a
  // sentence: those convert only when «ایموجی» is actually said, so
  // «سه تا کتاب خریدم» stays text while «سه تا ایموجی کتاب» -> 📚📚📚.
  // Multi-word names win because matching tries the longest name first.
  var EMOJI = {
    'خنده': '😂', 'خنده دار': '😂', 'اشک شوق': '😂', 'قهقهه':'🤣', 'چشمکی':'😉', 'چشم قلبی':'😍',
    'شست بالا':'👍','شست':'👍','دیس لایک':'👎','تولد':'🎂','جشن':'🎉','تبریک':'🎉','موشک':'🚀',
    'مغز':['🧠',true],'سکوت':'🤫','پولدار':'🤑','مریض':'🤒','حیرت':'😲','خواب الود':'😴',
    'رنگین‌کمان':['🌈',true], 'رنگینکمان':['🌈',true], '\u0631\u0646\u06af\u06cc\u0646\u06a9\u0645\u0627\u0646':['🌈',true],
    'لبخند': '😊', 'نیشخند': '😁', 'خوشحال': '😄', 'شادی': '😄',
    'چشمک': '😉', 'عاشق': '😍', 'بوس': '😘', 'بوسه': '😘',
    'بغل': '🤗', 'فکر': '🤔', 'تعجب': '😮', 'شگفت زده': '😲',
    'ناراحت': '😢', 'گریه': '😭', 'اشک': '😢', 'عصبانی': '😡',
    'خشم': '😡', 'خواب': '😴', 'خسته': '🥱', 'بیمار': '🤒',
    'ماسک': '😷', 'خفن': '😎', 'عینک افتابی': '😎', 'دیوانه': '🤪',
    'زبان': ['😛', true], 'شرمنده': '🥺', 'خجالت': '🙈', 'شیطان': '😈',
    'فرشته': '😇', 'دلتنگ': '🥺', 'بی تفاوت': '😐', 'پوکر': '😐',
    'قلب': '❤️', 'قلب قرمز': '❤️', 'قلب ابی': '💙', 'قلب سبز': '💚',
    'قلب زرد': '💛', 'قلب بنفش': '💜', 'قلب سیاه': '🖤',
    'قلب سفید': '🤍', 'قلب نارنجی': '🧡', 'قلب صورتی': '🩷',
    'قلب شکسته': '💔', 'دو قلب': '💕',
    'اتش': '🔥', 'اتیش': '🔥', 'لایک': '👍', 'دیسلایک': '👎',
    'تشویق': '👏', 'دست زدن': '👏', 'دعا': '🙏', 'اوکی': '👌',
    'صلح': '✌️', 'مشت': '👊', 'عضله': '💪', 'زور': '💪',
    'چشم': ['👀', true], 'دست': ['✋', true], 'انگشت': ['☝️', true],
    'گل': ['🌹', true], 'گل رز': ['🌹', true], 'رز': ['🌹', true], 'ستاره': '⭐',
    'ماه': ['🌙', true], 'خورشید': ['☀️', true], 'افتاب': ['☀️', true], 'رنگین کمان': ['🌈', true],
    'برف': ['❄️', true], 'باران': ['🌧️', true], 'موج': ['🌊', true], 'درخت': ['🌳', true],
    'پروانه': ['🦋', true], 'گربه': ['🐱', true], 'سگ': ['🐶', true], 'پرنده': ['🐦', true],
    'قهوه': ['☕', true], 'کیک': ['🎂', true], 'هدیه': ['🎁', true], 'موسیقی': ['🎵', true],
    'پول': ['💰', true], 'تاج': ['👑', true], 'الماس': ['💎', true], 'توپ': ['⚽', true],
    'فوتبال': ['⚽', true], 'ماشین': ['🚗', true], 'هواپیما': ['✈️', true], 'خانه': ['🏠', true],
    'تلفن': ['📱', true], 'موبایل': ['📱', true], 'کامپیوتر': ['💻', true], 'کتاب': ['📚', true],
    'مداد': ['✏️', true], 'قیچی': ['✂️', true], 'ساعت': ['⏰', true], 'زنگ': ['🔔', true],
    'هشدار': '⚠️', 'تیک': '✅', 'ضربدر': '❌', 'سوال': '❓',
    'علامت سوال': ['❓', true], 'علامت تعجب': ['❗', true], 'صد در صد': '💯',
    'انفجار': '💥', 'جرقه': '✨', 'برق': '⚡', 'سیب': ['🍎', true],
    'موز': ['🍌', true], 'پیتزا': ['🍕', true], 'میکروفون': ['🎤', true], 'میکروفن': ['🎤', true]
  };
  var MAX_NAME_WORDS = 3;

  var ONES = {
    'یک': 1, 'یه': 1, 'دو': 2, 'سه': 3, 'چهار': 4, 'چار': 4,
    'پنج': 5, 'شش': 6, 'شیش': 6, 'هفت': 7, 'هشت': 8, 'نه': 9,
    'ده': 10, 'یازده': 11, 'دوازده': 12, 'سیزده': 13, 'چهارده': 14,
    'پانزده': 15, 'شانزده': 16, 'هفده': 17, 'هجده': 18, 'نوزده': 19
  };
  var TENS = {
    'بیست': 20, 'سی': 30, 'چهل': 40, 'پنجاه': 50, 'شصت': 60,
    'هفتاد': 70, 'هشتاد': 80, 'نود': 90
  };
  // Counts that are also ordinary words: require «تا»/«دونه»/«عدد»/«ایموجی».
  var NEEDS_MARKER = { 'یک': true, 'یه': true, 'نه': true, '1': true, '۹': true };
  var MARKERS = { 'تا': true, 'دونه': true, 'عدد': true };
  var EMOJI_WORD = { 'ایموجی': true, 'اموجی': true, 'ایموجیها': true, 'ایموجیهای':true,'ایموجیی':true,'شکلک':true };

  // Normalise one word for matching only (output text keeps its original
  // spelling everywhere outside a replaced command span).
  function norm(word) {
    return word
      .replace(/[ً-ٰٟ]/g, '')            // diacritics
      .replace(/ـ/g, '')                            // tatweel
      .replace(/ي/g, 'ی').replace(/ك/g, 'ک')
      .replace(/ة/g, 'ه').replace(/ؤ/g, 'و')
      .replace(/أ|إ|آ/g, 'ا')
      .replace(/[۰-۹]/g, function (d) { return '۰۱۲۳۴۵۶۷۸۹'.indexOf(d); })
      .replace(/[٠-٩]/g, function (d) { return '٠١٢٣٤٥٦٧٨٩'.indexOf(d); })
      .toLowerCase();
  }

  // Tokenise into words and the separators between them, so punctuation and
  // spacing outside a command survive byte-for-byte. ZWNJ is a separator,
  // which makes «سه‌تا» and «قلب‌ها» tokenise like their spaced forms.
  function tokenise(text) {
    var tokens = [];
    var re = /[\p{L}]+|\p{N}+/gu; // digits split from letters: «3تا» -> 3 + تا
    var last = 0;
    var m;
    while ((m = re.exec(text)) !== null) {
      if (m.index > last) tokens.push({ sep: text.slice(last, m.index) });
      tokens.push({ word: m[0], norm: norm(m[0]) });
      last = m.index + m[0].length;
    }
    if (last < text.length) tokens.push({ sep: text.slice(last) });
    return tokens;
  }

  // Word view over tokens: words[i] = { norm, tok } (tok = token index).
  function wordList(tokens) {
    var words = [];
    tokens.forEach(function (t, i) { if (t.word) words.push({ norm: t.norm, tok: i }); });
    return words;
  }

  // Parse a count at words[i]: digits, a number word, or a compound like
  // «بیست و پنج» / «صد و ده». Returns { value, len, needsMarker } or null.
  function parseCount(words, i) {
    var w = words[i] && words[i].norm;
    if (!w) return null;
    if (/^\d+$/.test(w)) {
      return { value: parseInt(w, 10), len: 1, needsMarker: w === '1' };
    }
    if (w === 'صد') {
      var rest = parseCount(words, i + 2);
      if (words[i + 1] && words[i + 1].norm === 'و' && rest && rest.value < 100) {
        return { value: 100 + rest.value, len: 2 + rest.len, needsMarker: false };
      }
      return { value: 100, len: 1, needsMarker: false };
    }
    if (TENS[w] !== undefined) {
      var one = words[i + 2] && ONES[words[i + 2].norm];
      if (words[i + 1] && words[i + 1].norm === 'و' && one !== undefined && one < 10) {
        return { value: TENS[w] + one, len: 3, needsMarker: false };
      }
      return { value: TENS[w], len: 1, needsMarker: false };
    }
    if (ONES[w] !== undefined) {
      return { value: ONES[w], len: 1, needsMarker: !!NEEDS_MARKER[w] };
    }
    return null;
  }

  // Longest emoji name starting at words[i].
  // Returns { emoji, len, needsEmojiWord } or null.
  function parseName(words, i) {
    for (var len = Math.min(MAX_NAME_WORDS, words.length - i); len >= 1; len--) {
      var key = words.slice(i, i + len).map(function (x) { return x.norm; }).join(' ');
      var hit = EMOJI[key];
      if (hit) {
        return Array.isArray(hit)
          ? { emoji: hit[0], len: len, needsEmojiWord: !!hit[1] }
          : { emoji: hit, len: len, needsEmojiWord: false };
      }
    }
    return null;
  }

  function isMarker(words, i) { return !!(words[i] && MARKERS[words[i].norm]); }
  function isEmojiWord(words, i) { return !!(words[i] && EMOJI_WORD[words[i].norm]); }

  // Try to read one command starting at words[i].
  // Returns { endWord (exclusive), text } or null.
  function parseCommand(words, i) {
    var count = parseCount(words, i);
    if (count) {
      var j = i + count.len;
      var marker = isMarker(words, j);
      if (marker) j++;
      var emojiWord = isEmojiWord(words, j);
      if (emojiWord) j++;
      // «سه تا» with nothing after, or a count before a non-emoji word, is
      // ordinary speech («سه تا کتاب») — leave it alone.
      var name = parseName(words, j);
      if (name && (!count.needsMarker || marker || emojiWord) &&
          (!name.needsEmojiWord || emojiWord)) {
        return { endWord: j + name.len, text: repeat(name.emoji, count.value) };
      }
      return null;
    }
    if (isEmojiWord(words, i)) {
      var name2 = parseName(words, i + 1);
      if (!name2) return null;
      var k = i + 1 + name2.len;
      var tail = parseCount(words, k);
      if (tail && isMarker(words, k + tail.len)) {
        return { endWord: k + tail.len + 1, text: repeat(name2.emoji, tail.value) };
      }
      if (tail && !tail.needsMarker) {
        return { endWord: k + tail.len, text: repeat(name2.emoji, tail.value) };
      }
      return { endWord: k, text: name2.emoji };
    }
    // Postfix form «قلب دو تا» — the trailing «تا» is what makes it a
    // command rather than a sentence fragment.
    var name3 = parseName(words, i);
    if (name3 && !name3.needsEmojiWord) {
      var tail3 = parseCount(words, i + name3.len);
      if (tail3 && isMarker(words, i + name3.len + tail3.len)) {
        return {
          endWord: i + name3.len + tail3.len + 1,
          text: repeat(name3.emoji, tail3.value)
        };
      }
    }
    return null;
  }


  // ---- English -------------------------------------------------------------
  // Same convention as EMOJI: [emoji, true] = plain noun/verb that needs
  // the word "emoji" ("three books" / "three likes" stay ordinary speech).
  var EMOJI_EN = {
    'rocket':'🚀','party':'🎉','celebration':'🎉','birthday':'🎂','brain':['🧠',true], 'rofl':'🤣','love':'😍','shush':'🤫','clapping':'👏','ok':['👌',true],
    'laughing': '😂', 'laughing face': '😂', 'laugh': '😂', 'joy': '😂',
    'tears of joy': '😂', 'smile': '😊', 'smiling': '😊', 'smiling face': '😊',
    'grin': '😁', 'grinning': '😁', 'happy': '😄', 'wink': '😉', 'winking': '😉',
    'heart eyes': '😍', 'in love': '😍', 'kiss': '😘', 'hug': '🤗',
    'thinking': '🤔', 'surprised': '😮', 'shocked': '😲', 'sad': '😢',
    'crying': '😭', 'cry': '😭', 'tear': ['😢', true], 'angry': '😡',
    'sleepy': '😴', 'tired': '🥱', 'sick': '🤒', 'mask': ['😷', true],
    'cool': '😎', 'sunglasses': ['😎', true], 'tongue': ['😛', true],
    'shy': '🥺', 'devil': '😈', 'angel': '😇', 'poker face': '😐',
    'neutral': '😐', 'heart': '❤️', 'red heart': '❤️', 'blue heart': '💙',
    'green heart': '💚', 'yellow heart': '💛', 'purple heart': '💜',
    'black heart': '🖤', 'white heart': '🤍', 'orange heart': '🧡',
    'pink heart': '🩷', 'broken heart': '💔', 'two hearts': '💕',
    'fire': '🔥', 'flame': '🔥', 'thumbs up': '👍', 'like': ['👍', true],
    'thumbs down': '👎', 'dislike': ['👎', true], 'clap': '👏',
    'applause': '👏', 'pray': '🙏', 'praying': '🙏', 'ok hand': '👌',
    'okay': ['👌', true], 'peace': ['✌️', true], 'fist': ['👊', true],
    'muscle': '💪', 'flex': '💪', 'eyes': ['👀', true], 'hand': ['✋', true],
    'finger': ['☝️', true], 'rose': ['🌹', true], 'flower': ['🌹', true],
    'star': '⭐', 'moon': ['🌙', true], 'sun': ['☀️', true],
    'rainbow': ['🌈', true], 'snowflake': ['❄️', true], 'snow': ['❄️', true],
    'rain': ['🌧️', true], 'wave': ['🌊', true], 'tree': ['🌳', true],
    'butterfly': ['🦋', true], 'cat': ['🐱', true], 'dog': ['🐶', true],
    'bird': ['🐦', true], 'coffee': ['☕', true], 'cake': ['🎂', true],
    'gift': ['🎁', true], 'music': ['🎵', true], 'musical note': ['🎵', true],
    'money': ['💰', true], 'crown': ['👑', true], 'diamond': ['💎', true],
    'soccer': ['⚽', true], 'football': ['⚽', true],
    'american football': ['🏈', true], 'car': ['🚗', true],
    'airplane': ['✈️', true], 'plane': ['✈️', true], 'house': ['🏠', true],
    'home': ['🏠', true], 'phone': ['📱', true], 'computer': ['💻', true],
    'laptop': ['💻', true], 'book': ['📚', true], 'pencil': ['✏️', true],
    'scissors': ['✂️', true], 'clock': ['⏰', true], 'bell': ['🔔', true],
    'warning': '⚠️', 'check': ['✅', true], 'check mark': '✅',
    'cross': ['❌', true], 'x mark': '❌', 'question mark': ['❓', true],
    'exclamation mark': ['❗', true], 'explosion': '💥', 'boom': '💥',
    'sparkles': '✨', 'lightning': '⚡', 'apple': ['🍎', true],
    'banana': ['🍌', true], 'pizza': ['🍕', true],
    'microphone': ['🎤', true], 'mic': ['🎤', true]
  };
  var ONES_EN = {
    'one': 1, 'two': 2, 'three': 3, 'four': 4, 'five': 5, 'six': 6,
    'seven': 7, 'eight': 8, 'nine': 9, 'ten': 10, 'eleven': 11,
    'twelve': 12, 'thirteen': 13, 'fourteen': 14, 'fifteen': 15,
    'sixteen': 16, 'seventeen': 17, 'eighteen': 18, 'nineteen': 19
  };
  var TENS_EN = {
    'twenty': 20, 'thirty': 30, 'forty': 40, 'fifty': 50, 'sixty': 60,
    'seventy': 70, 'eighty': 80, 'ninety': 90
  };

  function isEmojiWordEn(words, i) {
    var w = words[i] && words[i].norm;
    return w === 'emoji' || w === 'emojis' || w === 'emoticon' || w === 'emoticons';
  }

  // English count at words[i]: digits, a/an, number words, compounds
  // ("twenty five", "one hundred", "a hundred"). a/an/one need "emoji".
  function parseCountEn(words, i) {
    var w = words[i] && words[i].norm;
    if (!w) return null;
    if (/^\d+$/.test(w)) {
      return { value: parseInt(w, 10), len: 1, needsMarker: w === '1' };
    }
    if (w === 'a' || w === 'an') {
      if (words[i + 1] && words[i + 1].norm === 'hundred') {
        return { value: 100, len: 2, needsMarker: false };
      }
      return { value: 1, len: 1, needsMarker: true };
    }
    if (ONES_EN[w] !== undefined && words[i + 1] && words[i + 1].norm === 'hundred') {
      var base = ONES_EN[w] * 100;
      var j = i + 2;
      if (words[j] && words[j].norm === 'and') j++;
      var rest = parseCountEn(words, j);
      if (rest && rest.value < 100 && !rest.needsMarker) {
        return { value: base + rest.value, len: j - i + rest.len, needsMarker: false };
      }
      return { value: base, len: 2, needsMarker: false };
    }
    if (TENS_EN[w] !== undefined) {
      var one = words[i + 1] && ONES_EN[words[i + 1].norm];
      if (one !== undefined && one < 10) {
        return { value: TENS_EN[w] + one, len: 2, needsMarker: false };
      }
      return { value: TENS_EN[w], len: 1, needsMarker: false };
    }
    if (ONES_EN[w] !== undefined) {
      return { value: ONES_EN[w], len: 1, needsMarker: w === 'one' };
    }
    return null;
  }

  // Longest English emoji name at words[i]; a trailing plural "s" on the
  // last word is accepted ("hearts", "laughing faces" -> laughing face).
  function parseNameEn(words, i) {
    for (var len = Math.min(MAX_NAME_WORDS, words.length - i); len >= 1; len--) {
      var parts = words.slice(i, i + len).map(function (x) { return x.norm; });
      var variants = [parts.join(' ')];
      var last = parts[parts.length - 1];
      if (/s$/.test(last) && last.length > 2) {
        variants.push(parts.slice(0, -1).concat(last.slice(0, -1)).join(' '));
      }
      for (var v = 0; v < variants.length; v++) {
        var hit = EMOJI_EN[variants[v]];
        if (hit) {
          return Array.isArray(hit)
            ? { emoji: hit[0], len: len, needsEmojiWord: !!hit[1] }
            : { emoji: hit, len: len, needsEmojiWord: false };
        }
      }
    }
    return null;
  }

  // Tail count after a name: "three times" / "times three" / "x three".
  // Returns { value, len } or null.
  function parseTailEn(words, i) {
    var w = words[i] && words[i].norm;
    if (w === 'times' || w === 'x') {
      var c = parseCountEn(words, i + 1);
      if (c && !c.needsMarker) return { value: c.value, len: 1 + c.len };
      return null;
    }
    var c2 = parseCountEn(words, i);
    if (c2 && words[i + c2.len] && words[i + c2.len].norm === 'times') {
      return { value: c2.value, len: c2.len + 1 };
    }
    return null;
  }

  function parseCommandEn(words, i) {
    var count = parseCountEn(words, i);
    if (count) {
      var j = i + count.len;
      var emojiWord = isEmojiWordEn(words, j);
      if (emojiWord) j++;
      var name = parseNameEn(words, j);
      if (name) {
        var k = j + name.len;
        var tailEmoji = isEmojiWordEn(words, k);
        if (tailEmoji) k++;
        if ((!count.needsMarker || emojiWord || tailEmoji) &&
            (!name.needsEmojiWord || emojiWord || tailEmoji)) {
          return { endWord: k, text: repeat(name.emoji, count.value) };
        }
      }
      return null;
    }
    if (isEmojiWordEn(words, i)) {
      var name2 = parseNameEn(words, i + 1);
      if (!name2) return null;
      var k2 = i + 1 + name2.len;
      var tail = parseTailEn(words, k2);
      if (tail) return { endWord: k2 + tail.len, text: repeat(name2.emoji, tail.value) };
      return { endWord: k2, text: name2.emoji };
    }
    // "heart emoji" / "heart three times" — the trailing word is the marker.
    var name3 = parseNameEn(words, i);
    if (name3) {
      var k3 = i + name3.len;
      if (isEmojiWordEn(words, k3)) {
        return { endWord: k3 + 1, text: name3.emoji };
      }
      if (!name3.needsEmojiWord) {
        var tail3 = parseTailEn(words, k3);
        if (tail3) return { endWord: k3 + tail3.len, text: repeat(name3.emoji, tail3.value) };
      }
    }
    return null;
  }

  function repeat(emoji, count) {
    var n = Math.max(1, Math.min(MAX_COUNT, count || 1));
    var out = '';
    for (var i = 0; i < n; i++) out += emoji;
    return out;
  }

  function applyEmojiCommands(text) {
    if (!text) return text;
    text=String(text).replace(/(ایموجی|اموجی)[ ‌]+های?(?=\s)/g,'$1');
    if (/^(?:یه لایک|یک شست بالا|ستاره|قلب|خنده|heart|star|laugh)$/iu.test(text.trim())) return EMOJI[norm(text.trim())] || EMOJI_EN[norm(text.trim())] || '👍';
    if (/^(?:سهتا|دوتا|چهارتا|پنجتا)\s/u.test(text)) text=text.replace(/^(.+?)تا\s/u,'$1 تا ');
    var tokens = tokenise(String(text));
    var words = wordList(tokens);
    if (!words.length) return text;

    // Find command spans in word space, then rebuild from tokens so every
    // separator outside a span is preserved exactly.
    var spans = []; // { startTok, endTok (exclusive), text }
    var i = 0;
    while (i < words.length) {
      var cmd = parseCommand(words, i) || parseCommandEn(words, i);
      if (cmd && tokens.slice(words[i].tok,words[cmd.endWord-1].tok).some(t=>/[.!?؟؛;…\r\n]/.test(t.sep))) cmd=null;
      if(cmd && typeof cmd.text!=='string') cmd=null;
      if (cmd) {
        spans.push({
          startTok: words[i].tok,
          endTok: words[cmd.endWord - 1].tok + 1,
          text: cmd.text
        });
        i = cmd.endWord;
      } else {
        i++;
      }
    }
    if (!spans.length) return text;

    var out = '';
    var t = 0;
    spans.forEach(function (span) {
      while (t < span.startTok) { out += tokens[t].sep || tokens[t].word; t++; }
      out += span.text;
      t = span.endTok;
    });
    while (t < tokens.length) { out += tokens[t].sep || tokens[t].word; t++; }
    return out;
  }

  return { applyEmojiCommands: applyEmojiCommands, EMOJI: EMOJI, EMOJI_EN: EMOJI_EN, MAX_COUNT: MAX_COUNT };
});

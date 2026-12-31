// Punctuation voice commands + conservative sentence-tone detection.
// Persian + English transcript post-processing, shared verbatim by the
// WebViews (window.PunctuationCommands) and the Node tests
// (module.exports), same UMD pattern as emoji-commands.js.
//
// Like emoji commands these run on the FINAL text only: while typing
// live the command words are visible and the final diff swaps them for
// the punctuation, so a half-heard phrase («نقطه» that turns out to be
// «نقطه ضعف») never flickers into a full stop and back.
//
// Commands (the command words themselves are never written):
//   علامت سوال ؟ · علامت تعجب ! · نقطه . · ویرگول ، · نقطه ویرگول ؛
//   دو نقطه : · سه نقطه … · پرانتز باز ( · پرانتز بسته )
//   گیومه باز « · گیومه بسته » · گیومه (باز/بسته یکی‌درمیان)
//   خط تیره - · خط جدید ⏎ · پاراگراف جدید ⏎⏎
//   question mark ? · exclamation mark/point ! · period/full stop .
//   comma , · semicolon ; · colon : · ellipsis/three dots …
//   open/close parenthesis ( ) · open/close quote “ ” · quote (toggle)
//   dash - (spaced) · hyphen - (attached) · new line ⏎ · new paragraph
// Both languages are always tried, whichever model produced the text;
// the glyph follows the command's language (علامت سوال -> ؟, question
// mark -> ?). An optional «بذار» after a Persian command («نقطه بذار»,
// «یه علامت سوال بذار») and "put/add a …" before an English one are
// consumed too. Spacing is normalised around the inserted mark only:
// closing marks attach to the word before, opening marks to the word
// after, a dash is spaced on both sides, a hyphen on neither, and
// newlines swallow surrounding spaces. A mark the transcript already
// has is never doubled («سلام. نقطه» -> «سلام.»).
//
// Ambiguous ordinary words are guarded, not converted blindly:
// «نقطه ضعف/شروع/نظر…», «این/یک نقطه …», «خط جدید تلفن», "a period of
// time", "a dash of salt", "quote me" and the like stay text.
//
// Sentence tone (applySentenceTone) is deliberately conservative: it
// only APPENDS ؟/? to a confident question or ! to a confident
// exclamation at the very end of the dictation, judged from the last
// sentence. Any terminal punctuation already there — typed by the
// model or said as an explicit command above — wins and is never
// doubled or overridden. Ambiguous colloquial questions with no
// question marker («فردا میای», "you are coming tomorrow") get nothing.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.PunctuationCommands = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  // Normalise one word for matching only (same rules as emoji-commands).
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

  // Words + separators; ZWNJ is a separator, so «نقطه‌ویرگول» and
  // «سه‌نقطه» tokenise like their spaced forms.
  function tokenise(text) {
    var tokens = [];
    var re = /[\p{L}]+|\p{N}+/gu;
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

  // spacing: 'left' attaches to previous word (. ؟ ! ، ؛ : … ) » ”),
  // 'right' attaches to next word (( « “), 'dash' is spaced both
  // sides, 'hyphen' attached both sides, 'newline'/'paragraph' break.
  // kind 'toggleFaQuote' / 'toggleEnQuote' / 'toggleParen' pick the
  // opening or closing glyph from the state of the text so far.
  var COMMANDS = [
    // Persian — longest phrases first within each start word.
    { words: ['علامت', 'سوال'], text: '؟', spacing: 'left' },
    { words: ['علامت', 'پرسش'], text: '؟', spacing: 'left' },
    { words: ['علامت', 'تعجب'], text: '!', spacing: 'left' },
    { words: ['نقطه', 'ویرگول'], text: '؛', spacing: 'left' },
    { words: ['سه', 'نقطه'], text: '…', spacing: 'left', guard: 'pointPhrase' },
    { words: ['دو', 'نقطه'], text: ':', spacing: 'left', guard: 'pointPhrase' },
    { words: ['پرانتز', 'باز'], text: '(', spacing: 'right' },
    { words: ['پرانتز', 'بسته'], text: ')', spacing: 'left' },
    { words: ['گیومه', 'باز'], text: '«', spacing: 'right' },
    { words: ['گیومه', 'بسته'], text: '»', spacing: 'left' },
    { words: ['خط', 'تیره'], text: '-', spacing: 'dash', guard: 'metaFa' },
    { words: ['خط', 'جدید'], text: '\n', spacing: 'newline', guard: 'newLineFa' },
    { words: ['سطر', 'جدید'], text: '\n', spacing: 'newline', guard: 'newLineFa' },
    { words: ['پاراگراف', 'جدید'], text: '\n\n', spacing: 'paragraph', guard: 'metaFa' },
    { words: ['نقطه'], text: '.', spacing: 'left', guard: 'pointFa' },
    { words: ['ویرگول'], text: '،', spacing: 'left', guard: 'metaFa' },
    { words: ['گیومه'], kind: 'toggleFaQuote', spacing: 'toggleQuoteFa', guard: 'metaFa' },
    { words: ['پرانتز'], kind: 'toggleParen', spacing: 'toggleParen', guard: 'metaFa' },
    // English.
    { words: ['open', 'quotation', 'mark'], text: '“', spacing: 'right' },
    { words: ['close', 'quotation', 'mark'], text: '”', spacing: 'left' },
    { words: ['closing', 'quotation', 'mark'], text: '”', spacing: 'left' },
    { words: ['dot', 'dot', 'dot'], text: '…', spacing: 'left' },
    { words: ['question', 'mark'], text: '?', spacing: 'left' },
    { words: ['exclamation', 'mark'], text: '!', spacing: 'left' },
    { words: ['exclamation', 'point'], text: '!', spacing: 'left' },
    { words: ['quotation', 'mark'], kind: 'toggleEnQuote', spacing: 'toggleQuoteEn' },
    { words: ['full', 'stop'], text: '.', spacing: 'left' },
    { words: ['three', 'dots'], text: '…', spacing: 'left' },
    { words: ['open', 'parenthesis'], text: '(', spacing: 'right' },
    { words: ['opening', 'parenthesis'], text: '(', spacing: 'right' },
    { words: ['left', 'parenthesis'], text: '(', spacing: 'right' },
    { words: ['close', 'parenthesis'], text: ')', spacing: 'left' },
    { words: ['closing', 'parenthesis'], text: ')', spacing: 'left' },
    { words: ['right', 'parenthesis'], text: ')', spacing: 'left' },
    { words: ['open', 'paren'], text: '(', spacing: 'right' },
    { words: ['close', 'paren'], text: ')', spacing: 'left' },
    { words: ['open', 'quote'], text: '“', spacing: 'right' },
    { words: ['opening', 'quote'], text: '“', spacing: 'right' },
    { words: ['close', 'quote'], text: '”', spacing: 'left' },
    { words: ['closing', 'quote'], text: '”', spacing: 'left' },
    { words: ['em', 'dash'], text: '—', spacing: 'dash' },
    { words: ['en', 'dash'], text: '–', spacing: 'dash' },
    { words: ['new', 'paragraph'], text: '\n\n', spacing: 'paragraph', guard: 'newParaEn' },
    { words: ['paragraph', 'break'], text: '\n\n', spacing: 'paragraph' },
    { words: ['new', 'line'], text: '\n', spacing: 'newline', guard: 'newLineEn' },
    { words: ['line', 'break'], text: '\n', spacing: 'newline' },
    { words: ['period'], text: '.', spacing: 'left', guard: 'periodEn' },
    { words: ['comma'], text: ',', spacing: 'left', guard: 'commaEn' },
    { words: ['semicolon'], text: ';', spacing: 'left' },
    { words: ['colon'], text: ':', spacing: 'left', guard: 'colonEn' },
    { words: ['ellipsis'], text: '…', spacing: 'left' },
    { words: ['parenthesis'], kind: 'toggleParen', spacing: 'toggleParen' },
    { words: ['quote'], kind: 'toggleEnQuote', spacing: 'toggleQuoteEn', guard: 'quoteEn' },
    { words: ['hyphen'], text: '-', spacing: 'hyphen' },
    { words: ['dash'], text: '-', spacing: 'dash', guard: 'dashEn' },
  ];
  var MAX_CMD_WORDS = 3;

  // «نقطه» as an ordinary noun: نقطه ضعف/قوت/شروع/پایان/اوج/عطف/نظر/دید/
  // جوش/انجماد/اتصال/مرکزی/کانونی/بحرانی/حساس/مشترک/مقابل/تلاقی/برخورد/
  // صفر/مرجع/مبدا/مقصد/ای (نقطه‌ای)…
  var POINT_COLLOC = {};
  ('ضعف قوت شروع پایان اوج عطف نظر دید جوش انجماد اتصال مرکزی کانونی ' +
   'بحرانی حساس مشترک مقابل تلاقی برخورد صفر مرجع مبدا مقصد تحویل فروش ای')
    .split(' ').forEach(function (w) { POINT_COLLOC[w] = true; });
  var POINT_DEMO = { 'این': true, 'آن': true, 'همین': true, 'همان': true,
                     'هر': true, 'یک': true, 'یه': true };
  var PUT_FA = { 'بذار': true, 'بگذار': true, 'بزار': true, 'بذارید': true,
                 'بگذارید': true };

  // Guard check for a command spanning words[i..j). prev/next are the
  // normalised words around the span (null at the edges); putAfter =
  // a «بذار»-style word follows and will be consumed with the command.
  function guardOk(cmd, prev, next, putAfter) {
    switch (cmd.guard) {
      case 'pointFa':
        if (next && POINT_COLLOC[next]) return false;
        if (prev && POINT_DEMO[prev] && !putAfter) return false;
        return true;
      case 'pointPhrase': // دو نقطه / سه نقطه
        if (next && POINT_COLLOC[next]) return false;
        if (next && (next === 'روی' || next === 'در' || next === 'از')) return false;
        return true;
      case 'metaFa': // talking ABOUT the mark: «ویرگول رو بردار»
        return !(next === 'رو' || next === 'را');
      case 'newLineFa': // خط جدید تلفن/اینترنت/تولید/مترو…
        return !(next && ({ 'تلفن': 1, 'اینترنت': 1, 'تولید': 1, 'مترو': 1,
                            'اتوبوس': 1, 'موبایل': 1 })[next]);
      case 'periodEn':
        if (next === 'of') return false;
        if (prev && ({ a: 1, an: 1, the: 1, this: 1, that: 1 })[prev]) return false;
        return true;
      case 'commaEn':
        return next !== 'splice';
      case 'colonEn':
        return !(next && ({ cancer: 1, surgery: 1, cleansing: 1 })[next]);
      case 'dashEn': // a dash of salt / dash to the store
        if (next === 'of' || next === 'to') return false;
        if (prev === 'a' || prev === 'an') return false;
        return true;
      case 'quoteEn': // quote me/him/that… is a verb
        return !(next && ({ me: 1, him: 1, her: 1, them: 1, us: 1, that: 1 })[next]);
      case 'newLineEn': // new line of products
        return next !== 'of';
      case 'newParaEn':
        return next !== 'of';
      default:
        return true;
    }
  }

  // Try one command at words[i]. Returns
  // { endWord, text, spacing, kind } or null. Handles the optional
  // «بذار» tail and the «یه … بذار» / "put a …" wrappers, whose words
  // are consumed with the command.
  function parseCommand(words, i) {
    var w0 = words[i] && words[i].norm;
    // «یه/یک علامت سوال بذار» — wrapper only when «بذار» really follows.
    if (w0 === 'یه' || w0 === 'یک') {
      var inner = parseCommand(words, i + 1);
      if (inner && inner.putAfter) {
        return { endWord: inner.endWord, text: inner.text,
                 spacing: inner.spacing, kind: inner.kind, putAfter: true };
      }
      return null;
    }
    // "put/add a comma" — wrapper only around a real command.
    if (w0 === 'put' || w0 === 'add') {
      var j = i + 1;
      if (words[j] && (words[j].norm === 'a' || words[j].norm === 'an')) j++;
      var innerEn = j > i + 1 ? parseCommand(words, j) : null;
      if (innerEn) {
        return { endWord: innerEn.endWord, text: innerEn.text,
                 spacing: innerEn.spacing, kind: innerEn.kind };
      }
      return null;
    }
    for (var len = Math.min(MAX_CMD_WORDS, words.length - i); len >= 1; len--) {
      for (var c = 0; c < COMMANDS.length; c++) {
        var cmd = COMMANDS[c];
        if (cmd.words.length !== len) continue;
        var match = true;
        for (var k = 0; k < len; k++) {
          if (words[i + k].norm !== cmd.words[k]) { match = false; break; }
        }
        if (!match) continue;
        var end = i + len;
        var putAfter = !!(words[end] && PUT_FA[words[end].norm]);
        var prev = i > 0 ? words[i - 1].norm : null;
        var next = words[putAfter ? end + 1 : end]
          ? words[putAfter ? end + 1 : end].norm : null;
        if (!guardOk(cmd, prev, next, putAfter)) return null;
        return {
          endWord: putAfter ? end + 1 : end,
          text: cmd.text || null, spacing: cmd.spacing,
          kind: cmd.kind || null, putAfter: putAfter,
        };
      }
    }
    return null;
  }

  function applyPunctuationCommands(text) {
    if (!text) return text;
    var tokens = tokenise(String(text));
    var words = [];
    tokens.forEach(function (t, idx) {
      if (t.word) words.push({ norm: t.norm, tok: idx });
    });
    if (!words.length) return text;

    // Atoms: ordinary words and inserted marks, each remembering the
    // separator that preceded it in the transcript. Separators between
    // ordinary words survive byte-for-byte; only the separator next to
    // an inserted mark is normalised (see render rules below).
    var atoms = []; // { word|punct, text, spacing, sepBefore }
    var pendingSep = '';
    var wi = 0;
    var ti = 0;
    // Toggle state, seeded by marks already in the transcript.
    var faQuoteOpen = false;
    var enQuoteOpen = false;
    var parenDepth = 0;
    function scanExisting(s) {
      for (var n = 0; n < s.length; n++) {
        var ch = s[n];
        if (ch === '«') faQuoteOpen = true;
        else if (ch === '»') faQuoteOpen = false;
        else if (ch === '“') enQuoteOpen = true;
        else if (ch === '”') enQuoteOpen = false;
        else if (ch === '(') parenDepth++;
        else if (ch === ')') parenDepth = Math.max(0, parenDepth - 1);
      }
    }
    while (ti < tokens.length) {
      var tok = tokens[ti];
      if (tok.sep != null) { pendingSep += tok.sep; ti++; continue; }
      var cmd = parseCommand(words, wi);
      if (cmd) {
        var mark = cmd.text;
        var spacing = cmd.spacing;
        if (cmd.kind === 'toggleFaQuote') {
          mark = faQuoteOpen ? '»' : '«';
          spacing = faQuoteOpen ? 'left' : 'right';
          faQuoteOpen = !faQuoteOpen;
        } else if (cmd.kind === 'toggleEnQuote') {
          mark = enQuoteOpen ? '”' : '“';
          spacing = enQuoteOpen ? 'left' : 'right';
          enQuoteOpen = !enQuoteOpen;
        } else if (cmd.kind === 'toggleParen') {
          mark = parenDepth > 0 ? ')' : '(';
          spacing = parenDepth > 0 ? 'left' : 'right';
          parenDepth += parenDepth > 0 ? -1 : 1;
        } else {
          scanExisting(mark);
        }
        atoms.push({ punct: true, text: mark, spacing: spacing,
                     sepBefore: pendingSep });
        pendingSep = '';
        // Skip the command's word tokens and separators between them.
        var endTok = words[cmd.endWord - 1].tok;
        ti = endTok + 1;
        wi = cmd.endWord;
      } else {
        scanExisting(pendingSep);
        atoms.push({ word: true, text: tok.word, sepBefore: pendingSep });
        pendingSep = '';
        ti++;
        wi++;
      }
    }
    var trailingSep = pendingSep;
    if (!atoms.some(function (a) { return a.punct; })) return text;

    var out = '';
    var prev = null; // previous emitted atom
    atoms.forEach(function (atom) {
      var sep = atom.sepBefore;
      if (!prev) {
        // Leading mark/word: no leading space, but keep any real
        // content in front of it (emoji from an emoji command, an
        // existing bracket…): «😂😂😂 علامت تعجب» -> «😂😂😂!».
        out += sep.replace(/^[ \t]+|[ \t]+$/g, '') + atom.text;
        prev = atom;
        return;
      }
      if (atom.punct) {
        var kept = sep.replace(/[ \t‌]+$/g, ''); // drop trailing spaces/ZWNJ
        if (atom.spacing === 'left' || atom.spacing === 'hyphen') {
          // «سلام، نقطه» -> «سلام.» : a comma/semicolon right before a
          // terminal mark is replaced by it, not kept in front of it.
          if (/[،,؛;]$/.test(kept) && /[.؟?!…]$/.test(atom.text)) {
            kept = kept.slice(0, -1);
          }
          if (kept.slice(-1) === atom.text) {
            out += kept; // already punctuated: never double the mark
            prev = { punct: true, text: atom.text, spacing: 'left' };
            return;
          }
          out += kept + atom.text;
        } else if (atom.spacing === 'newline' || atom.spacing === 'paragraph') {
          var breaks = atom.spacing === 'paragraph' ? '\n\n' : '\n';
          var existing = (kept.match(/\n/g) || []).length;
          out += kept.replace(/\n+$/g, '') +
            (existing >= breaks.length ? '\n'.repeat(existing) : breaks);
        } else { // 'right' opening mark / 'dash': one space before
          if (!kept) out += ' ' + atom.text;
          else if (/[ \t]$/.test(sep) || /[\n(«“]$/.test(kept)) out += kept +
            (/[\n(«“]$/.test(kept) ? '' : ' ') + atom.text;
          else out += kept + ' ' + atom.text;
        }
        prev = atom;
        return;
      }
      // Ordinary word after something.
      if (prev.punct) {
        if (prev.spacing === 'right' || prev.spacing === 'hyphen' ||
            prev.spacing === 'newline' || prev.spacing === 'paragraph') {
          out += sep.replace(/^[ \t‌]+/g, '') + atom.text;
        } else { // after a closing mark / dash: exactly one space
          out += (/\n/.test(sep) ? sep.replace(/[ \t]+/g, '') : ' ') + atom.text;
        }
      } else {
        out += sep + atom.text;
      }
      prev = atom;
    });
    // Trailing separator: keep real punctuation/newlines, drop spaces.
    out += trailingSep.replace(/[ \t‌]+$/g, '');
    // Trim spaces only: a leading/trailing خط جدید is a real newline
    // the user asked for, not whitespace to throw away.
    return out
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n[ \t]+/g, '\n')
      .replace(/^[ \t‌]+|[ \t‌]+$/g, '');
  }

  // ---- sentence tone -------------------------------------------------------
  // Conservative: see header. Judged on the last sentence only.

  var FA_QUESTION_START = {};
  ('ایا مگر مگه چرا چطور چگونه چطوری چطوره کجا کدام کدوم چند چقدر چه‌قدر ' +
   'چه‌طور چه‌وقت چه‌خبر کی')
    .split(' ').forEach(function (w) { FA_QUESTION_START[norm(w)] = true; });
  // Question word a little way into the sentence: «تو کجا بودی؟»
  var FA_QUESTION_WORD = {};
  ('چرا چطور چگونه کجا کدام کدوم چند چقدر چه‌قدر چه‌طور')
    .split(' ').forEach(function (w) { FA_QUESTION_WORD[norm(w)] = true; });
  var FA_EXCLAIM_START = {};
  ('افرین احسنت وای اوه هورا یوهو ماشاالله ماشالا تبریک عجب')
    .split(' ').forEach(function (w) { FA_EXCLAIM_START[norm(w)] = true; });
  // «چه خوبه!» / «چقدر قشنگه!» — evaluative adjective right after چه/چقدر.
  var FA_EVALUATIVE = {};
  ('خوب عالی قشنگ زیبا بزرگ کوچیک کوچک سخت اسون آسان جالب عجیب باحال خفن ' +
   'تند زیاد کم بد وحشتناک فوق‌العاده')
    .split(' ').forEach(function (w) { FA_EVALUATIVE[norm(w)] = true; });

  var EN_WH = { what: 1, when: 1, where: 1, why: 1, who: 1, whom: 1,
                whose: 1, which: 1, how: 1 };
  var EN_AUX = { do: 1, does: 1, did: 1, is: 1, are: 1, was: 1, were: 1,
                 can: 1, could: 1, will: 1, would: 1, shall: 1, should: 1,
                 have: 1, has: 1, had: 1, am: 1 };
  var EN_SUBJECT = { i: 1, you: 1, he: 1, she: 1, it: 1, we: 1, they: 1,
                     there: 1, this: 1, that: 1 };
  var EN_EXCLAIM_START = { wow: 1, hooray: 1, yay: 1, bravo: 1,
                           congratulations: 1, congrats: 1 };

  function sentenceWords(sentence) {
    // Whitespace words (not tokenise): ZWNJ compounds like «چه‌قدر»
    // and «می‌خوای» must stay one word for the lists above.
    return sentence.split(/\s+/)
      .map(function (w) {
        return norm(w.replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu, ''));
      })
      .filter(Boolean);
  }

  // detectTone(text) -> 'question' | 'exclamation' | null
  function detectTone(text) {
    var clean = String(text || '').trim();
    if (!clean) return null;
    // Already terminated (model punctuation, explicit command, emoji,
    // closing quote/paren, comma…): never double, never override.
    if (/[.؟?!…،,؛;:»”")\]]$/.test(clean)) return null;
    if (/\p{Extended_Pictographic}$/u.test(
          clean.replace(/[\uFE0E\uFE0F\u200D]+$/g, ''))) return null;
    // Last sentence: after the last terminal mark or newline.
    var parts = clean.split(/[.؟?!…\n]+/);
    var sentence = parts[parts.length - 1].trim();
    if (!sentence) return null;
    var words = sentenceWords(sentence);
    if (!words.length) return null;
    var first = words[0];
    var second = words[1] || '';
    if (first === 'وای' && second === 'فای') return null;

    // Strong exclamations first: «چه خوبه», "what a day", "how
    // beautiful it is" (auxiliary AFTER the subject = exclamation;
    // "how beautiful is it" is the question form, handled below).
    if (first === 'چه' || first === 'چقدر' || first === 'چه‌قدر') {
      // خوبه / زیباست / عالیست: strip the copula tail, then check.
      var evaluative = [second, second.replace(/ه$/, ''),
                        second.replace(/ست$/, ''),
                        second.replace(/است$/, '')]
        .some(function (w) { return FA_EVALUATIVE[w]; });
      if (evaluative) return 'exclamation';
    }
    if (first === 'چه' &&
        ({ 'خبر': 1, 'طور': 1, 'وقت': 1, 'قدر': 1, 'کسی': 1 })[second]) {
      return 'question'; // چه خبر / چه طور / چه وقت…
    }
    if (first === 'what' && (second === 'a' || second === 'an')) {
      return 'exclamation';
    }
    if (first === 'how' && words.length >= 4 && EN_SUBJECT[words[2]] &&
        EN_AUX[words[3]]) {
      return 'exclamation';
    }
    if (first === 'oh' && (second === 'no' || second === 'my' || second === 'wow')) {
      return 'exclamation';
    }
    if (first === 'thank' && second === 'god') return 'exclamation';

    // Questions.
    if (FA_QUESTION_START[first]) return 'question';
    for (var i = 1; i < Math.min(3, words.length); i++) {
      if (FA_QUESTION_WORD[words[i]]) return 'question';
    }
    if (words.length >= 3 && words[words.length - 2] === 'یا' &&
        (words[words.length - 1] === 'نه' || words[words.length - 1] === 'خیر')) {
      return 'question'; // «میای یا نه»
    }
    if (EN_WH[first] && words.length >= 2) return 'question';
    if (EN_AUX[first] && EN_SUBJECT[second]) return 'question';

    // Remaining exclamations: interjections / slogans at the start.
    if (FA_EXCLAIM_START[first]) return 'exclamation';
    if (first === 'زنده' && second === 'باد') return 'exclamation';
    if (first === 'مرگ' && second === 'بر') return 'exclamation';
    if (first === 'درود' && second === 'بر') return 'exclamation';
    if (EN_EXCLAIM_START[first]) return 'exclamation';
    return null;
  }

  // Append ؟/? or ! when detectTone is confident. The question glyph
  // follows the script of the last sentence, falling back to `lang`.
  function applySentenceTone(text, lang) {
    if (!text) return text;
    var tone = detectTone(text);
    if (!tone) return text;
    var clean = String(text).replace(/[ \t‌]+$/g, '');
    if (tone === 'exclamation') return clean + '!';
    var parts = clean.split(/[.؟?!…\n]+/);
    var sentence = parts[parts.length - 1] || '';
    var fa = /[؀-ۿ]/.test(sentence) ||
      (!/[A-Za-z]/.test(sentence) && lang !== 'en');
    return clean + (fa ? '؟' : '?');
  }

  return {
    applyPunctuationCommands: applyPunctuationCommands,
    applySentenceTone: applySentenceTone,
    detectTone: detectTone,
  };
});

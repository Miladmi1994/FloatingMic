// UI strings — Persian + English. Shared verbatim by the main process
// (require), the renderer (window.Strings) and the Node tests, same UMD
// pattern as engine.js. UI language and transcription-model language are
// separate settings; this module only knows how to label things.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.Strings = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  var LANGS = ['fa', 'en'];

  var STRINGS = {
    fa: {
      appName: 'میکروفون شناور',
      ready: 'آماده',
      stateIdle: 'آماده — کلیک یا Ctrl+Shift+Space',
      stateRecording: 'در حال ضبط… برای پایان کلیک کنید',
      stateTranscribing: 'در حال تبدیل گفتار به متن…',
      stateDone: 'چسبانده شد',
      stateError: 'خطا — روی نوار کلیک کنید',
      transcribing: 'تبدیل به متن…',
      pasted: 'چسبانده شد ✓',
      inClipboard: 'در کلیپ‌بورد است ✓',
      tooShort: 'خیلی کوتاه بود',
      noSpeech: 'متنی شنیده نشد',
      convertError: 'خطای تبدیل',
      micDenied: 'دسترسی میکروفون؟',
      micDeniedTitle: 'دسترسی به میکروفون داده نشد. در تنظیمات ویندوز: حریم خصوصی ← میکروفون را بررسی کنید.',
      errorTitle: 'خطا: ',
      barTitle: 'میکروفون شناور — کلیک: ضبط/توقف (متن زنده تایپ می‌شود)، بکشید: جابه‌جایی، راست‌کلیک: منو (Ctrl+Shift+Space یا F9)',
      recordLabel: 'ضبط صدا',
      themeToggle: 'تعویض تم (زبانه لبه / جزیره پویا)',
      langToggle: 'تعویض زبان فارسی / English (رابط و مدل تبدیل)',
      startRecording: 'شروع ضبط',
      stopRecording: 'توقف ضبط و تبدیل به متن',
      themeEdge: 'تم ۴ — زبانه لبه سیاه‌وسفید (نقطه قرمز)',
      themeIsland: 'تم ۲ — جزیره پویا (موج صدا + تایمر)',
      uiLanguage: 'زبان رابط کاربری',
      modelLanguage: 'مدل تبدیل گفتار',
      langFa: 'فارسی',
      langEn: 'English',
      insertMode: 'حالت درج متن',
      modeReplace: 'جایگزینی از نشانگر تا پایان متن',
      modeInsert: 'درج در محل نشانگر (متن بعدی می‌ماند)',
      modeChipReplace: 'تا آخر',
      modeChipInsert: 'درج',
      modeToggle: 'تعویض حالت درج: جایگزینی تا پایان متن / درج در محل نشانگر',
      copyLast: 'کپی آخرین متن تبدیل‌شده',
      showBar: 'نمایش نوار شناور',
      hideBar: 'پنهان کردن نوار شناور',
      openSettings: 'تنظیمات',
      quit: 'خروج',
      chipFa: 'فا',
      chipEn: 'EN',
    },
    en: {
      appName: 'FloatingMic',
      ready: 'Ready',
      stateIdle: 'Ready — click or Ctrl+Shift+Space',
      stateRecording: 'Recording… click to finish',
      stateTranscribing: 'Transcribing speech…',
      stateDone: 'Pasted',
      stateError: 'Error — click the bar',
      transcribing: 'Transcribing…',
      pasted: 'Pasted ✓',
      inClipboard: 'In clipboard ✓',
      tooShort: 'Too short',
      noSpeech: 'No speech heard',
      convertError: 'Transcription error',
      micDenied: 'Microphone access?',
      micDeniedTitle: 'Microphone access was denied. In Windows Settings: Privacy & security → Microphone.',
      errorTitle: 'Error: ',
      barTitle: 'FloatingMic — click: record/stop (types live at your cursor), drag: move, right-click: menu (Ctrl+Shift+Space or F9)',
      recordLabel: 'Record voice',
      themeToggle: 'Switch theme (edge tab / dynamic island)',
      langToggle: 'Switch language فارسی / English (interface + transcription model)',
      startRecording: 'Start recording',
      stopRecording: 'Stop and transcribe',
      themeEdge: 'Theme 4 — black/white edge tab (red dot)',
      themeIsland: 'Theme 2 — dynamic island (waveform + timer)',
      uiLanguage: 'Interface language',
      modelLanguage: 'Transcription model',
      langFa: 'فارسی',
      langEn: 'English',
      insertMode: 'Dictation mode',
      modeReplace: 'Replace from cursor to end of document',
      modeInsert: 'Insert at cursor (keep following text)',
      modeChipReplace: 'To end',
      modeChipInsert: 'Insert',
      modeToggle: 'Switch dictation mode: replace to end of document / insert at cursor',
      copyLast: 'Copy last transcript',
      showBar: 'Show floating bar',
      hideBar: 'Hide floating bar',
      openSettings: 'Settings',
      quit: 'Quit',
      chipFa: 'فا',
      chipEn: 'EN',
    },
  };

  function isLang(lang) { return LANGS.indexOf(lang) !== -1; }
  function normalizeLang(lang, fallback) {
    return isLang(lang) ? lang : (isLang(fallback) ? fallback : 'fa');
  }
  // t('en', 'ready') -> 'Ready'; unknown key falls back to Persian, then key.
  function t(lang, key) {
    var table = STRINGS[normalizeLang(lang)];
    if (table && table[key] != null) return table[key];
    if (STRINGS.fa[key] != null) return STRINGS.fa[key];
    return key;
  }
  function dir(lang) { return normalizeLang(lang) === 'fa' ? 'rtl' : 'ltr'; }
  // Short label shown on the language chip for a model language.
  function chip(lang) { return t(lang, normalizeLang(lang) === 'en' ? 'chipEn' : 'chipFa'); }

  return {
    LANGS: LANGS, STRINGS: STRINGS, isLang: isLang,
    normalizeLang: normalizeLang, t: t, dir: dir, chip: chip,
  };
});

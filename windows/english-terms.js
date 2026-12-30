// Replaces spoken Persian transliterations of domain-specific English terms
// with their standard English spelling (e.g. «کامیت» -> "commit", «فیگما» ->
// "Figma", «سئو» -> "SEO", «ام‌آرآی» -> "MRI").
// Shared verbatim by the Electron renderer (window.EnglishTerms) and Node tests.
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.EnglishTerms = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  function foldChar(c) {
    if (c === 'ي' || c === 'ى') return 'ی';
    if (c === 'ك') return 'ک';
    if (c === 'أ' || c === 'إ' || c === 'ٱ' || c === 'آ') return 'ا';
    if (c === 'ة') return 'ه';
    return c.toLowerCase();
  }

  function normalizePhrase(s) {
    if (!s) return '';
    var out = '';
    var prevSpace = true;
    for (var i = 0; i < s.length; i++) {
      var c = s[i];
      var code = s.charCodeAt(i);
      if ((code >= 0x064b && code <= 0x065f) || code === 0x0670 || c === 'ـ') continue;
      if (/\s/.test(c) || c === '\u200c') {
        if (!prevSpace) { out += ' '; prevSpace = true; }
      } else {
        out += foldChar(c);
        prevSpace = false;
      }
    }
    return out.trim();
  }

  var RAW_BUILTIN = [
    // Software, Git, DevOps, Programming
    ['کامیت', 'commit'], ['پوش', 'push'], ['مرج', 'merge'], ['ریبیس', 'rebase'],
    ['برنچ', 'branch'], ['چک‌اوت', 'checkout'], ['استش', 'stash'],
    ['پول ریکوئست', 'pull request'], ['کد ریویو', 'code review'],
    ['ریپو', 'repo'], ['ریپازیتوری', 'repository'],
    ['گیت', 'Git'], ['گیت‌هاب', 'GitHub'], ['گیت‌لب', 'GitLab'],
    ['دیباگ', 'debug'], ['دیپلوی', 'deploy'], ['دیپلویمنت', 'deployment'],
    ['ریلیز', 'release'], ['ریفاکتور', 'refactor'],
    ['ای‌پی‌آی', 'API'], ['اس‌دی‌کی', 'SDK'], ['اندپوینت', 'endpoint'],
    ['وب‌هوک', 'webhook'], ['وب‌سوکت', 'WebSocket'],
    ['بک‌اند', 'backend'], ['فرانت‌اند', 'frontend'], ['فول‌استک', 'full-stack'],
    ['دیتابیس', 'database'], ['کوئری', 'query'], ['اسکیما', 'schema'],
    ['مایگریشن', 'migration'], ['داکر', 'Docker'], ['کوبرنتیز', 'Kubernetes'],
    ['کانتینر', 'container'], ['میکروسرویس', 'microservice'], ['دواپس', 'DevOps'],
    ['سی‌آی‌سی‌دی', 'CI/CD'], ['پایپ‌لاین', 'pipeline'],
    ['پایتون', 'Python'], ['جاوااسکریپت', 'JavaScript'], ['جاوا اسکریپت', 'JavaScript'],
    ['تایپ‌اسکریپت', 'TypeScript'], ['ری‌اکت', 'React'], ['نکست‌جی‌اس', 'Next.js'],
    ['نودجی‌اس', 'Node.js'], ['نود جی اس', 'Node.js'], ['انگولار', 'Angular'],
    ['فلاتر', 'Flutter'], ['کاتلین', 'Kotlin'], ['سوییفت', 'Swift'],
    ['لاراول', 'Laravel'], ['جنگو', 'Django'], ['اس‌کیو‌ال', 'SQL'],
    ['پستگرس', 'PostgreSQL'], ['مانگودی‌بی', 'MongoDB'], ['ردیس', 'Redis'],
    ['انجین‌ایکس', 'Nginx'], ['لینوکس', 'Linux'], ['اوبونتو', 'Ubuntu'],
    ['وی‌اس‌کد', 'VS Code'], ['اندروید استودیو', 'Android Studio'], ['اکس‌کد', 'Xcode'],
    ['فایربیس', 'Firebase'], ['ای‌دبلیو‌اس', 'AWS'], ['آژور', 'Azure'],
    ['جیسون', 'JSON'], ['ایکس‌ام‌ال', 'XML'], ['اچ‌تی‌ام‌ال', 'HTML'],
    ['سی‌اس‌اس', 'CSS'], ['اس‌وی‌جی', 'SVG'], ['پی‌دی‌اف', 'PDF'],
    ['اس‌اس‌اچ', 'SSH'], ['اس‌اس‌ال', 'SSL'], ['دی‌ان‌اس', 'DNS'],
    ['وی‌پی‌ان', 'VPN'], ['فایروال', 'firewall'], ['پرامپت', 'prompt'],
    ['چت‌جی‌پی‌تی', 'ChatGPT'], ['جمنای', 'Gemini'], ['یونیت تست', 'unit test'],
    ['باگ', 'bug'], ['هات‌فیکس', 'hotfix'], ['تایم‌اوت', 'timeout'],

    // Design, Media, Creative
    ['فیگما', 'Figma'], ['فتوشاپ', 'Photoshop'], ['ایلاستریتور', 'Illustrator'],
    ['پریمیر', 'Premiere'], ['افتر افکت', 'After Effects'], ['افترافکت', 'After Effects'],
    ['بلندر', 'Blender'], ['اتوکد', 'AutoCAD'], ['تری‌دی‌مکس', '3ds Max'],
    ['یوآی', 'UI'], ['یو آی', 'UI'], ['یوایکس', 'UX'], ['یو ایکس', 'UX'],
    ['وایرفریم', 'wireframe'], ['پروتوتایپ', 'prototype'],
    ['دیزاین سیستم', 'design system'], ['موکاپ', 'mockup'],
    ['تایپوگرافی', 'typography'], ['برندبوک', 'brandbook'], ['رندر', 'render'],

    // Business, Marketing, Product, Finance
    ['سئو', 'SEO'], ['سی‌آرام', 'CRM'], ['ای‌آرپی', 'ERP'],
    ['کی‌پی‌آی', 'KPI'], ['اوکی‌آر', 'OKR'], ['آراوآی', 'ROI'],
    ['بی‌توبی', 'B2B'], ['بی‌توسی', 'B2C'], ['ام‌وی‌پی', 'MVP'],
    ['اسپرینت', 'sprint'], ['اسکرام', 'Scrum'], ['کانبان', 'Kanban'],
    ['بک‌لاگ', 'backlog'], ['رودمپ', 'roadmap'], ['پیچ‌دک', 'pitch deck'],
    ['لندینگ پیج', 'landing page'], ['ایمیل مارکتینگ', 'email marketing'],
    ['کانتنت مارکتینگ', 'content marketing'], ['گوگل ادز', 'Google Ads'],
    ['گوگل آنالیتیکس', 'Google Analytics'], ['اکسل', 'Excel'],
    ['پاورپوینت', 'PowerPoint'], ['نوشن', 'Notion'], ['ترلو', 'Trello'],
    ['جیرا', 'Jira'], ['اسلک', 'Slack'], ['دیسکورد', 'Discord'],
    ['لینکدین', 'LinkedIn'], ['بیت‌کوین', 'Bitcoin'], ['اتریوم', 'Ethereum'],
    ['تتر', 'Tether'], ['بلاک‌چین', 'blockchain'], ['فارکس', 'Forex'],

    // Medical, Science, Engineering
    ['ام‌آرآی', 'MRI'], ['سی‌تی اسکن', 'CT scan'], ['ای‌سی‌جی', 'ECG'],
    ['دی‌ان‌ای', 'DNA'], ['آران‌ای', 'RNA'], ['پی‌سی‌آر', 'PCR'],
    ['آی‌سی‌یو', 'ICU'], ['سی‌سی‌یو', 'CCU'], ['متلب', 'MATLAB'],
    ['سالیدورکس', 'SolidWorks'], ['آردوینو', 'Arduino'],
    ['رزبری پای', 'Raspberry Pi'], ['آی‌او‌تی', 'IoT'], ['پی‌ال‌سی', 'PLC'],
  ];

  var BUILTIN = Object.create(null);
  for (var idx = 0; idx < RAW_BUILTIN.length; idx++) {
    BUILTIN[normalizePhrase(RAW_BUILTIN[idx][0])] = RAW_BUILTIN[idx][1];
  }

  function applyEnglishTerms(text, customRules) {
    if (typeof text !== 'string' || !text) return text;

    var dict = BUILTIN;
    var excluded = null;
    var maxWords = 3;

    if (typeof customRules === 'string' && customRules.trim()) {
      dict = Object.assign(Object.create(null), BUILTIN);
      excluded = Object.create(null);
      var lines = customRules.split(/\r?\n/);
      for (var l = 0; l < lines.length; l++) {
        var line = lines[l].trim();
        if (!line || line[0] === '#') continue;
        if (line[0] === '-') {
          var ex = normalizePhrase(line.slice(1));
          if (ex) excluded[ex] = true;
          continue;
        }
        var sep = line.indexOf('=');
        var step = 1;
        if (sep < 0) { sep = line.indexOf('->'); step = 2; }
        if (sep <= 0) continue;
        var k = normalizePhrase(line.slice(0, sep));
        var v = line.slice(sep + step).trim();
        if (k && v) {
          dict[k] = v;
          delete excluded[k];
          var wc = k.split(' ').length;
          if (wc > maxWords) maxWords = wc;
        }
      }
    }

    var tokenRe = /([\p{L}\p{N}\u0640\u064b-\u065f\u0670]+(?:\u200c[\p{L}\p{N}\u0640\u064b-\u065f\u0670]+)*)/gu;
    var words = [];
    var normWords = [];
    var seps = [];
    var last = 0;
    var m;
    while ((m = tokenRe.exec(text)) !== null) {
      seps.push(text.slice(last, m.index));
      words.push(m[1]);
      normWords.push(normalizePhrase(m[1]));
      last = tokenRe.lastIndex;
    }
    seps.push(text.slice(last));
    if (!words.length) return text;

    var out = seps[0];
    var i = 0;
    var n = words.length;
    while (i < n) {
      var matched = null;
      var matchedLen = 0;
      var maxTry = Math.min(maxWords, n - i);
      for (var len = maxTry; len >= 1; len--) {
        if (len > 1) {
          var okSep = true;
          for (var s = i + 1; s < i + len; s++) {
            if (!/^[ \t\u200c]+$/.test(seps[s])) { okSep = false; break; }
          }
          if (!okSep) continue;
        }
        var phrase = len === 1 ? normWords[i] : normWords.slice(i, i + len).join(' ');
        if ((!excluded || !excluded[phrase]) && dict[phrase]) {
          matched = dict[phrase];
          matchedLen = len;
          break;
        }
      }
      if (matched !== null) {
        out += matched;
        i += matchedLen;
        out += seps[i];
      } else {
        out += words[i];
        i++;
        out += seps[i];
      }
    }
    return out;
  }

  return {
    applyEnglishTerms: applyEnglishTerms,
    normalizePhrase: normalizePhrase,
    BUILTIN: BUILTIN,
  };
});

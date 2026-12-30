'use strict';
(async function () {
  const api = window.floatingMic;
  const $= (id) => document.getElementById(id);

  function setSeg(id, val) {
    const el =$(id);
    if (!el) return;
    for (const btn of el.querySelectorAll('button')) {
      btn.classList.toggle('active', btn.dataset.val === val);
    }
  }

  function applyUiLang(lang) {
    const fa = lang !== 'en';
    document.documentElement.lang = fa ? 'fa' : 'en';
    document.documentElement.dir = fa ? 'rtl' : 'ltr';
    $('appTitle').textContent = fa ? 'میکروفون شناور' : 'FloatingMic';
    $('appSub').textContent = fa
      ? 'نسخهٔ دسکتاپ — بستن پنجره برنامه را به System Tray می‌برد'
      : 'Desktop edition — closing this window minimizes to System Tray';
    $('secLang').textContent = fa ? 'زبان' : 'Language';
    $('lblUiLang').textContent = fa ? 'زبان برنامه' : 'App language';
    $('lblModelLang').textContent = fa ? 'زبان گفتار (مدل)' : 'Dictation language';
    $('secStyle').textContent = fa ? 'دکمهٔ شناور' : 'Floating button';
    $('lblTheme').textContent = fa ? 'ظاهر دکمه' : 'Button style';
    $('optEdge').textContent = fa ? 'زبانهٔ لبهٔ صفحه' : 'Edge tab';
    $('optIsland').textContent = fa ? 'جزیرهٔ پویا' : 'Dynamic island';
    $('lblEdge').textContent = fa ? 'سمت صفحه' : 'Screen side';
    $('optRight').textContent = fa ? 'راست' : 'Right';
    $('optLeft').textContent = fa ? 'چپ' : 'Left';
    $('lblOnlyText').textContent = fa ? 'نمایش فقط در کادر متن' : 'Show only in text fields';
    $('subOnlyText').textContent = fa
      ? 'آیکون شناور فقط هنگام کلیک روی باکس تایپ ظاهر می‌شود'
      : 'Show the floating button only when a text input is focused';
    $('secDict').textContent = fa ? 'گفتار و درج متن' : 'Dictation & insertion';
    $('lblInsertMode').textContent = fa ? 'حالت درج متن' : 'Insertion mode';
    $('optReplace').textContent = fa ? 'جایگزینی تا پایان' : 'Replace to end';
    $('optInsert').textContent = fa ? 'درج بین متن' : 'Insert in place';
    $('lblEnTerms').textContent = fa ? 'اصلاح اصطلاحات انگلیسی' : 'English technical terms';
    $('subEnTerms').textContent = fa
      ? 'اصطلاحات تخصصی حوزه‌های مختلف (مثل کامیت ← commit، فیگما ← Figma، سئو ← SEO) انگلیسی نوشته می‌شوند'
      : 'Domain terms spoken in Persian (e.g. کامیت → commit, فیگما → Figma, سئو → SEO) are written in English';
    $('lblGlossary').textContent = fa ? 'واژه‌نامهٔ شخصی' : 'Custom glossary';
    $('txtGlossary').placeholder = fa
      ? 'هر خط: فارسی=English (یا -فارسی برای حذف)'
      : 'One per line: فارسی=English (or -فارسی to disable)';
    $('btnSaveGlossary').textContent = fa ? 'ذخیره' : 'Save';
  }

  function render(s) {
    applyUiLang(s.uiLang);
    setSeg('segUiLang', s.uiLang);
    setSeg('segModelLang', s.modelLang);
    setSeg('segTheme', s.theme);
    setSeg('segEdge', s.edge);
    setSeg('segInsertMode', s.insertMode);
    $('chkOnlyText').checked = !!s.onlyInTextField;
$('chkEnTerms').checked = s.englishTerms !== false;
    $('txtGlossary').value = s.englishTermsCustom || '';
$('customGlossaryRow').style.display = s.englishTerms !== false ? '' : 'none';
  }

  function wireSeg(id, key) {
    $(id).addEventListener('click', (e) => {
      const btn = e.target.closest('button[data-val]');
      if (!btn) return;
      api.updateSettings({ [key]: btn.dataset.val }).then(render);
    });
  }

  wireSeg('segUiLang', 'uiLang');
  wireSeg('segModelLang', 'modelLang');
  wireSeg('segTheme', 'theme');
  wireSeg('segEdge', 'edge');
  wireSeg('segInsertMode', 'insertMode');

  $('chkOnlyText').addEventListener('change', (e) => {
    api.updateSettings({ onlyInTextField: e.target.checked }).then(render);
  });
$('chkEnTerms').addEventListener('change', (e) => {
    api.updateSettings({ englishTerms: e.target.checked }).then(render);
  });
  $('btnSaveGlossary').addEventListener('click', () => {
    api.updateSettings({ englishTermsCustom:$('txtGlossary').value }).then(render);
  });

  const initial = await api.getSettings();
  render(initial);
})();

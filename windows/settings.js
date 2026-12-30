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
    $('secUpdate').textContent = fa ? 'به‌روزرسانی' : 'Updates';
    $('btnCheckUpdate').textContent = fa ? 'بررسی آپدیت' : 'Check for updates';
    $('btnDownloadUpdate').textContent = fa ? 'دانلود آپدیت' : 'Download update';
    $('btnInstallUpdate').textContent = fa ? 'نصب و راه‌اندازی مجدد' : 'Install & restart';
    $('btnCancelUpdate').textContent = fa ? 'لغو' : 'Cancel';
    if (currentVersion) {
      $('lblUpdateTitle').textContent = fa ? `نسخهٔ فعلی: v${currentVersion}` : `Current version: v${currentVersion}`;
    }
  }

  let currentLang = 'fa';
  let currentVersion = '';
  let pendingUpdate = null;

  function fmtMb(bytes) {
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function render(s) {
    currentLang = s.uiLang || 'fa';
    if (s.appVersion) currentVersion = s.appVersion;
    applyUiLang(currentLang);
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
    api.updateSettings({ englishTermsCustom: $('txtGlossary').value }).then(render);
  });

  api.onUpdateProgress((p) => {
    const wrap =$('updateProgressWrap');
    const fill = $('updateProgressFill');
    const txt =$('updateProgressText');
    wrap.classList.add('show');
    const pct = p.percent >= 0 ? p.percent : 0;
    fill.style.width = pct + '%';
    txt.textContent = p.total > 0
      ? `${pct}% (${fmtMb(p.downloaded)} / ${fmtMb(p.total)})`
      : `${fmtMb(p.downloaded)}`;
  });

  $('btnCheckUpdate').addEventListener('click', async () => {
    const fa = currentLang !== 'en';
$('btnCheckUpdate').disabled = true;
    $('btnDownloadUpdate').style.display = 'none';
$('btnInstallUpdate').style.display = 'none';
    $('updateProgressWrap').classList.remove('show');
$('lblUpdateStatus').textContent = fa ? 'در حال بررسی…' : 'Checking…';
    try {
      const res = await api.checkUpdate();
      if (res.hasUpdate) {
        pendingUpdate = res;
        const sz = res.size ? ` (${fmtMb(res.size)})` : '';
        $('lblUpdateStatus').textContent = fa
          ? `نسخهٔ جدید ${res.tag} آمادهٔ دانلود است${sz}`
          : `New version ${res.tag} is available${sz}`;
        $('btnDownloadUpdate').style.display = '';
      } else {
        pendingUpdate = null;
        $('lblUpdateStatus').textContent = fa
          ? `برنامه به‌روز است (${res.tag || 'v' + currentVersion})`
          : `You are up to date (${res.tag || 'v' + currentVersion})`;
      }
    } catch (err) {
      $('lblUpdateStatus').textContent = (fa ? 'خطا در بررسی آپدیت: ' : 'Update check failed: ') + (err.message || err);
    } finally {
      $('btnCheckUpdate').disabled = false;
    }
  });

$('btnDownloadUpdate').addEventListener('click', async () => {
    if (!pendingUpdate || !pendingUpdate.downloadUrl) return;
    const fa = currentLang !== 'en';
    $('btnCheckUpdate').disabled = true;
$('btnDownloadUpdate').style.display = 'none';
    $('btnInstallUpdate').style.display = 'none';
$('btnCancelUpdate').style.display = '';
    $('updateProgressFill').style.width = '0\%';
$('updateProgressText').textContent = '0%';
    $('updateProgressWrap').classList.add('show');
$('lblUpdateStatus').textContent = fa ? 'در حال دانلود آپدیت…' : 'Downloading update…';
    try {
      await api.downloadUpdate(pendingUpdate.downloadUrl);
      $('btnCancelUpdate').style.display = 'none';
      $('btnInstallUpdate').style.display = '';
$('lblUpdateStatus').textContent = fa
        ? 'دانلود کامل شد. برای جایگزینی و اجرای مجدد روی «نصب و راه‌اندازی مجدد» کلیک کنید.'
        : 'Download complete. Click "Install & restart" to apply the update.';
    } catch (err) {
      $('btnCancelUpdate').style.display = 'none';
$('btnDownloadUpdate').style.display = '';
      $('lblUpdateStatus').textContent = (fa ? 'دانلود ناموفق: ' : 'Download failed: ') + (err.message || err);
    } finally {
      $('btnCheckUpdate').disabled = false;
    }
  });

  $('btnCancelUpdate').addEventListener('click', () => {
    api.cancelUpdate();
  });

$('btnInstallUpdate').addEventListener('click', async () => {
    const fa = currentLang !== 'en';
    $('btnInstallUpdate').disabled = true;
$('lblUpdateStatus').textContent = fa ? 'در حال نصب و راه‌اندازی مجدد…' : 'Installing and restarting…';
    try {
      await api.installUpdate();
    } catch (err) {
      $('btnInstallUpdate').disabled = false;
$('lblUpdateStatus').textContent = (fa ? 'خطا در نصب: ' : 'Install failed: ') + (err.message || err);
    }
  });

  const initial = await api.getSettings();
  render(initial);
})();

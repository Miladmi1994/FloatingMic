'use strict';
(async function () {
  const api = window.floatingMic;
  const $= (id) => document.getElementById(id);
  let packs=[], downloading=false, selectedLang='fa', insertion='replace';
  function packUI() {
    const fa=currentLang==='fa', old=$('packList').value;
    const names=new Intl.DisplayNames([currentLang],{type:'language'});
    const label=code=>code==='auto'?(fa?'تشخیص خودکار زبان (آزمایشی)':'Auto-detect language (beta)'):`${names.of(code.split(/[-_]/)[0])} · ${code}`;
    const search=$('packSearch').value.trim().toLowerCase();
    $('packSearch').placeholder=fa?'جست‌وجوی زبان یا کد آن':'Search by language or code';
    $('packStorage').textContent=(fa?'حجم بسته‌های نصب‌شده: ':'Installed packs: ')+(packs.filter(p=>p.installed).reduce((n,p)=>n+p.size,0)/1e6).toFixed(1)+' MB';
    $('wifiLabel').textContent=fa?'دانلود فقط با Wi-Fi':'Download over Wi-Fi only';
    $('importPack').textContent=fa?'ورود فایل':'Import file';
    const installed=new Set(['fa']);
    const rows=[], bad=packs.filter(p=>p.damaged).map(p=>p.id);
    $('packWarning').hidden=!bad.length;
    $('packWarning').textContent=(fa?'بستهٔ خراب؛ دوباره دانلود کن: ':'Damaged pack. Download again: ')+bad.join(', ');
    for (const pack of packs) {
      if (pack.installed) for(const lang of pack.langs) installed.add(lang);
      if(![pack.id,...pack.langs.map(label)].join(' ').toLowerCase().includes(search)) continue;
      rows.push({label:`${pack.damaged?'⚠ ':''}${label(pack.langs[0])} / \u2066${pack.id}\u2069${pack.installed?(fa?' · نصب شده':' · Installed'):''}`,id:pack.id});
    }
    $('managePacks').textContent=fa?'مدیریت و دانلود زبان‌ها':'Manage language packs';
    FloatingMenu.bind($('packList'),rows,old,packUI);
    FloatingMenu.bind($('modelLang'),Array.from(installed,id=>({id,label:label(id)})),selectedLang,
      modelLang=>api.updateSettings({modelLang}).then(render,packUI));
    const pack=packs.find(p=>p.id===$('packList').value);
    $('packSearch').disabled=downloading;
    $('getPack').disabled=!pack;
    $('importPack').disabled=downloading || !pack;
    if (!pack) { $('packInfo').textContent=fa?'بسته‌ای پیدا نشد':'No matching pack';$('removePack').hidden=true;return; }
    $('packInfo').textContent=`${(pack.size/1e6).toFixed(1)} MB · ${pack.langs.map(label).join(' / ')}`;
    $('packList').disabled=downloading;
    $('packProgress').hidden=!downloading;
    $('getPack').textContent=downloading?(fa?'مکث':'Pause'):pack.installed?(fa?'نصب مجدد':'Reinstall'):pack.partial?(fa?'ادامه':'Resume'):(fa?'دانلود':'Download');
    $('removePack').hidden=!(pack.installed || pack.partial || pack.damaged || downloading);
    $('removePack').textContent=downloading?(fa?'لغو':'Cancel'):(fa?'حذف بسته':'Remove pack');
  }
  $('packSearch').oninput=packUI;
  $('wifiOnly').onchange=e=>api.updateSettings({wifiOnly:e.target.checked}).then(render);
  $('voiceEdits').onchange=e=>api.updateSettings({voiceEdits:e.target.value}).then(render);
  $('editsExample').onclick=()=>{
    $('voiceEdits').value=currentLang==='fa'?'pause=مکث دیکته\nresume=ادامه دیکته\nnext=پیام بعدی\nword=حذف کلمه آخر\nclear=پاک کن دیکته\nundo=برگردان ویرایش':'pause=pause dictation\nresume=resume dictation\nnext=next message\nword=delete last word\nclear=clear dictation\nundo=undo edit';
    $('voiceEdits').onchange({target:$('voiceEdits')});
  };
  api.onPackProgress?.(n=>$('packProgress').value=n);
  async function transfer(remove,local=false) {
    if (downloading) return remove?api.cancelPack():api.pausePack();
    const pack=packs.find(p=>p.id===$('packList').value);
    if (!pack) return;
    if (remove && pack.installed && selectedLang!=='fa' && pack.langs.includes(selectedLang)) {
      $('packInfo').textContent=currentLang==='fa'?'اول یک زبان دیگر را انتخاب کن.':'Select another language first.';return;
    }
    downloading=true; $('packProgress').value=0; packUI();
    let error=false;
    try {
      const done=await (remove?api.removePack(pack.id):local?api.importPack(pack.id):api.downloadPack(pack.id));
      if (!remove && done && !pack.installed && pack.langs.length===1) render(await api.updateSettings({modelLang:pack.langs[0]}));
    } catch {error=true;}
    finally {
      downloading=false; packs=await api.listPacks(); packUI();
      if (error) $('packInfo').textContent=currentLang==='fa'?'عملیات انجام نشد؛ فایل، اتصال، تنظیم Wi-Fi و فضای خالی را بررسی کن.':'Check file, connection, Wi-Fi preference and disk space.';
      else if(!remove && !pack.installed && packs.find(p=>p.id===pack.id)?.installed && pack.langs.length>1) $('packInfo').textContent=currentLang==='fa'?'نصب شد. زبان گفتار را از فهرست بالا انتخاب کن.':'Installed. Choose the dictation language above.';
    }
  }
  $('getPack').onclick=()=>transfer(false);
  $('importPack').onclick=()=>transfer(false,true);
  $('removePack').onclick=()=>transfer(true);
  function preview() {
    const el=$('sample'), value=el.value;
    const start=insertion==='append'?value.length:el.selectionStart;
    const end=insertion==='append'||(insertion==='replace' && el.selectionEnd===start)?value.length:el.selectionEnd;
    const before=value.slice(0,start), after=value.slice(end);
    const word=currentLang==='fa'?'دوست من':'friend';
    const space=insertion==='append'||el.selectionStart===el.selectionEnd;
    const left=/[\p{L}\p{N}]$/u.test(before), right=/^[\p{L}\p{N}]/u.test(after);
    $('sampleOutput').textContent=before+(space&&left&&!right?' ':'')+word+(space&&right&&!left?' ':'')+after;
  }
  for(const event of ['input','keyup','click','select']) $('sample').addEventListener(event,preview);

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
    document.title = $('appTitle').textContent;
    $('appSub').textContent = fa ? 'آفلاین' : 'Offline';
    $('homeTab').textContent = fa ? 'خانه' : 'Home';
    $('speechTab').textContent = fa ? 'گفتار' : 'Dictation';
    $('settingsTab').textContent = fa ? 'تنظیمات' : 'Settings';
    $('helpTitle').textContent = fa ? 'راهنما' : 'Help';
    $('help').textContent = fa ? 'داخل کادر متن کلیک کن. برای شروع و پایان ضبط روی میکروفون بزن یا از میانبرهای بخش تنظیمات استفاده کن. برای درج نشانه‌ها بگو «علامت سؤال» یا «خط جدید». با بستن پنجره، برنامه کنار ساعت ویندوز می‌ماند.' : 'Focus a text field. Use the microphone or a shortcut from Settings to start and stop. Say “question mark” or “new line” for punctuation. Closing this window leaves the app in the system tray.';
    const labels = {
      dragHint:['میکروفون گوشهٔ بالا سمت چپ کادر فعال می‌آید. اگر آن را جابه‌جا کنی، فاصله‌اش از همین گوشه در کادرهای دیگر هم حفظ می‌شود.','The microphone follows the upper-left corner of the focused field. Drag to adjust its offset for all fields.'],
      resetPosition:['بازگشت به حالت پیش‌فرض','Restore the default position'],
      continuousLabel:['تایپ پیوسته','Continuous typing'],
      continuousHint:['پس از ارسال یا پاک کردن متن، در همان کادر ادامه بده. هر پیام تا ۵ دقیقه.','Keep speaking after sending or clearing the same field. Up to 5 minutes per message.'],
      autoStopLabel:['توقف با فرمان صوتی','Stop by voice command'],
      autoStopHint:['فرمان را در پایان جمله بگو و کمی مکث کن. فرمان در متن نهایی نمی‌آید.','Say the command last and pause. The command is removed from the transcript.'],
      commandLabel:['فرمان توقف','Stop command'],
      elongatedLabel:['اصلاح کلمه‌های کشیده','Fix stretched words'],
      elongatedHint:['مثلاً «سلاااام» به «سلام» تبدیل می‌شود.','For example, “helloooo” becomes “hello”.'],
      copyClipboardLabel:['کپی در کلیپ‌بورد','Copy to clipboard'],
      copyClipboardHint:['پس از درج، متن نهایی را هم کپی کن.','Also copy the final text after insertion.'],
      keyTitle:['میانبرهای شروع و توقف ضبط','Recording shortcuts'],
      keyHint:['روی میانبر بزن و کلید دلخواه را فشار بده. از F1 تا F24 یا ترکیب با Ctrl یا Alt استفاده کن. برای انصراف Esc بزن.','Click a shortcut, then press F1–F24 or a combination with Ctrl or Alt. Esc cancels.'],
      resetKeys:['بازگشت به پیش‌فرض','Restore defaults'],
      keyError:['میانبر تکراری، نامعتبر یا در اختیار برنامهٔ دیگری است.','Shortcut is invalid, duplicated or already in use.']
    };
    for (const [id, pair] of Object.entries(labels)) $(id).textContent = pair[fa ? 0 : 1];
    $('secLang').textContent = fa ? 'زبان' : 'Language';
    $('lblUiLang').textContent = fa ? 'زبان برنامه' : 'App language';
    $('lblModelLang').textContent = fa ? 'زبان گفتار' : 'Dictation language';
    $('secStyle').textContent = fa ? 'دکمهٔ شناور' : 'Floating button';
    $('dark').textContent = fa ? 'تیره' : 'Dark';
    $('light').textContent = fa ? 'روشن' : 'Light';
    $('advanced').textContent = fa ? 'اندازه، موقعیت و شفافیت' : 'Size, position & opacity';
    $('sizeLabel').textContent = fa ? 'اندازهٔ دکمه' : 'Button size';
    $('opacityLabel').textContent = fa ? 'شفافیت' : 'Opacity';
    $('lblOnlyText').textContent = fa ? 'نمایش فقط در کادر متن' : 'Show only in text fields';
    $('subOnlyText').textContent = fa
      ? 'آیکون شناور فقط هنگام کلیک روی باکس تایپ ظاهر می‌شود'
      : 'Show the floating button only when a text input is focused';
    $('secDict').textContent = fa ? 'درج متن' : 'Text insertion';
    $('lblInsertMode').textContent = fa ? 'حالت درج متن' : 'Insertion mode';
    $('optReplace').textContent = fa ? 'جایگزینی تا پایان' : 'Replace to end';
    $('optInsert').textContent = fa ? 'درج بین متن' : 'Insert in place';
    $('optAppend').textContent = fa ? 'افزودن به آخر' : 'Append';
    $('sampleHint').textContent=fa?'کرسر را جابه‌جا کن؛ نمونهٔ درج «دوست من»:':'Move the cursor to preview “friend”:';
    if ($('sample').lang!==lang) {
      $('sample').lang=lang;
      $('sample').value=fa?'سلام خوبی؟':'Hello how are you?';
      $('sample').setSelectionRange(fa?5:6,fa?5:6);
    }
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

  let enabled = true, dirty = false, shortcuts = [], listening = null;
  const speechOptions = ['continuous','autoStop','elongated','copyClipboard','spokenNumbers'];
  function showKeys() {
    const fa = currentLang === 'fa';
    const names = shortcuts.map(k => k.replace(/(Key|Digit)(?=[A-Z0-9]$)/,'').replaceAll('+',' + '));
    names.forEach((name,i) => {
      $('key'+i).textContent = listening===i ? (fa?'کلیدها را فشار بده…':'Press keys…') : name || (fa?'تعیین میانبر':'Set shortcut');
      $('key'+i).classList.toggle('listening',listening===i);
      $('clear'+i).disabled = !name;
      $('clear'+i).setAttribute('aria-label',(fa?'حذف میانبر ':'Remove shortcut ')+(i+1));
    });
    $('footer').textContent = [...names.filter(Boolean),'TinyASR Offline'].join('  •  ');
  }
  function capture(index) {
    listening=index;
    api.captureShortcut?.(index!==null);
    showKeys();
  }
  async function saveKeys(next) {
    capture(null);
    try {render(await api.updateSettings({shortcuts:next}));}
    catch { $('keyError').hidden=false; $('keyError').textContent = (currentLang==='fa'?'این میانبر ثبت نشد؛ تنظیمات قبلی حفظ شد: ':'Registration failed; previous keys kept: ') + next.filter((v,i)=>v && v!==shortcuts[i]).join(' / '); }
  }
  for (const i of [0,1]) {
    $('key'+i).onclick = () => { $('keyError').hidden=true; capture(i); };
    $('key'+i).onblur = () => { if (listening===i) capture(null); };
    $('clear'+i).onclick = () => saveKeys(shortcuts.map((v,j)=>j===i?'':v));
  }
  window.addEventListener('blur',()=>{if(listening!==null)capture(null);});
  $('resetKeys').onclick=()=>saveKeys(['F9','Ctrl+Shift+Space']);
  document.addEventListener('keydown', e => {
    if(listening===null)return;
    e.preventDefault(); e.stopPropagation();
    if(e.code==='Escape') return capture(null);
    if(e.repeat || /^(Control|Shift|Alt|Meta)/.test(e.code))return;
    if(e.metaKey || (!(e.ctrlKey||e.altKey) && !/^F\d+$/.test(e.code))) { $('keyError').hidden=false; return; }
    const value=[e.ctrlKey&&'Ctrl',e.altKey&&'Alt',e.shiftKey&&'Shift',e.code].filter(Boolean).join('+');
    saveKeys(shortcuts.map((v,i)=>i===listening?value:v));
  },true);
  function render(s) {
    currentLang = s.uiLang || 'fa';
    if (s.appVersion) currentVersion = s.appVersion;
    applyUiLang(currentLang);
    const fa = currentLang === 'fa';
    enabled = s.enabled !== false;
    $('hero').classList.toggle('on', enabled);
    $('ready').textContent = enabled ? (fa ? 'آمادهٔ گفتار' : 'Ready to dictate') : (fa ? 'تایپ صوتی' : 'Voice typing');
    $('hint').textContent = enabled ? (fa ? 'برای ضبط، روی میکروفون کنار کادر متن بزن' : 'Tap the microphone beside the text field') : (fa ? 'تبدیل گفتار به متن، روی همین دستگاه' : 'On-device speech to text');
    $('enabled').textContent = enabled ? (fa ? 'توقف دکمهٔ شناور' : 'Stop floating button') : (fa ? 'شروع دکمهٔ شناور' : 'Start floating button');
    $('enabled').setAttribute('aria-pressed', String(enabled));
    $('micSize').value = s.micSize ?? 34;
    $('opacity').value = s.opacity ?? 95;
    $('resetPosition').hidden = !s.fieldOffset && !s.fallbackPosition;
    for (const key of speechOptions) $(key).checked = s[key]!==false;
    $('wifiOnly').checked=!!s.wifiOnly;
    $('numbersLabel').textContent=fa?'تبدیل عددهای گفتاری به رقم':'Format spoken numbers';
    $('editsTitle').textContent=fa?'فرمان‌های ویرایش صوتی':'Voice editing commands';
    $('editsHint').textContent=fa?'هر خط: نام فرمان=عبارت دلخواه. مکث فقط درج متن را متوقف می‌کند و میکروفون روشن می‌ماند. پیام بعدی خط جدید می‌سازد و چیزی ارسال نمی‌کند. برای غیرفعال کردن، متن را پاک کن.':'One action=phrase per line. Pause keeps the microphone on. Next inserts a line break without sending. Clear to disable.';
    $('editsExample').textContent=fa?'استفاده از فرمان‌های پیشنهادی':'Use suggested commands';
    if(document.activeElement!==$('voiceEdits')) $('voiceEdits').value=s.voiceEdits||'';
    $('commandRow').hidden = !s.autoStop;
    if(document.activeElement!==$('stopCommand')) $('stopCommand').value = s.stopCommand || 'تمام';
    shortcuts=s.shortcuts || ['F9','Ctrl+Shift+Space'];
    const conflicts = s.shortcutConflict || [];
    $('keyError').hidden=!conflicts.length;
    if (conflicts.length) $('keyError').textContent += ' '+conflicts.join(' / ');
    showKeys();
    if (!pendingUpdate && !$('btnCheckUpdate').disabled) $('lblUpdateStatus').textContent = fa ? 'بررسی نسخهٔ جدید در گیت‌هاب' : 'Check GitHub for a new version';
    setSeg('segUiLang', s.uiLang);
    selectedLang=s.modelLang; packUI();
    insertion=s.insertMode; preview();
    setSeg('segTheme', s.theme);
    setSeg('segInsertMode', s.insertMode);
    $('chkOnlyText').checked = !!s.onlyInTextField;
    $('chkEnTerms').checked = s.englishTerms !== false;
    if (!dirty) $('txtGlossary').value = s.englishTermsCustom || '';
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
  async function refreshPacks(){
    if (downloading) return;
    packs=await api.listPacks();
    if (selectedLang!=='fa' && !packs.some(p=>p.installed && p.langs.includes(selectedLang))) {
      render(await api.updateSettings({modelLang:'fa'}));
    } else packUI();
  }
  refreshPacks();
  window.addEventListener('focus',refreshPacks);
  $('managePacks').parentElement.ontoggle=e=>{if(e.target.open) refreshPacks();};
  wireSeg('segTheme', 'theme');
  $('resetPosition').onclick = () => api.updateSettings({fieldOffset:null,fallbackPosition:null}).then(render);
  wireSeg('segInsertMode', 'insertMode');
  const scroll = document.querySelector('main');
  const positions = {};
  for (const tab of document.querySelectorAll('nav button')) {
    tab.onclick = () => {
      const old = document.querySelector('section:not([hidden])');
      positions[old.id] = scroll.scrollTop;
      old.hidden = true;
      $(tab.dataset.page).hidden = false;
      scroll.scrollTop = positions[tab.dataset.page] || 0;
      for (const b of document.querySelectorAll('nav button')) b.setAttribute('aria-pressed', String(b === tab));
    };
  }
  $('enabled').onclick = () => api.updateSettings({enabled: !enabled}).then(render);
  for (const k of ['micSize', 'opacity']) $(k).onchange = () => api.updateSettings({[k]: Number($(k).value)}).then(render);
  for (const k of speechOptions) $(k).onchange = () => api.updateSettings({[k]: $(k).checked}).then(render);
  $('stopCommand').onchange = () => api.updateSettings({stopCommand:$('stopCommand').value.trim() || 'تمام'}).then(render);
  $('stopCommand').onkeydown = e => {if(e.key==='Enter') e.target.blur();};
  $('txtGlossary').oninput = () => {dirty = true;};

  $('chkOnlyText').addEventListener('change', (e) => {
    api.updateSettings({ onlyInTextField: e.target.checked }).then(render);
  });
$('chkEnTerms').addEventListener('change', (e) => {
    api.updateSettings({ englishTerms: e.target.checked }).then(render);
  });
  $('btnSaveGlossary').addEventListener('click', () => {
    dirty = false;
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

  api.onSettingsUpdated(render);
  const initial = await api.getSettings();
  render(initial);
})();

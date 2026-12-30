// FloatingMic — main process (Windows, Electron).
// Mobile-size floating shortcut bar docked to a screen edge. Idle it collapses
// to a thin tab; hover expands it. Two persisted themes:
//   'edge'   (4) black/white edge tab, red dot, vertical shortcut bar
//   'island' (2) dynamic-island capsule, waveform + timer
// Interface language and transcription-model language (fa/en) are separate
// persisted settings; the bar's language chip flips both at once, the
// tray/right-click menu can set each one on its own. Insert mode is a
// persisted setting too: 'replace' (default) replaces from the cursor
// to the end of the line, 'insert' inserts at the cursor and keeps
// the following text — see insertion.js / the typing section below.
// Idle cost: no animations/timers in the renderer; the model stays warm
// in its Worker for 5 min after last use (pre-warmed on hover), then is
// terminated and freed.
// hardware acceleration off (tiny static UI does not need a GPU process).
// The window is focusable:false, but a click / tray / menu can still
// take activation from the target app on Windows, so the target window
// (+ its selection) is captured before the click and focus is restored
// to it before every keystroke injection — see sendkeys-helper.js.
'use strict';
const { app, BrowserWindow, Tray, Menu, globalShortcut, ipcMain, clipboard, screen, nativeImage, session } = require('electron');
const path = require('path');
const fs = require('fs');
const os = require('os');
const { pasteTextPreservingClipboard, snapshotClipboard, restoreClipboard } = require('./clipboard-paste');
const Strings = require('./strings');
const { createSendKeysHelper } = require('./sendkeys-helper');
const { createFocusWatcher } = require('./focus-watcher');
const Insertion = require('./insertion');
const Updater = require('./updater');
const sendKeysHelper = createSendKeysHelper({ idleMs: 60000 });

app.disableHardwareAcceleration();

let win = null;
let settingsWin = null;
let tray = null;
let quitting = false;
let state = 'idle'; // idle | recording | transcribing | done | error
let mode = 'collapsed'; // collapsed | expanded | recording | busy
let lastTranscript = ''; // tray-menu recovery copy
let textFieldFocused = false;

// Window size (DIP) per theme + mode. Renderer CSS matches these exactly.
const SIZES = {
  edge:   { collapsed: [16, 72],  expanded: [60, 238], recording: [64, 168], busy: [64, 168] },
  island: { collapsed: [20, 64],  expanded: [304, 50], recording: [248, 54], busy: [248, 54] },
};
const THEMES = ['edge', 'island'];

// ---- persisted settings (theme / dock edge / vertical position) -----------
const settings = {
  theme: 'edge', edge: 'right', centerY: null, uiLang: 'fa', modelLang: 'fa',
  insertMode: 'replace', onlyInTextField: true, englishTerms: true, englishTermsCustom: '',
};
function settingsFile() { return path.join(app.getPath('userData'), 'settings.json'); }
function loadSettings() {
  try {
    const s = JSON.parse(fs.readFileSync(settingsFile(), 'utf8'));
    if (THEMES.includes(s.theme)) settings.theme = s.theme;
    if (s.edge === 'left' || s.edge === 'right') settings.edge = s.edge;
    if (Number.isFinite(s.centerY)) settings.centerY = s.centerY;
    if (Strings.isLang(s.uiLang)) settings.uiLang = s.uiLang;
    if (Strings.isLang(s.modelLang)) settings.modelLang = s.modelLang;
    settings.insertMode = Insertion.normalizeInsertMode(s.insertMode);
    if (typeof s.onlyInTextField === 'boolean') settings.onlyInTextField = s.onlyInTextField;
    if (typeof s.englishTerms === 'boolean') settings.englishTerms = s.englishTerms;
    if (typeof s.englishTermsCustom === 'string') settings.englishTermsCustom = s.englishTermsCustom;
  } catch (_) { /* first run: defaults */ }
}
function saveSettings() {
  try { fs.writeFileSync(settingsFile(), JSON.stringify(settings)); } catch (_) {}
}

const STATE_KEYS = {
  idle: 'stateIdle', recording: 'stateRecording',
  transcribing: 'stateTranscribing', done: 'stateDone', error: 'stateError',
};
const t = (key) => Strings.t(settings.uiLang, key);

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => showSettingsWindow());
  app.whenReady().then(start);
}

function start() {
  loadSettings();
  // Allow microphone only; deny every other permission request.
  session.defaultSession.setPermissionRequestHandler((_wc, permission, cb) => cb(permission === 'media'));
  session.defaultSession.setPermissionCheckHandler((_wc, permission) => permission === 'media');

  createWindow();
  createSettingsWindow();
  createTray();
  registerShortcuts();
  syncFocusWatcher();
  screen.on('display-metrics-changed', () => applyLayout());
  screen.on('display-removed', () => applyLayout());

  app.on('activate', showSettingsWindow);
}

const focusWatcher = createFocusWatcher({
  onChange: (focused) => {
    textFieldFocused = focused;
    syncOverlayVisibility();
  },
});

function syncFocusWatcher() {
  if (settings.onlyInTextField) focusWatcher.start();
  else focusWatcher.stop();
  syncOverlayVisibility();
}

function syncOverlayVisibility() {
  if (!win) return;
  if (!settings.onlyInTextField || textFieldFocused || state === 'recording' || state === 'transcribing') {
    if (!win.isVisible()) win.showInactive();
  } else if (win.isVisible()) {
    win.hide();
  }
}

function createSettingsWindow() {
  if (settingsWin) return;
  settingsWin = new BrowserWindow({
    width: 420,
    height: 760,
    minWidth: 360,
    minHeight: 560,
    resizable: true,
    maximizable: false,
    show: false,
    title: t('appName'),
    icon: path.join(__dirname, 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
    },
  });
  settingsWin.setMenuBarVisibility(false);
  settingsWin.loadFile(path.join(__dirname, 'settings.html'));
  // Clicking X minimizes to System Tray instead of quitting.
  settingsWin.on('close', (e) => {
    if (!quitting) {
      e.preventDefault();
      settingsWin.hide();
    }
  });
  settingsWin.on('closed', () => { settingsWin = null; });
}

function showSettingsWindow() {
  if (!settingsWin) createSettingsWindow();
  settingsWin.show();
  settingsWin.focus();
}

// Anchor the window flush to the docked edge, centred on settings.centerY.
function targetBounds() {
  const [w, h] = SIZES[settings.theme][mode];
  const { workArea } = screen.getPrimaryDisplay();
  if (settings.centerY == null) settings.centerY = workArea.y + Math.round(workArea.height * 0.62);
  const cy = Math.min(Math.max(settings.centerY, workArea.y + h / 2), workArea.y + workArea.height - h / 2);
  const x = settings.edge === 'right' ? workArea.x + workArea.width - w : workArea.x;
  const y = Math.round(cy - h / 2);
  return { x, y, width: w, height: h };
}

// Expand/collapse: interpolate the window bounds anchored to the docked
// edge with Material's emphasized-decelerate curve (fast start, gentle
// settle, no overshoot/bounce). The 16 ms interval exists only for the
// ~300 ms of the transition and always clears itself — idle still runs
// no timers at all.
// CSS cubic-bezier(x1,y1,x2,y2) as a JS easing function (Newton solve).
function cubicBezier(x1, y1, x2, y2) {
  const cx = 3 * x1, bx = 3 * (x2 - x1) - cx, ax = 1 - cx - bx;
  const cy = 3 * y1, by = 3 * (y2 - y1) - cy, ay = 1 - cy - by;
  const sampleX = (u) => ((ax * u + bx) * u + cx) * u;
  const sampleY = (u) => ((ay * u + by) * u + cy) * u;
  const slopeX = (u) => (3 * ax * u + 2 * bx) * u + cx;
  return (x) => {
    if (x <= 0) return 0;
    if (x >= 1) return 1;
    let u = x;
    for (let i = 0; i < 5; i++) {
      const err = sampleX(u) - x;
      if (Math.abs(err) < 1e-4) break;
      const d = slopeX(u);
      if (Math.abs(d) < 1e-4) break;
      u -= err / d;
    }
    return sampleY(u);
  };
}
let layoutAnim = null;
function stopLayoutAnim() {
  if (layoutAnim) { clearInterval(layoutAnim); layoutAnim = null; }
}
function applyLayout(animate) {
  if (!win) return;
  const target = targetBounds();
  stopLayoutAnim();
  const from = win.getBounds();
  const growing = target.width * target.height > from.width * from.height;
  if (!animate || (from.width === target.width && from.height === target.height)) {
    win.setBounds(target);
    return;
  }
  const { workArea } = screen.getPrimaryDisplay();
  const duration = growing ? 340 : 240;
  const startedAt = Date.now();
  const ease = cubicBezier(0.05, 0.7, 0.1, 1); // Material emphasized decelerate
  layoutAnim = setInterval(() => {
    if (!win) { stopLayoutAnim(); return; }
    const t = Math.min(1, (Date.now() - startedAt) / duration);
    const k = ease(t);
    const w = Math.round(from.width + (target.width - from.width) * k);
    const h = Math.round(from.height + (target.height - from.height) * k);
    // Re-anchor every frame: flush to the docked edge, centred on the
    // target's centre, clamped inside the work area (overshoot included).
    const cy = target.y + target.height / 2;
    const x = settings.edge === 'right' ? workArea.x + workArea.width - w : workArea.x;
    const y = Math.round(Math.min(
      Math.max(cy - h / 2, workArea.y),
      workArea.y + workArea.height - h
    ));
    win.setBounds({ x, y, width: w, height: h });
    if (t >= 1) { stopLayoutAnim(); win.setBounds(target); }
  }, 16);
}

function createWindow() {
  const [w, h] = SIZES[settings.theme][mode];
  win = new BrowserWindow({
    width: w,
    height: h,
    frame: false,
    transparent: true,
    resizable: false,
    maximizable: false,
    minimizable: false,
    fullscreenable: false,
    skipTaskbar: true,
    alwaysOnTop: true,
    focusable: false, // key: clicking must not steal focus from the target app
    hasShadow: false,
    show: false,
    icon: path.join(__dirname, 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false, // preload needs fs to read the bundled model files
      // backgroundThrottling left at its default (true): idle window costs ~0.
    },
  });
  win.setAlwaysOnTop(true, 'screen-saver');
  win.setVisibleOnAllWorkspaces(true, { visibleOnFullScreen: true });
  applyLayout();
  win.loadFile(path.join(__dirname, 'renderer.html'));
  // Explicit WS_EX_NOACTIVATE on the overlay HWND (applied by the
  // helper when it next runs — hover/recording — not at idle).
  sendKeysHelper.setOverlay(overlayHwnd());
  win.once('ready-to-show', () => { if (!settings.onlyInTextField) win.showInactive(); });
  win.on('close', (e) => { if (!quitting) { e.preventDefault(); win.hide(); } });
  win.on('closed', () => { win = null; });
}

function showWindow() {
  if (!win) { createWindow(); return; }
  applyLayout();
  sendKeysHelper.setOverlay(overlayHwnd());
  if (!win.isVisible()) win.showInactive();
}

function overlayHwnd() {
  if (!win) return null;
  try { return Insertion.hwndFromBuffer(win.getNativeWindowHandle()); }
  catch (_) { return null; }
}

function toggleRecording() {
  showWindow();
  if (win) win.webContents.send('toggle-recording');
}

function setTheme(theme) {
  if (!THEMES.includes(theme) || theme === settings.theme) return;
  settings.theme = theme;
  saveSettings();
  applyLayout(true);
  if (win) win.webContents.send('theme-changed', theme);
  refreshTrayMenu();
}

function broadcastLanguage() {
  if (win) win.webContents.send('language-changed', {
    uiLang: settings.uiLang, modelLang: settings.modelLang,
  });
  refreshTrayMenu();
}
function setUiLang(lang) {
  if (!Strings.isLang(lang) || lang === settings.uiLang) return;
  settings.uiLang = lang;
  saveSettings();
  broadcastLanguage();
}
function setModelLang(lang) {
  if (!Strings.isLang(lang) || lang === settings.modelLang) return;
  settings.modelLang = lang;
  saveSettings();
  broadcastLanguage();
}
// The bar chip: one tap flips interface + model together. A recording in
// progress keeps the model it started with (renderer snapshots it).
function toggleLanguage() {
  const next = settings.modelLang === 'fa' ? 'en' : 'fa';
  settings.modelLang = next;
  settings.uiLang = next;
  saveSettings();
  broadcastLanguage();
}

function setInsertMode(mode) {
  mode = Insertion.normalizeInsertMode(mode);
  if (mode === settings.insertMode) return;
  settings.insertMode = mode;
  saveSettings();
  // A recording in progress keeps the mode it started with
  // (dictationInsertMode snapshot); this applies from the next one.
  if (win) win.webContents.send('insert-mode-changed', mode);
  refreshTrayMenu();
}
function toggleInsertMode() {
  setInsertMode(settings.insertMode === 'replace' ? 'insert' : 'replace');
}

function menuTemplate() {
  const langItem = (lang, current, set) => ({
    label: lang === 'fa' ? t('langFa') : t('langEn'),
    type: 'radio', checked: current === lang, click: () => set(lang),
  });
  return [
    { label: t('appName'), enabled: false },
    { label: t(STATE_KEYS[state]), enabled: false },
    { type: 'separator' },
    {
      label: state === 'recording' ? t('stopRecording') : t('startRecording'),
      accelerator: 'Ctrl+Shift+Space',
      click: toggleRecording,
    },
    { type: 'separator' },
    { label: t('themeEdge'), type: 'radio', checked: settings.theme === 'edge', click: () => setTheme('edge') },
    { label: t('themeIsland'), type: 'radio', checked: settings.theme === 'island', click: () => setTheme('island') },
    { type: 'separator' },
    {
      label: t('uiLanguage'),
      submenu: Strings.LANGS.map((l) => langItem(l, settings.uiLang, setUiLang)),
    },
    {
      label: t('modelLanguage'),
      submenu: Strings.LANGS.map((l) => langItem(l, settings.modelLang, setModelLang)),
    },
    {
      label: t('insertMode'),
      submenu: [
        { label: t('modeReplace'), type: 'radio',
          checked: settings.insertMode === 'replace',
          click: () => setInsertMode('replace') },
        { label: t('modeInsert'), type: 'radio',
          checked: settings.insertMode === 'insert',
          click: () => setInsertMode('insert') },
      ],
    },
    { type: 'separator' },
    {
      label: t('copyLast'),
      enabled: !!lastTranscript,
      click: () => { if (lastTranscript) clipboard.writeText(lastTranscript); },
    },
    { type: 'separator' },
    { label: t('openSettings'), click: showSettingsWindow },
    { label: t('showBar'), click: showWindow },
    { label: t('hideBar'), click: () => win && win.hide() },
    { type: 'separator' },
    { label: t('quit'), click: quit },
  ];
}

function createTray() {
  const icon = nativeImage.createFromPath(path.join(__dirname, 'icon.png'));
  tray = new Tray(icon.isEmpty() ? nativeImage.createEmpty() : icon.resize({ width: 32, height: 32 }));
  tray.on('click', toggleRecording);
  tray.on('double-click', showSettingsWindow);
  refreshTrayMenu();
}

function refreshTrayMenu() {
  if (!tray) return;
  tray.setToolTip(t('appName') + ' — ' + t(STATE_KEYS[state]));
  tray.setContextMenu(Menu.buildFromTemplate(menuTemplate()));
}

function registerShortcuts() {
  for (const accel of ['CommandOrControl+Shift+Space', 'F9']) {
    try {
      const ok = globalShortcut.register(accel, toggleRecording);
      if (!ok) console.error('globalShortcut not registered (already in use?):', accel);
    } catch (e) {
      console.error('globalShortcut error:', accel, e.message);
    }
  }
}

function quit() {
  quitting = true;
  focusWatcher.stop();
  sendKeysHelper.dispose();
  globalShortcut.unregisterAll();
  app.quit();
}

app.on('window-all-closed', () => { /* tray app: keep running */ });
app.on('will-quit', () => globalShortcut.unregisterAll());

// ---- target window capture --------------------------------------------------
// Captured on hover (before the click that may steal activation, while
// the target's selection is still intact) and again at recording start
// (hotkey start: foreground is still the target). The helper restores
// focus to this window before injecting keystrokes if the overlay /
// tray / menu took it, and refuses to inject into a different app the
// user switched to mid-dictation. `selection` (UIA, read-only) lets a
// cancel put the originally selected text back.
let hovered = false;
let targetCapture = null; // { hwnd, selection, at }
let pendingCapture = Promise.resolve();
let lastHoverCaptureAt = 0;

function captureTarget(withSelection) {
  sendKeysHelper.setOverlay(overlayHwnd());
  const run = sendKeysHelper.capture(withSelection !== false)
    .then((res) => {
      if (res && res.hwnd && res.hwnd !== '0') {
        // A no-selection capture (menu) of the same window keeps the
        // selection an earlier hover capture read.
        const keepSelection = withSelection === false && targetCapture &&
          targetCapture.hwnd === res.hwnd;
        targetCapture = {
          hwnd: res.hwnd,
          selection: keepSelection ? targetCapture.selection : res.selection,
          at: Date.now(),
        };
        return true; // adopted: foreground was a real app
      }
      return false; // overlay/shell foreground: keep previous capture
    })
    .catch(() => false);
  pendingCapture = run;
  return run;
}

// Recording start: fresh capture wins; a pre-click capture is kept
// only while it is still plausibly the target (insertion.js), else
// dropped so focus is never yanked back to a stale window.
async function captureForRecording() {
  const adopted = await captureTarget(true);
  const decision = Insertion.captureDecision({
    adopted,
    hovered,
    hasCapture: !!targetCapture,
    captureAgeMs: targetCapture ? Date.now() - targetCapture.at : Infinity,
  });
  if (decision === 'clear') {
    targetCapture = null;
    await sendKeysHelper.clearTarget().catch(() => {});
  }
}

function clearTargetCapture() {
  targetCapture = null;
  sendKeysHelper.clearTarget().catch(() => {});
}

// ---- IPC from renderer ----------------------------------------------------

ipcMain.handle('get-settings', () => ({
  theme: settings.theme, edge: settings.edge,
  uiLang: settings.uiLang, modelLang: settings.modelLang,
  insertMode: settings.insertMode,
  onlyInTextField: settings.onlyInTextField,
  englishTerms: settings.englishTerms,
  englishTermsCustom: settings.englishTermsCustom,
  appVersion: app.getVersion(),
}));

ipcMain.handle('update-settings', (_e, patch) => {
  if (!patch || typeof patch !== 'object') return settings;
  if (THEMES.includes(patch.theme)) setTheme(patch.theme);
  if (patch.edge === 'left' || patch.edge === 'right') {
    settings.edge = patch.edge;
    saveSettings();
    applyLayout();
    if (win) win.webContents.send('edge-changed', settings.edge);
  }
  if (Strings.isLang(patch.uiLang)) setUiLang(patch.uiLang);
  if (Strings.isLang(patch.modelLang)) setModelLang(patch.modelLang);
  if (patch.insertMode) setInsertMode(patch.insertMode);
  if (typeof patch.onlyInTextField === 'boolean') {
    settings.onlyInTextField = patch.onlyInTextField;
    saveSettings();
    syncFocusWatcher();
  }
  if (typeof patch.englishTerms === 'boolean') {
    settings.englishTerms = patch.englishTerms;
    saveSettings();
  }
  if (typeof patch.englishTermsCustom === 'string') {
    settings.englishTermsCustom = patch.englishTermsCustom;
    saveSettings();
  }
  if (win) win.webContents.send('settings-updated', {
    englishTerms: settings.englishTerms,
    englishTermsCustom: settings.englishTermsCustom,
  });
  return {
    theme: settings.theme, edge: settings.edge,
    uiLang: settings.uiLang, modelLang: settings.modelLang,
    insertMode: settings.insertMode,
    onlyInTextField: settings.onlyInTextField,
    englishTerms: settings.englishTerms,
    englishTermsCustom: settings.englishTermsCustom,
    appVersion: app.getVersion(),
  };
});

// ---- In-app updater (GitHub Releases) -------------------------------------

let updateAbort = null;
let downloadedUpdatePath = '';

ipcMain.handle('check-update', async () => {
  return Updater.checkForUpdate(app.getVersion());
});

ipcMain.handle('download-update', async (_e, url) => {
  if (!url || typeof url !== 'string') throw new Error('Invalid download URL');
  if (updateAbort) {
    try { updateAbort.abort(); } catch {}
  }
  updateAbort = new AbortController();
  downloadedUpdatePath = '';
  const dest = path.join(os.tmpdir(), 'FloatingMic-Windows-update.zip');
  try {
    await Updater.downloadFile(url, dest, (progress) => {
      if (settingsWin && !settingsWin.isDestroyed()) {
        settingsWin.webContents.send('update-progress', progress);
      }
    }, updateAbort.signal);
    downloadedUpdatePath = dest;
    return { ok: true, path: dest };
  } finally {
    updateAbort = null;
  }
});

ipcMain.on('cancel-update', () => {
  if (updateAbort) {
    try { updateAbort.abort(); } catch {}
    updateAbort = null;
  }
});

ipcMain.handle('install-update', () => {
  if (!downloadedUpdatePath || !fs.existsSync(downloadedUpdatePath)) {
    throw new Error('Update archive is not downloaded yet');
  }
  const exePath = process.execPath;
  const appDir = path.dirname(exePath);
  Updater.applyUpdateAndRestart(downloadedUpdatePath, appDir, exePath, process.pid);
  setTimeout(() => app.quit(), 150);
  return { ok: true };
});

ipcMain.on('state-changed', (_e, s) => {
  if (STATE_KEYS[s]) {
    state = s;
    if (s === 'recording') {
      // Spawn the SendKeys helper now so its startup overlaps the first
      // words instead of delaying the first live paste, and capture
      // the target window/selection (hotkey start: foreground is
      // still the target; click start: keep the hover capture).
      mirrorText = '';
      liveLanded = false;
      dictationInsertMode = settings.insertMode;
      tailPrepared = false;
      capturedTail = null;
      tailReplaced = false;
      sendKeysHelper.warm();
      pendingCapture = captureForRecording();
    }
    syncOverlayVisibility();
    refreshTrayMenu();
  }
});

// Hover-expand is the intent signal before a click: capture the
// target window + selection now, while both are still untouched, and
// warm the helper (which also applies WS_EX_NOACTIVATE to the bar).
ipcMain.on('set-hovered', (_e, v) => {
  hovered = !!v;
  if (!hovered || state === 'recording' || state === 'transcribing') return;
  const now = Date.now();
  if (now - lastHoverCaptureAt < 1500) return;
  lastHoverCaptureAt = now;
  sendKeysHelper.warm();
  captureTarget(true);
});

ipcMain.on('set-mode', (_e, m) => {
  if (SIZES[settings.theme][m] && m !== mode) { mode = m; applyLayout(true); }
});

ipcMain.on('toggle-theme', () => {
  setTheme(settings.theme === 'edge' ? 'island' : 'edge');
});

ipcMain.on('toggle-language', toggleLanguage);

ipcMain.on('toggle-insert-mode', toggleInsertMode);

ipcMain.on('move-by', (_e, dx, dy) => {
  if (!win) return;
  stopLayoutAnim();
  const [x, y] = win.getPosition();
  win.setPosition(Math.round(x + dx), Math.round(y + dy));
});

// Drag finished: snap back to the nearest screen edge and persist position.
ipcMain.on('drag-end', () => {
  if (!win) return;
  const b = win.getBounds();
  const { workArea } = screen.getPrimaryDisplay();
  settings.edge = (b.x + b.width / 2) < (workArea.x + workArea.width / 2) ? 'left' : 'right';
  settings.centerY = Math.round(b.y + b.height / 2);
  saveSettings();
  applyLayout();
  win.webContents.send('edge-changed', settings.edge);
});

ipcMain.on('show-menu', async () => {
  // Capture the target before the menu takes activation (selection
  // read skipped: keep the menu snappy; hover capture already has it).
  if (sendKeysHelper.running) await captureTarget(false);
  Menu.buildFromTemplate(menuTemplate()).popup({ window: win || undefined });
});

// ---- typing into the foreground app ---------------------------------------
// Ctrl+V inserts at the target app's cursor and replaces its selection,
// exactly like a manual paste — provided the target still has focus.
// It may not: clicking the bar to start/stop, the tray icon or the
// menu can take activation even though the bar is focusable:false,
// which used to lose the selection (first paste appended wherever the
// user clicked back) and the final Backspace correction (sent to the
// overlay). So the target window + selection are captured before the
// click (hover / recording start, above) and the helper restores
// focus to it before every injection, or refuses if the user switched
// to a different app (sendkeys-helper.js).
// Live typing sends one diff at a time (Backspace the changed
// provisional suffix, paste the new suffix) in a single SendKeys call.
// This process mirrors the acked provisional text and clamps every
// diff's Backspaces to it, so surrounding document text can never be
// deleted; the first insert replaces the selection (insert mode) or
// the cursor-to-document-end tail selected just before it (replace
// mode, the default), later diffs only rewrite the dictated text.
// Cancel
// diffs the mirror back to the captured selection / document tail.
// The user's clipboard is snapshotted before the first live/final paste
// overwrites it and restored afterwards (clipboard-paste.js); during live
// typing it holds each insert suffix in turn, so copying something else
// mid-dictation is not preserved — see README-WINDOWS.md.
// All typing is serialised on one queue so updates can never interleave.
let typingQueue = Promise.resolve();
let liveSnapshot = null;      // user clipboard, taken at first live insert
let liveClipboardText = null; // last suffix we put on the clipboard
let mirrorText = '';          // provisional text acked into the target
let liveLanded = false;       // an insert/backspace actually landed
// Replace mode (snapshot at recording start): the document tail is
// selected (Ctrl+Shift+End, matching Android) lazily just before the
// first insert — never at recording start, so a no-speech cancel
// leaves the document and
// its selection untouched — and copied first so cancel can restore
// it. Later live diffs only rewrite the mirror, exactly as before,
// so live-typing latency is unchanged after that one extra step.
let dictationInsertMode = 'replace';
let tailPrepared = false;     // Ctrl+Shift+End already sent
let capturedTail = null;      // copied tail ('' = at document end)
let tailReplaced = false;     // first paste replaced the tail

function enqueueTyping(job) {
  const run = typingQueue.then(job, job);
  typingQueue = run.catch(() => {});
  return run;
}

// Persistent PowerShell SendKeys helper (sendkeys-helper.js): one hidden
// process per dictation instead of a fresh powershell.exe spawn per diff,
// which used to dominate live-paste latency. Killed after 60 s idle.
const sendCtrlV = () => sendKeysHelper.send(0, true);
const delay = (ms) => new Promise((r) => setTimeout(r, ms));

// Restore the user's clipboard after live typing/cancel, unless they
// copied something new after our last insert.
async function restoreLiveClipboard() {
  if (!liveSnapshot) return false;
  // Let the target app finish reading the clipboard for the last paste.
  await delay(200);
  let restored = false;
  let current = null;
  try { current = clipboard.readText(); } catch (_) {}
  if (current === liveClipboardText) {
    restoreClipboard(clipboard, liveSnapshot);
    restored = true;
  }
  liveSnapshot = null;
  liveClipboardText = null;
  return restored;
}

function endLiveSession() {
  mirrorText = '';
  liveLanded = false;
  dictationInsertMode = settings.insertMode;
  tailPrepared = false;
  capturedTail = null;
  tailReplaced = false;
  clearTargetCapture();
}

// Replace mode, just before the first insert: Ctrl+Shift+End selects
// from the cursor (extending any selection) to the end of the
// document (matching Android); with copy=true the tail is Ctrl+C'd
// first and read back off a sentinel
// clipboard value, so cancel can put it back (insertion.js). The
// caller must already have snapshotted the user's clipboard.
// Resolves false when the target is not foreground (user switched
// app): nothing was selected or deleted anywhere.
async function prepareReplaceTail(copy) {
  if (dictationInsertMode !== 'replace' || tailPrepared) return true;
  let sentinel = null;
  if (copy) {
    sentinel = '\uE000FloatingMic-tail-' + Date.now() + '-' +
      Math.random().toString(36).slice(2) + '\uE001';
    clipboard.writeText(sentinel);
    liveClipboardText = sentinel;
  }
  if (!(await sendKeysHelper.selectToEnd(copy))) return false;
  tailPrepared = true;
  if (copy) {
    // Let the target finish putting the selection on the clipboard.
    await delay(40);
    let copied = null;
    try { copied = clipboard.readText(); } catch (_) {}
    // Sentinel still there = empty tail (cursor at document end) or
    // app that will not copy (password field): nothing to restore.
    capturedTail = (copied && copied !== sentinel) ? copied : '';
  }
  return true;
}

// Whole-text paste (no live provisional on screen): preserve + restore.
// The helper still restores target focus first, so a selection made
// before recording is replaced here too.
ipcMain.handle('paste-text', (_e, text) => enqueueTyping(async () => {
  await pendingCapture.catch(() => {});
  // Final-only paste in replace mode: select the document tail first
  // (no copy needed — there is no cancel after a final paste, and
  // if Ctrl+V then fails the tail stays selected with the final
  // text on the clipboard for a manual paste over it).
  const sendPaste = async () => {
    if (!(await prepareReplaceTail(false))) return false;
    const ok = await sendCtrlV();
    if (ok && tailPrepared) tailReplaced = true;
    return ok;
  };
  const res = await pasteTextPreservingClipboard(text, { clipboard, sendPaste });
  if (res.ok) lastTranscript = String(text || '').trim();
  endLiveSession();
  return res;
}));

// One live-typing diff from the renderer: { backspaces, insert }.
ipcMain.handle('live-type', (_e, diff) => enqueueTyping(async () => {
  await pendingCapture.catch(() => {});
  const d = Insertion.clampDiff(mirrorText, diff);
  if (!d.backspaces && !d.insert) return { ok: true, typed: true };
  if (d.insert) {
    if (!liveSnapshot) liveSnapshot = snapshotClipboard(clipboard);
    // First insert in replace mode selects + copies the document tail
    // so this paste replaces it and cancel can restore it.
    if (!(await prepareReplaceTail(true))) return { ok: false, typed: false };
    clipboard.writeText(d.insert);
    liveClipboardText = d.insert;
  }
  const typed = await sendKeysHelper.send(d.backspaces, !!d.insert);
  if (typed) {
    mirrorText = Insertion.applyDiffToMirror(mirrorText, d);
    liveLanded = true;
    if (tailPrepared && d.insert) tailReplaced = true;
  }
  return { ok: typed, typed };
}));

// Cancel (no speech / too short / error): remove the provisional text
// and put back the originally selected text it replaced, when that
// selection was captured. Nothing typed yet = selection still intact
// in the target, so this is a no-op there.
ipcMain.handle('live-cancel', () => enqueueTyping(async () => {
  await pendingCapture.catch(() => {});
  const d = Insertion.cancelDiff(mirrorText, {
    landed: liveLanded,
    selection: targetCapture && targetCapture.selection,
    tailPrepared,
    tailReplaced,
    capturedTail,
  });
  let typed = true;
  if (d.backspaces || d.insert) {
    if (d.insert) {
      if (!liveSnapshot) liveSnapshot = snapshotClipboard(clipboard);
      clipboard.writeText(d.insert);
      liveClipboardText = d.insert;
    }
    typed = await sendKeysHelper.send(d.backspaces, !!d.insert);
    if (typed) mirrorText = Insertion.applyDiffToMirror(mirrorText, d);
  }
  if (typed) await restoreLiveClipboard();
  // On failure the restored-selection text stays on the clipboard for
  // a manual Ctrl+V (renderer then calls live-abandon, which does not
  // overwrite it when its text is empty).
  endLiveSession();
  return { ok: typed, typed };
}));

// Recording over: restore the user's clipboard (unless they copied
// something new after our last insert) and remember the final text.
ipcMain.handle('live-end', (_e, finalText) => enqueueTyping(async () => {
  if (finalText) lastTranscript = String(finalText).trim();
  const restored = await restoreLiveClipboard();
  endLiveSession();
  return { ok: true, clipboardRestored: restored };
}));

// Live typing failed hard: leave the final text on the clipboard for a
// manual Ctrl+V instead of restoring over it.
ipcMain.handle('live-abandon', (_e, finalText) => enqueueTyping(async () => {
  const clean = String(finalText || '').replace(/^[ \t]+|[ \t]+$/g, '');
  if (clean) {
    clipboard.writeText(clean);
    lastTranscript = clean.trim();
  }
  liveSnapshot = null;
  liveClipboardText = null;
  endLiveSession();
  return { ok: true, pasted: false };
}));

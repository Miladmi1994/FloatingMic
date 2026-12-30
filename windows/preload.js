// Preload: exposes a tiny, whitelisted bridge to the renderer.
// Model/wasm files are read from the bundled app folder (resources/app/model)
// only when a recording starts — nothing is read at idle/startup.
'use strict';
const { contextBridge, ipcRenderer } = require('electron');
const fs = require('fs');
const path = require('path');

const ASSETS = {
  'tinyasr-relaxed.wasm': path.join(__dirname, 'model', 'tinyasr-relaxed.wasm'),
  'tinyasr.wasm': path.join(__dirname, 'model', 'tinyasr.wasm'),
  'fa.tzf': path.join(__dirname, 'model', 'fa.tzf'),
  'en.tzf': path.join(__dirname, 'model', 'en.tzf'), // TinyASR en-ru-uk, lang 'en'
  'silero_vad.onnx': path.join(__dirname, 'model', 'silero_vad.onnx'),
};

contextBridge.exposeInMainWorld('floatingMic', {
  // Returns an ArrayBuffer with the asset bytes.
  readAsset: async (name) => {
    const file = ASSETS[name];
    if (!file) throw new Error('unknown asset: ' + name);
    const buf = await fs.promises.readFile(file);
    return buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength);
  },
  getSettings: () => ipcRenderer.invoke('get-settings'),
  updateSettings: (patch) => ipcRenderer.invoke('update-settings', patch),
  onSettingsUpdated: (cb) => ipcRenderer.on('settings-updated', (_e, s) => cb(s)),
  checkUpdate: () => ipcRenderer.invoke('check-update'),
  downloadUpdate: (url) => ipcRenderer.invoke('download-update', url),
  cancelUpdate: () => ipcRenderer.send('cancel-update'),
  installUpdate: () => ipcRenderer.invoke('install-update'),
  onUpdateProgress: (cb) => ipcRenderer.on('update-progress', (_e, p) => cb(p)),
  onToggle: (cb) => ipcRenderer.on('toggle-recording', () => cb()),
  onTheme: (cb) => ipcRenderer.on('theme-changed', (_e, theme) => cb(theme)),
  onEdge: (cb) => ipcRenderer.on('edge-changed', (_e, edge) => cb(edge)),
  onLanguage: (cb) => ipcRenderer.on('language-changed', (_e, langs) => cb(langs)),
  onInsertMode: (cb) => ipcRenderer.on('insert-mode-changed', (_e, mode) => cb(mode)),
  pasteText: (text) => ipcRenderer.invoke('paste-text', text),
  liveType: (diff) => ipcRenderer.invoke('live-type', diff),
  liveCancel: () => ipcRenderer.invoke('live-cancel'),
  setHovered: (v) => ipcRenderer.send('set-hovered', !!v),
  liveEnd: (finalText) => ipcRenderer.invoke('live-end', finalText),
  liveAbandon: (finalText) => ipcRenderer.invoke('live-abandon', finalText),
  setState: (s) => ipcRenderer.send('state-changed', s),
  setMode: (m) => ipcRenderer.send('set-mode', m),
  toggleTheme: () => ipcRenderer.send('toggle-theme'),
  toggleLanguage: () => ipcRenderer.send('toggle-language'),
  toggleInsertMode: () => ipcRenderer.send('toggle-insert-mode'),
  moveBy: (dx, dy) => ipcRenderer.send('move-by', dx, dy),
  dragEnd: () => ipcRenderer.send('drag-end'),
  showMenu: () => ipcRenderer.send('show-menu'),
});

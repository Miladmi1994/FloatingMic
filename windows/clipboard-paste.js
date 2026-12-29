// Paste-at-cursor with clipboard preservation (main process, CommonJS).
//
// How insertion works: the target window + selection are captured
// before recording (hover / hotkey) and focus is restored to that
// window before injection if a bar/tray/menu click took activation
// (sendkeys-helper.js), so putting the transcript on the clipboard and
// sending Ctrl+V inserts at that app's cursor and, exactly like a
// manual paste, replaces the current selection if there is one.
//
// Clipboard preservation: whatever the user had copied (text / HTML / RTF /
// image, the formats Electron's clipboard API can round-trip) is snapshotted
// before the transcript overwrites it and restored after the paste lands.
// File lists and other custom formats cannot be round-tripped through
// Electron's API and are not preserved. If the paste keystroke fails, the
// transcript is deliberately left on the clipboard so the user can paste it
// manually with Ctrl+V.
'use strict';

function snapshotClipboard(clipboard) {
  const snap = { text: '', html: '', rtf: '', image: null };
  try { snap.text = clipboard.readText() || ''; } catch (_) {}
  try { snap.html = clipboard.readHTML() || ''; } catch (_) {}
  try { snap.rtf = clipboard.readRTF() || ''; } catch (_) {}
  try {
    const img = clipboard.readImage();
    if (img && !img.isEmpty()) snap.image = img;
  } catch (_) {}
  snap.empty = !snap.text && !snap.html && !snap.rtf && !snap.image;
  return snap;
}

function restoreClipboard(clipboard, snap) {
  if (!snap || snap.empty) {
    try { clipboard.clear(); } catch (_) {}
    return;
  }
  const data = {};
  if (snap.text) data.text = snap.text;
  if (snap.html) data.html = snap.html;
  if (snap.rtf) data.rtf = snap.rtf;
  if (snap.image) data.image = snap.image;
  clipboard.write(data);
}

// deps: { clipboard, sendPaste: () => Promise<boolean>, delay: (ms)=>Promise,
//         preDelayMs, postDelayMs }
// Resolves { ok, pasted, clipboardRestored }.
async function pasteTextPreservingClipboard(text, deps) {
  // Trim spaces only: a leading/trailing newline is a dictated
  // «خط جدید» / "new line" command, not whitespace to throw away.
  const clean = String(text || '').replace(/^[ \t]+|[ \t]+$/g, '');
  if (!clean) return { ok: false, pasted: false, clipboardRestored: false, error: 'empty' };
  const { clipboard, sendPaste } = deps;
  const delay = deps.delay || ((ms) => new Promise((r) => setTimeout(r, ms)));
  const preDelayMs = deps.preDelayMs == null ? 250 : deps.preDelayMs;
  const postDelayMs = deps.postDelayMs == null ? 400 : deps.postDelayMs;

  const snap = snapshotClipboard(clipboard);
  clipboard.writeText(clean);
  // Let hotkey modifiers (Ctrl+Shift / F9) come up before sending Ctrl+V,
  // otherwise some apps see Ctrl+Shift+V (paste-as-plain-text) instead.
  if (preDelayMs > 0) await delay(preDelayMs);

  let pasted = false;
  try { pasted = !!(await sendPaste()); } catch (_) { pasted = false; }
  if (!pasted) {
    // Leave the transcript on the clipboard for a manual Ctrl+V.
    return { ok: true, pasted: false, clipboardRestored: false };
  }

  // SendWait returns once the keystroke is queued, but rich editors may
  // read the clipboard a beat later; restoring instantly could make them
  // paste the user's old clipboard instead of the transcript.
  if (postDelayMs > 0) await delay(postDelayMs);

  // If the user copied something new in the meantime, it is theirs now —
  // do not overwrite it with the snapshot.
  let current = null;
  try { current = clipboard.readText(); } catch (_) {}
  if (current !== clean) {
    return { ok: true, pasted: true, clipboardRestored: false };
  }
  restoreClipboard(clipboard, snap);
  return { ok: true, pasted: true, clipboardRestored: true };
}

module.exports = { snapshotClipboard, restoreClipboard, pasteTextPreservingClipboard };

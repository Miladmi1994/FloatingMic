// Persistent SendKeys + target-window helper for the main process.
//
// Live typing used to spawn a fresh powershell.exe for every diff
// (Backspace+Ctrl+V): process start + Add-Type dominated the paste
// latency (~100-300 ms) and capped live updates at a few per second no
// matter how fast partials arrived. This keeps ONE hidden PowerShell
// alive for the dictation (plus a short idle tail), feeding it one line
// per request over stdin and awaiting its ack on stdout — a pipe
// round-trip instead of a process spawn. If the helper dies or times
// out, the request resolves false/null and the next one respawns it
// (replaying overlay/target state first); callers keep their existing
// failure handling (clipboard fallback).
//
// Why the helper also owns the target window: `focusable:false` is
// supposed to make the overlay WS_EX_NOACTIVATE, but in practice a
// click on the bar (start), a click to stop, the tray icon or the
// context menu can still take activation away from the app being
// dictated into. Appends then seem to work only after the user clicks
// back into the text (selection gone, cursor wherever they clicked),
// while the first paste never replaces the selection and the final
// Backspace correction is sent to the overlay and lost. So:
//   - the overlay HWND is explicitly given WS_EX_NOACTIVATE |
//     WS_EX_TOOLWINDOW (belt and braces over Electron's focusable);
//   - the foreground window + its selected text (UI Automation,
//     read-only) are captured BEFORE the click (hover) and again at
//     recording start (hotkey path, where foreground is still target);
//   - before every keystroke injection the helper checks the
//     foreground window: target already foreground = send immediately
//     (the fast path is unchanged); overlay/shell foreground = restore
//     the target with AttachThreadInput + SetForegroundWindow, which
//     brings back its focus control AND its selection untouched, then
//     send; a different real app foreground = refuse (ERR), so
//     Backspaces can never delete text in an app the user switched to
//     mid-dictation — the caller falls back to the clipboard instead.
// Every Win32/UIA step is fail-safe: if it throws, injection falls
// back to the legacy behaviour (send to whatever is foreground).
//
// Protocol (stdin, one line per request, one ack line per request):
//   "<backspaces> <paste:0|1>"  inject diff        -> "OK" | "ERR"
//   "N <hwnd>"                  overlay + NOACTIVATE -> "OK"
//   "T <hwnd>"                  set target (0=clear) -> "OK"
//   "C <sel:0|1>"               capture foreground (+selection via UIA)
//                               -> "FG <hwnd> <base64-selection|->"
//                                  (hwnd 0 = foreground was overlay/shell,
//                                   previous target kept)
//   "R <copy:0|1>"              replace mode: Ctrl+Shift+End (select
//                               from cursor/selection to end of
//                               document, matching Android), plus
//                               Ctrl+C when copy=1 so the caller can
//                               read the tail off the clipboard and
//                               restore it on cancel -> "OK" | "ERR"
'use strict';

const PS_SCRIPT = [
  "$ErrorActionPreference='SilentlyContinue'",
  'Add-Type -AssemblyName System.Windows.Forms',
  'Add-Type -AssemblyName UIAutomationClient',
  'Add-Type -AssemblyName UIAutomationTypes',
  "Add-Type -TypeDefinition @'",
  'using System;',
  'using System.Text;',
  'using System.Runtime.InteropServices;',
  'public static class FmWin32 {',
  '  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();',
  '  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);',
  '  [DllImport("user32.dll")] public static extern bool IsWindow(IntPtr h);',
  '  [DllImport("user32.dll")] public static extern bool BringWindowToTop(IntPtr h);',
  '  [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);',
  '  [DllImport("user32.dll")] public static extern bool AttachThreadInput(uint a, uint b, bool attach);',
  '  [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetClassName(IntPtr h, StringBuilder s, int n);',
  '  [DllImport("user32.dll")] public static extern int GetWindowLong(IntPtr h, int i);',
  '  [DllImport("user32.dll")] public static extern int SetWindowLong(IntPtr h, int i, int v);',
  '  [DllImport("kernel32.dll")] public static extern uint GetCurrentThreadId();',
  '}',
  "'@",
  '$script:overlay=[IntPtr]::Zero',
  '$script:target=[IntPtr]::Zero',
  'function Get-Class($h){',
  '  if($h -eq [IntPtr]::Zero){ return "" }',
  '  $sb=New-Object System.Text.StringBuilder 256',
  '  [void][FmWin32]::GetClassName($h,$sb,256)',
  '  return $sb.ToString()',
  '}',
  // Shell / transient windows that may hold foreground after a tray,
  // menu or overlay click but are never the dictation target.
  'function Is-Shell($h){',
  '  $c=Get-Class $h',
  "  return @('Shell_TrayWnd','Shell_SecondaryTrayWnd','Progman','WorkerW',",
  "    'NotifyIconOverflowWindow','Windows.UI.Core.CoreWindow','#32768',",
  "    'TaskListThumbnailWnd') -contains $c",
  '}',
  'function Restore-Target {',
  '  if($script:target -eq [IntPtr]::Zero){ return $false }',
  '  if(-not [FmWin32]::IsWindow($script:target)){',
  '    $script:target=[IntPtr]::Zero; return $false }',
  '  $fg=[FmWin32]::GetForegroundWindow()',
  '  if($fg -eq $script:target){ return $true }',
  '  $p1=0; $tFg=[FmWin32]::GetWindowThreadProcessId($fg,[ref]$p1)',
  '  $p2=0; $tTg=[FmWin32]::GetWindowThreadProcessId($script:target,[ref]$p2)',
  '  $me=[FmWin32]::GetCurrentThreadId()',
  '  if($tFg -ne 0){ [void][FmWin32]::AttachThreadInput($me,$tFg,$true) }',
  '  if($tTg -ne 0){ [void][FmWin32]::AttachThreadInput($me,$tTg,$true) }',
  '  [void][FmWin32]::BringWindowToTop($script:target)',
  '  [void][FmWin32]::SetForegroundWindow($script:target)',
  '  Start-Sleep -Milliseconds 40',
  '  if($tFg -ne 0){ [void][FmWin32]::AttachThreadInput($me,$tFg,$false) }',
  '  if($tTg -ne 0){ [void][FmWin32]::AttachThreadInput($me,$tTg,$false) }',
  '  return ([FmWin32]::GetForegroundWindow() -eq $script:target)',
  '}',
  // $true when keystrokes may be sent now (see header). Any Win32
  // failure falls back to legacy send-to-foreground.
  'function Ensure-Target {',
  '  try {',
  '    $fg=[FmWin32]::GetForegroundWindow()',
  '    if($script:target -ne [IntPtr]::Zero -and $fg -eq $script:target){',
  '      return $true }',
  '    if($script:target -eq [IntPtr]::Zero){',
  '      if($fg -ne [IntPtr]::Zero -and $fg -ne $script:overlay -and',
  '         -not (Is-Shell $fg)){',
  '        $script:target=$fg; return $true }',
  '      return $false }',
  '    if($fg -eq [IntPtr]::Zero -or $fg -eq $script:overlay -or',
  '       (Is-Shell $fg) -or -not [FmWin32]::IsWindow($fg)){',
  '      return (Restore-Target) }',
  '    return $false',
  '  } catch { return $true }',
  '}',
  // Read-only UIA selection capture for cancel-restore. $null when the
  // app exposes no TextPattern / no selection / selection too large.
  'function Capture-Selection {',
  '  try {',
  '    $el=[System.Windows.Automation.AutomationElement]::FocusedElement',
  '    if($null -eq $el){ return $null }',
  '    $pat=$null',
  '    if(-not $el.TryGetCurrentPattern(',
  '        [System.Windows.Automation.TextPattern]::Pattern,[ref]$pat)){',
  '      return $null }',
  '    $ranges=$pat.GetSelection()',
  '    if($null -eq $ranges -or $ranges.Length -eq 0){ return $null }',
  '    $txt=$ranges[0].GetText(20001)',
  '    if([string]::IsNullOrEmpty($txt) -or $txt.Length -gt 20000){',
  '      return $null }',
  '    return $txt',
  '  } catch { return $null }',
  '}',
  'while(($line=[Console]::In.ReadLine()) -ne $null){',
  "  $p=$line.Split(' ')",
  "  if($p[0] -eq 'N'){",
  '    try {',
  '      $script:overlay=[IntPtr][long]$p[1]',
  '      $ex=[FmWin32]::GetWindowLong($script:overlay,-20)',
  // WS_EX_NOACTIVATE (0x08000000) | WS_EX_TOOLWINDOW (0x80)
  '      [void][FmWin32]::SetWindowLong($script:overlay,-20,($ex -bor 0x08000080))',
  '    } catch {}',
  "    [Console]::Out.WriteLine('OK')",
  "  } elseif($p[0] -eq 'T'){",
  '    try { $script:target=[IntPtr][long]$p[1] } catch {}',
  "    [Console]::Out.WriteLine('OK')",
  "  } elseif($p[0] -eq 'C'){",
  '    $fg=[IntPtr]::Zero',
  '    try { $fg=[FmWin32]::GetForegroundWindow() } catch {}',
  '    $adopt=$false',
  '    try {',
  '      $adopt=($fg -ne [IntPtr]::Zero -and $fg -ne $script:overlay -and',
  '              -not (Is-Shell $fg))',
  '    } catch {}',
  '    if($adopt){',
  '      $script:target=$fg',
  '      $sel=$null',
  "      if($p[1] -eq '1'){ $sel=Capture-Selection }",
  '      if($null -eq $sel){',
  "        [Console]::Out.WriteLine('FG ' + $fg.ToInt64() + ' -')",
  '      } else {',
  '        $b64=[Convert]::ToBase64String(',
  '          [System.Text.Encoding]::UTF8.GetBytes($sel))',
  "        [Console]::Out.WriteLine('FG ' + $fg.ToInt64() + ' ' + $b64)",
  '      }',
  '    } else {',
  "      [Console]::Out.WriteLine('FG 0 -')",
  '    }',
  "  } elseif($p[0] -eq 'R'){",
  // Replace-from-cursor-to-end-of-document: select the document
  // tail (an existing selection is extended to the document end,
  // matching Android). Nothing is deleted yet — the first paste replaces the selection, and with
  // copy=1 the tail is on the clipboard first for cancel-restore.
  // Sent lazily, just before the first insert, never at recording
  // start, so a no-speech cancel leaves the document untouched.
  '    if(-not (Ensure-Target)){',
  "      [Console]::Out.WriteLine('ERR')",
  '    } else {',
  "      $keys='^+{END}'",
  "      if($p[1] -eq '1'){ $keys += '^c' }",
  '      try {',
  '        [System.Windows.Forms.SendKeys]::SendWait($keys)',
  "        [Console]::Out.WriteLine('OK')",
  "      } catch { [Console]::Out.WriteLine('ERR') }",
  '    }',
  '  } else {',
  '    if(-not (Ensure-Target)){',
  "      [Console]::Out.WriteLine('ERR')",
  '    } else {',
  "      $keys=''",
  '      $bs=[int]$p[0]',
  // Repeated {BACKSPACE}, not {BS n}: same key events, no reliance on
  // the alias+repeat-count parsing of SendKeys.
  "      if($bs -gt 0){ $keys += ('{BACKSPACE}' * $bs) }",
  "      if($p[1] -eq '1'){ $keys += '^v' }",
  '      try {',
  '        if($keys){ [System.Windows.Forms.SendKeys]::SendWait($keys) }',
  "        [Console]::Out.WriteLine('OK')",
  "      } catch { [Console]::Out.WriteLine('ERR') }",
  '    }',
  '  }',
  '  [Console]::Out.Flush()',
  '}',
].join('\n');

function createSendKeysHelper(opts) {
  opts = opts || {};
  const spawnFn = opts.spawn || require('child_process').spawn;
  const idleMs = opts.idleMs != null ? opts.idleMs : 60000;
  const timeoutMs = opts.timeoutMs != null ? opts.timeoutMs : 5000;
  const captureTimeoutMs =
    opts.captureTimeoutMs != null ? opts.captureTimeoutMs : 1500;
  const setT = opts.setTimeout || setTimeout;
  const clearT = opts.clearTimeout || clearTimeout;
  let child = null;
  let childReady = false; // overlay/target state replayed to this child
  let buffer = '';
  let queue = Promise.resolve();
  let idleTimer = null;
  let pendingAck = null; // {resolve} for the in-flight request line
  let overlayHwnd = null; // decimal string, replayed on respawn
  let targetHwnd = null;

  function kill() {
    if (idleTimer !== null) { clearT(idleTimer); idleTimer = null; }
    if (child) {
      const c = child;
      child = null;
      childReady = false;
      try { c.stdin.end(); } catch (_) {}
      try { c.kill(); } catch (_) {}
    }
    if (pendingAck) { const p = pendingAck; pendingAck = null; p(null); }
  }

  function ensure() {
    if (child) return child;
    buffer = '';
    const c = spawnFn(
      'powershell.exe',
      ['-NoProfile', '-NonInteractive', '-WindowStyle', 'Hidden',
       '-Command', PS_SCRIPT],
      { windowsHide: true, stdio: ['pipe', 'pipe', 'ignore'] });
    child = c;
    childReady = false;
    c.stdout.setEncoding('utf8');
    c.stdout.on('data', (chunk) => {
      buffer += chunk;
      let idx;
      while ((idx = buffer.indexOf('\n')) >= 0) {
        const line = buffer.slice(0, idx).trim();
        buffer = buffer.slice(idx + 1);
        if (line && pendingAck) {
          const p = pendingAck; pendingAck = null; p(line);
        }
      }
    });
    const onGone = () => { if (child === c) kill(); };
    c.on('error', onGone);
    c.on('exit', onGone);
    if (c.stdin) c.stdin.on('error', onGone);
    return c;
  }

  function armIdle() {
    if (idleTimer !== null) clearT(idleTimer);
    if (idleMs > 0) idleTimer = setT(kill, idleMs);
  }

  // One protocol line -> ack line (null on timeout/death). Caller must
  // already hold the queue slot: requests are strictly serialised so
  // acks always match, including state-replay lines after a respawn.
  function requestLine(line, ms) {
    return new Promise((resolve) => {
      let c;
      try { c = ensure(); } catch (_) { resolve(null); return; }
      const timer = setT(() => { kill(); resolve(null); }, ms);
      pendingAck = (ack) => { clearT(timer); resolve(ack); };
      try {
        c.stdin.write(line + '\n');
      } catch (_) {
        pendingAck = null;
        clearT(timer);
        kill();
        resolve(null);
      }
    });
  }

  // Serialised request: replay overlay/target into a fresh child
  // first, then send `line` (null = replay only, used by warm()).
  function request(line, ms) {
    const run = queue.then(async () => {
      try { ensure(); } catch (_) { return null; }
      if (!childReady) {
        if (overlayHwnd) {
          if (await requestLine('N ' + overlayHwnd, timeoutMs) === null) {
            return null;
          }
        }
        if (targetHwnd) {
          if (await requestLine('T ' + targetHwnd, timeoutMs) === null) {
            return null;
          }
        }
        childReady = true;
      }
      armIdle();
      if (line === null) return 'OK';
      return requestLine(line, ms != null ? ms : timeoutMs);
    });
    queue = run.catch(() => null);
    return run;
  }

  // send(backspaces, paste) -> Promise<boolean typed>
  async function send(backspaces, paste) {
    const bs = Math.max(0, Math.min(5000, Math.floor(backspaces) || 0));
    if (!bs && !paste) return true;
    return (await request(bs + ' ' + (paste ? '1' : '0'))) === 'OK';
  }

  function setTarget(hwnd) {
    targetHwnd = hwnd ? String(hwnd) : null;
    if (!child) return Promise.resolve(true);
    return request('T ' + (targetHwnd || '0')).then((ack) => ack === 'OK');
  }

  return {
    send,
    // Spawn ahead of first use (hover / recording start) so PowerShell
    // startup overlaps the first words instead of delaying the first
    // paste; also applies NOACTIVATE to the overlay before any click.
    warm: () => {
      try { ensure(); } catch (_) { return; }
      armIdle();
      request(null).catch(() => {});
    },
    // Remember the overlay HWND; applied now if the helper is running,
    // otherwise replayed when it next spawns.
    setOverlay: (hwnd) => {
      if (!hwnd) return Promise.resolve(false);
      if (String(hwnd) === overlayHwnd && child && childReady) {
        return Promise.resolve(true); // already applied to this child
      }
      overlayHwnd = String(hwnd);
      if (!child) return Promise.resolve(true);
      childReady = false; // force replay (N then T) on next request
      return request(null).then((ack) => ack === 'OK');
    },
    setTarget,
    clearTarget: () => setTarget(null),
    // Replace mode: Ctrl+Shift+End in the target (select cursor-to-
    // document-end); copy=true also Ctrl+C's that tail onto the
    // clipboard so main can stash it for cancel-restore before the
    // first paste
    // replaces it. Resolves false when the target is not foreground
    // (same refusal as send: never select in the wrong app).
    selectToEnd: async (copy) =>
      (await request('R ' + (copy ? '1' : '0'))) === 'OK',
    // Capture foreground window (+ selected text unless disabled).
    // Resolves { hwnd, selection } with hwnd '0' when foreground was
    // the overlay/shell (previous target kept), or null on failure.
    capture: async (withSelection) => {
      const ack = await request(
        'C ' + (withSelection === false ? '0' : '1'), captureTimeoutMs);
      if (!ack) return null;
      const parts = ack.split(' ');
      if (parts[0] !== 'FG' || !parts[1]) return null;
      let selection = null;
      if (parts[2] && parts[2] !== '-') {
        try {
          selection = Buffer.from(parts[2], 'base64').toString('utf8');
        } catch (_) { selection = null; }
      }
      if (parts[1] !== '0') targetHwnd = parts[1];
      return { hwnd: parts[1], selection };
    },
    dispose: kill,
    get running() { return !!child; },
    get target() { return targetHwnd; },
    script: PS_SCRIPT,
  };
}

module.exports = { createSendKeysHelper, PS_SCRIPT };

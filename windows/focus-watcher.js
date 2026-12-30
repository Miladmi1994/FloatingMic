// Lightweight Windows focus watcher: polls the currently focused UI Automation
// element every ~350 ms when "onlyInTextField" is enabled, and notifies main.js
// whenever focus enters or leaves an editable text control outside FloatingMic.
'use strict';
const { spawn } = require('child_process');

const PS_SCRIPT = `
Add-Type -AssemblyName UIAutomationClient
Add-Type -AssemblyName UIAutomationTypes
$ownPid = [int]$args[0]
$last = -1
while ($true) {
  $isText = 0
  try {
    $el = [System.Windows.Automation.AutomationElement]::FocusedElement
    if ($el -ne $null) {
      $c = $el.Current
      if ($c.ProcessId -ne $ownPid -and -not $c.IsPassword -and $c.IsEnabled) {
        $ct = $c.ControlType
        if ($ct -eq [System.Windows.Automation.ControlType]::Edit -or
            $ct -eq [System.Windows.Automation.ControlType]::Document) {
          $isText = 1
        } else {
          $vp = $null
          if ($el.TryGetCurrentPattern([System.Windows.Automation.ValuePattern]::Pattern, [ref]$vp)) {
            if (-not $vp.Current.IsReadOnly) { $isText = 1 }
          }
        }
      }
    }
  } catch {}
  if ($isText -ne $last) {
    $last = $isText
    [Console]::Out.WriteLine($isText)
    [Console]::Out.Flush()
  }
  Start-Sleep -Milliseconds 350
}
`;

function createFocusWatcher({ onChange }) {
  let proc = null;
  let running = false;

  function start() {
    if (running || process.platform !== 'win32') return;
    running = true;
    proc = spawn('powershell.exe', [
      '-NoProfile', '-NonInteractive', '-WindowStyle', 'Hidden',
      '-Command', PS_SCRIPT, String(process.pid),
    ], { windowsHide: true, stdio: ['ignore', 'pipe', 'ignore'] });

    let buf = '';
    proc.stdout.setEncoding('utf8');
    proc.stdout.on('data', (chunk) => {
      buf += chunk;
      let idx;
      while ((idx = buf.indexOf('\n')) !== -1) {
        const line = buf.slice(0, idx).trim();
        buf = buf.slice(idx + 1);
        if (line === '0' || line === '1') {
          try { onChange(line === '1'); } catch (_) {}
        }
      }
    });
    proc.on('exit', () => { proc = null; running = false; });
    proc.on('error', () => { proc = null; running = false; });
  }

  function stop() {
    running = false;
    if (proc) {
      try { proc.kill(); } catch (_) {}
      proc = null;
    }
  }

  return { start, stop, get running() { return running; } };
}

module.exports = { createFocusWatcher };

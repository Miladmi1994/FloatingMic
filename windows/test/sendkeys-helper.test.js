'use strict';
const { test } = require('node:test');
const assert = require('node:assert');
const { EventEmitter } = require('node:events');
const { createSendKeysHelper } = require('../sendkeys-helper.js');

// Fake powershell.exe: records stdin lines, acks each with OK.
function fakeSpawnFactory() {
  const spawned = [];
  const spawn = (cmd, args) => {
    const child = new EventEmitter();
    child.cmd = cmd;
    child.args = args;
    child.lines = [];
    child.killed = false;
    child.stdout = new EventEmitter();
    child.stdout.setEncoding = () => {};
    child.stdin = new EventEmitter();
    child.stdin.write = (line) => {
      child.lines.push(line);
      setImmediate(() => child.stdout.emit('data', 'OK\n'));
      return true;
    };
    child.stdin.end = () => {};
    child.kill = () => { child.killed = true; child.emit('exit', 0); };
    spawned.push(child);
    return child;
  };
  return { spawn, spawned };
}

test('helper: one process reused across diffs, protocol lines exact', async () => {
  const { spawn, spawned } = fakeSpawnFactory();
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  assert.equal(await h.send(0, true), true);
  assert.equal(await h.send(3, true), true);
  assert.equal(await h.send(12, false), true);
  assert.equal(spawned.length, 1);
  assert.equal(spawned[0].cmd, 'powershell.exe');
  assert.deepEqual(spawned[0].lines, ['0 1\n', '3 1\n', '12 0\n']);
  h.dispose();
  assert.equal(spawned[0].killed, true);
});

test('helper: no-op diff spawns nothing', async () => {
  const { spawn, spawned } = fakeSpawnFactory();
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  assert.equal(await h.send(0, false), true);
  assert.equal(spawned.length, 0);
});

test('helper: warm() pre-spawns, first send reuses it', async () => {
  const { spawn, spawned } = fakeSpawnFactory();
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  h.warm();
  assert.equal(spawned.length, 1);
  assert.equal(await h.send(1, true), true);
  assert.equal(spawned.length, 1);
  h.dispose();
});

test('helper: dead process resolves false, next send respawns', async () => {
  const { spawn, spawned } = fakeSpawnFactory();
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  assert.equal(await h.send(0, true), true);
  spawned[0].emit('exit', 1); // helper died between dictations
  assert.equal(await h.send(0, true), true);
  assert.equal(spawned.length, 2);
  h.dispose();
});

test('helper: unacked request times out false and kills the process', async () => {
  const spawn = () => {
    const child = new EventEmitter();
    child.stdout = new EventEmitter();
    child.stdout.setEncoding = () => {};
    child.stdin = new EventEmitter();
    child.stdin.write = () => true; // never acks
    child.stdin.end = () => {};
    child.killed = false;
    child.kill = () => { child.killed = true; };
    return child;
  };
  const h = createSendKeysHelper({ spawn, idleMs: 0, timeoutMs: 30 });
  assert.equal(await h.send(2, true), false);
  assert.equal(h.running, false);
});

// --- target-window protocol (focus restore / selection capture) ---

// Fake powershell.exe speaking protocol v2: records lines, acks per
// command. opts: { fg: 'FG ...' ack for C, errOnSend: bool }
function fakeSpawnV2(opts) {
  opts = opts || {};
  const spawned = [];
  const spawn = (cmd, args) => {
    const child = new EventEmitter();
    child.args = args;
    child.lines = [];
    child.killed = false;
    child.stdout = new EventEmitter();
    child.stdout.setEncoding = () => {};
    child.stdin = new EventEmitter();
    child.stdin.write = (line) => {
      child.lines.push(line);
      const cmd0 = line.trim().split(' ')[0];
      let ack = 'OK';
      if (cmd0 === 'C') ack = opts.fg || 'FG 0 -';
      else if (opts.errOnSend && /^\d+$/.test(cmd0)) ack = 'ERR';
      setImmediate(() => child.stdout.emit('data', ack + '\n'));
      return true;
    };
    child.stdin.end = () => {};
    child.kill = () => { child.killed = true; child.emit('exit', 0); };
    spawned.push(child);
    return child;
  };
  return { spawn, spawned };
}

test('helper: capture parses hwnd + base64 selection, sets target', async () => {
  const sel = Buffer.from('متن انتخاب‌شده', 'utf8').toString('base64');
  const { spawn, spawned } = fakeSpawnV2({ fg: 'FG 4242 ' + sel });
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  const res = await h.capture(true);
  assert.deepEqual(res, { hwnd: '4242', selection: 'متن انتخاب‌شده' });
  assert.equal(h.target, '4242');
  assert.deepEqual(spawned[0].lines, ['C 1\n']);
  h.dispose();
});

test('helper: capture with overlay/shell foreground keeps old target', async () => {
  const { spawn } = fakeSpawnV2({ fg: 'FG 0 -' });
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  await h.setTarget('777');
  const res = await h.capture(false);
  assert.deepEqual(res, { hwnd: '0', selection: null });
  assert.equal(h.target, '777');
  h.dispose();
});

test('helper: overlay/target state replayed before first send after respawn', async () => {
  const { spawn, spawned } = fakeSpawnV2({});
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  await h.setOverlay('111');
  await h.setTarget('222');
  assert.equal(await h.send(0, true), true);
  // First child: state replay (N, T) precedes the keystroke line.
  assert.deepEqual(spawned[0].lines, ['N 111\n', 'T 222\n', '0 1\n']);
  spawned[0].emit('exit', 1); // helper died (idle kill / crash)
  assert.equal(await h.send(2, true), true);
  assert.equal(spawned.length, 2);
  assert.deepEqual(spawned[1].lines, ['N 111\n', 'T 222\n', '2 1\n']);
  h.dispose();
});

test('helper: ERR (user switched app) resolves false, helper stays alive', async () => {
  const { spawn, spawned } = fakeSpawnV2({ errOnSend: true });
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  assert.equal(await h.send(3, true), false);
  assert.equal(h.running, true);
  assert.equal(spawned.length, 1);
  h.dispose();
});

test('helper: clearTarget sends T 0 and forgets target', async () => {
  const { spawn, spawned } = fakeSpawnV2({});
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  await h.setTarget('222'); // stored; replayed when helper spawns
  assert.equal(await h.send(0, true), true);
  await h.clearTarget();
  assert.equal(h.target, null);
  assert.deepEqual(spawned[0].lines, ['T 222\n', '0 1\n', 'T 0\n']);
  h.dispose();
});

test('helper: script restores focus, sets NOACTIVATE, repeats BACKSPACE', () => {
  const { PS_SCRIPT } = require('../sendkeys-helper.js');
  // Focus restore without touching the selection.
  assert.match(PS_SCRIPT, /GetForegroundWindow/);
  assert.match(PS_SCRIPT, /SetForegroundWindow/);
  assert.match(PS_SCRIPT, /AttachThreadInput/);
  // Overlay can never activate on click.
  assert.match(PS_SCRIPT, /0x08000080/); // WS_EX_NOACTIVATE|TOOLWINDOW
  // Correction keystrokes: repeated {BACKSPACE}, never {BS n}.
  assert.match(PS_SCRIPT, /\{BACKSPACE\}/);
  assert.doesNotMatch(PS_SCRIPT, /\{BS /);
  // Selection capture is read-only UIA, capped.
  assert.match(PS_SCRIPT, /TextPattern/);
  assert.match(PS_SCRIPT, /GetSelection/);
  // Refusal path exists (different app foreground -> ERR, no keys).
  assert.match(PS_SCRIPT, /Ensure-Target/);
});


test('helper: selectToEnd sends R lines, ERR resolves false', async () => {
  const { spawn, spawned } = fakeSpawnV2({});
  const h = createSendKeysHelper({ spawn, idleMs: 0 });
  assert.equal(await h.selectToEnd(true), true);  // Ctrl+Shift+End + Ctrl+C
  assert.equal(await h.selectToEnd(false), true); // Ctrl+Shift+End only
  assert.deepEqual(spawned[0].lines, ['R 1\n', 'R 0\n']);
  h.dispose();

  const err = fakeSpawnV2({ errOnSend: false });
  // ERR ack for R: user switched to a different app.
  const spawnErr = (cmd, args) => {
    const child = err.spawn(cmd, args);
    const write = child.stdin.write;
    child.stdin.write = (line) => {
      child.lines.push(line);
      setImmediate(() => child.stdout.emit('data', 'ERR\n'));
      return true;
    };
    return child;
  };
  const h2 = createSendKeysHelper({ spawn: spawnErr, idleMs: 0 });
  assert.equal(await h2.selectToEnd(true), false);
  assert.equal(h2.running, true); // refusal, not a dead helper
  h2.dispose();
});

test('helper: script selects to document end with Ctrl+Shift+End, copies tail', () => {
  const { PS_SCRIPT } = require('../sendkeys-helper.js');
  assert.match(PS_SCRIPT, /\^\+\{END\}/); // Ctrl+Shift+End (matching Android)
  assert.doesNotMatch(PS_SCRIPT, /'\+\{END\}'/); // not bare Shift+End (line end)
  assert.match(PS_SCRIPT, /\^c/);        // Ctrl+C the tail
  assert.match(PS_SCRIPT, /'R'/);         // replace-mode protocol branch
});

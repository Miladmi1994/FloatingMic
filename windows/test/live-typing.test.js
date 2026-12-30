'use strict';
const { test } = require('node:test');
const assert = require('node:assert');
const { createStableTracker, createCoalescer } = require('../live-typing.js');

const w = (...texts) => texts.map((text) => ({ text }));
const texts = (words) => words.map((x) => x.text);

test('stable: holds the forming tail word, releases on next partial', () => {
  const tr = createStableTracker({});
  assert.deepEqual(texts(tr.observe([], w('سلام'), 0)), []);
  assert.deepEqual(texts(tr.observe([], w('سلام', 'دنیا'), 100)), ['سلام']);
  assert.deepEqual(
    texts(tr.observe([], w('سلام', 'دنیا', 'چطوری'), 200)),
    ['سلام', 'دنیا']);
});

test('stable: a corrected tail word never reached the screen', () => {
  const tr = createStableTracker({});
  tr.observe([], w('سلام', 'دونیا'), 0);
  // Correction of the held word: screen only ever had سلام, and the
  // corrected word must itself survive a partial before it is typed.
  assert.deepEqual(
    texts(tr.observe([], w('سلام', 'دنیا', 'خوبی'), 100)),
    ['سلام']);
  assert.deepEqual(
    texts(tr.observe([], w('سلام', 'دنیا', 'خوبی', 'هستی'), 200)),
    ['سلام', 'دنیا', 'خوبی']);
});

test('stable: monotonic — brief disagreement does not un-type', () => {
  const tr = createStableTracker({});
  tr.observe([], w('a', 'b'), 0);
  assert.deepEqual(texts(tr.observe([], w('a', 'b', 'c'), 10)), ['a', 'b']);
  assert.deepEqual(texts(tr.observe([], w('a', 'x', 'c', 'd'), 20)), ['a', 'x']);
});

test('stable: flush (endpoint/final) releases everything', () => {
  const tr = createStableTracker({});
  tr.observe(w('done'), w('tail'), 0);
  assert.deepEqual(
    texts(tr.observe(w('done'), w('tail'), 10, true)), ['done', 'tail']);
});

test('stable: unchanged held tail releases after holdMs', () => {
  const tr = createStableTracker({ holdMs: 320 });
  assert.deepEqual(texts(tr.observe([], w('سلام'), 1000)), []);
  assert.deepEqual(texts(tr.observe([], w('سلام'), 1200)), []);
  assert.deepEqual(texts(tr.observe([], w('سلام'), 1400)), ['سلام']);
});

test('stable: partialReset restarts stability after a commit', () => {
  const tr = createStableTracker({});
  tr.observe([], w('a', 'b', 'c'), 0);
  tr.observe([], w('a', 'b', 'c', 'd'), 10);
  tr.partialReset();
  assert.deepEqual(texts(tr.observe(w('a', 'b'), w('e'), 20)), ['a', 'b']);
});

// Fake clock/timers for the coalescer.
function fakeClock() {
  let now = 0;
  let timers = [];
  return {
    now: () => now,
    setTimeout: (fn, ms) => { const t = { at: now + ms, fn }; timers.push(t); return t; },
    clearTimeout: (t) => { timers = timers.filter((x) => x !== t); },
    advance: async (ms) => {
      now += ms;
      const due = timers.filter((t) => t.at <= now);
      timers = timers.filter((t) => t.at > now);
      due.forEach((t) => t.fn());
      await Promise.resolve(); await Promise.resolve();
    },
  };
}
const tick = async () => { await Promise.resolve(); await Promise.resolve(); };

test('coalescer: first send immediate, burst collapses to latest', async () => {
  const clock = fakeClock();
  const sent = [];
  const c = createCoalescer({
    minIntervalMs: 90, now: clock.now,
    setTimeout: clock.setTimeout, clearTimeout: clock.clearTimeout,
    send: async (t) => { sent.push(t); return true; },
  });
  c.push('a'); await tick();
  c.push('ab'); c.push('abc'); c.push('abcd'); await tick();
  assert.deepEqual(sent, ['a']); // cooling down, latest wins
  await clock.advance(90); await tick();
  assert.deepEqual(sent, ['a', 'abcd']);
});

test('coalescer: partials during an in-flight paste collapse to one send', async () => {
  const clock = fakeClock();
  const sent = [];
  let release;
  const c = createCoalescer({
    minIntervalMs: 0, now: clock.now,
    setTimeout: clock.setTimeout, clearTimeout: clock.clearTimeout,
    send: (t) => { sent.push(t); return new Promise((r) => { release = () => r(true); }); },
  });
  c.push('a'); await tick();
  c.push('ab'); c.push('abc'); await tick();
  release(); await tick(); await tick();
  assert.deepEqual(sent, ['a', 'abc']);
  release(); await tick();
  assert.equal(await c.flush('abc'), true);
});

test('coalescer: flush skips the interval wait', async () => {
  const clock = fakeClock();
  const sent = [];
  const c = createCoalescer({
    minIntervalMs: 90, now: clock.now,
    setTimeout: clock.setTimeout, clearTimeout: clock.clearTimeout,
    send: async (t) => { sent.push(t); return true; },
  });
  c.push('a'); await tick();
  c.push('ab'); await tick();
  const done = c.flush('ab final');
  await tick(); await tick();
  assert.equal(await done, true);
  assert.deepEqual(sent, ['a', 'ab final']);
});

test('coalescer: failed send marks broken, flush reports false', async () => {
  const c = createCoalescer({
    minIntervalMs: 0, send: async () => false,
  });
  c.push('a'); await tick(); await tick();
  assert.equal(c.broken, true);
  assert.equal(await c.flush('a'), false);
});

test('temporary loss of editor focus can recover on final flush',async()=>{
  let focused=false;
  const c=createCoalescer({minIntervalMs:0,send:async()=>focused || 'retry'});
  assert.equal(await c.flush('abc'),false);
  assert.equal(c.broken,false);
  focused=true;
  assert.equal(await c.flush('abc'),true);
});

test('flush waits for an in-flight change even if final equals the earlier text',async()=>{
  let release;
  const sent=[];
  const c=createCoalescer({minIntervalMs:0,send:async t=>{
    if(t==='ab') await new Promise(r=>{release=r;});
    sent.push(t);return true;
  }});
  await c.flush('a');c.push('ab');
  const done=c.flush('a'); release();
  assert.equal(await done,true);
  assert.deepEqual(sent,['a','ab','a']);
});

test('coalescer: reset clears broken/sent for the next recording', async () => {
  let ok = false;
  const sent = [];
  const c = createCoalescer({
    minIntervalMs: 0, send: async (t) => { sent.push(t); return ok; },
  });
  c.push('a'); await tick(); await tick();
  assert.equal(c.broken, true);
  c.reset(); ok = true;
  c.push('b'); await tick(); await tick();
  assert.deepEqual(sent, ['a', 'b']);
  assert.equal(c.sentText, 'b');
});

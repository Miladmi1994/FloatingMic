'use strict';
const { test } = require('node:test');
const assert = require('node:assert');
const {
  createRingBuffer, createResampler, createVad, rmsOf,
} = require('../audio-pipeline.js');

const f32 = (...xs) => new Float32Array(xs);

test('ring: push/read across wrap boundary', () => {
  const r = createRingBuffer(8);
  r.push(f32(1, 2, 3, 4, 5, 6));
  assert.deepEqual([...r.read(4)], [1, 2, 3, 4]);
  r.push(f32(7, 8, 9, 10));
  assert.equal(r.available(), 6);
  assert.deepEqual([...r.read(6)], [5, 6, 7, 8, 9, 10]);
  assert.equal(r.read(1), null);
});

test('ring: overflow overwrites oldest and reports drops', () => {
  const r = createRingBuffer(4);
  assert.equal(r.push(f32(1, 2, 3)), 0);
  assert.equal(r.push(f32(4, 5, 6)), 2);
  assert.deepEqual([...r.read(4)], [3, 4, 5, 6]);
  assert.equal(r.push(f32(7, 8, 9, 10, 11)), 1); // bigger than capacity
  assert.deepEqual([...r.read(4)], [8, 9, 10, 11]);
});

test('ring: read into a pooled buffer returns a view of exact length', () => {
  const r = createRingBuffer(16);
  r.push(f32(1, 2, 3));
  const pool = new Float32Array(4);
  const frame = r.read(4, pool);
  assert.equal(frame.length, 3);
  assert.deepEqual([...frame], [1, 2, 3]);
});

test('resampler: identity at 16 kHz passes through untouched', () => {
  const rs = createResampler(16000, 16000);
  const data = f32(0.1, -0.2, 0.3);
  assert.equal(rs.process(data), data);
});

test('resampler: 48k -> 16k yields ~1/3 samples, continuous across blocks', () => {
  const rs = createResampler(48000, 16000);
  let total = 0;
  const outs = [];
  for (let b = 0; b < 10; b++) {
    // 32 ms blocks of a ramp; continuity = monotonic output, no repeats.
    const block = new Float32Array(1536);
    for (let i = 0; i < block.length; i++) block[i] = (b * 1536 + i) / 15360;
    const out = rs.process(block);
    outs.push(out);
    total += out.length;
  }
  assert.ok(Math.abs(total - 5120) <= 2, 'total ' + total);
  const all = outs.flatMap((o) => [...o]);
  for (let i = 1; i < all.length; i++) {
    assert.ok(all[i] > all[i - 1], 'monotonic at ' + i);
  }
});

test('resampler: 44.1k -> 16k length over 1 s in 32 ms blocks', () => {
  const rs = createResampler(44100, 16000);
  let total = 0;
  for (let b = 0; b < 31; b++) total += rs.process(new Float32Array(1411)).length;
  assert.ok(Math.abs(total - 16000 * 31 * 1411 / 44100) < 4, 'total ' + total);
});

test('vad: speech-start then endpoint after 650 ms silence', () => {
  const vad = createVad({});
  const dt = 32;
  let events = [];
  for (let i = 0; i < 20; i++) events.push(...vad.push(0.2, dt)); // speech
  assert.deepEqual(events, ['speech-start']);
  events = [];
  for (let i = 0; i < 20; i++) events.push(...vad.push(0.001, dt)); // 640 ms
  assert.deepEqual(events, []);
  events = vad.push(0.001, dt); // crosses 650 ms
  assert.deepEqual(events, ['endpoint']);
});

test('vad: quiet room never triggers; short blip is not speech', () => {
  const vad = createVad({});
  for (let i = 0; i < 100; i++) assert.deepEqual(vad.push(0.002, 32), []);
  assert.deepEqual(vad.push(0.3, 32), []); // 32 ms < minSpeech 64 ms
  assert.deepEqual(vad.push(0.001, 32), []);
  assert.equal(vad.inSpeech, false);
});

test('vad: long-silence fires once, then a new utterance can start', () => {
  const vad = createVad({});
  for (let i = 0; i < 10; i++) vad.push(0.2, 32);
  let events = [];
  for (let i = 0; i < 100; i++) events.push(...vad.push(0.001, 32));
  assert.deepEqual(events, ['endpoint', 'long-silence']);
  events = [];
  for (let i = 0; i < 10; i++) events.push(...vad.push(0.2, 32));
  assert.deepEqual(events, ['speech-start']);
});

test('vad: adaptive floor ignores steady background noise', () => {
  const vad = createVad({});
  // A steady fan exceeds the absolute threshold but should settle into
  // the noise floor. Speech over that floor must still register.
  for (let i = 0; i < 300; i++) vad.push(0.02, 32);
  assert.equal(vad.inSpeech,false);
  assert.equal(vad.voiced,false);
  const events = [];
  for (let i = 0; i < 10; i++) events.push(...vad.push(0.2, 32));
  assert.ok(events.includes('speech-start') || vad.inSpeech);
});

for(const dt of [32,64]) test('adaptive endpoint: quiet speech and fluctuating fan '+dt,()=>{
  const vad=createVad();
  for(let i=0;i<120;i++) vad.push(0.03+0.001*Math.sin(i),dt);
  assert.equal(vad.inSpeech,false);
  for(let i=0;i<110;i++) {
    const events=vad.push(i%3===0?0.031:0.043,dt);
    assert.ok(!events.includes('endpoint'));
  }
  assert.equal(vad.inSpeech,true);
  let ends=0;
  for(let i=0;i<100;i++) ends+=Number(vad.push(0.03+0.001*Math.sin(i),dt).includes('endpoint'));
  assert.equal(ends,1);
  assert.equal(vad.voiced,false);
  vad.reset();
  for(let i=0;i<100;i++) vad.push(i%2?0.008:0.011,dt);
  assert.equal(vad.inSpeech,true);
});

test('rmsOf', () => {
  assert.equal(rmsOf(f32()), 0);
  assert.ok(Math.abs(rmsOf(f32(1, -1, 1, -1)) - 1) < 1e-6);
});

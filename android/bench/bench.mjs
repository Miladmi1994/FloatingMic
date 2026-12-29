// Node benchmark + integration test for assets/engine.html with the real
// TinyASR WASM + Persian model. Stubs Android/fetch/location, loads the
// page script in a vm, then measures:
//   - cold model load (fetch+instantiate+tinyasr_load) via onReady(loadMs)
//   - warm reuse: startStream again on the loaded model (no reload)
//   - JS decode cost old (float32 b64, 6400) vs new (pcm16 b64, 512)
//   - session_push cost by chunk size (same 6s speech-like audio)
//   - end-to-end: pushPcm16Batch -> finishTranscribe -> onResult, twice
//     on one warm engine (second dictation must reset state)
// Run: node android/bench/bench.mjs   (or bench/run-bench.sh)
import fs from 'fs';
import vm from 'vm';
import zlib from 'zlib';
import { fileURLToPath } from 'url';
import path from 'path';

const here = path.dirname(fileURLToPath(import.meta.url));
const ASSETS = path.join(here, '..', 'assets');
const html = fs.readFileSync(path.join(ASSETS, 'engine.html'), 'utf8');
const script = html.match(/<script>([\s\S]*)<\/script>/)[1];

const events = [];
const ctx = {
  console, performance, TextEncoder, TextDecoder, URLSearchParams, atob, btoa,
  WebAssembly, setTimeout, clearTimeout,
  location: { search: '?lang=fa' },
  Android: {
    onReady: ms => events.push(['ready', ms]),
    onPartial: (c, p) => events.push(['partial', c, p]),
    onResult: t => events.push(['result', t]),
    onError: m => events.push(['error', m]),
  },
  fetch: async name => {
    const file = name === 'en.tzf' ? 'en.tzf.gz' : name;
    let buf = fs.readFileSync(path.join(ASSETS, file));
    if (name === 'en.tzf') buf = zlib.gunzipSync(buf);
    return {
      arrayBuffer: async () => buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.length),
    };
  },
};
ctx.window = ctx;
ctx.globalThis = ctx;
vm.createContext(ctx);

const t0 = performance.now();
vm.runInContext(script, ctx);
// Wait for onReady.
while (!events.some(e => e[0] === 'ready' || e[0] === 'error')) {
  await new Promise(r => setTimeout(r, 10));
}
const coldMs = performance.now() - t0;
const ready = events.find(e => e[0] === 'ready');
console.log(`cold engine load: wall=${coldMs.toFixed(0)}ms onReady(loadMs)=${ready && ready[1]}`);
if (!ready) { console.log('FAILED', events); process.exit(1); }

// --- decode cost old vs new ---
function bench(label, iters, fn) {
  for (let i = 0; i < iters / 10; i++) fn();
  const a = performance.now();
  for (let i = 0; i < iters; i++) fn();
  const us = (performance.now() - a) * 1000 / iters;
  console.log(`${label}: ${us.toFixed(1)} us/op`);
  return us;
}
const oldF32 = new Float32Array(6400).map((_, i) => Math.sin(i * 0.05) * 0.4);
const oldB64 = Buffer.from(oldF32.buffer).toString('base64');
const newS16 = new Int16Array(512).map((_, i) => Math.sin(i * 0.05) * 12000);
const newB64 = Buffer.from(newS16.buffer).toString('base64');
console.log(`old chunk b64 chars=${oldB64.length} (400ms)  new=${newB64.length} (32ms)`);
bench('old JS decode 6400 float32 b64 (atob loop + copy)', 2000, () => {
  const bin = atob(oldB64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return new Float32Array(bytes.buffer.slice(0));
});
bench('new JS decode 512 pcm16 b64 (atob + int16->float32)', 20000, () => {
  const bin = atob(newB64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  const s16 = new Int16Array(bytes.buffer, 0, bytes.length >> 1);
  const ch = new Float32Array(s16.length);
  for (let i = 0; i < s16.length; i++) ch[i] = s16[i] / 32768;
  return ch;
});

// --- speech-like audio, end-to-end twice on the warm engine ---
const SR = 16000, N = 4 * SR;
const audio = new Float32Array(N);
let seed = 42;
const rnd = () => { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed / 0x7fffffff * 2 - 1; };
for (let i = 0; i < N; i++) {
  const t = i / SR;
  if (t < 0.3 || t > 3.7) continue;
  const env = Math.max(0, Math.sin(2 * Math.PI * 2.2 * t)) ** 2;
  audio[i] = env * 0.35 * (Math.sin(2 * Math.PI * 140 * t)
    + 0.6 * Math.sin(2 * Math.PI * 280 * t)
    + 0.3 * Math.sin(2 * Math.PI * 900 * t)) + env * 0.08 * rnd();
}
const chunks512 = [];
for (let off = 0; off < N; off += 512) {
  const s16 = new Int16Array(512);
  for (let i = 0; i < 512; i++) s16[i] = Math.max(-32768, Math.min(32767, audio[off + i] * 32768));
  chunks512.push(Buffer.from(s16.buffer).toString('base64'));
}

for (let round = 1; round <= 2; round++) {
  events.length = 0;
  const a = performance.now();
  ctx.window.startStream();
  const startMs = performance.now() - a;
  const b = performance.now();
  for (const c of chunks512) ctx.window.pushPcm16(c);
  const pushMs = performance.now() - b;
  await ctx.window.finishTranscribe();
  const totalMs = performance.now() - a;
  const partials = events.filter(e => e[0] === 'partial').length;
  const result = events.find(e => e[0] === 'result');
  console.log(`dictation ${round} (warm): startStream=${startMs.toFixed(1)}ms `
    + `push ${chunks512.length}x512=${pushMs.toFixed(0)}ms `
    + `avgPush=${(pushMs / chunks512.length).toFixed(2)}ms `
    + `finish+total=${totalMs.toFixed(0)}ms partials=${partials} `
    + `result=${JSON.stringify(result && result[1])}`);
  if (!result) { console.log('FAILED: no onResult', events); process.exit(1); }
}

// Old-style comparison: same audio as 6400-sample float32 chunks.
{
  const chunks6400 = [];
  for (let off = 0; off < N; off += 6400) {
    chunks6400.push(Buffer.from(audio.buffer.slice(off * 4, Math.min(off + 6400, N) * 4)).toString('base64'));
  }
  events.length = 0;
  const a = performance.now();
  ctx.window.startStream();
  for (const c of chunks6400) ctx.window.pushPcm(c);
  const pushMs = performance.now() - a;
  await ctx.window.finishTranscribe();
  console.log(`old-style push ${chunks6400.length}x6400 float32=${pushMs.toFixed(0)}ms `
    + `(same audio; chunking does not change total decode work, `
    + `it changes how fresh the audio in the model is)`);
}

// Batch path (coalesced backlog) + cancel path must not throw.
ctx.window.startStream();
ctx.window.pushPcm16Batch(chunks512.slice(0, 20));
ctx.window.cancelStream();
ctx.window.startStream();
ctx.window.pushPcm16Batch(chunks512);
await ctx.window.finishTranscribe();
console.log('batch + cancel + reuse: ok, last events:',
  JSON.stringify(events.slice(-2)));
console.log('engine bench OK');

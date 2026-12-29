// AudioWorklet capture processor: runs on the audio rendering thread in
// 128-sample quanta (8 ms @16 kHz), replacing ScriptProcessor(4096) on
// the UI thread (256 ms per callback + main-thread jank in the audio
// path). Quanta accumulate into a preallocated ring; every ~32 ms block
// is posted to the renderer as a transferable buffer from a small pool
// (the renderer returns buffers with {type:'recycle'}), together with
// the block RMS for the waveform + VAD endpoint detector, so the main
// thread never scans samples.
//
// Messages in:  {type:'flush'}   post the partial block now (stop tail)
//               {type:'recycle', buffer}  return a posted buffer to the pool
// Messages out: {type:'block', buffer, length, rms, peak}
'use strict';

const BLOCK_MS = 32;

class FloatingMicCapture extends AudioWorkletProcessor {
  constructor() {
    super();
    this.blockSize = Math.max(128, Math.round(sampleRate * BLOCK_MS / 1000));
    this.ring = new Float32Array(this.blockSize * 4);
    this.head = 0; // oldest sample
    this.size = 0;
    this.pool = [];
    this.sumSq = 0;
    this.peak = 0;
    this.count = 0; // samples since last block (for RMS)
    this.port.onmessage = (ev) => {
      const msg = ev.data || {};
      if (msg.type === 'flush') this.postBlock(true);
      else if (msg.type === 'recycle' && msg.buffer &&
               msg.buffer.byteLength === this.blockSize * 4 &&
               this.pool.length < 8) {
        this.pool.push(msg.buffer);
      }
    };
  }

  postBlock(force) {
    if (!this.size || (!force && this.size < this.blockSize)) return;
    const n = Math.min(this.size, this.blockSize);
    const buffer = this.pool.pop() || new ArrayBuffer(this.blockSize * 4);
    const out = new Float32Array(buffer);
    const cap = this.ring.length;
    const first = Math.min(n, cap - this.head);
    out.set(this.ring.subarray(this.head, this.head + first), 0);
    if (first < n) out.set(this.ring.subarray(0, n - first), first);
    this.head = (this.head + n) % cap;
    this.size -= n;
    const rms = this.count ? Math.sqrt(this.sumSq / this.count) : 0;
    const peak = this.peak;
    this.sumSq = 0; this.peak = 0; this.count = 0;
    this.port.postMessage(
      { type: 'block', buffer, length: n, rms, peak }, [buffer]);
  }

  process(inputs) {
    const channel = inputs[0] && inputs[0][0];
    if (channel && channel.length) {
      const cap = this.ring.length;
      // Overflow (renderer stalled): overwrite oldest, keep freshest.
      if (this.size + channel.length > cap) {
        const over = this.size + channel.length - cap;
        this.head = (this.head + over) % cap;
        this.size -= over;
      }
      const tail = (this.head + this.size) % cap;
      const first = Math.min(channel.length, cap - tail);
      this.ring.set(channel.subarray(0, first), tail);
      if (first < channel.length) {
        this.ring.set(channel.subarray(first), 0);
      }
      this.size += channel.length;
      for (let i = 0; i < channel.length; i++) {
        const v = channel[i];
        this.sumSq += v * v;
        const a = v < 0 ? -v : v;
        if (a > this.peak) this.peak = a;
      }
      this.count += channel.length;
      while (this.size >= this.blockSize) this.postBlock(false);
    }
    return true;
  }
}

registerProcessor('floating-mic-capture', FloatingMicCapture);

package ir.milad.floatingmic;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;

/**
 * JVM micro-benchmark: old vs new audio-chunk pipeline.
 * Old: 4096-sample reads accumulated to 6400 float32 samples (400 ms),
 *      float conversion + base64 on the UI thread, one evaluateJavascript
 *      with a ~34 KB string per chunk, partials throttled at 200 ms
 *      (trailing updates dropped), engine destroyed after every dictation.
 * New: 512-sample (32 ms) PCM16 chunks, base64 on the recorder thread,
 *      coalesced batch evaluateJavascript (~1.4 KB/chunk), partials
 *      coalesced at 70 ms with trailing edge, engine warm 90 s.
 * Run: android/bench/run-bench.sh
 */
public class Bench {
    private static long bench(String label, int iters, Runnable r) {
        for (int i = 0; i < iters / 10; i++) r.run(); // warm up
        long t0 = System.nanoTime();
        for (int i = 0; i < iters; i++) r.run();
        long us = (System.nanoTime() - t0) / 1000 / iters;
        System.out.printf("%-52s %6d us/op%n", label, us);
        return us;
    }

    public static void main(String[] args) {
        short[] oldBuf = new short[4096];
        short[] newBuf = new short[LiveTyping.CHUNK_SAMPLES];
        for (int i = 0; i < oldBuf.length; i++) {
            oldBuf[i] = (short) (Math.sin(i * 0.05) * 12000);
        }
        System.arraycopy(oldBuf, 0, newBuf, 0, newBuf.length);
        String[] sink = new String[1];

        System.out.println("== chunk latency (audio spoken -> sent to engine) ==");
        System.out.println("old: read 4096 (256ms) + accumulate to 6400 samples = up to 400ms");
        System.out.println("new: read " + LiveTyping.CHUNK_SAMPLES + " = up to "
                + LiveTyping.CHUNK_MS + "ms (+ gate holds only leading silence)");

        System.out.println("\n== transfer size ==");
        int oldBytes = 6400 * 4;
        int oldB64 = Base64.getEncoder().encodeToString(new byte[oldBytes]).length();
        int newB64 = LiveTyping.encodePcm16Base64(newBuf, newBuf.length).length();
        System.out.printf("old: %d float32 bytes -> %d b64 chars per 400ms chunk (%.0f chars/s)%n",
                oldBytes, oldB64, oldB64 / 0.4);
        System.out.printf("new: %d pcm16 bytes -> %d b64 chars per %dms chunk (%.0f chars/s)%n",
                newBuf.length * 2, newB64, LiveTyping.CHUNK_MS,
                newB64 * 1000.0 / LiveTyping.CHUNK_MS);

        System.out.println("\n== encode cost (per chunk, and normalised per second of audio) ==");
        long oldUs = bench("old: 6400 float32 convert + base64 (was UI thread)", 2000, () -> {
            ByteBuffer bb = ByteBuffer.allocate(6400 * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < 6400; i++) bb.putFloat(oldBuf[i & 4095] / 32768f);
            sink[0] = Base64.getEncoder().encodeToString(bb.array());
        });
        long newUs = bench("new: 512 pcm16 + base64 (recorder thread)", 20000,
                () -> sink[0] = LiveTyping.encodePcm16Base64(newBuf, newBuf.length));
        System.out.printf("per second of audio: old %.0f us, new %.0f us%n",
                oldUs / 0.4, newUs * 1000.0 / LiveTyping.CHUNK_MS);

        System.out.println("\n== partial coalescing (simulated 20 partials over 1s) ==");
        // Old: drop if <200ms since last write.
        int oldWrites = 0;
        long last = -1000;
        for (int i = 0; i < 20; i++) {
            long now = i * 50L;
            if (now - last >= 200) { oldWrites++; last = now; }
        }
        // New: coalescer + trailing flush at each scheduled time.
        LiveTyping.PartialCoalescer pc = new LiveTyping.PartialCoalescer();
        int newWrites = 0;
        long flushAt = -1;
        for (int i = 0; i < 20; i++) {
            long now = i * 50L;
            if (flushAt >= 0 && now >= flushAt && pc.hasPending()) {
                pc.markFlushed(pc.takePending(), 0, flushAt);
                newWrites++;
                flushAt = -1;
            }
            int a = pc.offer("partial " + i, 0, now);
            if (a == LiveTyping.PartialCoalescer.FLUSH_NOW) {
                pc.markFlushed(pc.takePending(), 0, now);
                newWrites++;
            } else if (a == LiveTyping.PartialCoalescer.SCHEDULE) {
                flushAt = now + pc.scheduleDelayMs(now);
            }
        }
        if (pc.hasPending()) newWrites++; // trailing edge
        System.out.println("old writes=" + oldWrites
                + " (last shown partial may lag the newest by up to 200ms, dropped)");
        System.out.println("new writes=" + newWrites
                + " (<=1 per " + LiveTyping.PARTIAL_MIN_INTERVAL_MS
                + "ms, latest always shown)");

        System.out.println("\n== diff (skip no-op field writes) ==");
        String a = "سلام دنیا خوبی رفیق جان چطوری امروز هوا خوب است";
        bench("InsertLogic.diff append", 100000,
                () -> sink[0] = InsertLogic.diff(a, a + " ممنون").inserted);
        if (sink[0] == null) System.out.println("unreachable");
    }
}

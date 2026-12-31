package ir.milad.floatingmic;

import java.util.Base64;

/**
 * Pure-Java live-typing pipeline pieces (no Android imports, unit-tested
 * on the JVM — see android/test + run-tests.sh, measured in android/bench).
 *
 * Latency design (Gboard-style), replacing the old 4096-sample reads
 * accumulated into ~400 ms float32/base64 chunks:
 *  - AudioRecord reads {@link #CHUNK_SAMPLES} samples (32 ms at 16 kHz);
 *    every read is encoded and handed to the engine immediately, so audio
 *    reaches the model at most ~32 ms after it was spoken (was ~400 ms).
 *  - Transfer is PCM16, not float32: half the bytes before base64, and
 *    base64 is encoded on the recorder thread (never the UI thread).
 *    evaluateJavascript calls are coalesced: if the main thread is busy,
 *    queued chunks go out as ONE pushPcm16Batch call. (A binary channel
 *    would need androidx.webkit's ArrayBuffer WebMessage or a blocking
 *    fetch-stream intercept; PCM16/base64 at 32 ms is ~1.7 KB per chunk,
 *    which benchmarks at microseconds — not the bottleneck. The model
 *    session push and the accessibility write are.)
 *  - Partials are coalesced with a trailing edge ({@link PartialCoalescer}):
 *    at most one field write per {@link #PARTIAL_MIN_INTERVAL_MS}, the
 *    latest text always wins, and a grown committed (stable) prefix
 *    flushes immediately. The old code dropped partials arriving within
 *    200 ms of the previous one, losing the trailing update entirely.
 *  - {@link VoiceGate} holds only leading silence (max
 *    {@link #GATE_MAX_HOLD_MS}, nothing is ever dropped) so a cold model
 *    does not spend its first decode replaying silence, and reports
 *    speech->silence endpoints so typing can catch up at a pause. The
 *    real VAD/endpointing is Silero inside TinyASR (silero_vad.onnx is
 *    passed to tinyasr_load); this gate never trims audio after onset.
 *  - The engine WebView/model stay warm for {@link #WARM_MS} after use
 *    (and preload on expand), so repeat dictations skip the model load.
 */
final class LiveTyping {

    private LiveTyping() {}

    static final int SAMPLE_RATE = 16000;
    /** 512 samples = 32 ms: one AudioRecord read = one engine chunk. */
    static final int CHUNK_SAMPLES = 512;
    static final int CHUNK_MS = CHUNK_SAMPLES * 1000 / SAMPLE_RATE;
    /** Min spacing between accessibility field writes for partials. */
    static final long PARTIAL_MIN_INTERVAL_MS = 70;
    /** Keep WebView + loaded model resident this long after a dictation. */
    static final long WARM_MS = 90_000;
    /** Keep a preloaded (expand, not yet recorded) engine this long. */
    static final long PRELOAD_WARM_MS = 30_000;
    /** VoiceGate holds leading silence at most this long, then streams. */
    static final long GATE_MAX_HOLD_MS = 1200;
    /** Silence after speech that counts as an endpoint hint. */
    static final long ENDPOINT_SILENCE_MS = 900;

    /**
     * Encode PCM16 samples as little-endian bytes, base64 (no wrap).
     * Runs on the recorder thread; java.util.Base64 exists since API 26.
     */
    static String encodePcm16Base64(short[] buf, int n) {
        byte[] bytes = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            short s = buf[i];
            bytes[i * 2] = (byte) s;
            bytes[i * 2 + 1] = (byte) (s >> 8);
        }
        return Base64.getEncoder().encodeToString(bytes);
    }

    /** RMS level 0..1 of a PCM16 chunk. */
    static float rms(short[] buf, int n) {
        if (n <= 0) return 0f;
        double sumSq = 0;
        for (int i = 0; i < n; i++) {
            double v = buf[i] / 32768.0;
            sumSq += v * v;
        }
        return (float) Math.sqrt(sumSq / n);
    }

    /**
     * Leading-silence gate + endpoint hints. Feed every chunk's RMS;
     * {@link #feed} returns true once audio should stream to the engine
     * (caller flushes everything it held, in order — no audio is lost).
     * After streaming starts it always returns true: TinyASR's Silero
     * VAD needs the trailing silence to endpoint/commit.
     */
    static final class VoiceGate {
        // Very quiet speech is ~-40 dBFS (RMS 0.01); stay well under it.
        private static final float ABS_THRESHOLD = 0.006f;
        private double noiseFloor = 0.001;
        private float low=Float.MAX_VALUE, high;
        private long stableMs;
        private boolean voiced;
        boolean voiced() { return voiced; }
        private volatile boolean steadyNoise;
        boolean noiseTimeout(long now, long lastVoice, long lastText) {
            return steadyNoise && lastText>0 && now-Math.max(lastVoice,lastText)>=3000;
        }
        private int loudChunks = 0;
        private long heldMs = 0;
        private boolean streaming = false;
        private boolean heardSpeech = false;
        private long silenceMs = 0;
        private boolean endpointSent = false;

        boolean isStreaming() {
            return streaming;
        }

        /**
         * @return true if this chunk (and anything held before it)
         *         should go to the engine now.
         */
        boolean feed(float level, long chunkMs) {
            // Track stationary energy even when the initial fan level was
            // above threshold. Speech modulation restarts calibration.
            low=Math.min(low,level); high=Math.max(high,level);
            if (high>low*1.24f) { low=high=level; stableMs=0; }
            stableMs+=chunkMs;
            if (stableMs>=720) noiseFloor=(low+high)/2;
            voiced=level>=Math.max(ABS_THRESHOLD,noiseFloor*1.25);
            steadyNoise=!voiced && noiseFloor>=ABS_THRESHOLD && stableMs>=720;
            if (!voiced) noiseFloor+=(level-noiseFloor)*(level<noiseFloor?0.3:0.02);
            if (streaming) {
                trackEndpoint(chunkMs);
                return true;
            }
            heldMs += chunkMs;
            if (voiced) {
                // Two consecutive loud chunks = onset (rejects clicks).
                if (++loudChunks >= 2) {
                    streaming = true;
                    heardSpeech = true;
                    silenceMs = 0;
                    return true;
                }
            } else {
                loudChunks = 0;
            }
            if (heldMs >= GATE_MAX_HOLD_MS) {
                // Never hold longer: soft speech under the threshold
                // still reaches the model, just not instantly.
                streaming = true;
                return true;
            }
            return false;
        }

        private void trackEndpoint(long chunkMs) {
            if (voiced) {
                heardSpeech = true;
                silenceMs = 0;
                endpointSent = false;
            } else if (heardSpeech) {
                silenceMs += chunkMs;
            }
        }

        /** True once per speech->silence stretch (>= ENDPOINT_SILENCE_MS). */
        boolean pollEndpoint() {
            if (heardSpeech && !endpointSent && silenceMs >= ENDPOINT_SILENCE_MS) {
                endpointSent = true;
                return true;
            }
            return false;
        }
    }

    /**
     * Coalesces partial-transcription field writes. The caller offers
     * every partial; the coalescer says flush now, or schedule a flush
     * after a delay (trailing edge — the latest offered text is kept in
     * {@link #pendingText} and must be flushed when the timer fires).
     * A partial whose committed (stable) prefix grew flushes at once:
     * committed words never change again, so there is nothing to wait for.
     */
    static final class PartialCoalescer {
        static final int FLUSH_NOW = 0;
        static final int SCHEDULE = 1;
        static final int DROP = 2; // duplicate of what is already shown/pending

        String pendingText = null;
        int pendingCommittedLen = 0;
        private String lastFlushedText = "";
        private int lastFlushedCommittedLen = 0;
        private long lastFlushMs = -PARTIAL_MIN_INTERVAL_MS;

        /**
         * Offer a partial. On FLUSH_NOW the caller writes {@code text}
         * and calls {@link #markFlushed}. On SCHEDULE it (re)arms a
         * timer for {@link #scheduleDelayMs} and flushes pendingText.
         */
        int offer(String text, int committedLen, long nowMs) {
            if (text == null) text = "";
            if (text.equals(lastFlushedText) && pendingText == null) return DROP;
            if (text.equals(pendingText)) return DROP;
            pendingText = text;
            pendingCommittedLen = committedLen;
            boolean committedGrew = committedLen > lastFlushedCommittedLen;
            if (committedGrew || nowMs - lastFlushMs >= PARTIAL_MIN_INTERVAL_MS) {
                return FLUSH_NOW;
            }
            return SCHEDULE;
        }

        long scheduleDelayMs(long nowMs) {
            return Math.max(1, PARTIAL_MIN_INTERVAL_MS - (nowMs - lastFlushMs));
        }

        /** The pending text to write on a scheduled/endpoint flush, or null. */
        String takePending() {
            String t = pendingText;
            pendingText = null;
            return t;
        }

        void markFlushed(String text, int committedLen, long nowMs) {
            lastFlushedText = text == null ? "" : text;
            lastFlushedCommittedLen = committedLen;
            lastFlushMs = nowMs;
            if (lastFlushedText.equals(pendingText)) pendingText = null;
        }

        /** Endpoint/final: flush whatever is pending right away. */
        boolean hasPending() {
            return pendingText != null && !pendingText.equals(lastFlushedText);
        }

        void reset() {
            pendingText = null;
            pendingCommittedLen = 0;
            lastFlushedText = "";
            lastFlushedCommittedLen = 0;
            lastFlushMs = -PARTIAL_MIN_INTERVAL_MS;
        }
    }
}

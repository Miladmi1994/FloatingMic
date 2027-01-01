package ir.milad.floatingmic;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Foreground (microphone) service hosting the floating control.
 *
 * Live streaming: TinyASR's native session API emits partial words while
 * speaking; they are typed into the focused field in place (provisional
 * region only, at the cursor / replacing the selection captured when
 * recording started) and finalized on stop. Emoji + punctuation voice
 * commands apply live; sentence tone (؟/!) is added on the final text
 * only. A cursor moved back replaces cursor -> end by default
 * unless insert or append is selected. This applies from the first
 * visible partial; cancelling restores the original text and selection.
 *
 * Latency design (see LiveTyping): 512-sample (32 ms) AudioRecord reads
 * stream to the engine immediately as PCM16 (encoded on the recorder
 * thread, evaluateJavascript calls coalesced into batches); partials are
 * coalesced with a trailing edge and committed-prefix fast flush.
 *
 * Battery design:
 *  - Idle: a thin collapsed tab at the screen edge. No animation, no
 *    timers, no WebView, no model in memory — the service just waits.
 *  - Long-press expands without recording and preloads the engine, so a
 *    following tap starts with the model already loading/loaded.
 *  - Tap the tab: it expands (theme 4: edge pill with pulsing red dot;
 *    theme 2: dynamic-island capsule with waveform + timer) and recording
 *    starts. On a cold start the TinyASR engine WebView is created at
 *    that moment, so the ~41MB model loads in parallel while the user
 *    speaks; audio chunks stream to it live (buffered in JS until the
 *    model is ready).
 *  - Stop: the session finalizes, text is corrected in place (or inserted
 *    / copied to clipboard as fallback). The engine then stays warm for
 *    LiveTyping.WARM_MS (repeat dictations skip the model load) and is
 *    destroyed when the warm window expires.
 *  - Waveform/pulse and processing-arc ticks run at 20 fps only while
 *    recording/transcribing; spring morphs and press feedback are brief
 *    animators on user action only. Nothing animates while idle.
 * Long-press the tab expands without recording; long-press while
 * recording cancels. Drag the tab along the edge (or across to flip side).
 */
public class OverlayService extends Service {

    static final String ACTION_THEME_CHANGED = "ir.milad.floatingmic.THEME_CHANGED";
    static final String ACTION_STOP = "ir.milad.floatingmic.STOP";

    // One channel per notification mode: importance is fixed at channel
    // creation, so Minimal/Hidden need their own IMPORTANCE_MIN channel.
    private static final String CHANNEL_ID = "floating_mic";
    private static final String CHANNEL_ID_MIN = "floating_mic_min";

    static String channelIdForMode(int mode) {
        return mode == ThemePrefs.NOTIF_NORMAL ? CHANNEL_ID : CHANNEL_ID_MIN;
    }
    private static final int NOTIF_ID = 1;
    private static final int SAMPLE_RATE = LiveTyping.SAMPLE_RATE;
    private static final String PERF_TAG = "FloatingMicPerf";
    private static final int MAX_SECONDS = 300;
    private static final String ENGINE_HOST = "floatingmic.local";
    private static final long TICK_MS = 50;           // 20 fps waveform/pulse, recording only
    private static final long TRANSCRIBE_TICK_MS = 50; // 20 fps processing arc
    private static final long EXPANDED_IDLE_MS = 6000;
    private static final long DONE_MS = 1500;
    private static final long ENGINE_TIMEOUT_MS = 90000;
    private static final long LONG_PRESS_MS = 450;

    private static volatile boolean running = false;
    private static volatile OverlayService instance;

    public static boolean isRunning() {
        return running;
    }

    static void onEditableFocusChanged(boolean focused) {
        OverlayService s = instance;
        if (s != null) s.main.post(() -> s.handleEditableFocus(focused));
    }

    private enum Ui { COLLAPSED, EXPANDED_IDLE, RECORDING, TRANSCRIBING, DONE }

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private FloatingMicView view;
    private WindowManager.LayoutParams params;
    private ValueAnimator morph;
    private ValueAnimator pressAnimator;
    private ValueAnimator doneAnimator;
    private float pressScaleValue = 1f;

    private Ui ui = Ui.COLLAPSED;
    private int theme = ThemePrefs.THEME_EDGE;
    private Strings strings = Strings.of(ThemePrefs.LANG_FA); // UI language
    private String modelLang = ThemePrefs.LANG_FA; // dictation model, per recording
    private boolean edgeRight = true;
    private int tabYDp = 240;
    private int edgeSize = ThemePrefs.EDGE_MEDIUM;
    private boolean flatTab = false;
    private int edgeOpacity = ThemePrefs.DEFAULT_EDGE_OPACITY;
    private final SpeechText.StopGate stopGate = new SpeechText.StopGate();
    private volatile long lastVoiceMs;
    private long lastTextMs;

    // Engine (lazy + warm: created on expand/record, kept WARM_MS after
    // use for instant repeat dictations, then destroyed)
    private WebView webView;
    private String engineLang = null;        // language the warm engine loaded
    private boolean engineReady = false;     // model loaded (JS onReady)
    private boolean enginePageReady = false; // engine.html loaded, JS callable
    private boolean streamActive = false;    // startStream sent for this recording
    private boolean finishPending = false;   // stop pressed before page loaded
    private String engineError = null;
    private int engineGeneration = 0;
    private long engineReleaseAtMs = 0;      // warm-window expiry (elapsedRealtime)
    private long engineCreateMs = 0;
    private final ArrayDeque<String> streamQueue = new ArrayDeque<>();

    // Recording
    private AudioRecord recorder;
    private Thread recordThread;
    private volatile boolean recording = false;
    private volatile float level = 0f;
    private volatile long totalSamples = 0;
    private long messageStartSamples;
    private volatile int messageId;
    private boolean continued;
    private long recordStartMs = 0;
    private boolean firstPartialLogged = false;
    // Encoded PCM16 chunks waiting for one coalesced JS batch call.
    // Guarded by pendingChunks itself; encoded on the recorder thread.
    private final ArrayDeque<String> pendingChunks = new ArrayDeque<>();
    private boolean drainScheduled = false; // guarded by pendingChunks
    // Leading-silence gate: held encoded chunks, flushed in order on
    // onset / max-hold (nothing dropped). Recorder thread only, except
    // the final flush on stop (after the recorder thread joined).
    private LiveTyping.VoiceGate voiceGate;
    private final ArrayDeque<String> heldChunks = new ArrayDeque<>();

    // Live insertion into the focused field
    private InsertAccessibilityService.Snapshot snapshotStart;
    private InsertAccessibilityService.Snapshot snapshotFinish;
    // Frozen on mic touch-DOWN, before the tap/engine/keyboard can
    // collapse the user's selection or move their cursor to the end.
    private InsertAccessibilityService.Snapshot pendingSnapshot;
    private long pendingSnapshotAtMs = 0;
    private boolean liveBegan = false;
    private int insertMode = InsertLogic.MODE_REPLACE_TO_END; // per recording
    private String lastPartial = "";
    private final LiveTyping.PartialCoalescer partialCoalescer =
            new LiveTyping.PartialCoalescer();
    private boolean onlyInTextField = false;
    private boolean editableFocused = false;
    private final Runnable hideOverlayRunnable = () -> {
        if (view != null && onlyInTextField && !editableFocused
                && ui == Ui.COLLAPSED) {
            view.setVisibility(View.GONE);
        }
    };

    // ---------- lifecycle ----------

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        running = true;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        theme = ThemePrefs.theme(this);
        strings = Strings.of(ThemePrefs.uiLang(this));
        modelLang = ThemePrefs.modelLang(this);
        edgeRight = ThemePrefs.edgeRight(this);
        tabYDp = ThemePrefs.tabYDp(this);
        edgeSize = ThemePrefs.edgeSize(this);
        flatTab = ThemePrefs.flatTab(this);
        edgeOpacity = ThemePrefs.edgeOpacity(this);
        onlyInTextField = ThemePrefs.onlyInTextField(this);
        editableFocused = InsertAccessibilityService.captureSnapshot() != null;
        if (!startForegroundWithNotification()) {
            running = false;
            if (instance == this) instance = null;
            stopSelf();
            return;
        }
        createFloatingView(); // collapsed tab only; engine NOT created here
        LanguagePacks.refresh(this, () -> {
            if (instance==this && ui!=Ui.RECORDING && ui!=Ui.TRANSCRIBING) {
                modelLang=ThemePrefs.modelLang(this);
                if(webView!=null && !modelLang.equals(engineLang)) destroyEngine();
            }
        });
        updateOverlayVisibility();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_THEME_CHANGED.equals(intent.getAction())) {
            // Theme, app language or dictation language changed in settings.
            // A recording in flight keeps the model it started with.
            theme = ThemePrefs.theme(this);
            strings = Strings.of(ThemePrefs.uiLang(this));
            // Edge-button + notification settings apply live too.
            edgeSize = ThemePrefs.edgeSize(this);
            flatTab = ThemePrefs.flatTab(this);
            edgeOpacity = ThemePrefs.edgeOpacity(this);
            onlyInTextField = ThemePrefs.onlyInTextField(this);
            if (ui != Ui.RECORDING && ui != Ui.TRANSCRIBING) {
                edgeRight = ThemePrefs.edgeRight(this);
                tabYDp = ThemePrefs.tabYDp(this);
                modelLang = ThemePrefs.modelLang(this);
                if (webView != null && !modelLang.equals(engineLang)) {
                    destroyEngine(); // warm engine has the old model
                }
            }
            if (view != null) {
                view.setLanguage(strings.fa);
                view.setContentDescription(strings.appName());
            }
            if (!startForegroundWithNotification()) { // refresh notification language
                stopSelf();
                return START_NOT_STICKY;
            }
            applyUi(true);
            updateOverlayVisibility();
        }
        return START_NOT_STICKY;
    }

    private void handleEditableFocus(boolean focused) {
        editableFocused = focused;
        updateOverlayVisibility();
    }

    private void updateOverlayVisibility() {
        if (view == null) return;
        main.removeCallbacks(hideOverlayRunnable);
        if (!onlyInTextField || editableFocused || ui != Ui.COLLAPSED) {
            if (view.getVisibility() != View.VISIBLE) view.setVisibility(View.VISIBLE);
        } else {
            main.postDelayed(hideOverlayRunnable, 400);
        }
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        running = false;
        InsertAccessibilityService.clearTrackedField();
        main.removeCallbacksAndMessages(null);
        if (morph != null) morph.cancel();
        if (pressAnimator != null) pressAnimator.cancel();
        if (doneAnimator != null) doneAnimator.cancel();
        InsertAccessibilityService.cancelLive();
        stopRecordingThread();
        destroyEngine();
        if (view != null) {
            try { wm.removeView(view); } catch (Exception ignored) {}
            view = null;
        }
        super.onDestroy();
    }

    // ---------- foreground notification ----------

    private boolean startForegroundWithNotification() {
        int mode = ThemePrefs.notifMode(this);
        String channelId = channelIdForMode(mode);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            int importance = mode == ThemePrefs.NOTIF_NORMAL
                    ? NotificationManager.IMPORTANCE_LOW
                    : NotificationManager.IMPORTANCE_MIN;
            NotificationChannel ch = new NotificationChannel(
                    channelId, strings.appName(), importance);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, OverlayService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, channelId)
                : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_logo)
                .setContentIntent(pi)
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE);
        if (mode == ThemePrefs.NOTIF_NORMAL) {
            b.setContentTitle(strings.notifTitle())
                    .setContentText(strings.notifText())
                    .setPriority(Notification.PRIORITY_LOW)
                    .addAction(new Notification.Action.Builder(
                            null, strings.notifStopAction(), stopPi).build());
        } else {
            // Minimal / Hidden: Android requires a foreground-service
            // notification and will not let an app remove it entirely.
            // As hidden as allowed: IMPORTANCE_MIN channel (collapsed,
            // silent, no status-bar prominence on most OEMs), secret
            // lock-screen visibility, no body text. The user can also
            // turn the channel off in system settings (settings screen
            // links there); the service keeps running either way.
            b.setContentTitle(strings.appName())
                    .setPriority(Notification.PRIORITY_MIN)
                    .setVisibility(Notification.VISIBILITY_SECRET);
            if (mode == ThemePrefs.NOTIF_MINIMAL) {
                b.addAction(new Notification.Action.Builder(
                        null, strings.notifStopAction(), stopPi).build());
            }
        }
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 34
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            return true;
        } catch (Exception e) {
            if (Build.VERSION.SDK_INT < 34) {
                try {
                    startForeground(NOTIF_ID, n);
                    return true;
                } catch (Exception ignored) {}
            }
            return false;
        }
    }

    // ---------- floating view: geometry per theme/state ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int screenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int screenHeight() {
        return getResources().getDisplayMetrics().heightPixels;
    }

    /** Target window rect {w,h,x,y} in px for the current theme/state/edge. */
    private int[] targetRect() {
        int sw = screenWidth();
        switch (ui) {
            case COLLAPSED: {
                int w = dp(edgeSize == ThemePrefs.EDGE_SMALL ? 20
                        : edgeSize == ThemePrefs.EDGE_LARGE ? 30 : 24);
                int h = dp(edgeSize == ThemePrefs.EDGE_SMALL ? 64
                        : edgeSize == ThemePrefs.EDGE_LARGE ? 92 : 76);
                int x = edgeRight ? sw - w : 0;
                int y = clamp(dp(tabYDp), dp(60), screenHeight() - h - dp(40));
                return new int[]{w, h, x, y};
            }
            case EXPANDED_IDLE:
            case RECORDING:
            case TRANSCRIBING:
            case DONE:
            default: {
                if (theme == ThemePrefs.THEME_ISLAND) {
                    int w = dp(ui == Ui.TRANSCRIBING || ui == Ui.DONE ? 196 : 248);
                    int h = dp(56);
                    return new int[]{w, h, (sw - w) / 2, dp(14)};
                }
                // Recording pill is wider: stop + timer + live
                // waveform + dot (recorder-style, both themes).
                int w = dp(ui == Ui.EXPANDED_IDLE ? 104
                        : ui == Ui.RECORDING ? 196 : 132);
                if (ui == Ui.DONE) w = dp(72);
                int h = dp(edgeSize == ThemePrefs.EDGE_SMALL ? 50
                        : edgeSize == ThemePrefs.EDGE_LARGE ? 62 : 56);
                int x = edgeRight ? sw - w : 0;
                int y = clamp(dp(tabYDp) + dp(10), dp(60), screenHeight() - h - dp(40));
                return new int[]{w, h, x, y};
            }
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private int viewMode() {
        switch (ui) {
            case EXPANDED_IDLE: return FloatingMicView.MODE_EXPANDED_IDLE;
            case RECORDING: return FloatingMicView.MODE_RECORDING;
            case TRANSCRIBING: return FloatingMicView.MODE_TRANSCRIBING;
            case DONE: return FloatingMicView.MODE_DONE;
            case COLLAPSED:
            default: return FloatingMicView.MODE_COLLAPSED;
        }
    }

    private void createFloatingView() {
        view = new FloatingMicView(this);
        view.setContentDescription(strings.appName());
        view.setLanguage(strings.fa);
        int[] r = targetRect();
        params = new WindowManager.LayoutParams(
                r[0], r[1],
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = r[2];
        params.y = r[3];
        view.setEdgeStyle(flatTab, edgeOpacity, edgeSize);
        view.setState(theme, viewMode(), edgeRight);
        view.setOnTouchListener(new TouchHandler());
        wm.addView(view, params);
    }

    /** Move/resize the window to the current state's rect; brief morph on change. */
    private void applyUi(boolean animate) {
        if (view == null) return;
        view.setEdgeStyle(flatTab, edgeOpacity, edgeSize);
        view.setState(theme, viewMode(), edgeRight);
        int[] r = targetRect();
        if (morph != null) {
            morph.cancel();
            morph = null;
        }
        if (!animate || (params.width == r[0] && params.height == r[1]
                && params.x == r[2] && params.y == r[3])) {
            params.width = r[0];
            params.height = r[1];
            params.x = r[2];
            params.y = r[3];
            view.setMorphProgress(1f);
            safeUpdateLayout();
            return;
        }
        final int fromW = params.width, fromH = params.height;
        final int fromX = params.x, fromY = params.y;
        // Content fade/scale only when the shape really changes, so
        // recording -> transcribing does not blink.
        final boolean shapeChange = Math.abs(r[0] - fromW) > dp(20)
                || Math.abs(r[1] - fromH) > dp(10);
        if (!shapeChange) view.setMorphProgress(1f);
        morph = ValueAnimator.ofFloat(0f, 1f);
        morph.setDuration(430);
        // Real damped spring: expands a touch past the target, settles back.
        morph.setInterpolator(t -> SpringCurve.LIVELY.value(t));
        morph.addUpdateListener(a -> {
            float e = (Float) a.getAnimatedValue();
            params.width = Math.max(dp(20), Math.round(fromW + (r[0] - fromW) * e));
            params.height = Math.max(dp(20), Math.round(fromH + (r[1] - fromH) * e));
            params.x = clamp(Math.round(fromX + (r[2] - fromX) * e),
                    0, Math.max(0, screenWidth() - params.width));
            params.y = clamp(Math.round(fromY + (r[3] - fromY) * e),
                    dp(8), Math.max(dp(8), screenHeight() - params.height - dp(8)));
            if (shapeChange && view != null) view.setMorphProgress(e);
            safeUpdateLayout();
        });
        morph.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (view != null) view.setMorphProgress(1f);
            }
        });
        morph.start();
    }

    private void safeUpdateLayout() {
        if (view == null) return;
        try { wm.updateViewLayout(view, params); } catch (Exception ignored) {}
    }

    // ---------- state transitions ----------

    private final Runnable autoCollapse = () -> {
        if (ui == Ui.EXPANDED_IDLE || ui == Ui.DONE) collapse();
    };

    private void collapse() {
        pendingSnapshot = null;
        InsertAccessibilityService.resumeTracking();
        main.removeCallbacks(autoCollapse);
        main.removeCallbacks(recordingTick);
        main.removeCallbacks(transcribingTick);
        ui = Ui.COLLAPSED;
        edgeRight = ThemePrefs.edgeRight(this);
        tabYDp = ThemePrefs.tabYDp(this);
        applyUi(true);
        // A preloaded/warm engine gets a bounded warm window, then the
        // model is unloaded (idle stays empty).
        if (webView != null) scheduleEngineRelease(LiveTyping.PRELOAD_WARM_MS);
    }

    private void expandIdle() {
        // Not recording yet: user may still park the cursor / select
        // text, so selection tracking resumes and the next tap
        // captures fresh on touch-down.
        pendingSnapshot = null;
        InsertAccessibilityService.resumeTracking();
        ui = Ui.EXPANDED_IDLE;
        applyUi(true);
        main.removeCallbacks(autoCollapse);
        main.postDelayed(autoCollapse, EXPANDED_IDLE_MS);
        // Preload on expand: model loads while the user aims at the
        // field, so the record tap starts warm.
        modelLang = ThemePrefs.modelLang(this);
        ensureEngine();
        scheduleEngineRelease(LiveTyping.PRELOAD_WARM_MS);
    }

    private void showDoneThenCollapse() {
        main.removeCallbacks(transcribingTick);
        ui = Ui.DONE;
        applyUi(true);
        if (doneAnimator != null) doneAnimator.cancel();
        if (view != null) {
            view.setDoneProgress(0f);
            doneAnimator = ValueAnimator.ofFloat(0f, 1f);
            doneAnimator.setDuration(560);
            doneAnimator.setInterpolator(t -> SpringCurve.SETTLE.value(t));
            doneAnimator.addUpdateListener(a -> {
                if (view != null) view.setDoneProgress((Float) a.getAnimatedValue());
            });
            doneAnimator.start();
        }
        main.removeCallbacks(autoCollapse);
        main.postDelayed(autoCollapse, DONE_MS);
    }

    private void onTap(float xInView) {
        switch (ui) {
            case COLLAPSED:
                startRecording();
                break;
            case EXPANDED_IDLE:
                if (view.isCloseTap(xInView)) collapse();
                else startRecording();
                break;
            case RECORDING:
                stopRecordingAndTranscribe();
                break;
            case TRANSCRIBING:
                toast(strings.transcribingToast());
                break;
            case DONE:
                collapse();
                break;
        }
    }

    private void onLongPress() {
        switch (ui) {
            case COLLAPSED:
                expandIdle();
                break;
            case EXPANDED_IDLE:
                collapse();
                break;
            case RECORDING:
                cancelRecording();
                break;
            default:
                break;
        }
    }

    /** Brief press scale feedback; animator exists only during the touch. */
    private void animatePress(float target, long durationMs) {
        if (view == null) return;
        if (pressAnimator != null) pressAnimator.cancel();
        pressAnimator = ValueAnimator.ofFloat(pressScaleValue, target);
        pressAnimator.setDuration(durationMs);
        pressAnimator.setInterpolator(t -> (target < 1f
                ? SpringCurve.SETTLE : SpringCurve.LIVELY).value(t));
        pressAnimator.addUpdateListener(a -> {
            pressScaleValue = (Float) a.getAnimatedValue();
            if (view != null) view.setPressScale(pressScaleValue);
        });
        pressAnimator.start();
    }

    // ---------- touch: tap / long-press / drag along edge ----------

    private class TouchHandler implements View.OnTouchListener {
        private float downRawX, downRawY;
        private int startX, startY;
        private boolean moved;
        private boolean longPressed;
        private final Runnable longPressRunnable = () -> {
            if (!moved) {
                longPressed = true;
                if (view != null) {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                }
                onLongPress();
            }
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    // Freeze the field + cursor/selection NOW, on
                    // touch-down: by touch-up the tap, the engine
                    // window or the keyboard may already have collapsed
                    // the selection / sent the cursor to the end, and
                    // dictation would append instead of inserting at
                    // the cursor / replacing the selected text. The
                    // tracking freeze stops the tap's own collapse
                    // event overwriting the tracked rescue copy.
                    if (ui == Ui.COLLAPSED || ui == Ui.EXPANDED_IDLE) {
                        InsertAccessibilityService.suspendTracking(2500);
                        pendingSnapshot = InsertAccessibilityService
                                .captureDictationSnapshot();
                        pendingSnapshotAtMs = SystemClock.elapsedRealtime();
                    }
                    animatePress(0.93f, 90);
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = params.x;
                    startY = params.y;
                    moved = false;
                    longPressed = false;
                    main.postDelayed(longPressRunnable, LONG_PRESS_MS);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int dx = Math.round(e.getRawX() - downRawX);
                    int dy = Math.round(e.getRawY() - downRawY);
                    if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) {
                        if (!moved) {
                            moved = true;
                            main.removeCallbacks(longPressRunnable);
                        }
                        if (ui == Ui.COLLAPSED) {
                            // Drag freely; snaps to the nearest edge on release.
                            params.x = clamp(startX + dx, 0, screenWidth() - params.width);
                            params.y = clamp(startY + dy, dp(40),
                                    screenHeight() - params.height - dp(24));
                            safeUpdateLayout();
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    animatePress(1f, 220);
                    main.removeCallbacks(longPressRunnable);
                    if (longPressed) {
                        // Expanded/cancelled, not recording: the user
                        // may reposition the cursor next, so tracking
                        // (and a fresh capture) must take over again.
                        pendingSnapshot = null;
                        InsertAccessibilityService.resumeTracking();
                        return true;
                    }
                    if (moved) {
                        pendingSnapshot = null;
                        InsertAccessibilityService.resumeTracking();
                        if (ui == Ui.COLLAPSED) snapToEdge();
                        return true;
                    }
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    onTap(e.getX());
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    animatePress(1f, 220);
                    main.removeCallbacks(longPressRunnable);
                    pendingSnapshot = null;
                    InsertAccessibilityService.resumeTracking();
                    if (moved && ui == Ui.COLLAPSED) snapToEdge();
                    return true;
                default:
                    return false;
            }
        }

        private void snapToEdge() {
            edgeRight = params.x + params.width / 2 >= screenWidth() / 2;
            tabYDp = Math.round(params.y / getResources().getDisplayMetrics().density);
            ThemePrefs.setTabPosition(OverlayService.this, edgeRight, tabYDp);
            applyUi(true);
        }
    }

    // ---------- recording ----------

    private final Runnable recordingTick = new Runnable() {
        private long nextFieldCheck;
        @Override
        public void run() {
            if (ui != Ui.RECORDING) return;
            long now = SystemClock.elapsedRealtime();
            if (liveBegan && now >= nextFieldCheck) {
                nextFieldCheck = now + 250;
                InsertAccessibilityService.checkForClear(false);
            }
            int secs = (int) ((SystemClock.elapsedRealtime() - recordStartMs) / 1000);
            if (view != null) view.tickRecording(level, secs);
            if (secs >= MAX_SECONDS || (voiceGate!=null && voiceGate.noiseTimeout(now,lastVoiceMs,lastTextMs))) {
                stopRecordingAndTranscribe();
                return;
            }
            main.postDelayed(this, TICK_MS);
        }
    };

    private final Runnable transcribingTick = new Runnable() {
        @Override
        public void run() {
            if (ui != Ui.TRANSCRIBING) return;
            if (view != null) view.tickTranscribing();
            main.postDelayed(this, TRANSCRIBE_TICK_MS);
        }
    };

    private final Runnable engineTimeout = () -> {
        if (ui == Ui.TRANSCRIBING) {
            destroyEngine();
            if (finalizeWithLastPartial()) {
                toast(strings.inserted());
                showDoneThenCollapse();
            } else {
                InsertAccessibilityService.cancelLive();
                liveBegan = false;
                toast(strings.tooSlow());
                collapse();
            }
        }
    };

    /** Engine failed/timed out but live partials exist: keep the best text. */
    private boolean finalizeWithLastPartial() {
        if (!liveBegan || lastPartial.isEmpty()) return false;
        boolean ok = InsertAccessibilityService.finishLive(lastPartial);
        liveBegan = false;
        return ok;
    }

    private String startScript() {
        java.util.Map<String,Object> options = new java.util.HashMap<>();
        options.put("autoStop",ThemePrefs.autoStopEnabled(this));
        options.put("stopCommand",ThemePrefs.autoStopCommand(this));
        options.put("voiceEdits",ThemePrefs.voiceEdits(this));
        options.put("spokenNumbers",ThemePrefs.spokenNumbers(this));
        options.put("elongated",ThemePrefs.elongatedFix(this));
        options.put("englishTerms",ThemePrefs.englishTerms(this));
        options.put("englishTermsCustom",ThemePrefs.englishTermsCustom(this));
        if ("auto".equals(engineLang)) {
            java.util.List<String> codes = new java.util.ArrayList<>();
            for (LanguagePacks pack : LanguagePacks.all(this)) if (pack.installed()) codes.addAll(pack.languages);
            options.put("languages",codes);
        }
        return "window.startStream(" + messageId + "," + new org.json.JSONObject(options) + ")";
    }

    /**
     * Auto-stop: a partial ending in the command arms a short confirm
     * pause; if no further speech arrives, recording stops by itself.
     * The pause avoids firing mid-phrase («تمام شد…») when a partial
     * momentarily ends at «تمام».
     */
    private final Runnable autoStopRunnable = new Runnable() {
        @Override public void run() {
            if (ui != Ui.RECORDING || !ThemePrefs.autoStopEnabled(OverlayService.this)) return;
            if (liveBegan) InsertAccessibilityService.checkForClear(false);
            long wait = stopGate.remaining(ThemePrefs.autoStopCommand(OverlayService.this),
                    SystemClock.elapsedRealtime(), lastVoiceMs);
            if (wait < 0) return;
            if (wait > 0) main.postDelayed(this, wait);
            else stopRecordingAndTranscribe();
        }
    };

    private void checkAutoStopPartial(String clean) {
        if (ui != Ui.RECORDING) return;
        main.removeCallbacks(autoStopRunnable);
        String command = ThemePrefs.autoStopEnabled(this) ? ThemePrefs.autoStopCommand(this) : "";
        long now = SystemClock.elapsedRealtime();
        SpeechText.StopResult result = stopGate.offer(clean, command, now);
        if (result.triggered) main.postDelayed(autoStopRunnable, stopGate.remaining(command, now, lastVoiceMs));
    }

    private void startRecording() {
        main.removeCallbacks(autoCollapse);
        // Intent first: the touch-down snapshot (cursor parked back /
        // text selected) was frozen before the tap could disturb the
        // field. Only if it is missing/stale capture now — still
        // before the engine window is created below, which is itself
        // a focus disturbance. Everything after this may collapse the
        // live selection; beginLive honours the frozen snapshot.
        if (pendingSnapshot != null
                && SystemClock.elapsedRealtime() - pendingSnapshotAtMs <= 3000) {
            snapshotStart = pendingSnapshot;
        } else {
            InsertAccessibilityService.suspendTracking(2500);
            snapshotStart = InsertAccessibilityService.captureDictationSnapshot();
        }
        pendingSnapshot = null;
        snapshotFinish = null;
        modelLang = ThemePrefs.modelLang(this); // model for this recording
        insertMode = ThemePrefs.insertMode(this); // insertion mode, per recording
        // Engine next: on a cold start the model loads in parallel with
        // everything below; warm/preloaded it is already ready.
        ensureEngine();
        cancelEngineRelease();
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuf <= 0) {
            toast(strings.micUnavailable());
            collapse();
            return;
        }
        try {
            recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    Math.min(Math.max(minBuf * 2, LiveTyping.CHUNK_SAMPLES * 16), 32768));
        } catch (SecurityException e) {
            toast(strings.micNotGranted());
            collapse();
            return;
        }
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            toast(strings.micFailed());
            recorder.release();
            recorder = null;
            collapse();
            return;
        }

        // Begin live insertion into the frozen field/selection
        // (provisional text replaces only the dictated region).
        continued = false;
        messageStartSamples = 0;
        liveBegan = InsertAccessibilityService.beginLive(snapshotStart, insertMode,
                ThemePrefs.continuous(this) ? this::nextMessage : null);
        stopGate.reset();
        lastTextMs = lastVoiceMs = 0;
        main.removeCallbacks(autoStopRunnable);
        lastPartial = "";
        partialCoalescer.reset();
        main.removeCallbacks(flushPartialRunnable);
        firstPartialLogged = false;

        // Begin the streaming session now (warm engine: immediate; cold:
        // JS queues it until the model is ready, chunks buffer in order).
        beginStream();

        totalSamples = 0;
        level = 0f;
        voiceGate = new LiveTyping.VoiceGate();
        heldChunks.clear();
        synchronized (pendingChunks) {
            pendingChunks.clear();
            drainScheduled = false;
        }
        recording = true;
        recorder.startRecording();
        recordStartMs = SystemClock.elapsedRealtime();
        ui = Ui.RECORDING;
        if (view != null) view.resetTimer();
        applyUi(true);
        main.removeCallbacks(recordingTick);
        main.post(recordingTick);
        Log.i(PERF_TAG, "record start engineReady=" + engineReady
                + " pageReady=" + enginePageReady);

        final AudioRecord rec = recorder;
        recordThread = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
            // 512 samples = 32 ms per read; each read streams at once.
            short[] buf = new short[LiveTyping.CHUNK_SAMPLES];
            while (recording) {
                final int chunkMessage = messageId;
                int n = rec.read(buf, 0, buf.length);
                if (n <= 0) continue;
                float rms = LiveTyping.rms(buf, n);
                String encoded = LiveTyping.encodePcm16Base64(buf, n);
                synchronized (pendingChunks) {
                if (chunkMessage != messageId || rec != recorder) continue;
                // Only a volatile write here; the 20 fps UI tick reads it.
                level = Math.min(1f, rms * 4.5f);
                totalSamples += n;
                // PCM16 + base64 on this thread, never the UI thread.
                long chunkMs = Math.max(1, n * 1000L / SAMPLE_RATE);
                if (voiceGate.feed(rms, chunkMs)) {
                    // Onset (or max hold): flush held leading audio in
                    // order, then this chunk. Nothing is dropped.
                    String held;
                    while ((held = heldChunks.poll()) != null) {
                        enqueueChunk(held);
                    }
                    enqueueChunk(encoded);
                } else {
                    heldChunks.add(encoded);
                }
                if (voiceGate.voiced()) lastVoiceMs = SystemClock.elapsedRealtime();
                if (voiceGate.pollEndpoint()) {
                    // Speech -> silence: typing catches up at the pause.
                    main.post(() -> { if (chunkMessage == messageId) flushPendingPartial(); });
                }
                }
            }
        }, "floating-mic-recorder");
        recordThread.start();
    }

    // Keep AudioRecord running. Reset only the decoder session and the pending
    // text for the sent message. Old bridge callbacks are fenced by messageId.
    private void nextMessage() {
        if (ui != Ui.RECORDING || !recording) return;
        continued = true;
        main.removeCallbacks(flushPartialRunnable);
        main.removeCallbacks(autoStopRunnable);
        partialCoalescer.reset();
        stopGate.reset();
        lastPartial = "";
        snapshotStart = snapshotFinish = null;
        synchronized (pendingChunks) {
            heldChunks.clear();
            pendingChunks.clear();
            streamQueue.clear();
            voiceGate = new LiveTyping.VoiceGate();
            lastTextMs = lastVoiceMs = 0;
            messageStartSamples = totalSamples;
            beginStream();
        }
        recordStartMs = SystemClock.elapsedRealtime();
        if (view != null) view.resetTimer();
    }

    private void stopRecordingThread() {
        recording = false;
        AudioRecord rec = recorder;
        recorder = null;
        if (rec != null) {
            try { rec.stop(); } catch (Exception ignored) {}
        }
        if (recordThread != null) {
            try { recordThread.join(500); } catch (InterruptedException ignored) {}
            recordThread = null;
        }
        if (rec != null) {
            try { rec.release(); } catch (Exception ignored) {}
        }
    }

    private void cancelRecording() {
        stopGate.reset();
        main.removeCallbacks(autoStopRunnable);
        main.removeCallbacks(recordingTick);
        stopRecordingThread();
        heldChunks.clear();
        synchronized (pendingChunks) {
            pendingChunks.clear();
            drainScheduled = false;
        }
        main.removeCallbacks(flushPartialRunnable);
        partialCoalescer.reset();
        InsertAccessibilityService.cancelLive(); // remove provisional text
        liveBegan = false;
        cancelEngineStream(); // drop session, keep the model warm
        scheduleEngineRelease(LiveTyping.WARM_MS);
        toast(strings.cancelled());
        collapse();
    }

    private void stopRecordingAndTranscribe() {
        if (liveBegan) InsertAccessibilityService.checkForClear(true);
        stopGate.reset();
        main.removeCallbacks(autoStopRunnable);
        main.removeCallbacks(recordingTick);
        stopRecordingThread();
        // Flush held/pending audio in order, then snapshot the field again.
        String held;
        while ((held = heldChunks.poll()) != null) enqueueChunk(held);
        flushPendingChunks();
        snapshotFinish = InsertAccessibilityService.captureSnapshot();

        if (totalSamples - messageStartSamples < SAMPLE_RATE / 4) { // < 0.25s
            InsertAccessibilityService.cancelLive();
            liveBegan = false;
            cancelEngineStream();
            scheduleEngineRelease(LiveTyping.WARM_MS);
            if (!continued) toast(strings.noAudio());
            collapse();
            return;
        }
        if (engineError != null) {
            String err = engineError;
            destroyEngine(); // broken engine: do not keep it warm
            if (finalizeWithLastPartial()) {
                toast(strings.inserted());
                showDoneThenCollapse();
            } else {
                InsertAccessibilityService.cancelLive();
                liveBegan = false;
                toast(strings.engineNotReady(err));
                collapse();
            }
            return;
        }
        ui = Ui.TRANSCRIBING;
        applyUi(true);
        main.removeCallbacks(transcribingTick);
        main.post(transcribingTick);
        main.removeCallbacks(engineTimeout);
        main.postDelayed(engineTimeout, ENGINE_TIMEOUT_MS);
        finishEngineTranscribe();
    }

    /** Ask JS to finalize; queued if engine.html has not loaded yet. */
    private void finishEngineTranscribe() {
        if (webView == null) return;
        if (!enginePageReady) {
            finishPending = true;
            return;
        }
        webView.evaluateJavascript("window.finishTranscribe()", null);
    }

    /**
     * One encoded chunk towards the engine. Called from the recorder
     * thread (and once on stop): queues the chunk and, if no drain is
     * already scheduled, posts ONE main-thread drain that sends every
     * queued chunk as a single pushPcm16Batch evaluateJavascript call.
     * Normally that is one chunk per 32 ms; if the main thread or a JS
     * decode burst falls behind, calls coalesce instead of piling up.
     */
    private void enqueueChunk(String encoded) {
        synchronized (pendingChunks) {
            pendingChunks.add(encoded);
            if (drainScheduled) return;
            drainScheduled = true;
        }
        main.post(this::flushPendingChunks);
    }

    /** Send all queued chunks to JS now (main thread). */
    private void flushPendingChunks() {
        java.util.List<String> batch;
        synchronized (pendingChunks) {
            drainScheduled = false;
            if (pendingChunks.isEmpty()) return;
            batch = new java.util.ArrayList<>(pendingChunks);
            pendingChunks.clear();
        }
        if (webView == null) return;
        if (!enginePageReady || !streamActive) {
            streamQueue.addAll(batch); // flushed in order at beginStream
            return;
        }
        StringBuilder js = new StringBuilder("window.pushPcm16Batch([");
        for (int i = 0; i < batch.size(); i++) {
            if (i > 0) js.append(',');
            js.append('\'').append(batch.get(i)).append('\'');
        }
        js.append("])");
        webView.evaluateJavascript(js.toString(), null);
    }

    /** Start a fresh streaming session on the (possibly warm) engine. */
    private void beginStream() {
        messageId++;
        streamActive = true;
        finishPending = false;
        if (webView != null && enginePageReady) {
            webView.evaluateJavascript(startScript(), null);
            flushStreamQueue();
        }
        // Page not loaded yet: onPageFinished starts the stream and
        // flushes streamQueue in order.
    }

    private void flushStreamQueue() {
        if (webView == null || streamQueue.isEmpty()) return;
        java.util.List<String> batch = new java.util.ArrayList<>(streamQueue);
        streamQueue.clear();
        StringBuilder js = new StringBuilder("window.pushPcm16Batch([");
        for (int i = 0; i < batch.size(); i++) {
            if (i > 0) js.append(',');
            js.append('\'').append(batch.get(i)).append('\'');
        }
        js.append("])");
        webView.evaluateJavascript(js.toString(), null);
    }

    /** Drop the current session but keep the loaded model warm. */
    private void cancelEngineStream() {
        streamActive = false;
        finishPending = false;
        streamQueue.clear();
        if (webView != null && enginePageReady) {
            webView.evaluateJavascript("window.cancelStream()", null);
        }
    }

    // ---------- engine WebView (lazy create, warm keep, timed destroy) ----------

    /**
     * Ensure an engine WebView exists for the current dictation language.
     * Warm engine (same language): reused as-is, model already loaded.
     * Otherwise created now; the model loads in parallel with speaking.
     */
    private void ensureEngine() {
        if (webView != null) {
            if (modelLang.equals(engineLang) && engineError == null) return;
            destroyEngine(); // wrong language or broken: recreate below
        }
        engineReady = false;
        enginePageReady = false;
        streamActive = false;
        finishPending = false;
        streamQueue.clear();
        engineError = null;
        engineLang = modelLang;
        final LanguagePacks pack = LanguagePacks.find(this, engineLang);
        engineCreateMs = SystemClock.elapsedRealtime();
        final int generation = ++engineGeneration;

        webView = new WebView(this);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setBlockNetworkLoads(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        // APK updates replace dictation/engine JS at the same asset URLs.
        // Never reuse a previous version's WebView cache after an upgrade.
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        webView.clearCache(true);
        webView.addJavascriptInterface(new EngineBridge(generation), "Android");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (ENGINE_HOST.equals(uri.getHost())) {
                    String name = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
                    if (name.isEmpty()) name = "engine.html";
                    if (!name.matches("[A-Za-z0-9._-]+")) return new WebResourceResponse("text/plain", "utf-8", null);
                    try {
                        LanguagePacks selected = pack;
                        if ("selected.tzf".equals(name) && pack != null && pack.id.equals("tinylid"))
                            selected = LanguagePacks.find(OverlayService.this,uri.getQueryParameter("lang"));
                        InputStream in = "selected.tzf".equals(name) && selected != null
                                ? selected.open() : getAssets().open(name);
                        String mime = "application/octet-stream";
                        String encoding = null;
                        if (name.endsWith(".html")) { mime = "text/html"; encoding = "utf-8"; }
                        else if (name.endsWith(".wasm")) mime = "application/wasm";
                        else if (name.endsWith(".js")) { mime = "text/javascript"; encoding = "utf-8"; }
                        WebResourceResponse response = new WebResourceResponse(mime, encoding, in);
                        Map<String, String> noCache = new HashMap<>();
                        noCache.put("Cache-Control", "no-store, no-cache, must-revalidate");
                        noCache.put("Pragma", "no-cache");
                        response.setResponseHeaders(noCache);
                        return response;
                    } catch (Exception e) {
                        return new WebResourceResponse("text/plain", "utf-8", null);
                    }
                }
                return new WebResourceResponse("text/plain", "utf-8", null);
            }

            public void onPageFinished(WebView v, String url) {
                if (generation != engineGeneration) return;
                enginePageReady = true;
                Log.i(PERF_TAG, "engine page ready in "
                        + (SystemClock.elapsedRealtime() - engineCreateMs) + "ms");
                if (streamActive) {
                    // Recording already started: begin the session (JS
                    // replays buffered audio once the model is ready),
                    // flush queued chunks in order.
                    v.evaluateJavascript(startScript(), null);
                    flushStreamQueue();
                    if (finishPending) {
                        finishPending = false;
                        v.evaluateJavascript("window.finishTranscribe()", null);
                    }
                }
                // Preload only: model keeps loading; startStream is sent
                // by beginStream() when recording actually starts.
            }
        });

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = 0;
        p.y = 0;
        webView.setAlpha(0.01f);
        wm.addView(webView, p);
        String assetVersion = "0";
        try { assetVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception ignored) { }
        webView.loadUrl("https://" + ENGINE_HOST + "/engine.html?lang=" + Uri.encode(engineLang)
                + "&v=" + Uri.encode(assetVersion));
    }

    private final Runnable engineReleaseRunnable = () -> {
        if (ui == Ui.RECORDING || ui == Ui.TRANSCRIBING) return;
        Log.i(PERF_TAG, "engine warm window expired, destroying");
        destroyEngine();
    };

    /** Keep the engine warm at least {@code delayMs} from now. */
    private void scheduleEngineRelease(long delayMs) {
        if (webView == null) return;
        long at = SystemClock.elapsedRealtime() + delayMs;
        if (at <= engineReleaseAtMs) return; // existing window is longer
        engineReleaseAtMs = at;
        main.removeCallbacks(engineReleaseRunnable);
        main.postDelayed(engineReleaseRunnable, delayMs);
    }

    private void cancelEngineRelease() {
        engineReleaseAtMs = 0;
        main.removeCallbacks(engineReleaseRunnable);
    }

    /** Unload the model: tear the WebView down so nothing stays resident while idle. */
    private void destroyEngine() {
        engineGeneration++; // stale bridge callbacks from this engine are ignored
        engineReady = false;
        enginePageReady = false;
        streamActive = false;
        finishPending = false;
        engineLang = null;
        streamQueue.clear();
        engineError = null;
        cancelEngineRelease();
        main.removeCallbacks(engineTimeout);
        if (webView != null) {
            WebView wv = webView;
            webView = null;
            try { wm.removeView(wv); } catch (Exception ignored) {}
            try {
                wv.stopLoading();
                wv.loadUrl("about:blank");
                wv.removeJavascriptInterface("Android");
                wv.destroy();
            } catch (Exception ignored) {}
        }
    }

    // ---------- partial coalescing (trailing edge, stable-prefix fast) ----------

    private final Runnable flushPartialRunnable = this::flushPendingPartial;

    /** Write the coalescer's pending partial to the field, if any. */
    private void flushPendingPartial() {
        main.removeCallbacks(flushPartialRunnable);
        if (!partialCoalescer.hasPending()) return;
        if (ui != Ui.RECORDING && ui != Ui.TRANSCRIBING) return;
        String text = partialCoalescer.takePending();
        int committedLen = partialCoalescer.pendingCommittedLen;
        writePartial(text, committedLen);
    }

    private void writePartial(String clean, int committedLen) {
        lastPartial = clean;
        partialCoalescer.markFlushed(clean, committedLen,
                SystemClock.elapsedRealtime());
        if (!firstPartialLogged) {
            firstPartialLogged = true;
            Log.i(PERF_TAG, "first partial after "
                    + (SystemClock.elapsedRealtime() - recordStartMs)
                    + "ms engineReady=" + engineReady);
        }
        if (liveBegan) {
            // Provisional text in place; emoji + punctuation commands
            // apply live too («سه تا قلب» -> ❤️❤️❤️, «علامت سوال» -> ؟
            // as soon as heard). Tone waits for the final text.
            // Apply the selected mode on the first visible hypothesis. Cancel
            // and empty final results still restore the original selection.
            InsertAccessibilityService.updateLive(clean, !clean.isEmpty());
        }
    }

    private class EngineBridge {
        private final int generation;

        EngineBridge(int generation) {
            this.generation = generation;
        }

        private boolean stale() {
            return generation != engineGeneration;
        }

        @JavascriptInterface
        public void onReady(long loadMs) {
            main.post(() -> {
                if (stale()) return;
                engineReady = true;
                engineError = null;
                Log.i(PERF_TAG, "model ready loadMs=" + loadMs
                        + " sinceCreateMs="
                        + (SystemClock.elapsedRealtime() - engineCreateMs));
                // JS starts the session itself once ready (wantStream);
                // partials start arriving via onPartial. No toast.
            });
        }

        @JavascriptInterface
        public void onEndpoint(int id) {
            main.post(() -> {
                if (!stale() && id==messageId && ui==Ui.RECORDING) flushPendingPartial();
            });
        }

        @JavascriptInterface
        public void onPartial(String raw, String clean, int committedLen, int id, boolean paused) {
            main.post(() -> {
                if (stale() || id != messageId) return;
                if (ui != Ui.RECORDING && ui != Ui.TRANSCRIBING) return;
                checkAutoStopPartial(raw);
                long now = SystemClock.elapsedRealtime();
                lastTextMs = paused || clean.isEmpty() ? 0 : now;
                // Coalesce field writes (<=1 per PARTIAL_MIN_INTERVAL_MS,
                // trailing edge kept); a grown committed/stable prefix
                // flushes immediately.
                int action = partialCoalescer.offer(clean, committedLen, now);
                if (action == LiveTyping.PartialCoalescer.FLUSH_NOW) {
                    main.removeCallbacks(flushPartialRunnable);
                    String text = partialCoalescer.takePending();
                    writePartial(text != null ? text : clean, committedLen);
                } else if (action == LiveTyping.PartialCoalescer.SCHEDULE) {
                    main.removeCallbacks(flushPartialRunnable);
                    main.postDelayed(flushPartialRunnable,
                            partialCoalescer.scheduleDelayMs(now));
                }
                // DROP: duplicate of what is already shown.
            });
        }

        @JavascriptInterface
        public void onResult(String text, int id) {
            main.post(() -> {
                if (stale() || id != messageId || ui != Ui.TRANSCRIBING) return;
                // Keep the loaded model warm for the next dictation;
                // destroyed when the warm window expires.
                streamActive = false;
                scheduleEngineRelease(LiveTyping.WARM_MS);
                main.removeCallbacks(engineTimeout);
                main.removeCallbacks(flushPartialRunnable);
                partialCoalescer.reset();
                String t = text;
                if (t.isEmpty()) {
                    if (liveBegan) InsertAccessibilityService.finishLive("");
                    liveBegan = false;
                    if (!continued) toast(strings.noText());
                    collapse();
                    return;
                }
                boolean startedLive = liveBegan;
                boolean inserted = false;
                if (liveBegan) {
                    // Correct the provisional region in place with the final.
                    inserted = InsertAccessibilityService.finishLive(t);
                }
                liveBegan = false;
                if (!startedLive && !continued
                        && (snapshotStart != null || snapshotFinish != null)) {
                    // Live never began (no field at tap time): the
                    // one-shot insert still honours the snapshot
                    // cursor/selection instead of appending. The old
                    // same-field + identical-text gate refused exactly
                    // the cases where the field had changed meanwhile.
                    inserted = InsertAccessibilityService.tryInsert(
                            t, snapshotStart, snapshotFinish, insertMode);
                }
                boolean copy = ThemePrefs.copyClipboard(OverlayService.this);
                if (copy) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("floating-mic", t));
                }
                if (inserted) {
                    toast(strings.inserted());
                } else if (copy) {
                    toast(strings.copied());
                } else {
                    toast(strings.noFieldNoCopy());
                }
                showDoneThenCollapse();
            });
        }

        @JavascriptInterface
        public void onError(String message, int id) {
            main.post(() -> {
                if (stale() || (id != -1 && id != messageId)) return;
                if (ui == Ui.TRANSCRIBING) {
                    destroyEngine();
                    if (finalizeWithLastPartial()) {
                        toast(strings.inserted());
                        showDoneThenCollapse();
                    } else {
                        InsertAccessibilityService.cancelLive();
                        liveBegan = false;
                        toast(strings.engineError(message));
                        collapse();
                    }
                } else if (ui == Ui.RECORDING) {
                    // Load failed while still recording; reported when user stops.
                    engineError = message;
                } else {
                    // Preload/warm engine failed: drop it so the next
                    // expand/record recreates from scratch.
                    destroyEngine();
                }
            });
        }
    }

    private void toast(String msg) {
        main.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }
}

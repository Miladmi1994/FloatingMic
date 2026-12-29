package ir.milad.floatingmic;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * The floating control, drawn in code. Two themes:
 *   THEME_EDGE   (4): black/white tab hugging the screen edge; recording
 *                     expands it to a pill with a pulsing red dot + timer.
 *   THEME_ISLAND (2): idle is the same thin edge tab; recording expands to
 *                     a dynamic-island capsule at the top with a live
 *                     waveform + timer + stop.
 *
 * Logo mark (shared with the launcher icon): a mic capsule flanked by
 * waveform bars, with one emerald "floating" dot — original artwork.
 *
 * Battery contract: this view owns NO animation loop, NO Choreographer and
 * NO timer. Collapsed/idle it draws exactly once. Animations are driven
 * from outside only while they are visible: spring morph + press feedback
 * on interaction (OverlayService ValueAnimators, <0.5s), waveform/pulse
 * ticks at 20 fps while recording, processing arc while transcribing,
 * check draw-on for ~0.5s when done. Nothing runs when idle.
 */
public class FloatingMicView extends View {

    public static final int MODE_COLLAPSED = 0;
    public static final int MODE_EXPANDED_IDLE = 1;
    public static final int MODE_RECORDING = 2;
    public static final int MODE_TRANSCRIBING = 3;
    public static final int MODE_DONE = 4;

    private static final int BLACK = 0xFF11172D;
    private android.graphics.Shader capsule;
    private float capsuleHeight;
    private static final int WHITE = 0xFFF5F5F7;
    private static final int GREY = 0xFF9A9AA3;
    private static final int RED = 0xFFFF3B30;
    private static final int EMERALD = 0xFF34D399;
    private static final int BAR_COUNT = 16;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final float[] history = new float[BAR_COUNT];       // target levels
    private final float[] shown = new float[BAR_COUNT];         // smoothed levels

    private int theme = ThemePrefs.THEME_EDGE;
    private int mode = MODE_COLLAPSED;
    private boolean edgeRight = true;
    private boolean preview = false;
    private Strings strings = Strings.of("fa"); // capsule text language (UI lang)
    private int seconds = 0;
    private float level = 0f;
    private float pulsePhase = 0f;   // recording pulse, advanced by ticks only
    private float arcPhase = 0f;     // processing arc, advanced by ticks only
    private float morph = 1f;        // expand/collapse spring progress 0..1+
    private float pressScale = 1f;   // touch press feedback
    private float doneProgress = 1f; // check draw-on 0..1
    private boolean flatTab = false; // fully flat edge tab (square, flush)
    private float edgeOpacity = 0.80f; // edge-button opacity, default 80%
    private int edgeSize = ThemePrefs.EDGE_MEDIUM;

    public FloatingMicView(Context context) {
        super(context);
        for (int i = 0; i < BAR_COUNT; i++) history[i] = shown[i] = 0.12f;
    }

    // ---------- state (called by OverlayService / MainActivity preview) ----------

    public void setState(int theme, int mode, boolean edgeRight) {
        this.theme = theme;
        this.mode = mode;
        this.edgeRight = edgeRight;
        if (mode == MODE_RECORDING && seconds == 0) {
            for (int i = 0; i < BAR_COUNT; i++) history[i] = shown[i] = 0.12f;
            pulsePhase = 0f;
        }
        if (mode == MODE_TRANSCRIBING) arcPhase = 0f;
        invalidate();
    }

    /** Edge-button style from settings: flat tab, opacity, size. */
    public void setEdgeStyle(boolean flat, int opacityPercent, int size) {
        this.flatTab = flat;
        this.edgeOpacity = ThemePrefs.clampOpacity(opacityPercent) / 100f;
        this.edgeSize = size;
        invalidate();
    }

    /** Visual tab width (dp) for the chosen edge size. */
    float tabVisualWidthDp() {
        return edgeSize == ThemePrefs.EDGE_SMALL ? 10f
                : edgeSize == ThemePrefs.EDGE_LARGE ? 16f : 13f;
    }

    /** Capsule text language follows the app language, not the model. */
    public void setLanguage(boolean persian) {
        strings = Strings.of(persian ? "fa" : "en");
        invalidate();
    }

    /** Static miniature for the theme picker cards. Drawn once, never animated. */
    public void setPreview(int theme, boolean recording) {
        this.preview = true;
        this.theme = theme;
        this.mode = recording ? MODE_RECORDING : MODE_COLLAPSED;
        this.edgeRight = true;
        this.seconds = 7;
        this.pulsePhase = 0.45f;
        this.level = 0.7f;
        float[] demo = {0.25f, 0.5f, 0.85f, 0.45f, 0.95f, 0.6f, 0.35f, 0.75f,
                1f, 0.55f, 0.4f, 0.8f, 0.5f, 0.3f, 0.65f, 0.45f};
        System.arraycopy(demo, 0, history, 0, BAR_COUNT);
        System.arraycopy(demo, 0, shown, 0, BAR_COUNT);
        invalidate();
    }

    /** Spring morph progress from OverlayService's animator (interaction only). */
    public void setMorphProgress(float t) {
        morph = t;
        invalidate();
    }

    /** Press feedback scale from OverlayService's animator (touch only). */
    public void setPressScale(float s) {
        pressScale = s;
        invalidate();
    }

    /** Done-check draw-on progress (brief animator after transcription). */
    public void setDoneProgress(float t) {
        doneProgress = t;
        invalidate();
    }

    /** One 20 fps recording tick: smooth waveform toward target, pulse, redraw. */
    public void tickRecording(float level, int seconds) {
        this.level = level;
        this.seconds = seconds;
        pulsePhase += 0.05f;
        System.arraycopy(history, 1, history, 0, BAR_COUNT - 1);
        history[BAR_COUNT - 1] = Math.max(0.08f, Math.min(1f, level));
        // Exponential smoothing: bars glide instead of jumping per tick.
        for (int i = 0; i < BAR_COUNT; i++) {
            shown[i] += (history[i] - shown[i]) * 0.45f;
        }
        invalidate();
    }

    /** One 20 fps transcribing tick (processing arc). */
    public void tickTranscribing() {
        arcPhase += 0.05f;
        invalidate();
    }

    public void resetTimer() {
        seconds = 0;
    }

    /** In expanded-idle, the close (×) zone: inner end for edge theme, left end for island. */
    public boolean isCloseTap(float x) {
        if (mode != MODE_EXPANDED_IDLE) return false;
        float zone = dp(42);
        if (theme == ThemePrefs.THEME_ISLAND) return x < zone;
        return edgeRight ? x < zone : x > getWidth() - zone;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    // ---------- drawing ----------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Morph/press transform: scale about the anchor the control grows
        // from (screen edge, or top-centre for the island) + fade in.
        float m = Math.max(0f, Math.min(1.15f, morph));
        float scale = (0.90f + 0.10f * m) * pressScale;
        float alpha = Math.max(0f, Math.min(1f, morph));
        // Edge-button transparency (default 80%): applies to the collapsed
        // tab in both themes and to the whole edge-theme control; the
        // expanded island capsule stays solid for readability.
        if (mode == MODE_COLLAPSED || theme == ThemePrefs.THEME_EDGE) {
            alpha *= edgeOpacity;
        }
        boolean transformed = scale != 1f || alpha != 1f;
        if (preview) {
            // Scale the entire control, including the fixed-dp timer and stop button.
            float width = dp(theme == ThemePrefs.THEME_ISLAND ? 224 : 160);
            float height = dp(60);
            float fit = Math.min(w / width, h / height);
            int savePreview = canvas.saveLayerAlpha(0, 0, w, h, (int) (255 * alpha));
            canvas.translate((w - width * fit) / 2, (h - height * fit) / 2);
            canvas.scale(fit, fit);
            if (mode == MODE_COLLAPSED) drawCollapsedTab(canvas, width, height);
            else if (theme == ThemePrefs.THEME_ISLAND) drawIslandRecording(canvas, width, height);
            else drawEdgePill(canvas, width, height, true);
            canvas.restoreToCount(savePreview);
            return;
        }
        int save = -1;
        if (transformed) {
            float ax = theme == ThemePrefs.THEME_ISLAND && mode != MODE_COLLAPSED
                    ? w / 2f : (edgeRight ? w : 0f);
            float ay = theme == ThemePrefs.THEME_ISLAND && mode != MODE_COLLAPSED
                    ? 0f : h / 2f;
            save = canvas.saveLayerAlpha(0, 0, w, h, (int) (255 * alpha));
            canvas.scale(scale, scale, ax, ay);
        }

        switch (mode) {
            case MODE_COLLAPSED:
                drawCollapsedTab(canvas, w, h);
                break;
            case MODE_EXPANDED_IDLE:
                if (theme == ThemePrefs.THEME_ISLAND) drawIslandIdle(canvas, w, h);
                else drawEdgePill(canvas, w, h, false);
                break;
            case MODE_RECORDING:
                if (theme == ThemePrefs.THEME_ISLAND) drawIslandRecording(canvas, w, h);
                else drawEdgePill(canvas, w, h, true);
                break;
            case MODE_TRANSCRIBING:
                if (theme == ThemePrefs.THEME_ISLAND) drawIslandTranscribing(canvas, w, h);
                else drawEdgeTranscribing(canvas, w, h);
                break;
            case MODE_DONE:
                drawDone(canvas, w, h);
                break;
        }
        if (save >= 0) canvas.restoreToCount(save);
    }

    /** Thin tab flush with the screen edge: visual ~13dp inside a 24dp touch window. */
    private void drawCollapsedTab(Canvas canvas, float w, float h) {
        float tabW = preview ? dp(tabVisualWidthDp())
                : Math.min(dp(tabVisualWidthDp()), w);
        float tabH = preview ? dp(56) : h;
        float top = (h - tabH) / 2f;
        float left = edgeRight ? w - tabW : 0f;
        float r = flatTab ? 0f : dp(9); // flat mode: fully square, flush
        float[] radii = edgeRight
                ? new float[]{r, r, 0, 0, 0, 0, r, r}   // rounded on inner (left) side
                : new float[]{0, 0, r, r, r, r, 0, 0};
        path.reset();
        rect.set(left, top, left + tabW, top + tabH);
        path.addRoundRect(rect, radii, Path.Direction.CW);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(BLACK);
        paint.setAlpha(242);
        canvas.drawPath(path, paint);
        if (!flatTab) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(WHITE);
            paint.setAlpha(170);
            canvas.drawPath(path, paint);
        }

        // Logo mark centred in the tab (smaller/flatter in flat mode).
        float logoR = edgeSize == ThemePrefs.EDGE_LARGE ? dp(7.4f)
                : edgeSize == ThemePrefs.EDGE_SMALL ? dp(5f) : dp(6.2f);
        drawLogoMark(canvas, left + tabW / 2f, top + tabH / 2f, logoR, WHITE, BLACK);
    }

    /** Theme 4 expanded: black pill at the edge. Recording adds pulsing dot + timer + stop. */
    private void drawEdgePill(Canvas canvas, float w, float h, boolean recording) {
        float inset = dp(5);
        rect.set(inset, inset, w - inset, h - inset);
        drawCapsule(canvas, rect);
        float cy = h / 2f;

        if (!recording) {
            float closeX = edgeRight ? dp(26) : w - dp(26);
            float micX = edgeRight ? w - dp(30) : dp(30);
            drawClose(canvas, closeX, cy);
            drawCircleButton(canvas, micX, cy, dp(19), WHITE);
            drawLogoMark(canvas, micX, cy, dp(10.5f), BLACK, WHITE);
            return;
        }
        float stopX = edgeRight ? w - dp(30) : dp(30);
        float dotX = edgeRight ? dp(26) : w - dp(26);
        drawPulsingDot(canvas, dotX, cy);
        drawTimer(canvas, w / 2f, cy, WHITE);
        drawCircleButton(canvas, stopX, cy, dp(19), WHITE);
        drawStop(canvas, stopX, cy, RED);
    }

    private void drawEdgeTranscribing(Canvas canvas, float w, float h) {
        float inset = dp(5);
        rect.set(inset, inset, w - inset, h - inset);
        drawCapsule(canvas, rect);
        drawProcessingArc(canvas, w / 2f, h / 2f, dp(11));
    }

    /** Theme 2 expanded idle capsule: × + mic + hint. */
    private void drawIslandIdle(Canvas canvas, float w, float h) {
        float inset = dp(4);
        rect.set(inset, inset, w - inset, h - inset);
        drawCapsule(canvas, rect);
        float cy = h / 2f;
        drawClose(canvas, dp(28), cy);
        drawText(canvas, strings.tapToRecord(), w / 2f + dp(6), cy, GREY, 13f);
        drawCircleButton(canvas, w - dp(30), cy, dp(19), WHITE);
        drawLogoMark(canvas, w - dp(30), cy, dp(10.5f), BLACK, WHITE);
    }

    /** Theme 2 recording capsule: pulsing dot, live waveform, timer, stop. */
    private void drawIslandRecording(Canvas canvas, float w, float h) {
        float inset = dp(4);
        rect.set(inset, inset, w - inset, h - inset);
        drawCapsule(canvas, rect);
        float cy = h / 2f;
        drawPulsingDot(canvas, dp(26), cy);
        drawWaveform(canvas, dp(44), w - dp(104), cy);
        drawTimer(canvas, w - dp(72), cy, WHITE);
        drawCircleButton(canvas, w - dp(30), cy, dp(19), WHITE);
        drawStop(canvas, w - dp(30), cy, RED);
    }

    private void drawIslandTranscribing(Canvas canvas, float w, float h) {
        float inset = dp(4);
        rect.set(inset, inset, w - inset, h - inset);
        drawCapsule(canvas, rect);
        float cy = h / 2f;
        drawText(canvas, strings.transcribing(), w / 2f - dp(14), cy, WHITE, 13f);
        drawProcessingArc(canvas, w / 2f + dp(52), cy, dp(10));
    }

    private void drawDone(Canvas canvas, float w, float h) {
        float inset = theme == ThemePrefs.THEME_EDGE ? dp(5) : dp(4);
        rect.set(inset, inset, w - inset, h - inset);
        drawCapsule(canvas, rect);
        float cy = h / 2f, cx = w / 2f;
        float t = Math.max(0f, Math.min(1f, doneProgress));
        // Emerald ring sweeping in, then the check draws itself.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(2.4f));
        paint.setColor(EMERALD);
        paint.setAlpha(255);
        rect.set(cx - dp(15), cy - dp(15), cx + dp(15), cy + dp(15));
        canvas.drawArc(rect, -90f, 360f * Math.min(1f, t * 1.4f), false, paint);

        float checkT = Math.max(0f, Math.min(1f, (t - 0.25f) / 0.75f));
        if (checkT <= 0f) return;
        path.reset();
        path.moveTo(cx - dp(8), cy + dp(0.5f));
        path.lineTo(cx - dp(2.5f), cy + dp(6));
        path.lineTo(cx + dp(8.5f), cy - dp(6.5f));
        measure.setPath(path, false);
        Path partial = new Path();
        measure.getSegment(0, measure.getLength() * checkT, partial, true);
        paint.setStrokeWidth(dp(3));
        paint.setColor(WHITE);
        canvas.drawPath(partial, paint);
    }

    // ---------- primitives ----------

    private void drawCapsule(Canvas canvas, RectF r) {
        float radius = flatTab && theme == ThemePrefs.THEME_EDGE
                ? dp(6) : r.height() / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(BLACK);
        if (capsule == null || capsuleHeight != r.height()) {
            capsuleHeight = r.height();
            capsule = new android.graphics.LinearGradient(0, r.top, 0, r.bottom,
                    new int[]{0xFF454974, 0xFF181C39, 0xFF111832, 0xFF263558},
                    new float[]{0,.32f,.82f,1}, android.graphics.Shader.TileMode.CLAMP);
        }
        if (!flatTab || theme != ThemePrefs.THEME_EDGE) paint.setShader(capsule);
        paint.setAlpha(232);
        canvas.drawRoundRect(r, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(WHITE);
        paint.setAlpha(90);
        canvas.drawRoundRect(r, radius, radius, paint);
        if (flatTab && theme == ThemePrefs.THEME_EDGE) return; // no depth
        // Soft top highlight for depth.
        paint.setAlpha(46);
        paint.setStrokeWidth(dp(1.2f));
        rect.set(r.left + dp(3), r.top + dp(2.5f), r.right - dp(3), r.bottom - dp(2.5f));
        canvas.drawArc(rect, 195f, 150f, false, paint);
    }

    private void drawCircleButton(Canvas canvas, float cx, float cy, float r, int fill) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        paint.setAlpha(255);
        canvas.drawCircle(cx, cy, r, paint);
    }

    /** Recording dot: breathing scale + expanding halo ring + level swell. */
    private void drawPulsingDot(Canvas canvas, float cx, float cy) {
        float cycle = pulsePhase % 1.2f;
        float ringT = cycle / 1.2f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.6f));
        paint.setColor(RED);
        paint.setAlpha((int) (150 * (1f - ringT)));
        canvas.drawCircle(cx, cy, dp(6) + dp(9) * ringT, paint);

        float breathe = 1f + 0.16f * (float) Math.sin(pulsePhase * Math.PI * 2 / 1.2);
        float r = dp(5.5f) * breathe * (1f + 0.35f * Math.min(1f, level));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(RED);
        paint.setAlpha(255);
        canvas.drawCircle(cx, cy, r, paint);
    }

    private void drawStop(Canvas canvas, float cx, float cy, int color) {
        float s = dp(6);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setAlpha(255);
        rect.set(cx - s, cy - s, cx + s, cy + s);
        canvas.drawRoundRect(rect, dp(2.5f), dp(2.5f), paint);
    }

    private void drawClose(Canvas canvas, float cx, float cy) {
        float s = dp(6);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(2.2f));
        paint.setColor(GREY);
        paint.setAlpha(255);
        canvas.drawLine(cx - s, cy - s, cx + s, cy + s, paint);
        canvas.drawLine(cx + s, cy - s, cx - s, cy + s, paint);
    }

    /**
     * Original logo mark: mic capsule (with grille slits) flanked by two
     * waveform bars and one emerald floating dot. {@code r} ~ half-height;
     * {@code slit} is the background colour the slits are cut in.
     */
    private void drawLogoMark(Canvas canvas, float cx, float cy, float r,
                              int color, int slit) {
        // Side waveform bars.
        paint.setStyle(Paint.Style.FILL);
        float barW = Math.max(dp(1.6f), r * 0.30f);
        float[] barH = {r * 0.95f, r * 0.62f};
        float[] barX = {cx - r * 0.86f, cx + r * 0.86f};
        for (int i = 0; i < 2; i++) {
            paint.setColor(color);
            paint.setAlpha(i == 0 ? 140 : 200);
            rect.set(barX[i] - barW / 2f, cy - r * 0.30f - barH[i] / 2f,
                    barX[i] + barW / 2f, cy - r * 0.30f + barH[i] / 2f);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
        // Mic capsule.
        paint.setColor(color);
        paint.setAlpha(255);
        float capW = r * 0.68f;
        rect.set(cx - capW / 2f, cy - r, cx + capW / 2f, cy + r * 0.22f);
        canvas.drawRoundRect(rect, capW / 2f, capW / 2f, paint);
        // Grille slits cut into the capsule.
        paint.setColor(slit);
        float slitH = Math.max(dp(1.1f), r * 0.13f);
        for (int i = 0; i < 2; i++) {
            float sy = cy - r * 0.55f + i * r * 0.34f;
            rect.set(cx - capW * 0.30f, sy - slitH / 2f,
                    cx + capW * 0.30f, sy + slitH / 2f);
            canvas.drawRoundRect(rect, slitH / 2f, slitH / 2f, paint);
        }
        // Cradle + stem.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(dp(1.4f), r * 0.20f));
        paint.setColor(color);
        paint.setAlpha(255);
        float cradle = r * 0.62f;
        rect.set(cx - cradle, cy - r * 0.55f - cradle, cx + cradle, cy - r * 0.55f + cradle);
        canvas.drawArc(rect, 30f, 120f, false, paint);
        canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.80f, paint);
        canvas.drawLine(cx - r * 0.42f, cy + r * 0.80f, cx + r * 0.42f, cy + r * 0.80f, paint);
        // Emerald floating dot.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(EMERALD);
        paint.setAlpha(255);
        canvas.drawCircle(cx + r * 0.86f, cy - r * 0.98f, Math.max(dp(1.6f), r * 0.19f), paint);
    }

    private void drawWaveform(Canvas canvas, float left, float right, float cy) {
        float slot = (right - left) / BAR_COUNT;
        float barW = Math.max(dp(2.4f), slot * 0.52f);
        float maxH = dp(26);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < BAR_COUNT; i++) {
            // Bars grow in with a per-bar stagger during the spring morph.
            float grow = preview ? 1f
                    : Math.max(0f, Math.min(1f, morph * 1.5f - i * 0.03f));
            float v = shown[i] * grow;
            float bh = Math.max(barW, maxH * v);
            float x = left + slot * i + slot / 2f;
            paint.setColor(shown[i] > 0.85f ? 0xFF81F1FF : 0xFFD8CCFF);
            paint.setAlpha(130 + (int) (125 * Math.min(1f, v)));
            rect.set(x - barW / 2f, cy - bh / 2f, x + barW / 2f, cy + bh / 2f);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
    }

    /** Processing arc: rotating, sweep breathing with a sine ease. */
    private void drawProcessingArc(Canvas canvas, float cx, float cy, float r) {
        float rot = (arcPhase * 300f) % 360f;
        float sweep = 80f + 70f * (0.5f + 0.5f * (float) Math.sin(arcPhase * Math.PI * 2));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(3));
        paint.setColor(WHITE);
        paint.setAlpha(70);
        rect.set(cx - r, cy - r, cx + r, cy + r);
        canvas.drawArc(rect, 0f, 360f, false, paint);
        paint.setColor(EMERALD);
        paint.setAlpha(255);
        canvas.drawArc(rect, rot - 90f, sweep, false, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(WHITE);
        canvas.drawCircle(cx, cy, dp(2.2f), paint);
    }

    private void drawTimer(Canvas canvas, float cx, float cy, int color) {
        String t = String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
        drawText(canvas, t, cx, cy, color, 15f);
    }

    private void drawText(Canvas canvas, String s, float cx, float cy, int color, float sp) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setAlpha(255);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(Math.min(dp(sp * 1.12f), sp * getResources().getDisplayMetrics().scaledDensity));
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = paint.getFontMetrics();
        canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, paint);
    }

}

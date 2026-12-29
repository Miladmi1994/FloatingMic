package ir.milad.floatingmic;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * Material 3 segmented button (two or three options): a tonal track with a
 * raised selected segment that slides between options on a spring.
 * Drawn in code — no Material Components library in this app.
 *
 * Option 0 sits at the start edge (right in RTL, left in LTR), like
 * Google's own segmented buttons. The slide animator exists only for
 * the ~350 ms after a tap; nothing animates while idle.
 */
final class SegmentedControl extends View {

    interface Listener {
        void onSelected(int index);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private String[] labels = {"", ""};
    private int selected = 0;
    private float slide = 0f; // 0 = option 0, 1 = option 1 (spring-animated)
    private boolean rtl = true;
    private int trackColor, indicatorColor, selectedTextColor, textColor, outlineColor;
    private Listener listener;
    private ValueAnimator animator;

    SegmentedControl(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    void configure(String first, String second, int selectedIndex, boolean rtl,
                   int track, int indicator, int selectedText, int text, int outline,
                   Listener listener) {
        configure(new String[]{first, second}, selectedIndex, rtl,
                track, indicator, selectedText, text, outline, listener);
    }

    void configure(String[] options, int selectedIndex, boolean rtl,
                   int track, int indicator, int selectedText, int text, int outline,
                   Listener listener) {
        labels = options;
        selected = selectedIndex;
        slide = selectedIndex;
        this.rtl = rtl;
        trackColor = track;
        indicatorColor = indicator;
        selectedTextColor = selectedText;
        textColor = text;
        outlineColor = outline;
        this.listener = listener;
        setContentDescription(labels[selected]);
        invalidate();
    }

    int selectedIndex() {
        return selected;
    }

    /** Select with the spring slide; notifies the listener. */
    void select(int index, boolean notify) {
        if (index == selected) return;
        selected = index;
        setContentDescription(labels[selected]);
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(slide, index);
        animator.setDuration(380);
        animator.setInterpolator(t -> SpringCurve.SOFT.value(t));
        animator.addUpdateListener(a -> {
            slide = (Float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
        if (notify && listener != null) listener.onSelected(index);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int n = Math.max(1, labels.length);
            int slot = Math.max(0, Math.min(n - 1,
                    (int) (e.getX() / (getWidth() / (float) n))));
            int index = rtl ? (n - 1 - slot) : slot;
            super.performClick();
            select(index, true);
            return true;
        }
        return e.getAction() == MotionEvent.ACTION_DOWN || super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        select((selected + 1) % labels.length, true);
        return true;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float radius = dp(15);

        // Track.
        rect.set(0, 0, w, h);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackColor);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(outlineColor);
        canvas.drawRoundRect(rect, radius, radius, paint);

        // Sliding indicator (inset 3dp, spring position).
        float segW = w / Math.max(1, labels.length);
        float inset = dp(3);
        float pos = rtl ? (labels.length - 1f - slide) : slide; // physical slot
        float left = pos * segW + inset;
        rect.set(left, inset, left + segW - inset * 2, h - inset);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(indicatorColor);
        float ir = dp(12);
        canvas.drawRoundRect(rect, ir, ir, paint);

        // Labels; the selected one rides the indicator's colour.
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize((labels.length > 2 ? 13f : 14f) * getResources().getDisplayMetrics().scaledDensity);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        float widest = 1;
        for (String label : labels) widest = Math.max(widest, paint.measureText(label));
        paint.setTextSize(paint.getTextSize() * Math.max(0, Math.min(1f, (segW - dp(14)) / widest)));
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = h / 2f - (fm.ascent + fm.descent) / 2f;
        for (int i = 0; i < labels.length; i++) {
            float slot = rtl ? labels.length - 1 - i : i;
            float cx = slot * segW + segW / 2f;
            boolean on = i == selected;
            paint.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            paint.setColor(on ? selectedTextColor : textColor);
            canvas.drawText(labels[i], cx, baseline, paint);
        }
    }
}

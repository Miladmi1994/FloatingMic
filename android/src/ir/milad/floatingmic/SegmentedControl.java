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
    private final Paint.FontMetrics metrics = new Paint.FontMetrics();
    private final Typeface regular, bold;
    private boolean navigation;

    SegmentedControl(Context context) {
        super(context);
        regular = getResources().getFont(R.font.vazirmatn);
        bold = Typeface.create(regular, Typeface.BOLD);
        setClickable(true);
        setFocusable(true);
    }

    void asNavigation() { navigation = true; }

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
        animator.setDuration(420);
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
        float radius = h/2;

        // Track.
        rect.set(dp(.5f), dp(.5f), w-dp(.5f), h-dp(.5f));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackColor);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(outlineColor);
        canvas.drawRoundRect(rect, radius, radius, paint);

        // Sliding indicator (inset 3dp, spring position).
        float segW = w / Math.max(1, labels.length);
        float inset = dp(navigation ? 5 : 3);
        float pos = rtl ? (labels.length - 1f - slide) : slide; // physical slot
        float left = pos * segW + inset;
        float stretch = Math.min(1, Math.abs(slide-selected)) * dp(7);
        rect.set(Math.max(inset,left-stretch), inset, Math.min(w-inset,left+segW-inset*2+stretch), h-inset);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(indicatorColor);
        float ir = rect.height()/2;
        canvas.drawRoundRect(rect, ir, ir, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0x60FFFFFF);
        canvas.drawRoundRect(rect,ir,ir,paint);
        paint.setStyle(Paint.Style.FILL);

        // Labels; the selected one rides the indicator's colour.
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(Math.min((navigation ? 12f : 14f) * getResources().getDisplayMetrics().scaledDensity,
                navigation ? dp(16) : h * .46f));
        paint.setTypeface(bold);
        float widest = 1;
        for (String label : labels) widest = Math.max(widest, paint.measureText(label));
        paint.setTextSize(paint.getTextSize() * Math.max(0, Math.min(1f, (segW - dp(14)) / widest)));
        paint.getFontMetrics(metrics);
        float baseline = h / 2f - (metrics.ascent + metrics.descent) / 2f + (navigation ? dp(11) : 0);
        for (int i = 0; i < labels.length; i++) {
            float slot = rtl ? labels.length - 1 - i : i;
            float cx = slot * segW + segW / 2f;
            boolean on = i == selected;
            paint.setTypeface(on ? bold : regular);
            paint.setColor(Math.abs(slide-i) < .5f ? selectedTextColor : textColor);
            if (navigation) icon(canvas, i, cx, h/2-dp(10));
            canvas.drawText(labels[i], cx, baseline, paint);
        }
    }

    private void icon(Canvas c, int index, float x, float y) {
        c.save();
        c.translate(x,y);
        c.scale(dp(1),dp(1));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (index == 0) {
            c.drawLine(-9,-1,0,-8,paint); c.drawLine(0,-8,9,-1,paint);
            c.drawLine(-7,-2,-7,7,paint); c.drawLine(7,-2,7,7,paint);
            c.drawLine(-7,7,7,7,paint); c.drawLine(0,7,0,2,paint);
        } else if (index == 1) {
            for (int i=-2; i<=2; i++) {
                int h=i==0 ? 9 : Math.abs(i)==1 ? 5 : 2;
                c.drawLine(4*i,-h,4*i,h,paint);
            }
        } else {
            for (int i=-1;i<=1;i++) {
                int knob = i==0 ? 3 : -3;
                c.drawLine(-8,i*6,knob-2,i*6,paint);
                c.drawLine(knob+2,i*6,8,i*6,paint);
                c.drawCircle(knob,i*6,2,paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
        c.restore();
    }
}

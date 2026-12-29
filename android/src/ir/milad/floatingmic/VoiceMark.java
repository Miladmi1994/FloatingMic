package ir.milad.floatingmic;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Static at rest. A single pulse acknowledges a service state change. */
final class VoiceMark extends View {
    private final Drawable symbol;
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean active;

    VoiceMark(Context context) {
        super(context);
        symbol = context.getDrawable(R.drawable.ic_logo);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(getResources().getDisplayMetrics().density);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void sync(boolean on) {
        if (on == active) return;
        active = on;
        invalidate();
        if (!isShown()) return;
        animate().cancel();
        setScaleX(.86f);
        setScaleY(.86f);
        animate().scaleX(1).scaleY(1).setDuration(360).setInterpolator(SpringCurve.SOFT::value).start();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        int r = Math.min(w,h)/4;
        symbol.setBounds(w/2-r,h/2-r,w/2+r,h/2+r);
    }

    @Override protected void onDraw(Canvas c) {
        rim.setColor(active ? 0xDDFFFFFF : 0x33FFFFFF);
        c.drawCircle(getWidth()/2f,getHeight()/2f,getHeight()*.37f,rim);
        symbol.draw(c);
    }
}

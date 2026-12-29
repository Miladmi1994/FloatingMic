package ir.milad.floatingmic;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Static branding, independent of the microphone and recording state. */
final class VoiceMark extends View {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] bars = {5, 12, 20, 10, 26, 42, 22, 12, 19, 34, 53, 31, 13, 23, 15, 8};

    VoiceMark(Context context) {
        super(context);
        pen.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        float unit = Math.min(getHeight() / 82f, getWidth() / 292f);
        canvas.scale(unit, unit);
        pen.setStrokeWidth(3.5f);
        for (int i = 0; i < bars.length; i++) {
            float x = 42 + i * 6.6f, y = bars[i] / 2f;
            pen.setColor(0xFF76EFCA);
            pen.setAlpha(230 - 9 * i);
            canvas.drawLine(-x, -y, -x, y, pen);
            pen.setColor(0xFFA7B2FF);
            pen.setAlpha(230 - 9 * i);
            canvas.drawLine(x, -y, x, y, pen);
        }
        pen.setColor(0x2272EAC6);
        canvas.drawCircle(0, 0, 35, pen);
        pen.setColor(0xFF78EDCD);
        canvas.drawCircle(0, 0, 28, pen);
        pen.setColor(0xFF0A302D);
        canvas.drawRoundRect(-6, -15, 6, 4, 6, 6, pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(2.5f);
        canvas.drawArc(-11, -12, 11, 10, 0, 180, false, pen);
        canvas.drawLine(0, 10, 0, 15, pen);
        canvas.drawLine(-5, 15, 5, 15, pen);
        pen.setStyle(Paint.Style.FILL);
    }
}

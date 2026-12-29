package ir.milad.floatingmic;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A glass microphone lens and a ribbon that settles after a state change. */
final class VoiceMark extends View {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave = new Path();
    private final Shader ribbon = new LinearGradient(-158,0,158,0,
            new int[]{0x0065DDFF,0xFF6DEFFF,0xFFFEFAFF,0xFFCA9DFF,0x00BA8EFF},null,Shader.TileMode.CLAMP);
    private final Shader lens = new RadialGradient(-15,-29,83,
            new int[]{0xFFA6F8FF,0xFF5B9BF1,0xFF7353DD,0xFFCEAEFF},
            new float[]{0,.36f,.78f,1},Shader.TileMode.CLAMP);
    private final Shader shine = Glass.glow(-16,-32,35,0xCFFFFFFF);
    private final Shader halo = Glass.glow(0,0,76,0xA68D81FF);
    private final ValueAnimator motion = ValueAnimator.ofFloat(0,1);
    private float phase = 1;
    private boolean active;

    VoiceMark(Context context) {
        super(context);
        pen.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        motion.setDuration(760);
        motion.setInterpolator(new android.view.animation.DecelerateInterpolator());
        motion.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
    }

    void sync(boolean on) {
        if (active == on) return;
        active = on;
        if (isShown()) motion.start();
        else { phase = 1; invalidate(); }
    }

    @Override protected void onDetachedFromWindow() {
        motion.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        c.translate(getWidth()/2f, getHeight()/2f);
        float unit = Math.min(getHeight()/134f, getWidth()/316f);
        c.scale(unit, unit);
        pen.setStyle(Paint.Style.FILL);
        pen.setShader(halo);
        c.drawCircle(0,0,76,pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setShader(ribbon);
        for (int k = 0; k < 11; k++) {
            pen.setAlpha(k == 5 ? 230 : 74);
            pen.setStrokeWidth(k == 5 ? 1.6f : .7f);
            wave.rewind();
            for (int x = -158; x <= 158; x += 2) {
                double f = x * .052 + (k-5)*.19 + (phase-1)*6;
                float y = (float) (Math.sin(f) * (active ? 26 : 17) * Math.cos(x*.016 + k*.12)
                        + (k-5)*1.5 + (1-phase)*15*Math.sin(x*.1));
                if (x == -158) wave.moveTo(x,y); else wave.lineTo(x,y);
            }
            c.drawPath(wave,pen);
        }
        float zoom = 1 + .1f * (float)Math.sin(phase*Math.PI);
        c.scale(zoom,zoom);
        pen.setShader(null);
        pen.setStrokeWidth(1);
        pen.setColor(0x60FFFFFF);
        c.drawCircle(0,0,54,pen);
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(Color.WHITE);
        pen.setShader(lens);
        c.drawCircle(0,0,46,pen);
        pen.setShader(shine);
        c.drawCircle(0,0,46,pen);
        pen.setShader(null);
        pen.setColor(0xCCFFFFFF);
        pen.setStyle(Paint.Style.STROKE);
        c.drawCircle(0,0,46,pen);
        pen.setStrokeWidth(2);
        c.drawArc(-42,-42,42,42,210,62,false,pen);
        pen.setColor(Color.WHITE);
        pen.setStrokeWidth(3.2f);
        c.drawRoundRect(-8,-21,8,6,8,8,pen);
        c.drawArc(-15,-10,15,14,0,180,false,pen);
        c.drawLine(0,14,0,21,pen);
        c.drawLine(-6,21,6,21,pen);
    }
}

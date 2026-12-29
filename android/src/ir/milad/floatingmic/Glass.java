package ir.milad.floatingmic;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/** A soft, fixed light field behind translucent surfaces. No per-frame blur or screen capture. */
final class Glass extends Drawable {
    private final boolean dark;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader[] lights = new Shader[3];

    Glass(boolean dark) { this.dark = dark; }

    @Override protected void onBoundsChange(Rect r) {
        if (r.isEmpty()) return;
        float w = r.width(), h = r.height(), radius = Math.min(w, h) * .92f;
        lights[0] = glow(w * .04f, h * .14f, radius, dark ? 0x17FFFFFF : 0xEEFFFFFF);
        lights[1] = glow(w * .97f, h * .39f, radius, dark ? 0x0EFFFFFF : 0x14000000);
        lights[2] = glow(w * .15f, h * .94f, radius, dark ? 0x0AFFFFFF : 0x0B000000);
    }

    static Shader glow(float x, float y, float r, int color) {
        return new RadialGradient(x, y, r, color, color & 0xffffff, Shader.TileMode.CLAMP);
    }

    static GradientDrawable panel(boolean dark, boolean selected, int radius) {
        int[] colors = dark ? (selected ? new int[]{0x35FFFFFF,0x1FFFFFFF} : new int[]{0x18FFFFFF,0x0BFFFFFF})
                : (selected ? new int[]{0xFFFFFFFF,0xDFFFFFFF} : new int[]{0xDFFFFFFF,0x90FFFFFF});
        GradientDrawable panel = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        panel.setCornerRadius(radius);
        panel.setStroke(Math.max(1, radius / 25), selected ? (dark ? Color.WHITE : Color.BLACK)
                : (dark ? 0x24FFFFFF : 0xEAFFFFFF));
        return panel;
    }

    @Override public void draw(Canvas canvas) {
        canvas.drawColor(dark ? 0xFF101010 : 0xFFF2F2F2);
        for (Shader light : lights) {
            paint.setShader(light);
            canvas.drawRect(getBounds(), paint);
        }
    }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}

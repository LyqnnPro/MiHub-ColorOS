package dev.ale.mihub.coloros.ui;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** A ColorOS card: corners that ease into the edge instead of starting abruptly. Curve fitted to Settings. */
final class Smooth extends Drawable {
    private static final float HANDLE = 0.31f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float corner;
    private ColorStateList colors;

    Smooth(ColorStateList colors, float corner) {
        this.colors = colors;
        this.corner = corner;
        paint.setColor(colors.getDefaultColor());
    }

    Smooth(int color, float corner) { this(ColorStateList.valueOf(color), corner); }

    static void shape(Path out, float l, float t, float r, float b, float corner) {
        float c = Math.min(corner, Math.min(r - l, b - t) / 2), h = c * HANDLE;
        out.reset();
        out.moveTo(l, t + c);
        out.cubicTo(l, t + h, l + h, t, l + c, t);
        out.lineTo(r - c, t);
        out.cubicTo(r - h, t, r, t + h, r, t + c);
        out.lineTo(r, b - c);
        out.cubicTo(r, b - h, r - h, b, r - c, b);
        out.lineTo(l + c, b);
        out.cubicTo(l + h, b, l, b - h, l, b - c);
        out.close();
    }

    @Override protected void onBoundsChange(Rect b) { shape(path, b.left, b.top, b.right, b.bottom, corner); }
    @Override public void draw(Canvas canvas) { canvas.drawPath(path, paint); }
    @Override public void getOutline(Outline outline) { outline.setPath(path); }
    @Override public boolean isStateful() { return colors.isStateful(); }

    @Override
    protected boolean onStateChange(int[] state) {
        int c = colors.getColorForState(state, colors.getDefaultColor());
        if (c == paint.getColor()) return false;
        paint.setColor(c);
        invalidateSelf();
        return true;
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}

package dev.ale.mihub.coloros.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** A product photo that sways gently in space and follows the finger, with a light passing over it. */
final class Turntable extends View implements Choreographer.FrameCallback {
    private static final float SWAY = .34f, ROUND_S = 9, TILT = 24, GROW = 2.2f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final Camera camera = new Camera();
    private final RectF box = new RectF();
    private Bitmap photo;
    private long firstNs, beforeNs;
    /** -1 to 1. Zero is the front. */
    private float angle, finger, downX, downY, lastX;
    private boolean dragging, running;

    Turntable(Context context) {
        super(context);
        camera.setLocation(0, 0, -16);
    }

    void photo(Bitmap b) {
        photo = b;
        invalidate();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && !running) {
            running = true;
            beforeNs = 0;
            Choreographer.getInstance().postFrameCallback(this);
        } else if (!visible && running) {
            running = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    @Override
    public void doFrame(long now) {
        if (!running) return;
        if (beforeNs == 0 && firstNs == 0) firstNs = now;
        // Time spent in the background does not count, or the device would jump.
        if (beforeNs == 0 && angle != 0) firstNs = now - (long) (phase * 1e9);
        beforeNs = now;
        phase = (now - firstNs) / 1e9f;
        if (!dragging) finger *= .94f;
        float sway = ValueAnimator.areAnimatorsEnabled() ? SWAY * (float) Math.sin(2 * Math.PI * phase / ROUND_S) : 0;
        float next = Math.clamp(sway + finger, -1, 1);
        if (Math.abs(next - angle) > .0004f) {
            angle = next;
            invalidate();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private float phase;

    @Override
    protected void onDraw(Canvas canvas) {
        if (getWidth() != 0 && photo != null) drawPhoto(canvas);
    }

    private void fit(Bitmap b) {
        float room = getHeight() * .06f;
        // Small originals stay small instead of getting blurry.
        float k = Math.min(GROW, Math.min((float) getWidth() / b.getWidth(), (getHeight() - room) / b.getHeight()));
        float w = b.getWidth() * k, h = b.getHeight() * k;
        box.set((getWidth() - w) / 2, (getHeight() - room - h) / 2, (getWidth() + w) / 2, (getHeight() - room + h) / 2);
    }

    private void ground(Canvas canvas) {
        float r = box.width() * .42f, x = getWidth() / 2f, y = box.bottom + getHeight() * .012f;
        shadow.setShader(new RadialGradient(0, 0, 1, new int[]{0x38000000, 0x14000000, 0}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(r, getHeight() * .035f);
        canvas.drawCircle(0, 0, 1, shadow);
        canvas.restore();
    }

    private void drawPhoto(Canvas canvas) {
        fit(photo);
        ground(canvas);
        camera.save();
        camera.rotateY(-angle * TILT);
        camera.getMatrix(matrix);
        camera.restore();
        matrix.preTranslate(-box.centerX(), -box.centerY());
        matrix.postTranslate(box.centerX(), box.centerY());
        int layer = canvas.saveLayer(null, null);
        canvas.concat(matrix);
        paint.setAlpha(255);
        canvas.drawBitmap(photo, null, box, paint);
        float w = box.width(), x = box.centerX() + angle * w * 1.6f;
        sheen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        sheen.setShader(new LinearGradient(x - w * .32f, box.top, x + w * .32f, box.top + w * .35f,
                new int[]{0x00FFFFFF, 0x24FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(box, sheen);
        canvas.restoreToCount(layer);
    }

    @Override
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                downX = lastX = e.getX();
                downY = e.getY();
            }
            case MotionEvent.ACTION_MOVE -> {
                if (!dragging && Math.abs(e.getX() - downX) > ViewConfiguration.get(getContext()).getScaledTouchSlop()
                        && Math.abs(e.getX() - downX) > Math.abs(e.getY() - downY)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) finger = Math.clamp(finger + (e.getX() - lastX) / getWidth() * 2.4f, -1.3f, 1.3f);
                lastX = e.getX();
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false;
            default -> { }
        }
        return true;
    }
}

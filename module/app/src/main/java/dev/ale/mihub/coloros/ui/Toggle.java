package dev.ale.mihub.coloros.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CompoundButton;

import dev.ale.mihub.coloros.R;

/** The ColorOS 17 switch: 44 by 24 dp, a round white knob, and a short tick when it moves. */
final class Toggle extends CompoundButton {
    private static final ArgbEvaluator MIX = new ArgbEvaluator();

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Kit kit;
    private float position;
    private ValueAnimator move;

    Toggle(Context context) {
        super(context);
        kit = new Kit(context);
        knob.setColor(0xFFFFFFFF);
        knob.setShadowLayer(kit.dp(2), 0, kit.dp(.7f), 0x26000000);
        setBackground(null);
        setButtonDrawable(null);
        setClickable(true);
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(kit.dp(44), kit.dp(24)); }

    @Override
    public void setChecked(boolean on) {
        boolean change = on != isChecked();
        super.setChecked(on);
        if (kit == null || !change) return;
        if (move != null) move.cancel();
        if (!isLaidOut()) {
            position = on ? 1 : 0;
            return;
        }
        move = ValueAnimator.ofFloat(position, on ? 1 : 0).setDuration(280);
        move.setInterpolator(Kit.EASE);
        move.addUpdateListener(a -> {
            position = (Float) a.getAnimatedValue();
            invalidate();
        });
        move.start();
    }

    @Override
    public boolean performClick() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = getHeight(), r = h / 2, gap = kit.dp(3), x = r + (getWidth() - h) * (getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 1 - position : position);
        track.setColor((Integer) MIX.evaluate(position, kit.color(R.color.switch_off), kit.color(R.color.accent)));
        track.setAlpha(isEnabled() ? 255 : 90);
        c.drawRoundRect(0, 0, getWidth(), h, r, r, track);
        c.drawCircle(x, r, r - gap, knob);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
    }
}

package dev.ale.mihub.coloros.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Moving folds of colour, in the mood of the ColorOS 17 "About device" picture but drawn by our own shader. Soft spots wander over them
 * at random, like a lens that looks for its focus. The folds lean towards a finger, and a tap sends out a wave.
 */
final class Silk extends View {
    private static final String CODE = """
            uniform float2 size;
            uniform float time;
            uniform float3 phase;
            uniform float4 spot1;
            uniform float4 spot2;
            uniform float4 spot3;
            uniform float3 finger;
            uniform float4 wave;
            float soft(float2 p, float4 s) {
                float2 d = p - s.xy;
                return s.w * exp(-dot(d, d) / (s.z * s.z));
            }
            half3 fold(half3 under, float2 u, float edge, float blur, half3 rim, half3 body, half3 deep, float depth) {
                float d = u.y - edge;
                float sharp = 1.0 - blur;
                half3 c = mix(body, deep, half(smoothstep(0.0, depth, d)));
                c = mix(rim, c, half(smoothstep(0.0, 0.10 + blur * 0.16, d)));
                c += half3(0.22) * half(exp(-max(d, 0.0) * 90.0) * step(0.0, d) * sharp * sharp);
                half shade = half(exp(min(d, 0.0) * 16.0) * (0.42 - 0.20 * blur));
                under *= (1.0 - shade);
                float w = 0.0015 + 0.15 * blur * blur;
                return mix(under, c, half(smoothstep(-w, w, d)));
            }
            float lean(float edge, float x) {
                float d = x - finger.x;
                return edge + (finger.y - edge) * 0.42 * finger.z * exp(-d * d * 11.0);
            }
            half4 main(float2 p) {
                float2 u = p / size;
                float aspect = size.x / size.y;
                float2 q = float2(u.x * aspect, u.y);
                float2 away = q - wave.xy;
                float far = length(away);
                float ring = far - wave.z;
                float push = wave.w * exp(-ring * ring * 70.0) * sin(ring * 26.0);
                u += float2(away.x / aspect, away.y) / max(far, 0.05) * push;
                float blur = clamp(soft(q, spot1) + soft(q, spot2) + soft(q, spot3), 0.0, 1.0);
                float t = time;
                half3 c = mix(half3(0.055, 0.045, 0.19), half3(0.36, 0.27, 0.84), half(smoothstep(-0.05, 0.55, u.y + u.x * 0.18)));
                float a = 0.30 + 0.19 * sin(u.x * 3.0 + t + phase.x) + 0.06 * sin(u.x * 5.5 - t * 2.0 + phase.y) + u.x * 0.10;
                c = fold(c, u, lean(a, u.x), blur, half3(0.93, 0.62, 0.90), half3(0.62, 0.40, 0.88), half3(0.20, 0.13, 0.52), 0.62);
                float b = 0.62 - 0.20 * sin(u.x * 3.4 - t + phase.y) - u.x * 0.10 + 0.045 * sin(u.x * 7.0 + t * 2.0 + phase.z);
                c = fold(c, u, lean(b, u.x), blur, half3(1.0, 0.76, 0.30), half3(0.97, 0.36, 0.16), half3(0.72, 0.42, 0.80), 0.42);
                float e = 0.90 + 0.13 * sin(u.x * 3.8 + t + phase.z) - u.x * 0.05 + 0.03 * sin(u.x * 8.0 - t * 3.0 + phase.x);
                c = fold(c, u, lean(e, u.x), blur, half3(0.86, 0.66, 0.96), half3(0.45, 0.32, 0.86), half3(0.16, 0.10, 0.44), 0.30);
                float2 near = q - float2(finger.x * aspect, finger.y);
                c += half3(0.16, 0.13, 0.18) * half(finger.z * exp(-dot(near, near) * 7.0) + abs(push) * 1.6);
                float n = fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
                return half4(c + half3((n - 0.5) / 170.0), 1.0);
            }
            """;
    private static final double TURN = 2 * Math.PI, ROUND_S = 24;
    /** Slow motion looks the same with fewer frames and saves battery. A finger gets all of them. */
    private static final int CALM_FPS = 30, LIVELY_FPS = 60;
    private static final float WAVE_S = 1.3f;

    private final Paint paint = new Paint();
    /** Random every time the app opens: where the folds start and how the soft spots wander. */
    private final Random random = new Random();
    private final double[] own = random.doubles(21, 0, TURN).toArray();
    private RuntimeShader shader;
    private ValueAnimator ticker;
    private long last;
    private double clock;
    private boolean down;
    private float touchX = .5f, touchY = .5f, x = .5f, y = .5f, pull, waveX, waveY, waveAge = WAVE_S;

    Silk(Context context) {
        super(context);
        setRequestedFrameRate(CALM_FPS);
        try {
            shader = new RuntimeShader(CODE);
            paint.setShader(shader);
        } catch (RuntimeException e) {
            // This graphics driver refuses the shader. A plain gradient follows in onSizeChanged.
            shader = null;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (shader != null) shader.setFloatUniform("size", w, h);
        else paint.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFF1B1464, 0xFF6B4BE0, 0xFFE37BB0, 0xFFFF6A2B}, null, Shader.TileMode.CLAMP));
    }

    /** Gets every touch on the picture, also those on the words above it. It only watches, scrolling and taps work as always. */
    void touch(MotionEvent e) {
        if (getWidth() == 0 || getHeight() == 0) return;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                down = true;
                touchX = e.getX() / getWidth();
                touchY = e.getY() / getHeight();
                if (pull < .05f) {
                    x = touchX;
                    y = touchY;
                }
                waveX = touchX * getWidth() / getHeight();
                waveY = touchY;
                waveAge = 0;
            }
            case MotionEvent.ACTION_MOVE -> {
                touchX = e.getX() / getWidth();
                touchY = e.getY() / getHeight();
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> down = false;
            default -> { }
        }
        setRequestedFrameRate(LIVELY_FPS);
    }

    private boolean lively() { return down || pull > .01f || waveAge < WAVE_S; }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && shader != null && ValueAnimator.areAnimatorsEnabled()) {
            if (ticker == null) {
                ticker = ValueAnimator.ofFloat(0, 1).setDuration(1_000);
                ticker.setRepeatCount(ValueAnimator.INFINITE);
                ticker.addUpdateListener(a -> tick());
            }
            last = 0;
            if (!ticker.isStarted()) ticker.start();
        } else if (ticker != null) ticker.cancel();
    }

    private void tick() {
        long now = System.nanoTime();
        float step = last == 0 ? 0 : (now - last) / 1e9f;
        if (last != 0 && step < (lively() ? .8f / 120 : .9f / CALM_FPS)) return;
        last = now;
        step = Math.min(step, .1f);
        clock += step;
        float follow = 1 - (float) Math.exp(-step * 9), fade = 1 - (float) Math.exp(-step * (down ? 7 : 2.2f));
        boolean was = lively();
        x += (touchX - x) * follow;
        y += (touchY - y) * follow;
        pull += ((down ? 1 : 0) - pull) * fade;
        if (waveAge < WAVE_S) waveAge += step;
        if (was && !lively()) setRequestedFrameRate(CALM_FPS);
        invalidate();
    }

    /** The speeds have no common multiple, so the way of a spot never repeats. */
    private double wander(int n, double speed) { return Math.sin(clock * speed + own[n]); }

    private void spot(String name, int n, float aspect, double speed) {
        double strength = .55 + .45 * wander(n, speed * 1.31) + .25 * wander(n + 1, speed * 2.17);
        shader.setFloatUniform(name, (float) (aspect * (.5 + .55 * wander(n + 2, speed))), (float) (.5 + .5 * wander(n + 3, speed * 1.43)),
                (float) (.34 + .12 * wander(n + 4, speed * .83)), (float) Math.max(0, Math.min(1, strength)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shader != null) {
            float aspect = (float) getWidth() / getHeight(), age = Math.min(1, waveAge / WAVE_S);
            shader.setFloatUniform("time", (float) (clock * TURN / ROUND_S % TURN));
            shader.setFloatUniform("phase", (float) own[0], (float) own[1], (float) own[2]);
            spot("spot1", 3, aspect, .31);
            spot("spot2", 8, aspect, .23);
            spot("spot3", 13, aspect, .41);
            shader.setFloatUniform("finger", x, y, pull);
            shader.setFloatUniform("wave", waveX, waveY, age * 1.7f, age >= 1 ? 0 : .05f * (1 - age) * (1 - age) * Math.min(1, age * 12));
        }
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
    }
}

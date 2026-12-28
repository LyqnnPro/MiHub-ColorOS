package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaPlayer;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.File;
import java.io.IOException;

import dev.ale.mihub.coloros.R;

/** The large picture of a device: the owner's file, the animation of ColorOS, or a real photo that sways. */
final class Stage extends FrameLayout {
    /** The part of the AirPods animation that ColorOS repeats. Before it they arrive, after it they close. */
    private static final int LOOP_FROM_MS = 6_000, LOOP_TO_MS = 13_350;
    private static final float USED = .54f;

    private final Kit kit;
    /**
     * Turns the plain background of ColorOS's animation into the colour of the card. What is brighter or darker keeps its
     * distance, so white stays white and the openings stay dark.
     */
    private static final String BLEND = """
            uniform shader video;
            uniform float from;
            uniform float to;
            half4 main(float2 p) {
                half4 c = video.eval(p);
                float3 v = float3(c.rgb);
                float3 low = v * to / from;
                float3 high = float3(to) + (v - from) * (1.0 - to) / (1.0 - from);
                float3 o = mix(low, high, step(from, v));
                float near = 1.0 - smoothstep(0.010, 0.022, max(abs(v.r - from), max(abs(v.g - from), abs(v.b - from))));
                return half4(half3(mix(clamp(o, 0.0, 1.0), float3(to), near)) * c.a, c.a);
            }
            """;
    private static final float LIGHT_BACK = 250 / 255f, NIGHT_BACK = 64 / 255f;

    Stage(Context context, Kit kit) {
        super(context);
        this.kit = kit;
    }

    void show(Device d, boolean night) {
        Context c = getContext();
        File own = OwnPicture.video(c, d.id());
        Drawable image = own == null ? OwnPicture.image(c, d.id()) : null;
        if (own != null) {
            try {
                play(ParcelFileDescriptor.open(own, ParcelFileDescriptor.MODE_READ_ONLY), 0, night);
            } catch (IOException e) {
                photo(d);
            }
        } else if (image instanceof AnimatedImageDrawable moving) {
            ImageView v = new ImageView(c);
            v.setImageDrawable(moving);
            fill(v);
            moving.start();
        } else {
            photo(d);
            if (image == null && Finishes.picture(c, d) == null) Client.get().video(d, night, f -> play(f, LOOP_FROM_MS, night));
        }
    }

    private void fill(View v) {
        removeAllViews();
        addView(v, new LayoutParams(Kit.MATCH, Kit.MATCH, Gravity.CENTER));
    }

    private void photo(Device d) {
        if (d.systemPicture() == null && !d.hasPicture()) {
            ImageView v = new ImageView(getContext());
            v.setImageDrawable(Pictures.glyph(getContext(), d, false));
            v.setColorFilter(kit.color(R.color.text_value));
            removeAllViews();
            addView(v, new LayoutParams(kit.dp(110), kit.dp(110), Gravity.CENTER));
        }
        Client.get().picture(d, b -> {
            if (getChildCount() > 0 && getChildAt(0) instanceof TextureView) return;
            Turntable t = new Turntable(getContext());
            t.photo(b);
            fill(t);
        });
    }

    private void play(ParcelFileDescriptor file, int loopFrom, boolean night) {
        TextureView view = new TextureView(getContext());
        view.setOpaque(false);
        view.setAlpha(0);
        if (loopFrom > 0) try {
            RuntimeShader blend = new RuntimeShader(BLEND);
            blend.setFloatUniform("from", night ? NIGHT_BACK : LIGHT_BACK);
            blend.setFloatUniform("to", Color.red(kit.color(R.color.card)) / 255f);
            view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(blend, "video"));
        } catch (RuntimeException ignored) {
            // The animation then shows its own background.
        }
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            private MediaPlayer player;
            private boolean shown;

            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                player = new MediaPlayer();
                try (ParcelFileDescriptor f = file.dup()) {
                    player.setDataSource(f.getFileDescriptor());
                    player.setSurface(new Surface(texture));
                    player.setVolume(0, 0);
                    player.setOnPreparedListener(p -> {
                        // The lower part of ColorOS's animation is empty, because its buttons lie there.
                        float used = loopFrom > 0 ? USED : 1, scale = Math.min((float) getWidth() / p.getVideoWidth() / (loopFrom > 0 ? .62f : 1),
                                getHeight() / (p.getVideoHeight() * used));
                        LayoutParams l = new LayoutParams(Math.round(p.getVideoWidth() * scale), Math.round(p.getVideoHeight() * scale),
                                loopFrom > 0 ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.CENTER);
                        view.setLayoutParams(l);
                        if (loopFrom > 0) p.seekTo(loopFrom, MediaPlayer.SEEK_CLOSEST);
                        p.start();
                        if (loopFrom > 0) view.postDelayed(this::again, 100);
                    });
                    player.setOnCompletionListener(p -> {
                        p.seekTo(loopFrom, MediaPlayer.SEEK_CLOSEST);
                        p.start();
                    });
                    player.setOnErrorListener((p, a, b) -> true);
                    player.prepareAsync();
                } catch (IOException | RuntimeException e) {
                    end();
                }
            }

            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) { }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
                end();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture t) {
                if (shown) return;
                shown = true;
                for (int i = getChildCount() - 1; i >= 0; i--) if (getChildAt(i) != view) removeViewAt(i);
                view.animate().alpha(1).setDuration(250);
            }

            private void again() {
                if (player == null) return;
                if (player.isPlaying() && player.getCurrentPosition() >= LOOP_TO_MS) player.seekTo(loopFrom, MediaPlayer.SEEK_CLOSEST);
                view.postDelayed(this::again, 15);
            }

            private void end() {
                if (player != null) player.release();
                player = null;
            }
        });
        addView(view, new LayoutParams(Kit.MATCH, Kit.MATCH, Gravity.CENTER));
    }
}

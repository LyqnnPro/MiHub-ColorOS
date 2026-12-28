package dev.ale.mihub.coloros;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.View;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Xiaomi's product picture shows an empty screen. The device page of Mi Fitness puts the current watch face on it, in two layers.
 * Once that page is complete, the same picture goes to My Devices. Nothing is loaded or drawn anew.
 */
final class WatchFace {
    private static final String PAGE = "com.xiaomi.fitness.device.manager.ui.tab.DeviceStatusView";
    private static final String MANAGER = "com.xiaomi.fitness.device.manager.export.WearableDeviceManager";
    private static final String MANAGER_EXTENSIONS = "com.xiaomi.fitness.device.manager.export.DeviceManagerExtKt";
    private static final String LOADER = "com.xiaomi.fitness.watch.face.export.FaceHelperImpl";
    private static final String LAYER = "com.xiaomi.fitness.watch.face.export.exportview.FaceInfoView";
    private static final long LOOK_MS = 700;
    private static final int LOOKS = 45;
    static final int LONGEST = 720, MOST_BYTES = 300_000;

    /** One look at the page: whose watch it is and which pictures it shows. */
    private record Look(String mac, String name, Drawable body, Drawable back, Drawable front) {
        /** The body and at least one layer of the face. */
        boolean complete() { return mac != null && body != null && (back != null || front != null); }

        boolean same(Look o) { return o != null && complete() && mac.equals(o.mac) && body == o.body && back == o.back && front == o.front; }
    }

    private record Face(String name, byte[] picture) { }

    private final Hooks hooks;
    private final Map<String, Face> faces = new ConcurrentHashMap<>();
    /** Pages being watched. Main thread only. */
    private final Map<View, Runnable> watched = new WeakHashMap<>();
    private Field body, back, front;
    private Method manager;
    private Object companion;
    private Handler worker;

    WatchFace(Hooks hooks) { this.hooks = hooks; }

    void install() throws Exception {
        Class<?> page = hooks.find(PAGE), layer = hooks.find(LAYER);
        body = field(page, "mBandIcon", ImageView.class);
        back = field(page, "mBottomFaceIcon", layer);
        front = field(page, "mTopFaceIcon", layer);
        Class<?> owner = hooks.find(MANAGER);
        for (Method m : hooks.find(MANAGER_EXTENSIONS).getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == owner && m.getParameterCount() == 1) manager = m;
        }
        if (manager == null) throw new NoSuchMethodException("device manager");
        for (Field f : owner.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != manager.getParameterTypes()[0]) continue;
            f.setAccessible(true);
            companion = f.get(null);
        }
        if (companion == null) throw new NoSuchFieldException("device manager");
        HandlerThread thread = new HandlerThread("MiHubFace");
        thread.start();
        worker = new Handler(thread.getLooper());
        // Called whenever the page wants to show a face: when it opens and when the watch changes its face.
        hooks.after(hooks.find(LOADER).getDeclaredMethod("loadFace", layer, layer), "watch face", (self, args, result) -> {
            for (Object p = args.get(0); p instanceof View v; p = v.getParent()) if (page.isInstance(v)) watch(v);
            return result;
        });
    }

    /** My Devices may have started after the page was open. */
    void sendAll(Context context) { faces.forEach((mac, f) -> Link.face(context, mac, f.name(), f.picture())); }

    private static Field field(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        if (!type.isAssignableFrom(f.getType())) throw new NoSuchFieldException(name + " has another type");
        f.setAccessible(true);
        return f;
    }

    /** The layers arrive one after the other from the internet. Taken once three looks in a row see the same. */
    private void watch(View page) {
        Runnable before = watched.remove(page);
        if (before != null) page.removeCallbacks(before);
        Runnable look = new Runnable() {
            private Look last;
            private int equal, looks;

            @Override
            public void run() {
                try {
                    Look now = look(page);
                    equal = now.same(last) ? equal + 1 : 0;
                    last = now;
                    if (equal >= 2 && take(page, now) || ++looks >= LOOKS) watched.remove(page);
                    else page.postDelayed(this, LOOK_MS);
                } catch (Throwable t) {
                    watched.remove(page);
                    hooks.failOnce("watch face picture", t);
                }
            }
        };
        watched.put(page, look);
        page.postDelayed(look, LOOK_MS);
    }

    private Look look(View page) throws ReflectiveOperationException {
        Object device = manager.invoke(null, companion);
        device = device == null ? null : manager.getReturnType().getMethod("getCurrentDeviceModel").invoke(device);
        Object info = device == null ? null : Hooks.call(device, "getDeviceInfo");
        String mac = info == null ? null : Snapshot.normalizeMac((String) Hooks.call(info, "getMac"));
        return new Look(mac, mac == null ? null : (String) Hooks.call(info, "getName"), shown(body, page), shown(back, page), shown(front, page));
    }

    private static Drawable shown(Field f, View page) throws IllegalAccessException {
        ImageView v = (ImageView) f.get(page);
        Drawable d = v == null || v.getVisibility() != View.VISIBLE || v.getWidth() == 0 ? null : v.getDrawable();
        return d == null || d.getIntrinsicWidth() <= 0 || d.getIntrinsicHeight() <= 0 ? null : d;
    }

    /** False when the page is not laid out yet. */
    private boolean take(View page, Look look) throws IllegalAccessException {
        ImageView watch = (ImageView) body.get(page);
        RectF area = new RectF(0, 0, look.body().getIntrinsicWidth(), look.body().getIntrinsicHeight());
        watch.getImageMatrix().mapRect(area);
        float[] at = place(watch, page);
        if (at == null || area.width() < 1 || area.height() < 1) return false;
        area.offset(at[0] + watch.getPaddingLeft(), at[1] + watch.getPaddingTop());
        int[] size = size(look.body().getIntrinsicWidth(), look.body().getIntrinsicHeight(), area.width(), area.height());

        // Recorded instead of painted, because these pictures live in the memory of the graphics chip.
        Picture picture = new Picture();
        Canvas canvas = picture.beginRecording(size[0], size[1]);
        canvas.scale(size[0] / area.width(), size[1] / area.height());
        canvas.translate(-area.left, -area.top);
        for (Field f : new Field[]{body, back, front}) {
            ImageView layer = (ImageView) f.get(page);
            float[] p = shown(f, page) == null ? null : place(layer, page);
            if (p == null) continue;
            int save = canvas.save();
            canvas.translate(p[0], p[1]);
            layer.draw(canvas);
            canvas.restoreToCount(save);
        }
        picture.endRecording();
        worker.post(() -> hooks.install("watch face", () -> send(look, picture, size)));
        return true;
    }

    private void send(Look look, Picture picture, int[] size) {
        Bitmap drawn = Bitmap.createBitmap(picture, size[0], size[1], Bitmap.Config.HARDWARE);
        byte[] packed = pack(drawn.copy(Bitmap.Config.ARGB_8888, false));
        Context context = Hooks.appContext();
        if (packed == null || context == null) return;
        faces.put(look.mac(), new Face(look.name(), packed));
        Link.face(context, look.mac(), look.name(), packed);
        hooks.info("watch face sent for " + Snapshot.mask(look.mac()) + ", " + size[0] + "x" + size[1] + ", " + packed.length + " bytes");
    }

    /** Small enough for a message between two apps, or null. */
    private static byte[] pack(Bitmap b) {
        for (int quality : new int[]{92, 80, 60}) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (b.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out) && out.size() <= MOST_BYTES) return out.toByteArray();
        }
        return null;
    }

    /** As sharp as the better of the original and the screen, but never larger than {@link #LONGEST}. Keeps the shape of the original. */
    static int[] size(int width, int height, float shownWidth, float shownHeight) {
        float scale = Math.max(1, Math.max(shownWidth / width, shownHeight / height));
        scale = Math.min(scale, (float) LONGEST / Math.max(width, height));
        return new int[]{Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale))};
    }

    /** Position inside the page, or null if the view is somewhere else. */
    private static float[] place(View v, View page) {
        float x = 0, y = 0;
        for (Object p = v; p instanceof View w; p = w.getParent()) {
            if (w == page) return new float[]{x, y};
            x += w.getLeft() + w.getTranslationX() - (w.getParent() instanceof View q ? q.getScrollX() : 0);
            y += w.getTop() + w.getTranslationY() - (w.getParent() instanceof View q ? q.getScrollY() : 0);
        }
        return null;
    }
}

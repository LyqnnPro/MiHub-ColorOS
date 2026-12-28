package dev.ale.mihub.coloros.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import dev.ale.mihub.coloros.IconSpec;
import dev.ale.mihub.coloros.OverlayTool;

/** Makes an icon in the owner's colour. Runs {@link OverlayTool} as root, after the owner allowed that. */
final class Painter {
    enum Result { DONE, NO_ROOT, FAILED }

    private static final int SIZE = 192;
    private static final long WAIT_S = 25;

    private Painter() { }

    /** Hands back the finished icon text, or null with the reason. */
    static void paint(Client client, Icons icons, String glyph, int color, java.util.function.BiConsumer<Result, String> done) {
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Result r = Result.FAILED;
            String spec = null;
            File png = new File(client.context.getCacheDir(), "icon.png");
            try {
                String slot = freeSlot(client, icons);
                Drawable d = icons.load(glyph, false);
                if (!root("id").contains("uid=0")) r = Result.NO_ROOT;
                else if (slot != null && d != null) {
                    draw(d, color, png);
                    if (tool(client, "set " + slot + " " + png.getAbsolutePath())) {
                        r = Result.DONE;
                        spec = IconSpec.custom(slot, glyph, color).toString();
                    }
                }
            } catch (IOException e) {
                r = Result.NO_ROOT;
            } catch (InterruptedException | RuntimeException e) {
                r = Result.FAILED;
            } finally {
                png.delete();
            }
            Result result = r;
            String text = spec;
            main.post(() -> done.accept(result, text));
        }, "painter").start();
    }

    /** Removes an overlay nobody uses any more. */
    static void clear(Client client, IconSpec old) {
        if (old == null || !old.isCustom()) return;
        new Thread(() -> {
            try {
                tool(client, "clear " + old.lit());
            } catch (IOException | InterruptedException ignored) {
                // Without root it stays, unused and harmless.
            }
        }, "painter").start();
    }

    /** The panel remembers drawings by number, so the slot that was used longest ago comes next. */
    private static String freeSlot(Client client, Icons icons) {
        Set<String> used = new HashSet<>();
        for (Device d : client.devices) {
            IconSpec i = IconSpec.parse(d.pick());
            if (i != null && i.isCustom()) used.add(i.lit());
        }
        android.content.SharedPreferences p = client.context.getSharedPreferences("icons", 0);
        int last = p.getInt("slot", -1);
        for (int i = 1; i <= Icons.SLOTS.length; i++) {
            int n = (last + i) % Icons.SLOTS.length;
            if (used.contains(Icons.SLOTS[n]) || !icons.exists(Icons.SLOTS[n])) continue;
            p.edit().putInt("slot", n).apply();
            return Icons.SLOTS[n];
        }
        return null;
    }

    private static void draw(Drawable d, int color, File out) throws IOException {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, SIZE, SIZE);
        d.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        d.draw(new Canvas(b));
        try (FileOutputStream s = new FileOutputStream(out)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, s);
        }
    }

    private static boolean tool(Client client, String args) throws IOException, InterruptedException {
        return root("CLASSPATH=" + client.context.getApplicationInfo().sourceDir + " app_process / " + OverlayTool.class.getName() + " " + args)
                .lines().anyMatch("OK"::equals);
    }

    /** Throws when this app has no root. */
    static String root(String command) throws IOException, InterruptedException {
        Process p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
        p.getOutputStream().close();
        StringBuilder out = new StringBuilder();
        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                for (String line; (line = r.readLine()) != null; ) synchronized (out) { out.append(line).append('\n'); }
            } catch (IOException ignored) {
                // The process was stopped.
            }
        });
        reader.start();
        if (!p.waitFor(WAIT_S, TimeUnit.SECONDS)) p.destroyForcibly();
        reader.join(1_000);
        synchronized (out) { return out.toString(); }
    }
}

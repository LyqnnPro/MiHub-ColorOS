package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javax.net.ssl.HttpsURLConnection;

/**
 * Model and colour the owner picked, and their pictures. The pictures belong to Apple, so the app brings none along: it loads
 * them from Apple when the owner opens the colour page, and keeps the chosen one. Nothing about the owner or the phone is sent.
 */
final class Finishes {
    private static final String HOST = "https://store.storeimages.cdn-apple.com/4982/as-images.apple.com/is/";
    private static final int MOST = 6 << 20, WAIT_MS = 15_000;
    private static final ExecutorService LOADER = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Finishes() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("apple", 0); }

    static boolean modelChosen(Context c, Device d) { return d.appleChosen() || prefs(c).getInt("model:" + d.id(), 0) != 0; }

    /** What the owner said, else what the device said. Null: neither, or not from Apple. */
    static AppleModel model(Context c, Device d) {
        if (d == null) return null;
        AppleModel chosen = AppleModel.of(prefs(c).getInt("model:" + d.id(), 0));
        return chosen != null ? chosen : AppleModel.of(d.apple());
    }

    static void setModel(Context c, String id, int number) { prefs(c).edit().putInt("model:" + id, number).apply(); }

    /** The owner's choice, else the colour the device announced. */
    static AppleModel.Finish chosen(Context c, Device d) {
        AppleModel m = model(c, d);
        return m == null ? null : m.finish(prefs(c).getString("color:" + d.id(), d.finish()));
    }

    /** A colour the name of the device mentions, like "AirPods Max White". Only a hint, never used by itself. */
    static AppleModel.Finish named(AppleModel m, String name) {
        String n = " " + name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]+", " ") + " ";
        AppleModel.Finish best = null;
        for (AppleModel.Finish f : m.colors()) {
            String word = " " + f.id().replace('_', ' ') + " ";
            if (n.contains(word) && (best == null || f.id().length() > best.id().length())) best = f;
        }
        if (best != null || m.colors().size() < 2) return best;
        // What people call the light and the dark one.
        for (String[] w : new String[][]{{" white ", "silver", "starlight", "ivory"}, {" black ", "space_gray", "midnight", "matte_black"}, {" gray ", "space_gray"}, {" grey ", "space_gray"}})
            if (n.contains(w[0])) for (int i = 1; i < w.length; i++) if (m.finish(w[i]) != null) return m.finish(w[i]);
        return null;
    }

    /** The picture for {@link #chosen}, if it was loaded before. */
    static File picture(Context c, Device d) {
        AppleModel.Finish f = chosen(c, d);
        File file = f == null ? null : file(c, f.source());
        return file != null && file.length() > 0 ? file : null;
    }

    private static File file(Context c, String source) { return new File(c.getFilesDir(), "finish/" + source + ".png"); }

    static void choose(Context c, String id, AppleModel m, AppleModel.Finish f, Consumer<Boolean> done) {
        LOADER.execute(() -> {
            boolean ok = file(c, f.source()).length() > 0;
            if (!ok) {
                Bitmap b = load(m, f, m.twoViews() ? 2000 : 1200);
                ok = b != null && write(b, file(c, f.source()));
            }
            if (ok) prefs(c).edit().putString("color:" + id, f.id()).apply();
            boolean result = ok;
            MAIN.post(() -> done.accept(result));
        });
    }

    static void forgetColor(Context c, String id) { prefs(c).edit().remove("color:" + id).apply(); }

    static void clear(Context c, String id) { prefs(c).edit().putString("color:" + id, "none").apply(); }

    /** A smaller picture for the choice. Null when Apple cannot be reached. */
    static void preview(Context c, AppleModel m, AppleModel.Finish f, Consumer<Bitmap> done) {
        LOADER.execute(() -> {
            File kept = new File(c.getCacheDir(), "finish/" + f.source() + ".png");
            Bitmap b = kept.length() > 0 ? BitmapFactory.decodeFile(kept.getPath()) : null;
            if (b == null) {
                b = load(m, f, m.twoViews() ? 1200 : 500);
                if (b != null) write(b, kept);
            }
            Bitmap result = b;
            MAIN.post(() -> done.accept(result));
        });
    }

    private static boolean write(Bitmap b, File to) {
        File part = new File(to.getPath() + "." + Thread.currentThread().getId());
        try {
            Files.createDirectories(to.getParentFile().toPath());
            try (OutputStream out = Files.newOutputStream(part.toPath())) {
                b.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            return part.renameTo(to);
        } catch (IOException e) {
            return false;
        } finally {
            part.delete();
        }
    }

    private static Bitmap load(AppleModel m, AppleModel.Finish f, int side) {
        if (!f.source().matches("[A-Za-z0-9_-]{4,80}")) return null;
        HttpsURLConnection net = null;
        try {
            net = (HttpsURLConnection) new URL(HOST + f.source() + "?wid=" + side + "&hei=" + side + "&fmt=png-alpha").openConnection();
            net.setConnectTimeout(WAIT_MS);
            net.setReadTimeout(WAIT_MS);
            net.setInstanceFollowRedirects(false);
            // Android would otherwise tell the model of the phone.
            net.setRequestProperty("User-Agent", "MiHub");
            if (net.getResponseCode() != 200) return null;
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            try (InputStream in = net.getInputStream()) {
                byte[] part = new byte[32_768];
                for (int n; (n = in.read(part)) > 0; ) {
                    if (all.size() + n > MOST) return null;
                    all.write(part, 0, n);
                }
            }
            Bitmap b = BitmapFactory.decodeByteArray(all.toByteArray(), 0, all.size());
            return b == null ? null : m.twoViews() ? Pictures.firstView(Pictures.trim(b)) : Pictures.trim(b);
        } catch (IOException | RuntimeException e) {
            return null;
        } finally {
            if (net != null) net.disconnect();
        }
    }
}

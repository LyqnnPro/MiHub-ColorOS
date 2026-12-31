package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

import dev.ale.mihub.coloros.BuildConfig;

/** Asks GitHub twice a day at most, and only while MiHub is open, whether there is a newer version. Root apps read the same file for the module. */
final class Updates {
    private static final String SOURCE = "https://raw.githubusercontent.com/LyqnnPro/MiHub-ColorOS/main/flash/update.json";
    private static final long PAUSE_MS = 12 * 3600_000L;
    private static final int MAX_BYTES = 8192;

    /** A published version. */
    record Version(int code, String name) {
        static Version read(String json) {
            try {
                JSONObject o = new JSONObject(json);
                String name = o.getString("version");
                // The name becomes a part of a link, so nothing else may be in it.
                return o.getInt("versionCode") > 0 && name.matches("[0-9A-Za-z.-]{1,40}") ? new Version(o.getInt("versionCode"), name) : null;
            } catch (JSONException e) {
                return null;
            }
        }
    }

    private Updates() { }

    private static SharedPreferences saved(Context c) { return c.getSharedPreferences("update", Context.MODE_PRIVATE); }

    /** The newer version, or null. */
    static Version newer(Context c) {
        SharedPreferences s = saved(c);
        int code = s.getInt("code", 0);
        return code > BuildConfig.VERSION_CODE ? new Version(code, s.getString("name", "")) : null;
    }

    /** True once for every new version. */
    static boolean firstTime(Context c, Version v) {
        if (saved(c).getInt("told", 0) >= v.code()) return false;
        saved(c).edit().putInt("told", v.code()).apply();
        return true;
    }

    static boolean due(long last, long now) { return now < last || now - last >= PAUSE_MS; }

    /** Not for the main thread. True if there is news. No connection is no error: the next start asks again. */
    static boolean ask(Context c) {
        SharedPreferences s = saved(c);
        long now = System.currentTimeMillis();
        if (!due(s.getLong("asked", 0), now)) return false;
        HttpsURLConnection net = null;
        try {
            net = (HttpsURLConnection) new URL(SOURCE).openConnection();
            net.setConnectTimeout(8000);
            net.setReadTimeout(8000);
            net.setUseCaches(false);
            // The usual text would name the phone.
            net.setRequestProperty("User-Agent", "MiHub");
            if (net.getResponseCode() != 200) return false;
            Version v;
            try (InputStream in = net.getInputStream()) {
                v = Version.read(new String(in.readNBytes(MAX_BYTES), StandardCharsets.UTF_8));
            }
            if (v == null) return false;
            s.edit().putLong("asked", now).putInt("code", v.code()).putString("name", v.name()).apply();
            return v.code() > BuildConfig.VERSION_CODE;
        } catch (IOException e) {
            return false;
        } finally {
            if (net != null) net.disconnect();
        }
    }
}

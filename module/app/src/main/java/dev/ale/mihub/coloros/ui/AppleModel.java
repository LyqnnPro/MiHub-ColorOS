package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import dev.ale.mihub.coloros.Kind;

/** One of Apple's Bluetooth accessories and the colours it was sold in. Made by tools/apple_catalog.py. */
record AppleModel(int number, String name, Kind kind, boolean noiseControl, boolean twoViews, List<Finish> colors) {
    /** @param source the last part of Apple's address for its picture */
    record Finish(String id, String name, String chinese, int color, String source) {
        String label(Context c) { return Locale.SIMPLIFIED_CHINESE.getLanguage().equals(c.getResources().getConfiguration().getLocales().get(0).getLanguage()) ? chinese : name; }
    }

    private static Map<Integer, AppleModel> all = Map.of();

    static void load(Context c) {
        Map<Integer, AppleModel> out = new TreeMap<>();
        try (InputStream in = c.getAssets().open("apple.json")) {
            JSONObject o = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            for (Iterator<String> i = o.keys(); i.hasNext(); ) {
                String key = i.next();
                JSONObject m = o.getJSONObject(key);
                JSONArray a = m.getJSONArray("colors");
                List<Finish> f = new ArrayList<>();
                for (int k = 0; k < a.length(); k++) {
                    JSONObject v = a.getJSONObject(k);
                    f.add(new Finish(v.getString("id"), v.getString("name"), v.getString("zh"), 0xFF000000 | Integer.parseInt(v.getString("hex"), 16), v.getString("src")));
                }
                int number = Integer.parseInt(key, 16);
                out.put(number, new AppleModel(number, m.getString("name"), Kind.parse(m.getString("kind")), m.getBoolean("anc"), m.getBoolean("two"), f));
            }
        } catch (IOException | JSONException | NumberFormatException e) {
            Log.w("MiHub", "list of Apple models", e);
        }
        all = out;
    }

    static AppleModel of(int number) { return all.get(number); }

    static Collection<AppleModel> all() { return all.values(); }

    boolean isAirPods() { return name.startsWith("AirPods"); }

    Finish finish(String id) {
        for (Finish f : colors) if (f.id.equals(id)) return f;
        return null;
    }
}

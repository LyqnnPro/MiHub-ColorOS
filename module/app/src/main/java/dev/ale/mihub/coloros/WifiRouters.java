package dev.ale.mihub.coloros;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Routers that Mi WiFi knows, in the shape of the Xiaomi Home devices they are listed with. */
final class WifiRouters {
    /** Marks their device number, so a tap opens Mi WiFi. */
    static final String PREFIX = "miwifi:";
    private static final int MOST = 50;

    private WifiRouters() { }

    static boolean is(String did) { return did != null && did.startsWith(PREFIX); }

    /** The serial number stays in Mi WiFi, only this fingerprint leaves it. */
    static String key(String serial) { return OwnRows.idOf("mi-wifi:" + serial); }

    /** Mi WiFi says "RD23" where Xiaomi Home says "xiaomi.router.rd23". */
    static String model(String hardware) {
        String h = hardware == null ? "" : hardware.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        return "xiaomi.router." + (h.isEmpty() ? "unknown" : h);
    }

    /** Names of Xiaomi's own pictures in Mi WiFi, the best one first. The last one is what Mi WiFi shows for models it has no picture of. */
    static List<String> pictures(String hardware) {
        String h = model(hardware).substring("xiaomi.router.".length());
        String like = switch (h) {
            case "r1cm", "r1cl" -> "r1c";
            case "r4av2" -> "r4a";
            case "r4ac", "r4acv2" -> "r4cm";
            default -> h;
        };
        return List.of("common_realism_" + like, "common_realism_new");
    }

    static JSONObject write(String serial, String hardware, String name, Boolean online) throws JSONException {
        return new JSONObject().put("key", key(serial)).put("model", model(hardware)).put("name", name == null ? "" : name).put("online", online);
    }

    static List<HomeDevice> read(String text) throws JSONException {
        List<HomeDevice> out = new ArrayList<>();
        JSONArray list = new JSONArray(text);
        for (int i = 0; i < Math.min(MOST, list.length()); i++) {
            JSONObject o = list.getJSONObject(i);
            if (!o.optString("key").matches("[0-9a-f]{32}")) continue;
            HomeDevice d = HomeDevice.of(PREFIX + o.getString("key"), o.optString("model"), o.optString("name"), null, null,
                    o.has("online") ? o.getBoolean("online") : null);
            if (d != null && d.kind() == Kind.ROUTER) out.add(d);
        }
        return out;
    }

    /**
     * One list without doubles. Nothing but the model is known to both apps, so it counts as the same router only
     * when each app has exactly one of that model. Xiaomi Home's entry stays, "online" in either app is enough.
     */
    static List<HomeDevice> join(List<HomeDevice> homes, List<HomeDevice> routers) {
        List<HomeDevice> out = new ArrayList<>(homes);
        for (HomeDevice r : routers) {
            List<HomeDevice> same = homes.stream().filter(h -> h.model().equalsIgnoreCase(r.model())).toList();
            boolean one = same.size() == 1 && routers.stream().filter(o -> o.model().equals(r.model())).count() == 1;
            if (!one) out.add(same.isEmpty() ? r : r.withPicture(same.get(0).picture()));
            else if (Boolean.TRUE.equals(r.online())) out.set(homes.indexOf(same.get(0)), same.get(0).withOnline(true));
        }
        return out;
    }
}

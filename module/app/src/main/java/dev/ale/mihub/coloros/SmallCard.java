package dev.ale.mihub.coloros;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * ColorOS's older, small "Selected device" widget. My Devices itself sends its layout to the home screen, so the
 * picture can get the free room there. In the newer widget the size of the picture is fixed inside the launcher.
 */
final class SmallCard {
    private static final String ACTION = "com.oplus.mydevices.remotecards.data.RemoteCardsAction";
    private static final String SPEC = "com.oplus.mydevices.domain.entities.model.CardSpec";

    /** Of the height of the widget. ColorOS uses 0.42 and leaves the rest up to the name empty. */
    private static final String ROOM = "0.60";

    interface Cut { String apply(String address) throws IOException; }

    private SmallCard() { }

    static void install(Hooks hooks) throws Exception {
        java.lang.reflect.Method send = Hooks.onlyMethod(hooks.find(ACTION), void.class, String.class, String.class, hooks.find(SPEC), byte[].class, boolean.class);
        hooks.around(send, chain -> {
            Object[] args = chain.getArgs().toArray();
            try {
                String now = new String((byte[]) args[3], StandardCharsets.UTF_8);
                String then = roomy(now, address -> CardPicture.tight(Hooks.appContext(), address));
                if (!then.equals(now)) args[3] = then.getBytes(StandardCharsets.UTF_8);
            } catch (Exception | LinkageError e) {
                hooks.failOnce("small card", e);
            }
            return chain.proceed(args);
        });
    }

    /**
     * The same layout with a larger picture in the middle, if it is one of the owner's pictures. A single battery beside
     * the picture moves below the name, in place of the word "connected", which it says as well. Layouts with several
     * batteries, or in a shape not known here, stay as they are.
     */
    static String roomy(String json, Cut cut) throws JSONException, IOException {
        if (!json.contains(CardPicture.OWN_COPY)) return json;
        JSONObject card = new JSONObject(json);
        JSONObject icon = part(card, "device_icon"), battery = part(card, "multi_battery_view"), state = part(card, "state_area");
        if (icon == null || state == null || !icon.has("layout_constraintHeight_percent") || !icon.optString("src").contains(CardPicture.OWN_COPY)) return json;
        if (battery != null && isShown(battery)) {
            JSONObject word = part(state, "online"), info = part(state, "info");
            if (word == null || info != null && isShown(info) || !isSingle(battery)) return json;
            word.put("text", " ");
            battery.put("layout_constraintTop_toTopOf", "state_area").put("layout_constraintBottom_toBottomOf", "state_area")
                    .put("layout_constraintStart_toStartOf", "parent").put("layout_constraintEnd_toEndOf", "parent")
                    .put("layout_constraintHorizontal_bias", 0).put("layout_marginStart", "16dp").put("layout_marginTop", "0dp");
        }
        icon.put("src", cut.apply(icon.getString("src"))).put("layout_constraintHeight_percent", ROOM)
                .put("layout_marginStart", "0dp").put("layout_marginTop", "8dp").put("layout_constraintEnd_toEndOf", "parent");
        return card.toString();
    }

    private static JSONObject part(JSONObject of, String id) {
        JSONArray parts = of.optJSONArray("child");
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            if (p != null && id.equals(p.optString("id"))) return p;
        }
        return null;
    }

    private static boolean isShown(JSONObject part) { return !"gone".equals(part.optString("visibility")) && !"8".equals(part.optString("visibility")); }

    private static boolean isSingle(JSONObject battery) {
        for (java.util.Iterator<String> k = battery.keys(); k.hasNext(); ) {
            String key = k.next();
            if (key.startsWith("battery") && !key.equals("batterySingle")) return false;
        }
        return battery.has("batterySingle");
    }
}

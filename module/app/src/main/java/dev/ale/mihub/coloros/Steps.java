package dev.ale.mihub.coloros;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** The rules for steps, without Android, so they can be tested. */
public final class Steps {
    /** MiHub's own answer for the Shelf. Only the Shelf gets one. */
    public static final String AUTHORITY = "dev.ale.mihub.coloros.steps", TODAY = "today";
    public static final String STEPS = "steps", KCAL = "kcal", METRES = "metres";
    public static final String SHELF = "com.coloros.assistantscreen";

    /** Where the Shelf asks for steps. The first is OPPO Health, the others are the phone's own counter. */
    private static final String HEALTH = "content://com.heytap.health.sporthealthprovider/assistantScreen/sport";
    private static final String[] COUNTERS = {"content://com.oplus.healthservice.stepprovider/day_statistic",
            "content://com.coloros.healthservice.stepprovider/day_statistic", "content://com.coloros.assistantscreen.stepprovider/day_statistic"};

    private Steps() { }

    static boolean isHealth(String uri) { return HEALTH.equals(uri); }

    static boolean isCounter(String uri) {
        for (String c : COUNTERS) if (c.equals(uri)) return true;
        return false;
    }

    /**
     * Health Connect already joins watch and phone. The phone's own number may be in there or not, so the two are never
     * added: that would count the same walk twice. The larger one is the better one.
     */
    static long best(long stock, long joined) { return Math.max(stock, joined); }

    /** The Shelf also asks for older days. Those stay as they are. The date is written in different ways, so only digits count. */
    static boolean isDay(String text, LocalDate day) {
        return text != null && text.replaceAll("[^0-9]", "").equals(day.format(DateTimeFormatter.BASIC_ISO_DATE));
    }

    /** The answer of the counter as text: a list with one entry for each day. The same text: ColorOS had the larger number. Null: not understood. */
    static String raise(String json, LocalDate day, long joined) {
        try {
            JSONArray list = new JSONArray(json);
            boolean found = false, changed = false;
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null || !isDay(o.optString("date"), day) || !o.has("offset")) continue;
                found = true;
                if (o.optLong("offset") >= joined) continue;
                o.put("offset", joined);
                changed = true;
            }
            return changed ? list.toString() : found ? json : null;
        } catch (JSONException e) {
            return null;
        }
    }
}

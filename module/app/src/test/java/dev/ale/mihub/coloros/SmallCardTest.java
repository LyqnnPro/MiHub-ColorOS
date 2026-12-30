package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class SmallCardTest {
    private static final String OWN = "content://com.oplus.mydevices.fileprovider/deviceIcon/IMG_mihub_own_ab_1.webp";

    private static JSONObject part(String id, Object... more) throws Exception {
        JSONObject o = new JSONObject().put("id", id);
        for (int i = 0; i < more.length; i += 2) o.put((String) more[i], more[i + 1]);
        return o;
    }

    private static JSONObject battery(String... kinds) throws Exception {
        JSONObject o = part("multi_battery_view", "visibility", "visible", "layout_constraintTop_toTopOf", "parent");
        for (String k : kinds) o.put(k, new JSONObject().put("value", "98"));
        return o;
    }

    private static String card(String picture, JSONObject battery, String info) throws Exception {
        JSONArray parts = new JSONArray().put(part("card_to_detail"))
                .put(part("device_icon", "src", picture, "layout_constraintHeight_percent", "0.42")).put(part("device_name", "text", "x"));
        if (battery != null) parts.put(battery);
        parts.put(part("state_area", "child", new JSONArray().put(part("online", "text", "Connected")).put(part("info", "visibility", info))));
        return part("card", "child", parts).toString();
    }

    private static JSONObject at(String card, int i) throws Exception { return new JSONObject(card).getJSONArray("child").getJSONObject(i); }

    @Test public void givesTheOwnersPictureTheFreeRoom() throws Exception {
        String c = SmallCard.roomy(card(OWN, null, "gone"), a -> a + "?");
        assertEquals("0.60", at(c, 1).getString("layout_constraintHeight_percent"));
        assertEquals("parent", at(c, 1).getString("layout_constraintEnd_toEndOf"));
        assertEquals(OWN + "?", at(c, 1).getString("src"));
        assertEquals("x", at(c, 2).getString("text"));
        assertEquals("Connected", at(c, 3).getJSONArray("child").getJSONObject(0).getString("text"));
    }

    @Test public void movesASingleBatteryBelowTheName() throws Exception {
        String c = SmallCard.roomy(card(OWN, battery("batterySingle"), "gone"), a -> a);
        assertEquals("state_area", at(c, 3).getString("layout_constraintTop_toTopOf"));
        assertEquals(" ", at(c, 4).getJSONArray("child").getJSONObject(0).getString("text"));
    }

    @Test public void leavesEverythingElseAlone() throws Exception {
        for (String c : new String[]{
                card(OWN.replace("own", "face"), battery("batterySingle"), "gone"),
                card(OWN, battery("batteryLeft", "batteryRight"), "gone"),
                card(OWN, battery("batterySingle", "batteryBox"), "gone"),
                card(OWN, battery(), "gone"),
                card(OWN, battery("batterySingle"), "visible"),
                card(OWN, null, "gone").replace("layout_constraintHeight_percent", "other")})
            assertSame(c, SmallCard.roomy(c, a -> a));
    }
}

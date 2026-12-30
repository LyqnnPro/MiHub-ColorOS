package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.junit.Test;

import java.util.List;

public class WifiRoutersTest {
    interface Request<T> { }
    public static class Item { }
    public static class Other { }
    public static class Bridge {
        public void a(List<Other> list) { }
        public void b(List<Item> list) { }
        private void c(List<Item> list) { }
        public static Request<Item> d(Object callback) { return null; }
        public static Request<Other> e(Object callback) { return null; }
    }

    private static List<HomeDevice> wifi(Object... parts) throws Exception {
        JSONArray a = new JSONArray();
        for (int i = 0; i < parts.length; i += 3) a.put(WifiRouters.write((String) parts[i], (String) parts[i + 1], "Router", (Boolean) parts[i + 2]));
        return WifiRouters.read(a.toString());
    }

    private static HomeDevice home(String did, String model, Boolean online) {
        return HomeDevice.of(did, model, "Living room", null, "https://x/y.png", online);
    }

    @Test public void keepsTheSerialNumberInside() throws Exception {
        String text = WifiRouters.write("12345/A1B2C3D4", "RD23", "Router", true).toString();
        assertFalse(text.contains("12345") || text.contains("A1B2C3D4"));
        HomeDevice d = wifi("12345/A1B2C3D4", "RD23", true).get(0);
        assertEquals("xiaomi.router.rd23", d.model());
        assertTrue(d.fromWifi());
        assertEquals(Boolean.TRUE, d.online());
        assertNull(wifi("1", "RD23", null).get(0).online());
    }

    @Test public void ignoresWhatIsNoRouterEntry() throws Exception {
        assertTrue(WifiRouters.read("[]").isEmpty());
        assertTrue(WifiRouters.read("[{\"key\":\"x\",\"model\":\"xiaomi.router.a\"},{\"key\":\"" + WifiRouters.key("1") + "\",\"model\":\"a.camera.b\"}]").isEmpty());
        assertEquals(Kind.ROUTER, wifi("1", null, true).get(0).kind());
    }

    @Test public void showsTheSameRouterOnce() throws Exception {
        List<HomeDevice> out = WifiRouters.join(List.of(home("1", "xiaomi.router.rd23", false)), wifi("a", "RD23", true, "b", "RA67", false));
        assertEquals(2, out.size());
        assertEquals("1", out.get(0).did());
        assertEquals("online in Mi WiFi is enough", Boolean.TRUE, out.get(0).online());
        assertTrue(out.get(1).fromWifi());
    }

    @Test public void twoOfOneModelStayApart() throws Exception {
        List<HomeDevice> out = WifiRouters.join(List.of(home("1", "xiaomi.router.rd23", false)), wifi("a", "RD23", true, "b", "RD23", false));
        assertEquals(3, out.size());
        assertEquals(Boolean.FALSE, out.get(0).online());
        assertEquals("the official picture fits every router of this model", "https://x/y.png", out.get(1).picture());
    }

    @Test public void takesThePictureOfTheModel() {
        assertEquals("common_realism_ra67", WifiRouters.pictures("RA67").get(0));
        assertEquals("common_realism_r4cm", WifiRouters.pictures("R4AC").get(0));
        assertEquals("common_realism_new", WifiRouters.pictures("RD99").get(1));
    }

    @Test public void onlyClearWordsCount() {
        assertEquals(Boolean.TRUE, MiWifiHooks.online("online"));
        assertEquals(Boolean.FALSE, MiWifiHooks.online("offline"));
        assertNull(MiWifiHooks.online("timeout"));
        assertNull(MiWifiHooks.online(""));
    }

    @Test public void findsMethodsByWhatTheyCarry() throws Exception {
        assertEquals("b", MiWifiHooks.taking(Bridge.class, Item.class).getName());
        assertEquals("d", MiWifiHooks.returning(Bridge.class, Item.class).getName());
        assertThrows(NoSuchMethodException.class, () -> MiWifiHooks.taking(Bridge.class, String.class));
    }
}

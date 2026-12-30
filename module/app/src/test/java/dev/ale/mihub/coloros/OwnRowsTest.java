package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public class OwnRowsTest {
    private static final String MAC = "AA:BB:CC:DD:EE:FF";

    private static final class MapStore implements OwnRows.Store {
        final Map<String, String> data = new HashMap<>();
        public Map<String, String> load() { return new HashMap<>(data); }
        public void put(String k, String v) { data.put(k, v); }
        public void remove(Collection<String> keys) { keys.forEach(data::remove); }
    }

    @Test public void idIsLowerCaseMd5OfAddress() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", OwnRows.idOf("abc"));
    }

    @Test public void onlyClaimedDevicesAreStored() {
        OwnRows rows = new OwnRows(new MapStore());
        String id = OwnRows.idOf(MAC);
        assertFalse(rows.put(id, "{}"));
        rows.claim(MAC);
        assertTrue(rows.isOwnMac(MAC));
        assertTrue(rows.put(id, "{}"));
        assertFalse("unchanged row reports no change", rows.put(id, "{}"));
    }

    @Test public void encryptedTextIsRefused() {
        OwnRows rows = new OwnRows(new MapStore());
        rows.claim(MAC);
        assertFalse(rows.put(OwnRows.idOf(MAC), "c29tZQ==|IV|aXY="));
        assertTrue(rows.all().isEmpty());
    }

    @Test public void claimAndRowsSurviveRestart() {
        MapStore store = new MapStore();
        OwnRows first = new OwnRows(store);
        first.claim(MAC);
        first.put(OwnRows.idOf(MAC), "{\"a\":1}");
        OwnRows second = new OwnRows(store);
        assertTrue(second.isOwnMac(MAC));
        assertEquals("{\"a\":1}", second.get(OwnRows.idOf(MAC)));
    }

    @Test public void savedCardWithoutPictureIsRepaired() {
        MapStore store = new MapStore();
        store.data.put(OwnRows.OWN + "a", "1");
        store.data.put(OwnRows.HOME + "a", "1\nx.router.y");
        store.data.put(OwnRows.ROW + "a", "{\"name\":\"n\"}");
        store.data.put(OwnRows.OWN + "b", "1");
        store.data.put(OwnRows.HOME + "b", "2\nx.router.y");
        store.data.put(OwnRows.ROW + "b", "{\"icon\":\"https://x/y.png\"}");
        store.data.put(OwnRows.OWN + "c", "1");
        store.data.put(OwnRows.ROW + "c", "{\"name\":\"bluetooth\"}");
        OwnRows rows = new OwnRows(store);
        assertTrue(rows.get("a").contains("\"icon\":\"\""));
        assertEquals("{\"icon\":\"https://x/y.png\"}", rows.get("b"));
        assertEquals("{\"name\":\"bluetooth\"}", rows.get("c"));
    }

    @Test public void deleteAndClearKeepTheClaim() {
        MapStore store = new MapStore();
        OwnRows rows = new OwnRows(store);
        String id = OwnRows.idOf(MAC);
        rows.claim(MAC);
        rows.put(id, "{}");
        assertEquals(1, rows.delete(id));
        assertEquals(0, rows.delete(id));
        rows.put(id, "{}");
        assertEquals(1, rows.clear());
        assertTrue(new OwnRows(store).all().isEmpty());
        assertTrue(rows.isOwnMac(MAC));
    }

    @Test public void nothingIsOwnByDefault() {
        OwnRows rows = new OwnRows(new MapStore());
        assertFalse(rows.isOwnMac(null));
        assertFalse(rows.isOwnMac(""));
        assertFalse(rows.isOwnId(null));
    }

    @Test public void panelIconsOnlyForOurEntries() {
        OwnRows rows = new OwnRows(new MapStore());
        rows.setKind(MAC, Kind.WATCH);
        assertNull(rows.icon(OwnRows.idOf(MAC)));
        rows.claim(MAC);
        rows.setKind(MAC, Kind.WATCH);
        assertEquals("icon_watch", rows.icon(OwnRows.idOf(MAC)).toString());
        rows.claimHome("card", "42", "xiaomi.router.rd23");
        assertEquals(IconSpec.WIRELESS, rows.icon("card").toString());
        assertNull(rows.icon("stock"));
    }

    @Test public void ownerChoicesWinAndCanBeUndone() {
        MapStore store = new MapStore();
        OwnRows rows = new OwnRows(store);
        assertTrue("also for cards ColorOS made itself", rows.setPick("stock", "icon_tv"));
        assertEquals("icon_tv", new OwnRows(store).icon("stock").lit());
        assertFalse(rows.setPick("stock", "../x y"));
        assertEquals("icon_tv", rows.icon("stock").lit());
        assertTrue(rows.setPick("stock", null));
        assertNull(new OwnRows(store).icon("stock"));
    }

    @Test public void hiddenDevicesStayOursButAreNotListed() {
        MapStore store = new MapStore();
        OwnRows rows = new OwnRows(store);
        String id = OwnRows.idOf(MAC);
        rows.claim(MAC);
        rows.put(id, "{}");
        rows.setShown(id, false);
        assertTrue("protection against unpairing stays", rows.isOwnId(id));
        assertTrue(rows.all().isEmpty());
        assertNull(rows.get(id));
        assertTrue(rows.has(id));
        assertEquals(1, rows.delete(id));
        rows.setShown(id, true);
        assertTrue(new OwnRows(store).shown(id, false));
        assertTrue(rows.shown("other", true));
    }

    @Test public void damagedRowsAreDropped() {
        MapStore store = new MapStore();
        store.data.put(OwnRows.OWN + "a", "1");
        store.data.put(OwnRows.ROW + "a", "{\"cut of");
        assertTrue(new OwnRows(store).all().isEmpty());
        assertFalse(store.data.containsKey(OwnRows.ROW + "a"));
    }

    @Test public void homeDevicesKeepTheirTarget() {
        MapStore store = new MapStore();
        OwnRows rows = new OwnRows(store);
        rows.claimHome("card", "42", "a.camera.b");
        assertTrue(rows.isOwnId("card"));
        assertTrue(rows.put("card", "{}"));
        assertEquals(java.util.List.of("card"), new OwnRows(store).homeIds());
        assertArrayEquals(new String[]{"42", "a.camera.b"}, OwnRows.parseHome(store.data.get(OwnRows.HOME + "card")));
        assertNull(OwnRows.parseHome(null));
        assertNull(OwnRows.parseHome("broken"));
    }
}

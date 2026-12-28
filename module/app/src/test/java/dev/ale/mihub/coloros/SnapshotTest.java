package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class SnapshotTest {
    private static Snapshot of(String mac, int battery, String picture) {
        return new Snapshot(mac, null, battery, null, picture, Snapshot.Kind.WEARABLE);
    }

    @Test public void unknownBatteryIsNeverAPercentage() {
        assertFalse(of("aa:bb:cc:dd:ee:ff", -1, null).hasBattery());
        assertFalse(of("aa:bb:cc:dd:ee:ff", 101, null).hasBattery());
        assertTrue(of("aa:bb:cc:dd:ee:ff", 0, null).hasBattery());
    }

    @Test public void addressIsCheckedAndUpperCased() {
        assertEquals("AA:BB:CC:DD:EE:FF", of(" aa:bb:cc:dd:ee:ff ", 5, null).mac());
        assertFalse(of("not a mac", 5, null).isValid());
        assertFalse(of(null, 5, null).isValid());
    }

    @Test public void onlySecurePicturesAreKept() {
        assertNull(of("aa:bb:cc:dd:ee:ff", 5, "http://x/y.png").picture());
        assertNull(of("aa:bb:cc:dd:ee:ff", 5, "content://x").picture());
        assertEquals("https://x/y.png", of("aa:bb:cc:dd:ee:ff", 5, "https://x/y.png").picture());
    }

    @Test public void partsHaveOneShape() {
        for (String s : new String[]{"80,75,60", "80,-1,100"}) assertEquals(s, new Snapshot("aa:bb:cc:dd:ee:ff", null, 5, s, null, Snapshot.Kind.BUDS).parts());
        for (String s : new String[]{null, "", "80,75", "x,1,2"}) assertEquals("", new Snapshot("aa:bb:cc:dd:ee:ff", null, 5, s, null, Snapshot.Kind.BUDS).parts());
    }

    @Test public void logsHideTheAddress() { assertEquals("**:EE:FF", Snapshot.mask("AA:BB:CC:DD:EE:FF")); }
}

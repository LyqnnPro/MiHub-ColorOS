package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Set;

public class AccessoriesTest {
    private static final Set<String> NONE = Set.of();
    private static final Set<String> WEAR = Set.of("cc353442-be58-4ea2-876e-11d8d6976366");
    private static final Set<String> BUDS = Set.of(Kind.UUID_BUDS);

    @Test public void watchIsAcceptedAndOpensXiaomiWear() {
        assertTrue(Accessories.isXiaomi(0x0704, "Renamed watch", WEAR));
        assertEquals(Kind.WATCH, Kind.ofBluetooth(0x0704, "Xiaomi Watch S1 1234", NONE));
        assertEquals(Kind.WATCH, Kind.ofBluetooth(0x0704, "Renamed", WEAR));
    }

    @Test public void budsAndSpeakersAreAcceptedButAreNotWearables() {
        assertTrue(Accessories.isXiaomi(0x0418, "My buds", BUDS));
        assertTrue(Accessories.isXiaomi(0x0414, "Mi Portable Speaker", NONE));
        assertEquals(Kind.BUDS, Kind.ofBluetooth(0x0418, "Redmi Buds 6 Pro", BUDS));
        assertEquals(Kind.SPEAKER, Kind.ofBluetooth(0x0414, "Anything", NONE));
        assertEquals(Kind.HEADPHONES, Kind.ofBluetooth(0x0418, "Redmi Neckband", NONE));
        // From a report: over-ear headphones with the device class of earbuds.
        assertEquals(Kind.HEADPHONES, Kind.ofBluetooth(0x0404, "Soundcore Life Q30", NONE));
        assertEquals(Kind.BUDS, Kind.ofBluetooth(0x0404, "Soundcore Liberty 4", NONE));
        assertEquals("a speaker stays one", Kind.SPEAKER, Kind.ofBluetooth(0x0414, "Major IV", NONE));
    }

    @Test public void bandsWithoutClassAreAccepted() {
        assertTrue(Accessories.isXiaomi(0x1F00, "Xiaomi Smart Band 9 1234", NONE));
        assertEquals("opens the fitness app, not the headphone page", Kind.BAND, Kind.ofBluetooth(0x1F00, "Xiaomi Smart Band 9 1234", NONE));
        assertEquals(Kind.WATCH, Kind.ofBluetooth(0x1F00, "Husband's watch", NONE));
    }

    @Test public void gamepadsKeyboardsAndMice() {
        assertTrue(Accessories.isXiaomi(0x0508, "Xiaomi Gamepad Elite", NONE));
        assertEquals(Kind.GAMEPAD, Kind.ofBluetooth(0x0508, "x", NONE));
        assertEquals(Kind.KEYBOARD, Kind.ofBluetooth(0x0540, "x", NONE));
        assertEquals(Kind.MOUSE, Kind.ofBluetooth(0x0580, "x", NONE));
        assertEquals(Kind.BLUETOOTH, Kind.ofBluetooth(0x0104, "Some laptop", NONE));
    }

    @Test public void phonesComputersAndTvsAreNot() {
        assertFalse(Accessories.isXiaomi(0x020C, "Xiaomi 15", WEAR));
        assertFalse(Accessories.isXiaomi(0x010C, "Redmi Book", NONE));
        assertFalse(Accessories.isXiaomi(0x043C, "Xiaomi TV", NONE));
    }

    @Test public void otherBrandsAreNot() {
        assertFalse(Accessories.isXiaomi(0x0418, "AirPods Pro", NONE));
        assertFalse(Accessories.isXiaomi(0x0704, "Galaxy Watch", NONE));
        assertFalse(Accessories.isXiaomi(0x0418, "Mix speaker", NONE));
        assertFalse(Accessories.isXiaomi(0x0418, null, NONE));
    }
}

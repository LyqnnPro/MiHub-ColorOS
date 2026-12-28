package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Map;
import java.util.Set;

public class BrandTest {
    private static final Set<String> NONE = Set.of(), SERIAL = Set.of(Brand.UUID_SERIAL);
    private static final int WATCH = 0x0704, AUDIO = 0x0418, NO_CLASS = 0x1F00;

    @Test public void makersByName() {
        Map.of("Galaxy Watch7 (AB12)", Brand.SAMSUNG, "HUAWEI WATCH GT 5-123", Brand.HUAWEI, "HONOR Band 9", Brand.HONOR, "Amazfit GTR 4", Brand.AMAZFIT,
                "Forerunner 265", Brand.GARMIN, "Pixel Watch 3", Brand.GOOGLE, "Versa 4", Brand.FITBIT, "OnePlus Watch 2", Brand.OPPO, "Redmi Buds 6", Brand.XIAOMI,
                "realme Buds Air 6", Brand.OPPO).forEach((name, brand) -> assertEquals(name, brand, Brand.of(name, NONE)));
        for (String n : new String[]{null, "", "JBL Charge 5", "Sony WH-1000XM5", "Mix speaker", "AirPods Pro", "Honorable speaker"}) assertNull(n, Brand.of(n, NONE));
    }

    @Test public void makersInChinese() {
        assertEquals(Brand.HUAWEI, Brand.of("华为 FreeBuds", NONE));
        assertEquals(Brand.HUAWEI, Brand.of("华为", NONE));
        assertEquals(Brand.OPPO, Brand.of("真我 Buds", NONE));
        assertEquals(Brand.GARMIN, Brand.of("fēnix 8", NONE));
        assertNull("one longer word", Brand.of("荣耀之星", NONE));
        assertEquals(Brand.FITBIT, Brand.of("Fitbit", NONE));
        assertNull(Brand.of("Charge 5 speaker", NONE));
    }

    /** Android refuses these options of Java's patterns, and only a phone would show it (beta 9 did). */
    @Test public void noPatternOptionsThatAndroidRefuses() throws Exception {
        try (var files = java.nio.file.Files.walk(java.nio.file.Path.of("src/main/java"))) {
            var sources = files.filter(f -> f.toString().endsWith(".java")).toList();
            assertTrue(sources.size() > 30);
            for (var f : sources) {
                String text = java.nio.file.Files.readString(f);
                for (String bad : new String[]{"UNICODE_CHARACTER_CLASS", "CANON_EQ", "(?U)"}) assertFalse(f + " uses " + bad, text.contains(bad));
            }
        }
    }

    @Test public void renamedEarbudsAreKnownByTheirService() {
        assertEquals(Brand.SAMSUNG, Brand.of("My ears", Set.of(Brand.UUID_SAMSUNG)));
        assertEquals(Brand.XIAOMI, Brand.of("Galaxy", Set.of(Kind.UUID_BUDS)));
    }

    @Test public void watchesOfOthersGetACardTheOppoFamilyDoesNot() {
        for (String n : new String[]{"Galaxy Watch7", "HUAWEI WATCH GT 5", "Suunto Race", "Xiaomi Watch S1"}) assertTrue(n, Accessories.isOurs(WATCH, n, NONE));
        for (String n : new String[]{"OPPO Watch X2", "OnePlus Watch 2", "realme Watch S"}) assertFalse(n, Accessories.isOurs(WATCH, n, NONE));
        assertFalse("ColorOS shows it already", Accessories.isOurs(AUDIO, "Galaxy Buds3 Pro", Set.of(Brand.UUID_SAMSUNG)));
        assertFalse(Accessories.isOurs(0x020C, "Galaxy S26", NONE));
    }

    @Test public void bandsWithoutClassOrWord() {
        assertEquals(Kind.BAND, Kind.ofBluetooth(NO_CLASS, "Galaxy Fit3 (12AB)", NONE));
        assertEquals(Kind.BAND, Kind.ofBluetooth(NO_CLASS, "Charge 6", NONE));
        assertEquals(Kind.WATCH, Kind.ofBluetooth(NO_CLASS, "Forerunner 265", NONE));
        assertEquals(Kind.WATCH, Kind.ofBluetooth(NO_CLASS, "Amazfit Balance", NONE));
        assertEquals(Kind.BUDS, Kind.ofBluetooth(AUDIO, "HUAWEI FreeClip 2", NONE));
        assertEquals(Kind.SPEAKER, Kind.ofBluetooth(0x0414, "Charge 5", NONE));
    }

    private static String line(Brand b, Kind k, Set<String> uuids) {
        BudsLink.Line l = BudsLink.lineOf(b, k, uuids);
        return l == null ? null : l.uuid();
    }

    @Test public void onlyKnownLanguagesAreSpoken() {
        assertEquals(Kind.UUID_BUDS, line(Brand.XIAOMI, Kind.BUDS, Set.of(Kind.UUID_BUDS)));
        assertEquals(Brand.UUID_SAMSUNG, line(Brand.SAMSUNG, Kind.BUDS, Set.of(Brand.UUID_SAMSUNG, Brand.UUID_SERIAL)));
        assertEquals(Brand.UUID_SAMSUNG_2019, line(Brand.SAMSUNG, Kind.BUDS, Set.of(Brand.UUID_SAMSUNG_2019, Brand.UUID_SERIAL)));
        assertEquals(Brand.UUID_SERIAL, line(Brand.SAMSUNG, Kind.BUDS, SERIAL));
        assertEquals(Brand.UUID_SERIAL, line(Brand.HUAWEI, Kind.HEADPHONES, SERIAL));
        assertNull("a watch is left to its app", line(Brand.HUAWEI, Kind.WATCH, SERIAL));
        assertNull(line(Brand.SAMSUNG, Kind.BUDS, NONE));
        assertNull(line(Brand.XIAOMI, Kind.BUDS, SERIAL));
        for (Brand b : new Brand[]{null, Brand.OPPO, Brand.GOOGLE}) assertNull(line(b, Kind.BUDS, SERIAL));
    }
}

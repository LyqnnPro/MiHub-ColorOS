package dev.ale.mihub.coloros;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class AirPodsFinishTest {
    private static byte[] bytes(String hex) {
        String[] p = hex.split(" ");
        byte[] b = new byte[p.length];
        for (int i = 0; i < p.length; i++) b[i] = (byte) Integer.parseInt(p[i], 16);
        return b;
    }

    /** Recordings published in the tests of CAPod. */
    @Test
    public void readsRealMessages() {
        assertEquals("midnight", AirPodsFinish.name(bytes("07 19 01 1F 20 2B 05 80 03 12 C5 2E 8B F9 9A 7E 19 7B 63 0F 30 6E D7 3B E2 EC 32")));
        assertEquals("space_gray", AirPodsFinish.name(bytes("07 19 01 0A 20 62 04 80 01 0F 40 0D 70 50 16 F2 40 83 16 BF 10 16 34 9B 74 84 E8")));
        assertEquals("sky_blue", AirPodsFinish.name(bytes("07 19 01 0A 20 23 07 80 03 03 65 1F 28 32 D0 D9 71 43 00 9A 40 E7 6B EA 6C 2C FB")));
    }

    @Test
    public void ignoresOthers() {
        assertNull(AirPodsFinish.name(bytes("07 19 01 0E 20 2B 05 80 03 00 C5")));
        assertNull(AirPodsFinish.name(bytes("07 19 01 1F 20 2B 05 80 03 77 C5")));
        assertNull(AirPodsFinish.name(bytes("07 19 05 1F 20 2B 05 80 03 12 C5")));
        assertNull(AirPodsFinish.name(bytes("10 05 01")));
        assertNull(AirPodsFinish.name(null));
    }
}

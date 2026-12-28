package dev.ale.mihub.coloros;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Set;

public class AirPodsHooksTest {
    private static final String AUDIO = "0000110b-0000-1000-8000-00805f9b34fb", HEADSET = "00001108-0000-1000-8000-00805f9b34fb",
            CHIP = "00000000-0000-0000-0099-aabbccddeeff", SERIAL = "00001101-0000-1000-8000-00805f9b34fb";

    @Test
    public void acceptsMaxWithItsExtraServices() {
        assertTrue(AirPodsHooks.isMax("Someone's AirPods Max", Set.of(AUDIO, HEADSET, CHIP, AirPodsHooks.AIRPODS)));
    }

    @Test
    public void batteryFillsOnlyAGap() {
        int[] none = {-1, -1, -1, 0, 0, 0};
        org.junit.Assert.assertArrayEquals(new int[]{70, 0, -1, 2, 0, 0}, AirPodsHooks.battery(none, 70));
        org.junit.Assert.assertNull(AirPodsHooks.battery(none, -1));
        org.junit.Assert.assertNull(AirPodsHooks.battery(new int[]{55, -1, -1, 2, 0, 0}, 70));
    }

    @Test
    public void overEarHasOneBattery() {
        org.junit.Assert.assertArrayEquals(new int[]{78, 0, -1, 2, -1, -1}, AirPodsHooks.oneBattery(new int[]{78, -1, -1, 2, -1, -1}));
        int[] both = {78, 60, 90, 2, 2, 2}, none = {-1, -1, -1, 0, 0, 0};
        org.junit.Assert.assertSame(both, AirPodsHooks.oneBattery(both));
        org.junit.Assert.assertSame(none, AirPodsHooks.oneBattery(none));
    }

    @Test
    public void maxIsNeverTakenForEarbuds() {
        int none = 0, pro2 = 1149, max = 1639, unknown = -1;
        for (int said : new int[]{none, pro2, max, unknown}) for (boolean open : new boolean[]{true, false}) for (boolean refused : new boolean[]{true, false})
            org.junit.Assert.assertNotEquals(said + " " + open + " " + refused, 0, AirPodsHooks.maxFeatures(said, open, refused) & 2);
        org.junit.Assert.assertEquals(max, AirPodsHooks.maxFeatures(none, true, false));
        org.junit.Assert.assertEquals(max, AirPodsHooks.maxFeatures(pro2, true, false));
        org.junit.Assert.assertEquals(unknown, AirPodsHooks.maxFeatures(none, false, false));
        org.junit.Assert.assertEquals(3, AirPodsHooks.maxFeatures(max, false, true));
    }

    @Test
    public void aContradictionIsLeftToColorOs() {
        assertTrue(AirPodsHooks.unsure("AirPods Pro 2", "Someone's AirPods Max"));
        assertTrue(AirPodsHooks.unsure(null, "AirPods Max"));
        assertFalse(AirPodsHooks.unsure("AirPods Max", "AirPods Max"));
        assertFalse(AirPodsHooks.unsure("AirPods Pro 2", "Someone's AirPods Pro"));
        assertFalse(AirPodsHooks.unsure("AirPods Pro 2", null));
    }

    @Test
    public void leavesEverythingElseToColorOs() {
        assertFalse(AirPodsHooks.isMax("AirPods Pro", Set.of(AUDIO, AirPodsHooks.AIRPODS)));
        assertFalse(AirPodsHooks.isMax("AirPods Max", Set.of(AUDIO)));
        assertFalse(AirPodsHooks.isMax("AirPods Max", Set.of(AUDIO, SERIAL, AirPodsHooks.AIRPODS)));
        assertFalse(AirPodsHooks.isMax(null, Set.of(AirPodsHooks.AIRPODS)));
    }
}

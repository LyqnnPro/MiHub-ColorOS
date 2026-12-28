package dev.ale.mihub.coloros;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AirPodsCardsTest {
    private static boolean overEar(String model) { return (AirPodsCards.features(model) & 2) != 0; }

    @Test
    public void onlyMaxIsOverEar() {
        assertEquals(true, overEar("AirPods Max"));
        for (String m : new String[]{"AirPods 1", "AirPods 2", "AirPods 3", "AirPods 4", "AirPods 4 (ANC)", "AirPods 5", "AirPods Pro 1", "AirPods Pro 2", "AirPods Pro 3"})
            assertEquals(m, false, overEar(m));
    }

    @Test
    public void otherDevicesStayUnknown() {
        assertEquals(-1, AirPodsCards.features(null));
        assertEquals(-1, AirPodsCards.features("Unknown"));
    }
}

package dev.ale.mihub.coloros;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class OfflineCheckTest {
    private final OfflineCheck check = new OfflineCheck();

    @Test
    public void onlineAndUnknownPassThrough() {
        assertEquals(true, check.settle("a", true, 0));
        assertNull(check.settle("a", null, 1));
    }

    @Test
    public void offlineNeedsASecondLaterAnswer() {
        assertNull(check.settle("a", false, 0));
        assertNull(check.settle("a", false, 3_000));
        assertEquals(false, check.settle("a", false, OfflineCheck.WAIT_MS));
        assertEquals(false, check.settle("a", false, OfflineCheck.WAIT_MS + 1));
    }

    @Test
    public void onlineInBetweenStartsOver() {
        assertNull(check.settle("a", false, 0));
        assertEquals(true, check.settle("a", true, 5_000));
        assertNull(check.settle("a", false, 20_000));
    }

    @Test
    public void devicesDoNotMixUp() {
        assertNull(check.settle("a", false, 0));
        assertNull(check.settle("b", false, OfflineCheck.WAIT_MS));
    }
}

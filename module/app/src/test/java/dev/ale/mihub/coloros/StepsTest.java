package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.junit.Test;

import java.time.LocalDate;

public class StepsTest {
    private static final LocalDate DAY = LocalDate.of(2026, 1, 5);

    @Test public void walksAreNeverCountedTwice() {
        assertEquals(5000, Steps.best(5000, 3200));
        assertEquals(6100, Steps.best(5000, 6100));
        assertEquals(0, Steps.best(0, 0));
    }

    @Test public void onlyTodayIsChanged() {
        assertTrue(Steps.isDay("2026-01-05", DAY));
        assertTrue(Steps.isDay("20260105", DAY));
        assertTrue(Steps.isDay("date = '2026-01-05'", DAY));
        assertFalse(Steps.isDay("2026-01-04", DAY));
        assertFalse(Steps.isDay("day_date=?", DAY));
        assertFalse(Steps.isDay(null, DAY));
    }

    @Test public void onlyTheStepAddressesAreTouched() {
        assertTrue(Steps.isHealth("content://com.heytap.health.sporthealthprovider/assistantScreen/sport"));
        assertFalse(Steps.isHealth("content://com.heytap.health.sporthealthprovider/open/sleepData"));
        assertTrue(Steps.isCounter("content://com.oplus.healthservice.stepprovider/day_statistic"));
        assertFalse(Steps.isCounter("content://com.oplus.healthservice.stepprovider/step_data"));
    }

    @Test public void raisesTheTextAnswer() throws Exception {
        String json = "[{\"date\":\"2026-01-05\",\"step\":900,\"offset\":800,\"offsetRun\":10,\"offsetWalk\":700},{\"date\":\"2026-01-04\",\"offset\":5}]";
        JSONArray out = new JSONArray(Steps.raise(json, DAY, 4000));
        assertEquals(4000, out.getJSONObject(0).getInt("offset"));
        assertEquals(700, out.getJSONObject(0).getInt("offsetWalk"));
        assertEquals(5, out.getJSONObject(1).getInt("offset"));
    }

    @Test public void leavesBetterOrBrokenAnswersAlone() {
        String more = "[{\"date\":\"2026-01-05\",\"offset\":5000}]";
        assertEquals(more, Steps.raise(more, DAY, 4000));
        assertNull(Steps.raise("[{\"date\":\"2026-01-04\",\"offset\":5}]", DAY, 4000));
        assertNull(Steps.raise("[{\"date\":\"2026-01-05\"}]", DAY, 4000));
        assertNull(Steps.raise("not json", DAY, 4000));
    }
}

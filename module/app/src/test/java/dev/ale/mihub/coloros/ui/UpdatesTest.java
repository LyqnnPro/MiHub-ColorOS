package dev.ale.mihub.coloros.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;


public class UpdatesTest {
    @Test
    public void readsTheFile() {
        assertEquals(new Updates.Version(123, "1.0.0-beta23"), Updates.Version.read("{\"version\": \"1.0.0-beta23\", \"versionCode\": 123, \"zipUrl\": \"x\"}"));
    }

    @Test
    public void refusesWhatIsNotAVersion() {
        for (String s : new String[]{"", "<html>404</html>", "{}", "{\"version\":\"1\"}", "{\"version\":\"1\",\"versionCode\":0}", "{\"version\":\"\",\"versionCode\":5}",
                "{\"version\":\"../../evil\",\"versionCode\":5}", "{\"version\":\"1 2\",\"versionCode\":5}"}) assertNull(s, Updates.Version.read(s));
    }

    @Test
    public void asksTwiceADay() {
        long hour = 3600_000L, now = 1000 * hour;
        assertTrue(Updates.due(0, now));
        assertFalse(Updates.due(now - 11 * hour, now));
        assertTrue(Updates.due(now - 12 * hour, now));
        assertTrue("clock was set back", Updates.due(now + hour, now));
    }
}

package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class IconSpecTest {
    @Test public void roundTrips() {
        for (String s : new String[]{"icon_watch", IconSpec.WIRELESS, "custom|abc_slot|icon_tv|ff7700"})
            assertEquals(s, IconSpec.parse(s).toString());
        assertEquals("custom|a|b|00000f", IconSpec.custom("a", "b", 0x0F).toString());
        assertTrue(IconSpec.parse("custom|a|b|00000f").isCustom());
    }

    @Test public void rejectsBrokenText() {
        for (String s : new String[]{null, "", "a b", "a||b", "custom|a|b", "custom|a|b|zzzzzz", "x|a|b|000000", "a/b", "a|b|c|d|e"})
            assertNull(s, IconSpec.parse(s));
    }
}

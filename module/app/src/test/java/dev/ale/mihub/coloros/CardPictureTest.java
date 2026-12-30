package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class CardPictureTest {
    @Test public void cutsTheEmptyBorderOff() {
        int[] s = CardPicture.square(135, 101, 783, 818, 918, 918);
        assertEquals(753, s[2]);
        assertTrue(s[0] <= 135 && s[0] + s[2] >= 783);
        assertTrue(s[1] <= 101 && s[1] + s[2] >= 818);
        // The device stays in the middle.
        assertEquals(135 - s[0], s[0] + s[2] - 783, 1);
        assertEquals(101 - s[1], s[1] + s[2] - 818, 1);
    }

    @Test public void leavesFullAndEmptyPicturesAlone() {
        assertNull(CardPicture.square(0, 0, 918, 918, 918, 918));
        assertNull(CardPicture.square(300, 5, 600, 915, 918, 918));
        assertNull(CardPicture.square(918, 918, 0, 0, 918, 918));
    }

    @Test public void leavesOtherPicturesAlone() throws Exception {
        assertNull(CardPicture.tight(null, null));
        assertEquals("content://x/other.webp", CardPicture.tight(null, "content://x/other.webp"));
    }
}

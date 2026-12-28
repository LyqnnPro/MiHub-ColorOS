package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class ListIconsTest {
    interface Device { }
    interface Tap { void run(); }
    static class Row { Tap tap; Runnable other; }
    static class SpecialRow extends Row { String title = "x"; }
    static final class Phone implements Device { }
    static final class Action implements Tap {
        final Object page = new Object();
        final Device device;
        Action(Device d) { device = d; }
        @Override public void run() { }
    }

    @Test public void findsTheDeviceBehindARow() throws Exception {
        Device d = new Phone();
        SpecialRow r = new SpecialRow();
        r.tap = new Action(d);
        assertSame(d, ListIcons.deviceOf(r, Device.class));
    }

    @Test public void widgetsGetOnlyTypesTheyCanDraw() {
        assertEquals("os17_WATCH", ListIcons.typeWord(Kind.WATCH));
        assertEquals("WRISTBAND", ListIcons.typeWord(Kind.BAND));
        assertEquals("CAMERA", ListIcons.typeWord(Kind.CAMERA));
        assertNull(ListIcons.typeWord(Kind.HEADPHONES));
        assertNull(ListIcons.typeWord(Kind.ROUTER));
        assertNull(ListIcons.typeWord(null));
    }

    @Test public void aRowWithoutDeviceIsLeftAlone() throws Exception {
        assertNull(ListIcons.deviceOf(new SpecialRow(), Device.class));
    }
}

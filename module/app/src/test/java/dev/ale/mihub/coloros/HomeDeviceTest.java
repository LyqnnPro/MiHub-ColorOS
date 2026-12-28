package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class HomeDeviceTest {
    @Test public void recognisesCamerasAndRouters() {
        assertEquals(Kind.CAMERA, Kind.ofModel("chuangmi.camera.021a04"));
        assertEquals(Kind.ROUTER, Kind.ofModel("xiaomi.router.rd23"));
    }

    @Test public void otherSmartHomeDevicesAreKnownButStayHiddenAtFirst() {
        assertEquals(Kind.LIGHT, Kind.ofModel("yeelink.light.ceiling1"));
        assertEquals(Kind.VACUUM, Kind.ofModel("roborock.vacuum.s5"));
        assertEquals(Kind.SENSOR, Kind.ofModel("lumi.sensor_motion.v2"));
        assertEquals(Kind.HOME_OTHER, Kind.ofModel("new.gadget.v1"));
        for (Kind k : Kind.values()) if (k.isHome()) assertEquals(k == Kind.CAMERA || k == Kind.ROUTER, k.shownByDefault);
        for (Kind k : Kind.values()) if (!k.icon.isEmpty()) assertNotNull(k.name(), IconSpec.parse(k.icon));
    }

    @Test public void ignoresEverythingElse() {
        for (String m : new String[]{null, "", "camera", "xiaomi.phone_ir.t1", "miwear.watch.l61"})
            assertNull(m, Kind.ofModel(m));
        assertNull(HomeDevice.of("", "a.camera.b", "n", "r", null, true));
    }

    @Test public void cardIdHidesTheDeviceNumber() {
        HomeDevice d = HomeDevice.of("123456789", "a.camera.b", " ", null, "http://x/y.png", null);
        assertEquals(32, d.cardId().length());
        assertFalse(d.cardId().contains("123456789"));
        assertEquals("a.camera.b", d.name());
        assertNull("only https pictures", d.picture());
        assertNull(d.online());
    }
}

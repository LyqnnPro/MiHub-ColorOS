package dev.ale.mihub.coloros.buds;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Messages recorded from real earbuds, published by the GalaxyBudsClient, OpenFreebuds and FreeBuddy projects. */
public class OtherBudsTest {
    private static final String BUDS2 = "fd2810610a0364640101113300033f2201003c013c0102000366000100100000000011020101000000bea3dd";
    private static final String BUDS_PRO = "fd290c610a02595e010113640001002200002a012a0101000355000201000002001000010000220200009d24dd";
    private static final String BUDS_PLUS = "fd1b10610d00575401001165000000030022010401040100000003001e55dd";
    private static final String BUDS_LIVE = "fd1c106109010f610100116400000022010017011701000003001000000281dd";
    private static final String BUDS_2019 = "fe0112610300465f0100000000020107002201a575ee";
    private static final String FREEBUDS_4I = "5a001000012701015a02035a640f0303000001bed9";
    private static final String FREEBUDS = "5a0014000108010140020310203003030001000402140a1461";
    private static final String ONE_BATTERY = "5a0009000108010140030100ed2e";

    private final List<Battery> seen = new ArrayList<>();

    private static byte[] hex(String s) { return HexFormat.of().parseHex(s); }

    private List<byte[]> samsung(String message, boolean first) {
        seen.clear();
        byte[] b = hex(message);
        return new SamsungTalk(first, 37, seen::add).feed(b, b.length);
    }

    private Battery huawei(String message) {
        seen.clear();
        byte[] b = hex(message);
        assertTrue(new HuaweiTalk(seen::add).feed(b, b.length).isEmpty());
        return seen.isEmpty() ? null : seen.get(0);
    }

    @Test public void loginMatchesTheSamplesOfTheBluetoothStandard() {
        assertArrayEquals(hex("d14ca028545ec262cee700e39b5c39ee"), BudsLogin.e21(new byte[16], new byte[6]));
        assertArrayEquals(hex("e62f8bac609139b3999aedbc9d228042"), BudsLogin.e21(hex("2dd9a550343191304013b2d7e1189d09"), hex("cac4364303b6")));
    }

    @Test public void galaxyBuds() {
        samsung(BUDS2, false);
        assertEquals(new Battery(100, 100, 51, false), seen.get(0));
        samsung(BUDS_PRO, false);
        assertEquals("one bud lies in the case", new Battery(89, 94, 100, true), seen.get(0));
        samsung(BUDS_LIVE, false);
        assertEquals(new Battery(15, 97, 100, false), seen.get(0));
        samsung(BUDS_PLUS, false);
        assertEquals("101 means unknown", new Battery(87, 84, -1, false), seen.get(0));
        samsung(BUDS_2019, true);
        assertEquals(new Battery(70, 95, -1, false), seen.get(0));
    }

    @Test public void galaxyBudsHearWhoWeAreOnce() {
        SamsungTalk talk = new SamsungTalk(false, 37, seen::add);
        byte[] b = hex(BUDS2);
        assertEquals(0, talk.start().length);
        List<byte[]> out = talk.feed(b, b.length);
        assertArrayEquals(talk.message(0x88, (byte) 1, (byte) 2, (byte) 37), out.get(0));
        assertTrue(talk.feed(b, b.length).isEmpty());
        assertEquals(2, seen.size());
    }

    @Test public void galaxyBudsShortStatus() {
        byte[] b = new SamsungTalk(false, 37, seen::add).message(0x60, (byte) 10, (byte) 80, (byte) 0, (byte) 0, (byte) 1, (byte) 0x13, (byte) 60);
        new SamsungTalk(false, 37, seen::add).feed(b, b.length);
        assertEquals(new Battery(80, -1, 60, true), seen.get(0));
        assertEquals(80, seen.get(0).level());
    }

    @Test public void freeBuds() {
        assertEquals(new Battery(90, 100, 15, false), huawei(FREEBUDS_4I));
        assertEquals(new Battery(16, 32, 48, true), huawei(FREEBUDS));
        assertEquals("one number is still a battery", 64, huawei(ONE_BATTERY).level());
        assertEquals("", huawei(ONE_BATTERY).parts());
        assertArrayEquals(hex("5a0009000108010002000300fbb9"), new HuaweiTalk(seen::add).start());
    }

    @Test public void piecesNoiseAndDamage() {
        for (int maker = 0; maker < 2; maker++) {
            seen.clear();
            BudsTalk talk = maker == 0 ? new SamsungTalk(false, 37, seen::add) : new HuaweiTalk(seen::add);
            String good = maker == 0 ? BUDS2 : FREEBUDS_4I, bad = good.substring(0, 12) + "7f" + good.substring(14);
            for (byte x : hex("0011" + good + bad + "22" + good)) talk.feed(new byte[]{x}, 1);
            assertEquals("maker " + maker, 2, seen.size());
        }
    }

    @Test public void nonsenseNeverBreaksAnything() {
        java.util.Random random = new java.util.Random(7);
        BudsTalk[] talks = {new SamsungTalk(false, 37, seen::add), new SamsungTalk(true, 37, seen::add), new HuaweiTalk(seen::add), new BudsSession(seen::add)};
        for (int i = 0; i < 20_000; i++) {
            byte[] b = new byte[random.nextInt(40)];
            random.nextBytes(b);
            if (b.length > 0) b[0] = new byte[]{(byte) 0xFD, (byte) 0xFE, 0x5A}[i % 3];
            for (BudsTalk t : talks) t.feed(b, b.length);
        }
    }
}

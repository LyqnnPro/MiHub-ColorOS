package dev.ale.mihub.coloros.buds;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class BudsTest {
    private final List<Battery> seen = new ArrayList<>();
    private final BudsSession session = new BudsSession(seen::add);

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }

    private static List<BudsFrame> parse(byte[] data) { return new BudsFrame.Reader().feed(data, data.length); }

    @Test public void requestLayoutMatchesTheProtocol() {
        assertArrayEquals(bytes(0xFE, 0xDC, 0xBA, 0xC4, 0x51, 0, 3, 7, 1, 0, 0xEF),
                new BudsFrame(BudsFrame.PHONE_REQUEST, 0x51, 7, bytes(1, 0)).encode());
    }

    @Test public void responseLayoutHasAStatusByte() {
        byte[] raw = new BudsFrame(BudsFrame.RESPONSE, 0x51, 7, bytes(1)).encode();
        assertArrayEquals(bytes(0xFE, 0xDC, 0xBA, 0x04, 0x51, 0, 3, 0, 7, 1, 0xEF), raw);
        BudsFrame f = parse(raw).get(0);
        assertEquals(7, f.sequence());
        assertArrayEquals(bytes(1), f.payload());
    }

    @Test public void readerHandlesSplitJoinedAndDamagedData() {
        byte[] a = new BudsFrame(0xC4, 1, 1, bytes(0xEF, 0xFE)).encode();
        byte[] b = new BudsFrame(0x04, 2, 2, new byte[0]).encode();
        byte[] all = new byte[3 + a.length + b.length];
        all[0] = (byte) 0xFE; all[1] = 5; all[2] = (byte) 0xFE;
        System.arraycopy(a, 0, all, 3, a.length);
        System.arraycopy(b, 0, all, 3 + a.length, b.length);
        BudsFrame.Reader reader = new BudsFrame.Reader();
        List<BudsFrame> out = new ArrayList<>();
        for (byte x : all) out.addAll(reader.feed(new byte[]{x}, 1));
        assertEquals(2, out.size());
        assertEquals(1, out.get(0).opcode());
        assertEquals(2, out.get(1).opcode());
        assertEquals(2, parse(all).size());
    }

    @Test public void loginThenBatteryRequest() {
        BudsFrame hello = parse(session.start()).get(0);
        assertEquals(BudsFrame.AUTH_CHALLENGE, hello.opcode());
        assertEquals(17, hello.payload().length);

        List<byte[]> confirm = session.handle(new BudsFrame(BudsFrame.RESPONSE, BudsFrame.AUTH_CHALLENGE, 0, new byte[17]));
        assertEquals(BudsFrame.AUTH_CONFIRM, parse(confirm.get(0)).get(0).opcode());

        BudsFrame answer = parse(session.handle(new BudsFrame(0xC0, BudsFrame.AUTH_CHALLENGE, 9, new byte[17])).get(0)).get(0);
        assertEquals(BudsFrame.RESPONSE, answer.type());
        assertEquals(9, answer.sequence());
        assertEquals(17, answer.payload().length);

        List<byte[]> last = session.handle(new BudsFrame(0xC0, BudsFrame.AUTH_CONFIRM, 10, bytes(1, 0)));
        assertEquals(2, last.size());
        assertEquals(BudsFrame.GET_DEVICE_INFO, parse(last.get(1)).get(0).opcode());
    }

    @Test public void batteryFromDeviceInfo() {
        session.handle(new BudsFrame(BudsFrame.RESPONSE, BudsFrame.GET_DEVICE_INFO, 1,
                bytes(5, 1, 1, 2, 3, 4, 4, 7, 80, 0x80 | 75, 0xFF)));
        assertEquals(new Battery(80, 75, -1, true), seen.get(0));
        assertEquals(75, seen.get(0).level());
    }

    @Test public void batteryReportIsAcknowledged() {
        List<byte[]> out = session.handle(new BudsFrame(0xC7, BudsFrame.REPORT_STATUS, 4, bytes(4, 0, 0xFF, 60, 90)));
        assertEquals(60, seen.get(0).level());
        assertEquals(4, parse(out.get(0)).get(0).sequence());
    }

    @Test public void missingOrBrokenBatteryIsIgnored() {
        session.handle(new BudsFrame(0xC7, BudsFrame.REPORT_STATUS, 1, bytes(4, 0, 0xFF, 0xFF, 0xFF)));
        session.handle(new BudsFrame(0xC7, BudsFrame.REPORT_STATUS, 1, bytes(4, 0, 50)));
        session.handle(new BudsFrame(0xC7, BudsFrame.REPORT_STATUS, 1, bytes(0, 0, 0)));
        assertTrue(seen.isEmpty());
    }
}

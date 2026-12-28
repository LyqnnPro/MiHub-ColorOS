package dev.ale.mihub.coloros.recorder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import dev.ale.mihub.coloros.buds.SamsungTalk;

public class RecorderTest {
    private final Scrub scrub = new Scrub("A0:B1:C2:D3:E4:F5", "Anna's Buds3", null, "");

    private String bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return scrub.bytes(b, b.length);
    }

    private String inData(String text) {
        byte[] t = text.getBytes(StandardCharsets.UTF_8), b = new byte[t.length + 2];
        b[0] = (byte) 0xFD;
        System.arraycopy(t, 0, b, 1, t.length);
        b[b.length - 1] = (byte) 0xDD;
        return scrub.bytes(b, b.length);
    }

    @Test public void ordinaryDataStaysWhole() { assertEquals("FD 07 00 61 50 4B DD", bytes(0xFD, 7, 0, 0x61, 0x50, 0x4B, 0xDD)); }

    @Test public void theAddressIsHiddenInBothDirections() {
        assertEquals("01 [address] 02", bytes(1, 0xA0, 0xB1, 0xC2, 0xD3, 0xE4, 0xF5, 2));
        assertEquals("01 [address] 02", bytes(1, 0xF5, 0xE4, 0xD3, 0xC2, 0xB1, 0xA0, 2));
    }

    @Test public void namesAndSerialNumbersInDataAreHidden() {
        assertEquals("FD [text 12] DD", inData("Anna's Buds3"));
        assertEquals("FD [text 11] DD", inData("R5CT30ABCDE"));
        assertEquals("FD [text 9] DD", inData("我的耳"));
        assertEquals("FD [text 7] DD", inData("Jürgen"));
    }

    @Test public void theNameForTheCreditsIsOneLineOrNothing() {
        assertEquals("name for the credits: Tester One", Report.credit("  Tester\n One "));
        assertEquals("", Report.credit(" \n "));
    }

    @Test public void gitHubIsUnderstoodHoweverItIsTyped() {
        for (String s : new String[]{"tester-1", " @tester-1 ", "github.com/tester-1/", "https://www.GitHub.com/tester-1"})
            assertEquals("https://github.com/tester-1", Report.github(s));
        assertEquals("https://github.com/tester-1/my.app", Report.github("https://github.com/tester-1/my.app"));
        assertEquals("", Report.github("  "));
        assertEquals("", Report.github("github.com"));
        for (String s : new String[]{"my page", "https://example.com/me", "me@example.com", "a/b/c"}) assertNull(s, Report.github(s));
    }

    @Test public void textIsCleaned() {
        assertEquals("[name] at [address]", scrub.text("anna's buds3 at 11:22:33:AA:BB:CC"));
        assertEquals("AT+X=[hidden],2", scrub.text("AT+X=R5CT30ABCDE,2"));
        assertEquals("none", scrub.text(null));
    }

    @Test public void theModelIsTheNameWithoutItsOwner() {
        assertEquals("AirPods Max", Scrub.model("Anna's AirPods Max"));
        assertEquals("AirPods Pro", Scrub.model("AirPods Pro von Anna"));
        assertEquals("Galaxy Buds2 Pro", Scrub.model("Galaxy Buds2 Pro (1A2B)"));
        assertEquals("Xiaomi Watch S1", Scrub.model("Xiaomi Watch S1 4D2B"));
        assertEquals("Buds 2024", Scrub.model("Buds 2024"));
        assertEquals("", Scrub.model(null));
    }

    @Test public void onlyLinesOfTheMakerAreTried() {
        assertEquals(List.of(Lines.SERIAL, Lines.XIAOMI, Lines.SAMSUNG), Lines.toTry(List.of("0000110b-0000-1000-8000-00805f9b34fb",
                Lines.SERIAL, Lines.XIAOMI, "0000180f-0000-1000-8000-00805f9b34fb", Lines.SAMSUNG, Lines.SAMSUNG, "00000000-0000-0000-0000-000000000000")));
        assertEquals("110b", Lines.brief("0000110B-0000-1000-8000-00805F9B34FB"));
        assertEquals(Lines.SAMSUNG, Lines.brief(Lines.SAMSUNG));
    }

    @Test public void theSecondAddressOfFastPairIsBlank() {
        byte[] b = {3, 1, 0, 3, 9, 9, 9, 3, 2, 0, 6, 1, 2, 3, 4, 5, 6, 3, 3, 0, 1, 80};
        Lines.hideFastPairAddress(b, b.length);
        assertArrayEquals(new byte[]{3, 1, 0, 3, 9, 9, 9, 3, 2, 0, 6, 0, 0, 0, 0, 0, 0, 3, 3, 0, 1, 80}, b);
        // Cut in the middle.
        Lines.hideFastPairAddress(new byte[]{3, 2, 0, 6, 1}, 5);
    }

    @Test public void computersNearbyAreLeftOut() {
        assertFalse(Lines.isAccessoryCall(76, new byte[]{9, 8, 0x13, 0x36, (byte) 0xC0, (byte) 0xA8, 1, 2}));
        assertFalse(Lines.isAccessoryCall(76, new byte[0]));
        assertFalse(Lines.isAccessoryCall(6, new byte[]{1}));
        assertTrue(Lines.isAccessoryCall(76, new byte[]{7, 0x19}));
        assertTrue(Lines.isAccessoryCall(117, new byte[]{1}));
    }

    /** A line as Galaxy Buds would speak: a short status, and a message with a name in it. */
    @Test public void aDataLineIsReadCleanedAndUnderstood() throws Exception {
        byte[] status = samsung(0x60, 1, 80, 75, 1, 0, 0x11, 60), named = samsung(0x50, "Anna's Buds3".getBytes(StandardCharsets.UTF_8));
        List<String> seen = new ArrayList<>();
        SamsungTalk talk = new SamsungTalk(false, 36, b -> seen.add("battery " + b.left() + " " + b.right()));
        // In small pieces, like a real line.
        InputStream in = new SequenceInputStream(new ByteArrayInputStream(status), new ByteArrayInputStream(named));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new LineReader(Lines.SAMSUNG, scrub, talk, seen::add).read(in, out);
        assertEquals("battery 80 75", seen.get(0));
        assertTrue(seen.get(1), seen.get(1).startsWith("line " + Lines.SAMSUNG + " got " + status.length + ": FD "));
        // "Anna" in numbers. A readable byte next to the name is hidden with it.
        assertTrue(seen.get(2), seen.get(2).contains("[text ") && !seen.get(2).contains("41 6E 6E 61"));
        assertEquals(3, seen.size());
        assertEquals(0, out.size());
    }

    @Test public void anUnknownLineIsOnlyListenedTo() throws Exception {
        List<String> seen = new ArrayList<>();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new LineReader(Lines.SERIAL, scrub, null, seen::add).read(new ByteArrayInputStream(new byte[LineReader.PIECE + 100]), out);
        assertEquals(1, seen.size());
        assertTrue(seen.get(0).startsWith("line 1101 got 612: 00 00") && seen.get(0).endsWith(" ..."));
        assertEquals(0, out.size());
    }

    private static byte[] samsung(int number, byte... content) {
        int n = content.length + 3;
        byte[] m = new byte[n + 4];
        m[0] = (byte) 0xFD;
        m[1] = (byte) n;
        m[3] = (byte) number;
        System.arraycopy(content, 0, m, 4, content.length);
        int crc = 0;
        for (int i = 3; i < n + 1; i++) {
            crc ^= (m[i] & 0xFF) << 8;
            for (int k = 0; k < 8; k++) crc = ((crc & 0x8000) != 0 ? crc << 1 ^ 0x1021 : crc << 1) & 0xFFFF;
        }
        m[n + 1] = (byte) crc;
        m[n + 2] = (byte) (crc >> 8);
        m[n + 3] = (byte) 0xDD;
        return m;
    }

    private static byte[] samsung(int number, int... content) {
        byte[] b = new byte[content.length];
        for (int i = 0; i < b.length; i++) b[i] = (byte) content[i];
        return samsung(number, b);
    }

    @Test public void aFullReportStillTakesMarks() {
        long[] now = {1000};
        Report r = new Report(() -> now[0]);
        now[0] = 2500;
        r.add("hello");
        assertEquals("1.50  hello", r.last());
        for (int i = 0; i < Report.MOST_LINES + 5; i++) r.add("x");
        assertTrue(r.last().contains("full"));
        r.add("lost");
        assertFalse(r.text().contains("lost"));
        r.mark("lid opened");
        assertTrue(r.text().endsWith(">>> lid opened\n"));
    }

    @Test public void aReportKnowsWhetherTheTesterDidAnything() {
        Report r = new Report(() -> 0);
        r.add("listening, lines open: 2");
        assertFalse(r.isMarked());
        r.mark("take off");
        assertTrue(r.isMarked());
    }

    @Test public void soundcoreIsAskedAndTheSerialNumberIsHidden() throws Exception {
        // An answer of the Q30 as published by OpenSCQ30: battery 5, noise control 02 00 01 00, then firmware and serial number as text.
        byte[] answer = java.util.HexFormat.of().parseHex("09ff00000101014600050001003cb48fa08eb474880000000000000000000000000000000000000000000002000100"
                + "30322e33303330323930383645433832463132414330".substring(0, 42) + "35");
        List<String> seen = new ArrayList<>();
        ByteArrayOutputStream asked = new ByteArrayOutputStream();
        new LineReader(Lines.SERIAL, scrub, new SoundcoreAsk(), seen::add).read(new ByteArrayInputStream(answer), asked);
        assertArrayEquals(java.util.HexFormat.of().parseHex("08ee00000001010a0002"), asked.toByteArray());
        assertTrue(seen.get(0), seen.get(0).startsWith("line 1101 asked 10: 08 EE"));
        assertTrue(seen.get(1), seen.get(1).contains("02 00 01 00 [text"));
        assertFalse(seen.get(1), seen.get(1).contains("30 38 36 45"));
    }

    @Test public void theFirmwareLineStaysClosed() {
        assertEquals(List.of(Lines.SERIAL), Lines.toTry(List.of("0000110b-0000-1000-8000-00805f9b34fb", Lines.SERIAL, Lines.FIRMWARE)));
    }
}

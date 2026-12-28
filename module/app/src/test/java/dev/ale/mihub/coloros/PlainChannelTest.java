package dev.ale.mihub.coloros;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

public class PlainChannelTest {
    @Test
    public void takesOnlyConstantDataOfTheLibrary() {
        List<long[]> r = PlainChannel.ranges(List.of(
                "7a00000000-7a003ab000 r--p 00000000 fe:01 77                             /system/lib64/libbluetooth_jni.so",
                "7a003ab000-7a0103f000 r-xp 003ab000 fe:01 77                             /system/lib64/libbluetooth_jni.so",
                "7a0103f000-7a01087000 rw-p 0103f000 fe:01 77                             /system/lib64/libbluetooth_jni.so",
                "7b00000000-7b00001000 r--p 00000000 fe:01 78                             /system/lib64/liboplusbluetooth_jni.so",
                "7c00000000-7c00001000 rw-p 00000000 00:00 0"));
        assertEquals(1, r.size());
        assertArrayEquals(new long[]{0x7a00000000L, 0x7a003ab000L}, r.get(0));
    }

    @Test
    public void findsTheWholeTextOnly() {
        byte[] d = ("ab\0" + AirPodsHooks.AIRPODS + "\0" + AirPodsHooks.AIRPODS + "x\0").getBytes(StandardCharsets.US_ASCII);
        assertEquals(List.of(2), PlainChannel.matches(d, d.length));
        assertEquals(List.of(), PlainChannel.matches(d, 20));
    }
}

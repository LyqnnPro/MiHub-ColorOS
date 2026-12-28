package dev.ale.mihub.coloros.buds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Cuts complete messages out of a stream. Damaged data is skipped byte by byte until a message fits again. */
abstract class Cutter {
    static final int MORE = -1, NONE = 0;
    private byte[] buffer = new byte[0];

    /** Length of the message that starts here, {@link #NONE}, or {@link #MORE} when that is not clear yet. */
    abstract int length(byte[] b, int at, int available);

    abstract boolean intact(byte[] message);

    final List<byte[]> feed(byte[] data, int length) {
        int old = buffer.length;
        buffer = Arrays.copyOf(buffer, old + length);
        System.arraycopy(data, 0, buffer, old, length);
        List<byte[]> out = new ArrayList<>();
        int at = 0;
        while (at < buffer.length) {
            int n = length(buffer, at, buffer.length - at);
            if (n == MORE || n > buffer.length - at) break;
            byte[] message = n == NONE ? null : Arrays.copyOfRange(buffer, at, at + n);
            if (message == null || !intact(message)) {
                at++;
                continue;
            }
            out.add(message);
            at += n;
        }
        buffer = Arrays.copyOfRange(buffer, at, buffer.length);
        return out;
    }

    /** CRC-16 with the polynomial 0x1021 and start value 0, used by both makers. */
    static int crc(byte[] b, int from, int to) {
        int crc = 0;
        for (int i = from; i < to; i++) {
            crc ^= (b[i] & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) crc = (crc & 0x8000) != 0 ? crc << 1 ^ 0x1021 : crc << 1;
        }
        return crc & 0xFFFF;
    }
}

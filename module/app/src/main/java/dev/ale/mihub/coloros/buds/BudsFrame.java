package dev.ale.mihub.coloros.buds;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * One message of the Xiaomi earbuds protocol: FE DC BA, type, opcode, length (2), [status], sequence, payload, EF.
 * The protocol was documented by the Gadgetbridge project.
 */
public record BudsFrame(int type, int opcode, int sequence, byte[] payload) {
    public static final int PHONE_REQUEST = 0xC4;
    public static final int RESPONSE = 0x04;

    public static final int GET_DEVICE_INFO = 0x02;
    public static final int REPORT_STATUS = 0x0E;
    public static final int AUTH_CHALLENGE = 0x50;
    public static final int AUTH_CONFIRM = 0x51;
    public static final int NOTIFY_CONFIG = 0xF4;

    private static final int MAX_BODY = 4096;

    public boolean isRequest() { return isRequest(type); }

    private static boolean isRequest(int type) { return (type & 0x40) != 0; }

    public byte[] encode() {
        int extra = isRequest() ? 1 : 2;
        int body = payload.length + extra;
        ByteArrayOutputStream out = new ByteArrayOutputStream(body + 8);
        out.write(0xFE); out.write(0xDC); out.write(0xBA);
        out.write(type); out.write(opcode);
        out.write(body >> 8); out.write(body);
        if (!isRequest()) out.write(0);
        out.write(sequence);
        out.write(payload, 0, payload.length);
        out.write(0xEF);
        return out.toByteArray();
    }

    /** Collects stream data and returns complete messages. Damaged data is skipped. */
    public static final class Reader {
        private byte[] buffer = new byte[0];

        public List<BudsFrame> feed(byte[] data, int length) {
            int old = buffer.length;
            buffer = Arrays.copyOf(buffer, old + length);
            System.arraycopy(data, 0, buffer, old, length);

            List<BudsFrame> out = new ArrayList<>();
            int at = 0;
            while (buffer.length - at >= 7) {
                if (u(at) != 0xFE || u(at + 1) != 0xDC || u(at + 2) != 0xBA) { at++; continue; }
                int type = u(at + 3);
                int extra = isRequest(type) ? 1 : 2;
                int body = u(at + 5) << 8 | u(at + 6);
                if (body < extra || body > MAX_BODY) { at++; continue; }
                int end = at + 7 + body;
                if (end >= buffer.length) break;
                if (u(end) != 0xEF) { at++; continue; }
                out.add(new BudsFrame(type, u(at + 4), u(at + 6 + extra),
                        Arrays.copyOfRange(buffer, at + 7 + extra, end)));
                at = end + 1;
            }
            buffer = Arrays.copyOfRange(buffer, at, buffer.length);
            return out;
        }

        private int u(int i) { return buffer[i] & 0xFF; }
    }
}

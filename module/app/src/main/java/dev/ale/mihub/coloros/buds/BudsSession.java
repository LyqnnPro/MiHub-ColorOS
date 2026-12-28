package dev.ale.mihub.coloros.buds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** Xiaomi, Redmi and POCO earbuds: log in, ask for the battery, then listen. */
public final class BudsSession implements BudsTalk {
    private final Consumer<Battery> onBattery;
    private final BudsFrame.Reader reader = new BudsFrame.Reader();
    private int sequence;

    public BudsSession(Consumer<Battery> onBattery) { this.onBattery = onBattery; }

    @Override
    public List<byte[]> feed(byte[] data, int length) {
        List<byte[]> out = new ArrayList<>();
        for (BudsFrame f : reader.feed(data, length)) out.addAll(handle(f));
        return out;
    }

    @Override
    public byte[] start() {
        return request(BudsFrame.AUTH_CHALLENGE, prefixed(BudsLogin.question()));
    }

    /** Handles one message and returns what to send back, in order. */
    List<byte[]> handle(BudsFrame f) {
        List<byte[]> out = new ArrayList<>();
        switch (f.opcode()) {
            case BudsFrame.AUTH_CHALLENGE -> {
                if (!f.isRequest()) {
                    out.add(request(BudsFrame.AUTH_CONFIRM, new byte[]{1, 0}));
                } else if (f.payload().length >= 17) {
                    byte[] challenge = Arrays.copyOfRange(f.payload(), 1, 17);
                    out.add(respond(f, prefixed(BudsLogin.answer(challenge))));
                }
            }
            case BudsFrame.AUTH_CONFIRM -> {
                if (f.isRequest()) {
                    out.add(respond(f, new byte[]{1}));
                    out.add(request(BudsFrame.GET_DEVICE_INFO, new byte[]{-1, -1, -1, -1}));
                }
            }
            case BudsFrame.GET_DEVICE_INFO -> readBattery(f.payload(), 0x07);
            case BudsFrame.REPORT_STATUS -> {
                readBattery(f.payload(), 0x00);
                if (f.isRequest()) out.add(respond(f, new byte[0]));
            }
            case BudsFrame.NOTIFY_CONFIG -> {
                if (f.isRequest()) out.add(respond(f, new byte[0]));
            }
            default -> { }
        }
        return out;
    }

    /** Fields are: length, index, data. The length counts the index byte. */
    private void readBattery(byte[] p, int wanted) {
        for (int i = 0; i + 1 < p.length; ) {
            int len = p[i] & 0xFF;
            if (len == 0) return;
            if ((p[i + 1] & 0xFF) == wanted && len >= 4 && i + 4 < p.length) {
                int l = p[i + 2] & 0xFF, r = p[i + 3] & 0xFF, c = p[i + 4] & 0xFF;
                Battery b = new Battery(percent(l), percent(r), percent(c), charging(l) || charging(r));
                if (b.level() >= 0) onBattery.accept(b);
                return;
            }
            i += len + 1;
        }
    }

    private static int percent(int raw) {
        int v = raw & 0x7F;
        return raw == 0xFF || v > 100 ? -1 : v;
    }

    private static boolean charging(int raw) { return raw != 0xFF && (raw & 0x80) != 0; }

    private byte[] request(int opcode, byte[] payload) {
        return new BudsFrame(BudsFrame.PHONE_REQUEST, opcode, sequence++ & 0xFF, payload).encode();
    }

    private static byte[] respond(BudsFrame to, byte[] payload) {
        return new BudsFrame(BudsFrame.RESPONSE, to.opcode(), to.sequence(), payload).encode();
    }

    private static byte[] prefixed(byte[] data) {
        byte[] out = new byte[data.length + 1];
        out[0] = 1;
        System.arraycopy(data, 0, out, 1, data.length);
        return out;
    }
}

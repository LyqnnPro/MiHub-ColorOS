package dev.ale.mihub.coloros.buds;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Samsung Galaxy Buds. Message: FD, length and flags (2), number, content, checksum (2), DD. The first Galaxy Buds of 2019 use FE, type (1),
 * length (1) and EE. The earbuds send their state by themselves when the line opens, and after every change.
 * The format was documented by the GalaxyBudsClient project.
 */
public final class SamsungTalk implements BudsTalk {
    private static final int STATUS = 0x60, FULL_STATUS = 0x61, PHONE = 0x88;
    private static final int LENGTH = 0x3FF, PIECE = 0x2000;
    /** Number and checksum. Content comes on top. */
    private static final int LEAST = 3;
    private static final int IN_CASE = 3, IN_CLOSED_CASE = 4;

    private final boolean first;
    private final int androidVersion;
    private final Consumer<Battery> onBattery;
    private boolean introduced;
    private final Cutter cutter = new Cutter() {
        @Override
        int length(byte[] b, int at, int available) {
            if (b[at] != (byte) (first ? 0xFE : 0xFD)) return NONE;
            if (available < 3) return MORE;
            int n = first ? b[at + 2] & 0xFF : (b[at + 1] & 0xFF | (b[at + 2] & 0xFF) << 8) & LENGTH;
            return n < LEAST ? NONE : n + 4;
        }

        @Override
        boolean intact(byte[] m) {
            int n = m.length;
            return m[n - 1] == (byte) (first ? 0xEE : 0xDD) && crc(m, 3, n - 3) == (m[n - 3] & 0xFF | (m[n - 2] & 0xFF) << 8);
        }
    };

    /** @param first the Galaxy Buds of 2019 */
    public SamsungTalk(boolean first, int androidVersion, Consumer<Battery> onBattery) {
        this.first = first;
        this.androidVersion = androidVersion;
        this.onBattery = onBattery;
    }

    @Override public byte[] start() { return new byte[0]; }

    @Override
    public List<byte[]> feed(byte[] data, int length) {
        List<byte[]> out = new ArrayList<>();
        for (byte[] m : cutter.feed(data, length)) {
            if (!first && ((m[2] & 0xFF) << 8 & PIECE) != 0) continue;
            int number = m[3] & 0xFF;
            // The full status has one more field in front of the battery.
            if (number == STATUS) read(m, 5);
            else if (number == FULL_STATUS) {
                read(m, 6);
                // Samsung's app says who it is after this message. 2: a phone of another maker.
                if (!introduced) out.add(message(PHONE, (byte) 1, (byte) 2, (byte) androidVersion));
                introduced = true;
            }
        }
        return out;
    }

    private void read(byte[] m, int left) {
        int end = m.length - 3;
        if (left + 1 >= end) return;
        int places = !first && left + 4 < end ? m[left + 4] & 0xFF : 0;
        Battery b = new Battery(Battery.percent(m[left]), Battery.percent(m[left + 1]), !first && left + 5 < end ? Battery.percent(m[left + 5]) : -1,
                inCase(places >> 4) || inCase(places & 0xF));
        if (b.level() >= 0) onBattery.accept(b);
    }

    private static boolean inCase(int place) { return place == IN_CASE || place == IN_CLOSED_CASE; }

    byte[] message(int number, byte... content) {
        int n = content.length + LEAST;
        byte[] m = new byte[n + 4];
        m[0] = (byte) (first ? 0xFE : 0xFD);
        m[first ? 2 : 1] = (byte) n;
        m[3] = (byte) number;
        System.arraycopy(content, 0, m, 4, content.length);
        int crc = Cutter.crc(m, 3, n + 1);
        m[n + 1] = (byte) crc;
        m[n + 2] = (byte) (crc >> 8);
        m[n + 3] = (byte) (first ? 0xEE : 0xDD);
        return m;
    }
}

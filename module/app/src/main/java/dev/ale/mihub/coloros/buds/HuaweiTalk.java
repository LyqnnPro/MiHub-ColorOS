package dev.ale.mihub.coloros.buds;

import java.util.List;
import java.util.function.Consumer;

/**
 * Huawei and Honor earbuds. Message: 5A, length (2), 00, command (2), fields, checksum (2). A field is: number, length, data.
 * The format was documented by the OpenFreebuds and FreeBuddy projects.
 */
public final class HuaweiTalk implements BudsTalk {
    private static final int ASK_BATTERY = 0x0108, BATTERY_NEWS = 0x0127;
    private static final int LOWEST = 1, PARTS = 2, CHARGING = 3;
    private static final int HEAD = 6, LONGEST = 2048;

    private final Consumer<Battery> onBattery;
    private final Cutter cutter = new Cutter() {
        @Override
        int length(byte[] b, int at, int available) {
            if (b[at] != 0x5A) return NONE;
            if (available < 4) return MORE;
            int n = (b[at + 1] & 0xFF) << 8 | b[at + 2] & 0xFF;
            return n < 3 || n > LONGEST || b[at + 3] != 0 ? NONE : n + 5;
        }

        @Override
        boolean intact(byte[] m) {
            int n = m.length;
            return crc(m, 0, n - 2) == ((m[n - 2] & 0xFF) << 8 | m[n - 1] & 0xFF);
        }
    };

    public HuaweiTalk(Consumer<Battery> onBattery) { this.onBattery = onBattery; }

    /** Asks once. After that the earbuds report changes by themselves. */
    @Override
    public byte[] start() {
        byte[] m = {0x5A, 0, 9, 0, ASK_BATTERY >> 8, ASK_BATTERY & 0xFF, LOWEST, 0, PARTS, 0, CHARGING, 0, 0, 0};
        int crc = Cutter.crc(m, 0, m.length - 2);
        m[m.length - 2] = (byte) (crc >> 8);
        m[m.length - 1] = (byte) crc;
        return m;
    }

    @Override
    public List<byte[]> feed(byte[] data, int length) {
        for (byte[] m : cutter.feed(data, length)) {
            int command = (m[4] & 0xFF) << 8 | m[5] & 0xFF;
            if (command == ASK_BATTERY || command == BATTERY_NEWS) read(m);
        }
        return List.of();
    }

    private void read(byte[] m) {
        int lowest = -1, left = -1, right = -1, box = -1;
        boolean charging = false;
        int end = m.length - 2;
        for (int i = HEAD; i + 1 < end; ) {
            int number = m[i] & 0xFF, n = m[i + 1] & 0xFF, at = i + 2;
            if (at + n > end) return;
            if (number == LOWEST && n == 1) lowest = Battery.percent(m[at]);
            else if (number == PARTS && n == 3) {
                left = Battery.percent(m[at]);
                right = Battery.percent(m[at + 1]);
                box = Battery.percent(m[at + 2]);
            } else if (number == CHARGING) for (int k = 0; k < Math.min(n, 2); k++) charging |= m[at + k] == 1;
            i = at + n;
        }
        // Headphones and the oldest earbuds report one number only.
        Battery b = left < 0 && right < 0 && lowest >= 0 ? new Battery(-1, -1, lowest, charging) : new Battery(left, right, box, charging);
        if (b.level() >= 0) onBattery.accept(b);
    }
}

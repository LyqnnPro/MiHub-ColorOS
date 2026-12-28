package dev.ale.mihub.coloros.recorder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Which services of an accessory can carry data, and what is known about them. */
public final class Lines {
    public static final String SERIAL = "00001101-0000-1000-8000-00805f9b34fb", XIAOMI = "0000fd2d-0000-1000-8000-00805f9b34fb",
            SAMSUNG = "2e73a4ad-332d-41fc-90e2-16bef06523f2", SAMSUNG_2019 = "00001102-0000-1000-8000-00805f9b34fd",
            FAST_PAIR = "df21fe2c-2515-4fdb-8886-f12c4d67927c";
    /** Most likely the line for new firmware on many chips. Nothing to learn there, so it stays closed. */
    static final String FIRMWARE = "66666666-6666-6666-6666-666666666666";
    private static final String BASE = "-0000-1000-8000-00805f9b34fb";
    static final int MOST = 8;
    private static final int MICROSOFT = 6, APPLE = 76;

    private Lines() { }

    /** Calls, music and the like belong to Android. What is left are lines of the maker. */
    public static List<String> toTry(Collection<String> uuids) {
        List<String> out = new ArrayList<>();
        for (String u : uuids) {
            boolean own = !u.endsWith(BASE) || !u.startsWith("0000") || Integer.parseInt(u.substring(4, 8), 16) >= 0xFC00;
            if ((own || u.equals(SERIAL)) && !u.startsWith("00000000-") && !u.equals(FIRMWARE) && !out.contains(u) && out.size() < MOST) out.add(u);
        }
        return out;
    }

    /** 16-bit numbers in their short form. */
    public static String brief(String uuid) {
        String u = uuid.toLowerCase(Locale.ROOT);
        return u.startsWith("0000") && u.endsWith(BASE) ? u.substring(4, 8) : u;
    }

    /** Computers and phones call out too, some with their network address. Of Apple's messages only those of AirPods count (type 7). */
    static boolean isAccessoryCall(int company, byte[] data) {
        return company != MICROSOFT && (company != APPLE || data.length > 0 && data[0] == 7);
    }

    /** Google's Fast Pair line also tells a second address of the earbuds: group 3, code 2. Blanks it. */
    public static void hideFastPairAddress(byte[] b, int length) {
        for (int i = 0; i + 4 <= length; ) {
            int n = (b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF;
            if (b[i] == 3 && b[i + 1] == 2) for (int k = i + 4; k < Math.min(length, i + 4 + n); k++) b[k] = 0;
            i += 4 + n;
        }
    }
}

package dev.ale.mihub.coloros;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.function.LongSupplier;

/**
 * Safe mode. If an app dies again and again right after our hooks went in, the hooks stay out of it for a day,
 * so a bad match with some ColorOS or Xiaomi version can never keep an app, or Bluetooth, from starting.
 */
final class CrashGuard {
    static final int LIMIT = 3;
    static final long REST_MS = 24 * 3_600_000L;

    private final File file;
    private final String version;
    private final LongSupplier clock;

    CrashGuard(File file, String version, LongSupplier clock) {
        this.file = file;
        this.version = version;
        this.clock = clock;
    }

    /** Counts this start. False: stay out. An update of the module always gets a fresh chance. */
    synchronized boolean start() {
        long[] s = read();
        long now = clock.getAsLong();
        if (s[0] >= LIMIT) {
            if (now >= s[1] && now - s[1] < REST_MS) return false;
            s[0] = LIMIT - 1;
        }
        write(s[0] + 1, now);
        return true;
    }

    /** The app ran long enough, or its last end was not a crash. */
    synchronized void clear() { write(0, clock.getAsLong()); }

    /** The run before this one ended normally, so only the current start counts. */
    synchronized void onlyThisStart() { write(1, clock.getAsLong()); }

    synchronized boolean resting() { return read()[0] >= LIMIT; }

    private long[] read() {
        try {
            String[] p = Files.readString(file.toPath()).split("\n");
            if (p.length == 3 && p[0].equals(version)) return new long[]{Long.parseLong(p[1]), Long.parseLong(p[2])};
        } catch (IOException | RuntimeException ignored) {
            // Missing or damaged: start from zero.
        }
        return new long[]{0, 0};
    }

    private void write(long count, long time) {
        try {
            Files.writeString(file.toPath(), version + "\n" + count + "\n" + time);
        } catch (IOException | RuntimeException ignored) {
            // Without the file there is no guard, but the hooks still work.
        }
    }
}

package dev.ale.mihub.coloros;

import android.system.ErrnoException;
import android.system.Os;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Opens the data channel of AirPods the plain way. ColorOS looks for the AirPods service in the text of a device's services and
 * then always asks for an extra transfer mode. Some headphones refuse it and hang up. Without that match the same function goes
 * on to Android's own rule for AirPods, which leaves the mode out. So the text it compares with is changed by one letter while
 * our headphones connect, and put back right after. This is the memory of the Bluetooth process only: no file is touched, and a
 * restart of Bluetooth undoes everything. If the text is not found exactly once, nothing is changed.
 */
final class PlainChannel {
    private static final String LIBRARY = "/libbluetooth_jni.so";
    private static final byte[] TEXT = ("\0" + AirPodsHooks.AIRPODS + "\0").getBytes(StandardCharsets.US_ASCII);
    /** The first letter of the text. A service never contains the replacement. */
    private static final int LETTER = 1;
    private static final byte REPLACEMENT = 'x';
    private static final int BLOCK = 1 << 20;
    /** From linux/prctl.h. */
    private static final int GET_DUMPABLE = 3, SET_DUMPABLE = 4;

    interface Connect { Object run() throws Throwable; }

    private RandomAccessFile memory;
    private long place;

    /** One connection at a time, so that the text is always put back by the one who changed it. */
    synchronized Object with(Connect connect, Hooks hooks) throws Throwable {
        boolean changed = false;
        try {
            if (memory == null) memory = open();
            if (place == 0) place = find();
            changed = swap(TEXT[LETTER], REPLACEMENT);
        } catch (IOException | RuntimeException e) {
            hooks.note("airpods plain channel", "not used: " + e);
        }
        try {
            return connect.run();
        } finally {
            if (changed) try {
                hooks.note("airpods plain channel", swap(REPLACEMENT, TEXT[LETTER]) ? "used" : "used, but not put back");
            } catch (IOException | RuntimeException e) {
                hooks.note("airpods plain channel", "used, but not put back: " + e);
            }
        }
    }

    private boolean swap(byte from, byte to) throws IOException {
        memory.seek(place + LETTER);
        if (memory.readByte() != from) throw new IOException("unexpected letter");
        memory.seek(place + LETTER);
        memory.writeByte(to);
        memory.seek(place + LETTER);
        return memory.readByte() == to;
    }

    /**
     * System processes may not open their own memory while they count as "not dumpable". A process can lift that for itself.
     * It is needed only for opening, so the old value returns at once.
     */
    private static RandomAccessFile open() throws IOException {
        try {
            int before = Os.prctl(GET_DUMPABLE, 0, 0, 0, 0);
            Os.prctl(SET_DUMPABLE, 1, 0, 0, 0);
            try {
                return new RandomAccessFile("/proc/self/mem", "rw");
            } finally {
                if (before != 1) Os.prctl(SET_DUMPABLE, before == 2 ? 0 : before, 0, 0, 0);
            }
        } catch (ErrnoException e) {
            throw new IOException(e);
        }
    }

    private long find() throws IOException {
        List<Long> found = new ArrayList<>();
        byte[] part = new byte[BLOCK + TEXT.length];
        for (long[] range : ranges(Files.readAllLines(Path.of("/proc/self/maps")))) {
            for (long at = range[0]; at < range[1]; at += BLOCK) {
                int length = (int) Math.min(part.length, range[1] - at);
                memory.seek(at);
                memory.readFully(part, 0, length);
                for (int i : matches(part, length)) if (i < BLOCK) found.add(at + i);
            }
        }
        if (found.size() != 1) throw new IOException("text found " + found.size() + " times");
        return found.get(0);
    }

    /** The parts of the library that hold constant data: readable, neither writable nor code. */
    static List<long[]> ranges(List<String> maps) {
        List<long[]> out = new ArrayList<>();
        for (String l : maps) {
            String[] p = l.trim().split("\\s+");
            if (p.length < 6 || !p[1].startsWith("r--") || !p[5].endsWith(LIBRARY)) continue;
            String[] range = p[0].split("-");
            out.add(new long[]{Long.parseLong(range[0], 16), Long.parseLong(range[1], 16)});
        }
        return out;
    }

    static List<Integer> matches(byte[] data, int length) {
        List<Integer> out = new ArrayList<>();
        next:
        for (int i = 0; i + TEXT.length <= length; i++) {
            for (int k = 0; k < TEXT.length; k++) if (data[i + k] != TEXT[k]) continue next;
            out.add(i);
        }
        return out;
    }
}

package dev.ale.mihub.coloros.recorder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;

/** What was seen, line by line, with the seconds since the start. */
public final class Report {
    static final int MOST_LINES = 4000;

    private final LongSupplier clock;
    private final long start;
    private final List<String> lines = new ArrayList<>();
    private boolean full, marked;

    public Report(LongSupplier clock) {
        this.clock = clock;
        start = clock.getAsLong();
    }

    public synchronized void add(String text) {
        if (full) return;
        full = lines.size() >= MOST_LINES;
        lines.add(String.format(Locale.ROOT, "%8.2f  %s", (clock.getAsLong() - start) / 1000f, full ? "full, the rest is left out" : text));
    }

    /** What the tester did. Never left out: the rest is hard to read without it. */
    public synchronized void mark(String text) {
        marked = true;
        lines.add(String.format(Locale.ROOT, "%8.2f  >>> %s", (clock.getAsLong() - start) / 1000f, text));
    }

    /** The line with the name the tester wrote for the credits. Empty without a name. */
    public static String credit(String name) {
        String n = name.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        return n.isEmpty() ? "" : "name for the credits: " + n;
    }

    /** The address of a GitHub page or project, however it was typed. Empty if nothing was typed, null if it is something else. */
    public static String github(String typed) {
        String t = typed.trim().replaceFirst("(?i)^(https?://)?(www\\.)?github\\.com(/|$)", "").replaceFirst("^@", "").replaceFirst("/+$", "");
        if (t.isEmpty()) return "";
        return t.matches("[A-Za-z0-9](-?[A-Za-z0-9]){0,38}(/[A-Za-z0-9._-]{1,100})?") ? "https://github.com/" + t : null;
    }

    public synchronized boolean isMarked() { return marked; }

    public synchronized int size() { return lines.size(); }

    public synchronized String last() { return lines.isEmpty() ? "" : lines.get(lines.size() - 1).trim(); }

    public synchronized String text() { return String.join("\n", lines) + "\n"; }
}

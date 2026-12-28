package dev.ale.mihub.coloros.recorder;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.function.Consumer;

import dev.ale.mihub.coloros.buds.BudsTalk;

/** Writes down what arrives on one open data line, until it ends. */
final class LineReader {
    /** Longest piece of data written down at once. */
    static final int PIECE = 512;
    private static final int REST_MS = 60;

    private final String uuid, name;
    private final Scrub scrub;
    /** Null: a language we do not know, so we stay silent. */
    private final BudsTalk talk;
    private final Consumer<String> add;

    LineReader(String uuid, Scrub scrub, BudsTalk talk, Consumer<String> add) {
        this.uuid = uuid;
        name = "line " + Lines.brief(uuid);
        this.scrub = scrub;
        this.talk = talk;
        this.add = add;
    }

    void read(InputStream in, OutputStream out) throws IOException, InterruptedException {
        ask(out);
        byte[] data = new byte[4096];
        for (int n; (n = in.read(data)) >= 0; ) {
            // Waits a moment for the rest, so that a name or address is not cut in two.
            Thread.sleep(REST_MS);
            if (n < data.length && in.available() > 0) n += Math.max(0, in.read(data, n, data.length - n));
            List<byte[]> replies = talk == null ? List.of() : talk.feed(data, n);
            if (uuid.equals(Lines.FAST_PAIR)) Lines.hideFastPairAddress(data, n);
            add.accept(name + " got " + n + ": " + scrub.bytes(data, Math.min(n, PIECE)) + (n > PIECE ? " ..." : ""));
            for (byte[] r : replies) send(out, r);
        }
    }

    /** Asks what the language asks at the start. */
    void ask(OutputStream out) throws IOException {
        if (talk != null) send(out, talk.start());
    }

    private void send(OutputStream out, byte[] data) throws IOException {
        if (data.length == 0) return;
        out.write(data);
        add.accept(name + " asked " + data.length + ": " + scrub.bytes(data, data.length));
    }
}

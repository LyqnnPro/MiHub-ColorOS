package dev.ale.mihub.coloros.recorder;

import java.util.List;

import dev.ale.mihub.coloros.buds.BudsTalk;

/**
 * Soundcore says nothing by itself. This asks for the state (battery, noise control) and changes nothing. The answer is only written down.
 * Message: 08 EE 00 00 00, command (2), length (2, low byte first), sum of all bytes. The format was documented by the OpenSCQ30 project.
 */
final class SoundcoreAsk implements BudsTalk {
    /** Newer models have this line, with their own last digits. */
    static final String LINE = "0cf12d31-fac3-4553-bd80-d6832e7";

    static boolean is(String model) { return model.contains("soundcore") || model.contains("anker"); }

    @Override
    public byte[] start() { return new byte[]{0x08, (byte) 0xEE, 0, 0, 0, 1, 1, 10, 0, 2}; }

    @Override
    public List<byte[]> feed(byte[] data, int length) { return List.of(); }
}

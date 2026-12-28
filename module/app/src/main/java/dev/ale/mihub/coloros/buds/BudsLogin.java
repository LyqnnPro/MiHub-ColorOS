package dev.ale.mihub.coloros.buds;

import java.security.SecureRandom;

/**
 * The answer Xiaomi earbuds want to their login question. It is the function E21 of the Bluetooth Core Specification
 * (Volume 2, Part H, chapter 6), built on the cipher SAFER+, with a fixed device address.
 */
final class BudsLogin {
    private static final int SIZE = 16, ROUNDS = 8;
    private static final byte[] ADDRESS = {0x11, 0x22, 0x33, 0x33, 0x22, 0x11};
    /** Order of the bytes between two layers of the mixing step. */
    private static final int[] SHUFFLE = {8, 11, 12, 15, 2, 1, 6, 5, 10, 9, 14, 13, 0, 7, 4, 3};
    /** Powers of 45 modulo 257, and the way back. */
    private static final int[] POWER = new int[256], LOG = new int[256];

    static {
        for (int i = 0, v = 1; i < 256; i++, v = v * 45 % 257) {
            POWER[i] = v & 0xFF;
            LOG[v & 0xFF] = i;
        }
    }

    private BudsLogin() { }

    static byte[] question() {
        byte[] out = new byte[SIZE];
        new SecureRandom().nextBytes(out);
        return out;
    }

    static byte[] answer(byte[] question) { return e21(question, ADDRESS); }

    static byte[] e21(byte[] random, byte[] address) {
        int[] key = new int[SIZE], x = new int[SIZE];
        for (int i = 0; i < SIZE; i++) {
            key[i] = random[i] & 0xFF;
            x[i] = address[i % address.length] & 0xFF;
        }
        key[SIZE - 1] ^= 6;
        int[][] keys = keys(key);
        int[] input = x.clone();
        for (int round = 0; round < ROUNDS; round++) {
            // The one difference between Bluetooth's Ar' and plain SAFER+: the input comes in again before the third round.
            if (round == 2) add(x, input, true);
            add(x, keys[2 * round], true);
            for (int i = 0; i < SIZE; i++) x[i] = outer(i) ? POWER[x[i]] : LOG[x[i]];
            add(x, keys[2 * round + 1], false);
            x = mix(x);
        }
        add(x, keys[2 * ROUNDS], true);
        byte[] out = new byte[SIZE];
        for (int i = 0; i < SIZE; i++) out[i] = (byte) x[i];
        return out;
    }

    /** Bytes 0, 3, 4, 7, 8, 11, 12 and 15 are treated differently from the others. */
    private static boolean outer(int i) { return i % 4 == 0 || i % 4 == 3; }

    private static void add(int[] x, int[] k, boolean outerByXor) {
        for (int i = 0; i < SIZE; i++) x[i] = outer(i) == outerByXor ? x[i] ^ k[i] : x[i] + k[i] & 0xFF;
    }

    private static int[] mix(int[] x) {
        for (int layer = 0; ; layer++) {
            for (int i = 0; i < SIZE; i += 2) {
                int a = x[i], b = x[i + 1];
                x[i] = 2 * a + b & 0xFF;
                x[i + 1] = a + b & 0xFF;
            }
            if (layer == 3) return x;
            int[] next = new int[SIZE];
            for (int i = 0; i < SIZE; i++) next[i] = x[SHUFFLE[i]];
            x = next;
        }
    }

    private static int[][] keys(int[] key) {
        int[][] out = new int[2 * ROUNDS + 1][SIZE];
        int[] register = new int[SIZE + 1];
        for (int i = 0; i < SIZE; i++) {
            out[0][i] = register[i] = key[i];
            register[SIZE] ^= key[i];
        }
        for (int n = 1; n < out.length; n++) {
            for (int i = 0; i <= SIZE; i++) register[i] = (register[i] << 3 | register[i] >> 5) & 0xFF;
            for (int i = 0; i < SIZE; i++) out[n][i] = register[(n + i) % (SIZE + 1)] + power(power(17 * (n + 1) + i + 1)) & 0xFF;
        }
        return out;
    }

    private static int power(int exponent) {
        int v = 1;
        for (int i = 0; i < exponent; i++) v = v * 45 % 257;
        return v;
    }
}

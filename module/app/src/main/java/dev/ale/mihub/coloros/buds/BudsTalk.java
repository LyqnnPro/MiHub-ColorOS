package dev.ale.mihub.coloros.buds;

import java.util.List;

/** One maker's language. All of them only ask and listen, they never change a setting. */
public interface BudsTalk {
    /** The first message. Empty: the earbuds speak first. */
    byte[] start();

    /** Takes data as it arrives, in pieces of any size, and returns what to send back. */
    List<byte[]> feed(byte[] data, int length);
}

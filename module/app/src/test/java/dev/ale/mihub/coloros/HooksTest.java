package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class HooksTest {
    @Test public void reportsNeverContainPrivateData() {
        String s = Hooks.clean("failed AA:BB:CC:DD:EE:0f did 1234567890 https://x.y/z?sig=1 end");
        assertEquals("failed <address> did <number> <link> end", s);
        assertEquals(300, Hooks.clean("x".repeat(900)).length());
    }
}

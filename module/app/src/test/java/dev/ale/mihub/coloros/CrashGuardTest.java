package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Test;

import java.io.File;

public class CrashGuardTest {
    private long now = 1_000_000;
    private File file;

    @Before public void setUp() throws Exception {
        file = File.createTempFile("guard", null);
        file.deleteOnExit();
    }

    private CrashGuard guard(String version) { return new CrashGuard(file, version, () -> now); }

    @Test public void restsAfterThreeCrashesAndTriesOnceMoreNextDay() {
        for (int i = 0; i < CrashGuard.LIMIT; i++) assertTrue(guard("1").start());
        assertFalse(guard("1").start());
        assertTrue(guard("1").resting());
        now += CrashGuard.REST_MS;
        assertTrue(guard("1").start());
        assertFalse("one more crash is enough now", guard("1").start());
    }

    @Test public void healthyRunsResetTheCount() {
        for (int i = 0; i < 20; i++) {
            assertTrue(guard("1").start());
            guard("1").clear();
        }
        for (int i = 0; i < 20; i++) {
            assertTrue(guard("1").start());
            guard("1").onlyThisStart();
        }
    }

    @Test public void updatesAndDamagedFilesStartFresh() throws Exception {
        for (int i = 0; i < 4; i++) guard("1").start();
        assertTrue(guard("2").start());
        java.nio.file.Files.writeString(file.toPath(), "garbage");
        assertTrue(guard("2").start());
    }
}

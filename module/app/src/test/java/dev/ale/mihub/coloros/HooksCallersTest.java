package dev.ale.mihub.coloros;

import static org.junit.Assert.assertEquals;

import java.util.Set;
import org.junit.Test;

public class HooksCallersTest {
    abstract static class Sample {
        void one() {}
        void one(int other) {}
        void two() {}
        abstract void open();
        native void outside();
    }

    @Test
    public void takesEveryMethodWithCode() { assertEquals(3, Hooks.pick(Sample.class, Set.of()).size()); }

    @Test
    public void takesAllShapesOfAName() { assertEquals(2, Hooks.pick(Sample.class, Set.of("one", "open", "outside")).size()); }

    @Test
    public void missingNamesAreNoError() { assertEquals(0, Hooks.pick(Sample.class, Set.of("three")).size()); }
}

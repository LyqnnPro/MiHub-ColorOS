package dev.ale.mihub.coloros;

import static org.junit.Assert.*;

import org.junit.Test;

public class WatchFaceTest {
    @Test public void keepsTheSizeOfASharpOriginal() { assertArrayEquals(new int[]{600, 500}, WatchFace.size(600, 500, 300, 250)); }

    @Test public void smallOriginalsGrowToTheScreen() { assertArrayEquals(new int[]{400, 600}, WatchFace.size(200, 300, 400, 600)); }

    @Test public void neverLargerThanAllowed() {
        assertArrayEquals(new int[]{360, WatchFace.LONGEST}, WatchFace.size(1000, 2000, 100, 200));
        assertArrayEquals(new int[]{WatchFace.LONGEST, 360}, WatchFace.size(200, 100, 3000, 1500));
    }

    @Test public void neverEmpty() { assertArrayEquals(new int[]{WatchFace.LONGEST, 1}, WatchFace.size(5000, 1, 1, 1)); }
}

package io.umce.runtime.pathfinding;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class EpochLongIntMapTest {
    @Test
    void storesReplacesAndReportsAbsentKeys() {
        EpochLongIntMap map = new EpochLongIntMap(0);
        assertEquals(EpochLongIntMap.ABSENT, map.get(42L));
        map.put(42L, 7);
        map.put(-1L, 0);
        assertEquals(7, map.get(42L));
        assertEquals(0, map.get(-1L));
        map.put(42L, 9);
        assertEquals(9, map.get(42L));
        assertEquals(2, map.size());
        assertTrue(map.containsKey(-1L));
        assertThrows(IllegalArgumentException.class, () -> map.put(1L, -1));
    }

    @Test
    void clearForgetsEverythingWithoutShrinkingStorage() {
        EpochLongIntMap map = new EpochLongIntMap(0);
        for (int index = 0; index < 1000; index++) map.put(index * 31L, index);
        int capacity = map.capacity();
        map.clear();
        assertEquals(0, map.size());
        assertEquals(EpochLongIntMap.ABSENT, map.get(31L));
        assertEquals(capacity, map.capacity());
        map.put(31L, 5);
        assertEquals(5, map.get(31L));
    }

    @Test
    void clearAndTrimReleasesOversizedStorage() {
        EpochLongIntMap map = new EpochLongIntMap(0);
        for (int index = 0; index < 5000; index++) map.put(index, index);
        map.clearAndTrim(64);
        assertTrue(map.capacity() <= 64);
        assertEquals(EpochLongIntMap.ABSENT, map.get(10L));
        map.put(10L, 1);
        assertEquals(1, map.get(10L));
    }

    @Test
    void survivesManyClearCyclesWithDifferentContents() {
        EpochLongIntMap map = new EpochLongIntMap(8);
        for (int cycle = 0; cycle < 5000; cycle++) {
            map.put(cycle, cycle);
            assertEquals(cycle, map.get(cycle));
            if (cycle > 0) assertEquals(EpochLongIntMap.ABSENT, map.get(cycle - 1));
            map.clear();
        }
    }

    @Test
    void matchesHashMapUnderRandomOperationsIncludingClusteredKeys() {
        Random random = new Random(1234);
        EpochLongIntMap map = new EpochLongIntMap(4);
        Map<Long, Integer> reference = new HashMap<Long, Integer>();
        for (int step = 0; step < 50000; step++) {
            long key = random.nextBoolean() ? random.nextInt(2000) : (random.nextLong() & 0xFFFFFFFFFFL);
            if (random.nextInt(1000) == 0) {
                map.clear();
                reference.clear();
            } else if (random.nextInt(3) == 0) {
                int value = random.nextInt(1 << 20);
                map.put(key, value);
                reference.put(key, value);
            } else {
                Integer expected = reference.get(key);
                assertEquals(expected == null ? EpochLongIntMap.ABSENT : expected.intValue(), map.get(key));
            }
            assertEquals(reference.size(), map.size());
        }
    }
}

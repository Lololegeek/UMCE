package io.umce.runtime.pathfinding;

import java.util.Arrays;

/**
 * Open-addressing {@code long -> int} map with O(1) {@link #clear()} through generation stamps.
 * Meant for per-search lookups such as packed block position to dense node id. Values must be
 * non-negative so that {@link #ABSENT} is unambiguous. There is no per-key removal. Not thread-safe.
 */
public final class EpochLongIntMap {
    public static final int ABSENT = -1;
    private static final int MINIMUM_CAPACITY = 16;
    private static final long MIX = 0x9E3779B97F4A7C15L;

    private long[] keys;
    private int[] values;
    private int[] stamps;
    private int epoch = 1;
    private int size;
    private int mask;
    private int maxFill;

    public EpochLongIntMap(int expectedEntries) {
        if (expectedEntries < 0) throw new IllegalArgumentException("Negative expected entries");
        int capacity = MINIMUM_CAPACITY;
        long wanted = (long) expectedEntries * 2L;
        while (capacity < wanted) {
            if (capacity >= (1 << 29)) break;
            capacity <<= 1;
        }
        allocate(capacity);
    }

    public int size() { return size; }
    public int capacity() { return keys.length; }

    public int get(long key) {
        int slot = slotOf(key);
        while (stamps[slot] == epoch) {
            if (keys[slot] == key) return values[slot];
            slot = (slot + 1) & mask;
        }
        return ABSENT;
    }

    public boolean containsKey(long key) { return get(key) != ABSENT; }

    public void put(long key, int value) {
        if (value < 0) throw new IllegalArgumentException("Negative value");
        int slot = slotOf(key);
        while (stamps[slot] == epoch) {
            if (keys[slot] == key) {
                values[slot] = value;
                return;
            }
            slot = (slot + 1) & mask;
        }
        if (size >= maxFill) {
            grow();
            slot = slotOf(key);
            while (stamps[slot] == epoch) slot = (slot + 1) & mask;
        }
        stamps[slot] = epoch;
        keys[slot] = key;
        values[slot] = value;
        size++;
    }

    /** Forgets every entry in O(1), except once per ~2 billion clears when stamps are reset. */
    public void clear() {
        size = 0;
        if (epoch == Integer.MAX_VALUE) {
            Arrays.fill(stamps, 0);
            epoch = 1;
        } else {
            epoch++;
        }
    }

    /** Clears the map and releases oversized storage so one huge search cannot pin memory. */
    public void clearAndTrim(int retainedCapacityLimit) {
        if (keys.length > Math.max(retainedCapacityLimit, MINIMUM_CAPACITY)) {
            size = 0;
            epoch = 1;
            allocate(MINIMUM_CAPACITY);
        } else {
            clear();
        }
    }

    private int slotOf(long key) {
        long hash = key * MIX;
        hash ^= hash >>> 32;
        return (int) hash & mask;
    }

    private void grow() {
        long[] oldKeys = keys;
        int[] oldValues = values;
        int[] oldStamps = stamps;
        int oldEpoch = epoch;
        if (oldKeys.length >= (1 << 30)) throw new IllegalStateException("Map is full");
        allocate(oldKeys.length << 1);
        for (int index = 0; index < oldKeys.length; index++) {
            if (oldStamps[index] != oldEpoch) continue;
            int slot = slotOf(oldKeys[index]);
            while (stamps[slot] == epoch) slot = (slot + 1) & mask;
            stamps[slot] = epoch;
            keys[slot] = oldKeys[index];
            values[slot] = oldValues[index];
            size++;
        }
    }

    private void allocate(int capacity) {
        keys = new long[capacity];
        values = new int[capacity];
        stamps = new int[capacity];
        mask = capacity - 1;
        maxFill = capacity >> 1;
        size = 0;
        epoch = 1;
    }
}

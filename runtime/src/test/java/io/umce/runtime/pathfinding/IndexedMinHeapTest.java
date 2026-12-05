package io.umce.runtime.pathfinding;

import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class IndexedMinHeapTest {
    @Test
    void pollsInAscendingKeyOrder() {
        IndexedMinHeap heap = new IndexedMinHeap(0);
        float[] keys = {5f, 1f, 4f, 2f, 3f, 0f, 9f, -2f};
        for (int id = 0; id < keys.length; id++) heap.insert(id, keys[id]);
        float previous = Float.NEGATIVE_INFINITY;
        while (!heap.isEmpty()) {
            float key = heap.peekMinKey();
            assertTrue(key >= previous);
            previous = key;
            assertEquals(key, keys[heap.pollMin()]);
        }
    }

    @Test
    void decreaseKeyMovesAnEntryToTheFront() {
        IndexedMinHeap heap = new IndexedMinHeap(4);
        heap.insert(0, 10f);
        heap.insert(1, 20f);
        heap.insert(2, 30f);
        heap.decreaseKey(2, 1f);
        assertEquals(2, heap.peekMin());
        assertEquals(1f, heap.keyOf(2));
        assertThrows(IllegalArgumentException.class, () -> heap.decreaseKey(2, 5f));
    }

    @Test
    void insertOrDecreaseOnlyChangesTheHeapForImprovements() {
        IndexedMinHeap heap = new IndexedMinHeap(4);
        assertTrue(heap.insertOrDecrease(3, 8f));
        assertFalse(heap.insertOrDecrease(3, 8f));
        assertFalse(heap.insertOrDecrease(3, 9f));
        assertTrue(heap.insertOrDecrease(3, 7f));
        assertEquals(7f, heap.keyOf(3));
    }

    @Test
    void clearForgetsEntriesAndKeepsStorageReusable() {
        IndexedMinHeap heap = new IndexedMinHeap(2);
        for (int id = 0; id < 100; id++) heap.insert(id, 100 - id);
        int capacity = heap.idCapacity();
        heap.clear();
        assertTrue(heap.isEmpty());
        assertFalse(heap.contains(50));
        assertEquals(capacity, heap.idCapacity());
        heap.insert(50, 1f);
        assertEquals(50, heap.pollMin());
    }

    @Test
    void rejectsInvalidUse() {
        IndexedMinHeap heap = new IndexedMinHeap(1);
        assertThrows(NoSuchElementException.class, heap::pollMin);
        assertThrows(NoSuchElementException.class, heap::peekMin);
        assertThrows(IllegalArgumentException.class, () -> heap.insert(-1, 1f));
        assertThrows(IllegalArgumentException.class, () -> heap.insert(0, Float.NaN));
        heap.insert(0, 1f);
        assertThrows(IllegalStateException.class, () -> heap.insert(0, 2f));
        assertThrows(IllegalArgumentException.class, () -> heap.keyOf(7));
    }

    @Test
    void matchesAReferenceModelUnderRandomOperations() {
        Random random = new Random(0x5EED);
        int ids = 300;
        IndexedMinHeap heap = new IndexedMinHeap(4);
        float[] reference = new float[ids];
        boolean[] present = new boolean[ids];
        int count = 0;
        for (int step = 0; step < 20000; step++) {
            int action = random.nextInt(4);
            int id = random.nextInt(ids);
            float key = random.nextInt(1000) - 500;
            if (action == 0 && !present[id]) {
                heap.insert(id, key);
                reference[id] = key;
                present[id] = true;
                count++;
            } else if (action == 1 && present[id]) {
                heap.setKey(id, key);
                reference[id] = key;
            } else if (action == 2 && present[id]) {
                float lower = Math.min(reference[id], key);
                heap.decreaseKey(id, lower);
                reference[id] = lower;
            } else if (action == 3 && count > 0) {
                float expected = Float.POSITIVE_INFINITY;
                for (int index = 0; index < ids; index++) {
                    if (present[index] && reference[index] < expected) expected = reference[index];
                }
                assertEquals(expected, heap.peekMinKey());
                int polled = heap.pollMin();
                assertTrue(present[polled]);
                assertEquals(expected, reference[polled]);
                present[polled] = false;
                count--;
            }
            assertEquals(count, heap.size());
        }
    }
}

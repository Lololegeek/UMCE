package io.umce.runtime.pathfinding;

import java.util.Arrays;
import java.util.NoSuchElementException;

/**
 * Binary min-heap over dense non-negative integer ids with float keys and O(log n) decrease-key.
 * Storage is primitive and reusable: {@link #clear()} costs O(size) and never allocates, so one
 * instance can serve many searches on one thread. Ties between equal keys are broken arbitrarily,
 * as in any binary heap. Not thread-safe. NaN keys are rejected.
 */
public final class IndexedMinHeap {
    private static final int ABSENT = -1;
    private static final int MINIMUM_CAPACITY = 8;

    private int[] heap;      // heap slot -> id
    private int[] position;  // id -> heap slot, or ABSENT
    private float[] keys;    // id -> key
    private int size;

    public IndexedMinHeap(int initialIdCapacity) {
        if (initialIdCapacity < 0) throw new IllegalArgumentException("Negative capacity");
        int capacity = Math.max(initialIdCapacity, MINIMUM_CAPACITY);
        heap = new int[capacity];
        position = new int[capacity];
        keys = new float[capacity];
        Arrays.fill(position, ABSENT);
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    public boolean contains(int id) {
        return id >= 0 && id < position.length && position[id] != ABSENT;
    }

    public float keyOf(int id) {
        requireContained(id);
        return keys[id];
    }

    public void insert(int id, float key) {
        if (id < 0) throw new IllegalArgumentException("Negative id");
        requireNotNaN(key);
        ensureIdCapacity(id + 1);
        if (position[id] != ABSENT) throw new IllegalStateException("Id already in heap: " + id);
        keys[id] = key;
        heap[size] = id;
        position[id] = size;
        siftUp(size++);
    }

    /** Lowers the key of an id that is already present. A larger key is rejected. */
    public void decreaseKey(int id, float newKey) {
        requireContained(id);
        requireNotNaN(newKey);
        if (newKey > keys[id]) throw new IllegalArgumentException("Key increase: use setKey");
        keys[id] = newKey;
        siftUp(position[id]);
    }

    /** Changes the key of a present id in either direction. */
    public void setKey(int id, float newKey) {
        requireContained(id);
        requireNotNaN(newKey);
        float old = keys[id];
        keys[id] = newKey;
        if (newKey < old) siftUp(position[id]);
        else if (newKey > old) siftDown(position[id]);
    }

    /** Inserts the id, or lowers its key if the new key is smaller. Returns true if the heap changed. */
    public boolean insertOrDecrease(int id, float key) {
        if (contains(id)) {
            if (key >= keys[id]) return false;
            decreaseKey(id, key);
            return true;
        }
        insert(id, key);
        return true;
    }

    public int peekMin() {
        if (size == 0) throw new NoSuchElementException("Heap is empty");
        return heap[0];
    }

    public float peekMinKey() { return keys[peekMin()]; }

    public int pollMin() {
        if (size == 0) throw new NoSuchElementException("Heap is empty");
        int top = heap[0];
        position[top] = ABSENT;
        size--;
        if (size > 0) {
            int last = heap[size];
            heap[0] = last;
            position[last] = 0;
            siftDown(0);
        }
        return top;
    }

    /** Removes every entry in O(size) without releasing storage. */
    public void clear() {
        for (int slot = 0; slot < size; slot++) position[heap[slot]] = ABSENT;
        size = 0;
    }

    /** Current id capacity, for retention policies. */
    public int idCapacity() { return position.length; }

    private void siftUp(int slot) {
        int id = heap[slot];
        float key = keys[id];
        while (slot > 0) {
            int parent = (slot - 1) >>> 1;
            int parentId = heap[parent];
            if (keys[parentId] <= key) break;
            heap[slot] = parentId;
            position[parentId] = slot;
            slot = parent;
        }
        heap[slot] = id;
        position[id] = slot;
    }

    private void siftDown(int slot) {
        int id = heap[slot];
        float key = keys[id];
        int half = size >>> 1;
        while (slot < half) {
            int child = (slot << 1) + 1;
            int childId = heap[child];
            int right = child + 1;
            if (right < size && keys[heap[right]] < keys[childId]) {
                child = right;
                childId = heap[right];
            }
            if (key <= keys[childId]) break;
            heap[slot] = childId;
            position[childId] = slot;
            slot = child;
        }
        heap[slot] = id;
        position[id] = slot;
    }

    private void ensureIdCapacity(int required) {
        if (required <= position.length) return;
        int next = position.length;
        while (next < required) {
            int doubled = next << 1;
            next = doubled > next ? doubled : required;
        }
        int oldLength = position.length;
        heap = Arrays.copyOf(heap, next);
        keys = Arrays.copyOf(keys, next);
        position = Arrays.copyOf(position, next);
        Arrays.fill(position, oldLength, next, ABSENT);
    }

    private void requireContained(int id) {
        if (!contains(id)) throw new IllegalArgumentException("Id not in heap: " + id);
    }

    private static void requireNotNaN(float key) {
        if (key != key) throw new IllegalArgumentException("NaN key");
    }
}

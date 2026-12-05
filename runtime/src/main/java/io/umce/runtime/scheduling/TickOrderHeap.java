package io.umce.runtime.scheduling;

import java.util.Arrays;
import java.util.NoSuchElementException;

/**
 * Min-heap of scheduled entries ordered by (time, priority, order) with the sort keys stored in
 * primitive arrays, so no per-entry key object or comparator call is needed. The caller supplies
 * the same priority rank and sub-order its existing comparator uses; entries that tie on all
 * three keys come out in unspecified order. Not thread-safe.
 */
public final class TickOrderHeap<T> {
    private static final int MINIMUM_CAPACITY = 16;

    private long[] times = new long[MINIMUM_CAPACITY];
    private int[] priorities = new int[MINIMUM_CAPACITY];
    private long[] orders = new long[MINIMUM_CAPACITY];
    private Object[] payloads = new Object[MINIMUM_CAPACITY];
    private int size;

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    public void add(long time, int priority, long order, T payload) {
        if (size == times.length) grow();
        siftUp(size++, time, priority, order, payload);
    }

    public long peekTime() {
        if (size == 0) throw new NoSuchElementException("Heap is empty");
        return times[0];
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        if (size == 0) throw new NoSuchElementException("Heap is empty");
        return (T) payloads[0];
    }

    @SuppressWarnings("unchecked")
    public T poll() {
        if (size == 0) throw new NoSuchElementException("Heap is empty");
        T result = (T) payloads[0];
        size--;
        if (size > 0) {
            siftDown(0, times[size], priorities[size], orders[size], payloads[size]);
        }
        payloads[size] = null;
        return result;
    }

    /** Polls the first entry whose time is at or before {@code now}, or returns null. */
    public T pollDue(long now) {
        if (size == 0 || times[0] > now) return null;
        return poll();
    }

    public void clear() {
        Arrays.fill(payloads, 0, size, null);
        size = 0;
    }

    /** Releases storage above {@code retainedCapacityLimit} once the heap is empty. */
    public void trim(int retainedCapacityLimit) {
        if (size != 0) throw new IllegalStateException("Heap is not empty");
        int capacity = Math.max(retainedCapacityLimit, MINIMUM_CAPACITY);
        if (times.length <= capacity) return;
        times = new long[capacity];
        priorities = new int[capacity];
        orders = new long[capacity];
        payloads = new Object[capacity];
    }

    private void siftUp(int slot, long time, int priority, long order, Object payload) {
        while (slot > 0) {
            int parent = (slot - 1) >>> 1;
            if (!before(time, priority, order, times[parent], priorities[parent], orders[parent])) break;
            move(parent, slot);
            slot = parent;
        }
        store(slot, time, priority, order, payload);
    }

    private void siftDown(int slot, long time, int priority, long order, Object payload) {
        int half = size >>> 1;
        while (slot < half) {
            int child = (slot << 1) + 1;
            int right = child + 1;
            if (right < size && before(times[right], priorities[right], orders[right],
                    times[child], priorities[child], orders[child])) {
                child = right;
            }
            if (!before(times[child], priorities[child], orders[child], time, priority, order)) break;
            move(child, slot);
            slot = child;
        }
        store(slot, time, priority, order, payload);
    }

    private static boolean before(long timeA, int priorityA, long orderA,
                                  long timeB, int priorityB, long orderB) {
        if (timeA != timeB) return timeA < timeB;
        if (priorityA != priorityB) return priorityA < priorityB;
        return orderA < orderB;
    }

    private void move(int from, int to) {
        times[to] = times[from];
        priorities[to] = priorities[from];
        orders[to] = orders[from];
        payloads[to] = payloads[from];
    }

    private void store(int slot, long time, int priority, long order, Object payload) {
        times[slot] = time;
        priorities[slot] = priority;
        orders[slot] = order;
        payloads[slot] = payload;
    }

    private void grow() {
        int next = times.length + (times.length >> 1) + 1;
        if (next < 0) throw new OutOfMemoryError("Heap capacity overflow");
        times = Arrays.copyOf(times, next);
        priorities = Arrays.copyOf(priorities, next);
        orders = Arrays.copyOf(orders, next);
        payloads = Arrays.copyOf(payloads, next);
    }
}

package io.umce.runtime.scheduling;

import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class TickOrderHeapTest {
    private static final class Entry {
        final long time;
        final int priority;
        final long order;
        Entry(long time, int priority, long order) {
            this.time = time;
            this.priority = priority;
            this.order = order;
        }
    }

    @Test
    void ordersByTimeThenPriorityThenSubOrder() {
        TickOrderHeap<String> heap = new TickOrderHeap<String>();
        heap.add(10L, 0, 3L, "d");
        heap.add(5L, 2, 1L, "c");
        heap.add(5L, -1, 9L, "b");
        heap.add(5L, -1, 2L, "a");
        heap.add(11L, -3, 0L, "e");
        assertEquals(5L, heap.peekTime());
        assertEquals("a", heap.poll());
        assertEquals("b", heap.poll());
        assertEquals("c", heap.poll());
        assertEquals("d", heap.poll());
        assertEquals("e", heap.poll());
        assertTrue(heap.isEmpty());
    }

    @Test
    void pollDueOnlyReturnsEntriesThatAreDue() {
        TickOrderHeap<String> heap = new TickOrderHeap<String>();
        assertNull(heap.pollDue(100L));
        heap.add(7L, 0, 0L, "x");
        assertNull(heap.pollDue(6L));
        assertEquals(1, heap.size());
        assertEquals("x", heap.pollDue(7L));
        assertNull(heap.pollDue(1000L));
    }

    @Test
    void clearTrimAndEmptyAccessBehave() {
        TickOrderHeap<Object> heap = new TickOrderHeap<Object>();
        assertThrows(NoSuchElementException.class, heap::poll);
        assertThrows(NoSuchElementException.class, heap::peek);
        assertThrows(NoSuchElementException.class, heap::peekTime);
        for (int index = 0; index < 1000; index++) heap.add(index, 0, index, new Object());
        assertThrows(IllegalStateException.class, () -> heap.trim(16));
        heap.clear();
        assertEquals(0, heap.size());
        heap.trim(16);
        heap.add(1L, 0, 0L, "again");
        assertEquals("again", heap.poll());
    }

    @Test
    void producesTheSameSequenceAsAPriorityQueueUsingTheSameComparator() {
        Comparator<Entry> comparator = new Comparator<Entry>() {
            @Override public int compare(Entry left, Entry right) {
                int byTime = Long.compare(left.time, right.time);
                if (byTime != 0) return byTime;
                int byPriority = Integer.compare(left.priority, right.priority);
                return byPriority != 0 ? byPriority : Long.compare(left.order, right.order);
            }
        };
        Random random = new Random(2024);
        PriorityQueue<Entry> reference = new PriorityQueue<Entry>(comparator);
        TickOrderHeap<Entry> heap = new TickOrderHeap<Entry>();
        long nextOrder = 0;
        for (int step = 0; step < 60000; step++) {
            if (reference.isEmpty() || random.nextInt(5) < 3) {
                Entry entry = new Entry(random.nextInt(50), random.nextInt(7) - 3, nextOrder++);
                reference.add(entry);
                heap.add(entry.time, entry.priority, entry.order, entry);
            } else {
                assertSame(reference.poll(), heap.poll());
            }
            assertEquals(reference.size(), heap.size());
            if (!reference.isEmpty()) assertEquals(reference.peek().time, heap.peekTime());
        }
        while (!reference.isEmpty()) assertSame(reference.poll(), heap.poll());
    }
}

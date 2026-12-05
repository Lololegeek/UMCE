import io.umce.runtime.network.VarIntCodec;
import io.umce.runtime.pathfinding.EpochLongIntMap;
import io.umce.runtime.pathfinding.IndexedMinHeap;
import io.umce.runtime.scheduling.TickOrderHeap;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Single-thread JVM microbenchmarks for the runtime cores against straightforward JDK baselines.
 * These numbers say nothing about a live server: they only show whether a core is worth wiring in.
 *
 * Run from the repository root after compiling the runtime module:
 *   java -cp runtime/build/classes/java/main tools/java/RuntimeCoresMicrobench.java
 */
public final class RuntimeCoresMicrobench {
    private static final int ROUNDS = 15;
    private static long sink;

    private interface Task { long run(); }

    public static void main(String[] args) {
        System.out.println("UMCE runtime cores microbenchmark (median of " + ROUNDS + " rounds, lower is better)");
        System.out.println("java " + System.getProperty("java.version") + ", " + Runtime.getRuntime().availableProcessors() + " cpus");
        System.out.println();
        pathfindingHeap();
        pathfindingMap();
        varIntSize();
        tickHeap();
        System.out.println();
        System.out.println("(sink " + sink + ")");
    }

    // ---- pathfinding: heap with decrease-key -------------------------------------------------

    private static final class HeapNode {
        int index = -1;
        float key;
    }

    /** Same algorithm as the core but over per-search node objects, as a vanilla-style baseline. */
    private static final class ObjectHeap {
        private HeapNode[] items = new HeapNode[16];
        private int size;

        void insert(HeapNode node) {
            if (size == items.length) items = Arrays.copyOf(items, size * 2);
            node.index = size;
            items[size] = node;
            up(size++);
        }

        void decrease(HeapNode node, float key) {
            node.key = key;
            up(node.index);
        }

        HeapNode poll() {
            HeapNode top = items[0];
            items[0] = items[--size];
            items[size] = null;
            if (size > 0) {
                items[0].index = 0;
                down(0);
            }
            top.index = -1;
            return top;
        }

        private void up(int slot) {
            HeapNode node = items[slot];
            while (slot > 0) {
                int parent = (slot - 1) >> 1;
                HeapNode p = items[parent];
                if (p.key <= node.key) break;
                items[slot] = p;
                p.index = slot;
                slot = parent;
            }
            items[slot] = node;
            node.index = slot;
        }

        private void down(int slot) {
            HeapNode node = items[slot];
            int half = size >> 1;
            while (slot < half) {
                int child = 2 * slot + 1;
                if (child + 1 < size && items[child + 1].key < items[child].key) child++;
                if (node.key <= items[child].key) break;
                items[slot] = items[child];
                items[slot].index = slot;
                slot = child;
            }
            items[slot] = node;
            node.index = slot;
        }
    }

    private static void pathfindingHeap() {
        final int nodes = 4000;
        final float[] initial = new float[nodes];
        final float[] improved = new float[nodes];
        Random random = new Random(1);
        for (int i = 0; i < nodes; i++) {
            initial[i] = random.nextInt(100000);
            improved[i] = initial[i] - random.nextInt(50000);
        }
        final IndexedMinHeap reused = new IndexedMinHeap(nodes);
        report("search heap, 4000 nodes, half re-keyed (per search)",
                "per-search objects", new Task() {
                    @Override public long run() {
                        ObjectHeap heap = new ObjectHeap();
                        HeapNode[] objects = new HeapNode[nodes];
                        for (int i = 0; i < nodes; i++) {
                            objects[i] = new HeapNode();
                            objects[i].key = initial[i];
                            heap.insert(objects[i]);
                        }
                        for (int i = 0; i < nodes; i += 2) heap.decrease(objects[i], improved[i]);
                        long total = 0;
                        for (int i = 0; i < nodes; i++) total += (long) heap.poll().key;
                        return total;
                    }
                },
                "IndexedMinHeap, reused", new Task() {
                    @Override public long run() {
                        IndexedMinHeap heap = reused;
                        for (int i = 0; i < nodes; i++) heap.insert(i, initial[i]);
                        for (int i = 0; i < nodes; i += 2) heap.decreaseKey(i, improved[i]);
                        long total = 0;
                        for (int i = 0; i < nodes; i++) { float key = heap.peekMinKey(); heap.pollMin(); total += (long) key; }
                        heap.clear();
                        return total;
                    }
                });
    }

    // ---- pathfinding: packed position -> node id ---------------------------------------------

    private static void pathfindingMap() {
        final int entries = 3000;
        final long[] keys = new long[entries * 2];
        Random random = new Random(2);
        for (int i = 0; i < keys.length; i++) {
            keys[i] = ((long) random.nextInt(4096) << 38) | ((long) random.nextInt(256) << 26) | random.nextInt(4096);
        }
        final EpochLongIntMap reused = new EpochLongIntMap(entries);
        report("position -> node id, 3000 inserts + 6000 lookups (per search)",
                "HashMap<Long,Integer>", new Task() {
                    @Override public long run() {
                        Map<Long, Integer> map = new HashMap<Long, Integer>();
                        for (int i = 0; i < entries; i++) map.put(keys[i], i);
                        long total = 0;
                        for (long key : keys) {
                            Integer value = map.get(key);
                            total += value == null ? -1 : value;
                        }
                        return total;
                    }
                },
                "EpochLongIntMap, reused", new Task() {
                    @Override public long run() {
                        EpochLongIntMap map = reused;
                        for (int i = 0; i < entries; i++) map.put(keys[i], i);
                        long total = 0;
                        for (long key : keys) total += map.get(key);
                        map.clear();
                        return total;
                    }
                });
        System.out.println("    note: Minecraft uses fastutil maps, which sit between these two; this baseline overstates the gap");
    }

    // ---- network: VarInt size ----------------------------------------------------------------

    private static int loopSize(int value) {
        for (int i = 1; i < 5; i++) {
            if ((value & -1 << i * 7) == 0) return i;
        }
        return 5;
    }

    private static void varIntSize() {
        final int[] values = new int[1 << 16];
        Random random = new Random(3);
        for (int i = 0; i < values.length; i++) values[i] = random.nextInt() >>> random.nextInt(32);
        report("VarInt size of 65536 mixed-magnitude values",
                "shift loop (vanilla-style)", new Task() {
                    @Override public long run() {
                        long total = 0;
                        for (int value : values) total += loopSize(value);
                        return total;
                    }
                },
                "VarIntCodec.sizeOf", new Task() {
                    @Override public long run() {
                        long total = 0;
                        for (int value : values) total += VarIntCodec.sizeOf(value);
                        return total;
                    }
                });
    }

    // ---- scheduling: ordered tick queue ------------------------------------------------------

    private static final class Tick {
        final long time;
        final int priority;
        final long order;
        Tick(long time, int priority, long order) {
            this.time = time;
            this.priority = priority;
            this.order = order;
        }
    }

    private static void tickHeap() {
        final int ticks = 20000;
        final long[] times = new long[ticks];
        final int[] priorities = new int[ticks];
        Random random = new Random(6);
        for (int i = 0; i < ticks; i++) {
            times[i] = random.nextInt(2000);
            priorities[i] = random.nextInt(7) - 3;
        }
        final Comparator<Tick> comparator = new Comparator<Tick>() {
            @Override public int compare(Tick a, Tick b) {
                int byTime = Long.compare(a.time, b.time);
                if (byTime != 0) return byTime;
                int byPriority = Integer.compare(a.priority, b.priority);
                return byPriority != 0 ? byPriority : Long.compare(a.order, b.order);
            }
        };
        final TickOrderHeap<Tick> reused = new TickOrderHeap<Tick>();
        report("scheduled ticks, 20000 adds then drain (entry objects exist in both)",
                "PriorityQueue + comparator", new Task() {
                    @Override public long run() {
                        PriorityQueue<Tick> queue = new PriorityQueue<Tick>(16, comparator);
                        for (int i = 0; i < ticks; i++) queue.add(new Tick(times[i], priorities[i], i));
                        long total = 0;
                        while (!queue.isEmpty()) total += queue.poll().order;
                        return total;
                    }
                },
                "TickOrderHeap, reused", new Task() {
                    @Override public long run() {
                        TickOrderHeap<Tick> heap = reused;
                        for (int i = 0; i < ticks; i++) heap.add(times[i], priorities[i], i, new Tick(times[i], priorities[i], i));
                        long total = 0;
                        while (!heap.isEmpty()) total += heap.poll().order;
                        return total;
                    }
                });
    }

    // ---- harness -----------------------------------------------------------------------------

    private static void report(String title, String baselineName, Task baseline, String candidateName, Task candidate) {
        long expected = baseline.run();
        long actual = candidate.run();
        if (expected != actual) throw new IllegalStateException(title + ": results differ " + expected + " vs " + actual);
        double base = median(baseline);
        double cand = median(candidate);
        System.out.println(title);
        System.out.printf("    %-34s %10.1f us%n", baselineName, base / 1000.0);
        System.out.printf("    %-34s %10.1f us   (%+.1f%%)%n", candidateName, cand / 1000.0, (cand - base) / base * 100.0);
    }

    private static double median(Task task) {
        for (int i = 0; i < 300; i++) sink += task.run();
        double[] samples = new double[ROUNDS];
        for (int round = 0; round < ROUNDS; round++) {
            int iterations = 40;
            long start = System.nanoTime();
            for (int i = 0; i < iterations; i++) sink += task.run();
            samples[round] = (System.nanoTime() - start) / (double) iterations;
        }
        Arrays.sort(samples);
        return samples[ROUNDS / 2];
    }
}

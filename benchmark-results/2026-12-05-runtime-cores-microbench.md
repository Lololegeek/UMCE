# Runtime cores microbenchmark

Single-thread JVM microbenchmarks of the new platform-neutral cores in `runtime` against straightforward baselines. Source: `tools/java/RuntimeCoresMicrobench.java`. Environment: 2-vCPU cloud sandbox, OpenJDK 21.0.13, no Minecraft, no server, no other load control. Each figure is the median of 15 rounds; five full runs were made, and the range of the relative change is reported.

These results only show whether a core is worth wiring into a server hook. They are not server measurements and prove no MSPT, CPU, tail-latency or memory benefit.

| Core | Baseline | Relative time across 5 runs | Caveat |
|---|---|---:|---|
| `IndexedMinHeap` (reused, primitive arrays) | Intrusive object heap with per-search node allocation | -12% to -47% | Much of the gap is allocation and reuse, not the sift loops. Run-to-run spread is large |
| `EpochLongIntMap` (reused, O(1) clear) | `HashMap<Long,Integer>` | -70% to -84% | Minecraft uses fastutil maps, which are faster than `HashMap`; the real gap will be smaller |
| `VarIntCodec.sizeOf` | Shift-loop size computation similar to vanilla's | -93% | The absolute cost per call is tiny; the gain matters only at very high packet rates |
| `TickOrderHeap` (reused, primitive keys) | `PriorityQueue` + comparator over the same entry objects | -8% to -13% | Entry allocation dominates both sides |

## Rejected and removed

`FreeRunBitmap`, a word-level first-fit free-run finder meant for region-file sector allocation, was built and tested for parity with `BitSet`, then benchmarked against the `BitSet.nextClearBit` / `nextSetBit` loop that the vanilla sector bitmap already uses. It was 14% and 16% slower in the two runs made (312.1 -> 356.9 us and 305.6 -> 355.2 us over 3,000 allocations). The code was removed rather than kept as an unused option.

`BoundedByteScratch` (reusable serialization buffer) and `PacketBatchBudget` (flush-decision counter) were also dropped before benchmarking: neither can be measured without a server, and a comparable bounded snapshot buffer already failed timing and CPU acceptance. Chunk/IO/NBT and packet batching therefore have no code in this change.

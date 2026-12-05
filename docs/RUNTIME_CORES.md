# Runtime cores

Platform-neutral building blocks in the `runtime` module (Java 8 bytecode). They contain no Minecraft types, so they are unit-tested without a server and can be reused by any adapter. **None is wired into a Fabric hook yet, and none changes gameplay today.** Wiring one in is a separate patch that must start OFF, be tested for parity against the vanilla structure it replaces, and pass the paired stress harness before promotion.

Microbenchmark results, caveats and rejected candidates are in
[`benchmark-results/2026-12-05-runtime-cores-microbench.md`](../benchmark-results/2026-12-05-runtime-cores-microbench.md). Reproduce with `tools/java/RuntimeCoresMicrobench.java`.

| Core | Package | Intended replacement point | Parity tests |
|---|---|---|---|
| `IndexedMinHeap` | `pathfinding` | Path-search open set that needs decrease-key | Randomized model against a reference array |
| `EpochLongIntMap` | `pathfinding` | Per-search packed position to node id lookups | Randomized against `HashMap`, clustered keys, repeated clears |
| `VarIntCodec` | `network` | VarInt size computation and encoding on byte arrays | Against the loop implementation at every size boundary, round trips, truncation, overlong input |
| `TickOrderHeap` | `scheduling` | Scheduled-tick queue ordered by time, priority rank and sub-order | Same pop sequence as `PriorityQueue` with the equivalent comparator |

## Contracts to keep when wiring

- **Thread ownership.** None of these types is thread-safe. Use one instance per owning thread and never share one across Minecraft's server thread and a worker.
- **Ordering.** `IndexedMinHeap` breaks ties arbitrarily; confirm the vanilla search result does not depend on tie order, or add a deterministic tie key before wiring. `TickOrderHeap` expects the caller to pass the same priority rank and sub-order the existing comparator uses, and entries tying on all three keys are unordered.
- **Reuse.** `clear()` on the heaps and `EpochLongIntMap` keeps storage so repeated searches do not allocate. Use `EpochLongIntMap.clearAndTrim` after unusually large searches so one huge search cannot pin memory.
- **Unknown mods.** Like the existing patches, a hook that replaces a vanilla structure should be skipped when a mod known to transform the same class is present.

## Not implemented

Chunk loading, saving, NBT and region-file I/O and packet batching have no code in this change. See the rejected-candidate notes in the benchmark report for what was tried and why it was removed.

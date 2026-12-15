# Long-session OutOfMemoryError, 2026-12-14

## Crash

Opening the RollerCoaster Tycoon 3 session on the release build (0.16.0,
Pixel 9) killed the app:

```
FATAL EXCEPTION: main
Process: ai.opencode.drive, PID: 8159
java.lang.OutOfMemoryError: Failed to allocate a 6045712 byte allocation with
6032960 free bytes and 5891KB until OOM, target footprint 268435456,
growth limit 268435456
```

The 256 MB heap limit was reached. The top frame is R8-obfuscated
(`PlayedAudioTracker` per the mapping), but an OOM's frame is where the last
allocation failed, not what filled the heap.

## It is churn, not a leak

The same long-session state, dumped by the debug build's forced-GC
`HEAP_DUMP` receiver:

- Java heap before the dump: **160 MB used / 171 MB total**
- After the forced GC: **10 MB used / 27 MB total**
- The HPROF itself: 32.4 MB

Almost the whole heap was unreachable garbage. MAT on an earlier dump found
no app-level retainer either, and a two-dump comparison across several long
sessions grew only 8.0 -> 8.2 MB (2.5%).

## Fixes

- Allocation reductions in the hot paths (measured): Gyro `renderInto`
  9,746.8 -> 459.6 B per frame, RollingNumber 2,390.8 -> 1,453.9 B,
  MotionRole.curve 44.4 -> 0 B.
- `android:largeHeap="true"`: the Pixel reports `dalvik.vm.heapgrowthlimit`
  256 MB and `dalvik.vm.heapsize` 512 MB, and the app now runs with
  `Runtime.maxMemory() = 536870912` (verified by the debug heap-dump log)
  instead of 268435456. The post-GC live set is about 10 MB, so the larger
  heap is GC headroom, not a leak being papered over.

The OOM should no longer kill the app at 256 MB; on a device with less free
memory the system may still reclaim it, which is ordinary memory pressure.

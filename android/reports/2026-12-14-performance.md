# Performance measurements, 2026-12-14

Pixel 9, release build 0.16.0 (Android 17 / API 37), unless noted.
Sources: `am start -W`, `dumpsys meminfo`, `dumpsys gfxinfo` (summary and
`framestats`), and the JVM benchmark tests.

## Launch

- Total (am start -W): 295 ms, wait 297 ms.
- PSS after launch: 156 MB.

## Scrolling a long session

1,950 frames: 1 janky (0.05%), 50th 5 ms, 99th 9 ms.

## The RCT3 session, 130 mixed swipes

60 down, 40 up, 30 short flings:

```
Total frames rendered: 3069
Janky frames: 14 (0.46%)
50th 5 ms, 90th 7 ms, 95th 9 ms, 99th 16 ms
Number Missed Vsync: 3, Slow UI thread: 13, Slow issue draw: 2
```

The worst steady-state frame in the last 120 was 11.6 ms (record 4.3,
swap 3.2, GPU 2.3). No lag reproduced on this build.

## Opening a heavy session

Worst frame per run, five runs: 15.7, 21.4, 15.7, 15.3, 26.7 ms (median
15.7). The first run after install peaked at 61.2 ms: input 7.9,
layout 15.3, draw-command record 24.7, swap 9.1, GPU 3.4.

## Typing and drawer

- Typing in the composer: 104 frames, 1 janky (0.96%), 99th 18 ms.
- Drawer opening: 69 frames, 1 janky (1.45%), 99th 18 ms.

## Allocation guardrails

The benchmark tests now fail over these per-frame budgets:

| Path | Measured | Budget | Before |
|---|---|---|---|
| RollingNumber frame | 1,453.9 B | 1,800 B | 2,390.8 B |
| MotionRole.curve | 0 B/call | 8 B | 44.4 B |
| Gyro render | 2,942.3 B | 4,000 B | 9,746.8 B |
| Gyro renderInto | 459.6 B | 1,000 B | 3,296.6 B |

# Upstream merge prep

The fork-specific car work (`:feature:drive`, `:feature:auto`, the Android Auto
manifest) is not meant for upstream. The general improvements are on a separate
branch built from `anomalyco/opencode-android` `dev`:

**`improvements/core-perf`** (pushed to this fork), branched from upstream
`a70067710` with six commits:

| Commit | Change | Evidence |
|---|---|---|
| `dde549ac8` | `SharedStore` loads keys independently (per-key latch, no global lock across a first disk read); `AmbientClock` shares one sample per frame; `SpringSolver.hashCode` builds the hash directly | new JVM tests: a blocked key doesn't delay another, same-frame sample is identical, equal solvers share a hash |
| `6b81a1f67` | `OpenCodeTextFieldDefaults.colors()` and the derived text style/cursor are remembered by the theme objects | compile + existing tests |
| `90584b433` | `RollingNumberModel.frame`: closed-form spring once per frame, settled-spring short-circuit, primitive blur bands, in-place slot shift, cached digit glyphs | `RollingNumberBenchmarkTests`: **4217.7 ns / 2390.8 B per frame -> 3033.5 ns / 1459.2 B** (-28 % CPU, -39 % allocations); `RollingNumberTests` 9/9 |
| `7943a2a37` | Image loader with 64 MB memory and disk caches, memory cache cleared on `onTrimMemory(RUNNING_LOW)` | `ImageLoaderConfigTests` asserts both caps |
| `a49650081` | `MotionRole.curve()` caches its curve per tuning revision | `MotionCurveBenchmarkTests`: **74.51 ns / 44.40 B per call -> 37.51 ns / 0.00 B** (-50 % CPU, no allocation) |
| `57f823291` | Ask for Nearby devices on first resume, not only after a connect attempt (pairing can't reach a local server without it) | `LocalNetworkPermissionTests` 2/2; on the Pixel 9 the dialog appears on launch and granting sets `ACCESS_LOCAL_NETWORK: granted=true` |

## Verified against upstream dev

On the build VM, checked out from this branch on top of upstream `dev`:

```sh
./gradlew :core:testDebugUnitTest \
  --tests "ai.opencode.core.motion.*" \
  --tests "ai.opencode.core.sharing.*" \
  --tests "ai.opencode.core.ui.RollingNumber*" \
  :app:testDebugUnitTest --tests "ai.opencode.app.ImageLoaderConfigTests" \
  :app:assembleDebug
# BUILD SUCCESSFUL in 4m 26s
# 304 actionable tasks: 169 executed, 135 from cache
```

## Opening it upstream

Upstream's `AGENTS.md` says it does not accept pull requests from outside
contributors and asks for an issue instead, and a `close-outside-prs` workflow
enforces that. The branch is kept ready so it can be pushed as a PR (or split
per commit) if that changes, or reused in this fork.

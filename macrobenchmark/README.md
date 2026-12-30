# Serenade Benchmarks Plan

Target metrics to measure on a physical arm64 device using AndroidX Macrobenchmark:

1. **Cold Startup (`Time To Initial Display`)**
   - Baseline vs. `app/baseline-prof.txt` applied.
   - Verify `EngineBootstrap.warmUp()` and `AdblockSnapshotLoader` do not block frame 1.
2. **UI Scroll & Gesture Smoothness**
   - Frame timing (`p50`/`p95`/`p99` ms, jank %) while opening `DepthStackTabSwitcher` and `PrismMorphMenu`.
   - Address bar scroll collapse powered by `BarHidePlan`.
3. **Adblock Request Overhead**
   - Measure `AdblockManager.intercept()` latency (`p50`/`p95` ms per subresource request) under multi-tab load.

# Recommendation Engine

## Purpose

The recommendation engine answers the question:

> "Given a set of benchmark results for a model and workload, which execution backend
> provides the best characteristics, and why?"

The output is an **explainable, deterministic recommendation** — not a black box score.
Every recommendation can be reproduced from the input benchmark results.

---

## How It Works

### Step 1: Score each backend

Each backend receives a score in 7 dimensions:

| Dimension | What it measures | Better when |
|---|---|---|
| Latency | Final-window P50 (steady-state) | Lower |
| Tail latency | P99 | Lower |
| Throughput | Inferences per second | Higher |
| Stability | CoV + sustained degradation% | Lower |
| Thermal behavior | Thermal event severity | Lower |
| Initialization cost | modelLoadMs + delegateInitMs | Lower |
| Memory usage | Native heap + Java heap | Lower |

Each dimension is normalized to [0, 1] across the competing backends:
- Score 1.0 = best value for that dimension
- Score 0.0 = worst value

### Step 2: Apply workload-specific weights

Different workloads require different tradeoffs:

| Weight | BURST | FIXED_ITERATION | SUSTAINED_DURATION |
|---|---|---|---|
| Latency | 0.30 | 0.30 | 0.20 |
| Tail latency | 0.20 | 0.25 | 0.20 |
| Throughput | 0.10 | 0.15 | 0.15 |
| Stability | 0.10 | 0.15 | 0.20 |
| Thermal | 0.03 | 0.05 | 0.15 |
| Initialization | 0.22 | 0.05 | 0.02 |
| Memory | 0.05 | 0.05 | 0.08 |

Weights sum to 1.0.

**Why initialization cost matters for BURST workloads:**

In a burst scenario (e.g. on-demand inference triggered by user action), the model
must be loaded and the delegate initialized on each session. A GPU delegate with
500ms initialization overhead is a poor fit for a response-time-sensitive workload
even if its raw inference latency is lower.

### Step 3: Detect ties

If the top two backends score within 3% of each other (absolute), the recommendation
is reported as `TIE` with `RecommendationConfidence.TIE`. Both backends are listed
as viable alternatives.

### Step 4: Build explanation

The explanation is generated deterministically from the actual metric values:
- Which backend won
- Which dimensions it won on
- Key metric values
- Score margin over the runner-up

### Step 5: Report tradeoffs

Tradeoffs are noted when a non-winning backend has a meaningful advantage in a
specific dimension:

- Initialization cost: if non-winner initializes >20% faster
- Tail latency: if non-winner P99 is >10% lower
- Sustained degradation: if non-winner degrades >10% less

---

## Latency for Sustained Workloads

For `SUSTAINED_DURATION` workloads, the **latency score uses `finalWindowP50Ms`**
rather than the overall P50. This reflects actual steady-state performance after
thermal stabilization, which is the relevant metric for a sustained deployment scenario.

Example: A GPU backend may show P50=5ms for the first 30 seconds but 11ms after
5 minutes of sustained load. The `finalWindowP50Ms` captures 11ms as the true
sustained latency, correctly penalizing this backend in sustained workload scoring.

---

## What the Engine Does NOT Do

- No ML model is used to make recommendations.
- No LLM is involved.
- Recommendations are not personalized or adaptive.
- The engine does not access device-specific databases or calibration data.
- The engine cannot account for factors not present in the benchmark results
  (driver bugs, thermal environment, other app activity).

---

## Example Recommendation Output

```
Recommended backend: NNAPI
Confidence: MEDIUM

For a SUSTAINED_DURATION workload, NNAPI scored highest across the weighted
dimensions (latency, tail latency, throughput, stability, thermal behavior).

Key metrics:
  P50 latency:   8.41 ms
  P95 latency:   9.87 ms
  P99 latency:   10.23 ms
  Throughput:    118.9 inf/s
  CoV:           0.041
  Degradation:   4.8%
  Init overhead: 180 ms

Score margin over GPU: 0.147

TRADEOFFS
• Tail latency: GPU has lower P99 (7.2ms vs 10.2ms). Prefer it for latency-critical paths.
• Initialization: CPU initializes faster (45ms vs 180ms). Relevant for short burst workloads.
```

---

## Unit Testing

The recommendation engine is comprehensively tested in:

```
benchmark-core/src/test/kotlin/com/mlperflab/core/recommendation/RecommendationEngineTest.kt
```

Tests verify:
- Insufficient data handling (< 2 backends)
- Clear winner detection with HIGH confidence
- Sustained workload preferring stable backend
- Burst workload penalizing initialization cost
- Score normalization to [0, 1]
- Tie detection with identical metrics
- Explanation contains winner name
- Tradeoffs populated for meaningful differences

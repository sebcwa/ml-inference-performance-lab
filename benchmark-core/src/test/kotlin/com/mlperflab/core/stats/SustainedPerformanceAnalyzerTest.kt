package com.mlperflab.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class SustainedPerformanceAnalyzerTest {

    @Test
    fun `zero degradation for uniform latency sequence`() {
        val samples = List(100) { 10.0 }
        val result = SustainedPerformanceAnalyzer.analyze(samples, windowSize = 10)

        assertThat(result.initialWindowP50Ms).isWithin(1e-9).of(10.0)
        assertThat(result.finalWindowP50Ms).isWithin(1e-9).of(10.0)
        assertThat(result.degradationPercent).isWithin(1e-9).of(0.0)
    }

    @Test
    fun `positive degradation when latency increases over time`() {
        // First 50 iterations: 10ms; last 50: 20ms → degradation ≈ 100%
        val samples = List(50) { 10.0 } + List(50) { 20.0 }
        val result = SustainedPerformanceAnalyzer.analyze(samples, windowSize = 20)

        assertThat(result.initialWindowP50Ms).isWithin(0.1).of(10.0)
        assertThat(result.finalWindowP50Ms).isWithin(0.1).of(20.0)
        assertThat(result.degradationPercent).isGreaterThan(50.0)
    }

    @Test
    fun `negative degradation when latency decreases (warm-up effect)`() {
        // First 50: 20ms; last 50: 10ms (GPU shader compilation completing)
        val samples = List(50) { 20.0 } + List(50) { 10.0 }
        val result = SustainedPerformanceAnalyzer.analyze(samples, windowSize = 20)

        assertThat(result.degradationPercent).isLessThan(0.0)
    }

    @Test
    fun `time series is non-empty for sufficient data`() {
        val samples = List(100) { it.toDouble() }
        val result = SustainedPerformanceAnalyzer.analyze(samples, windowSize = 10)

        assertThat(result.latencyTimeSeries).isNotEmpty()
    }

    @Test
    fun `window is clamped for small sample size`() {
        val samples = listOf(5.0, 6.0, 7.0, 8.0)
        // windowSize=20 gets clamped to max(1, 4/2) = 2
        val result = SustainedPerformanceAnalyzer.analyze(samples, windowSize = 20)
        assertThat(result.windowSizeIterations).isAtMost(samples.size)
    }

    @Test
    fun `single element list produces valid result`() {
        val result = SustainedPerformanceAnalyzer.analyze(listOf(10.0), windowSize = 10)
        assertThat(result.degradationPercent).isEqualTo(0.0)
    }
}

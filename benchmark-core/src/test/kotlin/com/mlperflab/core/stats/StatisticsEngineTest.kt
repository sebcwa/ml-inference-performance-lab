package com.mlperflab.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream
import kotlin.math.sqrt

/**
 * Unit tests for [StatisticsEngine].
 *
 * The percentile method used is "nearest rank" (ceiling-based ordinal rank).
 * Each test documents the expected value according to that definition.
 */
class StatisticsEngineTest {

    // -----------------------------------------------------------------------
    // percentile — basic correctness
    // -----------------------------------------------------------------------

    @Test
    fun `percentile of single element list returns that element`() {
        assertThat(StatisticsEngine.percentile(listOf(42.0), 50.0)).isEqualTo(42.0)
        assertThat(StatisticsEngine.percentile(listOf(42.0), 0.0)).isEqualTo(42.0)
        assertThat(StatisticsEngine.percentile(listOf(42.0), 100.0)).isEqualTo(42.0)
    }

    @Test
    fun `p50 of odd-length sequential list returns middle element`() {
        // [1,2,3,4,5] — nearest rank for p50: ceil(0.5*5)-1 = ceil(2.5)-1 = 3-1 = 2  => samples[2] = 3
        val result = StatisticsEngine.percentile(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 50.0)
        assertThat(result).isEqualTo(3.0)
    }

    @Test
    fun `p50 of even-length list returns lower middle`() {
        // [1,2,3,4] — nearest rank: ceil(0.5*4)-1 = ceil(2)-1 = 1 => samples[1] = 2
        val result = StatisticsEngine.percentile(listOf(1.0, 2.0, 3.0, 4.0), 50.0)
        assertThat(result).isEqualTo(2.0)
    }

    @Test
    fun `p0 always returns minimum`() {
        val samples = listOf(10.0, 5.0, 8.0, 3.0, 20.0)
        assertThat(StatisticsEngine.percentile(samples, 0.0)).isEqualTo(3.0)
    }

    @Test
    fun `p100 always returns maximum`() {
        val samples = listOf(10.0, 5.0, 8.0, 3.0, 20.0)
        assertThat(StatisticsEngine.percentile(samples, 100.0)).isEqualTo(20.0)
    }

    @Test
    fun `p99 of 100-element list returns 99th element`() {
        val samples = (1..100).map { it.toDouble() }
        // Nearest rank: ceil(0.99*100)-1 = ceil(99)-1 = 98 => samples[98] = 99
        assertThat(StatisticsEngine.percentile(samples, 99.0)).isEqualTo(99.0)
    }

    @Test
    fun `p95 of 100-element list returns 95th element`() {
        val samples = (1..100).map { it.toDouble() }
        // ceil(0.95*100)-1 = 94 => samples[94] = 95
        assertThat(StatisticsEngine.percentile(samples, 95.0)).isEqualTo(95.0)
    }

    @Test
    fun `p90 of 10-element list returns 9th element`() {
        val samples = (1..10).map { it.toDouble() }
        // ceil(0.9*10)-1 = 8 => samples[8] = 9
        assertThat(StatisticsEngine.percentile(samples, 90.0)).isEqualTo(9.0)
    }

    @ParameterizedTest(name = "percentile({1}) of 1..100 = {2}")
    @MethodSource("percentileTestCases")
    fun `percentile of sequential 1 to 100 matches expected`(
        samples: List<Double>,
        percentile: Double,
        expected: Double,
    ) {
        assertThat(StatisticsEngine.percentile(samples, percentile)).isEqualTo(expected)
    }

    @Test
    fun `percentile throws on empty list`() {
        assertThrows<IllegalArgumentException> {
            StatisticsEngine.percentile(emptyList(), 50.0)
        }
    }

    @Test
    fun `percentile throws on invalid percentile value`() {
        assertThrows<IllegalArgumentException> {
            StatisticsEngine.percentile(listOf(1.0), 101.0)
        }
        assertThrows<IllegalArgumentException> {
            StatisticsEngine.percentile(listOf(1.0), -1.0)
        }
    }

    // -----------------------------------------------------------------------
    // mean
    // -----------------------------------------------------------------------

    @Test
    fun `mean of uniform list returns that value`() {
        assertThat(StatisticsEngine.mean(listOf(5.0, 5.0, 5.0))).isEqualTo(5.0)
    }

    @Test
    fun `mean of known values is correct`() {
        // (1+2+3+4+5)/5 = 3.0
        assertThat(StatisticsEngine.mean(listOf(1.0, 2.0, 3.0, 4.0, 5.0))).isEqualTo(3.0)
    }

    @Test
    fun `mean of empty list returns zero`() {
        assertThat(StatisticsEngine.mean(emptyList())).isEqualTo(0.0)
    }

    // -----------------------------------------------------------------------
    // standardDeviation
    // -----------------------------------------------------------------------

    @Test
    fun `stddev of uniform list is zero`() {
        assertThat(StatisticsEngine.standardDeviation(listOf(7.0, 7.0, 7.0))).isEqualTo(0.0)
    }

    @Test
    fun `stddev of known population matches manual calculation`() {
        // Population: [2, 4, 4, 4, 5, 5, 7, 9]
        // Mean = 5.0, Variance = (9+1+1+1+0+0+4+16)/8 = 32/8 = 4.0, Stddev = 2.0
        val samples = listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0)
        val result = StatisticsEngine.standardDeviation(samples)
        assertThat(result).isWithin(1e-9).of(2.0)
    }

    @Test
    fun `stddev of single element returns zero`() {
        assertThat(StatisticsEngine.standardDeviation(listOf(42.0))).isEqualTo(0.0)
    }

    // -----------------------------------------------------------------------
    // computeLatencyStats
    // -----------------------------------------------------------------------

    @Test
    fun `computeLatencyStats returns correct fields for known data`() {
        val samples = (1..100).map { it.toDouble() }
        val stats = StatisticsEngine.computeLatencyStats(samples)

        assertThat(stats.minMs).isEqualTo(1.0)
        assertThat(stats.maxMs).isEqualTo(100.0)
        assertThat(stats.meanMs).isEqualTo(50.5)
        assertThat(stats.p50Ms).isEqualTo(50.0)  // ceil(50) - 1 = 49 => sorted[49] = 50
        assertThat(stats.p95Ms).isEqualTo(95.0)
        assertThat(stats.p99Ms).isEqualTo(99.0)
        assertThat(stats.sampleCount).isEqualTo(100)
        assertThat(stats.samples.size).isEqualTo(100)
    }

    @Test
    fun `computeLatencyStats medianMs equals p50Ms`() {
        val samples = listOf(3.0, 1.0, 4.0, 1.0, 5.0, 9.0, 2.0, 6.0)
        val stats = StatisticsEngine.computeLatencyStats(samples)
        assertThat(stats.medianMs).isEqualTo(stats.p50Ms)
    }

    @Test
    fun `coefficientOfVariation is stddev over mean`() {
        // samples = [10, 10, 10] → stddev=0, cov=0
        val uniform = StatisticsEngine.computeLatencyStats(listOf(10.0, 10.0, 10.0))
        assertThat(uniform.coefficientOfVariation).isEqualTo(0.0)
    }

    @Test
    fun `p99ToP50Ratio is p99 divided by p50`() {
        val samples = (1..100).map { it.toDouble() }
        val stats = StatisticsEngine.computeLatencyStats(samples)
        val expected = stats.p99Ms / stats.p50Ms
        assertThat(stats.p99ToP50Ratio).isWithin(1e-9).of(expected)
    }

    @Test
    fun `computeLatencyStats preserves original sample ordering`() {
        val samples = listOf(5.0, 2.0, 8.0, 1.0)
        val stats = StatisticsEngine.computeLatencyStats(samples)
        assertThat(stats.samples).isEqualTo(samples)
    }

    // -----------------------------------------------------------------------
    // computeThroughput
    // -----------------------------------------------------------------------

    @Test
    fun `1000 iterations each taking 1ms yields 1000 ips`() {
        // 1000 samples × 1ms each = 1000ms total → 1000 IPS
        val samples = List(1000) { 1.0 }
        val result = StatisticsEngine.computeThroughput(samples)
        assertThat(result.inferencesPerSecond).isWithin(1e-6).of(1000.0)
    }

    @Test
    fun `100 iterations each taking 5ms yields 200 ips`() {
        // 100 samples × 5ms each = 500ms total → 200 IPS
        val samples = List(100) { 5.0 }
        val result = StatisticsEngine.computeThroughput(samples)
        assertThat(result.inferencesPerSecond).isWithin(1e-6).of(200.0)
    }

    @Test
    fun `throughput measuredIterations matches sample count`() {
        val samples = List(42) { 10.0 }
        assertThat(StatisticsEngine.computeThroughput(samples).measuredIterations).isEqualTo(42)
    }

    @Test
    fun `throughput totalInferenceDurationMs is sum of samples`() {
        val samples = List(10) { 5.0 }  // 10 × 5ms = 50ms
        assertThat(StatisticsEngine.computeThroughput(samples).totalInferenceDurationMs).isEqualTo(50L)
    }

    @Test
    fun `computeThroughput throws on empty sample list`() {
        assertThrows<IllegalArgumentException> {
            StatisticsEngine.computeThroughput(emptyList())
        }
    }

    @Test
    fun `wallClockDurationMs is stored as provided`() {
        val samples = List(10) { 5.0 }
        val result = StatisticsEngine.computeThroughput(samples, wallClockDurationMs = 99L)
        assertThat(result.wallClockDurationMs).isEqualTo(99L)
    }

    // -----------------------------------------------------------------------
    // Companion data providers
    // -----------------------------------------------------------------------

    companion object {
        @JvmStatic
        fun percentileTestCases(): Stream<Arguments> {
            val samples = (1..100).map { it.toDouble() }
            return Stream.of(
                // percentile, expected (nearest rank, 1-indexed)
                Arguments.of(samples, 1.0, 1.0),
                Arguments.of(samples, 25.0, 25.0),
                Arguments.of(samples, 50.0, 50.0),
                Arguments.of(samples, 75.0, 75.0),
                Arguments.of(samples, 90.0, 90.0),
                Arguments.of(samples, 95.0, 95.0),
                Arguments.of(samples, 99.0, 99.0),
                Arguments.of(samples, 100.0, 100.0),
            )
        }
    }
}

package com.mlperflab.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mlperflab.android.runner.AndroidBenchmarkRunner
import com.mlperflab.android.storage.ResultRepository
import com.mlperflab.core.engine.BenchmarkProgress
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.model.BenchmarkStatus
import com.mlperflab.core.model.WorkloadMode
import com.mlperflab.core.recommendation.Recommendation
import com.mlperflab.core.recommendation.RecommendationEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** State of the currently running benchmark. */
data class BenchmarkRunState(
    val isRunning: Boolean = false,
    val currentBackend: BackendType? = null,
    val progress: BenchmarkProgress? = null,
    val currentIteration: Int = 0,
    val totalIterations: Int = 0,
    val elapsedMs: Long = 0L,
    val rollingLatencyMs: Double? = null,
)

/** Overall UI state for the benchmark screen. */
data class BenchmarkUiState(
    val config: BenchmarkConfig? = null,
    val runState: BenchmarkRunState = BenchmarkRunState(),
    val latestResult: BenchmarkResult? = null,
    val allResults: List<BenchmarkResult> = emptyList(),
    val comparisonResults: List<BenchmarkResult> = emptyList(),
    val recommendation: Recommendation? = null,
    val lastProgress: BenchmarkProgress? = null,
    val error: String? = null,
)

/**
 * ViewModel for benchmark orchestration.
 *
 * All benchmark work executes in [viewModelScope] on IO/Default dispatchers;
 * the UI thread is never blocked. Cancellation is handled automatically when
 * the ViewModel is cleared.
 *
 * State is exposed as [StateFlow] so Compose can observe reactively without
 * holding ViewModel references inside Composables.
 */
class BenchmarkViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ResultRepository(application)
    private val runner = AndroidBenchmarkRunner(application, repository, onProgress = { progress ->
        handleProgress(progress)
    })
    private val recommendationEngine = RecommendationEngine()

    private val _uiState = MutableStateFlow(BenchmarkUiState())
    val uiState: StateFlow<BenchmarkUiState> = _uiState.asStateFlow()

    private var benchmarkJob: Job? = null
    private val runStartMs = MutableStateFlow(0L)

    init {
        loadSavedResults()
    }

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /** Update the benchmark configuration without starting a run. */
    fun updateConfig(config: BenchmarkConfig) {
        _uiState.value = _uiState.value.copy(config = config, error = null)
    }

    /** Start a benchmark run for the current config. */
    fun startBenchmark() {
        val config = _uiState.value.config ?: return
        if (_uiState.value.runState.isRunning) return

        benchmarkJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                runState = BenchmarkRunState(
                    isRunning = true,
                    currentBackend = config.backend,
                    totalIterations = config.measuredIterations,
                ),
                error = null,
            )
            runStartMs.value = System.currentTimeMillis()

            try {
                val result = runner.run(config, this)

                _uiState.value = _uiState.value.copy(
                    runState = BenchmarkRunState(isRunning = false),
                    latestResult = result,
                )

                loadSavedResults()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    runState = BenchmarkRunState(isRunning = false),
                    error = e.message ?: "Unknown error during benchmark.",
                )
            }
        }
    }

    /** Cancel a running benchmark. */
    fun cancelBenchmark() {
        benchmarkJob?.cancel()
        _uiState.value = _uiState.value.copy(
            runState = BenchmarkRunState(isRunning = false),
        )
    }

    /**
     * Run the same config against all specified backends for comparison.
     * Updates [BenchmarkUiState.comparisonResults] and triggers recommendation.
     */
    fun startComparison(
        baseConfig: BenchmarkConfig,
        backends: List<BackendType> = listOf(BackendType.CPU, BackendType.GPU, BackendType.NNAPI),
    ) {
        if (_uiState.value.runState.isRunning) return

        benchmarkJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                runState = BenchmarkRunState(isRunning = true),
                comparisonResults = emptyList(),
                recommendation = null,
                error = null,
            )

            val results = mutableListOf<BenchmarkResult>()
            for (backend in backends) {
                val config = baseConfig.copy(backend = backend)
                try {
                    val result = runner.run(config, this)
                    results.add(result)
                } catch (e: Exception) {
                    // Continue with other backends even if one fails
                }
                _uiState.value = _uiState.value.copy(comparisonResults = results.toList())
            }

            val recommendation = if (results.size >= 2) {
                recommendationEngine.recommend(results, baseConfig.workloadMode)
            } else null

            _uiState.value = _uiState.value.copy(
                runState = BenchmarkRunState(isRunning = false),
                comparisonResults = results,
                recommendation = recommendation,
            )

            loadSavedResults()
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    // -----------------------------------------------------------------------
    // Internal
    // -----------------------------------------------------------------------

    private fun handleProgress(progress: BenchmarkProgress) {
        val current = _uiState.value.runState
        val elapsed = System.currentTimeMillis() - runStartMs.value

        val updated = when (progress) {
            is BenchmarkProgress.Started -> current.copy(isRunning = true)
            is BenchmarkProgress.WarmupIteration -> current.copy(
                currentIteration = progress.iteration,
                elapsedMs = elapsed,
            )
            is BenchmarkProgress.MeasuredIteration -> current.copy(
                currentIteration = progress.iteration,
                totalIterations = progress.total,
                rollingLatencyMs = progress.latencyMs,
                elapsedMs = elapsed,
            )
            is BenchmarkProgress.Complete -> current.copy(isRunning = false)
            is BenchmarkProgress.Failed -> current.copy(
                isRunning = false,
            ).also {
                _uiState.value = _uiState.value.copy(error = progress.message)
            }
            else -> current
        }
        _uiState.value = _uiState.value.copy(runState = updated, lastProgress = progress)
    }

    private fun loadSavedResults() {
        viewModelScope.launch {
            val results = repository.loadAll()
            _uiState.value = _uiState.value.copy(allResults = results)
        }
    }
}

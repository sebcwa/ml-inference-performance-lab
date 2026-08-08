package com.mlperflab.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mlperflab.app.ui.component.SectionHeader
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import com.mlperflab.core.model.WorkloadMode
import java.util.UUID

/**
 * Benchmark setup screen.
 *
 * Allows the user to configure model, backend, warmup, iterations,
 * and other benchmark parameters before starting a run.
 */
@Composable
fun SetupScreen(
    onStartBenchmark: (BenchmarkConfig) -> Unit,
    onStartComparison: (BenchmarkConfig, List<BackendType>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var modelPath by remember { mutableStateOf("assets/mobilenet_v1_1.0_224.tflite") }
    var modelName by remember { mutableStateOf("MobileNetV1") }
    var selectedBackend by remember { mutableStateOf(BackendType.CPU) }
    var warmupIterations by remember { mutableStateOf("25") }
    var measuredIterations by remember { mutableStateOf("200") }
    var cpuThreadCount by remember { mutableStateOf("4") }
    var workloadMode by remember { mutableStateOf(WorkloadMode.FIXED_ITERATION) }
    var enableThermal by remember { mutableStateOf(true) }
    var enableMemory by remember { mutableStateOf(true) }
    var comparisonMode by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "ML Inference Performance Lab",
            style = MaterialTheme.typography.headlineMedium,
        )

        // --- Model ---
        SectionHeader("Model Configuration")
        Spacer(modifier = Modifier.height(4.dp))

        OutlinedTextField(
            value = modelName,
            onValueChange = { modelName = it },
            label = { Text("Model Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = modelPath,
            onValueChange = { modelPath = it },
            label = { Text("Model Path (assets/ or /sdcard/…)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        // --- Backend ---
        SectionHeader("Execution Backend")
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackendType.entries
                .filter { it != BackendType.FAKE }
                .forEach { backend ->
                    FilterChip(
                        selected = selectedBackend == backend,
                        onClick = { selectedBackend = backend },
                        label = { Text(backend.displayName) },
                        modifier = Modifier.weight(1f),
                    )
                }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Compare all backends", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = comparisonMode, onCheckedChange = { comparisonMode = it })
        }

        // --- Workload ---
        SectionHeader("Workload Parameters")
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(WorkloadMode.BURST, WorkloadMode.FIXED_ITERATION, WorkloadMode.SUSTAINED_DURATION)
                .forEach { mode ->
                    FilterChip(
                        selected = workloadMode == mode,
                        onClick = { workloadMode = mode },
                        label = { Text(mode.name.replace("_", "\n")) },
                        modifier = Modifier.weight(1f),
                    )
                }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = warmupIterations,
                onValueChange = { warmupIterations = it.filter { c -> c.isDigit() } },
                label = { Text("Warmup") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = measuredIterations,
                onValueChange = { measuredIterations = it.filter { c -> c.isDigit() } },
                label = { Text("Iterations") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
        }

        if (selectedBackend == BackendType.CPU || comparisonMode) {
            OutlinedTextField(
                value = cpuThreadCount,
                onValueChange = { cpuThreadCount = it.filter { c -> c.isDigit() } },
                label = { Text("CPU Threads") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }

        // --- Monitoring ---
        SectionHeader("Monitoring")
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Thermal monitoring", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enableThermal, onCheckedChange = { enableThermal = it })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Memory metrics", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enableMemory, onCheckedChange = { enableMemory = it })
        }

        Spacer(modifier = Modifier.height(8.dp))

        // --- Start ---
        val config = buildConfigOrNull(
            modelName, modelPath, selectedBackend, workloadMode,
            warmupIterations, measuredIterations, cpuThreadCount,
        )

        Button(
            onClick = {
                config ?: return@Button
                if (comparisonMode) {
                    onStartComparison(
                        config,
                        listOf(BackendType.CPU, BackendType.GPU, BackendType.NNAPI),
                    )
                } else {
                    onStartBenchmark(config)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = config != null,
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (comparisonMode) "Run Comparison" else "Start Benchmark")
        }
    }
}

private fun buildConfigOrNull(
    modelName: String,
    modelPath: String,
    backend: BackendType,
    workloadMode: WorkloadMode,
    warmupStr: String,
    iterStr: String,
    cpuThreadStr: String,
): BenchmarkConfig? {
    if (modelName.isBlank() || modelPath.isBlank()) return null
    val warmup = warmupStr.toIntOrNull() ?: return null
    val iterations = iterStr.toIntOrNull()?.takeIf { it >= 1 } ?: return null
    val threads = cpuThreadStr.toIntOrNull()?.takeIf { it >= 1 } ?: return null

    return BenchmarkConfig(
        benchmarkId = UUID.randomUUID().toString().take(8),
        modelPath = modelPath,
        modelName = modelName,
        backend = backend,
        workloadMode = workloadMode,
        warmupIterations = warmup,
        measuredIterations = iterations,
        cpuThreadCount = threads,
    )
}

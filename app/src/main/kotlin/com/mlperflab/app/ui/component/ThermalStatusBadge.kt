package com.mlperflab.app.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mlperflab.app.ui.theme.*
import com.mlperflab.core.model.ThermalStatus

/** Chip showing the current thermal status with semantic color coding. */
@Composable
fun ThermalStatusBadge(
    status: ThermalStatus,
    modifier: Modifier = Modifier,
) {
    val (bgColor, label) = when (status) {
        ThermalStatus.NONE -> Pair(ThermalNone, "Nominal")
        ThermalStatus.LIGHT -> Pair(ThermalLight, "Light")
        ThermalStatus.MODERATE -> Pair(ThermalModerate, "Moderate")
        ThermalStatus.SEVERE -> Pair(ThermalSevere, "Severe")
        ThermalStatus.CRITICAL -> Pair(ThermalCritical, "Critical")
        ThermalStatus.EMERGENCY -> Pair(ThermalCritical, "Emergency")
        ThermalStatus.SHUTDOWN -> Pair(ThermalCritical, "Shutdown")
        ThermalStatus.UNKNOWN -> Pair(ThermalUnknown, "Unknown")
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor.copy(alpha = 0.15f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Dot indicator
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = bgColor,
                modifier = Modifier.size(8.dp),
            ) {}
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = bgColor,
            )
        }
    }
}

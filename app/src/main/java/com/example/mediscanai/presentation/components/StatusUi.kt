package com.example.mediscanai.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mediscanai.domain.model.DashboardStats
import com.example.mediscanai.domain.model.MedicalParameter
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.presentation.theme.LocalStatusColors

val ParameterStatus.icon: ImageVector
    get() = when (this) {
        ParameterStatus.NORMAL -> Icons.Default.Check
        ParameterStatus.HIGH -> Icons.Default.ArrowUpward
        ParameterStatus.LOW -> Icons.Default.ArrowDownward
        ParameterStatus.UNKNOWN -> Icons.Default.QuestionMark
        ParameterStatus.ABNORMAL -> Icons.Default.PriorityHigh
    }

val ParameterStatus.color: Color
    @Composable get() = LocalStatusColors.current.let {
        when (this) {
            ParameterStatus.NORMAL -> it.normal
            ParameterStatus.HIGH -> it.high
            ParameterStatus.LOW -> it.low
            ParameterStatus.UNKNOWN -> it.unknown
            ParameterStatus.ABNORMAL -> it.high
        }
    }

/** Colour, icon and word together, so status never depends on seeing colour. */
@Composable
fun StatusChip(status: ParameterStatus, modifier: Modifier = Modifier) {
    Surface(modifier, shape = CircleShape, color = status.color.copy(alpha = 0.18f)) {
        Row(Modifier.padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Icon(status.icon, null, Modifier.size(16.dp))
            Text(status.label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun ParameterCard(parameter: MedicalParameter, about: String?, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(parameter.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            StatusChip(parameter.status)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                parameter.displayValue, Modifier.alignByBaseline(),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
            )
            Text(parameter.unit, Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "${if (parameter.isWorded) "Lab reference" else "Lab range"}: ${parameter.referenceText ?: "not on the report"}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (about != null) Text(about, style = MaterialTheme.typography.bodySmall)
    }
}

/** Share of all saved results per status. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusBreakdown(stats: DashboardStats) {
    val parts = listOf(
        ParameterStatus.NORMAL to stats.normalCount, ParameterStatus.HIGH to stats.highCount,
        ParameterStatus.LOW to stats.lowCount, ParameterStatus.ABNORMAL to stats.unexpectedCount, ParameterStatus.UNKNOWN to stats.unknownCount,
    ).filter { it.second > 0 }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(4.dp)).clearAndSetSemantics {
                contentDescription = parts.joinToString { "${it.second} ${it.first.label}" }
            },
            Arrangement.spacedBy(2.dp),
        ) {
            parts.forEach { (status, count) -> Spacer(Modifier.weight(count.toFloat()).height(14.dp).background(status.color)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            parts.forEach { (status, count) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Spacer(Modifier.size(10.dp).background(status.color, CircleShape))
                    Text("${status.label} $count", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

package com.akku.tracker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.LocalReducedMotion
import com.akku.tracker.ui.theme.expressiveSpringSpec
import com.akku.tracker.ui.theme.tabular

@Immutable
data class ChartBarPoint(
    val label: String,
    val primaryValue: Double,
    val secondaryValue: Double = 0.0
)

@Composable
fun UsageTrendChart(
    title: String,
    unitLabel: String,
    points: List<ChartBarPoint>,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reducedMotion = LocalReducedMotion.current
    val animProgress by animateFloatAsState(
        targetValue = if (points.isNotEmpty()) 1f else 0f,
        animationSpec = expressiveSpringSpec(),
        label = "chartProgress"
    )
    val effectiveProgress = if (reducedMotion) 1f else animProgress

    val maxVal = points.maxOfOrNull { it.primaryValue + it.secondaryValue }?.coerceAtLeast(1.0) ?: 1.0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${maxVal.toInt()} $unitLabel",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .semantics { contentDescription = title }
            ) {
                if (points.isEmpty()) return@Canvas
                val slotWidth = size.width / points.size.coerceAtLeast(1)
                val barWidth = (slotWidth * 0.56f).coerceIn(6f, 44f)
                val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                points.forEachIndexed { idx, point ->
                    val drawIndex = if (isRtl) points.lastIndex - idx else idx
                    val left = drawIndex * slotWidth + (slotWidth - barWidth) / 2f

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = corner
                    )

                    val primaryRatio = ((point.primaryValue / maxVal).toFloat() * effectiveProgress).coerceIn(0f, 1f)
                    val primaryHeight = size.height * primaryRatio
                    val secondaryRatio = ((point.secondaryValue / maxVal).toFloat() * effectiveProgress).coerceIn(0f, 1f - primaryRatio)
                    val secondaryHeight = size.height * secondaryRatio

                    if (secondaryHeight > 1f) {
                        drawRoundRect(
                            color = secondaryColor,
                            topLeft = Offset(left, size.height - primaryHeight - secondaryHeight),
                            size = Size(barWidth, primaryHeight + secondaryHeight),
                            cornerRadius = corner
                        )
                    }
                    if (primaryHeight > 1f) {
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(left, size.height - primaryHeight),
                            size = Size(barWidth, primaryHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }

            if (points.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = points.first().label,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (points.size > 2) {
                        Text(
                            text = points[points.size / 2].label,
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = points.last().label,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

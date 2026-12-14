package com.akku.tracker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    val secondaryBarColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reducedMotion = LocalReducedMotion.current
    val animProgress by animateFloatAsState(
        targetValue = if (points.isNotEmpty()) 1f else 0f,
        animationSpec = expressiveSpringSpec(),
        label = "chartProgress"
    )
    val effectiveProgress = if (reducedMotion) 1f else animProgress

    val maxVal = points.maxOfOrNull { it.primaryValue + it.secondaryValue }?.coerceAtLeast(1.0) ?: 1.0
    val midVal = maxVal / 2.0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(148.dp)
                        .semantics { contentDescription = title }
                ) {
                    val plotHeight = size.height - 8f
                    val gridLevels = listOf(0.08f, 0.54f, 1.0f)
                    gridLevels.forEachIndexed { idx, frac ->
                        val y = plotHeight * frac
                        drawLine(
                            color = if (idx == 2) axisColor else gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = if (idx == 2) 2f else 1.2f
                        )
                    }

                    if (points.isEmpty()) return@Canvas

                    val slotWidth = size.width / points.size.coerceAtLeast(1)
                    val gap = (slotWidth * 0.14f).coerceIn(3f, 8f)
                    val barWidth = (slotWidth - gap).coerceAtLeast(6f)
                    val cornerRadiusPx = 10f

                    points.forEachIndexed { idx, point ->
                        val drawIndex = if (isRtl) points.lastIndex - idx else idx
                        val left = drawIndex * slotWidth + gap / 2f

                        // Small tick mark on baseline
                        drawLine(
                            color = axisColor,
                            start = Offset(left + barWidth / 2f, plotHeight),
                            end = Offset(left + barWidth / 2f, plotHeight + 6f),
                            strokeWidth = 1.5f
                        )

                        val primaryRatio = ((point.primaryValue / maxVal).toFloat() * effectiveProgress).coerceIn(0f, 0.92f)
                        val secondaryRatio = ((point.secondaryValue / maxVal).toFloat() * effectiveProgress).coerceIn(0f, 0.92f - primaryRatio)
                        val totalHeight = plotHeight * (primaryRatio + secondaryRatio)
                        val primaryHeight = plotHeight * primaryRatio

                        if (totalHeight > 2f) {
                            val topY = plotHeight - totalHeight
                            val r = minOf(cornerRadiusPx, totalHeight / 2f, barWidth / 2f)
                            val barPath = Path().apply {
                                moveTo(left, plotHeight)
                                lineTo(left, topY + r)
                                quadraticTo(left, topY, left + r, topY)
                                lineTo(left + barWidth - r, topY)
                                quadraticTo(left + barWidth, topY, left + barWidth, topY + r)
                                lineTo(left + barWidth, plotHeight)
                                close()
                            }
                            drawPath(
                                path = barPath,
                                color = if (secondaryRatio > 0f) secondaryBarColor else barColor
                            )

                            if (secondaryRatio > 0f && primaryHeight > 2f) {
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(left, plotHeight - primaryHeight),
                                    size = Size(barWidth, primaryHeight),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .height(148.dp)
                        .width(64.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "${maxVal.toInt()} $unitLabel",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = "${midVal.toInt()} $unitLabel",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = "0 $unitLabel",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End
                    )
                }
            }

            if (points.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 72.dp),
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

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
    modifier: Modifier = Modifier,
    showTrendLine: Boolean = true,
    embedded: Boolean = false
) {
    val content: @Composable () -> Unit = {
        UsageTrendChartContent(
            title = title,
            unitLabel = unitLabel,
            points = points,
            showTrendLine = showTrendLine
        )
    }

    if (embedded) {
        Column(modifier = modifier.fillMaxWidth()) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun UsageTrendChartContent(
    title: String,
    unitLabel: String,
    points: List<ChartBarPoint>,
    showTrendLine: Boolean
) {
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
    val secondaryBarColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
    val lineColor = MaterialTheme.colorScheme.primary
    val areaTopColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val dotCenterColor = MaterialTheme.colorScheme.surfaceContainerLow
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title.isNotEmpty()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(152.dp)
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
                        strokeWidth = if (idx == 2) 1.8f else 1.1f
                    )
                }

                if (points.isEmpty()) return@Canvas

                val slotWidth = size.width / points.size.coerceAtLeast(1)
                val gap = (slotWidth * 0.22f).coerceIn(4f, 12f)
                val barWidth = (slotWidth - gap).coerceAtLeast(6f)
                val cornerRadiusPx = 10f
                val lineCenters = ArrayList<Offset>(points.size)

                points.forEachIndexed { idx, point ->
                    val drawIndex = if (isRtl) points.lastIndex - idx else idx
                    val left = drawIndex * slotWidth + gap / 2f
                    val centerX = left + barWidth / 2f

                    val primaryRatio = ((point.primaryValue / maxVal).toFloat() * effectiveProgress).coerceIn(0f, 0.90f)
                    val secondaryRatio = ((point.secondaryValue / maxVal).toFloat() * effectiveProgress).coerceIn(0f, 0.90f - primaryRatio)
                    val totalHeight = plotHeight * (primaryRatio + secondaryRatio)
                    val primaryHeight = plotHeight * primaryRatio
                    val topY = plotHeight - totalHeight

                    lineCenters.add(Offset(centerX, topY.coerceIn(6f, plotHeight)))

                    if (totalHeight > 2f) {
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
                                cornerRadius = CornerRadius(3f, 3f)
                            )
                        }
                    }
                }

                if (showTrendLine && lineCenters.size >= 2) {
                    val sortedPts = lineCenters.sortedBy { it.x }
                    val linePath = Path().apply {
                        moveTo(sortedPts.first().x, sortedPts.first().y)
                        for (i in 0 until sortedPts.lastIndex) {
                            val p0 = sortedPts[i]
                            val p1 = sortedPts[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(sortedPts.last().x, plotHeight)
                        lineTo(sortedPts.first().x, plotHeight)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(areaTopColor, Color.Transparent),
                            startY = 0f,
                            endY = plotHeight
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 4.2f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val lastPt = sortedPts.last()
                    drawCircle(color = lineColor, radius = 7.5f, center = lastPt)
                    drawCircle(color = dotCenterColor, radius = 3.5f, center = lastPt)
                }
            }

            Column(
                modifier = Modifier
                    .height(152.dp)
                    .width(62.dp),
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
                    .padding(end = 70.dp),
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

package com.akku.tracker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.akku.tracker.ui.screens.dashboard.HourlyCategoryBar
import com.akku.tracker.domain.engine.LiveCurrentWindowSeries
import com.akku.tracker.domain.model.LiveChartWindow
import com.akku.tracker.ui.theme.categoryColorFor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akku.tracker.ui.theme.BatteryChargeGreen
import com.akku.tracker.ui.theme.BatteryChargeGreenDark
import com.akku.tracker.ui.theme.BatteryDischargeCoral
import com.akku.tracker.ui.theme.BatteryDischargeCoralDark
import com.akku.tracker.ui.theme.LocalReducedMotion
import com.akku.tracker.ui.theme.expressiveSpringSpec
import com.akku.tracker.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun CircularRingGauge(
    progress: Float,
    centerText: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 84.dp,
    strokeWidth: Dp = 8.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    subText: String? = null
) {
    val reduced = LocalReducedMotion.current
    val anim by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = expressiveSpringSpec(),
        label = "ringProgress"
    )
    val effective = if (reduced) progress.coerceIn(0f, 1f) else anim
    val trackColor = accentColor.copy(alpha = 0.16f)

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val sw = strokeWidth.toPx()
            val inset = sw / 2f
            val arcSize = Size(size.width - sw, size.height - sw)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * effective,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerText,
                style = MaterialTheme.typography.titleLarge.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subText != null) {
                Text(
                    text = subText,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.tabular()
                )
            }
        }
    }
}

/**
 * Battery Guru style segmented vertical bars: colored recent history + fading grey forecast bars.
 */
@Composable
fun SegmentedForecastBars(
    batteryPercent: Int,
    isCharging: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val chargeColor = if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    val primaryColor = MaterialTheme.colorScheme.primary
    val forecastColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Canvas(modifier = modifier.height(78.dp)) {
        val barCount = 24
        val activeCount = 9
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val currentFrac = (batteryPercent.coerceIn(5, 100) / 100f)

        for (i in 0 until barCount) {
            val drawIdx = if (isRtl) barCount - 1 - i else i
            val x = drawIdx * (barWidth + gap)
            val isHistory = i < activeCount

            val frac = if (isHistory) {
                val delta = (activeCount - 1 - i) * 0.022f
                if (isCharging) (currentFrac - delta).coerceIn(0.12f, 1f)
                else (currentFrac + delta).coerceIn(0.12f, 1f)
            } else {
                val step = (i - activeCount + 1).toFloat() / (barCount - activeCount)
                if (isCharging) {
                    (currentFrac + (1f - currentFrac) * step).coerceIn(0.12f, 1f)
                } else {
                    (currentFrac * (1f - step * 0.88f)).coerceIn(0.06f, 1f)
                }
            }

            val barHeight = (size.height * frac).coerceAtLeast(6f)
            val topY = size.height - barHeight
            val color = when {
                !isHistory -> forecastColor
                isCharging -> chargeColor
                i >= activeCount - 3 -> primaryColor
                else -> chargeColor
            }

            drawRoundRect(
                color = color,
                topLeft = Offset(x, topY),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Subtle wavy sparkline used inside Bento metric tiles (Current, Temperature, Session).
 */
@Composable
fun WavySparkline(
    values: List<Float>,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier = modifier.height(22.dp)) {
        val pts = if (values.size >= 4) {
            values
        } else {
            List(18) { idx -> 0.5f + 0.32f * sin(idx * 0.85f) }
        }
        val minV = pts.minOrNull() ?: 0f
        val maxV = pts.maxOrNull() ?: 1f
        val span = (maxV - minV).coerceAtLeast(0.001f)
        val stepX = size.width / (pts.size - 1).coerceAtLeast(1)

        val path = Path()
        pts.forEachIndexed { idx, v ->
            val drawIdx = if (isRtl) pts.lastIndex - idx else idx
            val x = drawIdx * stepX
            val norm = ((v - minV) / span).coerceIn(0.1f, 0.9f)
            val y = size.height * (1f - norm)
            if (idx == 0) path.moveTo(x, y)
            else {
                val prevIdx = if (isRtl) pts.lastIndex - (idx - 1) else idx - 1
                val prevX = prevIdx * stepX
                val prevNorm = ((pts[idx - 1] - minV) / span).coerceIn(0.1f, 0.9f)
                val prevY = size.height * (1f - prevNorm)
                val midX = (prevX + x) / 2f
                path.cubicTo(midX, prevY, midX, y, x, y)
            }
        }

        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Immutable
data class LineSeriesPoint(
    val label: String,
    val value: Float
)

/**
 * Smooth line + gradient area chart with right-aligned min/mid/max Y-axis labels for Pop-ups.
 */
@Composable
fun LineAreaChart(
    points: List<LineSeriesPoint>,
    unitSuffix: String,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val dotCenter = MaterialTheme.colorScheme.surface
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val safePoints = if (points.size >= 2) points else listOf(
        LineSeriesPoint("—", 0f),
        LineSeriesPoint("—", 0f)
    )
    val minVal = safePoints.minOf { it.value }
    val maxVal = safePoints.maxOf { it.value }.coerceAtLeast(minVal + 1f)
    val midVal = (minVal + maxVal) / 2f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp)
            ) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                listOf(0.08f, 0.52f, 0.95f).forEach { frac ->
                    val y = size.height * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.2f,
                        pathEffect = dash
                    )
                }

                val span = (maxVal - minVal).coerceAtLeast(0.01f)
                val stepX = size.width / (safePoints.size - 1).coerceAtLeast(1)
                val coords = safePoints.mapIndexed { idx, pt ->
                    val drawIdx = if (isRtl) safePoints.lastIndex - idx else idx
                    val x = drawIdx * stepX
                    val norm = ((pt.value - minVal) / span).coerceIn(0f, 1f)
                    val y = size.height * (0.92f - norm * 0.82f)
                    Offset(x, y)
                }.sortedBy { it.x }

                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, size.height * 0.95f)
                    lineTo(coords.first().x, size.height * 0.95f)
                    close()
                }

                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                        startY = 0f,
                        endY = size.height
                    )
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                val last = coords.last()
                drawCircle(color = lineColor, radius = 5.dp.toPx(), center = last)
                drawCircle(color = dotCenter, radius = 2.2.dp.toPx(), center = last)
            }

            Column(
                modifier = Modifier
                    .height(148.dp)
                    .width(64.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${maxVal.toInt()} $unitSuffix",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
                Text(
                    text = "${midVal.toInt()} $unitSuffix",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
                Text(
                    text = "${minVal.toInt()} $unitSuffix",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 72.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = safePoints.first().label,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = safePoints[safePoints.size / 2].label,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = safePoints.last().label,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


/**
 * Battery Health scatter 'x' chart with trend line and dashed projection (matching screenshot 1).
 */
@Composable
fun HealthScatterTrendChart(
    healthPoints: List<LineSeriesPoint>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val pts = if (healthPoints.isNotEmpty()) healthPoints else listOf(
        LineSeriesPoint("Tag 1", 98f),
        LineSeriesPoint("Heute", 97f)
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(140.dp)
        ) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            listOf(0.10f, 0.52f, 0.94f).forEach { frac ->
                val y = size.height * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.2f,
                    pathEffect = dash
                )
            }

            val plotWidth = size.width * 0.78f
            val stepX = if (pts.size > 1) plotWidth / (pts.size - 1) else plotWidth / 2f
            val coords = pts.mapIndexed { idx, p ->
                val norm = ((p.value.coerceIn(75f, 100f) - 75f) / 25f)
                val y = size.height * (0.94f - norm * 0.84f)
                Offset(idx * stepX + 8f, y)
            }

            if (coords.size >= 2) {
                for (i in 0 until coords.lastIndex) {
                    drawLine(
                        color = lineColor,
                        start = coords[i],
                        end = coords[i + 1],
                        strokeWidth = 2.2.dp.toPx()
                    )
                }
            }
            // Dashed projection line to the right edge
            val last = coords.last()
            drawLine(
                color = lineColor.copy(alpha = 0.6f),
                start = last,
                end = Offset(size.width, (last.y + 4f).coerceAtMost(size.height * 0.94f)),
                strokeWidth = 2.dp.toPx(),
                pathEffect = dash
            )

            // Draw 'x' scatter markers
            val r = 4.dp.toPx()
            coords.forEach { c ->
                drawLine(lineColor, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), strokeWidth = 1.8.dp.toPx())
                drawLine(lineColor, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), strokeWidth = 1.8.dp.toPx())
            }
        }

        Column(
            modifier = Modifier
                .height(140.dp)
                .width(42.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Text("100%", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("88%", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("75%", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Immutable
data class DualBarDayPoint(
    val dayLabel: String,
    val chargedPercent: Float,
    val dischargedPercent: Float
)

/**
 * Paired green (Geladen) & coral (Entladen) bar chart matching screenshot 5 & 7.
 */
@Composable
fun DualChargeDischargeChart(
    days: List<DualBarDayPoint>,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val chargeColor = if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    val dischargeColor = if (isDark) BatteryDischargeCoralDark else BatteryDischargeCoral
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val safeDays = if (days.isNotEmpty()) days else listOf(
        DualBarDayPoint("Mo", 40f, 35f),
        DualBarDayPoint("Di", 65f, 55f),
        DualBarDayPoint("Mi", 50f, 48f)
    )
    val maxVal = safeDays.maxOf { maxOf(it.chargedPercent, it.dischargedPercent) }.coerceAtLeast(100f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            val y100 = size.height * (1f - (100f / maxVal).coerceIn(0.2f, 0.92f))
            drawLine(
                color = gridColor,
                start = Offset(0f, y100),
                end = Offset(size.width, y100),
                strokeWidth = 1.4f,
                pathEffect = dash
            )
            drawLine(
                color = gridColor,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.5f
            )

            val slotW = size.width / safeDays.size
            val barW = (slotW * 0.28f).coerceIn(6f, 16f)
            val pairGap = 3.dp.toPx()

            safeDays.forEachIndexed { idx, d ->
                val drawIdx = if (isRtl) safeDays.lastIndex - idx else idx
                val center = drawIdx * slotW + slotW / 2f
                val chgH = (size.height * (d.chargedPercent / maxVal)).coerceIn(3f, size.height * 0.94f)
                val disH = (size.height * (d.dischargedPercent / maxVal)).coerceIn(3f, size.height * 0.94f)

                drawRoundRect(
                    color = chargeColor,
                    topLeft = Offset(center - barW - pairGap / 2f, size.height - chgH),
                    size = Size(barW, chgH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
                drawRoundRect(
                    color = dischargeColor,
                    topLeft = Offset(center + pairGap / 2f, size.height - disH),
                    size = Size(barW, disH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            safeDays.forEach { d ->
                Text(
                    text = d.dayLabel,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}


@Composable
fun CategoryHourlyStackedChart(
    bars: List<HourlyCategoryBar>,
    selectedHourBucket: Long?,
    highlightedPackage: String?,
    onSelectHour: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return

    val reduced = LocalReducedMotion.current
    val maxMah = bars.maxOfOrNull { it.totalMah }?.coerceAtLeast(1.0) ?: 1.0
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (reduced) snap() else expressiveSpringSpec(),
        label = "category_chart_reveal"
    )
    val effectiveScale = if (reduced) 1f else animProgress

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEach { bar ->
                val isSelectedHour = selectedHourBucket == bar.timestampHour
                val appMahInHour = highlightedPackage?.let { bar.mahByPackage[it] ?: 0.0 } ?: 0.0
                val isAppPresent = highlightedPackage == null || appMahInHour > 0.05
                val barAlpha = when {
                    selectedHourBucket != null && !isSelectedHour -> 0.25f
                    !isAppPresent -> 0.20f
                    else -> 1f
                }
                val totalFrac = ((bar.totalMah / maxMah).toFloat() * effectiveScale).coerceIn(0.06f, 1f)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (isSelectedHour) {
                                Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                            } else Modifier
                        )
                        .clickable { onSelectHour(bar.timestampHour) }
                        .padding(horizontal = 1.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .fillMaxHeight(totalFrac)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp)),
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            bar.segments.forEach { seg ->
                                val segWeight = (seg.mah / bar.totalMah.coerceAtLeast(0.01)).toFloat().coerceAtLeast(0.04f)
                                val segHighlighted = highlightedPackage == null || highlightedPackage in seg.packages
                                val segAlpha = if (segHighlighted) barAlpha else (barAlpha * 0.28f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(segWeight)
                                        .background(categoryColorFor(seg.category).copy(alpha = segAlpha))
                                )
                            }
                        }
                    }

                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = if (isSelectedHour) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun WeeklyDrainHeatmap(
    matrix: List<List<Float>>,
    dayLabels: List<String>,
    modifier: Modifier = Modifier
) {
    if (matrix.isEmpty()) return
    val baseColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        matrix.forEachIndexed { rowIdx, hours ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = dayLabels.getOrElse(rowIdx) { "" },
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(44.dp),
                    maxLines = 1
                )
                hours.forEach { intensity ->
                    val cellColor = if (intensity <= 0.02f) {
                        emptyColor
                    } else {
                        baseColor.copy(alpha = 0.18f + intensity.coerceIn(0f, 1f) * 0.82f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(cellColor)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("0h", "6h", "12h", "18h", "24h").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun LivePulseDot(
    color: Color,
    modifier: Modifier = Modifier
) {
    val reduced = LocalReducedMotion.current
    val alpha = if (reduced) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "live_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "live_pulse_alpha"
        )
        anim
    }
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = alpha))
    )
}


/**
 * High-resolution time-proportional current flow chart supporting 1Min / 10Min / 1Std / 6Std windows.
 * - Preserves short current spikes without smoothing them away.
 * - Handles Doze/idle gaps ([com.akku.tracker.domain.model.GapAwarePoint.isGapStart]) by drawing a subtle
 *   dashed horizontal pause indicator instead of falsely dropping to 0 mA.
 */
@Composable
fun GapAwareLiveCurrentChart(
    series: LiveCurrentWindowSeries,
    accentColor: Color,
    unitSuffix: String = "mA",
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val dotCenter = MaterialTheme.colorScheme.surface
    val badgeBg = MaterialTheme.colorScheme.inverseSurface
    val badgeFg = MaterialTheme.colorScheme.inverseOnSurface
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val points = series.points
    val spanMillis = (series.windowEndMillis - series.windowStartMillis).coerceAtLeast(1_000L)
    val maxVal = (points.maxOfOrNull { it.value } ?: 500f).coerceAtLeast(200f)
    val yTop = ((maxVal * 1.10f) / 10f).toInt() * 10f

    val yLabels = listOf(
        "${yTop.toInt()} $unitSuffix",
        "${(yTop * 0.75f).toInt()} $unitSuffix",
        "${(yTop * 0.50f).toInt()} $unitSuffix",
        "${(yTop * 0.25f).toInt()} $unitSuffix",
        "0 $unitSuffix"
    )

    val xLabels = when (series.window) {
        LiveChartWindow.MIN_1 -> listOf("60s", "45s", "30s", "15s", "0s")
        LiveChartWindow.MIN_10 -> listOf("10m", "8m", "6m", "4m", "2m", "0m")
        LiveChartWindow.HOUR_1 -> listOf("60m", "45m", "30m", "15m", "0m")
        LiveChartWindow.HOUR_6 -> listOf("6h", "4.5h", "3h", "1.5h", "0h")
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                yLabels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val gapDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                    // Horizontal grid lines (0%, 25%, 50%, 75%, 100%)
                    for (i in 0..4) {
                        val y = size.height * (0.04f + (i / 4f) * 0.92f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = gridDash
                        )
                    }

                    // Vertical grid lines matching x-axis ticks
                    val vCount = (xLabels.size - 1).coerceAtLeast(1)
                    for (i in 1 until vCount) {
                        val x = size.width * (i.toFloat() / vCount)
                        drawLine(
                            color = gridColor.copy(alpha = 0.35f),
                            start = Offset(x, size.height * 0.04f),
                            end = Offset(x, size.height * 0.96f),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = gridDash
                        )
                    }

                    if (points.isEmpty()) return@Canvas

                    fun toOffset(ts: Long, v: Float): Offset {
                        val fracX = ((ts - series.windowStartMillis).toFloat() / spanMillis).coerceIn(0f, 1f)
                        val x = if (isRtl) size.width * (1f - fracX) else size.width * fracX
                        val normY = (v / yTop.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val y = size.height * (0.96f - normY * 0.92f)
                        return Offset(x, y)
                    }

                    val baselineY = size.height * 0.96f
                    val segments = mutableListOf<MutableList<Offset>>()
                    val gapConnections = mutableListOf<Pair<Offset, Offset>>()

                    var currentSegment = mutableListOf<Offset>()
                    var prevOffset: Offset? = null

                    for (pt in points) {
                        val coord = toOffset(pt.timestampMillis, pt.value)
                        if (pt.isGapStart && prevOffset != null) {
                            if (currentSegment.isNotEmpty()) {
                                segments += currentSegment
                                currentSegment = mutableListOf()
                            }
                            gapConnections += (prevOffset to coord)
                        }
                        currentSegment += coord
                        prevOffset = coord
                    }
                    if (currentSegment.isNotEmpty()) {
                        segments += currentSegment
                    }

                    // Draw gap/Doze pause spans as honest dashed hold lines (never dropping to 0 mA)
                    for ((from, to) in gapConnections) {
                        val holdCorner = Offset(to.x, from.y)
                        drawLine(
                            color = accentColor.copy(alpha = 0.45f),
                            start = from,
                            end = holdCorner,
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = gapDash
                        )
                        drawLine(
                            color = accentColor.copy(alpha = 0.35f),
                            start = holdCorner,
                            end = to,
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = gapDash
                        )
                    }

                    // Draw continuous active segments with crisp spikes and soft area fill
                    for (seg in segments) {
                        if (seg.size == 1) {
                            drawCircle(color = accentColor, radius = 3.dp.toPx(), center = seg.first())
                            continue
                        }
                        val linePath = Path().apply {
                            moveTo(seg.first().x, seg.first().y)
                            for (i in 1 until seg.size) {
                                lineTo(seg[i].x, seg[i].y)
                            }
                        }
                        val areaPath = Path().apply {
                            addPath(linePath)
                            lineTo(seg.last().x, baselineY)
                            lineTo(seg.first().x, baselineY)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.02f)),
                                startY = 0f,
                                endY = baselineY
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = accentColor,
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Highlight latest sample point
                    val latestCoord = segments.lastOrNull()?.lastOrNull()
                    if (latestCoord != null) {
                        drawCircle(color = accentColor, radius = 5.5.dp.toPx(), center = latestCoord)
                        drawCircle(color = dotCenter, radius = 2.6.dp.toPx(), center = latestCoord)
                    }
                }

                // Live latest value callout pill (bottom-end)
                points.lastOrNull()?.let { latest ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 4.dp, bottom = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(badgeBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${latest.value.toInt()} $unitSuffix",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = badgeFg
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            xLabels.forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

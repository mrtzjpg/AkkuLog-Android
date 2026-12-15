package com.akku.tracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akku.tracker.R
import com.akku.tracker.domain.model.ActivityTimelineSpan
import com.akku.tracker.domain.model.DeviceStateTimeline
import com.akku.tracker.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material You Expressive stacked card corner shape (20dp outer corners, 4dp inner seams)
 * matching the grouped card lists in Overlays, Device Events, and Idle Log.
 */
fun stackedGroupItemShape(index: Int, count: Int): Shape {
    if (count <= 1) return RoundedCornerShape(20.dp)
    return when (index) {
        0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        count - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
        else -> RoundedCornerShape(4.dp)
    }
}

/**
 * Material 3 Expressive Switch with Check / Close icons inside the thumb.
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize)
            )
        }
    )
}

/**
 * Decorative Material You wavy horizontal divider used inside the Hero and Current Session cards.
 */
@Composable
fun WavyDivider(
    color: Color = MaterialTheme.colorScheme.outlineVariant,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val midY = size.height / 2f
        val amp = size.height * 0.34f
        val wavelength = 18.dp.toPx()
        val path = Path()
        var x = 0f
        var first = true
        while (x <= size.width) {
            val y = midY + sin((x / wavelength) * 2.0 * PI).toFloat() * amp
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += 3f
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Material 3 Expressive wavy/squiggly progress bar (matching Top Apps rows in Weekly Summary).
 */
@Composable
fun WavyProgressBar(
    progress: Float,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0.02f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
    ) {
        val midY = size.height / 2f
        val activeW = size.width * clamped
        val strokeW = 2.6.dp.toPx()

        // Straight subtle track on the remaining side
        if (activeW < size.width) {
            drawLine(
                color = trackColor,
                start = Offset(activeW + 4.dp.toPx(), midY),
                end = Offset(size.width, midY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        // Squiggly active progress wave
        val wavelength = 22.dp.toPx()
        val amp = size.height * 0.30f
        val path = Path()
        var x = 0f
        var first = true
        while (x <= activeW) {
            val y = midY + sin((x / wavelength) * 2.0 * PI).toFloat() * amp
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += 2.5f
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
    }
}

/**
 * Organic scalloped Material 3 Expressive badge (used on the Battery Health Bento card).
 */
@Composable
fun ScallopedStatusBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    badgeSize: Dp = 66.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(badgeSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseR = minOf(size.width, size.height) * 0.43f
            val lobes = 10
            val amp = baseR * 0.085f
            val path = Path()
            val steps = 120
            for (i in 0..steps) {
                val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
                val r = baseR + cos(lobes * theta) * amp
                val x = cx + r * cos(theta)
                val y = cy + r * sin(theta)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = containerColor)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.tabular(),
            fontWeight = FontWeight.Bold,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}

/**
 * Stacked activity/state timeline tracks directly underneath the Battery Info discharge curve:
 * Screen On, Screen Off, Deep Sleep, Wake-ups (Awake while Off), and Charging.
 */
@Composable
fun StateTimelineTracks(
    timeline: DeviceStateTimeline,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SingleTimelineTrackRow(
            icon = Icons.Rounded.WbSunny,
            label = stringResource(R.string.bento_screen_on),
            spans = timeline.screenOnSpans,
            activeColor = primary,
            trackColor = trackBg
        )
        SingleTimelineTrackRow(
            icon = Icons.Rounded.DarkMode,
            label = stringResource(R.string.bento_screen_off),
            spans = timeline.screenOffSpans,
            activeColor = secondary,
            trackColor = trackBg
        )
        SingleTimelineTrackRow(
            icon = Icons.Rounded.Bedtime,
            label = stringResource(R.string.session_deep_sleep),
            spans = timeline.deepSleepSpans,
            activeColor = tertiary,
            trackColor = trackBg
        )
        SingleTimelineTrackRow(
            icon = Icons.Rounded.NotificationsActive,
            label = stringResource(R.string.session_awake_off),
            spans = timeline.awakeOffSpans,
            activeColor = MaterialTheme.colorScheme.error.copy(alpha = 0.75f),
            trackColor = trackBg
        )
        SingleTimelineTrackRow(
            icon = Icons.Rounded.Bolt,
            label = stringResource(R.string.bento_state_charging),
            spans = timeline.chargingSpans,
            activeColor = Color(0xFF38A169),
            trackColor = trackBg
        )
    }
}

@Composable
private fun SingleTimelineTrackRow(
    icon: ImageVector,
    label: String,
    spans: List<ActivityTimelineSpan>,
    activeColor: Color,
    trackColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = activeColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(trackColor)
        ) {
            val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            spans.forEach { span ->
                val x = (span.startFraction.coerceIn(0f, 1f) * size.width)
                val w = ((span.endFraction - span.startFraction).coerceAtLeast(0.012f) * size.width)
                    .coerceAtMost(size.width - x)
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(x, 0f),
                    size = Size(w, size.height),
                    cornerRadius = radius
                )
            }
        }
    }
}

/**
 * Thick rounded vertical pill bars for daily battery discharge (Mo..So) in Weekly Summary.
 */
@Composable
fun DailyDischargePillChart(
    days: List<DualBarDayPoint>,
    modifier: Modifier = Modifier
) {
    if (days.isEmpty()) return
    val maxVal = days.maxOfOrNull { it.dischargedPercent }?.coerceAtLeast(10f) ?: 100f
    val activeColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEach { day ->
            val frac = (day.dischargedPercent / maxVal).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val barHeightFrac = if (day.dischargedPercent <= 0.5f) 0.06f else frac.coerceIn(0.10f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .fillMaxHeight(barHeightFrac)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (day.dischargedPercent <= 0.5f) emptyColor else activeColor)
                    )
                }
                Text(
                    text = day.dayLabel,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                    maxLines = 1
                )
            }
        }
    }
}

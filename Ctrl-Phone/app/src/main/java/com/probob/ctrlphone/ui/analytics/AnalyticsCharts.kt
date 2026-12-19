package com.probob.ctrlphone.ui.analytics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.probob.ctrlphone.domain.analytics.ChartBarPoint
import com.probob.ctrlphone.domain.analytics.ExerciseDistributionSlice
import com.probob.ctrlphone.domain.analytics.MonthlyHeatmapCell
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlin.math.roundToInt

private val ChartTeal = Color(0xFF47E6B1)
private val ChartAmber = Color(0xFFFFD166)

fun exerciseChartColor(type: ExerciseType): Color = when (type) {
    ExerciseType.SQUAT -> ReplockColors.PrimaryAccent
    ExerciseType.PUSH_UP -> ReplockColors.SecondaryAccent
    ExerciseType.PLANK -> ChartTeal
    ExerciseType.JUMPING_JACK -> ChartAmber
}

@Composable
fun BarSeriesChart(
    points: List<ChartBarPoint>,
    barColor: Color,
    unitSuffix: String,
    modifier: Modifier = Modifier,
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(points) { revealed = true }
    val animFactor by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 650),
        label = "BarChartReveal",
    )

    val maxValue = (points.maxOfOrNull { it.value } ?: 0L).coerceAtLeast(1L)

    if (points.all { it.value == 0L }) {
        ChartEmptyPlaceholder("No activity recorded in this window yet.")
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Peak: $maxValue $unitSuffix",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary,
            )
            Text(
                text = "Total: ${points.sumOf { it.value }} $unitSuffix",
                style = ReplockTextStyles.MonoBadge,
                color = barColor,
            )
        }
        Spacer(Modifier.height(10.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val gap = size.width * 0.04f
            val barWidth = (size.width - gap * (count - 1)) / count.toFloat()
            val topPad = 8.dp.toPx()
            val usableHeight = (size.height - topPad).coerceAtLeast(1f)

            // Subtle baseline & mid gridlines
            drawLine(
                color = ReplockColors.Border,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = ReplockColors.Border.copy(alpha = 0.45f),
                start = Offset(0f, topPad + usableHeight * 0.5f),
                end = Offset(size.width, topPad + usableHeight * 0.5f),
                strokeWidth = 1.dp.toPx(),
            )

            points.forEachIndexed { index, point ->
                val x = index * (barWidth + gap)
                val ratio = (point.value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f) * animFactor
                val barHeight = if (point.value > 0L) (usableHeight * ratio).coerceAtLeast(6.dp.toPx()) else 2.dp.toPx()
                val y = size.height - barHeight
                val alpha = if (point.value > 0L) 0.92f else 0.25f

                drawRoundRect(
                    color = if (point.value > 0L) barColor.copy(alpha = alpha) else ReplockColors.CardElevated,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            points.forEach { point ->
                Text(
                    text = point.label,
                    style = ReplockTextStyles.MonoBadge,
                    color = if (point.value > 0L) ReplockColors.TextPrimary else ReplockColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun PointsTrendLineChart(
    points: List<ChartBarPoint>,
    modifier: Modifier = Modifier,
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(points) { revealed = true }
    val animFactor by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 750),
        label = "LineChartReveal",
    )

    if (points.all { it.value == 0L }) {
        ChartEmptyPlaceholder("Complete a workout to start tracking your points trend.")
        return
    }

    val maxVal = (points.maxOfOrNull { it.value } ?: 0L).coerceAtLeast(1L)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "14-DAY PEAK: $maxVal PTS",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary,
            )
            Text(
                text = "AVG: ${points.sumOf { it.value } / points.size.coerceAtLeast(1)} PTS",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.PrimaryAccent,
            )
        }
        Spacer(Modifier.height(10.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(138.dp)
        ) {
            val count = points.size.coerceAtLeast(2)
            val stepX = size.width / (count - 1).toFloat()
            val topPad = 12.dp.toPx()
            val usableH = (size.height - topPad - 4.dp.toPx()).coerceAtLeast(1f)

            drawLine(
                color = ReplockColors.Border,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.dp.toPx(),
            )

            val coords = points.mapIndexed { index, pt ->
                val x = index * stepX
                val ratio = (pt.value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * animFactor
                val y = size.height - (usableH * ratio)
                Offset(x, y)
            }

            val linePath = Path().apply {
                coords.forEachIndexed { idx, offset ->
                    if (idx == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, size.height)
                lineTo(coords.first().x, size.height)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.28f),
                        Color.Transparent,
                    )
                ),
            )
            drawPath(
                path = linePath,
                color = ReplockColors.PrimaryAccent,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            coords.forEachIndexed { idx, offset ->
                if (points[idx].value > 0L) {
                    drawCircle(
                        color = ReplockColors.Background,
                        radius = 4.5.dp.toPx(),
                        center = offset,
                    )
                    drawCircle(
                        color = if (points[idx].value == maxVal) ReplockColors.PrimaryAccent else ReplockColors.SecondaryAccent,
                        radius = 3.dp.toPx(),
                        center = offset,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = points.firstOrNull()?.label.orEmpty(), style = ReplockTextStyles.MonoBadge, color = ReplockColors.TextSecondary)
            Text(text = points.getOrNull(points.size / 2)?.label.orEmpty(), style = ReplockTextStyles.MonoBadge, color = ReplockColors.TextSecondary)
            Text(text = "TODAY", style = ReplockTextStyles.MonoBadge, color = ReplockColors.PrimaryAccent)
        }
    }
}

@Composable
fun ExerciseDistributionDonut(
    slices: List<ExerciseDistributionSlice>,
    totalWorkouts: Int,
    modifier: Modifier = Modifier,
) {
    val activeSlices = slices.filter { it.sessionCount > 0 }
    if (totalWorkouts <= 0 || activeSlices.isEmpty()) {
        ChartEmptyPlaceholder("Your exercise mix will appear after your first verified session.")
        return
    }

    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(slices) { revealed = true }
    val animFactor by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 700),
        label = "DonutReveal",
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(114.dp)) {
                val strokeW = 14.dp.toPx()
                drawArc(
                    color = ReplockColors.CardElevated,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeW),
                )
                var startAngle = -90f
                activeSlices.forEach { slice ->
                    val sweep = (slice.shareRatio * 360f * animFactor).coerceAtLeast(2f)
                    drawArc(
                        color = exerciseChartColor(slice.exerciseType),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                    )
                    startAngle += slice.shareRatio * 360f * animFactor
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = totalWorkouts.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = ReplockColors.TextPrimary,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "SETS",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            slices.forEach { slice ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(exerciseChartColor(slice.exerciseType))
                        )
                        Text(
                            text = slice.exerciseType.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (slice.sessionCount > 0) ReplockColors.TextPrimary else ReplockColors.TextSecondary,
                        )
                    }
                    Text(
                        text = "${(slice.shareRatio * 100f).roundToInt()}% · ${slice.sessionCount}",
                        style = ReplockTextStyles.MonoBadge,
                        color = if (slice.sessionCount > 0) ReplockColors.PrimaryAccent else ReplockColors.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun MonthlyConsistencyHeatmap(
    cells: List<MonthlyHeatmapCell>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            cells.chunked(6).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { cell ->
                        val bg = when (cell.intensityLevel) {
                            3 -> ReplockColors.PrimaryAccent
                            2 -> ReplockColors.SecondaryAccent.copy(alpha = 0.72f)
                            1 -> ReplockColors.SecondaryAccent.copy(alpha = 0.30f)
                            else -> ReplockColors.CardElevated
                        }
                        val textColor = when (cell.intensityLevel) {
                            3, 2 -> ReplockColors.Background
                            1 -> ReplockColors.TextPrimary
                            else -> ReplockColors.TextSecondary
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.15f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .border(
                                    1.dp,
                                    if (cell.intensityLevel > 0) bg.copy(alpha = 0.9f) else ReplockColors.Border,
                                    RoundedCornerShape(8.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cell.dayOfMonthLabel,
                                style = ReplockTextStyles.MonoBadge,
                                color = textColor,
                                fontWeight = if (cell.intensityLevel > 0) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("LESS", style = ReplockTextStyles.MonoBadge, color = ReplockColors.TextSecondary)
            Spacer(Modifier.size(6.dp))
            listOf(
                ReplockColors.CardElevated,
                ReplockColors.SecondaryAccent.copy(alpha = 0.30f),
                ReplockColors.SecondaryAccent.copy(alpha = 0.72f),
                ReplockColors.PrimaryAccent,
            ).forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(swatch)
                        .border(1.dp, ReplockColors.Border, RoundedCornerShape(3.dp))
                )
                Spacer(Modifier.size(4.dp))
            }
            Text("MORE", style = ReplockTextStyles.MonoBadge, color = ReplockColors.PrimaryAccent)
        }
    }
}

@Composable
private fun ChartEmptyPlaceholder(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
            .padding(vertical = 26.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BudgetStatus
import com.example.domain.CategoryBudgetItem
import com.example.domain.DailyPacePoint
import com.example.domain.FinanceCalculators
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import kotlin.math.roundToInt

fun budgetStatusColor(status: BudgetStatus): Color = when (status) {
    BudgetStatus.SAFE -> GainGreen
    BudgetStatus.WARNING -> WarningAmber
    BudgetStatus.OVER -> LossRed
}

/**
 * Animated 240-degree radial gauge visualizing overall monthly spending progress against limit.
 */
@Composable
fun OverallBudgetRadialGauge(
    spent: Double,
    limit: Double,
    status: BudgetStatus,
    privacyMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val rawRatio = if (limit > 0.0) (spent / limit).toFloat().coerceIn(0f, 1f) else 0f
    val animatedSweep by animateFloatAsState(
        targetValue = rawRatio * 240f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "overall_budget_arc"
    )
    val pctText = if (limit > 0.0) "${((spent / limit) * 100.0).roundToInt()}%" else "0%"
    val accent = budgetStatusColor(status)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier.size(164.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            val strokePx = 15.dp.toPx()
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)

            // Background track (240° sweep starting at 150°)
            drawArc(
                color = trackColor,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Subtle halo glow behind active arc
            if (animatedSweep > 0.5f) {
                drawArc(
                    color = accent.copy(alpha = 0.18f),
                    startAngle = 150f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 6.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = 150f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = pctText,
                style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = "used",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = FinanceCalculators.compactInr(spent, privacyMasked),
                style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * Interactive Grouped Bar Chart comparing Budget Limit vs. Actual Spending across categories.
 * Tap any category column to inspect exact figures in the floating tooltip card.
 */
@Composable
fun BudgetComparisonBarChart(
    items: List<CategoryBudgetItem>,
    privacyMasked: Boolean,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    var selectedIndex by remember(items) { mutableIntStateOf(0) }
    val clampedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val selectedItem = items[clampedIndex]

    val maxVal = remember(items) {
        (items.maxOf { maxOf(it.limit, it.spent) } * 1.15).coerceAtLeast(1.0)
    }

    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "budget_bars_anim"
    )

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val limitBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val limitBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    val slotWidth = 74.dp

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendDot(color = limitBorderColor, label = "Limit")
                ChartLegendDot(color = GainGreen, label = "Safe")
                ChartLegendDot(color = WarningAmber, label = "75%+")
                ChartLegendDot(color = LossRed, label = "Over")
            }
            Text(
                text = "Tap bar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Interactive Tooltip Banner for the selected category
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, budgetStatusColor(selectedItem.status).copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedItem.category,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val deltaLabel = if (selectedItem.remaining >= 0.0) {
                        "${FinanceCalculators.compactInr(selectedItem.remaining, privacyMasked)} left"
                    } else {
                        "Over by ${FinanceCalculators.compactInr(-selectedItem.remaining, privacyMasked)}"
                    }
                    Text(
                        text = "${FinanceCalculators.compactInr(selectedItem.spent, privacyMasked)} / ${FinanceCalculators.compactInr(selectedItem.limit, privacyMasked)} · $deltaLabel",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "${selectedItem.percentUsed.roundToInt()}%",
                    color = budgetStatusColor(selectedItem.status)
                )
            }
        }

        // Chart Area with fixed Y-axis + horizontally scrollable bars
        Row(
            modifier = Modifier.fillMaxWidth().height(186.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Y-axis ticks (100%, 50%, 0%)
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .height(148.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = FinanceCalculators.compactInr(maxVal, privacyMasked),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = FinanceCalculators.compactInr(maxVal * 0.5, privacyMasked),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Scrollable Bars + X-axis Labels
            val scrollState = rememberScrollState()
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val contentWidth = maxOf(maxWidth, slotWidth * items.size)
                Column(
                    modifier = Modifier
                        .horizontalScroll(scrollState)
                        .width(contentWidth)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .pointerInput(items) {
                                detectTapGestures { offset ->
                                    val groupW = size.width.toFloat() / items.size.coerceAtLeast(1)
                                    val idx = (offset.x / groupW).toInt().coerceIn(0, items.lastIndex)
                                    selectedIndex = idx
                                }
                            }
                    ) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        val chartH = size.height - 6.dp.toPx()

                        // Dashed horizontal gridlines (top, middle, bottom)
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = chartH * frac + 2.dp.toPx()
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = if (frac < 1f) dash else null
                            )
                        }

                        val groupW = size.width / items.size
                        val barW = (groupW * 0.28f).coerceIn(12.dp.toPx(), 22.dp.toPx())
                        val gap = 4.dp.toPx()
                        val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                        items.forEachIndexed { idx, item ->
                            val centerX = groupW * idx + groupW / 2f

                            if (idx == clampedIndex) {
                                drawRoundRect(
                                    color = highlightBg,
                                    topLeft = Offset(groupW * idx + 4.dp.toPx(), 0f),
                                    size = Size(groupW - 8.dp.toPx(), chartH + 4.dp.toPx()),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                )
                            }

                            val limitH = ((item.limit / maxVal) * chartH * animProgress).toFloat().coerceAtLeast(3.dp.toPx())
                            val spentH = ((item.spent / maxVal) * chartH * animProgress).toFloat().coerceAtLeast(
                                if (item.spent > 0.0) 3.dp.toPx() else 0f
                            )
                            val spentColor = budgetStatusColor(item.status)

                            // Limit bar (left)
                            val limitTop = chartH - limitH + 2.dp.toPx()
                            drawRoundRect(
                                color = limitBarColor,
                                topLeft = Offset(centerX - barW - gap / 2f, limitTop),
                                size = Size(barW, limitH),
                                cornerRadius = corner
                            )
                            drawRoundRect(
                                color = limitBorderColor,
                                topLeft = Offset(centerX - barW - gap / 2f, limitTop),
                                size = Size(barW, limitH),
                                cornerRadius = corner,
                                style = Stroke(width = 1.dp.toPx())
                            )

                            // Actual Spent bar (right)
                            if (spentH > 0f) {
                                val spentTop = chartH - spentH + 2.dp.toPx()
                                drawRoundRect(
                                    color = spentColor,
                                    topLeft = Offset(centerX + gap / 2f, spentTop),
                                    size = Size(barW, spentH),
                                    cornerRadius = corner
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // X-axis Category Labels
                    Row(modifier = Modifier.fillMaxWidth()) {
                        items.forEachIndexed { idx, item ->
                            val isSelected = idx == clampedIndex
                            Text(
                                text = item.category.split(" ", "&").firstOrNull()?.take(9) ?: item.category.take(9),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Daily Cumulative Spending Area Chart overlaid against the Ideal Budget Pace line
 * and horizontal Overall Budget Cap reference line.
 */
@Composable
fun MonthlySpendingPaceChart(
    points: List<DailyPacePoint>,
    overallLimit: Double,
    privacyMasked: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    val lastActiveIdx = points.indexOfLast { it.cumulativeSpent != null }.coerceAtLeast(0)
    var inspectedIdx by remember(points) { mutableIntStateOf(lastActiveIdx) }
    val clampedIdx = inspectedIdx.coerceIn(0, points.lastIndex)
    val inspected = points[clampedIdx]

    val maxY = remember(points, overallLimit) {
        val maxActual = points.mapNotNull { it.cumulativeSpent }.maxOrNull() ?: 0.0
        (maxOf(maxActual, overallLimit) * 1.12).coerceAtLeast(1.0)
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val idealLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val overLimit = overallLimit > 0.0 && (points.mapNotNull { it.cumulativeSpent }.lastOrNull() ?: 0.0) > overallLimit
    val activeLineColor = if (overLimit) LossRed else primaryColor

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendDot(color = activeLineColor, label = "Actual")
                if (overallLimit > 0.0) {
                    ChartLegendDot(color = idealLineColor, label = "Ideal Pace")
                    ChartLegendDot(color = LossRed.copy(alpha = 0.7f), label = "Cap")
                }
            }
            Text(
                text = "Tap day",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Selected Day Tooltip
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Day ${inspected.dayOfMonth}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Spent: ${
                            inspected.cumulativeSpent?.let { FinanceCalculators.compactInr(it, privacyMasked) } ?: "—"
                        }",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = activeLineColor
                    )
                    if (overallLimit > 0.0) {
                        Text(
                            text = "Pace: ${FinanceCalculators.compactInr(inspected.idealPace, privacyMasked)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Line + Area Canvas
        Row(
            modifier = Modifier.fillMaxWidth().height(166.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .height(142.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = FinanceCalculators.compactInr(maxY, privacyMasked),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = FinanceCalculators.compactInr(maxY * 0.5, privacyMasked),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                val stepX = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                                val idx = (offset.x / stepX).roundToInt().coerceIn(0, points.lastIndex)
                                inspectedIdx = idx
                            }
                        }
                ) {
                    val padV = 6.dp.toPx()
                    val chartH = size.height - padV * 2
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    val stepX = size.width / (points.size - 1).coerceAtLeast(1)

                    fun yFor(v: Double): Float = padV + chartH * (1f - (v / maxY).toFloat().coerceIn(0f, 1f))

                    // Gridlines
                    listOf(0f, 0.5f, 1f).forEach { frac ->
                        val y = padV + chartH * frac
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (frac < 1f) dash else null
                        )
                    }

                    // Overall Cap horizontal reference line & Ideal linear pace diagonal
                    if (overallLimit > 0.0) {
                        val capY = yFor(overallLimit)
                        drawLine(
                            color = LossRed.copy(alpha = 0.65f),
                            start = Offset(0f, capY),
                            end = Offset(size.width, capY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dash
                        )

                        val idealPath = Path().apply {
                            moveTo(0f, yFor(points.first().idealPace))
                            lineTo(size.width, yFor(points.last().idealPace))
                        }
                        drawPath(
                            path = idealPath,
                            color = idealLineColor,
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = dash)
                        )
                    }

                    // Cumulative Actual Spending Area & Line
                    val actualCoords = points.mapIndexedNotNull { idx, pt ->
                        pt.cumulativeSpent?.let { Offset(idx * stepX, yFor(it)) }
                    }
                    if (actualCoords.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(actualCoords.first().x, actualCoords.first().y)
                            actualCoords.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(actualCoords.last().x, padV + chartH)
                            lineTo(actualCoords.first().x, padV + chartH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(activeLineColor.copy(alpha = 0.28f), activeLineColor.copy(alpha = 0.02f)),
                                startY = padV,
                                endY = padV + chartH
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = activeLineColor,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    } else if (actualCoords.size == 1) {
                        drawCircle(color = activeLineColor, radius = 4.dp.toPx(), center = actualCoords.first())
                    }

                    // Inspected Day Vertical Crosshair + Dot
                    val cursorX = clampedIdx * stepX
                    drawLine(
                        color = primaryColor.copy(alpha = 0.45f),
                        start = Offset(cursorX, padV),
                        end = Offset(cursorX, padV + chartH),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    inspected.cumulativeSpent?.let { v ->
                        val cy = yFor(v)
                        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(cursorX, cy))
                        drawCircle(color = activeLineColor, radius = 4.dp.toPx(), center = Offset(cursorX, cy))
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Day 1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Day ${points.size / 2}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Day ${points.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.IncomeGreen
import com.example.util.CurrencyFormatter
import kotlin.math.max

data class ChartPeriodPoint(
    val label: String,
    val income: Double,
    val expense: Double
)

data class CategorySlice(
    val label: String,
    val amount: Double,
    val color: Color
)

@Composable
fun IncomeVsExpenseBarChart(
    points: List<ChartPeriodPoint>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty() || points.all { it.income == 0.0 && it.expense == 0.0 }) {
        ChartEmptyPlaceholder(modifier = modifier)
        return
    }
    val maxVal = max(1.0, points.maxOf { max(it.income, it.expense) })
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val w = size.width
            val h = size.height
            val chartBottom = h - 10.dp.toPx()
            val chartHeight = chartBottom - 8.dp.toPx()

            // Horizontal guide lines
            for (i in 0..3) {
                val y = 8.dp.toPx() + chartHeight * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val groupWidth = w / points.size.coerceAtLeast(1)
            val barWidth = (groupWidth * 0.26f).coerceIn(8.dp.toPx(), 20.dp.toPx())
            val gap = 4.dp.toPx()

            points.forEachIndexed { idx, pt ->
                val cx = groupWidth * idx + groupWidth / 2f
                val incH = ((pt.income / maxVal).toFloat() * chartHeight).coerceAtLeast(if (pt.income > 0) 4.dp.toPx() else 0f)
                val expH = ((pt.expense / maxVal).toFloat() * chartHeight).coerceAtLeast(if (pt.expense > 0) 4.dp.toPx() else 0f)

                if (incH > 0f) {
                    drawRoundRect(
                        color = IncomeGreen,
                        topLeft = Offset(cx - barWidth - gap / 2f, chartBottom - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
                if (expH > 0f) {
                    drawRoundRect(
                        color = ExpenseCoral,
                        topLeft = Offset(cx + gap / 2f, chartBottom - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = IncomeGreen, label = CurrencyFormatter.formatCompact(points.sumOf { it.income }, currencyCode))
            LegendDot(color = ExpenseCoral, label = CurrencyFormatter.formatCompact(points.sumOf { it.expense }, currencyCode))
        }
    }
}

@Composable
fun ExpenseDonutChart(
    slices: List<CategorySlice>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val total = slices.sumOf { it.amount }
    if (slices.isEmpty() || total <= 0.0) {
        ChartEmptyPlaceholder(modifier = modifier)
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 20.dp.toPx()
                var startAngle = -90f
                slices.forEach { slice ->
                    val sweep = ((slice.amount / total) * 360.0).toFloat()
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke)
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = CurrencyFormatter.formatCompact(total, currencyCode),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            slices.take(5).forEach { slice ->
                val pct = ((slice.amount / total) * 100).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(slice.color)
                        )
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MonthlyTrendLineChart(
    points: List<ChartPeriodPoint>,
    modifier: Modifier = Modifier
) {
    if (points.size < 2 || points.all { it.income == 0.0 && it.expense == 0.0 }) {
        ChartEmptyPlaceholder(modifier = modifier)
        return
    }
    val maxVal = max(1.0, points.maxOf { max(it.income, it.expense) })
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 10.dp.toPx()
            val padBottom = 10.dp.toPx()
            val usableH = h - padTop - padBottom
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }

            val incomePath = Path()
            val incomeArea = Path()
            val expensePath = Path()

            points.forEachIndexed { i, pt ->
                val x = stepX * i
                val incY = padTop + usableH * (1f - (pt.income / maxVal).toFloat())
                val expY = padTop + usableH * (1f - (pt.expense / maxVal).toFloat())
                if (i == 0) {
                    incomePath.moveTo(x, incY)
                    incomeArea.moveTo(x, padTop + usableH)
                    incomeArea.lineTo(x, incY)
                    expensePath.moveTo(x, expY)
                } else {
                    incomePath.lineTo(x, incY)
                    incomeArea.lineTo(x, incY)
                    expensePath.lineTo(x, expY)
                }
                if (i == points.lastIndex) {
                    incomeArea.lineTo(x, padTop + usableH)
                    incomeArea.close()
                }
            }

            drawPath(
                path = incomeArea,
                brush = Brush.verticalGradient(
                    colors = listOf(IncomeGreen.copy(alpha = 0.25f), Color.Transparent)
                )
            )
            drawPath(
                path = incomePath,
                color = IncomeGreen,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = expensePath,
                color = ExpenseCoral,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            points.forEachIndexed { i, pt ->
                val x = stepX * i
                val incY = padTop + usableH * (1f - (pt.income / maxVal).toFloat())
                val expY = padTop + usableH * (1f - (pt.expense / maxVal).toFloat())
                drawCircle(IncomeGreen, radius = 3.5.dp.toPx(), center = Offset(x, incY))
                drawCircle(ExpenseCoral, radius = 3.dp.toPx(), center = Offset(x, expY))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChartEmptyPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "—",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

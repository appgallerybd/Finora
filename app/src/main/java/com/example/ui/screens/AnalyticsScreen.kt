package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings
import java.util.Calendar
import kotlin.math.max

enum class AnalyticsPeriod { DAILY, WEEKLY, MONTHLY, ANNUAL, CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    state: FinoraUiState,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val primaryCurrency = state.settings.primaryCurrency.code
    var period by remember { mutableStateOf(AnalyticsPeriod.MONTHLY) }
    var customStart by remember { mutableStateOf(DateUtils.startOfMonth()) }
    var customEnd by remember { mutableStateOf(DateUtils.endOfToday()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val (startMs, endMs) = remember(period, customStart, customEnd) {
        when (period) {
            AnalyticsPeriod.DAILY -> DateUtils.startOfToday() to DateUtils.endOfToday()
            AnalyticsPeriod.WEEKLY -> DateUtils.startOfWeek() to DateUtils.endOfWeek()
            AnalyticsPeriod.MONTHLY -> DateUtils.startOfMonth() to DateUtils.endOfMonth()
            AnalyticsPeriod.ANNUAL -> DateUtils.startOfYear() to DateUtils.endOfYear()
            AnalyticsPeriod.CUSTOM -> customStart to customEnd
        }
    }

    val duration = max(1L, endMs - startMs)
    val prevStart = startMs - duration - 1
    val prevEnd = startMs - 1

    val currentTxs = remember(state.transactions, startMs, endMs) {
        state.transactions.filter { it.transactionDateEpoch in startMs..endMs }
    }
    val prevTxs = remember(state.transactions, prevStart, prevEnd) {
        state.transactions.filter { it.transactionDateEpoch in prevStart..prevEnd }
    }

    fun sumType(txs: List<TransactionEntity>, type: TransactionType): Double =
        txs.filter { it.type == type.name }
            .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }

    val income = remember(currentTxs, primaryCurrency) { sumType(currentTxs, TransactionType.INCOME) }
    val expense = remember(currentTxs, primaryCurrency) { sumType(currentTxs, TransactionType.EXPENSE) }
    val prevExpense = remember(prevTxs, primaryCurrency) { sumType(prevTxs, TransactionType.EXPENSE) }

    val daysInRange = max(1, ((endMs - startMs) / 86_400_000L).toInt() + 1)
    val avgDailySpend = expense / daysInRange
    val savingsRate = if (income > 0) (((income - expense) / income) * 100.0).toInt() else 0
    val expenseDeltaPct = if (prevExpense > 0) (((expense - prevExpense) / prevExpense) * 100.0).toInt() else 0

    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }
    val categorySlices = remember(currentTxs, categoryMap, primaryCurrency) {
        currentTxs.filter { it.type == TransactionType.EXPENSE.name }
            .groupBy { it.categoryId }
            .map { (catId, list) ->
                val cat = categoryMap[catId]
                CategorySlice(
                    label = cat?.name ?: "Other",
                    amount = list.sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) },
                    color = parseColorSafe(cat?.colorHex ?: "#E5484D", ExpenseCoral)
                )
            }
            .sortedByDescending { it.amount }
    }

    // 6-month trend
    val monthlyTrend = remember(state.transactions, primaryCurrency) {
        (5 downTo 0).map { offset ->
            val c = Calendar.getInstance().apply {
                add(Calendar.MONTH, -offset)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }
            val s = c.timeInMillis
            c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
            c.set(Calendar.HOUR_OF_DAY, 23); c.set(Calendar.MINUTE, 59); c.set(Calendar.SECOND, 59)
            val e = c.timeInMillis
            val txs = state.transactions.filter { it.transactionDateEpoch in s..e }
            ChartPeriodPoint(
                label = DateUtils.formatMonthYear(s).substringBefore(" "),
                income = sumType(txs, TransactionType.INCOME),
                expense = sumType(txs, TransactionType.EXPENSE)
            )
        }
    }

    // Weekly 7-day breakdown
    val weeklyPoints = remember(state.transactions, primaryCurrency) {
        (6 downTo 0).map { offset ->
            val c = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -offset)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val s = c.timeInMillis
            val e = s + 86_399_999L
            val txs = state.transactions.filter { it.transactionDateEpoch in s..e }
            ChartPeriodPoint(
                label = DateUtils.formatShortDate(s).substringBefore(" "),
                income = sumType(txs, TransactionType.INCOME),
                expense = sumType(txs, TransactionType.EXPENSE)
            )
        }
    }

    if (showDatePicker) {
        val dp = rememberDateRangePickerState(customStart, customEnd)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dp.selectedStartDateMillis?.let { customStart = it }
                    dp.selectedEndDateMillis?.let { customEnd = it + 86_399_999L }
                    period = AnalyticsPeriod.CUSTOM
                    showDatePicker = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) }
            }
        ) {
            DateRangePicker(state = dp, modifier = Modifier.height(420.dp))
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(strings.navAnalytics, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    AnalyticsPeriod.DAILY to strings.daily,
                    AnalyticsPeriod.WEEKLY to strings.weekly,
                    AnalyticsPeriod.MONTHLY to strings.monthly,
                    AnalyticsPeriod.ANNUAL to strings.annual,
                    AnalyticsPeriod.CUSTOM to strings.customRange
                ).forEach { (p, label) ->
                    FilterChip(
                        selected = period == p,
                        onClick = {
                            if (p == AnalyticsPeriod.CUSTOM) showDatePicker = true else period = p
                        },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Key KPIs grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnalyticsKpiCard(
                        title = strings.totalIncome,
                        value = CurrencyFormatter.format(income, primaryCurrency),
                        accent = IncomeGreen,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiCard(
                        title = strings.totalExpenses,
                        value = CurrencyFormatter.format(expense, primaryCurrency),
                        accent = ExpenseCoral,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnalyticsKpiCard(
                        title = strings.averageDailySpend,
                        value = CurrencyFormatter.format(avgDailySpend, primaryCurrency),
                        accent = DeepNavyLight,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiCard(
                        title = strings.savingsRate,
                        value = "$savingsRate%",
                        subtitle = "${if (expenseDeltaPct >= 0) "+" else ""}$expenseDeltaPct% ${strings.periodComparison}",
                        accent = if (savingsRate >= 0) EmeraldGreen else ExpenseCoral,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Monthly Trend
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(strings.monthlyTrend, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    MonthlyTrendLineChart(points = monthlyTrend)
                }
            }
        }

        // Weekly Overview
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(strings.weeklyOverview, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    IncomeVsExpenseBarChart(points = weeklyPoints, currencyCode = primaryCurrency)
                }
            }
        }

        // Category Breakdown
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.topSpendingCategories, style = MaterialTheme.typography.titleMedium)
                    ExpenseDonutChart(slices = categorySlices, currencyCode = primaryCurrency)
                    categorySlices.take(6).forEach { slice ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(slice.label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                CurrencyFormatter.format(slice.amount, primaryCurrency),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Account Breakdown
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.accountBreakdown, style = MaterialTheme.typography.titleMedium)
                    state.accounts.filter { !it.archived }.forEach { acc ->
                        val accTxs = currentTxs.filter { it.accountId == acc.id }
                        val accInc = sumType(accTxs, TransactionType.INCOME)
                        val accExp = sumType(accTxs, TransactionType.EXPENSE)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(acc.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "+${CurrencyFormatter.formatCompact(accInc, primaryCurrency)} / -${CurrencyFormatter.formatCompact(accExp, primaryCurrency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                CurrencyFormatter.format(acc.currentBalance, acc.currency),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsKpiCard(
    title: String,
    value: String,
    accent: Color,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = accent
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

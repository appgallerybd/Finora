package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.DashboardTimeFilter
import com.example.ui.FinoraUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: FinoraUiState,
    displayName: String,
    onSyncClick: () -> Unit,
    onOpenTransaction: (TransactionEntity) -> Unit,
    onNavigateRoute: (String) -> Unit,
    onAddTransactionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val primaryCurrency = state.settings.primaryCurrency.code
    var timeFilter by remember { mutableStateOf(DashboardTimeFilter.THIS_MONTH) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var customStartEpoch by remember { mutableStateOf(DateUtils.startOfMonth()) }
    var customEndEpoch by remember { mutableStateOf(DateUtils.endOfToday()) }
    var showDateRangePicker by remember { mutableStateOf(false) }

    val (rangeStart, rangeEnd) = remember(timeFilter, customStartEpoch, customEndEpoch) {
        when (timeFilter) {
            DashboardTimeFilter.TODAY -> DateUtils.startOfToday() to DateUtils.endOfToday()
            DashboardTimeFilter.THIS_WEEK -> DateUtils.startOfWeek() to DateUtils.endOfWeek()
            DashboardTimeFilter.THIS_MONTH -> DateUtils.startOfMonth() to DateUtils.endOfMonth()
            DashboardTimeFilter.THIS_YEAR -> DateUtils.startOfYear() to DateUtils.endOfYear()
            DashboardTimeFilter.CUSTOM -> customStartEpoch to customEndEpoch
        }
    }

    val activeAccounts = remember(state.accounts) { state.accounts.filter { !it.archived } }
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val filteredAccounts = remember(activeAccounts, selectedAccountId) {
        if (selectedAccountId == null) activeAccounts else activeAccounts.filter { it.id == selectedAccountId }
    }

    val totalBalancePrimary = remember(filteredAccounts, primaryCurrency) {
        filteredAccounts.sumOf { acc ->
            acc.currentBalance * SupportedCurrency.convertRate(acc.currency, primaryCurrency)
        }
    }

    val periodTxs = remember(state.transactions, rangeStart, rangeEnd, selectedAccountId) {
        state.transactions.filter { tx ->
            tx.transactionDateEpoch in rangeStart..rangeEnd &&
                (selectedAccountId == null || tx.accountId == selectedAccountId || tx.toAccountId == selectedAccountId)
        }
    }

    val totalIncome = remember(periodTxs, primaryCurrency) {
        periodTxs.filter { it.type == TransactionType.INCOME.name }
            .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
    }

    val totalExpense = remember(periodTxs, primaryCurrency) {
        periodTxs.filter { it.type == TransactionType.EXPENSE.name }
            .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
    }

    val netSavings = totalIncome - totalExpense

    // Budget utilization across active budgets
    val totalBudgetLimit = remember(state.budgets, primaryCurrency) {
        state.budgets.sumOf { it.limitAmount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
    }
    val totalBudgetSpent = remember(state.budgets, state.transactions, primaryCurrency) {
        state.budgets.sumOf { b ->
            state.transactions
                .filter { tx ->
                    tx.type == TransactionType.EXPENSE.name &&
                        tx.transactionDateEpoch in b.startDateEpoch..b.endDateEpoch &&
                        (b.categoryId == null || tx.categoryId == b.categoryId)
                }
                .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
        }
    }
    val budgetUtilRatio = if (totalBudgetLimit > 0.0) (totalBudgetSpent / totalBudgetLimit).toFloat().coerceIn(0f, 1.5f) else 0f

    // Category breakdown for donut chart & top spending
    val expenseSlices = remember(periodTxs, categoryMap, primaryCurrency) {
        val grouped = periodTxs
            .filter { it.type == TransactionType.EXPENSE.name }
            .groupBy { it.categoryId }
            .map { (catId, txs) ->
                val cat = categoryMap[catId]
                val sum = txs.sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
                CategorySlice(
                    label = cat?.name ?: "Other",
                    amount = sum,
                    color = parseColorSafe(cat?.colorHex ?: "#E5484D", ExpenseCoral)
                )
            }
            .sortedByDescending { it.amount }
        grouped
    }

    // 6-month Income vs Expense chart points
    val sixMonthPoints = remember(state.transactions, selectedAccountId, primaryCurrency) {
        val cal = Calendar.getInstance()
        val points = mutableListOf<ChartPeriodPoint>()
        for (offset in 5 downTo 0) {
            val c = Calendar.getInstance().apply {
                add(Calendar.MONTH, -offset)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val start = c.timeInMillis
            c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
            c.set(Calendar.HOUR_OF_DAY, 23); c.set(Calendar.MINUTE, 59); c.set(Calendar.SECOND, 59)
            val end = c.timeInMillis
            val monthTxs = state.transactions.filter { tx ->
                tx.transactionDateEpoch in start..end &&
                    (selectedAccountId == null || tx.accountId == selectedAccountId)
            }
            val inc = monthTxs.filter { it.type == TransactionType.INCOME.name }
                .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
            val exp = monthTxs.filter { it.type == TransactionType.EXPENSE.name }
                .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
            val lbl = DateUtils.formatMonthYear(start).substringBefore(" ")
            points.add(ChartPeriodPoint(lbl, inc, exp))
        }
        points
    }

    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = customStartEpoch,
            initialSelectedEndDateMillis = customEndEpoch
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedStartDateMillis?.let { customStartEpoch = it }
                        pickerState.selectedEndDateMillis?.let { customEndEpoch = it + 86_399_999L }
                        timeFilter = DashboardTimeFilter.CUSTOM
                        showDateRangePicker = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) { Text(strings.cancel) }
            }
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.height(420.dp))
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand header with a compact profile mark and sync status.
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = EmeraldGreen.copy(alpha = 0.12f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = EmeraldGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = displayName.ifBlank { strings.tagline },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SyncStatusBadge(
                    syncHealth = state.syncHealth,
                    pendingCount = state.pendingSyncCount,
                    onClick = onSyncClick
                )
            }
        }

        // Balance Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = DeepNavy,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_balance_card")
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(DeepNavy, DeepNavyLight, Color(0xFF145044))
                            )
                        )
                        .padding(22.dp)
                ) {
                    // Subtle decorative glow keeps the card premium without competing with figures.
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.045f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 34.dp, y = (-42).dp)
                            .size(148.dp)
                    ) {}
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = strings.totalBalance,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SoftMint.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = CurrencyFormatter.format(totalBalancePrimary, primaryCurrency),
                                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = EmeraldGreen.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = primaryCurrency,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SoftMint,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Income / Expense / Net Savings row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HeroMetricChip(
                                label = strings.totalIncome,
                                value = CurrencyFormatter.formatCompact(totalIncome, primaryCurrency),
                                accent = IncomeGreen,
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricChip(
                                label = strings.totalExpenses,
                                value = CurrencyFormatter.formatCompact(totalExpense, primaryCurrency),
                                accent = ExpenseCoral,
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricChip(
                                label = strings.monthlySavings,
                                value = CurrencyFormatter.formatCompact(netSavings, primaryCurrency),
                                accent = SoftMint,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Budget Utilization Bar
                        if (totalBudgetLimit > 0.0) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.budgetUtilization,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                    Text(
                                        text = "${(budgetUtilRatio * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (budgetUtilRatio >= 1f) ExpenseCoral else SoftMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { budgetUtilRatio.coerceIn(0f, 1f) },
                                    color = when {
                                        budgetUtilRatio >= 1f -> ExpenseCoral
                                        budgetUtilRatio >= 0.75f -> WarningAmber
                                        else -> EmeraldGreen
                                    },
                                    trackColor = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Time Filter + Account Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val timeOptions = listOf(
                        DashboardTimeFilter.TODAY to strings.today,
                        DashboardTimeFilter.THIS_WEEK to strings.thisWeek,
                        DashboardTimeFilter.THIS_MONTH to strings.thisMonth,
                        DashboardTimeFilter.THIS_YEAR to strings.thisYear,
                        DashboardTimeFilter.CUSTOM to strings.customRange
                    )
                    timeOptions.forEach { (filter, label) ->
                        FilterChip(
                            selected = timeFilter == filter,
                            onClick = {
                                if (filter == DashboardTimeFilter.CUSTOM) {
                                    showDateRangePicker = true
                                } else {
                                    timeFilter = filter
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("time_filter_${filter.name}")
                        )
                    }
                }

                if (activeAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedAccountId == null,
                            onClick = { selectedAccountId = null },
                            label = { Text(strings.allAccounts) }
                        )
                        activeAccounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = {
                                    selectedAccountId = if (selectedAccountId == acc.id) null else acc.id
                                },
                                label = { Text("${acc.name} (${CurrencyFormatter.formatCompact(acc.currentBalance, acc.currency)})") }
                            )
                        }
                    }
                }
            }
        }

        // Quick Financial Modules Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.quickModules,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickModuleTile(Icons.Rounded.AccountBalanceWallet, strings.walletsAccounts, EmeraldGreen) {
                        onNavigateRoute("accounts")
                    }
                    QuickModuleTile(Icons.Rounded.Savings, strings.savingsGoals, TransferBlue) {
                        onNavigateRoute("savings")
                    }
                    QuickModuleTile(Icons.Rounded.EventRepeat, strings.recurringPayments, WarningAmber) {
                        onNavigateRoute("recurring")
                    }
                    QuickModuleTile(Icons.AutoMirrored.Rounded.CompareArrows, strings.debtsLoans, ExpenseCoral) {
                        onNavigateRoute("debts")
                    }
                    QuickModuleTile(Icons.Rounded.PictureAsPdf, strings.reportsExport, DeepNavyLight) {
                        onNavigateRoute("reports")
                    }
                }
            }
        }

        // Income vs Expense Chart Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.incomeVsExpense,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    IncomeVsExpenseBarChart(
                        points = sixMonthPoints,
                        currencyCode = primaryCurrency
                    )
                }
            }
        }

        // Expense Category Distribution Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.categoryDistribution,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ExpenseDonutChart(
                        slices = expenseSlices,
                        currencyCode = primaryCurrency
                    )
                }
            }
        }

        // Savings Progress Preview (if any goals exist)
        if (state.savingsGoals.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.savingsProgress, style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { onNavigateRoute("savings") }) {
                                Text(strings.all)
                            }
                        }
                        state.savingsGoals.take(2).forEach { goal ->
                            val pct = (goal.currentAmount / goal.targetAmount).toFloat().coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(goal.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${CurrencyFormatter.formatCompact(goal.currentAmount, goal.currency)} / ${CurrencyFormatter.formatCompact(goal.targetAmount, goal.currency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldGreen
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    color = EmeraldGreen,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Upcoming Recurring Payments
        val upcomingRules = state.recurringRules.filter { it.active }.take(3)
        if (upcomingRules.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.upcomingRecurring, style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { onNavigateRoute("recurring") }) {
                                Text(strings.all)
                            }
                        }
                        upcomingRules.forEach { rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(rule.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${strings.nextDue}: ${DateUtils.formatDate(rule.nextDueDateEpoch)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.format(rule.amount, rule.currency),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    color = if (rule.type == TransactionType.INCOME.name) IncomeGreen else ExpenseCoral
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.recentTransactions,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = { onNavigateRoute("transactions") }) {
                    Text(strings.all)
                }
            }
        }

        if (periodTxs.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = strings.noTransactions,
                    subtitle = strings.noTransactionsHint,
                    actionLabel = strings.addTransaction,
                    onAction = onAddTransactionClick
                )
            }
        } else {
            items(periodTxs.take(6), key = { it.id }) { tx ->
                TransactionRowCard(
                    tx = tx,
                    category = categoryMap[tx.categoryId],
                    account = accountMap[tx.accountId],
                    toAccount = tx.toAccountId?.let { accountMap[it] },
                    onClick = { onOpenTransaction(tx) }
                )
            }
        }
    }
}

@Composable
private fun HeroMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.09f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickModuleTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .width(106.dp)
            .testTag("quick_module_$label")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings
import kotlin.math.roundToInt

@Composable
fun BudgetsScreen(
    state: FinoraUiState,
    onSaveBudget: (
        existingId: String?,
        name: String,
        categoryId: String?,
        limitAmount: Double,
        currency: String,
        period: BudgetPeriod,
        startEpoch: Long,
        endEpoch: Long,
        alert75: Boolean,
        alert90: Boolean,
        alert100: Boolean,
        customPercent: Int
    ) -> Unit,
    onDeleteBudget: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    if (showCreateDialog || editingBudget != null) {
        BudgetFormDialog(
            initial = editingBudget,
            defaultCurrency = state.settings.primaryCurrency.code,
            categories = state.categories.filter { it.type == CategoryType.EXPENSE.name },
            onDismiss = { showCreateDialog = false; editingBudget = null },
            onSave = { name, catId, limit, curr, period, start, end, a75, a90, a100, customPct ->
                onSaveBudget(editingBudget?.id, name, catId, limit, curr, period, start, end, a75, a90, a100, customPct)
                showCreateDialog = false
                editingBudget = null
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(strings.navBudgets, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("${state.budgets.size} ${strings.budgetStatus.lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("add_budget_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.addBudget)
                }
            }
        }

        if (state.budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.PieChart,
                    title = strings.noBudgets,
                    subtitle = strings.budgetStatus,
                    actionLabel = strings.addBudget,
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            items(state.budgets, key = { it.id }) { budget ->
                val spent = state.transactions
                    .filter { tx ->
                        tx.type == TransactionType.EXPENSE.name &&
                            tx.transactionDateEpoch in budget.startDateEpoch..budget.endDateEpoch &&
                            (budget.categoryId == null || tx.categoryId == budget.categoryId)
                    }
                    .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, budget.currency) }

                val ratio = (spent / budget.limitAmount).toFloat().coerceAtLeast(0f)
                val pct = (ratio * 100f).roundToInt()
                val remaining = budget.limitAmount - spent
                val statusColor = when {
                    pct >= 100 -> ExpenseCoral
                    pct >= 90 -> Color(0xFFF97316)
                    pct >= 75 -> WarningAmber
                    else -> EmeraldGreen
                }

                Surface(
                    onClick = { editingBudget = budget },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(budget.name, style = MaterialTheme.typography.titleMedium)
                                val catName = budget.categoryId?.let { categoryMap[it]?.name } ?: strings.all
                                Text(
                                    "$catName • ${DateUtils.formatShortDate(budget.startDateEpoch)} – ${DateUtils.formatShortDate(budget.endDateEpoch)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteBudget(budget.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        LinearProgressIndicator(
                            progress = { ratio.coerceIn(0f, 1f) },
                            color = statusColor,
                            trackColor = statusColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${CurrencyFormatter.format(spent, budget.currency)} / ${CurrencyFormatter.format(budget.limitAmount, budget.currency)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (remaining >= 0) "${strings.remaining}: ${CurrencyFormatter.format(remaining, budget.currency)}"
                                else "${strings.exceeded}: ${CurrencyFormatter.format(-remaining, budget.currency)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (pct >= 75) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = when {
                                            pct >= 100 -> "${strings.exceeded} ($pct%)"
                                            pct >= 90 -> "${strings.warning90} ($pct%)"
                                            else -> "${strings.warning75} ($pct%)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetFormDialog(
    initial: BudgetEntity?,
    defaultCurrency: String,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String?, Double, String, BudgetPeriod, Long, Long, Boolean, Boolean, Boolean, Int) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var limitText by remember { mutableStateOf(initial?.limitAmount?.toString() ?: "") }
    var selectedCatId by remember { mutableStateOf(initial?.categoryId) }
    var period by remember { mutableStateOf(initial?.let { BudgetPeriod.safeValueOf(it.period) } ?: BudgetPeriod.MONTHLY) }
    var alert75 by remember { mutableStateOf(initial?.alert75 ?: true) }
    var alert90 by remember { mutableStateOf(initial?.alert90 ?: true) }
    var alert100 by remember { mutableStateOf(initial?.alert100 ?: true) }
    var customPct by remember { mutableStateOf((initial?.customThresholdPercent ?: 80).toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addBudget) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.description) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text(strings.spendingLimit) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(BudgetPeriod.WEEKLY to strings.weekly, BudgetPeriod.MONTHLY to strings.monthly, BudgetPeriod.CUSTOM to strings.customRange).forEach { (p, lbl) ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(lbl) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = selectedCatId == null, onClick = { selectedCatId = null }, label = { Text(strings.all) })
                    categories.forEach { cat ->
                        FilterChip(selected = selectedCatId == cat.id, onClick = { selectedCatId = cat.id }, label = { Text(cat.name) })
                    }
                }
                Text("Custom Alert: ${customPct.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = customPct, onValueChange = { customPct = it }, valueRange = 20f..100f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = alert75, onClick = { alert75 = !alert75 }, label = { Text("75%") })
                    FilterChip(selected = alert90, onClick = { alert90 = !alert90 }, label = { Text("90%") })
                    FilterChip(selected = alert100, onClick = { alert100 = !alert100 }, label = { Text("100%") })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val lim = limitText.toDoubleOrNull() ?: 0.0
                if (name.isNotBlank() && lim > 0.0) {
                    val (start, end) = when (period) {
                        BudgetPeriod.WEEKLY -> DateUtils.startOfWeek() to DateUtils.endOfWeek()
                        BudgetPeriod.MONTHLY -> DateUtils.startOfMonth() to DateUtils.endOfMonth()
                        BudgetPeriod.CUSTOM -> DateUtils.startOfMonth() to DateUtils.endOfMonth()
                    }
                    onSave(name, selectedCatId, lim, initial?.currency ?: defaultCurrency, period, start, end, alert75, alert90, alert100, customPct.roundToInt())
                }
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

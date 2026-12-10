package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MonoFontFamily
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringScreen(
    state: FinoraUiState,
    onBack: () -> Unit,
    onSaveRule: (String?, String, TransactionType, Double, String, String, String, RecurringFrequency, Int, Long, Long?, Boolean, Boolean) -> Unit,
    onToggleActive: (String) -> Unit,
    onDeleteRule: (String) -> Unit,
    onProcessDueNow: () -> Unit
) {
    val strings = LocalAppStrings.current
    val activeAccounts = remember(state.accounts) { state.accounts.filter { !it.archived } }
    var showForm by remember { mutableStateOf(false) }

    if (showForm) {
        var title by remember { mutableStateOf("") }
        var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
        var amountText by remember { mutableStateOf("") }
        var freq by remember { mutableStateOf(RecurringFrequency.MONTHLY) }
        var intervalDaysText by remember { mutableStateOf("14") }
        var accountId by remember { mutableStateOf(activeAccounts.firstOrNull()?.id.orEmpty()) }
        val cats = state.categories.filter {
            it.type == if (txType == TransactionType.INCOME) CategoryType.INCOME.name else CategoryType.EXPENSE.name
        }
        var categoryId by remember(cats) { mutableStateOf(cats.firstOrNull()?.id.orEmpty()) }
        var reminder by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text(strings.addRecurring) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = txType == TransactionType.EXPENSE, onClick = { txType = TransactionType.EXPENSE }, label = { Text(strings.expense) })
                        FilterChip(selected = txType == TransactionType.INCOME, onClick = { txType = TransactionType.INCOME }, label = { Text(strings.income) })
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.description) }, singleLine = true)
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text(strings.amount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecurringFrequency.entries.forEach { f ->
                            FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.name) })
                        }
                    }
                    if (freq == RecurringFrequency.CUSTOM_DAYS) {
                        OutlinedTextField(
                            value = intervalDaysText,
                            onValueChange = { intervalDaysText = it },
                            label = { Text("Days interval") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeAccounts.forEach { acc ->
                            FilterChip(selected = accountId == acc.id, onClick = { accountId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cats.forEach { cat ->
                            FilterChip(selected = categoryId == cat.id, onClick = { categoryId = cat.id }, label = { Text(cat.name) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && amt > 0.0 && accountId.isNotBlank()) {
                        onSaveRule(
                            null, title, txType, amt, state.settings.primaryCurrency.code,
                            accountId, categoryId, freq,
                            intervalDaysText.toIntOrNull() ?: freq.defaultDays,
                            System.currentTimeMillis(), null, reminder, true
                        )
                        showForm = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text(strings.cancel) } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.recurringPayments) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    TextButton(onClick = onProcessDueNow) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(strings.runDueNow)
                    }
                    IconButton(onClick = { showForm = true }) { Icon(Icons.Rounded.Add, contentDescription = strings.addRecurring) }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.recurringRules.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.EventRepeat,
                        title = strings.noRecurring,
                        subtitle = strings.upcomingRecurring,
                        actionLabel = strings.addRecurring,
                        onAction = { showForm = true }
                    )
                }
            } else {
                items(state.recurringRules, key = { it.id }) { rule ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${rule.frequency} • ${strings.nextDue}: ${DateUtils.formatDate(rule.nextDueDateEpoch)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    CurrencyFormatter.format(rule.amount, rule.currency),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = if (rule.type == TransactionType.INCOME.name) IncomeGreen else ExpenseCoral
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = rule.active, onCheckedChange = { onToggleActive(rule.id) })
                                    IconButton(onClick = { onDeleteRule(rule.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = strings.delete)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

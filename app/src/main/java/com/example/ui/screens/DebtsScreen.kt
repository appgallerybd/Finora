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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.DebtEntity
import com.example.data.local.DebtType
import com.example.ui.FinoraUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.MonoFontFamily
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    state: FinoraUiState,
    onBack: () -> Unit,
    onSaveDebt: (String?, String, DebtType, Double, String, String, Long, String?, Boolean) -> Unit,
    onRecordPayment: (String, String, Double, String?) -> Unit,
    onDeleteDebt: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val activeAccounts = remember(state.accounts) { state.accounts.filter { !it.archived } }
    var selectedTab by remember { mutableStateOf(DebtType.LENT) }
    var showForm by remember { mutableStateOf(false) }
    var payingDebt by remember { mutableStateOf<DebtEntity?>(null) }

    if (showForm) {
        var person by remember { mutableStateOf("") }
        var totalText by remember { mutableStateOf("") }
        var accountId by remember { mutableStateOf(activeAccounts.firstOrNull()?.id.orEmpty()) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text(strings.addDebt) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = selectedTab == DebtType.LENT, onClick = { selectedTab = DebtType.LENT }, label = { Text(strings.lent) })
                        FilterChip(selected = selectedTab == DebtType.BORROWED, onClick = { selectedTab = DebtType.BORROWED }, label = { Text(strings.borrowed) })
                    }
                    OutlinedTextField(value = person, onValueChange = { person = it }, label = { Text(strings.personOrOrg) }, singleLine = true)
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { totalText = it },
                        label = { Text(strings.amount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeAccounts.forEach { acc ->
                            FilterChip(selected = accountId == acc.id, onClick = { accountId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = totalText.toDoubleOrNull() ?: 0.0
                    if (person.isNotBlank() && amt > 0.0 && accountId.isNotBlank()) {
                        onSaveDebt(
                            null, person, selectedTab, amt, state.settings.primaryCurrency.code,
                            accountId, System.currentTimeMillis() + 30L * 86_400_000L, note.ifBlank { null }, true
                        )
                        showForm = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text(strings.cancel) } }
        )
    }

    payingDebt?.let { debt ->
        val remaining = (debt.totalAmount - debt.paidAmount).coerceAtLeast(0.0)
        var amtText by remember { mutableStateOf(remaining.toString()) }
        var accId by remember { mutableStateOf(debt.accountId.ifBlank { activeAccounts.firstOrNull()?.id.orEmpty() }) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payingDebt = null },
            title = { Text("${strings.recordPayment} • ${debt.personName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it },
                        label = { Text(strings.amount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeAccounts.forEach { acc ->
                            FilterChip(selected = accId == acc.id, onClick = { accId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amtText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0 && accId.isNotBlank()) {
                        onRecordPayment(debt.id, accId, amt, note.ifBlank { null })
                        payingDebt = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { payingDebt = null }) { Text(strings.cancel) } }
        )
    }

    val filteredDebts = remember(state.debts, selectedTab) {
        state.debts.filter { it.type == selectedTab.name }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.debtsLoans) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { showForm = true }) { Icon(Icons.Rounded.Add, contentDescription = strings.addDebt) }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedTab == DebtType.LENT,
                    onClick = { selectedTab = DebtType.LENT },
                    label = { Text(strings.lent) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = selectedTab == DebtType.BORROWED,
                    onClick = { selectedTab = DebtType.BORROWED },
                    label = { Text(strings.borrowed) },
                    modifier = Modifier.weight(1f)
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredDebts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Rounded.CompareArrows,
                            title = strings.noDebts,
                            subtitle = strings.debtsLoans,
                            actionLabel = strings.addDebt,
                            onAction = { showForm = true }
                        )
                    }
                } else {
                    items(filteredDebts, key = { it.id }) { debt ->
                        val ratio = (debt.paidAmount / debt.totalAmount).toFloat().coerceIn(0f, 1f)
                        val remaining = (debt.totalAmount - debt.paidAmount).coerceAtLeast(0.0)
                        val payments = state.debtPayments.filter { it.debtId == debt.id }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(debt.personName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${strings.due}: ${DateUtils.formatDate(debt.dueDateEpoch)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteDebt(debt.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = strings.delete)
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = if (debt.type == DebtType.LENT.name) EmeraldGreen else ExpenseCoral,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${CurrencyFormatter.format(debt.paidAmount, debt.currency)} / ${CurrencyFormatter.format(debt.totalAmount, debt.currency)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily)
                                    )
                                    Text(
                                        if (debt.settled) strings.settled else "${strings.remaining}: ${CurrencyFormatter.format(remaining, debt.currency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (debt.settled) EmeraldGreen else ExpenseCoral,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (!debt.settled) {
                                    FilledTonalButton(
                                        onClick = { payingDebt = debt },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(strings.recordPayment)
                                    }
                                }
                                if (payments.isNotEmpty()) {
                                    Text(
                                        "${payments.size} payments recorded",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

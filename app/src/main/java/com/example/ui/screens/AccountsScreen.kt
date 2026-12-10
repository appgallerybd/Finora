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
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.components.CategoryIconBadge
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MonoFontFamily
import com.example.util.CurrencyFormatter
import com.example.util.LocalAppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    state: FinoraUiState,
    onBack: () -> Unit,
    onSaveAccount: (
        existingId: String?,
        name: String,
        type: AccountType,
        currency: String,
        initialBalance: Double,
        colorHex: String,
        iconName: String
    ) -> Unit,
    onToggleArchive: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AccountEntity?>(null) }

    if (showForm || editing != null) {
        var name by remember { mutableStateOf(editing?.name ?: "") }
        var type by remember { mutableStateOf(editing?.let { AccountType.safeValueOf(it.type) } ?: AccountType.CASH) }
        var currency by remember { mutableStateOf(editing?.currency ?: state.settings.primaryCurrency.code) }
        var balanceText by remember { mutableStateOf(editing?.initialBalance?.toString() ?: "0.0") }

        AlertDialog(
            onDismissRequest = { showForm = false; editing = null },
            title = { Text(strings.addAccount) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.account) }, singleLine = true)
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text(strings.initialBalance) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.displayKey) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SupportedCurrency.entries.forEach { c ->
                            FilterChip(selected = currency == c.code, onClick = { currency = c.code }, label = { Text(c.code) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val bal = balanceText.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank()) {
                        val icon = when (type) {
                            AccountType.CASH -> "payments"
                            AccountType.BANK -> "account_balance"
                            AccountType.MOBILE_BANKING -> "smartphone"
                            AccountType.SAVINGS -> "savings"
                            AccountType.CREDIT_CARD -> "credit_card"
                            AccountType.OTHER -> "category"
                        }
                        val color = when (type) {
                            AccountType.CASH -> "#16A879"
                            AccountType.BANK -> "#14243A"
                            AccountType.MOBILE_BANKING -> "#3B82F6"
                            AccountType.SAVINGS -> "#10B981"
                            AccountType.CREDIT_CARD -> "#8B5CF6"
                            AccountType.OTHER -> "#64748B"
                        }
                        onSaveAccount(editing?.id, name, type, currency, bal, color, icon)
                        showForm = false; editing = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showForm = false; editing = null }) { Text(strings.cancel) } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.walletsAccounts) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showForm = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = strings.addAccount)
                    }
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
            items(state.accounts, key = { it.id }) { acc ->
                val accTxs = state.transactions.filter { it.accountId == acc.id }
                val accIncome = accTxs.filter { it.type == TransactionType.INCOME.name }.sumOf { it.amount }
                val accExpense = accTxs.filter { it.type == TransactionType.EXPENSE.name }.sumOf { it.amount }
                Surface(
                    onClick = { editing = acc },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CategoryIconBadge(iconName = acc.iconName, colorHex = acc.colorHex, sizeDp = 46)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(acc.name, style = MaterialTheme.typography.titleMedium)
                                if (acc.archived) {
                                    Text("(${strings.archived})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                "${AccountType.safeValueOf(acc.type).displayKey} • +${CurrencyFormatter.formatCompact(accIncome, acc.currency)} / -${CurrencyFormatter.formatCompact(accExpense, acc.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                CurrencyFormatter.format(acc.currentBalance, acc.currency),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (acc.currentBalance >= 0) IncomeGreen else ExpenseCoral
                            )
                            IconButton(onClick = { onToggleArchive(acc.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Archive, contentDescription = strings.archive, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

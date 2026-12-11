package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    state: FinoraUiState,
    onEditTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<TransactionType?>(null) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var sortByAmount by remember { mutableStateOf(false) }
    var minAmountText by remember { mutableStateOf("") }
    var maxAmountText by remember { mutableStateOf("") }
    var showAdvancedFilters by remember { mutableStateOf(false) }

    var inspectedTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var confirmDeleteTx by remember { mutableStateOf<TransactionEntity?>(null) }

    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val filtered = remember(
        state.transactions, searchQuery, selectedType, selectedAccountId,
        selectedCategoryId, sortByAmount, minAmountText, maxAmountText
    ) {
        val minAmt = minAmountText.toDoubleOrNull()
        val maxAmt = maxAmountText.toDoubleOrNull()
        val q = searchQuery.trim().lowercase()

        val base = state.transactions.filter { tx ->
            (selectedType == null || tx.type == selectedType!!.name) &&
                (selectedAccountId == null || tx.accountId == selectedAccountId || tx.toAccountId == selectedAccountId) &&
                (selectedCategoryId == null || tx.categoryId == selectedCategoryId) &&
                (minAmt == null || tx.amount >= minAmt) &&
                (maxAmt == null || tx.amount <= maxAmt) &&
                (q.isEmpty() || tx.description.lowercase().contains(q) || (tx.notes?.lowercase()?.contains(q) == true))
        }

        if (sortByAmount) base.sortedByDescending { it.primaryAmount }
        else base.sortedByDescending { it.transactionDateEpoch }
    }

    if (showAdvancedFilters) {
        AlertDialog(
            onDismissRequest = { showAdvancedFilters = false },
            title = { Text(strings.all) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = minAmountText,
                        onValueChange = { minAmountText = it },
                        label = { Text("Min ${strings.amount}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = maxAmountText,
                        onValueChange = { maxAmountText = it },
                        label = { Text("Max ${strings.amount}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(strings.account, style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedAccountId == null,
                            onClick = { selectedAccountId = null },
                            label = { Text(strings.all) }
                        )
                        state.accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = if (selectedAccountId == acc.id) null else acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                    Text(strings.category, style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                            label = { Text(strings.all) }
                        )
                        state.categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdvancedFilters = false }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedAccountId = null
                    selectedCategoryId = null
                    minAmountText = ""
                    maxAmountText = ""
                    showAdvancedFilters = false
                }) { Text(strings.cancel) }
            }
        )
    }

    inspectedTx?.let { tx ->
        val cat = categoryMap[tx.categoryId]
        val acc = accountMap[tx.accountId]
        val toAcc = tx.toAccountId?.let { accountMap[it] }
        ModalBottomSheet(onDismissRequest = { inspectedTx = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CategoryIconBadge(
                        iconName = if (tx.type == TransactionType.TRANSFER.name) "swap_horiz" else (cat?.iconName ?: "receipt_long"),
                        colorHex = cat?.colorHex ?: "#14243A",
                        sizeDp = 48
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tx.description.ifBlank { cat?.name ?: tx.type },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = DateUtils.formatDateTime(tx.transactionDateEpoch),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = CurrencyFormatter.format(tx.amount, tx.currency),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = when (TransactionType.safeValueOf(tx.type)) {
                            TransactionType.INCOME -> IncomeGreen
                            TransactionType.EXPENSE -> ExpenseCoral
                            TransactionType.TRANSFER -> TransferBlue
                        }
                    )
                }

                HorizontalDivider()
                DetailLine(strings.account, acc?.name ?: "—")
                if (toAcc != null) DetailLine(strings.toAccount, toAcc.name)
                if (cat != null) DetailLine(strings.category, cat.name)
                DetailLine(strings.paymentMethod, tx.paymentMethod)
                if (!tx.notes.isNullOrBlank()) DetailLine(strings.notes, tx.notes)

                if (!tx.receiptUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(tx.receiptUri),
                        contentDescription = strings.attachReceipt,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            inspectedTx = null
                            confirmDeleteTx = tx
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ExpenseCoral),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.delete)
                    }
                    Button(
                        onClick = {
                            inspectedTx = null
                            onEditTransaction(tx)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.editTransaction)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    confirmDeleteTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTx = null },
            title = { Text(strings.confirmDelete) },
            text = { Text(strings.confirmDeleteDesc) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(tx.id)
                        confirmDeleteTx = null
                    }
                ) { Text(strings.delete, color = ExpenseCoral) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTx = null }) { Text(strings.cancel) }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(strings.navTransactions, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("${filtered.size} ${strings.navTransactions.lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = sortByAmount,
                        onClick = { sortByAmount = !sortByAmount },
                        label = { Text(if (sortByAmount) strings.sortHighest else strings.sortNewest) },
                        leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    IconButton(onClick = { showAdvancedFilters = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Filter")
                    }
                }
            }

            Text(
                text = "${filtered.size} ${strings.navTransactions.lowercase()}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transactions_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedType == null,
                    onClick = { selectedType = null },
                    label = { Text(strings.all) }
                )
                FilterChip(
                    selected = selectedType == TransactionType.INCOME,
                    onClick = { selectedType = TransactionType.INCOME },
                    label = { Text(strings.income) }
                )
                FilterChip(
                    selected = selectedType == TransactionType.EXPENSE,
                    onClick = { selectedType = TransactionType.EXPENSE },
                    label = { Text(strings.expense) }
                )
                FilterChip(
                    selected = selectedType == TransactionType.TRANSFER,
                    onClick = { selectedType = TransactionType.TRANSFER },
                    label = { Text(strings.transfer) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.SearchOff,
                    title = strings.noTransactions,
                    subtitle = strings.noTransactionsHint,
                    actionLabel = strings.addTransaction,
                    onAction = onAddClick
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        category = categoryMap[tx.categoryId],
                        account = accountMap[tx.accountId],
                        toAccount = tx.toAccountId?.let { accountMap[it] },
                        onClick = { inspectedTx = tx }
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.TransferBlue
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTransactionSheet(
    state: FinoraUiState,
    editingTx: TransactionEntity?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        type: TransactionType,
        amount: Double,
        currency: String,
        accountId: String,
        toAccountId: String?,
        categoryId: String,
        description: String,
        notes: String?,
        paymentMethod: String,
        receiptUri: String?,
        dateEpoch: Long
    ) -> Unit,
    onCreateCategory: (name: String, type: CategoryType) -> Unit
) {
    val strings = LocalAppStrings.current
    val activeAccounts = remember(state.accounts) { state.accounts.filter { !it.archived } }
    var txType by remember {
        mutableStateOf(editingTx?.let { TransactionType.safeValueOf(it.type) } ?: TransactionType.EXPENSE)
    }
    var amountText by remember { mutableStateOf(editingTx?.amount?.toString() ?: "") }
    var currency by remember { mutableStateOf(editingTx?.currency ?: state.settings.primaryCurrency.code) }
    var accountId by remember { mutableStateOf(editingTx?.accountId ?: activeAccounts.firstOrNull()?.id.orEmpty()) }
    var toAccountId by remember {
        mutableStateOf(editingTx?.toAccountId ?: activeAccounts.getOrNull(1)?.id ?: activeAccounts.firstOrNull()?.id.orEmpty())
    }

    val matchingCategories = remember(state.categories, txType) {
        val targetType = if (txType == TransactionType.INCOME) CategoryType.INCOME.name else CategoryType.EXPENSE.name
        state.categories.filter { it.type == targetType }
    }
    var categoryId by remember(matchingCategories) {
        mutableStateOf(
            editingTx?.categoryId?.takeIf { id -> matchingCategories.any { it.id == id } }
                ?: matchingCategories.firstOrNull()?.id.orEmpty()
        )
    }

    var description by remember { mutableStateOf(editingTx?.description ?: "") }
    var notes by remember { mutableStateOf(editingTx?.notes ?: "") }
    var paymentMethod by remember { mutableStateOf(editingTx?.paymentMethod ?: "Cash") }
    var receiptUri by remember { mutableStateOf(editingTx?.receiptUri) }
    var dateEpoch by remember { mutableStateOf(editingTx?.transactionDateEpoch ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) receiptUri = uri.toString()
    }

    if (showDatePicker) {
        val dpState = rememberDatePickerState(initialSelectedDateMillis = dateEpoch)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { dateEpoch = it }
                    showDatePicker = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) }
            }
        ) {
            DatePicker(state = dpState)
        }
    }

    if (showNewCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text(strings.addCategory) },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text(strings.category) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newCategoryName.isNotBlank()) {
                        onCreateCategory(
                            newCategoryName.trim(),
                            if (txType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
                        )
                        newCategoryName = ""
                        showNewCategoryDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingTx == null) strings.addTransaction else strings.editTransaction,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Type Selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val types = listOf(
                    Triple(TransactionType.EXPENSE, strings.expense, ExpenseCoral),
                    Triple(TransactionType.INCOME, strings.income, EmeraldGreen),
                    Triple(TransactionType.TRANSFER, strings.transfer, TransferBlue)
                )
                types.forEach { (type, label, tint) ->
                    val selected = txType == type
                    FilterChip(
                        selected = selected,
                        onClick = { txType = type },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tint.copy(alpha = 0.16f),
                            selectedLabelColor = tint
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_type_${type.name}")
                    )
                }
            }

            // Amount + Currency
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.amount) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("tx_amount_input")
                )
                var currencyMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(0.9f)) {
                    OutlinedButton(
                        onClick = { currencyMenu = true },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(currency, fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = currencyMenu, onDismissRequest = { currencyMenu = false }) {
                        SupportedCurrency.entries.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.code} (${c.symbol})") },
                                onClick = { currency = c.code; currencyMenu = false }
                            )
                        }
                    }
                }
            }

            val parsedAmount = amountText.toDoubleOrNull()
            if (parsedAmount != null && parsedAmount > 0 && currency != state.settings.primaryCurrency.code) {
                val converted = parsedAmount * SupportedCurrency.convertRate(currency, state.settings.primaryCurrency.code)
                Text(
                    text = "≈ ${CurrencyFormatter.format(converted, state.settings.primaryCurrency.code)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Account Selector
            Text(strings.account, style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activeAccounts.forEach { acc ->
                    FilterChip(
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }

            if (txType == TransactionType.TRANSFER) {
                Text(strings.toAccount, style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeAccounts.forEach { acc ->
                        FilterChip(
                            selected = toAccountId == acc.id,
                            onClick = { toAccountId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
            } else {
                // Category Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.category, style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { showNewCategoryDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(strings.addCategory)
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    matchingCategories.forEach { cat ->
                        FilterChip(
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }

            // Date & Payment Method
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DateUtils.formatDate(dateEpoch))
                }
                val methods = listOf("Cash", "Card", "Bank", "Mobile Wallet")
                var methodMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { methodMenu = true },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(paymentMethod)
                    }
                    DropdownMenu(expanded = methodMenu, onDismissRequest = { methodMenu = false }) {
                        methods.forEach { m ->
                            DropdownMenuItem(text = { Text(m) }, onClick = { paymentMethod = m; methodMenu = false })
                        }
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(strings.description) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_description_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(strings.notes) },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            // Zero-permission Photo Picker Receipt Attachment
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.attachReceipt)
                }
                if (!receiptUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(receiptUri),
                        contentDescription = strings.attachReceipt,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    TextButton(onClick = { receiptUri = null }) {
                        Text(strings.removeReceipt, color = ExpenseCoral)
                    }
                }
            }

            if (validationError != null) {
                Text(validationError!!, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    when {
                        amt == null || amt <= 0.0 -> validationError = "Enter a valid positive amount"
                        accountId.isBlank() -> validationError = "Select an account"
                        txType == TransactionType.TRANSFER && (toAccountId.isBlank() || toAccountId == accountId) ->
                            validationError = "Select a different destination account"
                        else -> {
                            onSave(
                                editingTx?.id,
                                txType,
                                amt,
                                currency,
                                accountId,
                                if (txType == TransactionType.TRANSFER) toAccountId else null,
                                categoryId,
                                description,
                                notes.ifBlank { null },
                                paymentMethod,
                                receiptUri,
                                dateEpoch
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("tx_save_button")
            ) {
                Text(strings.save, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.SupportedCurrency
import com.example.data.local.TransactionType
import com.example.ui.FinoraUiState
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MonoFontFamily
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.ExportManager
import com.example.util.LocalAppStrings
import com.example.util.ReportSummary

enum class ReportKind { MONTHLY, ANNUAL, INCOME_ONLY, EXPENSE_ONLY, CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsExportScreen(
    state: FinoraUiState,
    onBack: () -> Unit,
    onExportFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val primaryCurrency = state.settings.primaryCurrency.code
    var kind by remember { mutableStateOf(ReportKind.MONTHLY) }
    var customStart by remember { mutableStateOf(DateUtils.startOfMonth()) }
    var customEnd by remember { mutableStateOf(DateUtils.endOfToday()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val (startMs, endMs) = remember(kind, customStart, customEnd) {
        when (kind) {
            ReportKind.MONTHLY, ReportKind.INCOME_ONLY, ReportKind.EXPENSE_ONLY -> DateUtils.startOfMonth() to DateUtils.endOfMonth()
            ReportKind.ANNUAL -> DateUtils.startOfYear() to DateUtils.endOfYear()
            ReportKind.CUSTOM -> customStart to customEnd
        }
    }

    val txs = remember(state.transactions, kind, startMs, endMs) {
        state.transactions.filter { tx ->
            tx.transactionDateEpoch in startMs..endMs && when (kind) {
                ReportKind.INCOME_ONLY -> tx.type == TransactionType.INCOME.name
                ReportKind.EXPENSE_ONLY -> tx.type == TransactionType.EXPENSE.name
                else -> true
            }
        }
    }

    val totalIncome = remember(txs, primaryCurrency) {
        txs.filter { it.type == TransactionType.INCOME.name }
            .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
    }
    val totalExpense = remember(txs, primaryCurrency) {
        txs.filter { it.type == TransactionType.EXPENSE.name }
            .sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
    }
    val catTotals = remember(txs, categoryMap, primaryCurrency) {
        txs.filter { it.type != TransactionType.TRANSFER.name }
            .groupBy { categoryMap[it.categoryId]?.name ?: "Other" }
            .map { (name, list) ->
                name to list.sumOf { it.amount * SupportedCurrency.convertRate(it.currency, primaryCurrency) }
            }
            .sortedByDescending { it.second }
    }

    val reportTitle = when (kind) {
        ReportKind.MONTHLY -> strings.monthlyStatement
        ReportKind.ANNUAL -> strings.annualStatement
        ReportKind.INCOME_ONLY -> strings.incomeReport
        ReportKind.EXPENSE_ONLY -> strings.expenseReport
        ReportKind.CUSTOM -> strings.customRange
    }

    val summary = remember(reportTitle, startMs, endMs, primaryCurrency, totalIncome, totalExpense, txs, catTotals) {
        ReportSummary(
            title = reportTitle,
            periodLabel = "${DateUtils.formatDate(startMs)} - ${DateUtils.formatDate(endMs)}",
            currencyCode = primaryCurrency,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netBalance = totalIncome - totalExpense,
            transactions = txs,
            categoryTotals = catTotals
        )
    }

    if (showDatePicker) {
        val dp = rememberDateRangePickerState(customStart, customEnd)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dp.selectedStartDateMillis?.let { customStart = it }
                    dp.selectedEndDateMillis?.let { customEnd = it + 86_399_999L }
                    kind = ReportKind.CUSTOM
                    showDatePicker = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) } }
        ) { DateRangePicker(state = dp, modifier = Modifier.height(420.dp)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.reportsExport) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ReportKind.MONTHLY to strings.monthlyStatement,
                    ReportKind.ANNUAL to strings.annualStatement,
                    ReportKind.INCOME_ONLY to strings.incomeReport,
                    ReportKind.EXPENSE_ONLY to strings.expenseReport,
                    ReportKind.CUSTOM to strings.customRange
                ).forEach { (k, label) ->
                    FilterChip(
                        selected = kind == k,
                        onClick = { if (k == ReportKind.CUSTOM) showDatePicker = true else kind = k },
                        label = { Text(label) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(reportTitle, style = MaterialTheme.typography.titleLarge)
                    Text(summary.periodLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    ReportRow(strings.totalIncome, CurrencyFormatter.format(totalIncome, primaryCurrency), IncomeGreen)
                    ReportRow(strings.totalExpenses, CurrencyFormatter.format(totalExpense, primaryCurrency), ExpenseCoral)
                    ReportRow(strings.monthlySavings, CurrencyFormatter.format(totalIncome - totalExpense, primaryCurrency), MaterialTheme.colorScheme.onSurface)
                    ReportRow(strings.navTransactions, "${txs.size}", MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Button(
                onClick = {
                    runCatching {
                        val file = ExportManager.generatePdf(context, summary, accountMap, categoryMap)
                        ExportManager.shareFile(context, file, "application/pdf", strings.exportPdf)
                    }.onFailure { onExportFeedback(it.localizedMessage ?: "PDF export failed") }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("export_pdf_button")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.exportPdf)
            }

            FilledTonalButton(
                onClick = {
                    runCatching {
                        val file = ExportManager.generateXlsx(context, summary, accountMap, categoryMap)
                        ExportManager.shareFile(
                            context,
                            file,
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            strings.exportExcel
                        )
                    }.onFailure { onExportFeedback(it.localizedMessage ?: "Excel export failed") }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("export_xlsx_button")
            ) {
                Icon(Icons.Rounded.TableChart, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.exportExcel)
            }

            OutlinedButton(
                onClick = {
                    runCatching {
                        val file = ExportManager.generateCsv(context, summary, accountMap, categoryMap)
                        ExportManager.shareFile(context, file, "text/csv", strings.exportCsv)
                    }.onFailure { onExportFeedback(it.localizedMessage ?: "CSV export failed") }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("export_csv_button")
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.exportCsv)
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold, color = color)
    }
}

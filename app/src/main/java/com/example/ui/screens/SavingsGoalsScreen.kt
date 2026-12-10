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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ContributionType
import com.example.data.local.SavingsGoalEntity
import com.example.ui.FinoraUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.MonoFontFamily
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsGoalsScreen(
    state: FinoraUiState,
    onBack: () -> Unit,
    onSaveGoal: (String?, String, Double, String, Long, String?) -> Unit,
    onContribute: (String, String, Double, ContributionType, String?) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val activeAccounts = remember(state.accounts) { state.accounts.filter { !it.archived } }
    var showCreate by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<Pair<SavingsGoalEntity, ContributionType>?>(null) }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var targetText by remember { mutableStateOf("") }
        var targetDate by remember { mutableStateOf(System.currentTimeMillis() + 90L * 86_400_000L) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(strings.addGoal) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.description) }, singleLine = true)
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        label = { Text(strings.targetAmount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = targetText.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && t > 0.0) {
                        onSaveGoal(null, name, t, state.settings.primaryCurrency.code, targetDate, activeAccounts.firstOrNull()?.id)
                        showCreate = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(strings.cancel) } }
        )
    }

    contributeTarget?.let { (goal, type) ->
        var amtText by remember { mutableStateOf("") }
        var selectedAccId by remember { mutableStateOf(goal.sourceAccountId ?: activeAccounts.firstOrNull()?.id.orEmpty()) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            title = { Text(if (type == ContributionType.DEPOSIT) strings.addMoney else strings.withdrawMoney) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it },
                        label = { Text(strings.amount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeAccounts.forEach { acc ->
                            FilterChip(selected = selectedAccId == acc.id, onClick = { selectedAccId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amtText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0 && selectedAccId.isNotBlank()) {
                        onContribute(goal.id, selectedAccId, amt, type, note.ifBlank { null })
                        contributeTarget = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { contributeTarget = null }) { Text(strings.cancel) } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.savingsGoals) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { showCreate = true }) { Icon(Icons.Rounded.Add, contentDescription = strings.addGoal) }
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
            if (state.savingsGoals.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Savings,
                        title = strings.noGoals,
                        subtitle = strings.savingsProgress,
                        actionLabel = strings.addGoal,
                        onAction = { showCreate = true }
                    )
                }
            } else {
                items(state.savingsGoals, key = { it.id }) { goal ->
                    val ratio = (goal.currentAmount / goal.targetAmount).toFloat().coerceIn(0f, 1f)
                    val pct = (ratio * 100f).roundToInt()
                    val remaining = (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(goal.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${DateUtils.formatDate(goal.targetDateEpoch)} • $pct%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteGoal(goal.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = strings.delete)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = EmeraldGreen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${CurrencyFormatter.format(goal.currentAmount, goal.currency)} / ${CurrencyFormatter.format(goal.targetAmount, goal.currency)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (goal.completed) strings.completedLabel else "${strings.remaining}: ${CurrencyFormatter.format(remaining, goal.currency)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldGreen
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(
                                    onClick = { contributeTarget = goal to ContributionType.DEPOSIT },
                                    modifier = Modifier.weight(1f)
                                ) { Text(strings.addMoney) }
                                OutlinedButton(
                                    onClick = { contributeTarget = goal to ContributionType.WITHDRAWAL },
                                    modifier = Modifier.weight(1f)
                                ) { Text(strings.withdrawMoney) }
                            }
                        }
                    }
                }
            }
        }
    }
}

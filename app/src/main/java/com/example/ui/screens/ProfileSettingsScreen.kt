package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.*
import com.example.ui.FinoraUiState
import com.example.ui.components.SyncStatusBadge
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.ExpenseCoral
import com.example.util.DateUtils
import com.example.util.LocalAppStrings
import com.example.util.SecurityUtils

@Composable
fun ProfileSettingsScreen(
    state: FinoraUiState,
    displayName: String,
    email: String?,
    photoUrl: String?,
    onSyncNow: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetCurrency: (SupportedCurrency) -> Unit,
    onSetAppLock: (enabled: Boolean, pinHash: String?, biometric: Boolean?) -> Unit,
    onSetNotifications: (master: Boolean?, budget: Boolean?, recurring: Boolean?, debt: Boolean?) -> Unit,
    onDeleteAllData: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onSetNotifications(granted, null, null, null)
    }

    if (showPinSetupDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text(strings.setPin) },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pinInput = it },
                    label = { Text("4-digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pinInput.length == 4) {
                        onSetAppLock(true, SecurityUtils.hashPin(pinInput), state.settings.biometricEnabled)
                        showPinSetupDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteAccount) },
            text = { Text(strings.deleteAccountWarning) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteAllData()
                }) { Text(strings.delete, color = ExpenseCoral) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    showInfoDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { showInfoDialog = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = null }) { Text("OK") }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = strings.navProfile,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Profile Header Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(DeepNavy),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayName.take(1).uppercase().ifBlank { "F" },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName.ifBlank { "Finora User" }, style = MaterialTheme.typography.titleMedium)
                        if (!email.isNullOrBlank()) {
                            Text(email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Cloud Sync & Backup Card
        item {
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
                            Text("Cloud Backup & Sync", style = MaterialTheme.typography.titleSmall)
                            val lastSyncText = if (state.settings.lastSyncedAtEpoch > 0L) {
                                DateUtils.formatDateTime(state.settings.lastSyncedAtEpoch)
                            } else "Never"
                            Text(
                                lastSyncText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SyncStatusBadge(
                            syncHealth = state.syncHealth,
                            pendingCount = state.pendingSyncCount,
                            onClick = onSyncNow
                        )
                    }
                    Button(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_now_button")
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.syncNow)
                    }
                }
            }
        }

        // Financial Modules Links
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    SettingsNavRow(Icons.Rounded.AccountBalanceWallet, strings.walletsAccounts) { onNavigateRoute("accounts") }
                    SettingsNavRow(Icons.Rounded.Savings, strings.savingsGoals) { onNavigateRoute("savings") }
                    SettingsNavRow(Icons.Rounded.EventRepeat, strings.recurringPayments) { onNavigateRoute("recurring") }
                    SettingsNavRow(Icons.AutoMirrored.Rounded.CompareArrows, strings.debtsLoans) { onNavigateRoute("debts") }
                    SettingsNavRow(Icons.Rounded.PictureAsPdf, strings.reportsExport) { onNavigateRoute("reports") }
                    SettingsNavRow(Icons.Rounded.Category, strings.categories) { onNavigateRoute("categories") }
                }
            }
        }

        // Preferences: Currency, Language, Theme
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.primaryCurrency, style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SupportedCurrency.entries.forEach { c ->
                            FilterChip(
                                selected = state.settings.primaryCurrency == c,
                                onClick = { onSetCurrency(c) },
                                label = { Text("${c.code} (${c.symbol})") }
                            )
                        }
                    }

                    Text(strings.language, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = state.settings.language == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.testTag("settings_lang_${lang.code}")
                            )
                        }
                    }

                    Text(strings.theme, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.SYSTEM to strings.themeSystem,
                            ThemeMode.LIGHT to strings.themeLight,
                            ThemeMode.DARK to strings.themeDark
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = state.settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Security & Notifications
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow(
                        label = strings.appLock,
                        checked = state.settings.appLockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) showPinSetupDialog = true
                            else onSetAppLock(false, "", false)
                        }
                    )
                    if (state.settings.appLockEnabled) {
                        SwitchRow(
                            label = strings.biometricUnlock,
                            checked = state.settings.biometricEnabled,
                            onCheckedChange = { bio -> onSetAppLock(true, null, bio) }
                        )
                    }
                    HorizontalDivider()
                    SwitchRow(
                        label = strings.notifications,
                        checked = state.settings.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSetNotifications(enabled, null, null, null)
                            }
                        }
                    )
                    if (state.settings.notificationsEnabled) {
                        SwitchRow(strings.budgetAlerts, state.settings.budgetAlertsEnabled) {
                            onSetNotifications(null, it, null, null)
                        }
                        SwitchRow(strings.recurringAlerts, state.settings.recurringAlertsEnabled) {
                            onSetNotifications(null, null, it, null)
                        }
                        SwitchRow(strings.debtAlerts, state.settings.debtAlertsEnabled) {
                            onSetNotifications(null, null, null, it)
                        }
                    }
                }
            }
        }

        // About, Privacy, Delete Account, Logout
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    SettingsNavRow(Icons.Rounded.Info, strings.aboutApp) {
                        showInfoDialog = strings.aboutApp to "Finora v1.0.0\nTake Control of Your Money.\nOffline-first storage + Supabase Cloud Sync."
                    }
                    SettingsNavRow(Icons.Rounded.PrivacyTip, strings.privacyPolicy) {
                        showInfoDialog = strings.privacyPolicy to "All financial data is stored locally on this device and synced to Supabase under the authenticated user account."
                    }
                    SettingsNavRow(Icons.Rounded.Description, strings.termsConditions) {
                        showInfoDialog = strings.termsConditions to "Finora is a personal finance tracking tool. Exported statements and currency conversions are for personal reference."
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ExpenseCoral)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteAccount, color = ExpenseCoral)
                    }
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = DeepNavy, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.signOut)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, tint = EmeraldGreen)
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesManagerScreen(
    state: FinoraUiState,
    onBack: () -> Unit,
    onSaveCategory: (String?, String, CategoryType, String, String) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var showForm by remember { mutableStateOf(false) }

    if (showForm) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(CategoryType.EXPENSE) }
        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text(strings.addCategory) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.category) }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == CategoryType.EXPENSE, onClick = { type = CategoryType.EXPENSE }, label = { Text(strings.expense) })
                        FilterChip(selected = type == CategoryType.INCOME, onClick = { type = CategoryType.INCOME }, label = { Text(strings.income) })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        onSaveCategory(null, name, type, "category", if (type == CategoryType.INCOME) "#16A879" else "#E5484D")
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
                title = { Text(strings.categories) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { showForm = true }) { Icon(Icons.Rounded.Add, contentDescription = strings.addCategory) }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.categories.size, key = { state.categories[it].id }) { idx ->
                val cat = state.categories[idx]
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                            Text(cat.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!cat.defaultCategory) {
                            IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete)
                            }
                        }
                    }
                }
            }
        }
    }
}

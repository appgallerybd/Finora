package com.example

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.*
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.remote.SupabaseDatabaseClient
import com.example.data.remote.SupabaseSyncService
import com.example.data.remote.SupabaseAuthClient
import com.example.data.remote.FinoraSyncWorker
import com.example.data.repository.FinoraRepository
import com.example.ui.FinoraViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.components.FinoraLockScreen
import com.example.ui.screens.*
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.FinoraTheme
import com.example.util.LocalAppStrings
import com.example.util.stringsFor
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MainActivity : FragmentActivity() {
    private val oauthCallback = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        oauthCallback.value = intent?.data
        enableEdgeToEdge()
        setContent { FinoraAppRoot(oauthCallback) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        oauthCallback.value = intent.data
    }
}

@Composable
fun FinoraAppRoot(oauthCallback: StateFlow<Uri?>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember(context) { SupabaseAuthClient(context) }
    var currentUser by remember(context) { mutableStateOf(auth.currentUser()) }
    var authError by remember { mutableStateOf<String?>(null) }
    var oauthLoading by remember { mutableStateOf(false) }
    val callbackUri by oauthCallback.collectAsStateWithLifecycle()
    LaunchedEffect(callbackUri) {
        val uri = callbackUri ?: return@LaunchedEffect
        if (uri.scheme == "com.aistudio.finora.mzkvqr" && uri.host == "login-callback") {
            val code = uri.getQueryParameter("code")
            val providerError = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
            if (!providerError.isNullOrBlank()) {
                authError = providerError
            } else if (!code.isNullOrBlank()) {
                oauthLoading = true
                auth.exchangeGoogleOAuthCode(code)
                    .onSuccess { currentUser = it.user; authError = null }
                    .onFailure { authError = it.localizedMessage ?: "Google sign-in failed" }
                oauthLoading = false
            } else {
                authError = "Google sign-in সম্পন্ন হয়নি। আবার চেষ্টা করুন।"
            }
        }
        (oauthCallback as? MutableStateFlow<Uri?>)?.value = null
    }
    LaunchedEffect(auth) {
        if (auth.currentUser() != null) {
            auth.refreshSession().onSuccess { refreshed ->
                currentUser = refreshed?.user ?: auth.currentUser()
            }
            // A temporary network failure must not erase the locally cached login.
        }
    }
    val prefsRepo = remember(context) { UserPreferencesRepository(context) }
    val userSettings by prefsRepo.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
    val strings = remember(userSettings.language) { stringsFor(userSettings.language) }
    val darkTheme = when(userSettings.themeMode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    CompositionLocalProvider(LocalAppStrings provides strings) {
        FinoraTheme(darkTheme=darkTheme) {
            val user=currentUser
            if (user == null) {
                AuthScreen(
                    currentLanguage = userSettings.language,
                    onLanguageChange = { lang -> scope.launch { prefsRepo.setLanguage(lang) } },
                    loading = oauthLoading,
                    error = authError,
                    onGoogleSignIn = {
                        authError = null
                        oauthLoading = true
                        scope.launch {
                            auth.createGoogleOAuthUrl()
                                .onSuccess { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure { authError = it.localizedMessage ?: "Browser চালু করা যায়নি।" }
                                }
                                .onFailure { authError = it.localizedMessage ?: "Google sign-in শুরু করা যায়নি।" }
                            oauthLoading = false
                        }
                    }
                )
            } else {
                val uid=user.id
                key(uid) {
                    val vm: FinoraViewModel = viewModel(key=uid,factory=viewModelFactory {
                        initializer {
                            val app=checkNotNull(this[APPLICATION_KEY])
                            val db=FinoraDatabase.getInstance(app)
                            val sync=SupabaseSyncService(app, SupabaseDatabaseClient(auth))
                            val repo=FinoraRepository(context=app,dao=db.finoraDao(),syncService=sync,prefs=UserPreferencesRepository(app))
                            FinoraViewModel(repository=repo,currentUserId=uid,displayName=user.displayName ?: user.email ?: "Finora User",email=user.email,photoUrl=null)
                        }
                    })
                    LaunchedEffect(uid) {
                        FinoraSyncWorker.schedulePeriodic(context, uid)
                        FinoraSyncWorker.enqueueNow(context, uid)
                    }
                    FinoraMainScaffold(viewModel=vm,onSignOut={
                        scope.launch {
                            FinoraSyncWorker.cancel(context, uid)
                            auth.signOut()
                            currentUser=null
                        }
                    })
                }
            }
        }
    }
}

@Composable
private fun FinoraMainScaffold(viewModel: FinoraViewModel, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Retry pending Room changes automatically when connectivity returns.
    val connectivityManager = remember(context) {
        context.getSystemService(ConnectivityManager::class.java)
    }
    DisposableEffect(viewModel, connectivityManager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModel.syncNow()
            }
        }
        runCatching { connectivityManager.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }

    var unlockedInSession by remember { mutableStateOf(false) }
    val needsLock = state.settings.appLockEnabled && state.settings.pinHash.isNotBlank() && !unlockedInSession

    if (needsLock) {
        FinoraLockScreen(
            expectedPinHash = state.settings.pinHash,
            biometricEnabled = state.settings.biometricEnabled,
            onUnlocked = { unlockedInSession = true }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "dashboard"

    var showTransactionSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.bannerMessage) {
        val msg = state.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val mainTabs = listOf("dashboard", "transactions", "analytics", "budgets", "profile")
    val showBottomBar = currentRoute in mainTabs

    if (showTransactionSheet) {
        AddEditTransactionSheet(
            state = state,
            editingTx = editingTransaction,
            onDismiss = {
                showTransactionSheet = false
                editingTransaction = null
            },
            onSave = { existingId, type, amt, curr, accId, toAccId, catId, desc, notes, method, receipt, dateEpoch ->
                viewModel.saveTransaction(existingId, type, amt, curr, accId, toAccId, catId, desc, notes, method, receipt, dateEpoch)
                showTransactionSheet = false
                editingTransaction = null
            },
            onCreateCategory = { name, catType ->
                viewModel.saveCategory(
                    existingId = null,
                    name = name,
                    type = catType,
                    iconName = "category",
                    colorHex = if (catType == CategoryType.INCOME) "#16A879" else "#E5484D"
                )
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        floatingActionButton = {
            if (showBottomBar) {
                FloatingActionButton(
                    onClick = {
                        editingTransaction = null
                        showTransactionSheet = true
                    },
                    shape = CircleShape,
                    containerColor = EmeraldGreen,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("fab_add_transaction")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = strings.addTransaction)
                }
            }
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    windowInsets = WindowInsets.navigationBars,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 8.dp
                ) {
                    val items = listOf(
                        Triple("dashboard", strings.navHome, Icons.Rounded.Home),
                        Triple("transactions", strings.navTransactions, Icons.AutoMirrored.Rounded.ReceiptLong),
                        Triple("analytics", strings.navAnalytics, Icons.Rounded.BarChart),
                        Triple("budgets", strings.navBudgets, Icons.Rounded.PieChart),
                        Triple("profile", strings.navProfile, Icons.Rounded.Person)
                    )
                    items.forEach { (route, label, icon) ->
                        val selected = currentRoute == route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(route) {
                                        popUpTo("dashboard") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    icon,
                                    contentDescription = label,
                                    modifier = Modifier.size(if (selected) 23.dp else 21.dp)
                                )
                            },
                            label = {
                                Text(
                                    label,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("nav_$route")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable("dashboard") {
                DashboardScreen(
                    state = state,
                    displayName = viewModel.displayName,
                    onSyncClick = { viewModel.syncNow() },
                    onOpenTransaction = { tx ->
                        editingTransaction = tx
                        showTransactionSheet = true
                    },
                    onNavigateRoute = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    },
                    onAddTransactionClick = {
                        editingTransaction = null
                        showTransactionSheet = true
                    }
                )
            }
            composable("transactions") {
                TransactionsScreen(
                    state = state,
                    onEditTransaction = { tx ->
                        editingTransaction = tx
                        showTransactionSheet = true
                    },
                    onDeleteTransaction = { id -> viewModel.deleteTransaction(id) },
                    onAddClick = {
                        editingTransaction = null
                        showTransactionSheet = true
                    }
                )
            }
            composable("analytics") {
                AnalyticsScreen(state = state)
            }
            composable("budgets") {
                BudgetsScreen(
                    state = state,
                    onSaveBudget = { id, name, catId, limit, curr, period, start, end, a75, a90, a100, custom ->
                        viewModel.saveBudget(id, name, catId, limit, curr, period, start, end, a75, a90, a100, custom)
                    },
                    onDeleteBudget = { id -> viewModel.deleteBudget(id) }
                )
            }
            composable("profile") {
                ProfileSettingsScreen(
                    state = state,
                    displayName = viewModel.displayName,
                    email = viewModel.email,
                    photoUrl = viewModel.photoUrl,
                    onSyncNow = { viewModel.syncNow() },
                    onNavigateRoute = { route -> navController.navigate(route) { launchSingleTop = true } },
                    onSetLanguage = { viewModel.setLanguage(it) },
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetCurrency = { viewModel.setPrimaryCurrency(it) },
                    onSetAppLock = { enabled, pinHash, bio ->
                        viewModel.setAppLock(enabled, pinHash, bio)
                        if (enabled) unlockedInSession = true
                    },
                    onSetNotifications = { m, b, r, d -> viewModel.setNotificationSettings(m, b, r, d) },
                    onDeleteAllData = {
                        viewModel.deleteAllData {
                            onSignOut()
                        }
                    },
                    onSignOut = {
                        onSignOut()
                    }
                )
            }
            composable("accounts") {
                AccountsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSaveAccount = { id, name, type, curr, bal, color, icon ->
                        viewModel.saveAccount(id, name, type, curr, bal, color, icon)
                    },
                    onToggleArchive = { viewModel.toggleArchiveAccount(it) }
                )
            }
            composable("savings") {
                SavingsGoalsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSaveGoal = { id, name, target, curr, date, accId ->
                        viewModel.saveSavingsGoal(id, name, target, curr, date, accId)
                    },
                    onContribute = { goalId, accId, amt, type, note ->
                        viewModel.contributeToGoal(goalId, accId, amt, type, note)
                    },
                    onDeleteGoal = { viewModel.deleteGoal(it) }
                )
            }
            composable("recurring") {
                RecurringScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSaveRule = { id, title, type, amt, curr, accId, catId, freq, days, start, end, rem, active ->
                        viewModel.saveRecurringRule(id, title, type, amt, curr, accId, catId, freq, days, start, end, rem, active)
                    },
                    onToggleActive = { viewModel.toggleRecurringActive(it) },
                    onDeleteRule = { viewModel.deleteRecurringRule(it) },
                    onProcessDueNow = { viewModel.processDueRecurringNow() }
                )
            }
            composable("debts") {
                DebtsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSaveDebt = { id, person, type, total, curr, accId, due, note, rem ->
                        viewModel.saveDebt(id, person, type, total, curr, accId, due, note, rem)
                    },
                    onRecordPayment = { debtId, accId, amt, note ->
                        viewModel.recordDebtPayment(debtId, accId, amt, note)
                    },
                    onDeleteDebt = { viewModel.deleteDebt(it) }
                )
            }
            composable("reports") {
                ReportsExportScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onExportFeedback = { viewModel.showBanner(it) }
                )
            }
            composable("categories") {
                CategoriesManagerScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSaveCategory = { id, name, type, icon, color ->
                        viewModel.saveCategory(id, name, type, icon, color)
                    },
                    onDeleteCategory = { viewModel.deleteCategory(it) }
                )
            }
        }
    }
}

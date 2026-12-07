package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.cloud.FamilyLiveSyncRepository
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.authStateFlow
import com.example.data.cloud.getExpensesFirebaseAuth
import com.example.data.cloud.getExpensesFirestore
import com.example.data.cloud.getWealthFirebaseAuth
import com.example.data.cloud.getWealthFirestore
import com.example.data.local.AppDatabase
import com.example.data.preferences.AppFontOption
import com.example.data.preferences.ThemeMode
import com.example.data.security.BiometricAuthHelper
import com.example.data.security.BiometricAuthResult
import com.example.domain.FinanceCalculators
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.CreatorAttributionFooter
import com.example.ui.screens.*
import com.example.ui.theme.DhanVaultTheme
import com.example.ui.viewmodel.DhanVaultViewModel
import com.example.ui.viewmodel.FamilyLiveSyncViewModel
import com.example.ui.viewmodel.WealthCloudVaultViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class MainTab(
    val labelRes: Int,
    val subtitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LEDGER(R.string.tab_ledger, "All Balances, Net Worth & Analytics", Icons.Rounded.Home, Icons.Outlined.Home),
    EXPENSES(R.string.tab_expenses, "Daily, Monthly, Budgets & Bills", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    WEALTH(R.string.tab_wealth, "Banks, Property, Lockers, PF & Loans", Icons.Rounded.AccountBalance, Icons.Outlined.AccountBalance),
    SALARY(R.string.tab_salary, "Self & Family Salary, DA & Misc", Icons.Rounded.Payments, Icons.Outlined.Payments),
    VAULT(R.string.tab_vault, "Insurance, Tax, SIP/FIRE, RD & EMI", Icons.Rounded.Widgets, Icons.Outlined.Widgets),
    SETTINGS(R.string.tab_settings, "Currency, Themes & Drive Backup", Icons.Rounded.Tune, Icons.Outlined.Tune)
}

class MainActivity : FragmentActivity() {
    companion object {
        const val ACTION_QUICK_EXPENSES = "com.example.ACTION_QUICK_EXPENSES"
    }

    private var launchQuickExpenseSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.action == ACTION_QUICK_EXPENSES) {
            launchQuickExpenseSignal++
        }
        setContent {
            val viewModel: DhanVaultViewModel = viewModel()
            DhanVaultApp(
                activity = this,
                viewModel = viewModel,
                quickExpenseLaunchSignal = launchQuickExpenseSignal
            )
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_QUICK_EXPENSES) {
            launchQuickExpenseSignal++
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DhanVaultApp(
    activity: FragmentActivity,
    viewModel: DhanVaultViewModel,
    quickExpenseLaunchSignal: Int = 0
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val isQuickExpenseMode by viewModel.isQuickExpenseMode.collectAsStateWithLifecycle()
    val lockoutUntilMillis by viewModel.pinLockoutUntilMillis.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Dual Simultaneous Firebase Auth Sessions:
    //  1) expensesAuth (Default FirebaseApp) -> Account #1: Expenses & Family Multi-Device Live Sync
    //  2) wealthAuth (Secondary FirebaseApp) -> Account #2: Private Wealth, Salary, Policies, Banks & Assets
    val expensesAuth = remember { getExpensesFirebaseAuth() }
    val wealthAuth = remember(activity) { getWealthFirebaseAuth(activity) }
    val firebaseUser by expensesAuth.authStateFlow().collectAsStateWithLifecycle(initialValue = expensesAuth.currentUser)
    val wealthUser by wealthAuth.authStateFlow().collectAsStateWithLifecycle(initialValue = wealthAuth.currentUser)
    val credentialManager = remember(activity) { CredentialManager.create(activity) }
    val authScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (expensesAuth.currentUser == null && wealthAuth.currentUser == null) {
            attemptAutoSignIn(
                context = activity,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = authScope,
                targetAuth = expensesAuth
            )
        }
    }

    // Account #1 ViewModel: Auth-gated live Firestore Expenses & Family sync (keyed by expenses uid)
    var activeLiveSyncVm by remember { mutableStateOf<FamilyLiveSyncViewModel?>(null) }
    val signedInUser = firebaseUser
    if (signedInUser != null) {
        key("exp_${signedInUser.uid}") {
            val scopedLiveVm: FamilyLiveSyncViewModel = viewModel(
                key = "exp_${signedInUser.uid}",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val firestore = getExpensesFirestore(app)
                        FamilyLiveSyncViewModel(
                            appContext = app,
                            repo = FamilyLiveSyncRepository(firestore, getExpensesFirebaseAuth()),
                            localDb = AppDatabase.getInstance(app),
                            currentUserId = signedInUser.uid,
                            currentUserEmail = signedInUser.email.orEmpty(),
                            initialDisplayName = signedInUser.displayName ?: "Family Member",
                            getLocalDeviceMemberLabel = {
                                viewModel.preferences.value.deviceExpenseMemberLabel
                                    .takeIf { it.isNotBlank() && it != "All" }
                                    ?: viewModel.preferences.value.activeFamilyMember.takeIf { it != "All" }
                                    ?: "Self"
                            },
                            getWealthOwnerEmail = { viewModel.preferences.value.wealthOwnerEmail },
                            getFamilyExpenseEmail = { viewModel.preferences.value.familyExpenseEmail },
                            isAutoFetchCloudEnabled = { viewModel.preferences.value.autoFetchCloudBackup },
                            isAutoFetchExpensesEnabled = { viewModel.preferences.value.autoFetchExpensesSync },
                            isFamilyMemberRestricted = { viewModel.preferences.value.isFamilyMemberRestrictedMode },
                            getLastCloudBackupMillis = { viewModel.preferences.value.lastCloudBackupMillis },
                            onCloudBackupMetadataSynced = { updatedMs, sizeBytes, email ->
                                viewModel.recordCloudBackupMetadata(updatedMs, sizeBytes, email)
                            },
                            onMemberDiscovered = { member -> viewModel.addCustomFamilyMember(member) },
                            onStatusNotice = { msg -> viewModel.showMessage(msg) },
                            onWidgetRefresh = { com.example.widget.QuickExpenseWidgetProvider.refreshAll(app) }
                        )
                    }
                }
            )
            DisposableEffect(scopedLiveVm) {
                activeLiveSyncVm = scopedLiveVm
                viewModel.onLiveSyncTransactionSaved = { tx -> scopedLiveVm.pushLocalTransaction(tx) }
                viewModel.onLiveSyncTransactionDeleted = { tx -> scopedLiveVm.pushLocalDelete(tx) }
                onDispose {
                    viewModel.onLiveSyncTransactionSaved = null
                    viewModel.onLiveSyncTransactionDeleted = null
                    if (activeLiveSyncVm === scopedLiveVm) {
                        activeLiveSyncVm = null
                    }
                }
            }
        }
    } else {
        DisposableEffect(Unit) {
            activeLiveSyncVm = null
            viewModel.onLiveSyncTransactionSaved = null
            viewModel.onLiveSyncTransactionDeleted = null
            onDispose {}
        }
    }

    // Account #2 ViewModel: Auth-gated Private Wealth, Salary & Policies Cloud Vault (keyed by wealth uid)
    var activeWealthCloudVm by remember { mutableStateOf<WealthCloudVaultViewModel?>(null) }
    val signedInWealthUser = wealthUser
    if (signedInWealthUser != null) {
        key("wealth_${signedInWealthUser.uid}") {
            val scopedWealthVm: WealthCloudVaultViewModel = viewModel(
                key = "wealth_${signedInWealthUser.uid}",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val wealthFirestore = getWealthFirestore(app)
                        val wAuth = getWealthFirebaseAuth(app)
                        WealthCloudVaultViewModel(
                            appContext = app,
                            repo = FamilyLiveSyncRepository(wealthFirestore, wAuth),
                            localDb = AppDatabase.getInstance(app),
                            wealthUserId = signedInWealthUser.uid,
                            wealthUserEmail = signedInWealthUser.email.orEmpty(),
                            isAutoFetchCloudEnabled = { viewModel.preferences.value.autoFetchCloudBackup },
                            isFamilyMemberRestricted = { viewModel.preferences.value.isFamilyMemberRestrictedMode },
                            getLastCloudBackupMillis = { viewModel.preferences.value.lastCloudBackupMillis },
                            onCloudBackupMetadataSynced = { updatedMs, sizeBytes, email ->
                                viewModel.recordCloudBackupMetadata(updatedMs, sizeBytes, email)
                            },
                            onStatusNotice = { msg -> viewModel.showMessage(msg) },
                            onWidgetRefresh = { com.example.widget.QuickExpenseWidgetProvider.refreshAll(app) }
                        )
                    }
                }
            )
            DisposableEffect(scopedWealthVm) {
                activeWealthCloudVm = scopedWealthVm
                onDispose {
                    if (activeWealthCloudVm === scopedWealthVm) {
                        activeWealthCloudVm = null
                    }
                }
            }
        }
    } else {
        DisposableEffect(Unit) {
            activeWealthCloudVm = null
            onDispose {}
        }
    }

    val liveSyncUi = activeLiveSyncVm?.uiState?.collectAsStateWithLifecycle()?.value
    val wealthCloudUi = activeWealthCloudVm?.uiState?.collectAsStateWithLifecycle()?.value
    val isTopBarSyncBusy = liveSyncUi?.isBusy == true || wealthCloudUi?.isBusy == true
    val isAnyCloudAccountLinked = firebaseUser != null || wealthUser != null

    LaunchedEffect(quickExpenseLaunchSignal) {
        if (quickExpenseLaunchSignal > 0 && prefs.quickExpenseBypassEnabled && !isUnlocked) {
            viewModel.enterQuickExpenseMode()
        }
    }

    var biometricCapability by remember(activity) {
        mutableStateOf(BiometricAuthHelper.checkCapability(activity))
    }
    var promptTriggerKey by remember { mutableIntStateOf(0) }
    var biometricErrorMessage by remember { mutableStateOf<String?>(null) }
    var forceShowPinEntry by remember { mutableStateOf(false) }

    // Re-lock on backgrounding per auto-lock timeout & refresh biometric enrollment on resume
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppBackgrounded()
                }
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    val refreshed = BiometricAuthHelper.checkCapability(activity)
                    val newlyReady = !biometricCapability.canAuthenticateWithSystem &&
                        refreshed.canAuthenticateWithSystem
                    biometricCapability = refreshed
                    if (newlyReady && !viewModel.isUnlocked.value) {
                        biometricErrorMessage = null
                        promptTriggerKey++
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Trigger BiometricPrompt automatically whenever the dashboard transitions to locked
    LaunchedEffect(isUnlocked) {
        if (!isUnlocked) {
            biometricErrorMessage = null
            forceShowPinEntry = false
            promptTriggerKey++
        }
    }

    fun launchBiometricGatePrompt() {
        biometricErrorMessage = null
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = "Unlock Wealth Manager",
            subtitle = "Authenticate to view your sensitive financial balances",
            description = "Use Fingerprint, Face, or Device Lock to access your financial dashboard.",
            allowDeviceCredential = !prefs.hasVaultPin,
            negativeButtonText = "Use Vault PIN"
        ) { result ->
            when (result) {
                is BiometricAuthResult.Success -> {
                    biometricErrorMessage = null
                    forceShowPinEntry = false
                    viewModel.unlockWithBiometric()
                }
                is BiometricAuthResult.UseFallbackPin -> {
                    biometricErrorMessage = null
                    forceShowPinEntry = true
                }
                is BiometricAuthResult.Cancelled -> {
                    biometricErrorMessage = "Authentication cancelled. Tap unlock to verify your identity."
                }
                is BiometricAuthResult.FailedAttempt -> {
                    biometricErrorMessage = result.message
                }
                is BiometricAuthResult.Lockout -> {
                    biometricErrorMessage = result.message
                    if (prefs.hasVaultPin) forceShowPinEntry = true
                }
                is BiometricAuthResult.Error -> {
                    biometricErrorMessage = result.message
                }
            }
        }
    }

    fun openSystemBiometricSettings() {
        runCatching {
            activity.startActivity(BiometricAuthHelper.buildEnrollBiometricsIntent())
        }.onFailure {
            runCatching {
                activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            }.onFailure {
                viewModel.showMessage("Open Android Settings → Security to enroll biometrics.")
            }
        }
    }

    // Synchronize active currency immediately before composing screens
    FinanceCalculators.setCurrency(prefs.currencyCode)

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val leftDrawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var showQuickControls by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    fun confirmSensitiveAction(reason: String, onConfirmed: () -> Unit) {
        if (prefs.biometricForSensitiveActions && biometricCapability.canAuthenticateWithSystem) {
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = "Verify Sensitive Action",
                subtitle = reason,
                onSuccess = onConfirmed,
                onError = { msg -> viewModel.showMessage(msg) }
            )
        } else {
            onConfirmed()
        }
    }

    val allDrawerTabs = remember(
        prefs.enableHomeTab,
        prefs.enableWealthTab,
        prefs.enableSalaryModule,
        prefs.enableToolsTab,
        prefs.enableInsuranceVault,
        prefs.enableCalculators
    ) {
        buildList {
            if (prefs.enableHomeTab) add(MainTab.LEDGER)
            add(MainTab.EXPENSES)
            if (prefs.enableWealthTab) add(MainTab.WEALTH)
            if (prefs.enableSalaryModule) add(MainTab.SALARY)
            if (prefs.enableToolsTab && (prefs.enableInsuranceVault || prefs.enableCalculators)) add(MainTab.VAULT)
            add(MainTab.SETTINGS)
        }
    }
    val defaultMainTab = remember(allDrawerTabs) {
        allDrawerTabs.firstOrNull { it != MainTab.SETTINGS } ?: MainTab.EXPENSES
    }
    // Keep Bottom Navigation Bar clean with max 5 primary tabs; in Expenses-Only Mode show [Expenses | Settings] so users can easily re-enable tabs
    val bottomBarTabs = remember(allDrawerTabs) {
        val primary = allDrawerTabs.filter { it != MainTab.SETTINGS }
        if (primary.size <= 1) allDrawerTabs else primary.take(5)
    }

    var currentTab by remember {
        mutableStateOf(
            runCatching { MainTab.valueOf(prefs.lastMainTab) }
                .getOrDefault(defaultMainTab)
                .let { if (it in allDrawerTabs) it else defaultMainTab }
        )
    }
    var settingsStartTab by remember { mutableIntStateOf(prefs.lastSettingsTab) }
    var showQuickAddTx by remember { mutableStateOf(false) }

    LaunchedEffect(quickExpenseLaunchSignal, isUnlocked) {
        if (quickExpenseLaunchSignal > 0 && isUnlocked) {
            currentTab = MainTab.EXPENSES
        }
    }

    LaunchedEffect(currentTab) {
        if (prefs.lastMainTab != currentTab.name) {
            viewModel.setLastMainTab(currentTab.name)
        }
    }

    BackHandler(enabled = isUnlocked && (leftDrawerState.isOpen || showQuickControls || currentTab != defaultMainTab)) {
        when {
            leftDrawerState.isOpen -> scope.launch { leftDrawerState.close() }
            showQuickControls -> showQuickControls = false
            currentTab != defaultMainTab -> currentTab = defaultMainTab
        }
    }

    LaunchedEffect(allDrawerTabs) {
        if (currentTab !in allDrawerTabs) currentTab = defaultMainTab
    }

    LaunchedEffect(prefs.enableQuickTools, isUnlocked) {
        if (!prefs.enableQuickTools || !isUnlocked) {
            showQuickControls = false
        }
    }

    DhanVaultTheme(
        themeMode = prefs.themeMode,
        accentColor = Color(prefs.accentColorArgb),
        fontOption = prefs.fontOption
    ) {
        // Fail-closed authentication gate: sensitive financial dashboard & balances are never mounted while locked
        if (prefs.isDashboardAuthRequired && !isUnlocked) {
            if (isQuickExpenseMode && prefs.quickExpenseBypassEnabled) {
                BackHandler { viewModel.exitQuickExpenseMode() }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(
                                    onClick = { viewModel.exitQuickExpenseMode() },
                                    modifier = Modifier.testTag("quick_expense_back_to_lock_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = stringResource(R.string.lock_dashboard_desc)
                                    )
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = stringResource(R.string.quick_open_expenses_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (prefs.allowMemberSwitchInQuickExpenses) {
                                            "Locked Mode • Balances Hidden • ${prefs.activeFamilyMember}"
                                        } else {
                                            "Locked Mode • Balances Hidden"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            actions = {
                                if (activeLiveSyncVm != null) {
                                    IconButton(
                                        onClick = { activeLiveSyncVm?.syncExpensesNow() },
                                        enabled = !isTopBarSyncBusy,
                                        modifier = Modifier.testTag("quick_expense_sync_btn")
                                    ) {
                                        if (liveSyncUi?.isBusy == true) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = "Auto-sync expenses",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.exitQuickExpenseMode() },
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .testTag("unlock_full_app_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.unlock_full_app),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(modifier = Modifier.fillMaxSize().widthIn(max = 860.dp)) {
                            key(prefs.currencyCode) {
                                ExpensesScreen(
                                    viewModel = viewModel,
                                    onOpenFullAddDialog = {
                                        viewModel.showMessage("Use quick expense bar or unlock full app for ledger tools.")
                                    },
                                    isQuickAccessOnly = true,
                                    firebaseUser = firebaseUser,
                                    liveSyncViewModel = activeLiveSyncVm
                                )
                            }
                        }
                    }
                }
                return@DhanVaultTheme
            }

            PinLockScreen(
                capability = biometricCapability,
                biometricGateEnabled = prefs.isBiometricGateEnabled,
                hasVaultPin = prefs.hasVaultPin,
                quickExpenseEnabled = prefs.quickExpenseBypassEnabled,
                promptTriggerKey = promptTriggerKey,
                biometricErrorMessage = biometricErrorMessage,
                forceShowPinEntry = forceShowPinEntry,
                lockoutUntilMillis = lockoutUntilMillis,
                onBiometricUnlockClick = { launchBiometricGatePrompt() },
                onEnrollBiometricsClick = { openSystemBiometricSettings() },
                onQuickOpenExpensesClick = { viewModel.enterQuickExpenseMode() },
                onAutoVerifyPin = { pin -> viewModel.tryAutoVerifyPin(pin) },
                onVerifyPin = { pin -> viewModel.verifyPin(pin) },
                onCreateQuickVaultPin = { pin -> viewModel.setupQuickVaultPin(pin) }
            )
            return@DhanVaultTheme
        }

        // Top-Left Primary Navigation Drawer
        ModalNavigationDrawer(
            drawerState = leftDrawerState,
            gesturesEnabled = !showQuickControls,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.widthIn(min = 285.dp, max = 320.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Brand header
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2
                                        )
                                        Text(
                                            text = "Profile: ${prefs.activeProfile} • ${prefs.fontOption.displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Navigation",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )

                            allDrawerTabs.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationDrawerItem(
                                    label = {
                                        Column {
                                            Text(stringResource(tab.labelRes), fontWeight = FontWeight.SemiBold)
                                            Text(
                                                tab.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    selected = selected,
                                    onClick = {
                                        if (tab == MainTab.SETTINGS) settingsStartTab = prefs.lastSettingsTab
                                        currentTab = tab
                                        scope.launch { leftDrawerState.close() }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = null
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        CreatorAttributionFooter()
                    }
                }
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 700.dp

                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                topBar = {
                                    TopAppBar(
                                        navigationIcon = {
                                            IconButton(
                                                onClick = { scope.launch { leftDrawerState.open() } },
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .testTag("open_left_drawer_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Menu,
                                                    contentDescription = stringResource(R.string.open_left_drawer_desc),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        },
                                        title = {
                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary)
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.app_name),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = buildString {
                                                        append(stringResource(currentTab.labelRes))
                                                        if (prefs.activeProfile != "All") append(" • ${prefs.activeProfile}")
                                                        append(" • ${FinanceCalculators.activeCurrencyCode}")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        actions = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier.padding(end = 4.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { showGlobalSearch = true },
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .testTag("global_search_btn")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Search,
                                                        contentDescription = "Global search",
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (activeLiveSyncVm == null && activeWealthCloudVm == null) {
                                                            settingsStartTab = 1
                                                            currentTab = MainTab.SETTINGS
                                                            viewModel.showMessage("Sign in to your Expenses or Wealth Google Account to auto-sync.")
                                                        } else {
                                                            activeLiveSyncVm?.syncExpensesNow()
                                                            if (activeWealthCloudVm != null && !prefs.isFamilyMemberRestrictedMode) {
                                                                activeWealthCloudVm?.syncWealthNow()
                                                            }
                                                        }
                                                    },
                                                    enabled = !isTopBarSyncBusy,
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .testTag("topbar_auto_sync_btn")
                                                ) {
                                                    if (isTopBarSyncBusy) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Sync,
                                                            contentDescription = "Auto-sync expenses and vault",
                                                            tint = if (isAnyCloudAccountLinked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { viewModel.togglePrivacyMode() },
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .testTag("privacy_eye_btn")
                                                ) {
                                                    Icon(
                                                        imageVector = if (prefs.isPrivacyMasked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = stringResource(R.string.privacy_toggle_desc),
                                                        tint = if (prefs.isPrivacyMasked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                if (prefs.enableQuickTools) {
                                                    IconButton(
                                                        onClick = { showQuickControls = true },
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .testTag("open_right_drawer_btn")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DashboardCustomize,
                                                            contentDescription = stringResource(R.string.open_right_drawer_desc),
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                } else if (prefs.isDashboardAuthRequired) {
                                                    IconButton(
                                                        onClick = { viewModel.lockNow() },
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .testTag("lock_dashboard_btn")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Lock,
                                                            contentDescription = stringResource(R.string.lock_dashboard_desc),
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        )
                                    )
                                },
                                floatingActionButton = {
                                    if (currentTab == MainTab.LEDGER) {
                                        FloatingActionButton(
                                            onClick = { showQuickAddTx = true },
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.testTag("fab_add_tx")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_transaction_desc))
                                        }
                                    }
                                },
                                bottomBar = {
                                    if (!useRail) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            NavigationBar(
                                                containerColor = MaterialTheme.colorScheme.surface,
                                                tonalElevation = 0.dp
                                            ) {
                                                bottomBarTabs.forEach { tab ->
                                                    val selected = currentTab == tab
                                                    NavigationBarItem(
                                                        selected = selected,
                                                        onClick = { currentTab = tab },
                                                        icon = {
                                                            Icon(
                                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                                contentDescription = stringResource(tab.labelRes)
                                                            )
                                                        },
                                                        label = {
                                                            Text(
                                                                text = stringResource(tab.labelRes),
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                maxLines = 1
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (useRail) {
                                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                            allDrawerTabs.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = {
                                                        if (tab == MainTab.SETTINGS) settingsStartTab = prefs.lastSettingsTab
                                                        currentTab = tab
                                                    },
                                                    icon = {
                                                        Icon(
                                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = stringResource(tab.labelRes)
                                                        )
                                                    },
                                                    label = { Text(stringResource(tab.labelRes)) }
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize().widthIn(max = 860.dp)) {
                                            key(prefs.currencyCode) {
                                                when (currentTab) {
                                                    MainTab.LEDGER -> LedgerScreen(
                                                        viewModel = viewModel,
                                                        onOpenAddTransaction = { showQuickAddTx = true },
                                                        showAddSheetExternal = showQuickAddTx,
                                                        onDismissAddSheetExternal = { showQuickAddTx = false }
                                                    )
                                                    MainTab.EXPENSES -> ExpensesScreen(
                                                        viewModel = viewModel,
                                                        onOpenFullAddDialog = {
                                                            if (MainTab.LEDGER in allDrawerTabs) {
                                                                currentTab = MainTab.LEDGER
                                                                showQuickAddTx = true
                                                            } else {
                                                                viewModel.showMessage("Use Quick Entry above to add expenses.")
                                                            }
                                                        },
                                                        firebaseUser = firebaseUser,
                                                        liveSyncViewModel = activeLiveSyncVm
                                                    )
                                                    MainTab.WEALTH -> WealthScreen(
                                                        viewModel = viewModel,
                                                        onConfirmSensitiveAction = ::confirmSensitiveAction
                                                    )
                                                    MainTab.SALARY -> SalaryScreen(viewModel = viewModel)
                                                    MainTab.VAULT -> VaultScreen(
                                                        viewModel = viewModel,
                                                        onConfirmSensitiveAction = ::confirmSensitiveAction
                                                    )
                                                    MainTab.SETTINGS -> SettingsScreen(
                                                        viewModel = viewModel,
                                                        initialTabIndex = settingsStartTab,
                                                        expensesUser = firebaseUser,
                                                        wealthUser = wealthUser,
                                                        liveSyncViewModel = activeLiveSyncVm,
                                                        wealthCloudViewModel = activeWealthCloudVm,
                                                        biometricCapability = biometricCapability,
                                                        onConfirmWithBiometric = { reason, onConfirmed ->
                                                            if (biometricCapability.canAuthenticateWithSystem) {
                                                                BiometricAuthHelper.authenticate(
                                                                    activity = activity,
                                                                    title = "Confirm Identity",
                                                                    subtitle = reason,
                                                                    onSuccess = onConfirmed,
                                                                    onError = { msg -> viewModel.showMessage(msg) }
                                                                )
                                                            } else {
                                                                onConfirmed()
                                                            }
                                                        },
                                                        onConfirmSensitiveAction = ::confirmSensitiveAction,
                                                        onOpenBiometricSettings = { openSystemBiometricSettings() },
                                                        onNavigateToWealth = {
                                                            if (MainTab.WEALTH in allDrawerTabs) {
                                                                currentTab = MainTab.WEALTH
                                                            } else {
                                                                viewModel.showMessage("Wealth tab is currently hidden (Expenses-Only / Family mode).")
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                }

                if (showGlobalSearch) {
                    GlobalSearchDialog(
                        viewModel = viewModel,
                        onNavigateToTab = { tabName ->
                            runCatching { MainTab.valueOf(tabName) }.getOrNull()?.let { target ->
                                if (target in allDrawerTabs) currentTab = target
                            }
                        },
                        onDismiss = { showGlobalSearch = false }
                    )
                }

                // Deterministic Right-Side Quick Controls Overlay (never auto-opens on launch/unlock)
                AnimatedVisibility(
                    visible = showQuickControls && prefs.enableQuickTools,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showQuickControls = false }
                    )
                }

                AnimatedVisibility(
                    visible = showQuickControls && prefs.enableQuickTools,
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(min = 285.dp, max = 320.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {},
                        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        shadowElevation = 12.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Quick Controls",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = { showQuickControls = false }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close quick drawer")
                                }
                            }

                            // Quick Actions
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Quick Actions", style = MaterialTheme.typography.labelLarge)
                                    Button(
                                        onClick = {
                                            currentTab = MainTab.EXPENSES
                                            showQuickControls = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Quick Log Expense")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            settingsStartTab = 1
                                            currentTab = MainTab.SETTINGS
                                            showQuickControls = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Google Cloud Backup & Sync")
                                    }
                                    if (prefs.isDashboardAuthRequired) {
                                        OutlinedButton(
                                            onClick = {
                                                showQuickControls = false
                                                viewModel.lockNow()
                                            },
                                            modifier = Modifier.fillMaxWidth().testTag("quick_controls_lock_btn"),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Lock Dashboard Now")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.syncLiveCryptoPrices()
                                            showQuickControls = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sync Live Crypto Prices")
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Privacy Hide (${FinanceCalculators.activeCurrencySymbol} •••••)", style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = prefs.isPrivacyMasked,
                                            onCheckedChange = { viewModel.togglePrivacyMode() }
                                        )
                                    }
                                }
                            }

                            // Quick Currency Setting
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val curOpt = FinanceCalculators.activeCurrencyOption(prefs.currencyCode)
                                Text("Currency (${curOpt.displayLabel})", style = MaterialTheme.typography.labelLarge)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(FinanceCalculators.supportedCurrencies) { opt ->
                                        FilterChip(
                                            selected = prefs.currencyCode.equals(opt.code, ignoreCase = true),
                                            onClick = { viewModel.setCurrencyCode(opt.code) },
                                            label = { Text("${opt.symbol} ${opt.code}", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            // Theme Mode Tabs
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
                                CleanTabStrip(
                                    tabs = listOf("Light", "Dark", "AMOLED"),
                                    selectedIndex = ThemeMode.entries.indexOf(prefs.themeMode).coerceAtLeast(0),
                                    onSelect = { viewModel.setThemeMode(ThemeMode.entries[it]) },
                                    scrollable = false
                                )
                            }

                            // Font Selector
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Font Family", style = MaterialTheme.typography.labelLarge)
                                AppFontOption.entries.forEach { font ->
                                    val selected = prefs.fontOption == font
                                    NavigationDrawerItem(
                                        label = { Text(font.displayName, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                                        selected = selected,
                                        onClick = { viewModel.setFontOption(font) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Outlined.FontDownload,
                                                contentDescription = null
                                            )
                                        },
                                        modifier = Modifier.height(44.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }

                            // Profile Filter
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Profile Filter", style = MaterialTheme.typography.labelLarge)
                                CleanTabStrip(
                                    tabs = FinanceCalculators.profiles,
                                    selectedIndex = FinanceCalculators.profiles.indexOf(prefs.activeProfile).coerceAtLeast(0),
                                    onSelect = { viewModel.setActiveProfile(FinanceCalculators.profiles[it]) },
                                    scrollable = true
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

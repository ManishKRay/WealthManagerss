package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.getExpensesFirebaseAuth
import com.example.data.cloud.getWealthFirebaseAuth
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.cloud.signOutGoogle
import com.example.data.preferences.AppFontOption
import com.example.data.preferences.ThemeMode
import com.example.data.security.BiometricCapability
import com.example.data.security.BiometricCapabilityStatus
import com.example.domain.FinanceCalculators
import com.example.notifications.OfflineReminderScheduler
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.HsvColorWheelPicker
import com.example.ui.components.StatusPill
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.fontFamilyFor
import com.example.ui.viewmodel.DhanVaultViewModel
import com.example.ui.viewmodel.FamilyLiveSyncViewModel
import com.example.ui.viewmodel.WealthCloudVaultViewModel
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.*

private enum class SettingsTab(val label: String) {
    QUICK_SETTINGS("Quick Settings"),
    BACKUP("Backup & Export"),
    APPEARANCE("Theme & Fonts"),
    DATA_MANAGEMENT("Data Management"),
    SECURITY("Profile & Lock"),
    MODULES("Modules")
}

@Composable
fun SettingsScreen(
    viewModel: DhanVaultViewModel,
    initialTabIndex: Int = 0,
    expensesUser: FirebaseUser? = null,
    wealthUser: FirebaseUser? = null,
    liveSyncViewModel: FamilyLiveSyncViewModel? = null,
    wealthCloudViewModel: WealthCloudVaultViewModel? = null,
    biometricCapability: BiometricCapability = BiometricCapability(
        BiometricCapabilityStatus.HARDWARE_UNAVAILABLE,
        "Checking..."
    ),
    onConfirmWithBiometric: (reason: String, onConfirmed: () -> Unit) -> Unit = { _, onConfirmed -> onConfirmed() },
    onConfirmSensitiveAction: (reason: String, onConfirmed: () -> Unit) -> Unit = onConfirmWithBiometric,
    onOpenBiometricSettings: () -> Unit = {},
    onNavigateToWealth: () -> Unit = {}
) {
    val context = LocalContext.current
    val authScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val expensesAuth = remember { getExpensesFirebaseAuth() }
    val wealthAuth = remember(context) { getWealthFirebaseAuth(context) }
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val rawTxCount by viewModel.rawTransactions.collectAsStateWithLifecycle()
    val rawAccountsCount by viewModel.rawBankAccounts.collectAsStateWithLifecycle()
    val rawInvCount by viewModel.rawInvestments.collectAsStateWithLifecycle()
    val rawLoansCount by viewModel.rawLoans.collectAsStateWithLifecycle()
    val budgetsCount by viewModel.budgets.collectAsStateWithLifecycle()
    val customCategoryConfigs by viewModel.customCategoryConfigs.collectAsStateWithLifecycle()
    val liveSyncState = liveSyncViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val wealthCloudState = wealthCloudViewModel?.uiState?.collectAsStateWithLifecycle()?.value

    var activeTab by remember {
        mutableStateOf(SettingsTab.entries.getOrElse(initialTabIndex) { SettingsTab.QUICK_SETTINGS })
    }
    LaunchedEffect(initialTabIndex) {
        activeTab = SettingsTab.entries.getOrElse(initialTabIndex) { SettingsTab.QUICK_SETTINGS }
    }
    LaunchedEffect(activeTab) {
        val idx = SettingsTab.entries.indexOf(activeTab).coerceAtLeast(0)
        if (prefs.lastSettingsTab != idx) {
            viewModel.setLastSettingsTab(idx)
        }
    }
    var isExpensesAuthLoading by remember { mutableStateOf(false) }
    var isWealthAuthLoading by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showFiscalYearDialog by remember { mutableStateOf(false) }
    var showProfilesAccountsDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportFullExcelSheetToUri(uri)
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setOfflineRemindersEnabled(true)
        } else {
            viewModel.showMessage("Notification permission denied. Enable notifications in Android Settings.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
    ) {
        // Clean Tab Bar inside Settings (Quick Settings is now Tab 0; Backup & Export stays Tab 1)
        item {
            CleanTabStrip(
                tabs = SettingsTab.entries.map { it.label },
                selectedIndex = SettingsTab.entries.indexOf(activeTab).coerceAtLeast(0),
                onSelect = { activeTab = SettingsTab.entries[it] },
                scrollable = true
            )
        }

        when (activeTab) {
            SettingsTab.QUICK_SETTINGS -> {
                item {
                    val activeCurrency = FinanceCalculators.activeCurrencyOption(prefs.currencyCode)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Quick Settings",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showCurrencyDialog = true }
                                    .padding(vertical = 4.dp)
                                    .testTag("quick_setting_currency_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Currency", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${activeCurrency.displayLabel} (${activeCurrency.symbol})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { showCurrencyDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("${activeCurrency.symbol} ${activeCurrency.code}")
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(FinanceCalculators.supportedCurrencies.take(6)) { opt ->
                                    FilterChip(
                                        selected = prefs.currencyCode.equals(opt.code, ignoreCase = true),
                                        onClick = { viewModel.setCurrencyCode(opt.code) },
                                        label = { Text("${opt.symbol} ${opt.code}", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeTab = SettingsTab.SECURITY }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Biometric Dashboard Lock", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (prefs.isDashboardAuthRequired) {
                                            "Active • ${biometricCapability.statusLabel}"
                                        } else {
                                            "Off • Tap to enable biometric protection"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = prefs.isBiometricGateEnabled,
                                    onCheckedChange = { want ->
                                        if (want) {
                                            viewModel.setBiometricEnabled(true)
                                        } else {
                                            onConfirmWithBiometric("Verify your identity to disable Biometric Dashboard Lock") {
                                                viewModel.setBiometricEnabled(false)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_biometric_lock_switch")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingSwitchRow(
                                title = "Quick Controls",
                                subtitle = "Enable or disable the top-right Quick Controls drawer",
                                checked = prefs.enableQuickTools,
                                onCheckedChange = { viewModel.setModuleToggle("quick_tools", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingSwitchRow(
                                title = "Auto-Fetch Expenses Backup",
                                subtitle = "Automatically sync & fetch latest expense edits from your Expenses Google Account",
                                checked = prefs.autoFetchExpensesSync,
                                onCheckedChange = { enabled ->
                                    viewModel.setAutoFetchExpensesSync(enabled)
                                    if (enabled) liveSyncViewModel?.syncExpensesNow()
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingSwitchRow(
                                title = "Quick Privacy Hide Mode",
                                subtitle = "Mask all amounts as ${FinanceCalculators.activeCurrencySymbol} ••••• across the app",
                                checked = prefs.isPrivacyMasked,
                                onCheckedChange = { viewModel.togglePrivacyMode() }
                            )
                        }
                    }
                }
            }

            SettingsTab.APPEARANCE -> {
                // Font Family Selector (Inter, Roboto, Open Sans, DM Sans, Lato)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Typography & Font Family", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Choose your preferred clean font with aligned tabular financial numerals.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CleanTabStrip(
                                tabs = AppFontOption.entries.map { it.displayName },
                                selectedIndex = AppFontOption.entries.indexOf(prefs.fontOption).coerceAtLeast(0),
                                onSelect = { viewModel.setFontOption(AppFontOption.entries[it]) },
                                scrollable = true
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${prefs.fontOption.displayName} Preview",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${FinanceCalculators.formatInr(1245890.50, false, true)} • Wealth Manager",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = fontFamilyFor(prefs.fontOption)
                                        ),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Custom Theme & HSV Color Studio
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Custom Theme & HSV Color Studio", style = MaterialTheme.typography.titleMedium)
                            CleanTabStrip(
                                tabs = listOf("Light", "Dark", "AMOLED"),
                                selectedIndex = ThemeMode.entries.indexOf(prefs.themeMode).coerceAtLeast(0),
                                onSelect = { viewModel.setThemeMode(ThemeMode.entries[it]) },
                                scrollable = false
                            )
                            HsvColorWheelPicker(
                                selectedColor = Color(prefs.accentColorArgb),
                                onColorSelected = { viewModel.setAccentColor(it.toArgb()) }
                            )
                        }
                    }
                }
            }

            SettingsTab.BACKUP -> {
                // 1. Two Separate Google Account Logins (Account #1 Expenses + Account #2 Wealth/Salary/Policies) & Save as Excel
                item {
                    CloudBackupAndExcelCard(
                        prefs = prefs,
                        expensesUser = expensesUser,
                        wealthUser = wealthUser,
                        liveSyncState = liveSyncState,
                        wealthCloudState = wealthCloudState,
                        isExpensesAuthLoading = isExpensesAuthLoading,
                        isWealthAuthLoading = isWealthAuthLoading,
                        onChooseOrSwitchExpensesAccount = {
                            isExpensesAuthLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isExpensesAuthLoading = false
                                    expensesAuth.currentUser?.email?.let { email ->
                                        viewModel.setFamilyExpenseEmail(email)
                                    }
                                    viewModel.showMessage("Expenses Google Account signed in (Account #1).")
                                },
                                onAuthError = { err ->
                                    isExpensesAuthLoading = false
                                    viewModel.showMessage(err)
                                },
                                scope = authScope,
                                onAuthCancelled = { isExpensesAuthLoading = false },
                                targetAuth = expensesAuth
                            )
                        },
                        onSignOutExpensesAccount = {
                            signOutGoogle(
                                credentialManager = credentialManager,
                                scope = authScope,
                                onBeforeSignOut = { liveSyncViewModel?.detachListenersForSignOut() },
                                onSignOutComplete = { viewModel.showMessage("Signed out of Expenses Google Account.") },
                                targetAuth = expensesAuth
                            )
                        },
                        onToggleExpensesAutoFetch = { enabled ->
                            viewModel.setAutoFetchExpensesSync(enabled)
                            if (enabled) liveSyncViewModel?.syncExpensesNow()
                        },
                        onExpensesSyncNow = {
                            liveSyncViewModel?.syncExpensesNow()
                                ?: viewModel.showMessage("Sign in to Account #1 (Expenses) above first.")
                        },
                        onChooseOrSwitchWealthAccount = {
                            if (prefs.isFamilyMemberRestrictedMode) {
                                viewModel.showMessage("Wealth, Salary & Policies login is locked in Family Member Mode.")
                            } else {
                                isWealthAuthLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isWealthAuthLoading = false
                                        wealthAuth.currentUser?.email?.let { email ->
                                            viewModel.setWealthOwnerEmail(email)
                                        }
                                        viewModel.showMessage("Wealth, Salary & Policies Google Account signed in (Account #2).")
                                    },
                                    onAuthError = { err ->
                                        isWealthAuthLoading = false
                                        viewModel.showMessage(err)
                                    },
                                    scope = authScope,
                                    onAuthCancelled = { isWealthAuthLoading = false },
                                    targetAuth = wealthAuth
                                )
                            }
                        },
                        onSignOutWealthAccount = {
                            signOutGoogle(
                                credentialManager = credentialManager,
                                scope = authScope,
                                onBeforeSignOut = { wealthCloudViewModel?.detachListenersForSignOut() },
                                onSignOutComplete = { viewModel.showMessage("Signed out of Wealth, Salary & Policies Account.") },
                                targetAuth = wealthAuth
                            )
                        },
                        onToggleAutoFetch = { enabled -> viewModel.setAutoFetchCloudBackup(enabled) },
                        onCloudBackupNow = {
                            wealthCloudViewModel?.backupWealthToCloudNow()
                                ?: viewModel.showMessage("Sign in to Account #2 (Wealth, Salary & Policies) above first.")
                        },
                        onCloudRestoreLatestNow = {
                            if (prefs.isFamilyMemberRestrictedMode) {
                                viewModel.showMessage("Restore is locked in Family Member Mode.")
                            } else {
                                onConfirmSensitiveAction("Verify identity before fetching & restoring Wealth, Salary & Policy backup") {
                                    wealthCloudViewModel?.restoreLatestWealthFromCloudNow()
                                        ?: viewModel.showMessage("Sign in to Account #2 (Wealth, Salary & Policies) above first.")
                                }
                            }
                        },
                        onSaveAsExcel = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            runCatching {
                                exportExcelLauncher.launch("WealthManager_Excel_$stamp.csv")
                            }.onFailure { viewModel.showMessage("File export picker unavailable.") }
                        }
                    )
                }
            }

            SettingsTab.DATA_MANAGEMENT -> {
                dataManagementTabItems(
                    prefs = prefs,
                    accountsCount = rawAccountsCount.size,
                    customCategoriesCount = customCategoryConfigs.size,
                    onToggleCarryForward = { viewModel.setCarryForwardBalanceEnabled(it) },
                    onRecalculateCarryForward = { viewModel.recalculateCarryForward() },
                    onToggleUseFiscalYear = { viewModel.setUseFiscalYearByDefault(it) },
                    onOpenFiscalYearDialog = { showFiscalYearDialog = true },
                    onOpenProfilesAndAccountsDialog = { showProfilesAccountsDialog = true },
                    onOpenCategoriesDialog = { showCategoriesDialog = true },
                    onToggleFamilyMemberRestricted = { wantRestricted ->
                        if (wantRestricted) {
                            if (wealthUser != null) {
                                signOutGoogle(
                                    credentialManager = credentialManager,
                                    scope = authScope,
                                    onBeforeSignOut = { wealthCloudViewModel?.detachListenersForSignOut() },
                                    targetAuth = wealthAuth
                                )
                            }
                            viewModel.setFamilyMemberRestrictedMode(true)
                        } else {
                            onConfirmWithBiometric("Verify Wealth Owner identity to unlock Reset & Wealth permissions") {
                                viewModel.setFamilyMemberRestrictedMode(false)
                            }
                        }
                    },
                    onSetupFamilyMemberPhone = {
                        if (wealthUser != null) {
                            signOutGoogle(
                                credentialManager = credentialManager,
                                scope = authScope,
                                onBeforeSignOut = { wealthCloudViewModel?.detachListenersForSignOut() },
                                targetAuth = wealthAuth
                            )
                        }
                        viewModel.setFamilyMemberRestrictedMode(enabled = true, alsoExpensesOnly = true)
                    }
                )
            }

            SettingsTab.SECURITY -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Profiles, Family Filter & Security", style = MaterialTheme.typography.titleMedium)
                            Text("Active Profile", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            CleanTabStrip(
                                tabs = FinanceCalculators.profiles,
                                selectedIndex = FinanceCalculators.profiles.indexOf(prefs.activeProfile).coerceAtLeast(0),
                                onSelect = { viewModel.setActiveProfile(FinanceCalculators.profiles[it]) },
                                scrollable = false
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Family Member Filter", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(
                                    onClick = { showAddMemberDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("settings_add_family_member_btn")
                                ) {
                                    Icon(Icons.Rounded.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Manage Members", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            val allFamilyMembers = remember(prefs.customFamilyMembersCsv) {
                                FinanceCalculators.parseFamilyMembers(prefs.customFamilyMembersCsv, includeAll = true)
                            }
                            CleanTabStrip(
                                tabs = allFamilyMembers,
                                selectedIndex = allFamilyMembers.indexOfFirst { it.equals(prefs.activeFamilyMember, ignoreCase = true) }.coerceAtLeast(0),
                                onSelect = { viewModel.setActiveFamilyMember(allFamilyMembers[it]) },
                                scrollable = true
                            )
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Biometric Dashboard Gate", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        biometricCapability.statusLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (biometricCapability.canAuthenticateWithSystem) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = if (prefs.isBiometricGateEnabled) "Protected" else "Off",
                                    color = if (prefs.isBiometricGateEnabled) GainGreen else LossRed
                                )
                            }
                            SettingSwitchRow(
                                title = "Require Biometric / Device Lock",
                                subtitle = "Gate financial dashboard & sensitive balances behind Android BiometricPrompt",
                                checked = prefs.isBiometricGateEnabled,
                                onCheckedChange = { want ->
                                    if (want) {
                                        viewModel.setBiometricEnabled(true)
                                    } else {
                                        onConfirmWithBiometric("Verify your identity to disable Biometric Dashboard Lock") {
                                            viewModel.setBiometricEnabled(false)
                                        }
                                    }
                                }
                            )
                            if (!biometricCapability.canAuthenticateWithSystem) {
                                OutlinedButton(
                                    onClick = onOpenBiometricSettings,
                                    modifier = Modifier.fillMaxWidth().testTag("settings_enroll_biometrics_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Enroll Biometrics / Screen Lock")
                                }
                            }
                            if (prefs.isDashboardAuthRequired) {
                                SettingSwitchRow(
                                    title = "Quick Open Expenses Without Unlock",
                                    subtitle = "Allow logging expenses from lock screen or widget while keeping bank balances hidden",
                                    checked = prefs.quickExpenseBypassEnabled,
                                    onCheckedChange = { viewModel.setQuickExpenseBypassEnabled(it) }
                                )
                                SettingSwitchRow(
                                    title = "Allow Wife / Husband / Member Switch in Quick Expenses",
                                    subtitle = "Let family members switch or add a member right inside Expenses-only quick access",
                                    checked = prefs.allowMemberSwitchInQuickExpenses,
                                    onCheckedChange = { viewModel.setModuleToggle("quick_expense_member_switch", it) }
                                )
                                Text(
                                    "Auto-Lock After Leaving App",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val timeoutOptions = listOf(0 to "Immediate", 30 to "30s", 60 to "1 min", 300 to "5 min")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(timeoutOptions) { (sec, label) ->
                                        FilterChip(
                                            selected = prefs.autoLockTimeoutSeconds == sec,
                                            onClick = { viewModel.setAutoLockTimeoutSeconds(sec) },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }
                            SettingSwitchRow(
                                title = "Biometric Check for Sensitive Actions",
                                subtitle = "Prompt biometric before exporting CA Tax/Wealth PDFs, revealing masked document IDs, or pulling sync",
                                checked = prefs.biometricForSensitiveActions,
                                onCheckedChange = { viewModel.setBiometricForSensitiveActions(it) }
                            )
                            HorizontalDivider()
                            SettingSwitchRow(
                                title = "Offline Bill, EMI & Policy Reminders",
                                subtitle = "100% offline local notifications for upcoming bills, credit cards, loans, policies & warranties",
                                checked = prefs.offlineRemindersEnabled,
                                onCheckedChange = { want ->
                                    if (want && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !OfflineReminderScheduler.hasNotificationPermission(context)
                                    ) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.setOfflineRemindersEnabled(want)
                                    }
                                }
                            )
                            if (prefs.offlineRemindersEnabled) {
                                OutlinedButton(
                                    onClick = { viewModel.runOfflineReminderCheckNow() },
                                    modifier = Modifier.fillMaxWidth().testTag("test_offline_reminder_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Check Upcoming Bills & Send Reminder Now")
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Backup Vault PIN & Decoy Lock", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (prefs.hasVaultPin) "Enabled — Auto-opens app immediately when PIN matches" else "Optional — add a local PIN fallback or decoy vault",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { showPinSetupDialog = true },
                                    modifier = Modifier.testTag("manage_vault_pin_btn")
                                ) {
                                    Text(if (prefs.hasVaultPin) "Manage" else "Set PIN")
                                }
                            }
                            HorizontalDivider()
                            val sqliteSizeKb = remember(
                                rawTxCount.size,
                                rawAccountsCount.size,
                                rawInvCount.size,
                                rawLoansCount.size,
                                budgetsCount.size
                            ) { viewModel.getSqliteDatabaseSizeKb() }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Storage,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Local SQLite Database (Room)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        StatusPill(text = "${sqliteSizeKb} KB", color = GainGreen)
                                    }
                                    Text(
                                        text = "Offline on-device storage • ${rawAccountsCount.size} accounts, ${rawTxCount.size} transactions, ${rawInvCount.size} investments, ${budgetsCount.size} budgets, ${rawLoansCount.size} loans",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            SettingSwitchRow(
                                title = "Quick Privacy Hide Mode",
                                subtitle = "Mask all amounts as ${FinanceCalculators.activeCurrencySymbol} ••••• across the app",
                                checked = prefs.isPrivacyMasked,
                                onCheckedChange = { viewModel.togglePrivacyMode() }
                            )
                            SettingSwitchRow(
                                title = "Indian Fiscal Year (Apr–Mar)",
                                subtitle = "Use April–March financial year grouping",
                                checked = prefs.isFiscalYearAprMar,
                                onCheckedChange = { viewModel.setFiscalYearMode(it) }
                            )
                        }
                    }
                }
            }

            SettingsTab.MODULES -> {
                item {
                    val isExpensesOnly = !prefs.enableHomeTab && !prefs.enableWealthTab &&
                        !prefs.enableSalaryModule && !prefs.enableToolsTab
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isExpensesOnly) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isExpensesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text("Expenses-Only Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "One-tap clean mode for anyone who only wants daily expense tracking (hides Home, Wealth, Salary & Tools tabs; Settings stays available).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isExpensesOnly,
                                    onCheckedChange = { viewModel.setExpensesOnlyMode(it) },
                                    modifier = Modifier.testTag("expenses_only_mode_switch")
                                )
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Enable / Disable Main Tabs", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Customize your navigation bar. Expenses and Settings always stay accessible.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            SettingSwitchRow("Home Tab (Dashboard)", "Net worth overview, ledger & analytics", prefs.enableHomeTab) {
                                viewModel.setModuleToggle("home_tab", it)
                            }
                            SettingSwitchRow("Wealth Tab", "Banks, investments, loans, forecast & capital gains", prefs.enableWealthTab) {
                                viewModel.setModuleToggle("wealth_tab", it)
                            }
                            SettingSwitchRow("Salary Tab", "Self & family salary slips, DA & arrears", prefs.enableSalaryModule) {
                                viewModel.setModuleToggle("salary", it)
                            }
                            SettingSwitchRow("Tools Tab", "Insurance, Tax Pack, Goals, Assets & Calculators", prefs.enableToolsTab) {
                                viewModel.setModuleToggle("tools_tab", it)
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text("Feature Modules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                            SettingSwitchRow("Quick Controls", "Enable or disable the top-right Quick Controls button & drawer", prefs.enableQuickTools) {
                                viewModel.setModuleToggle("quick_tools", it)
                            }
                            SettingSwitchRow("Past-Expense Auto-Suggestions", "Suggest category & amount from past notes", prefs.enableAutoSuggestions) {
                                viewModel.setModuleToggle("auto_suggestions", it)
                            }
                            SettingSwitchRow("Live Crypto, Stock & MF Sync", "Fetch real-time Crypto, NSE/BSE Stock & AMFI MF quotes", prefs.enableLiveApiSync) {
                                viewModel.setModuleToggle("live_api", it)
                            }
                            SettingSwitchRow("Insurance Vault", "Health, Term Life & Vehicle policy manager", prefs.enableInsuranceVault) {
                                viewModel.setModuleToggle("insurance", it)
                            }
                            SettingSwitchRow("Financial Calculators", "SI/CI, Tax Pack, Retirement & EMI suite", prefs.enableCalculators) {
                                viewModel.setModuleToggle("calculators", it)
                            }

                            if (!prefs.isFamilyMemberRestrictedMode) {
                                OutlinedButton(
                                    onClick = { viewModel.clearSuggestionHistory() },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Clear Past-Expense Suggestion History")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            currentlyEnabled = prefs.isAppLockEnabled,
            onSave = { en, p, d ->
                viewModel.saveAppLockConfig(en, p, d)
                showPinSetupDialog = false
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }

    if (showAddMemberDialog) {
        val managedMembers = remember(prefs.customFamilyMembersCsv) {
            FinanceCalculators.parseFamilyMembers(prefs.customFamilyMembersCsv, includeAll = false)
        }
        FamilyMembersManagerDialog(
            members = managedMembers,
            transactions = rawTxCount,
            onAddMember = { viewModel.addCustomFamilyMember(it) },
            onRenameMember = { oldName, newName -> viewModel.renameCustomFamilyMember(oldName, newName) },
            onDeleteMember = { viewModel.deleteCustomFamilyMember(it) },
            onDismiss = { showAddMemberDialog = false }
        )
    }

    if (showCurrencyDialog) {
        FullBoxThemedDialog(
            title = "Select Currency",
            subtitle = "Applied immediately across all balances, expenses, and reports",
            onDismiss = { showCurrencyDialog = false },
            confirmLabel = "Done",
            onConfirm = { showCurrencyDialog = false }
        ) {
            FinanceCalculators.supportedCurrencies.forEach { opt ->
                val selected = prefs.currencyCode.equals(opt.code, ignoreCase = true)
                Surface(
                    onClick = {
                        viewModel.setCurrencyCode(opt.code)
                        showCurrencyDialog = false
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(opt.displayLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Symbol: ${opt.symbol}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    if (showFiscalYearDialog) {
        FiscalYearPickerDialog(
            isAprMar = prefs.isFiscalYearAprMar,
            onSelectAprMar = { viewModel.setFiscalYearMode(it) },
            onDismiss = { showFiscalYearDialog = false }
        )
    }

    if (showProfilesAccountsDialog) {
        ProfilesAndAccountsQuickDialog(
            prefs = prefs,
            accountsCount = rawAccountsCount.size,
            onSelectProfile = { viewModel.setActiveProfile(it) },
            onSelectDeviceMember = { viewModel.setDeviceExpenseMemberLabel(it) },
            onOpenWealthAccounts = onNavigateToWealth,
            onManageFamilyMembers = {
                showProfilesAccountsDialog = false
                showAddMemberDialog = true
            },
            onDismiss = { showProfilesAccountsDialog = false }
        )
    }

    if (showCategoriesDialog) {
        SettingsCategoriesManagerDialog(
            customCategoryConfigs = customCategoryConfigs,
            viewModel = viewModel,
            onDismiss = { showCategoriesDialog = false }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PinSetupDialog(
    currentlyEnabled: Boolean,
    onSave: (Boolean, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(true) }
    var primaryPin by remember { mutableStateOf("") }
    var decoyPin by remember { mutableStateOf("") }

    FullBoxThemedDialog(
        title = "Configure PIN & Decoy Lock",
        subtitle = "Protect balances with a primary PIN and an optional clean secondary Decoy PIN",
        onDismiss = onDismiss,
        confirmLabel = if (enabled) "Save PIN" else if (currentlyEnabled) "Disable Lock" else "Save",
        onConfirm = { onSave(enabled, primaryPin, decoyPin) }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Enable PIN Lock", style = MaterialTheme.typography.titleSmall)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        if (enabled) {
            OutlinedTextField(
                value = primaryPin,
                onValueChange = { primaryPin = it.filter(Char::isDigit).take(8) },
                label = { Text("Primary PIN (4-8 digits)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = decoyPin,
                onValueChange = { decoyPin = it.filter(Char::isDigit).take(8) },
                label = { Text("Optional Decoy / Duress PIN (opens clean profile)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

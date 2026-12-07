package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.network.LiveMarketApi
import com.example.data.preferences.AppFontOption
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.security.ImageCompressionUtil
import com.example.data.security.LocalSnapshotInfo
import com.example.data.security.VaultCryptoManager
import com.example.domain.FinanceCalculators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DhanVaultViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val prefsRepo = AppPreferencesRepository(application)

    private val initialPrefs: UserPreferences = prefsRepo.readSnapshotSync().also {
        FinanceCalculators.setCurrency(it.currencyCode)
    }

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialPrefs)

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _isQuickExpenseMode = MutableStateFlow(false)
    val isQuickExpenseMode: StateFlow<Boolean> = _isQuickExpenseMode.asStateFlow()

    private val _isDecoyMode = MutableStateFlow(false)
    val isDecoyMode: StateFlow<Boolean> = _isDecoyMode.asStateFlow()

    private val _failedPinAttempts = MutableStateFlow(0)
    val failedPinAttempts: StateFlow<Int> = _failedPinAttempts.asStateFlow()

    private val _pinLockoutUntilMillis = MutableStateFlow(0L)
    val pinLockoutUntilMillis: StateFlow<Long> = _pinLockoutUntilMillis.asStateFlow()

    private var backgroundedAtMillis: Long = 0L
    private var suppressNextAutoLock: Boolean = false

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSyncingLivePrices = MutableStateFlow(false)
    val isSyncingLivePrices: StateFlow<Boolean> = _isSyncingLivePrices.asStateFlow()

    private val _localSnapshots = MutableStateFlow<List<LocalSnapshotInfo>>(emptyList())
    val localSnapshots: StateFlow<List<LocalSnapshotInfo>> = _localSnapshots.asStateFlow()

    val rawBankAccounts: StateFlow<List<BankAccountEntity>> = db.bankAccountDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawTransactions: StateFlow<List<TransactionEntity>> = db.transactionDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgets: StateFlow<List<BudgetEntity>> = db.budgetDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawInvestments: StateFlow<List<InvestmentEntity>> = db.investmentDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawCryptoHoldings: StateFlow<List<CryptoHoldingEntity>> = db.cryptoDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val salaryMembers: StateFlow<List<SalaryMemberEntity>> = db.salaryMemberDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val salaryEntries: StateFlow<List<SalaryEntryEntity>> = db.salaryDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val daArrears: StateFlow<List<DaArrearEntity>> = db.daArrearDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val extraIncomes: StateFlow<List<ExtraIncomeEntity>> = db.extraIncomeDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawInsurancePolicies: StateFlow<List<InsurancePolicyEntity>> = db.insuranceDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lendingEntries: StateFlow<List<LendingEntryEntity>> = db.lendingDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recurringItems: StateFlow<List<RecurringItemEntity>> = db.recurringItemDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawLoans: StateFlow<List<LoanEntity>> = db.loanDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawFinancialGoals: StateFlow<List<FinancialGoalEntity>> = db.financialGoalDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawNetWorthSnapshots: StateFlow<List<NetWorthSnapshotEntity>> = db.netWorthSnapshotDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscriptions: StateFlow<List<SubscriptionEntity>> = db.subscriptionDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val capitalGainsDividends: StateFlow<List<CapitalGainDividendEntity>> = db.capitalGainDividendDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val maintenanceLogs: StateFlow<List<MaintenanceLogEntity>> = db.maintenanceLogDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val documentVaultItems: StateFlow<List<DocumentVaultEntity>> = db.documentVaultDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val utilityServices: StateFlow<List<UtilityServiceEntity>> = db.utilityServiceDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val utilityAttendance: StateFlow<List<UtilityAttendanceEntity>> = db.utilityAttendanceDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sinkingFunds: StateFlow<List<SinkingFundEntity>> = db.sinkingFundDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memberSpendLimits: StateFlow<List<MemberSpendLimitEntity>> = db.memberSpendLimitDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customCategoryConfigs: StateFlow<List<CustomCategoryEntity>> = db.customCategoryDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bankLockers: StateFlow<List<BankLockerEntity>> = db.bankLockerDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val properties: StateFlow<List<PropertyEntity>> = db.propertyDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val visibleExpenseCategories: StateFlow<List<String>> = combine(
        customCategoryConfigs,
        preferences
    ) { configs, prefs ->
        val merged = configs.toMutableList()
        prefs.customCategoriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { legacy ->
            if (merged.none { it.name.equals(legacy, ignoreCase = true) }) {
                merged.add(CustomCategoryEntity(name = legacy, isCustom = true, isHidden = false))
            }
        }
        com.example.domain.HouseholdPlanningEngine.resolveVisibleExpenseCategories(merged)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinanceCalculators.expenseCategories)

    // Profile & Family-filtered views (and Decoy clean profile isolation)
    val bankAccounts: StateFlow<List<BankAccountEntity>> = combine(
        rawBankAccounts, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<TransactionEntity>> = combine(
        rawTransactions, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val investments: StateFlow<List<InvestmentEntity>> = combine(
        rawInvestments, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cryptoHoldings: StateFlow<List<CryptoHoldingEntity>> = combine(
        rawCryptoHoldings, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val insurancePolicies: StateFlow<List<InsurancePolicyEntity>> = combine(
        rawInsurancePolicies, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.coveredMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val loans: StateFlow<List<LoanEntity>> = combine(
        rawLoans, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val financialGoals: StateFlow<List<FinancialGoalEntity>> = combine(
        rawFinancialGoals, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) emptyList() else list.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val netWorthSnapshots: StateFlow<List<NetWorthSnapshotEntity>> = combine(
        rawNetWorthSnapshots, preferences, isDecoyMode
    ) { list, prefs, decoy ->
        if (decoy) {
            emptyList()
        } else if (prefs.activeProfile == "All") {
            list.groupBy { it.monthKey }.entries.sortedBy { it.key }.map { (mk, items) ->
                NetWorthSnapshotEntity(
                    id = items.first().id,
                    monthKey = mk,
                    recordedAtMillis = items.maxOf { it.recordedAtMillis },
                    totalAssets = items.sumOf { it.totalAssets },
                    totalLiabilities = items.sumOf { it.totalLiabilities },
                    netWorth = items.sumOf { it.netWorth },
                    banksTotal = items.sumOf { it.banksTotal },
                    investmentsTotal = items.sumOf { it.investmentsTotal },
                    cryptoTotal = items.sumOf { it.cryptoTotal },
                    profileTag = "All"
                )
            }
        } else {
            list.filter { it.profileTag.equals(prefs.activeProfile, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshLocalSnapshots()
        viewModelScope.launch {
            if (db.salaryMemberDao().getAllOnce().isEmpty()) {
                db.salaryMemberDao().upsert(
                    SalaryMemberEntity(
                        name = "Self",
                        relation = "Self",
                        designation = "",
                        joiningDateMillis = 0L,
                        isDefaultSelf = true
                    )
                )
            }
            runAutoBackupIfDue()
        }
    }

    private fun matchesFilters(profile: String, member: String, prefs: UserPreferences): Boolean {
        val profileOk = prefs.activeProfile == "All" || profile.equals(prefs.activeProfile, ignoreCase = true)
        val memberOk = prefs.activeFamilyMember == "All" || member.equals(prefs.activeFamilyMember, ignoreCase = true)
        return profileOk && memberOk
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    // --- Biometric Gate, Auto-Lock & Vault PIN ---
    sealed class PinVerifyResult {
        data object Success : PinVerifyResult()
        data class Invalid(val remainingAttempts: Int) : PinVerifyResult()
        data class LockedOut(val remainingSeconds: Int) : PinVerifyResult()
    }

    suspend fun verifyPin(pin: String): PinVerifyResult {
        val now = System.currentTimeMillis()
        val lockoutUntil = _pinLockoutUntilMillis.value
        if (lockoutUntil > now) {
            val secs = (((lockoutUntil - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return PinVerifyResult.LockedOut(secs)
        }

        val prefs = preferences.value
        val (matchedPrimary, matchedDecoy) = withContext(Dispatchers.Default) {
            val primaryOk = prefs.pinHash.isNotEmpty() && VaultCryptoManager.verifyPinHash(pin, prefs.pinHash)
            val decoyOk = !primaryOk && prefs.decoyPinHash.isNotEmpty() && VaultCryptoManager.verifyPinHash(pin, prefs.decoyPinHash)
            primaryOk to decoyOk
        }

        return when {
            matchedPrimary -> {
                _failedPinAttempts.value = 0
                _pinLockoutUntilMillis.value = 0L
                _isDecoyMode.value = false
                _isQuickExpenseMode.value = false
                _isUnlocked.value = true
                // Transparently upgrade legacy SHA-256 PIN hash or backfill pinLength
                if (VaultCryptoManager.isLegacyPinHash(prefs.pinHash) || prefs.pinLength != pin.length) {
                    viewModelScope.launch(Dispatchers.Default) {
                        val upgradedHash = if (VaultCryptoManager.isLegacyPinHash(prefs.pinHash)) {
                            VaultCryptoManager.hashPin(pin)
                        } else prefs.pinHash
                        prefsRepo.saveAppLock(
                            enabled = true,
                            pinHash = upgradedHash,
                            decoyPinHash = prefs.decoyPinHash,
                            pinLength = pin.length,
                            decoyPinLength = prefs.decoyPinLength
                        )
                    }
                }
                PinVerifyResult.Success
            }
            matchedDecoy -> {
                _failedPinAttempts.value = 0
                _pinLockoutUntilMillis.value = 0L
                _isDecoyMode.value = true
                _isQuickExpenseMode.value = false
                _isUnlocked.value = true
                PinVerifyResult.Success
            }
            else -> {
                val nextAttempts = _failedPinAttempts.value + 1
                if (nextAttempts >= 5) {
                    _failedPinAttempts.value = 0
                    val until = System.currentTimeMillis() + 30_000L
                    _pinLockoutUntilMillis.value = until
                    PinVerifyResult.LockedOut(30)
                } else {
                    _failedPinAttempts.value = nextAttempts
                    PinVerifyResult.Invalid(remainingAttempts = 5 - nextAttempts)
                }
            }
        }
    }

    /**
     * Auto-verifies while the user types their PIN so the app opens immediately without
     * needing to press Submit. Respects configured pinLength to avoid premature errors on
     * longer PINs while preserving brute-force lockout protection.
     */
    suspend fun tryAutoVerifyPin(pin: String): PinVerifyResult? {
        if (pin.length < 4) return null
        val now = System.currentTimeMillis()
        val lockoutUntil = _pinLockoutUntilMillis.value
        if (lockoutUntil > now) {
            val secs = (((lockoutUntil - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return PinVerifyResult.LockedOut(secs)
        }

        val prefs = preferences.value
        val expectedPrimaryLen = prefs.pinLength
        val expectedDecoyLen = prefs.decoyPinLength

        // If we know the exact PIN length(s), wait until the typed length matches one of them
        if (expectedPrimaryLen >= 4) {
            val maxExpected = maxOf(expectedPrimaryLen, expectedDecoyLen)
            val matchesAnyLen = pin.length == expectedPrimaryLen ||
                (expectedDecoyLen >= 4 && pin.length == expectedDecoyLen)
            if (!matchesAnyLen) return null

            val (matchedPrimary, matchedDecoy) = withContext(Dispatchers.Default) {
                val pOk = prefs.pinHash.isNotEmpty() && VaultCryptoManager.verifyPinHash(pin, prefs.pinHash)
                val dOk = !pOk && prefs.decoyPinHash.isNotEmpty() && VaultCryptoManager.verifyPinHash(pin, prefs.decoyPinHash)
                pOk to dOk
            }
            if (matchedPrimary || matchedDecoy) {
                return verifyPin(pin)
            }
            // Only penalize once the user has reached the full configured PIN length
            return if (pin.length >= maxExpected) {
                verifyPin(pin)
            } else {
                null
            }
        }

        // Legacy PIN without stored length: silently check for an exact match on lengths 4..8
        val (matchedPrimary, matchedDecoy) = withContext(Dispatchers.Default) {
            val pOk = prefs.pinHash.isNotEmpty() && VaultCryptoManager.verifyPinHash(pin, prefs.pinHash)
            val dOk = !pOk && prefs.decoyPinHash.isNotEmpty() && VaultCryptoManager.verifyPinHash(pin, prefs.decoyPinHash)
            pOk to dOk
        }
        return when {
            matchedPrimary || matchedDecoy -> verifyPin(pin)
            pin.length >= 8 -> verifyPin(pin)
            else -> null
        }
    }

    fun enterQuickExpenseMode() {
        if (!preferences.value.quickExpenseBypassEnabled) {
            showMessage("Quick Open Expenses is turned off in Settings.")
            return
        }
        _isQuickExpenseMode.value = true
    }

    fun exitQuickExpenseMode() {
        _isQuickExpenseMode.value = false
    }

    fun setQuickExpenseBypassEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setQuickExpenseBypassEnabled(enabled)
        if (!enabled) _isQuickExpenseMode.value = false
        showMessage(
            if (enabled) "Quick Open Expenses from lock screen enabled."
            else "Quick Open Expenses from lock screen disabled."
        )
    }

    fun getSqliteDatabaseSizeKb(): Long {
        val dbFile = getApplication<Application>().getDatabasePath("dhanvault.db")
        val walFile = File("${dbFile.absolutePath}-wal")
        val bytes = (if (dbFile.exists()) dbFile.length() else 0L) +
            (if (walFile.exists()) walFile.length() else 0L)
        return (bytes / 1024L).coerceAtLeast(if (dbFile.exists()) 1L else 0L)
    }

    fun lockNow() {
        if (preferences.value.isDashboardAuthRequired) {
            _isQuickExpenseMode.value = false
            _isUnlocked.value = false
        }
    }

    fun suppressNextAutoLockOnce() {
        suppressNextAutoLock = true
    }

    fun onAppBackgrounded() {
        backgroundedAtMillis = System.currentTimeMillis()
        val prefs = preferences.value
        if (prefs.isDashboardAuthRequired && prefs.autoLockTimeoutSeconds == 0 && !suppressNextAutoLock) {
            _isQuickExpenseMode.value = false
            _isUnlocked.value = false
        }
    }

    fun onAppForegrounded() {
        if (suppressNextAutoLock) {
            suppressNextAutoLock = false
            backgroundedAtMillis = 0L
            return
        }
        val prefs = preferences.value
        if (prefs.isDashboardAuthRequired && _isUnlocked.value && backgroundedAtMillis > 0L) {
            val elapsedSec = (System.currentTimeMillis() - backgroundedAtMillis) / 1000L
            if (elapsedSec >= prefs.autoLockTimeoutSeconds) {
                _isQuickExpenseMode.value = false
                _isUnlocked.value = false
            }
        }
        backgroundedAtMillis = 0L
    }

    fun unlockWithBiometric() {
        _failedPinAttempts.value = 0
        _pinLockoutUntilMillis.value = 0L
        _isDecoyMode.value = false
        _isQuickExpenseMode.value = false
        _isUnlocked.value = true
    }

    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setBiometricEnabled(enabled)
        if (!enabled && !preferences.value.hasVaultPin) {
            _isQuickExpenseMode.value = false
            _isUnlocked.value = true
        }
        showMessage(
            if (enabled) "Biometric dashboard lock enabled."
            else "Biometric dashboard lock disabled."
        )
    }

    fun setAutoLockTimeoutSeconds(seconds: Int) = viewModelScope.launch {
        prefsRepo.setAutoLockTimeoutSeconds(seconds)
        val label = when (seconds) {
            0 -> "Immediately on background"
            30 -> "After 30 seconds"
            60 -> "After 1 minute"
            300 -> "After 5 minutes"
            else -> "After ${seconds}s"
        }
        showMessage("Auto-lock set to: $label.")
    }

    fun setupQuickVaultPin(pin: String) {
        viewModelScope.launch {
            if (pin.length < 4) {
                showMessage("Vault PIN must be at least 4 digits.")
                return@launch
            }
            val pHash = withContext(Dispatchers.Default) { VaultCryptoManager.hashPin(pin) }
            prefsRepo.saveAppLock(
                enabled = true,
                pinHash = pHash,
                decoyPinHash = "",
                pinLength = pin.length,
                decoyPinLength = 0
            )
            _failedPinAttempts.value = 0
            _pinLockoutUntilMillis.value = 0L
            _isDecoyMode.value = false
            _isQuickExpenseMode.value = false
            _isUnlocked.value = true
            showMessage("Vault PIN created and dashboard unlocked.")
        }
    }

    fun saveBullionRates(city: String, gold24k10g: Double, gold22k10g: Double, silverKg: Double) = viewModelScope.launch {
        prefsRepo.saveBullionRates(city, gold24k10g, gold22k10g, silverKg)
        val revalued = applyBullionRatesToHoldings(gold24k10g, gold22k10g, silverKg)
        val suffix = if (revalued > 0) " Updated $revalued gold/silver holding(s)." else ""
        showMessage("Saved $city Gold & Silver rates.$suffix")
    }

    fun syncLiveBullionRates(silentIfEmpty: Boolean = false) = viewModelScope.launch {
        if (!preferences.value.enableLiveApiSync) {
            if (!silentIfEmpty) showMessage("Live Market API Sync is OFF in Settings.")
            return@launch
        }
        _isSyncingLivePrices.value = true
        LiveMarketApi.fetchLiveBullionRates()
            .onSuccess { quote ->
                prefsRepo.saveBullionRates(
                    city = "Live • ${quote.sourceName}",
                    gold24k10g = quote.gold24kPer10g,
                    gold22k10g = quote.gold22kPer10g,
                    silverKg = quote.silverPerKg
                )
                val revalued = applyBullionRatesToHoldings(
                    gold24k10g = quote.gold24kPer10g,
                    gold22k10g = quote.gold22kPer10g,
                    silverKg = quote.silverPerKg
                )
                if (!silentIfEmpty || revalued > 0) {
                    val holdNote = if (revalued > 0) " • Updated $revalued holding(s)" else ""
                    showMessage(
                        "Live bullion synced (${quote.sourceName}): 24K ${FinanceCalculators.formatInr(quote.gold24kPerGram)}/g, Silver ${FinanceCalculators.formatInr(quote.silverPerGram, showDecimals = true)}/g$holdNote."
                    )
                }
            }
            .onFailure { err ->
                if (!silentIfEmpty) {
                    showMessage("Bullion sync failed: ${err.message ?: "Check internet"}")
                }
            }
        _isSyncingLivePrices.value = false
    }

    private suspend fun applyBullionRatesToHoldings(
        gold24k10g: Double,
        gold22k10g: Double,
        silverKg: Double
    ): Int {
        val allBullion = db.investmentDao().getAllOnce().filter {
            it.assetClass == "GOLD_SILVER" || it.assetClass == "SGB"
        }
        var updated = 0
        for (inv in allBullion) {
            if (inv.units <= 0.0) continue
            val metalCode = if (inv.assetClass == "SGB") "GOLD_24K" else FinanceCalculators.resolveBullionMetalType(inv)
            val ratePerGram = FinanceCalculators.bullionPerGramFromRates(metalCode, gold24k10g, gold22k10g, silverKg)
            if (ratePerGram > 0.0) {
                db.investmentDao().update(
                    inv.copy(
                        tickerOrSchemeCode = if (inv.assetClass == "SGB") inv.tickerOrSchemeCode.ifBlank { "SGB_24K" } else metalCode,
                        currentUnitPrice = ratePerGram,
                        currentValue = inv.units * ratePerGram
                    )
                )
                updated++
            }
        }
        return updated
    }

    fun saveAppLockConfig(enabled: Boolean, primaryPin: String, decoyPin: String) {
        viewModelScope.launch {
            if (enabled && primaryPin.length < 4) {
                showMessage("Primary PIN must be at least 4 digits.")
                return@launch
            }
            val (pHash, dHash) = withContext(Dispatchers.Default) {
                val p = if (enabled) VaultCryptoManager.hashPin(primaryPin) else ""
                val d = if (enabled && decoyPin.length >= 4) VaultCryptoManager.hashPin(decoyPin) else ""
                p to d
            }
            prefsRepo.saveAppLock(
                enabled = enabled,
                pinHash = pHash,
                decoyPinHash = dHash,
                pinLength = if (enabled) primaryPin.length else 0,
                decoyPinLength = if (enabled && decoyPin.length >= 4) decoyPin.length else 0
            )
            _isQuickExpenseMode.value = false
            _isUnlocked.value = true
            _isDecoyMode.value = false
            showMessage(if (enabled) "Backup Vault PIN enabled." else "Backup Vault PIN removed.")
        }
    }

    // --- Preferences & Theme Studio ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setFontOption(font: AppFontOption) = viewModelScope.launch { prefsRepo.setFontOption(font) }
    fun setAccentColor(argb: Int) = viewModelScope.launch { prefsRepo.setAccentColor(argb) }
    fun togglePrivacyMode() = viewModelScope.launch {
        prefsRepo.togglePrivacyMasked(!preferences.value.isPrivacyMasked)
    }
    fun setActiveProfile(profile: String) = viewModelScope.launch { prefsRepo.setActiveProfile(profile) }
    fun setActiveFamilyMember(member: String) = viewModelScope.launch { prefsRepo.setActiveFamilyMember(member) }
    fun setFiscalYearMode(isAprMar: Boolean) = viewModelScope.launch { prefsRepo.setFiscalYearMode(isAprMar) }
    fun setModuleToggle(key: String, enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setModuleToggle(key, enabled)
    }
    fun setCurrencyCode(code: String) = viewModelScope.launch {
        FinanceCalculators.setCurrency(code)
        prefsRepo.setCurrencyCode(code)
        val opt = FinanceCalculators.activeCurrencyOption(code)
        showMessage("Currency switched to ${opt.displayLabel} (${opt.symbol}).")
    }
    fun addCustomCategory(name: String) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isNotBlank()) {
            prefsRepo.addCustomCategory(trimmed)
            showMessage("Category \"$trimmed\" added.")
        }
    }
    fun clearSuggestionHistory() = viewModelScope.launch {
        if (preferences.value.isFamilyMemberRestrictedMode) {
            showMessage("Blocked in Family Member mode — reset/clear actions require Wealth Owner.")
            return@launch
        }
        prefsRepo.clearSuggestionHistory()
        showMessage("Auto-suggestion history cleared.")
    }

    // --- Last Visited Screen & Sub-Tab Persistence ---
    fun setLastMainTab(tabName: String) = viewModelScope.launch { prefsRepo.setLastMainTab(tabName) }
    fun setLastWealthSection(sectionName: String) = viewModelScope.launch { prefsRepo.setLastWealthSection(sectionName) }
    fun setLastExpensesTab(tabName: String) = viewModelScope.launch { prefsRepo.setLastExpensesTab(tabName) }
    fun setLastSalarySubTab(tabName: String) = viewModelScope.launch { prefsRepo.setLastSalarySubTab(tabName) }
    fun setLastVaultTab(tabName: String) = viewModelScope.launch { prefsRepo.setLastVaultTab(tabName) }
    fun setLastSettingsTab(tabIndex: Int) = viewModelScope.launch { prefsRepo.setLastSettingsTab(tabIndex) }

    // --- Attachments ---
    suspend fun compressAttachment(uri: Uri, prefix: String): String? {
        return ImageCompressionUtil.compressAndSaveUri(getApplication(), uri, prefix)
    }

    // --- Bank Accounts ---
    fun saveBankAccount(account: BankAccountEntity) = viewModelScope.launch {
        db.bankAccountDao().upsert(account)
        showMessage("${account.bankName} account saved.")
    }

    fun deleteBankAccount(id: Long) = viewModelScope.launch {
        db.bankAccountDao().deleteById(id)
        showMessage("Account deleted.")
    }

    // Optional live Firestore sync callbacks wired strictly when signed in with Google
    var onLiveSyncTransactionSaved: ((TransactionEntity) -> Unit)? = null
    var onLiveSyncTransactionDeleted: ((TransactionEntity) -> Unit)? = null

    // --- Transactions ---
    fun saveTransaction(tx: TransactionEntity, isEdit: Boolean = false) = viewModelScope.launch {
        val rowId = db.transactionDao().upsert(tx)
        val savedTx = if (tx.id == 0L) tx.copy(id = rowId) else tx
        if (!isEdit) {
            when (tx.type) {
                "EXPENSE" -> if (tx.accountId > 0) db.bankAccountDao().adjustBalance(tx.accountId, -tx.amount)
                "INCOME" -> if (tx.accountId > 0) db.bankAccountDao().adjustBalance(tx.accountId, tx.amount)
                "TRANSFER" -> {
                    if (tx.accountId > 0) db.bankAccountDao().adjustBalance(tx.accountId, -tx.amount)
                    if (tx.toAccountId > 0) db.bankAccountDao().adjustBalance(tx.toAccountId, tx.amount)
                }
            }
        }
        onLiveSyncTransactionSaved?.invoke(savedTx)
        com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
        showMessage("${tx.type.lowercase().replaceFirstChar { it.uppercase() }} saved.")
    }

    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch {
        db.transactionDao().deleteById(tx.id)
        when (tx.type) {
            "EXPENSE" -> if (tx.accountId > 0) db.bankAccountDao().adjustBalance(tx.accountId, tx.amount)
            "INCOME" -> if (tx.accountId > 0) db.bankAccountDao().adjustBalance(tx.accountId, -tx.amount)
            "TRANSFER" -> {
                if (tx.accountId > 0) db.bankAccountDao().adjustBalance(tx.accountId, tx.amount)
                if (tx.toAccountId > 0) db.bankAccountDao().adjustBalance(tx.toAccountId, -tx.amount)
            }
        }
        onLiveSyncTransactionDeleted?.invoke(tx)
        com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
        showMessage("Transaction deleted and account balance adjusted.")
    }

    fun autoCategorizeUncategorizedTransactions() = viewModelScope.launch {
        val updatedCount = withContext(Dispatchers.IO) {
            val all = db.transactionDao().getAllOnce()
            val toUpdate = mutableListOf<TransactionEntity>()
            for (tx in all) {
                if (tx.type == "TRANSFER") continue
                val isGeneric = tx.category.isBlank() ||
                    tx.category.equals("Other", ignoreCase = true) ||
                    tx.category.equals("Other Income", ignoreCase = true) ||
                    tx.category.equals("General", ignoreCase = true)
                if (!isGeneric) continue
                val suggested = FinanceCalculators.autoCategorizeTransaction(
                    description = tx.merchantOrNote,
                    isExpense = tx.type != "INCOME",
                    pastTransactions = all
                )
                if (!suggested.isNullOrBlank() && !suggested.equals(tx.category, ignoreCase = true)) {
                    toUpdate.add(tx.copy(category = suggested))
                }
            }
            if (toUpdate.isNotEmpty()) {
                db.transactionDao().upsertAll(toUpdate)
            }
            toUpdate.size
        }
        if (updatedCount > 0) {
            showMessage("Auto-categorized $updatedCount transaction(s) successfully.")
        } else {
            showMessage("All transactions are already categorized.")
        }
    }

    fun saveBudget(category: String, limit: Double) = viewModelScope.launch {
        val normalizedCat = if (FinanceCalculators.isOverallBudget(category)) {
            FinanceCalculators.OVERALL_BUDGET_CATEGORY
        } else {
            category.trim()
        }
        val existing = budgets.value.find {
            if (normalizedCat == FinanceCalculators.OVERALL_BUDGET_CATEGORY) {
                FinanceCalculators.isOverallBudget(it.category)
            } else {
                it.category.equals(normalizedCat, ignoreCase = true)
            }
        }
        db.budgetDao().upsert(
            BudgetEntity(
                id = existing?.id ?: 0,
                category = normalizedCat,
                monthlyLimit = limit,
                profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal"
            )
        )
        showMessage("Budget set for ${FinanceCalculators.budgetDisplayLabel(normalizedCat)}.")
    }

    fun saveOverallBudget(limit: Double) {
        saveBudget(FinanceCalculators.OVERALL_BUDGET_CATEGORY, limit)
    }

    fun deleteBudget(id: Long) = viewModelScope.launch {
        db.budgetDao().deleteById(id)
        showMessage("Budget limit removed.")
    }

    // --- CSV & PDF Import / Export ---
    fun exportCsvToUri(uri: Uri, onlyExpenses: Boolean = false) = viewModelScope.launch {
        runCatching {
            val list = if (onlyExpenses) {
                transactions.value.filter { it.type == "EXPENSE" }
            } else {
                transactions.value
            }
            val accMap = rawBankAccounts.value.associateBy { it.id }
            com.example.data.export.ExportImportManager.exportTransactionsToCsv(
                context = getApplication(),
                uri = uri,
                transactions = list,
                accountsById = accMap
            )
        }.onSuccess { count ->
            showMessage("Exported $count ${if (onlyExpenses) "expense" else "ledger"} entries to CSV.")
        }.onFailure {
            showMessage("CSV export failed: ${it.message}")
        }
    }

    fun exportPdfToUri(uri: Uri, onlyExpenses: Boolean = false) = viewModelScope.launch {
        runCatching {
            val list = if (onlyExpenses) {
                transactions.value.filter { it.type == "EXPENSE" }
            } else {
                transactions.value
            }
            val accMap = rawBankAccounts.value.associateBy { it.id }
            com.example.data.export.ExportImportManager.exportTransactionsToPdf(
                context = getApplication(),
                uri = uri,
                reportTitle = if (onlyExpenses) "Expense Statement" else "Full Ledger Statement",
                transactions = list,
                accountsById = accMap
            )
        }.onSuccess { count ->
            showMessage("Exported $count entries to PDF report.")
        }.onFailure {
            showMessage("PDF export failed: ${it.message}")
        }
    }

    // --- CSV Importer ---
    fun importCsvFromUri(
        uri: Uri,
        targetAccountId: Long,
        dateCol: Int,
        descCol: Int,
        debitCol: Int,
        creditCol: Int
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver
                    .openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Could not read CSV file.")
                val existing = db.transactionDao().getAllOnce()
                val (newTxs, skipped) = FinanceCalculators.parseCsvTransactions(
                    csvText = text,
                    existing = existing,
                    targetAccountId = targetAccountId,
                    dateCol = dateCol,
                    descCol = descCol,
                    debitCol = debitCol,
                    creditCol = creditCol
                )
                if (newTxs.isNotEmpty()) {
                    db.transactionDao().upsertAll(newTxs)
                }
                newTxs.size to skipped
            }
        }
        result.onSuccess { (added, skipped) ->
            showMessage("Imported $added entries ($skipped duplicates skipped).")
        }.onFailure {
            showMessage("CSV import failed: ${it.message}")
        }
    }

    // --- Investments (FD, Bonds, Stocks, Mutual Funds, NPS, Gold, Real Estate) ---
    fun saveInvestment(investment: InvestmentEntity) = viewModelScope.launch {
        db.investmentDao().upsert(investment)
        showMessage("${investment.name} saved.")
        if (preferences.value.enableLiveApiSync) {
            if ((investment.assetClass == "MUTUAL_FUND" || investment.assetClass == "STOCK") &&
                investment.currentUnitPrice <= 0.0
            ) {
                syncMutualFundNavs(silentIfEmpty = true)
            } else if ((investment.assetClass == "GOLD_SILVER" || investment.assetClass == "SGB") &&
                investment.units > 0.0 &&
                investment.currentUnitPrice <= 0.0
            ) {
                syncLiveBullionRates(silentIfEmpty = true)
            }
        }
    }

    fun deleteInvestment(id: Long) = viewModelScope.launch {
        db.investmentDao().deleteById(id)
        showMessage("Investment removed.")
    }

    // --- Active Loans & Liabilities ---
    fun saveLoan(loan: LoanEntity) = viewModelScope.launch {
        db.loanDao().upsert(loan)
        val label = loan.loanTitle.ifBlank { "${loan.lenderName} ${loan.loanType.lowercase().replaceFirstChar { it.uppercase() }} Loan" }
        showMessage("$label saved.")
    }

    fun recordLoanPayment(loan: LoanEntity, principalReduction: Double, countAsEmi: Boolean = true) = viewModelScope.launch {
        val updatedOutstanding = (loan.outstandingPrincipal - principalReduction.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        val updatedPaid = if (countAsEmi) (loan.paidInstallments + 1).coerceAtMost(loan.tenureMonths.coerceAtLeast(1)) else loan.paidInstallments
        db.loanDao().upsert(
            loan.copy(
                outstandingPrincipal = updatedOutstanding,
                paidInstallments = updatedPaid
            )
        )
        showMessage("Loan balance updated.")
    }

    fun deleteLoan(id: Long) = viewModelScope.launch {
        db.loanDao().deleteById(id)
        showMessage("Loan removed.")
    }

    // --- Financial Goals ---
    fun saveFinancialGoal(goal: FinancialGoalEntity) = viewModelScope.launch {
        db.financialGoalDao().upsert(goal)
        showMessage("Goal '${goal.title}' saved.")
    }

    fun topUpFinancialGoal(goal: FinancialGoalEntity, delta: Double) = viewModelScope.launch {
        val nextSaved = (goal.savedAmount + delta).coerceAtLeast(0.0)
        db.financialGoalDao().upsert(goal.copy(savedAmount = nextSaved))
        showMessage("Updated progress for '${goal.title}'.")
    }

    fun deleteFinancialGoal(id: Long) = viewModelScope.launch {
        db.financialGoalDao().deleteById(id)
        showMessage("Goal removed.")
    }

    suspend fun parsePortfolioStatement(
        uri: Uri,
        source: com.example.data.export.PortfolioStatementSource,
        password: String = ""
    ): com.example.data.export.PortfolioParseResult = withContext(Dispatchers.IO) {
        com.example.data.export.PortfolioStatementParser.parseFromUri(
            context = getApplication(),
            uri = uri,
            source = source,
            password = password
        )
    }

    fun importParsedInvestments(
        items: List<com.example.data.export.ParsedHoldingItem>,
        updateExisting: Boolean = true
    ) = viewModelScope.launch {
        if (items.isEmpty()) {
            showMessage("No holdings selected to import.")
            return@launch
        }
        val (added, updated) = withContext(Dispatchers.IO) {
            val prefs = preferences.value
            val profile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal"
            val member = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self"
            val existingList = db.investmentDao().getAllOnce()
            var addCount = 0
            var updCount = 0

            for (item in items) {
                val matched = if (updateExisting) {
                    existingList.find { ex ->
                        ex.assetClass == item.assetClass && (
                            (item.isinOrCode.isNotBlank() && ex.tickerOrSchemeCode.equals(item.isinOrCode, ignoreCase = true)) ||
                                ex.name.equals(item.name, ignoreCase = true)
                            )
                    }
                } else null

                if (matched != null) {
                    db.investmentDao().update(
                        matched.copy(
                            name = item.name,
                            bankOrInstitutionCode = item.institutionCode,
                            bankOrInstitutionName = item.institutionName,
                            tickerOrSchemeCode = item.isinOrCode.ifBlank { matched.tickerOrSchemeCode },
                            investedAmount = if (item.investedAmount > 0.0) item.investedAmount else matched.investedAmount,
                            currentValue = if (item.currentValue > 0.0) item.currentValue else matched.currentValue,
                            units = if (item.units > 0.0) item.units else matched.units,
                            avgBuyPrice = if (item.avgBuyPrice > 0.0) item.avgBuyPrice else matched.avgBuyPrice,
                            currentUnitPrice = if (item.currentUnitPrice > 0.0) item.currentUnitPrice else matched.currentUnitPrice,
                            notes = item.folioOrNotes.ifBlank { matched.notes }
                        )
                    )
                    updCount++
                } else {
                    db.investmentDao().upsert(
                        InvestmentEntity(
                            assetClass = item.assetClass,
                            name = item.name,
                            bankOrInstitutionCode = item.institutionCode,
                            bankOrInstitutionName = item.institutionName,
                            tickerOrSchemeCode = item.isinOrCode,
                            investedAmount = item.investedAmount,
                            currentValue = item.currentValue,
                            units = item.units,
                            avgBuyPrice = item.avgBuyPrice,
                            currentUnitPrice = item.currentUnitPrice,
                            profileTag = profile,
                            familyMember = member,
                            notes = item.folioOrNotes
                        )
                    )
                    addCount++
                }
            }
            addCount to updCount
        }
        val summary = buildString {
            append("Imported ${added + updated} holdings")
            if (added > 0 && updated > 0) append(" ($added new, $updated updated)")
            else if (updated > 0) append(" ($updated updated)")
            append(".")
        }
        showMessage(summary)
    }

    fun exportSamplePortfolioCsv(uri: Uri) = viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(com.example.data.export.PortfolioStatementParser.buildSampleCsvTemplate().toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Unable to open output stream.")
            }
        }.onSuccess {
            showMessage("Sample Stock, MF & NPS CSV template saved.")
        }.onFailure {
            showMessage("Could not save template: ${it.message}")
        }
    }

    /**
     * Syncs live market prices for BOTH Mutual Funds (AMFI / MFapi.in by code or name search)
     * AND Stocks (NSE / BSE via Yahoo Finance by ticker, ISIN, or company name) to compute accurate wealth.
     */
    fun syncMutualFundNavs(silentIfEmpty: Boolean = false) = viewModelScope.launch {
        if (!preferences.value.enableLiveApiSync) {
            if (!silentIfEmpty) showMessage("Live Market API Sync is disabled in Settings.")
            return@launch
        }
        val all = db.investmentDao().getAllOnce()
        val mfs = all.filter { it.assetClass == "MUTUAL_FUND" }
        val stocks = all.filter { it.assetClass == "STOCK" }
        if (mfs.isEmpty() && stocks.isEmpty()) {
            if (!silentIfEmpty) showMessage("Add or import a Mutual Fund or Stock first to sync live prices.")
            return@launch
        }
        _isSyncingLivePrices.value = true
        var mfUpdated = 0
        var stockUpdated = 0

        for (mf in mfs) {
            LiveMarketApi.resolveAndFetchMutualFundNav(mf.tickerOrSchemeCode, mf.name).onSuccess { quote ->
                if (quote.nav > 0.0) {
                    val derivedUnits = when {
                        mf.units > 0.0 -> mf.units
                        mf.avgBuyPrice > 0.0 && mf.investedAmount > 0.0 -> mf.investedAmount / mf.avgBuyPrice
                        else -> 0.0
                    }
                    val newVal = if (derivedUnits > 0.0) derivedUnits * quote.nav else mf.currentValue
                    db.investmentDao().update(
                        mf.copy(
                            tickerOrSchemeCode = if (mf.tickerOrSchemeCode.isBlank() || !mf.tickerOrSchemeCode.all(Char::isDigit)) {
                                quote.schemeCode
                            } else mf.tickerOrSchemeCode,
                            units = if (mf.units > 0.0) mf.units else derivedUnits,
                            currentUnitPrice = quote.nav,
                            currentValue = newVal
                        )
                    )
                    mfUpdated++
                }
            }
        }

        for (st in stocks) {
            LiveMarketApi.fetchStockLivePrice(st.tickerOrSchemeCode, st.name).onSuccess { quote ->
                if (quote.priceInr > 0.0) {
                    val derivedUnits = when {
                        st.units > 0.0 -> st.units
                        st.avgBuyPrice > 0.0 && st.investedAmount > 0.0 -> st.investedAmount / st.avgBuyPrice
                        else -> 0.0
                    }
                    val newVal = if (derivedUnits > 0.0) derivedUnits * quote.priceInr else st.currentValue
                    db.investmentDao().update(
                        st.copy(
                            tickerOrSchemeCode = if (st.tickerOrSchemeCode.isBlank()) quote.symbol else st.tickerOrSchemeCode,
                            units = if (st.units > 0.0) st.units else derivedUnits,
                            currentUnitPrice = quote.priceInr,
                            currentValue = newVal
                        )
                    )
                    stockUpdated++
                }
            }
        }

        _isSyncingLivePrices.value = false
        val totalUpdated = mfUpdated + stockUpdated
        if (!silentIfEmpty || totalUpdated > 0) {
            showMessage(
                if (totalUpdated > 0) {
                    val parts = buildList {
                        if (stockUpdated > 0) add("$stockUpdated stock${if (stockUpdated > 1) "s" else ""}")
                        if (mfUpdated > 0) add("$mfUpdated mutual fund${if (mfUpdated > 1) "s" else ""}")
                    }.joinToString(" & ")
                    "Live prices synced for $parts."
                } else {
                    "Could not fetch live Stock/MF quotes. Check ticker/scheme name or internet."
                }
            )
        }
    }

    // --- Crypto Wallets & Real-Time Price + On-Chain Balance Sync ---
    fun saveCryptoHolding(holding: CryptoHoldingEntity) = viewModelScope.launch {
        db.cryptoDao().upsert(holding)
        showMessage("${holding.symbol} holding saved.")
        if (preferences.value.enableLiveApiSync) {
            syncLiveCryptoPrices(silentIfEmpty = true)
        }
    }

    fun deleteCryptoHolding(id: Long) = viewModelScope.launch {
        db.cryptoDao().deleteById(id)
        showMessage("Crypto holding removed.")
    }

    suspend fun parseCryptoAddressesFromUri(uri: Uri): com.example.data.export.CryptoAddressParseResult {
        return com.example.data.export.CryptoAddressExportImport.parseFromUri(getApplication(), uri)
    }

    fun importParsedCryptoAddresses(
        items: List<com.example.data.export.ParsedCryptoAddressItem>,
        autoSyncBalances: Boolean = true
    ) = viewModelScope.launch {
        if (items.isEmpty()) {
            showMessage("No crypto addresses selected.")
            return@launch
        }
        val (added, updated) = withContext(Dispatchers.IO) {
            val prefs = preferences.value
            val profile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal"
            val member = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self"
            val existing = db.cryptoDao().getAllOnce()
            var addCount = 0
            var updCount = 0
            for (item in items) {
                val matched = existing.find { ex ->
                    ex.coinId.equals(item.coinId, ignoreCase = true) &&
                        ex.publicAddress.equals(item.publicAddress, ignoreCase = true) &&
                        ex.network.equals(item.network, ignoreCase = true) &&
                        ex.destinationTag.equals(item.destinationTag, ignoreCase = true)
                }
                if (matched != null) {
                    db.cryptoDao().update(
                        matched.copy(
                            walletName = if (item.walletName != "Watch-Only") item.walletName else matched.walletName,
                            quantity = if (item.quantity > 0.0) item.quantity else matched.quantity,
                            avgBuyPriceInr = if (item.avgBuyPriceInr > 0.0) item.avgBuyPriceInr else matched.avgBuyPriceInr,
                            notes = item.notes.ifBlank { matched.notes }
                        )
                    )
                    updCount++
                } else {
                    db.cryptoDao().upsert(
                        CryptoHoldingEntity(
                            coinId = item.coinId,
                            symbol = item.symbol,
                            coinName = item.coinName,
                            walletName = item.walletName,
                            publicAddress = item.publicAddress,
                            network = item.network,
                            destinationTag = item.destinationTag,
                            quantity = item.quantity,
                            avgBuyPriceInr = item.avgBuyPriceInr,
                            profileTag = profile,
                            familyMember = member,
                            notes = item.notes
                        )
                    )
                    addCount++
                }
            }
            addCount to updCount
        }
        val msg = buildString {
            append("Imported ${added + updated} crypto address(es)")
            if (added > 0 && updated > 0) append(" ($added new, $updated updated)")
            else if (updated > 0) append(" ($updated updated)")
            append(".")
        }
        showMessage(msg)
        if (autoSyncBalances && preferences.value.enableLiveApiSync) {
            syncLiveCryptoPrices(silentIfEmpty = false)
        }
    }

    fun exportCryptoAddressesToExcel(uri: Uri) = viewModelScope.launch {
        runCatching {
            val list = cryptoHoldings.value
            com.example.data.export.CryptoAddressExportImport.exportToExcelXlsx(getApplication(), uri, list)
        }.onSuccess { count ->
            showMessage("Exported $count crypto address(es) to Excel (.xlsx).")
        }.onFailure {
            showMessage("Excel export failed: ${it.message}")
        }
    }

    fun exportCryptoAddressesToPdf(uri: Uri) = viewModelScope.launch {
        runCatching {
            val list = cryptoHoldings.value
            com.example.data.export.CryptoAddressExportImport.exportToPdf(getApplication(), uri, list)
        }.onSuccess { count ->
            showMessage("Exported $count crypto address(es) to PDF.")
        }.onFailure {
            showMessage("PDF export failed: ${it.message}")
        }
    }

    fun syncLiveCryptoPrices(silentIfEmpty: Boolean = false) = viewModelScope.launch {
        if (!preferences.value.enableLiveApiSync) {
            if (!silentIfEmpty) showMessage("Live Market API Sync is OFF in Settings.")
            return@launch
        }
        val holdings = db.cryptoDao().getAllOnce()
        if (holdings.isEmpty()) {
            if (!silentIfEmpty) showMessage("Add a crypto holding first to track live prices.")
            return@launch
        }
        _isSyncingLivePrices.value = true
        val ids = holdings.map { it.coinId }.distinct()
        var walletSyncedCount = 0

        // Refresh on-chain balances for any watch-only public addresses first
        val refreshedHoldings = holdings.map { h ->
            if (h.publicAddress.isNotBlank()) {
                val balResult = LiveMarketApi.fetchCryptoWalletBalance(
                    coinId = h.coinId,
                    rawAddress = h.publicAddress,
                    network = h.network,
                    destinationTag = h.destinationTag
                )
                balResult.getOrNull()?.let { res ->
                    walletSyncedCount++
                    h.copy(quantity = res.balance)
                } ?: h
            } else h
        }

        LiveMarketApi.fetchCryptoPrices(ids).onSuccess { quotes ->
            val now = System.currentTimeMillis()
            var updated = 0
            for (h in refreshedHoldings) {
                val q = quotes[h.coinId.lowercase()]
                if (q != null) {
                    db.cryptoDao().update(
                        h.copy(
                            currentPriceInr = q.priceInr,
                            currentPriceUsd = q.priceUsd,
                            change24hPercent = q.change24hPercent,
                            lastSyncedMillis = now
                        )
                    )
                    updated++
                } else if (h.publicAddress.isNotBlank()) {
                    db.cryptoDao().update(h.copy(lastSyncedMillis = now))
                }
            }
            val walletNote = if (walletSyncedCount > 0) " & $walletSyncedCount wallet balance(s)" else ""
            showMessage("Live crypto prices updated for $updated coin(s)$walletNote.")
        }.onFailure { err ->
            showMessage("Live price sync failed: ${err.message}")
        }
        _isSyncingLivePrices.value = false
    }

    // --- Salary Members (Self & Family), Salary Ledger, DA Arrears & Extra/Misc Income ---
    fun saveSalaryMember(member: SalaryMemberEntity, previousName: String? = null) = viewModelScope.launch {
        val cleanedName = member.name.trim().ifBlank { "Member" }
        val updated = member.copy(name = cleanedName)
        db.salaryMemberDao().upsert(updated)
        if (!previousName.isNullOrBlank() && previousName != cleanedName) {
            db.salaryDao().renameMember(previousName, cleanedName)
            db.daArrearDao().renameMember(previousName, cleanedName)
            db.extraIncomeDao().renameMember(previousName, cleanedName)
        }
        showMessage("$cleanedName salary profile saved.")
    }

    fun deleteSalaryMember(member: SalaryMemberEntity) = viewModelScope.launch {
        if (member.isDefaultSelf) {
            showMessage("Default Self profile cannot be deleted.")
            return@launch
        }
        db.salaryDao().deleteByMember(member.name)
        db.daArrearDao().deleteByMember(member.name)
        db.extraIncomeDao().deleteByMember(member.name)
        db.salaryMemberDao().deleteById(member.id)
        showMessage("${member.name} removed from Salary Tracker.")
    }

    fun generateSalaryPeriod(
        memberName: String,
        startYear: Int,
        startMonth: Int,
        endYear: Int,
        endMonth: Int,
        startingBasic: Double,
        daPercent: Double,
        hraPercent: Double,
        taAmount: Double,
        medicalAllowance: Double,
        incrementMonth: Int, // 1..12 (e.g. 7 for July)
        incrementPercent: Double
    ) = viewModelScope.launch {
        val existingMap = db.salaryDao().getByMemberOnce(memberName).associateBy { it.year to it.month }
        var curYear = startYear
        var curMonth = startMonth
        var runningBasic = startingBasic
        val toInsert = mutableListOf<SalaryEntryEntity>()
        var safetyCounter = 0

        while ((curYear < endYear || (curYear == endYear && curMonth <= endMonth)) && safetyCounter < 480) {
            val isStart = (curYear == startYear && curMonth == startMonth)
            if (!isStart && curMonth == incrementMonth && incrementPercent > 0.0) {
                runningBasic = (kotlin.math.round((runningBasic * (1.0 + incrementPercent / 100.0)) / 100.0) * 100.0)
            }
            val existing = existingMap[curYear to curMonth]
            if (existing == null) {
                toInsert.add(
                    SalaryEntryEntity(
                        memberName = memberName,
                        year = curYear,
                        month = curMonth,
                        basicPay = runningBasic,
                        daPercent = daPercent,
                        hraPercent = hraPercent,
                        taAmount = taAmount,
                        medicalAllowance = medicalAllowance
                    )
                )
            } else {
                runningBasic = existing.basicPay
            }

            curMonth++
            if (curMonth > 12) {
                curMonth = 1
                curYear++
            }
            safetyCounter++
        }
        if (toInsert.isNotEmpty()) {
            db.salaryDao().upsertAll(toInsert)
        }
        showMessage("Generated ${toInsert.size} salary month(s) for $memberName.")
    }

    fun saveSalaryEntry(entry: SalaryEntryEntity) = viewModelScope.launch {
        db.salaryDao().upsert(entry)
        showMessage("Salary row for ${FinanceCalculators.formatMonthYear(entry.year, entry.month)} saved.")
    }

    fun deleteSalaryEntry(id: Long) = viewModelScope.launch {
        db.salaryDao().deleteById(id)
        showMessage("Salary month deleted.")
    }

    fun bulkUpdateSalaryRates(memberName: String, fromYear: Int, fromMonth: Int, newDa: Double?, newHra: Double?) = viewModelScope.launch {
        if (newDa != null) db.salaryDao().bulkUpdateDaFrom(memberName, fromYear, fromMonth, newDa)
        if (newHra != null) db.salaryDao().bulkUpdateHraFrom(memberName, fromYear, fromMonth, newHra)
        showMessage("Updated $memberName ledger from ${FinanceCalculators.formatMonthYear(fromYear, fromMonth)} onward.")
    }

    fun saveDaArrear(arrear: DaArrearEntity) = viewModelScope.launch {
        db.daArrearDao().upsert(arrear)
        showMessage("DA Arrear record saved.")
    }

    fun deleteDaArrear(id: Long) = viewModelScope.launch {
        db.daArrearDao().deleteById(id)
        showMessage("DA Arrear removed.")
    }

    fun saveExtraIncome(item: ExtraIncomeEntity) = viewModelScope.launch {
        db.extraIncomeDao().upsert(item)
        showMessage("Extra / Misc income saved.")
    }

    fun deleteExtraIncome(id: Long) = viewModelScope.launch {
        db.extraIncomeDao().deleteById(id)
        showMessage("Extra income deleted.")
    }

    fun exportSalaryBundleCsvToUri(uri: Uri, memberName: String?) = viewModelScope.launch {
        runCatching {
            val member = memberName?.let { n -> salaryMembers.value.find { it.name == n } }
            val label = memberName ?: "All Family Combined"
            val sList = if (memberName == null) salaryEntries.value else salaryEntries.value.filter { it.memberName == memberName }
            val aList = if (memberName == null) daArrears.value else daArrears.value.filter { it.memberName == memberName }
            val eList = if (memberName == null) extraIncomes.value else extraIncomes.value.filter { it.memberName == memberName }
            com.example.data.export.ExportImportManager.exportSalaryBundleToCsv(
                context = getApplication(),
                uri = uri,
                member = member,
                memberLabel = label,
                salaries = sList,
                arrears = aList,
                extras = eList
            )
        }.onSuccess { count ->
            showMessage("Exported $count Salary, DA & Misc records with live auto-formulas to CSV.")
        }.onFailure {
            showMessage("Salary CSV export failed: ${it.message}")
        }
    }

    fun importSalaryBundleCsvFromUri(uri: Uri, memberName: String) = viewModelScope.launch {
        runCatching {
            val result = com.example.data.export.ExportImportManager.importSalaryBundleFromCsv(
                context = getApplication(),
                uri = uri,
                targetMemberName = memberName
            )
            val existingSalaries = salaryEntries.value
                .filter { it.memberName.equals(memberName, ignoreCase = true) }
                .associateBy { it.year to it.month }
            val salariesToSave = result.salaries.map { row ->
                val existing = existingSalaries[row.year to row.month]
                if (existing != null) row.copy(id = existing.id, slipImagePath = existing.slipImagePath) else row
            }
            if (salariesToSave.isNotEmpty()) {
                db.salaryDao().upsertAll(salariesToSave)
            }

            val existingArrears = daArrears.value
                .filter { it.memberName.equals(memberName, ignoreCase = true) }
                .associateBy { "${it.eventTitle.trim().lowercase()}|${it.periodLabel.trim().lowercase()}" }
            result.arrears.forEach { a ->
                val key = "${a.eventTitle.trim().lowercase()}|${a.periodLabel.trim().lowercase()}"
                val existing = existingArrears[key]
                db.daArrearDao().upsert(if (existing != null) a.copy(id = existing.id) else a)
            }

            val existingExtras = extraIncomes.value
                .filter { it.memberName.equals(memberName, ignoreCase = true) }
                .associateBy {
                    "${FinanceCalculators.dayKey(it.creditDateMillis)}|${it.amount.toLong()}|${it.description.trim().lowercase()}"
                }
            result.extras.forEach { e ->
                val key = "${FinanceCalculators.dayKey(e.creditDateMillis)}|${e.amount.toLong()}|${e.description.trim().lowercase()}"
                val existing = existingExtras[key]
                db.extraIncomeDao().upsert(if (existing != null) e.copy(id = existing.id) else e)
            }

            if (result.joiningDateMillis > 0L || result.designation.isNotBlank()) {
                val member = salaryMembers.value.find { it.name.equals(memberName, ignoreCase = true) }
                if (member != null) {
                    db.salaryMemberDao().upsert(
                        member.copy(
                            joiningDateMillis = if (member.joiningDateMillis == 0L && result.joiningDateMillis > 0L) result.joiningDateMillis else member.joiningDateMillis,
                            designation = member.designation.ifBlank { result.designation }
                        )
                    )
                }
            }
            Triple(salariesToSave.size, result.arrears.size, result.extras.size)
        }.onSuccess { (salCount, arrCount, extCount) ->
            val total = salCount + arrCount + extCount
            if (total == 0) {
                showMessage("No Salary, DA Arrear, or Extra Income rows found in selected file.")
            } else {
                val parts = buildList {
                    if (salCount > 0) add("$salCount salary month${if (salCount > 1) "s" else ""}")
                    if (arrCount > 0) add("$arrCount DA arrear${if (arrCount > 1) "s" else ""}")
                    if (extCount > 0) add("$extCount misc/extra")
                }.joinToString(", ")
                showMessage("Imported $parts for $memberName.")
            }
        }.onFailure {
            showMessage("Salary CSV import failed: ${it.message}")
        }
    }

    fun exportSalaryBundlePdfToUri(uri: Uri, memberName: String?) = viewModelScope.launch {
        runCatching {
            val member = memberName?.let { n -> salaryMembers.value.find { it.name == n } }
            val label = memberName ?: "All Family Combined"
            val sList = if (memberName == null) salaryEntries.value else salaryEntries.value.filter { it.memberName == memberName }
            val aList = if (memberName == null) daArrears.value else daArrears.value.filter { it.memberName == memberName }
            val eList = if (memberName == null) extraIncomes.value else extraIncomes.value.filter { it.memberName == memberName }
            com.example.data.export.ExportImportManager.exportSalaryBundleToPdf(
                context = getApplication(),
                uri = uri,
                member = member,
                memberLabel = label,
                salaries = sList,
                arrears = aList,
                extras = eList
            )
        }.onSuccess { count ->
            showMessage("Exported $count Salary, DA & Misc records to PDF.")
        }.onFailure {
            showMessage("Salary PDF export failed: ${it.message}")
        }
    }

    // --- Recurring Bills, EMIs & SIPs ---
    fun saveRecurringItem(item: RecurringItemEntity) = viewModelScope.launch {
        db.recurringItemDao().upsert(item)
        showMessage("${item.title} reminder saved.")
    }

    fun toggleRecurringItemActive(item: RecurringItemEntity) = viewModelScope.launch {
        db.recurringItemDao().upsert(item.copy(isActive = !item.isActive))
    }

    fun deleteRecurringItem(id: Long) = viewModelScope.launch {
        db.recurringItemDao().deleteById(id)
        showMessage("Reminder removed.")
    }

    fun logRecurringItemNow(item: RecurringItemEntity) = viewModelScope.launch {
        val txType = if (item.type == "INCOME") "INCOME" else "EXPENSE"
        val tx = TransactionEntity(
            type = txType,
            amount = item.amount,
            category = item.category,
            merchantOrNote = "${item.title} (${item.type})",
            dateMillis = System.currentTimeMillis(),
            accountId = item.accountId,
            profileTag = item.profileTag,
            familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self"
        )
        db.transactionDao().upsert(tx)
        if (item.accountId > 0L) {
            val delta = if (txType == "INCOME") item.amount else -item.amount
            db.bankAccountDao().adjustBalance(item.accountId, delta)
        }
        db.recurringItemDao().upsert(item.copy(lastLoggedMonthKey = FinanceCalculators.currentMonthKey()))
        showMessage("Logged ${item.title} (${FinanceCalculators.formatInr(item.amount)}) & updated balance.")
    }

    // --- Insurance Policies & Lending ---
    fun saveInsurancePolicy(policy: InsurancePolicyEntity) = viewModelScope.launch {
        db.insuranceDao().upsert(policy)
        showMessage("${policy.insurerName} policy saved to Insurance Vault.")
    }

    fun deleteInsurancePolicy(id: Long) = viewModelScope.launch {
        db.insuranceDao().deleteById(id)
        showMessage("Policy removed.")
    }

    fun saveLendingEntry(entry: LendingEntryEntity) = viewModelScope.launch {
        db.lendingDao().upsert(entry)
        showMessage("Lending record updated.")
    }

    fun deleteLendingEntry(id: Long) = viewModelScope.launch {
        db.lendingDao().deleteById(id)
    }

    // --- Credit Card Bill Payment ---
    fun payCreditCardBill(
        card: BankAccountEntity,
        fromBank: BankAccountEntity,
        amount: Double
    ) = viewModelScope.launch {
        if (amount <= 0.0) return@launch
        val newCardBal = (card.balance - amount).coerceAtLeast(0.0)
        db.bankAccountDao().upsert(card.copy(balance = newCardBal))
        db.bankAccountDao().adjustBalance(fromBank.id, -amount)
        db.transactionDao().upsert(
            TransactionEntity(
                type = "TRANSFER",
                amount = amount,
                category = "Bills & Utilities",
                merchantOrNote = "Credit Card Bill Paid • ${card.accountLabel}",
                dateMillis = System.currentTimeMillis(),
                accountId = fromBank.id,
                toAccountId = card.id,
                profileTag = card.profileTag,
                familyMember = card.familyMember
            )
        )
        showMessage("Paid ${FinanceCalculators.formatInr(amount)} towards ${card.accountLabel} from ${fromBank.accountLabel}.")
    }

    // --- Net Worth History Snapshots ---
    fun saveNetWorthSnapshot(
        monthKey: String,
        totalAssets: Double,
        totalLiabilities: Double,
        banksTotal: Double,
        investmentsTotal: Double,
        cryptoTotal: Double,
        profileTag: String = preferences.value.activeProfile.let { if (it == "All") "Personal" else it },
        silent: Boolean = false
    ) = viewModelScope.launch {
        if (monthKey.isBlank()) return@launch
        val existing = db.netWorthSnapshotDao().getByMonthAndProfile(monthKey, profileTag)
        val nw = totalAssets - totalLiabilities
        db.netWorthSnapshotDao().upsert(
            NetWorthSnapshotEntity(
                id = existing?.id ?: 0L,
                monthKey = monthKey,
                recordedAtMillis = System.currentTimeMillis(),
                totalAssets = totalAssets,
                totalLiabilities = totalLiabilities,
                netWorth = nw,
                banksTotal = banksTotal,
                investmentsTotal = investmentsTotal,
                cryptoTotal = cryptoTotal,
                profileTag = profileTag
            )
        )
        if (!silent) {
            showMessage("Net Worth snapshot saved for $monthKey.")
        }
    }

    fun deleteNetWorthSnapshot(id: Long) = viewModelScope.launch {
        db.netWorthSnapshotDao().deleteById(id)
        showMessage("Snapshot removed.")
    }

    // --- Family Emergency Wealth Dossier PDF Export ---
    fun exportWealthDossierPdf(uri: Uri, maskSensitive: Boolean = false) = viewModelScope.launch {
        runCatching {
            com.example.data.export.WealthDossierPdfExporter.exportToUri(
                context = getApplication(),
                uri = uri,
                profileLabel = preferences.value.activeProfile,
                bankAccounts = bankAccounts.value,
                investments = investments.value,
                cryptoHoldings = cryptoHoldings.value,
                insurancePolicies = insurancePolicies.value,
                loans = loans.value,
                lendingEntries = lendingEntries.value,
                goals = financialGoals.value,
                maskSensitive = maskSensitive
            )
        }.onSuccess { pages ->
            showMessage("Family Emergency Wealth Dossier exported ($pages page${if (pages == 1) "" else "s"} PDF).")
        }.onFailure { err ->
            showMessage("Dossier PDF export failed: ${err.message}")
        }
    }

    // --- AES-256 Encrypted Backup & Restore ---
    fun refreshLocalSnapshots() {
        _localSnapshots.value = VaultCryptoManager.listLocalSnapshots(getApplication())
    }

    fun createLocalEncryptedSnapshot(password: String) = viewModelScope.launch {
        val resolvedPwd = resolveBackupPassword(password)
        if (resolvedPwd.length < 4) {
            showMessage("Enter or save an encryption password (4+ chars) first.")
            return@launch
        }
        if (preferences.value.rememberBackupPassword) {
            com.example.data.security.FreeCloudSyncManager.storeAutoBackupPasswordSecurely(getApplication(), resolvedPwd)
        }
        runCatching {
            VaultCryptoManager.saveLocalEncryptedSnapshot(getApplication(), db, resolvedPwd)
        }.onSuccess { info ->
            prefsRepo.recordBackupMetadata(info.sizeBytes, "Local Encrypted Snapshot")
            refreshLocalSnapshots()
            showMessage("AES-256 encrypted snapshot saved (${(info.sizeBytes / 1024).coerceAtLeast(1)} KB).")
        }.onFailure {
            showMessage("Encryption failed: ${it.message}")
        }
    }

    fun exportEncryptedBackupToUri(uri: Uri, password: String) = viewModelScope.launch {
        val resolvedPwd = resolveBackupPassword(password)
        if (resolvedPwd.length < 4) {
            showMessage("Enter or save an encryption password (4+ chars) first.")
            return@launch
        }
        if (preferences.value.rememberBackupPassword) {
            com.example.data.security.FreeCloudSyncManager.storeAutoBackupPasswordSecurely(getApplication(), resolvedPwd)
        }
        runCatching {
            VaultCryptoManager.exportEncryptedToUri(getApplication(), db, uri, resolvedPwd)
        }.onSuccess { bytes ->
            prefsRepo.recordBackupMetadata(bytes, "Google Drive / External Vault")
            showMessage("AES-256 encrypted backup exported (${(bytes / 1024).coerceAtLeast(1)} KB).")
        }.onFailure {
            showMessage("Backup export failed: ${it.message}")
        }
    }

    fun restoreEncryptedFromUri(uri: Uri, password: String) = viewModelScope.launch {
        if (preferences.value.isFamilyMemberRestrictedMode) {
            showMessage("Restore/overwrite is blocked in Family Member mode. Only the Wealth Owner can restore.")
            return@launch
        }
        val resolvedPwd = resolveBackupPassword(password)
        if (resolvedPwd.length < 4) {
            showMessage("Enter or save your backup password/PIN first to decrypt.")
            return@launch
        }
        if (preferences.value.rememberBackupPassword) {
            com.example.data.security.FreeCloudSyncManager.storeAutoBackupPasswordSecurely(getApplication(), resolvedPwd)
        }
        runCatching {
            VaultCryptoManager.restoreFromUri(getApplication(), db, uri, resolvedPwd)
        }.onSuccess { count ->
            showMessage("Decrypted & restored $count records successfully.")
        }.onFailure {
            showMessage("Restore failed — verify backup password/PIN.")
        }
    }

    fun restoreFromLocalSnapshot(filePath: String, password: String) = viewModelScope.launch {
        if (preferences.value.isFamilyMemberRestrictedMode) {
            showMessage("Restore/overwrite is blocked in Family Member mode. Only the Wealth Owner can restore.")
            return@launch
        }
        val resolvedPwd = resolveBackupPassword(password)
        if (resolvedPwd.length < 4) {
            showMessage("Enter or save your backup password/PIN first to decrypt.")
            return@launch
        }
        runCatching {
            val bytes = withContext(Dispatchers.IO) { File(filePath).readBytes() }
            VaultCryptoManager.restoreFromEncryptedBytes(getApplication(), db, bytes, resolvedPwd)
        }.onSuccess { count ->
            showMessage("Snapshot decrypted & restored ($count records).")
        }.onFailure {
            showMessage("Decryption failed — wrong backup password/PIN.")
        }
    }

    fun deleteLocalSnapshot(filePath: String) {
        if (preferences.value.isFamilyMemberRestrictedMode) {
            showMessage("Deleting backup snapshots is blocked in Family Member mode.")
            return
        }
        File(filePath).delete()
        refreshLocalSnapshots()
        showMessage("Snapshot deleted.")
    }

    // --- Subscriptions & Auto-Debit Burn Radar ---
    fun saveSubscription(item: SubscriptionEntity) = viewModelScope.launch {
        db.subscriptionDao().upsert(item)
        showMessage("${item.name} subscription saved.")
    }

    fun toggleSubscriptionActive(item: SubscriptionEntity) = viewModelScope.launch {
        db.subscriptionDao().upsert(item.copy(isActive = !item.isActive))
    }

    fun deleteSubscription(id: Long) = viewModelScope.launch {
        db.subscriptionDao().deleteById(id)
        showMessage("Subscription removed.")
    }

    fun logSubscriptionPaymentNow(item: SubscriptionEntity) = logSubscriptionPayment(item, null)

    fun logSubscriptionPayment(item: SubscriptionEntity, accountId: Long? = null) = viewModelScope.launch {
        val resolvedAccountId = accountId
        db.transactionDao().upsert(
            TransactionEntity(
                type = "EXPENSE",
                amount = item.amount,
                category = "Bills & Utilities",
                merchantOrNote = "${item.name} (${item.billingCycle} Subscription)",
                dateMillis = System.currentTimeMillis(),
                accountId = resolvedAccountId ?: 0L,
                profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal",
                familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self"
            )
        )
        if (resolvedAccountId != null && resolvedAccountId > 0L && item.amount > 0.0) {
            db.bankAccountDao().adjustBalance(resolvedAccountId, -item.amount)
        }
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = if (item.nextBillingMillis > 0L) item.nextBillingMillis else System.currentTimeMillis()
            when (item.billingCycle) {
                "YEARLY" -> add(java.util.Calendar.YEAR, 1)
                "QUARTERLY" -> add(java.util.Calendar.MONTH, 3)
                else -> add(java.util.Calendar.MONTH, 1)
            }
        }
        db.subscriptionDao().upsert(item.copy(nextBillingMillis = cal.timeInMillis))
        com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
        showMessage("Logged ${item.name} (${FinanceCalculators.formatInr(item.amount)}) & advanced renewal date.")
    }

    // --- Capital Gains & Dividend Log ---
    fun saveCapitalGainDividend(item: CapitalGainDividendEntity) = viewModelScope.launch {
        db.capitalGainDividendDao().upsert(item)
        showMessage("${item.assetName} tax record saved.")
    }

    fun deleteCapitalGainDividend(id: Long) = viewModelScope.launch {
        db.capitalGainDividendDao().deleteById(id)
        showMessage("Tax record deleted.")
    }

    // --- Vehicle & Home Maintenance Log ---
    fun saveMaintenanceLog(item: MaintenanceLogEntity, alsoLogExpense: Boolean = false) = viewModelScope.launch {
        db.maintenanceLogDao().upsert(item)
        if (alsoLogExpense && item.amount > 0.0) {
            val cat = if (item.assetCategory == "VEHICLE") "Travel" else "Rent & Home"
            db.transactionDao().upsert(
                TransactionEntity(
                    type = "EXPENSE",
                    amount = item.amount,
                    category = cat,
                    merchantOrNote = "${item.assetName} • ${item.serviceType.replace('_', ' ')}",
                    dateMillis = item.dateMillis,
                    profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal",
                    familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self"
                )
            )
            com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
        }
        showMessage("${item.assetName} maintenance entry saved.")
    }

    fun deleteMaintenanceLog(id: Long) = viewModelScope.launch {
        db.maintenanceLogDao().deleteById(id)
        showMessage("Maintenance entry deleted.")
    }

    // --- Document & Warranty Vault ---
    fun saveDocumentVaultItem(item: DocumentVaultEntity) = viewModelScope.launch {
        db.documentVaultDao().upsert(item)
        showMessage("${item.title} saved to Document Vault.")
    }

    fun deleteDocumentVaultItem(id: Long) = viewModelScope.launch {
        db.documentVaultDao().deleteById(id)
        showMessage("Document removed from Vault.")
    }

    // --- Multi-Account Self-Transfer & ATM Cash Withdrawal Reconciler ---
    fun performSelfTransfer(
        fromAccountId: Long,
        toAccountId: Long?,
        amount: Double,
        isAtmWithdrawal: Boolean,
        note: String = ""
    ) = viewModelScope.launch {
        val allAccounts = db.bankAccountDao().getAllOnce()
        val fromAcc = allAccounts.firstOrNull { it.id == fromAccountId }
        if (fromAcc == null) {
            showMessage("Source account not found.")
            return@launch
        }
        val toAcc = toAccountId?.let { id -> allAccounts.firstOrNull { it.id == id } }
        performSelfTransferInternal(fromAcc, toAcc, amount, isAtmWithdrawal, note)
    }

    fun performSelfTransfer(
        fromAccount: BankAccountEntity,
        toAccount: BankAccountEntity?,
        amount: Double,
        isAtmWithdrawal: Boolean,
        note: String = ""
    ) = viewModelScope.launch {
        performSelfTransferInternal(fromAccount, toAccount, amount, isAtmWithdrawal, note)
    }

    private suspend fun performSelfTransferInternal(
        fromAccount: BankAccountEntity,
        toAccount: BankAccountEntity?,
        amount: Double,
        isAtmWithdrawal: Boolean,
        note: String
    ) {
        if (amount <= 0.0) {
            showMessage("Enter a valid transfer amount.")
            return
        }
        val targetAcc = if (isAtmWithdrawal && toAccount == null) {
            val existingCash = db.bankAccountDao().getAllOnce().firstOrNull { it.accountType == "CASH" }
            if (existingCash != null) {
                existingCash
            } else {
                val newCash = BankAccountEntity(
                    bankCode = "CASH",
                    bankName = "Cash Wallet",
                    accountLabel = "Cash in Hand",
                    accountType = "CASH",
                    balance = 0.0,
                    profileTag = fromAccount.profileTag,
                    familyMember = fromAccount.familyMember
                )
                val newId = db.bankAccountDao().upsert(newCash)
                newCash.copy(id = newId)
            }
        } else {
            toAccount
        }

        if (targetAcc == null || targetAcc.id == fromAccount.id) {
            showMessage("Select a different destination account.")
            return
        }

        db.bankAccountDao().adjustBalance(fromAccount.id, -amount)
        db.bankAccountDao().adjustBalance(targetAcc.id, +amount)

        val defaultNote = if (isAtmWithdrawal) {
            "ATM Cash Withdrawal (${fromAccount.accountLabel} → ${targetAcc.accountLabel})"
        } else {
            "Self Transfer (${fromAccount.accountLabel} → ${targetAcc.accountLabel})"
        }
        db.transactionDao().upsert(
            TransactionEntity(
                type = "TRANSFER",
                amount = amount,
                category = "Self Transfer",
                merchantOrNote = note.trim().ifBlank { defaultNote },
                dateMillis = System.currentTimeMillis(),
                accountId = fromAccount.id,
                toAccountId = targetAcc.id,
                profileTag = fromAccount.profileTag,
                familyMember = fromAccount.familyMember
            )
        )
        showMessage("Transferred ${FinanceCalculators.formatInr(amount)} from ${fromAccount.accountLabel} to ${targetAcc.accountLabel}.")
    }

    // --- CA Tax Summary PDF Export ---
    fun exportCaTaxSummaryPdf(uri: Uri) = viewModelScope.launch {
        val pack = com.example.domain.TaxAndInsightsEngine.computeTaxDeductionPack(
            salaryEntries = salaryEntries.value,
            extraIncomes = extraIncomes.value,
            investments = investments.value,
            insurancePolicies = insurancePolicies.value,
            loans = loans.value,
            capitalGainsDividends = capitalGainsDividends.value
        )
        com.example.data.export.CaTaxSummaryPdfExporter.exportToUri(
            context = getApplication(),
            uri = uri,
            pack = pack,
            capitalGainsItems = capitalGainsDividends.value
        ).onSuccess {
            showMessage("CA Tax Summary PDF exported for ${pack.financialYearLabel}.")
        }.onFailure { err ->
            showMessage("CA Tax PDF export failed: ${err.message}")
        }
    }

    // --- Offline Reminders, Sensitive-Action Biometric Gate, Auto-Backup & 100% Free Cloud Sync ---
    fun setBiometricForSensitiveActions(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setBiometricForSensitiveActions(enabled)
        showMessage(
            if (enabled) "Biometric check enabled for exports & sensitive actions."
            else "Sensitive-action biometric prompt disabled."
        )
    }

    fun setOfflineRemindersEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setOfflineRemindersEnabled(enabled)
        com.example.notifications.OfflineReminderScheduler.scheduleDailyReminders(getApplication(), enabled)
        showMessage(
            if (enabled) "Offline daily bill, EMI & renewal reminders scheduled."
            else "Offline reminders paused."
        )
    }

    fun runOfflineReminderCheckNow() = viewModelScope.launch {
        val count = com.example.notifications.OfflineReminderScheduler.checkAndPostReminders(
            context = getApplication(),
            isManualTest = true
        )
        showMessage(
            if (count > 0) "Posted notification for $count upcoming due item(s)."
            else "No bills due in next 3 days — confirmation notification posted."
        )
    }

    fun configureAutoBackupSchedule(intervalDays: Int, password: String? = null) = viewModelScope.launch {
        if (intervalDays > 0 && !password.isNullOrBlank()) {
            if (password.length < 4) {
                showMessage("Backup password must be at least 4 characters.")
                return@launch
            }
            com.example.data.security.FreeCloudSyncManager.storeAutoBackupPasswordSecurely(getApplication(), password)
        } else if (intervalDays == 0) {
            com.example.data.security.FreeCloudSyncManager.clearAutoBackupPassword(getApplication())
        }
        prefsRepo.setAutoBackupIntervalDays(intervalDays)
        val label = when (intervalDays) {
            1 -> "Daily"
            7 -> "Weekly"
            else -> "Off"
        }
        showMessage("Auto-scheduled local AES-256 backup: $label.")
        if (intervalDays > 0) runAutoBackupIfDue(force = false)
    }

    private suspend fun runAutoBackupIfDue(force: Boolean = false) {
        val prefs = preferences.value
        if (prefs.autoBackupIntervalDays <= 0) return
        val pwd = com.example.data.security.FreeCloudSyncManager.readAutoBackupPasswordSecurely(getApplication()) ?: return
        val intervalMs = prefs.autoBackupIntervalDays * 24L * 3600L * 1000L
        val elapsed = System.currentTimeMillis() - prefs.lastBackupMillis
        if (!force && prefs.lastBackupMillis > 0L && elapsed < intervalMs) return

        runCatching {
            val info = VaultCryptoManager.saveLocalEncryptedSnapshot(getApplication(), db, pwd)
            prefsRepo.recordBackupMetadata(info.sizeBytes, "Auto Local AES-256 Snapshot")
            refreshLocalSnapshots()
            if (prefs.linkedSyncUri.isNotBlank()) {
                com.example.data.security.FreeCloudSyncManager.pushEncryptedSync(
                    context = getApplication(),
                    db = db,
                    uriString = prefs.linkedSyncUri,
                    password = pwd
                ).onSuccess {
                    prefsRepo.recordCloudSyncTimestamp()
                }
            }
        }
    }

    fun linkFreeCloudSyncFile(uri: Uri, label: String, password: String) = viewModelScope.launch {
        if (password.length < 4) {
            showMessage("Enter a sync password (4+ chars) to encrypt your Drive/folder sync file.")
            return@launch
        }
        com.example.data.security.FreeCloudSyncManager.takePersistableAccess(getApplication(), uri)
        com.example.data.security.FreeCloudSyncManager.storeAutoBackupPasswordSecurely(getApplication(), password)
        prefsRepo.saveLinkedSyncFile(uri.toString(), label)
        com.example.data.security.FreeCloudSyncManager.pushEncryptedSync(
            context = getApplication(),
            db = db,
            uriString = uri.toString(),
            password = password
        ).onSuccess { bytes ->
            prefsRepo.recordCloudSyncTimestamp()
            prefsRepo.recordBackupMetadata(bytes, "Free Sync • $label")
            showMessage("Linked & synced encrypted vault (${bytes / 1024} KB) to $label.")
        }.onFailure { err ->
            showMessage("Linked file, but initial sync failed: ${err.message}")
        }
    }

    fun pushFreeCloudSyncNow(passwordOverride: String = "") = viewModelScope.launch {
        val uriStr = preferences.value.linkedSyncUri
        if (uriStr.isBlank()) {
            showMessage("Link a Google Drive / OneDrive / folder sync file first.")
            return@launch
        }
        val pwd = passwordOverride.takeIf { it.length >= 4 }
            ?: com.example.data.security.FreeCloudSyncManager.readAutoBackupPasswordSecurely(getApplication())
        if (pwd.isNullOrBlank()) {
            showMessage("Enter your sync encryption password first.")
            return@launch
        }
        com.example.data.security.FreeCloudSyncManager.pushEncryptedSync(getApplication(), db, uriStr, pwd)
            .onSuccess { bytes ->
                prefsRepo.recordCloudSyncTimestamp()
                prefsRepo.recordBackupMetadata(bytes, "Free Sync • ${preferences.value.linkedSyncLabel}")
                showMessage("Pushed encrypted sync (${bytes / 1024} KB) successfully.")
            }
            .onFailure { err ->
                showMessage("Sync push failed: ${err.message}")
            }
    }

    fun pullFreeCloudSyncNow(passwordOverride: String = "") = viewModelScope.launch {
        if (preferences.value.isFamilyMemberRestrictedMode) {
            showMessage("Pull/overwrite sync is blocked in Family Member mode. Only the Wealth Owner can overwrite local data.")
            return@launch
        }
        val uriStr = preferences.value.linkedSyncUri
        if (uriStr.isBlank()) {
            showMessage("Link a Google Drive / OneDrive / folder sync file first.")
            return@launch
        }
        val pwd = passwordOverride.takeIf { it.length >= 4 }
            ?: com.example.data.security.FreeCloudSyncManager.readAutoBackupPasswordSecurely(getApplication())
        if (pwd.isNullOrBlank()) {
            showMessage("Enter your sync encryption password to decrypt.")
            return@launch
        }
        com.example.data.security.FreeCloudSyncManager.pullEncryptedSync(getApplication(), db, uriStr, pwd)
            .onSuccess { count ->
                prefsRepo.recordCloudSyncTimestamp()
                com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
                showMessage("Pulled & decrypted $count records from your sync file.")
            }
            .onFailure {
                showMessage("Sync pull failed — verify password or re-link file.")
            }
    }

    fun unlinkFreeCloudSyncFile() = viewModelScope.launch {
        if (preferences.value.isFamilyMemberRestrictedMode) {
            showMessage("Unlinking sync is blocked in Family Member mode.")
            return@launch
        }
        prefsRepo.saveLinkedSyncFile("", "")
        showMessage("Unlinked cloud sync file.")
    }

    fun refreshExpenseWidget() {
        com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
    }

    fun prepareShareSyncIntent(
        passwordOverride: String = "",
        onReady: (android.content.Intent) -> Unit
    ) = viewModelScope.launch {
        val pwd = passwordOverride.takeIf { it.length >= 4 }
            ?: com.example.data.security.FreeCloudSyncManager.readAutoBackupPasswordSecurely(getApplication())
        if (pwd.isNullOrBlank()) {
            showMessage("Enter an encryption password (4+ chars) before sharing.")
            return@launch
        }
        com.example.data.security.FreeCloudSyncManager.buildShareSyncIntent(getApplication(), db, pwd)
            .onSuccess { intent ->
                onReady(intent)
            }
            .onFailure { err ->
                showMessage("Could not prepare encrypted share file: ${err.message}")
            }
    }

    fun setExpensesOnlyMode(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setExpensesOnlyMode(enabled)
        showMessage(
            if (enabled) "Expenses-Only Mode active — other tabs hidden. Re-enable anytime in Settings."
            else "All tabs restored."
        )
    }

    fun addCustomFamilyMember(memberName: String) = viewModelScope.launch {
        val cleaned = FinanceCalculators.capitalizeAfterSpaces(memberName).trim().replace("|", "")
        if (cleaned.isBlank()) return@launch
        if (cleaned.equals("All", ignoreCase = true)) {
            showMessage("\"All\" is reserved for showing all members.")
            return@launch
        }
        prefsRepo.addCustomFamilyMember(cleaned)
        prefsRepo.setActiveFamilyMember(cleaned)
        showMessage("Added & switched to $cleaned.")
    }

    fun renameCustomFamilyMember(oldName: String, newName: String) = viewModelScope.launch {
        val cleanedOld = oldName.trim()
        val cleanedNew = FinanceCalculators.capitalizeAfterSpaces(newName).trim().replace("|", "")
        if (cleanedOld.isBlank() || cleanedNew.isBlank()) {
            showMessage("Enter a valid member name.")
            return@launch
        }
        if (cleanedOld.equals("Self", ignoreCase = true)) {
            showMessage("\"Self\" is the primary account member and stays as Self.")
            return@launch
        }
        if (cleanedNew.equals("All", ignoreCase = true) || cleanedNew.equals("Self", ignoreCase = true)) {
            showMessage("Choose a name other than \"Self\" or \"All\".")
            return@launch
        }
        if (cleanedOld == cleanedNew) {
            showMessage("Member name is unchanged.")
            return@launch
        }

        val ok = prefsRepo.renameCustomFamilyMember(cleanedOld, cleanedNew)
        if (!ok) {
            showMessage("A family member named \"$cleanedNew\" already exists.")
            return@launch
        }

        val updatedTxs = withContext(Dispatchers.IO) {
            val matchingTxs = db.transactionDao().getByFamilyMember(cleanedOld)
            db.transactionDao().renameFamilyMember(cleanedOld, cleanedNew)
            db.bankAccountDao().renameFamilyMember(cleanedOld, cleanedNew)
            db.investmentDao().renameFamilyMember(cleanedOld, cleanedNew)
            db.cryptoDao().renameFamilyMember(cleanedOld, cleanedNew)
            db.loanDao().renameFamilyMember(cleanedOld, cleanedNew)
            db.financialGoalDao().renameFamilyMember(cleanedOld, cleanedNew)
            db.insuranceDao().renameCoveredMember(cleanedOld, cleanedNew)

            // Migrate member spend limit if present
            val limits = db.memberSpendLimitDao().getAllOnce()
            val oldLimit = limits.firstOrNull { it.memberName.equals(cleanedOld, ignoreCase = true) }
            if (oldLimit != null) {
                val hasNewLimit = limits.any { it.memberName.equals(cleanedNew, ignoreCase = true) }
                db.memberSpendLimitDao().deleteByMember(oldLimit.memberName)
                if (!hasNewLimit) {
                    db.memberSpendLimitDao().upsert(oldLimit.copy(memberName = cleanedNew))
                }
            }

            // Rename matching salary profile & entries if present without collision
            val salaryMembers = db.salaryMemberDao().getAllOnce()
            val matchingSal = salaryMembers.firstOrNull { it.name.equals(cleanedOld, ignoreCase = true) && !it.isDefaultSelf }
            val salCollision = salaryMembers.any { it.name.equals(cleanedNew, ignoreCase = true) && it.id != matchingSal?.id }
            if (matchingSal != null && !salCollision) {
                db.salaryMemberDao().upsert(matchingSal.copy(name = cleanedNew))
                db.salaryDao().renameMember(matchingSal.name, cleanedNew)
                db.daArrearDao().renameMember(matchingSal.name, cleanedNew)
                db.extraIncomeDao().renameMember(matchingSal.name, cleanedNew)
            }

            matchingTxs.map { it.copy(familyMember = cleanedNew) }
        }

        // Propagate renamed member tag to Firestore live expense sync if linked
        updatedTxs.forEach { tx -> onLiveSyncTransactionSaved?.invoke(tx) }
        com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
        showMessage("Renamed \"$cleanedOld\" to \"$cleanedNew\" (${updatedTxs.size} expense(s) updated).")
    }

    fun deleteCustomFamilyMember(memberName: String) = viewModelScope.launch {
        val cleaned = memberName.trim()
        if (cleaned.isBlank() || cleaned.equals("Self", ignoreCase = true) || cleaned.equals("All", ignoreCase = true)) {
            showMessage("\"Self\" is the primary member and cannot be deleted.")
            return@launch
        }

        val removed = prefsRepo.deleteCustomFamilyMember(cleaned)
        if (!removed) {
            showMessage("Member \"$cleaned\" was not found.")
            return@launch
        }

        val movedTxs = withContext(Dispatchers.IO) {
            val matchingTxs = db.transactionDao().getByFamilyMember(cleaned)
            db.transactionDao().renameFamilyMember(cleaned, "Self")
            db.bankAccountDao().renameFamilyMember(cleaned, "Self")
            db.investmentDao().renameFamilyMember(cleaned, "Self")
            db.cryptoDao().renameFamilyMember(cleaned, "Self")
            db.loanDao().renameFamilyMember(cleaned, "Self")
            db.financialGoalDao().renameFamilyMember(cleaned, "Self")
            db.insuranceDao().renameCoveredMember(cleaned, "Self")

            // Remove old spend limit for deleted member
            val limits = db.memberSpendLimitDao().getAllOnce()
            limits.filter { it.memberName.equals(cleaned, ignoreCase = true) }.forEach {
                db.memberSpendLimitDao().deleteByMember(it.memberName)
            }

            matchingTxs.map { it.copy(familyMember = "Self") }
        }

        // Propagate reassigned expenses ("Self") to Firestore live expense sync if linked
        movedTxs.forEach { tx -> onLiveSyncTransactionSaved?.invoke(tx) }
        com.example.widget.QuickExpenseWidgetProvider.refreshAll(getApplication())
        showMessage("Deleted \"$cleaned\". All ${movedTxs.size} expense(s) moved under Self.")
    }

    // --- Custom Expense Categories Manager ---
    fun saveCustomCategoryConfig(
        name: String,
        colorArgb: Long = 0xFF0EA5E9L,
        isHidden: Boolean = false,
        isCustom: Boolean = true
    ) = viewModelScope.launch {
        val cleaned = FinanceCalculators.capitalizeAfterSpaces(name).trim()
        if (cleaned.isBlank()) return@launch
        db.customCategoryDao().upsert(
            CustomCategoryEntity(
                name = cleaned,
                colorArgb = colorArgb,
                isHidden = isHidden,
                isCustom = isCustom
            )
        )
        showMessage(if (isHidden) "Category \"$cleaned\" hidden." else "Category \"$cleaned\" saved.")
    }

    fun deleteCustomCategoryConfig(name: String) = viewModelScope.launch {
        db.customCategoryDao().deleteByName(name)
        showMessage("Removed custom category \"$name\".")
    }

    // --- Member-Wise Spend Limits ---
    fun saveMemberSpendLimit(memberName: String, monthlyLimit: Double) = viewModelScope.launch {
        val cleaned = memberName.trim()
        if (cleaned.isBlank()) return@launch
        if (monthlyLimit <= 0.0) {
            db.memberSpendLimitDao().deleteByMember(cleaned)
            showMessage("Removed monthly spend limit for $cleaned.")
        } else {
            db.memberSpendLimitDao().upsert(MemberSpendLimitEntity(cleaned, monthlyLimit))
            showMessage("Set ${FinanceCalculators.formatCompactInr(monthlyLimit)}/mo limit for $cleaned.")
        }
    }

    // --- Daily Utility Attendance & Bill Tracker (Milk, Maid, Tiffin, Newspaper) ---
    fun saveUtilityService(service: UtilityServiceEntity) = viewModelScope.launch {
        db.utilityServiceDao().upsert(service)
        showMessage("${service.name} utility saved.")
    }

    fun deleteUtilityService(id: Long) = viewModelScope.launch {
        db.utilityAttendanceDao().deleteForService(id)
        db.utilityServiceDao().deleteById(id)
        showMessage("Utility service deleted.")
    }

    fun setUtilityDayQuantity(
        serviceId: Long,
        year: Int,
        monthOneBased: Int,
        day: Int,
        quantity: Double
    ) = viewModelScope.launch {
        val dateKey = com.example.domain.HouseholdPlanningEngine.formatDateKey(year, monthOneBased, day)
        val monthKey = com.example.domain.HouseholdPlanningEngine.formatMonthKey(year, monthOneBased)
        val existing = db.utilityAttendanceDao().findEntry(serviceId, dateKey)
        db.utilityAttendanceDao().upsert(
            UtilityAttendanceEntity(
                id = existing?.id ?: 0L,
                serviceId = serviceId,
                dateKey = dateKey,
                monthKey = monthKey,
                quantity = quantity.coerceAtLeast(0.0),
                note = existing?.note ?: ""
            )
        )
    }

    fun fillUtilityMonthDefault(service: UtilityServiceEntity, year: Int, monthOneBased: Int) = viewModelScope.launch {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, year)
            set(java.util.Calendar.MONTH, (monthOneBased - 1).coerceIn(0, 11))
            set(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val todayCal = java.util.Calendar.getInstance()
        val maxDay = if (todayCal.get(java.util.Calendar.YEAR) == year &&
            todayCal.get(java.util.Calendar.MONTH) == (monthOneBased - 1)
        ) {
            todayCal.get(java.util.Calendar.DAY_OF_MONTH)
        } else {
            daysInMonth
        }
        val monthKey = com.example.domain.HouseholdPlanningEngine.formatMonthKey(year, monthOneBased)
        var filled = 0
        for (d in 1..maxDay) {
            val dateKey = com.example.domain.HouseholdPlanningEngine.formatDateKey(year, monthOneBased, d)
            if (db.utilityAttendanceDao().findEntry(service.id, dateKey) == null) {
                db.utilityAttendanceDao().upsert(
                    UtilityAttendanceEntity(
                        serviceId = service.id,
                        dateKey = dateKey,
                        monthKey = monthKey,
                        quantity = service.defaultDailyQty.coerceAtLeast(0.5)
                    )
                )
                filled++
            }
        }
        showMessage("Marked $filled day(s) as ${service.defaultDailyQty} ${service.unitLabel} for ${service.name}.")
    }

    fun logUtilityMonthBillAsExpense(service: UtilityServiceEntity, monthLabel: String, billAmount: Double) =
        viewModelScope.launch {
            if (billAmount <= 0.0) {
                showMessage("Calculated bill is 0 — mark delivery/attendance days first.")
                return@launch
            }
            db.transactionDao().upsert(
                TransactionEntity(
                    type = "EXPENSE",
                    amount = billAmount,
                    category = "Bills & Utilities",
                    merchantOrNote = "${service.name} Bill ($monthLabel)",
                    dateMillis = System.currentTimeMillis(),
                    profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal",
                    familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self",
                    tags = "#UtilityBill"
                )
            )
            refreshExpenseWidget()
            showMessage("Logged ${service.name} bill (${FinanceCalculators.formatCompactInr(billAmount)}) as expense.")
        }

    // --- Reimbursable Expense Status Toggle ---
    fun cycleTransactionReimbursement(tx: TransactionEntity) = viewModelScope.launch {
        val next = when (tx.reimbursementStatus) {
            "PENDING" -> "REIMBURSED"
            "REIMBURSED" -> "PENDING"
            else -> "PENDING"
        }
        db.transactionDao().upsert(tx.copy(reimbursementStatus = next))
        showMessage(
            if (next == "REIMBURSED") "Marked \"${tx.merchantOrNote.ifBlank { tx.category }}\" as Reimbursed."
            else "Marked \"${tx.merchantOrNote.ifBlank { tx.category }}\" as Pending Reimbursement."
        )
    }

    // --- Household Expense Report Exports (PDF & CSV) ---
    fun exportHouseholdExpensePdf(
        uri: Uri,
        periodLabel: String,
        reportTransactions: List<TransactionEntity>
    ) = viewModelScope.launch {
        runCatching {
            val members = FinanceCalculators.parseFamilyMembers(preferences.value.customFamilyMembersCsv, includeAll = false)
            com.example.data.export.HouseholdExpenseReportExporter.exportPdf(
                context = getApplication(),
                uri = uri,
                periodLabel = periodLabel,
                transactions = reportTransactions,
                memberLimits = memberSpendLimits.value,
                familyMembers = members
            )
        }.onSuccess { count ->
            showMessage("Exported Household Expense PDF ($count entries) for $periodLabel.")
        }.onFailure { err ->
            showMessage("PDF export failed: ${err.message}")
        }
    }

    fun exportHouseholdExpenseCsv(
        uri: Uri,
        reportTransactions: List<TransactionEntity>
    ) = viewModelScope.launch {
        runCatching {
            com.example.data.export.HouseholdExpenseReportExporter.exportCsv(
                context = getApplication(),
                uri = uri,
                transactions = reportTransactions
            )
        }.onSuccess { count ->
            showMessage("Exported Household Expense CSV ($count entries).")
        }.onFailure { err ->
            showMessage("CSV export failed: ${err.message}")
        }
    }

    // --- Annual Sinking-Fund Buckets ---
    fun saveSinkingFund(fund: SinkingFundEntity) = viewModelScope.launch {
        db.sinkingFundDao().upsert(fund)
        showMessage("${fund.name} sinking fund saved.")
    }

    fun depositToSinkingFund(fund: SinkingFundEntity, depositAmount: Double, alsoLogExpense: Boolean) =
        viewModelScope.launch {
            if (depositAmount <= 0.0) return@launch
            db.sinkingFundDao().upsert(fund.copy(savedAmount = fund.savedAmount + depositAmount))
            if (alsoLogExpense) {
                db.transactionDao().upsert(
                    TransactionEntity(
                        type = "EXPENSE",
                        amount = depositAmount,
                        category = "Investments",
                        merchantOrNote = "Sinking Fund Deposit: ${fund.name}",
                        dateMillis = System.currentTimeMillis(),
                        profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal",
                        familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self",
                        tags = "#SinkingFund"
                    )
                )
                refreshExpenseWidget()
            }
            showMessage("Added ${FinanceCalculators.formatCompactInr(depositAmount)} to ${fund.name}.")
        }

    fun deleteSinkingFund(id: Long) = viewModelScope.launch {
        db.sinkingFundDao().deleteById(id)
        showMessage("Sinking fund deleted.")
    }

    // --- Bank Lockers (Wealth) ---
    fun saveBankLocker(locker: BankLockerEntity) = viewModelScope.launch {
        db.bankLockerDao().upsert(locker)
        showMessage("${locker.bankName} locker saved.")
    }

    fun logBankLockerVisitToday(locker: BankLockerEntity) = viewModelScope.launch {
        db.bankLockerDao().upsert(locker.copy(lastVisitedMillis = System.currentTimeMillis()))
        showMessage("Logged locker visit today for ${locker.bankName}.")
    }

    fun deleteBankLocker(id: Long) = viewModelScope.launch {
        db.bankLockerDao().deleteById(id)
        showMessage("Bank locker removed.")
    }

    // --- Real Estate Properties (Wealth) ---
    fun saveProperty(property: PropertyEntity) = viewModelScope.launch {
        db.propertyDao().upsert(property)
        showMessage("${property.name} saved to Property Portfolio.")
    }

    fun deleteProperty(id: Long) = viewModelScope.launch {
        db.propertyDao().deleteById(id)
        showMessage("Property removed.")
    }

    fun logPropertyRentIncome(property: PropertyEntity) = viewModelScope.launch {
        if (property.monthlyRentIncome <= 0.0) {
            showMessage("Set monthly rent amount on this property first.")
            return@launch
        }
        val monthLabel = SimpleDateFormat("MMM yyyy", Locale.US).format(Date())
        db.transactionDao().upsert(
            TransactionEntity(
                type = "INCOME",
                amount = property.monthlyRentIncome,
                category = "Rental income",
                merchantOrNote = buildString {
                    append("${property.name} Rent ($monthLabel)")
                    if (property.tenantName.isNotBlank()) append(" • ${property.tenantName}")
                },
                dateMillis = System.currentTimeMillis(),
                profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal",
                familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self",
                tags = "#PropertyRent"
            )
        )
        refreshExpenseWidget()
        showMessage("Logged ${FinanceCalculators.formatCompactInr(property.monthlyRentIncome)} rental income for ${property.name}.")
    }

    fun logPropertyTaxExpense(property: PropertyEntity) = viewModelScope.launch {
        if (property.annualPropertyTax <= 0.0) {
            showMessage("Set annual property tax amount on this property first.")
            return@launch
        }
        val yearLabel = SimpleDateFormat("yyyy", Locale.US).format(Date())
        db.transactionDao().upsert(
            TransactionEntity(
                type = "EXPENSE",
                amount = property.annualPropertyTax,
                category = "Taxes",
                merchantOrNote = "${property.name} Property Tax ($yearLabel)",
                dateMillis = System.currentTimeMillis(),
                profileTag = preferences.value.activeProfile.takeIf { it != "All" } ?: "Personal",
                familyMember = preferences.value.activeFamilyMember.takeIf { it != "All" } ?: "Self",
                tags = "#PropertyTax"
            )
        )
        // Advance next tax due date by 1 year automatically
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (property.nextTaxDueMillis > 0L) property.nextTaxDueMillis else System.currentTimeMillis()
            add(Calendar.YEAR, 1)
        }
        db.propertyDao().upsert(property.copy(nextTaxDueMillis = cal.timeInMillis))
        refreshExpenseWidget()
        showMessage("Logged property tax & rolled next due date forward by 1 year.")
    }

    // --- 100% Free Husband <-> Wife Smart-Merge Expense Sync ---
    fun exportFamilySyncPackToUri(uri: Uri, senderLabel: String, password: String) = viewModelScope.launch {
        runCatching {
            com.example.data.security.FamilyExpenseSyncManager.writeSyncPackToUri(
                context = getApplication(),
                db = db,
                uri = uri,
                senderLabel = senderLabel,
                password = password
            )
        }.onSuccess { count ->
            showMessage("Saved encrypted Family Sync pack ($count entries). Share or sync via Google Drive folder!")
        }.onFailure { err ->
            showMessage("Family Sync export failed: ${err.message ?: "Check password (min 4 chars)"}")
        }
    }

    fun prepareAndShareFamilySyncPack(
        senderLabel: String,
        password: String,
        onReadyToShare: (File, Int) -> Unit
    ) = viewModelScope.launch {
        runCatching {
            com.example.data.security.FamilyExpenseSyncManager.prepareShareableSyncFile(
                context = getApplication(),
                db = db,
                senderLabel = senderLabel,
                password = password
            )
        }.onSuccess { (file, count) ->
            onReadyToShare(file, count)
        }.onFailure { err ->
            showMessage("Could not prepare sync file: ${err.message ?: "Use a 4+ char PIN"}")
        }
    }

    fun mergeFamilySyncPackFromUri(uri: Uri, password: String) = viewModelScope.launch {
        runCatching {
            com.example.data.security.FamilyExpenseSyncManager.mergeFromSyncUri(
                context = getApplication(),
                db = db,
                uri = uri,
                password = password
            )
        }.onSuccess { res ->
            res.discoveredMembers.forEach { member ->
                addCustomFamilyMember(member)
            }
            refreshExpenseWidget()
            showMessage(
                "Merged ${res.addedTransactions} new entry(s) from ${res.senderLabel}" +
                    if (res.skippedDuplicates > 0) " (${res.skippedDuplicates} duplicates skipped)." else "."
            )
        }.onFailure { err ->
            showMessage("Merge failed: ${err.message ?: "Wrong family PIN or invalid sync file."}")
        }
    }

    // --- Saved AES-256 Backup Password (Hardware-Backed AndroidKeyStore — No Retyping!) ---
    fun getSavedBackupPassword(): String {
        return com.example.data.security.FreeCloudSyncManager.readAutoBackupPasswordSecurely(getApplication()).orEmpty()
    }

    fun hasSavedBackupPassword(): Boolean {
        return com.example.data.security.FreeCloudSyncManager.hasStoredAutoBackupPassword(getApplication())
    }

    private fun resolveBackupPassword(input: String): String {
        return input.trim().takeIf { it.length >= 4 }
            ?: getSavedBackupPassword()
    }

    fun saveBackupPasswordSecurely(password: String) = viewModelScope.launch {
        val clean = password.trim()
        if (clean.length < 4) {
            showMessage("Backup password must be at least 4 characters.")
            return@launch
        }
        val ok = com.example.data.security.FreeCloudSyncManager.storeAutoBackupPasswordSecurely(getApplication(), clean)
        if (ok) {
            prefsRepo.setRememberBackupPassword(true)
            showMessage("AES-256 backup password saved securely in Android Keystore — no need to retype.")
        } else {
            showMessage("Could not save password to Keystore on this device.")
        }
    }

    fun forgetSavedBackupPassword() = viewModelScope.launch {
        com.example.data.security.FreeCloudSyncManager.clearAutoBackupPassword(getApplication())
        showMessage("Saved backup password cleared from this device.")
    }

    fun setRememberBackupPassword(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setRememberBackupPassword(enabled)
        if (!enabled) {
            com.example.data.security.FreeCloudSyncManager.clearAutoBackupPassword(getApplication())
            showMessage("Password memory turned off and cleared.")
        } else {
            showMessage("Backup password will be remembered securely on this device.")
        }
    }

    // --- Data Management: Carry Forward, Fiscal Year, Gmail Separation & Family Reset Guard ---
    fun setCarryForwardBalanceEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setCarryForwardBalanceEnabled(enabled)
        showMessage(
            if (enabled) "Carry forward enabled: previous balance flows into next day & month opening balance."
            else "Carry forward turned off: each day & month starts from 0."
        )
    }

    fun setUseFiscalYearByDefault(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setUseFiscalYearByDefault(enabled)
        showMessage(
            if (enabled) "Fiscal year enabled by default for yearly calculations."
            else "Calendar year (Jan–Dec) set as default for yearly calculations."
        )
    }

    fun recalculateCarryForward() = viewModelScope.launch {
        val allTxs = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val prefs = preferences.value
        val scoped = allTxs.filter { matchesFilters(it.profileTag, it.familyMember, prefs) }
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val cfToday = scoped.filter { it.dateMillis < todayStart }.sumOf {
            when (it.type) {
                "INCOME" -> it.amount
                "EXPENSE" -> -it.amount
                else -> 0.0
            }
        }
        val cfMonth = scoped.filter { it.dateMillis < monthStart }.sumOf {
            when (it.type) {
                "INCOME" -> it.amount
                "EXPENSE" -> -it.amount
                else -> 0.0
            }
        }
        refreshExpenseWidget()
        val masked = prefs.isPrivacyMasked
        showMessage(
            "Carryforward recalculated (${scoped.size} entries) • Month C/F: ${FinanceCalculators.formatInr(cfMonth, masked, true)} • Today C/F: ${FinanceCalculators.formatInr(cfToday, masked, true)}"
        )
    }

    fun setAutoFetchCloudBackup(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAutoFetchCloudBackup(enabled)
        showMessage(
            if (enabled) "Auto-fetch enabled: latest Wealth, Salary & Policy edits will sync automatically."
            else "Wealth auto-fetch paused."
        )
    }

    fun setAutoFetchExpensesSync(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAutoFetchExpensesSync(enabled)
        showMessage(
            if (enabled) "Expenses auto-fetch & live sync enabled."
            else "Expenses auto-fetch paused (tap the top Sync icon anytime to sync manually)."
        )
    }

    fun setFamilyMemberRestrictedMode(enabled: Boolean, alsoExpensesOnly: Boolean = false) = viewModelScope.launch {
        prefsRepo.setFamilyMemberRestrictedMode(enabled)
        if (enabled && alsoExpensesOnly) {
            prefsRepo.setExpensesOnlyMode(true)
        }
        showMessage(
            if (enabled) "Family Member Protection ON: Expenses can be edited & synced, while Reset/Wipe & Wealth backups are locked."
            else "Wealth Owner full access restored."
        )
    }

    fun setDeviceExpenseMemberLabel(label: String) = viewModelScope.launch {
        val cleaned = label.trim().ifBlank { "Self" }
        prefsRepo.setDeviceExpenseMemberLabel(cleaned)
        addCustomFamilyMember(cleaned)
    }

    fun setFamilyExpenseEmail(email: String) = viewModelScope.launch {
        prefsRepo.setFamilyExpenseEmail(email)
        if (email.isNotBlank()) {
            showMessage("Linked $email as Shared Family Expenses Gmail (same Gmail works across family phones).")
        } else {
            showMessage("Cleared Shared Family Expenses Gmail link.")
        }
    }

    fun setWealthOwnerEmail(email: String) = viewModelScope.launch {
        val clean = email.trim().lowercase(Locale.US)
        val fam = preferences.value.familyExpenseEmail.trim().lowercase(Locale.US)
        if (clean.isNotBlank() && fam.isNotBlank() && clean == fam) {
            showMessage("Wealth Manager must use a separate Gmail from your Shared Family Expenses Gmail ($fam).")
            return@launch
        }
        prefsRepo.setWealthOwnerEmail(clean)
        if (clean.isNotBlank()) {
            showMessage("Linked $clean as Private Wealth Backup Gmail (kept separate from family expenses).")
        } else {
            showMessage("Cleared Private Wealth Gmail link.")
        }
    }

    fun recordCloudBackupMetadata(updatedAtMillis: Long, sizeBytes: Long, email: String) = viewModelScope.launch {
        prefsRepo.recordCloudBackupMetadata(updatedAtMillis, sizeBytes, email)
        prefsRepo.recordBackupMetadata(sizeBytes, "Cloud ($email)")
    }

    fun exportFullExcelSheetToUri(uri: Uri) = viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val txs = db.transactionDao().getAllOnce().sortedByDescending { it.dateMillis }
                val accounts = db.bankAccountDao().getAllOnce()
                val invs = db.investmentDao().getAllOnce()
                val loans = db.loanDao().getAllOnce()
                val dateFmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
                fun esc(v: String): String = "\"${v.replace("\"", "\"\"")}\""

                val sb = StringBuilder()
                // UTF-8 BOM so Microsoft Excel & Google Sheets open Indian Rupee symbols & Unicode cleanly
                sb.append('\uFEFF')
                sb.appendLine("Wealth Manager - Complete Excel Export")
                sb.appendLine("Exported On,${esc(SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.US).format(Date()))}")
                sb.appendLine()
                sb.appendLine("=== TRANSACTIONS (INCOME & EXPENSES) ===")
                sb.appendLine("Date,Type,Category,Description,Amount,Member,Profile,Tags,Reimbursement")
                txs.forEach { t ->
                    sb.appendLine(
                        listOf(
                            esc(dateFmt.format(Date(t.dateMillis))),
                            esc(t.type),
                            esc(t.category),
                            esc(t.merchantOrNote),
                            "%.2f".format(Locale.US, t.amount),
                            esc(t.familyMember),
                            esc(t.profileTag),
                            esc(t.tags),
                            esc(t.reimbursementStatus)
                        ).joinToString(",")
                    )
                }
                if (!preferences.value.isFamilyMemberRestrictedMode) {
                    sb.appendLine()
                    sb.appendLine("=== BANK ACCOUNTS & WALLETS ===")
                    sb.appendLine("Bank,Label,Type,Balance,Member,Profile")
                    accounts.forEach { a ->
                        sb.appendLine(
                            listOf(
                                esc(a.bankName),
                                esc(a.accountLabel),
                                esc(a.accountType),
                                "%.2f".format(Locale.US, a.balance),
                                esc(a.familyMember),
                                esc(a.profileTag)
                            ).joinToString(",")
                        )
                    }
                    sb.appendLine()
                    sb.appendLine("=== INVESTMENTS ===")
                    sb.appendLine("Name,Class,Invested,Current Value,Member,Profile")
                    invs.forEach { i ->
                        sb.appendLine(
                            listOf(
                                esc(i.name),
                                esc(i.assetClass),
                                "%.2f".format(Locale.US, i.investedAmount),
                                "%.2f".format(Locale.US, i.currentValue),
                                esc(i.familyMember),
                                esc(i.profileTag)
                            ).joinToString(",")
                        )
                    }
                    sb.appendLine()
                    sb.appendLine("=== LOANS ===")
                    sb.appendLine("Lender,Name,Principal,Remaining,EMI,Member")
                    loans.forEach { l ->
                        sb.appendLine(
                            listOf(
                                esc(l.lenderName),
                                esc(l.loanTitle.ifBlank { l.loanType }),
                                "%.2f".format(Locale.US, l.originalPrincipal),
                                "%.2f".format(Locale.US, l.outstandingPrincipal),
                                "%.2f".format(Locale.US, l.emiAmount),
                                esc(l.familyMember)
                            ).joinToString(",")
                        )
                    }
                }
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(sb.toString().toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("Could not open Excel export destination.")
                txs.size
            }
        }.onSuccess { count ->
            showMessage("Saved Excel sheet successfully ($count transactions exported).")
        }.onFailure { err ->
            showMessage("Excel export failed: ${err.message}")
        }
    }
}

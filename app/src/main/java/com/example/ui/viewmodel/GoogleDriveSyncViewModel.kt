package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.drive.DriveAccountSlot
import com.example.data.drive.DriveAuthResult
import com.example.data.drive.GoogleDriveBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

data class GoogleDriveSyncUiState(
    val isExpensesBusy: Boolean = false,
    val isWealthBusy: Boolean = false,
    val expensesAuthorized: Boolean = false,
    val wealthAuthorized: Boolean = false,
    val expensesLastSyncMillis: Long = 0L,
    val expensesLastSizeBytes: Long = 0L,
    val syncedExpensesCount: Int = 0,
    val expensesStatusBanner: String? = null,
    val expensesError: String? = null,
    val wealthLastBackupMillis: Long = 0L,
    val wealthLastSizeBytes: Long = 0L,
    val wealthStatusBanner: String? = null,
    val wealthError: String? = null,
    val pendingConsentIntentSender: IntentSender? = null
) {
    val isAnyBusy: Boolean
        get() = isExpensesBusy || isWealthBusy
}

private enum class PendingDriveOperation {
    CONNECT_EXPENSES_AND_SYNC,
    SYNC_EXPENSES,
    RESTORE_EXPENSES,
    CONNECT_WEALTH_AND_CHECK,
    BACKUP_WEALTH,
    RESTORE_WEALTH,
    SMART_SYNC_WEALTH
}

/**
 * Dual-Account Google Drive Backup & Restore ViewModel:
 *  - Account #1: Dedicated Google Drive for Day-to-Day Expenses & Family multi-phone merge sync
 *  - Account #2: Separate Private Google Drive for Wealth, Salary, Policies, Banks, Loans & Assets
 *
 * Stores all backups directly inside the user's Google Drive ("WealthManager_Backup" folder) —
 * never Firebase Firestore cloud storage.
 */
class GoogleDriveSyncViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val localDb = AppDatabase.getInstance(appContext)

    private val _uiState = MutableStateFlow(GoogleDriveSyncUiState())
    val uiState: StateFlow<GoogleDriveSyncUiState> = _uiState.asStateFlow()

    // In-memory pending deleted expense referenceIds synced to Account #1 Drive on next sync
    private val pendingDeletedRefIds = CopyOnWriteArraySet<String>()

    // Pending consent resume state (so after user taps Allow, operation finishes automatically!)
    private var pendingSlot: DriveAccountSlot? = null
    private var pendingOperation: PendingDriveOperation? = null
    private var pendingEmail: String = ""

    private var autoPushExpensesJob: Job? = null
    private var lastAutoCheckedExpensesMillis: Long = 0L
    private var lastAutoCheckedWealthMillis: Long = 0L

    // Callbacks wired by MainActivity to keep DhanVaultViewModel preferences/UI in sync
    var getExpensesDriveEmail: () -> String = { "" }
    var getWealthDriveEmail: () -> String = { "" }
    var getFamilyMembersList: () -> List<String> = { listOf("Self") }
    var getDeviceMemberLabel: () -> String = { "Self" }
    var isAutoFetchExpensesEnabled: () -> Boolean = { true }
    var isAutoFetchWealthEnabled: () -> Boolean = { true }
    var isFamilyMemberRestricted: () -> Boolean = { false }
    var getLastWealthBackupMillis: () -> Long = { 0L }
    var onSaveExpensesDriveEmail: (String) -> Unit = {}
    var onSaveWealthDriveEmail: (String) -> Unit = {}
    var onRecordWealthBackupMetadata: (updatedAtMillis: Long, sizeBytes: Long, email: String) -> Unit = { _, _, _ -> }
    var onFamilyMemberDiscovered: (String) -> Unit = {}
    var onStatusNotice: (String) -> Unit = {}
    var onWidgetRefresh: () -> Unit = {}

    fun consumePendingConsentIntent() {
        _uiState.update { it.copy(pendingConsentIntentSender = null) }
    }

    /**
     * Called after the user chooses a Gmail account from Android's native Google Account picker
     * for either Account #1 (EXPENSES) or Account #2 (WEALTH).
     */
    fun onAccountChosen(slot: DriveAccountSlot, email: String) {
        val clean = email.trim()
        if (!clean.contains("@")) {
            val msg = "Please select a valid Google account."
            if (slot == DriveAccountSlot.EXPENSES) {
                _uiState.update { it.copy(expensesError = msg) }
            } else {
                _uiState.update { it.copy(wealthError = msg) }
            }
            onStatusNotice(msg)
            return
        }
        when (slot) {
            DriveAccountSlot.EXPENSES -> {
                onSaveExpensesDriveEmail(clean)
                _uiState.update { it.copy(expensesError = null) }
                runDriveOperation(
                    slot = DriveAccountSlot.EXPENSES,
                    email = clean,
                    operation = PendingDriveOperation.CONNECT_EXPENSES_AND_SYNC,
                    allowConsentUi = true
                )
            }
            DriveAccountSlot.WEALTH -> {
                if (isFamilyMemberRestricted()) {
                    onStatusNotice("Wealth, Salary & Policies Google Drive is locked in Family Member Mode.")
                    return
                }
                onSaveWealthDriveEmail(clean)
                _uiState.update { it.copy(wealthError = null) }
                runDriveOperation(
                    slot = DriveAccountSlot.WEALTH,
                    email = clean,
                    operation = PendingDriveOperation.CONNECT_WEALTH_AND_CHECK,
                    allowConsentUi = true
                )
            }
        }
    }

    /**
     * Fallback when Android AccountManager picker is unavailable: launches Play Services
     * AuthorizationClient directly so Google shows its built-in account & Drive consent sheet.
     */
    fun connectWithoutPreselectedEmail(slot: DriveAccountSlot) {
        if (slot == DriveAccountSlot.WEALTH && isFamilyMemberRestricted()) {
            onStatusNotice("Wealth, Salary & Policies Google Drive is locked in Family Member Mode.")
            return
        }
        val op = if (slot == DriveAccountSlot.EXPENSES) {
            PendingDriveOperation.CONNECT_EXPENSES_AND_SYNC
        } else {
            PendingDriveOperation.CONNECT_WEALTH_AND_CHECK
        }
        runDriveOperation(slot = slot, email = "", operation = op, allowConsentUi = true)
    }

    fun onConsentActivityResult(resultOk: Boolean, data: Intent?) {
        val slot = pendingSlot ?: return
        val op = pendingOperation ?: return
        val email = pendingEmail
        pendingSlot = null
        pendingOperation = null
        pendingEmail = ""

        if (!resultOk) {
            val cancelMsg = "Google Drive permission was cancelled. Tap again and allow Drive access to back up & restore."
            setSlotBusy(slot, false)
            setSlotError(slot, cancelMsg)
            onStatusNotice(cancelMsg)
            return
        }

        viewModelScope.launch {
            setSlotBusy(slot, true)
            when (val res = GoogleDriveBackupManager.handleConsentResult(appContext, data, email)) {
                is DriveAuthResult.Authorized -> {
                    val resolvedEmail = res.email.ifBlank { email }
                    if (slot == DriveAccountSlot.EXPENSES && resolvedEmail.contains("@")) {
                        onSaveExpensesDriveEmail(resolvedEmail)
                        _uiState.update { it.copy(expensesAuthorized = true, expensesError = null) }
                    } else if (slot == DriveAccountSlot.WEALTH && resolvedEmail.contains("@")) {
                        onSaveWealthDriveEmail(resolvedEmail)
                        _uiState.update { it.copy(wealthAuthorized = true, wealthError = null) }
                    }
                    executeAuthorizedOperation(slot, op, res.accessToken, resolvedEmail)
                }
                is DriveAuthResult.NeedsConsent -> {
                    setSlotBusy(slot, false)
                    val msg = "Additional Google Drive consent is required."
                    setSlotError(slot, msg)
                    onStatusNotice(msg)
                }
                is DriveAuthResult.Error -> {
                    setSlotBusy(slot, false)
                    setSlotError(slot, res.message)
                    onStatusNotice(res.message)
                }
            }
        }
    }

    fun disconnectDriveAccount(slot: DriveAccountSlot) {
        when (slot) {
            DriveAccountSlot.EXPENSES -> {
                autoPushExpensesJob?.cancel()
                onSaveExpensesDriveEmail("")
                _uiState.update {
                    it.copy(
                        expensesAuthorized = false,
                        expensesError = null,
                        expensesStatusBanner = null,
                        expensesLastSyncMillis = 0L,
                        expensesLastSizeBytes = 0L
                    )
                }
                onStatusNotice("Disconnected Expenses Google Drive account.")
            }
            DriveAccountSlot.WEALTH -> {
                onSaveWealthDriveEmail("")
                _uiState.update {
                    it.copy(
                        wealthAuthorized = false,
                        wealthError = null,
                        wealthStatusBanner = null,
                        wealthLastBackupMillis = 0L,
                        wealthLastSizeBytes = 0L
                    )
                }
                onStatusNotice("Disconnected Wealth, Salary & Policies Google Drive account.")
            }
        }
    }

    // ---- Account #1 (Expenses Google Drive) Actions ----

    fun syncExpensesDriveNow(allowConsentUi: Boolean = true) {
        val email = getExpensesDriveEmail().trim()
        if (!email.contains("@")) {
            onStatusNotice("Link Account #1 (Expenses Google Drive) first.")
            return
        }
        runDriveOperation(
            slot = DriveAccountSlot.EXPENSES,
            email = email,
            operation = PendingDriveOperation.SYNC_EXPENSES,
            allowConsentUi = allowConsentUi
        )
    }

    fun restoreExpensesFromDriveNow() {
        val email = getExpensesDriveEmail().trim()
        if (!email.contains("@")) {
            onStatusNotice("Link Account #1 (Expenses Google Drive) first.")
            return
        }
        runDriveOperation(
            slot = DriveAccountSlot.EXPENSES,
            email = email,
            operation = PendingDriveOperation.RESTORE_EXPENSES,
            allowConsentUi = true
        )
    }

    fun onLocalExpenseChanged(tx: TransactionEntity, deleted: Boolean = false) {
        if (deleted && tx.referenceId.isNotBlank()) {
            pendingDeletedRefIds.add(tx.referenceId)
        }
        val email = getExpensesDriveEmail().trim()
        if (!email.contains("@") || !isAutoFetchExpensesEnabled()) return
        autoPushExpensesJob?.cancel()
        autoPushExpensesJob = viewModelScope.launch {
            delay(1_800L)
            runDriveOperation(
                slot = DriveAccountSlot.EXPENSES,
                email = email,
                operation = PendingDriveOperation.SYNC_EXPENSES,
                allowConsentUi = false
            )
        }
    }

    // ---- Account #2 (Wealth, Salary & Policies Google Drive) Actions ----

    fun backupWealthToDriveNow() {
        if (isFamilyMemberRestricted()) {
            onStatusNotice("Blocked in Family Member Mode. Wealth, Salary & Policies backup requires the Owner device.")
            return
        }
        val email = getWealthDriveEmail().trim()
        if (!email.contains("@")) {
            onStatusNotice("Link Account #2 (Wealth, Salary & Policies Google Drive) first.")
            return
        }
        runDriveOperation(
            slot = DriveAccountSlot.WEALTH,
            email = email,
            operation = PendingDriveOperation.BACKUP_WEALTH,
            allowConsentUi = true
        )
    }

    fun restoreWealthFromDriveNow() {
        if (isFamilyMemberRestricted()) {
            onStatusNotice("Restore is locked in Family Member Mode.")
            return
        }
        val email = getWealthDriveEmail().trim()
        if (!email.contains("@")) {
            onStatusNotice("Link Account #2 (Wealth, Salary & Policies Google Drive) first.")
            return
        }
        runDriveOperation(
            slot = DriveAccountSlot.WEALTH,
            email = email,
            operation = PendingDriveOperation.RESTORE_WEALTH,
            allowConsentUi = true
        )
    }

    fun smartSyncWealthDriveNow(allowConsentUi: Boolean = true) {
        if (isFamilyMemberRestricted()) return
        val email = getWealthDriveEmail().trim()
        if (!email.contains("@")) return
        runDriveOperation(
            slot = DriveAccountSlot.WEALTH,
            email = email,
            operation = PendingDriveOperation.SMART_SYNC_WEALTH,
            allowConsentUi = allowConsentUi
        )
    }

    /**
     * Silent background auto-fetch check on app launch / foreground resume.
     * Only runs when already authorized (allowConsentUi = false) so it never interrupts the user.
     */
    fun checkAutoFetchOnForeground() {
        val now = System.currentTimeMillis()
        val expEmail = getExpensesDriveEmail().trim()
        if (expEmail.contains("@") && isAutoFetchExpensesEnabled() && (now - lastAutoCheckedExpensesMillis) > 15_000L) {
            lastAutoCheckedExpensesMillis = now
            runDriveOperation(
                slot = DriveAccountSlot.EXPENSES,
                email = expEmail,
                operation = PendingDriveOperation.SYNC_EXPENSES,
                allowConsentUi = false
            )
        }
        val wealthEmail = getWealthDriveEmail().trim()
        if (!isFamilyMemberRestricted() && wealthEmail.contains("@") && isAutoFetchWealthEnabled() &&
            (now - lastAutoCheckedWealthMillis) > 30_000L
        ) {
            lastAutoCheckedWealthMillis = now
            runDriveOperation(
                slot = DriveAccountSlot.WEALTH,
                email = wealthEmail,
                operation = PendingDriveOperation.CONNECT_WEALTH_AND_CHECK,
                allowConsentUi = false
            )
        }
    }

    private fun runDriveOperation(
        slot: DriveAccountSlot,
        email: String,
        operation: PendingDriveOperation,
        allowConsentUi: Boolean
    ) {
        viewModelScope.launch {
            if (allowConsentUi) {
                setSlotBusy(slot, true)
                setSlotError(slot, null)
            }
            when (val auth = GoogleDriveBackupManager.authorizeDrive(appContext, email)) {
                is DriveAuthResult.Authorized -> {
                    val resolvedEmail = auth.email.ifBlank { email }
                    if (slot == DriveAccountSlot.EXPENSES) {
                        if (resolvedEmail.contains("@")) onSaveExpensesDriveEmail(resolvedEmail)
                        _uiState.update { it.copy(expensesAuthorized = true) }
                    } else {
                        if (resolvedEmail.contains("@")) onSaveWealthDriveEmail(resolvedEmail)
                        _uiState.update { it.copy(wealthAuthorized = true) }
                    }
                    if (!allowConsentUi) setSlotBusy(slot, true)
                    executeAuthorizedOperation(slot, operation, auth.accessToken, resolvedEmail)
                }
                is DriveAuthResult.NeedsConsent -> {
                    if (allowConsentUi) {
                        pendingSlot = slot
                        pendingOperation = operation
                        pendingEmail = email
                        _uiState.update { it.copy(pendingConsentIntentSender = auth.intentSender) }
                    } else {
                        setSlotBusy(slot, false)
                    }
                }
                is DriveAuthResult.Error -> {
                    setSlotBusy(slot, false)
                    if (allowConsentUi) {
                        setSlotError(slot, auth.message)
                        onStatusNotice(auth.message)
                    } else {
                        Log.w(TAG, "Silent Drive auth skipped: ${auth.message}")
                    }
                }
            }
        }
    }

    private suspend fun executeAuthorizedOperation(
        slot: DriveAccountSlot,
        operation: PendingDriveOperation,
        accessToken: String,
        email: String
    ) {
        try {
            when (operation) {
                PendingDriveOperation.CONNECT_EXPENSES_AND_SYNC,
                PendingDriveOperation.SYNC_EXPENSES -> {
                    val res = GoogleDriveBackupManager.syncExpensesWithDrive(
                        accessToken = accessToken,
                        localDb = localDb,
                        localFamilyMembers = getFamilyMembersList(),
                        deviceMemberLabel = getDeviceMemberLabel(),
                        pendingDeletedRefIds = pendingDeletedRefIds.toSet(),
                        uploadMergedBackToDrive = true
                    )
                    pendingDeletedRefIds.clear()
                    res.discoveredMembers.forEach { onFamilyMemberDiscovered(it) }
                    if (res.importedFromDriveCount > 0) onWidgetRefresh()
                    val kb = (res.fileMetadata.sizeBytes / 1024L).coerceAtLeast(1L)
                    val msg = if (res.importedFromDriveCount > 0) {
                        "Google Drive Expenses synced ($email): fetched ${res.importedFromDriveCount} new, ${res.totalSyncedCount} total ($kb KB)."
                    } else {
                        "Google Drive Expenses backed up to $email (${res.totalSyncedCount} entries, $kb KB)."
                    }
                    _uiState.update {
                        it.copy(
                            isExpensesBusy = false,
                            expensesAuthorized = true,
                            expensesLastSyncMillis = res.fileMetadata.modifiedTimeMillis,
                            expensesLastSizeBytes = res.fileMetadata.sizeBytes,
                            syncedExpensesCount = res.totalSyncedCount,
                            expensesStatusBanner = msg,
                            expensesError = null
                        )
                    }
                    if (operation == PendingDriveOperation.CONNECT_EXPENSES_AND_SYNC || res.importedFromDriveCount > 0) {
                        onStatusNotice(msg)
                    }
                }

                PendingDriveOperation.RESTORE_EXPENSES -> {
                    val res = GoogleDriveBackupManager.syncExpensesWithDrive(
                        accessToken = accessToken,
                        localDb = localDb,
                        localFamilyMembers = getFamilyMembersList(),
                        deviceMemberLabel = getDeviceMemberLabel(),
                        pendingDeletedRefIds = emptySet(),
                        uploadMergedBackToDrive = false
                    )
                    res.discoveredMembers.forEach { onFamilyMemberDiscovered(it) }
                    onWidgetRefresh()
                    val msg = if (res.fileMetadata.fileId.isBlank()) {
                        "No Expenses backup found on Google Drive ($email) yet."
                    } else {
                        "Fetched ${res.importedFromDriveCount} new expenses from Google Drive ($email). Total: ${res.totalSyncedCount}."
                    }
                    _uiState.update {
                        it.copy(
                            isExpensesBusy = false,
                            expensesAuthorized = true,
                            expensesLastSyncMillis = res.fileMetadata.modifiedTimeMillis,
                            expensesLastSizeBytes = res.fileMetadata.sizeBytes,
                            syncedExpensesCount = res.totalSyncedCount,
                            expensesStatusBanner = msg,
                            expensesError = null
                        )
                    }
                    onStatusNotice(msg)
                }

                PendingDriveOperation.CONNECT_WEALTH_AND_CHECK -> {
                    val (_, meta) = GoogleDriveBackupManager.findBackupFile(
                        accessToken = accessToken,
                        fileName = GoogleDriveBackupManager.WEALTH_FILE_NAME
                    )
                    if (meta != null && meta.modifiedTimeMillis > 0L) {
                        val localKnown = getLastWealthBackupMillis()
                        if (isAutoFetchWealthEnabled() && !isFamilyMemberRestricted() && meta.modifiedTimeMillis > localKnown) {
                            val restored = GoogleDriveBackupManager.restoreWealthFromDrive(
                                context = appContext,
                                accessToken = accessToken,
                                accountEmail = email,
                                localDb = localDb
                            )
                            onRecordWealthBackupMetadata(
                                restored.fileMetadata.modifiedTimeMillis,
                                restored.fileMetadata.sizeBytes,
                                email
                            )
                            onWidgetRefresh()
                            val msg = "Auto-fetched ${restored.restoredRecordCount} Wealth, Salary & Policy records from Google Drive ($email)."
                            _uiState.update {
                                it.copy(
                                    isWealthBusy = false,
                                    wealthAuthorized = true,
                                    wealthLastBackupMillis = restored.fileMetadata.modifiedTimeMillis,
                                    wealthLastSizeBytes = restored.fileMetadata.sizeBytes,
                                    wealthStatusBanner = msg,
                                    wealthError = null
                                )
                            }
                            onStatusNotice(msg)
                        } else {
                            onRecordWealthBackupMetadata(meta.modifiedTimeMillis, meta.sizeBytes, email)
                            val msg = "Connected to Google Drive ($email). Latest backup found."
                            _uiState.update {
                                it.copy(
                                    isWealthBusy = false,
                                    wealthAuthorized = true,
                                    wealthLastBackupMillis = meta.modifiedTimeMillis,
                                    wealthLastSizeBytes = meta.sizeBytes,
                                    wealthStatusBanner = msg,
                                    wealthError = null
                                )
                            }
                        }
                    } else {
                        val msg = "Wealth, Salary & Policies Google Drive connected ($email). Tap Back Up to Drive to save your first backup."
                        _uiState.update {
                            it.copy(
                                isWealthBusy = false,
                                wealthAuthorized = true,
                                wealthStatusBanner = msg,
                                wealthError = null
                            )
                        }
                        onStatusNotice(msg)
                    }
                }

                PendingDriveOperation.BACKUP_WEALTH -> {
                    val res = GoogleDriveBackupManager.backupWealthToDrive(
                        context = appContext,
                        accessToken = accessToken,
                        accountEmail = email,
                        localDb = localDb
                    )
                    onRecordWealthBackupMetadata(
                        res.fileMetadata.modifiedTimeMillis,
                        res.fileMetadata.sizeBytes,
                        email
                    )
                    val kb = (res.fileMetadata.sizeBytes / 1024L).coerceAtLeast(1L)
                    val msg = "Backed up ${res.recordCount} records to Google Drive ($email • $kb KB in WealthManager_Backup)."
                    _uiState.update {
                        it.copy(
                            isWealthBusy = false,
                            wealthAuthorized = true,
                            wealthLastBackupMillis = res.fileMetadata.modifiedTimeMillis,
                            wealthLastSizeBytes = res.fileMetadata.sizeBytes,
                            wealthStatusBanner = msg,
                            wealthError = null
                        )
                    }
                    onStatusNotice(msg)
                }

                PendingDriveOperation.RESTORE_WEALTH -> {
                    val res = GoogleDriveBackupManager.restoreWealthFromDrive(
                        context = appContext,
                        accessToken = accessToken,
                        accountEmail = email,
                        localDb = localDb
                    )
                    onRecordWealthBackupMetadata(
                        res.fileMetadata.modifiedTimeMillis,
                        res.fileMetadata.sizeBytes,
                        email
                    )
                    onWidgetRefresh()
                    val msg = "Restored ${res.restoredRecordCount} Wealth, Salary & Policy records from Google Drive ($email)."
                    _uiState.update {
                        it.copy(
                            isWealthBusy = false,
                            wealthAuthorized = true,
                            wealthLastBackupMillis = res.fileMetadata.modifiedTimeMillis,
                            wealthLastSizeBytes = res.fileMetadata.sizeBytes,
                            wealthStatusBanner = msg,
                            wealthError = null
                        )
                    }
                    onStatusNotice(msg)
                }

                PendingDriveOperation.SMART_SYNC_WEALTH -> {
                    val (_, meta) = GoogleDriveBackupManager.findBackupFile(
                        accessToken = accessToken,
                        fileName = GoogleDriveBackupManager.WEALTH_FILE_NAME
                    )
                    val localKnown = getLastWealthBackupMillis()
                    if (meta != null && meta.modifiedTimeMillis > localKnown) {
                        val restored = GoogleDriveBackupManager.restoreWealthFromDrive(
                            context = appContext,
                            accessToken = accessToken,
                            accountEmail = email,
                            localDb = localDb
                        )
                        onRecordWealthBackupMetadata(
                            restored.fileMetadata.modifiedTimeMillis,
                            restored.fileMetadata.sizeBytes,
                            email
                        )
                        onWidgetRefresh()
                        val msg = "Fetched ${restored.restoredRecordCount} newer Wealth records from Google Drive ($email)."
                        _uiState.update {
                            it.copy(
                                isWealthBusy = false,
                                wealthAuthorized = true,
                                wealthLastBackupMillis = restored.fileMetadata.modifiedTimeMillis,
                                wealthLastSizeBytes = restored.fileMetadata.sizeBytes,
                                wealthStatusBanner = msg,
                                wealthError = null
                            )
                        }
                        onStatusNotice(msg)
                    } else {
                        val res = GoogleDriveBackupManager.backupWealthToDrive(
                            context = appContext,
                            accessToken = accessToken,
                            accountEmail = email,
                            localDb = localDb
                        )
                        onRecordWealthBackupMetadata(
                            res.fileMetadata.modifiedTimeMillis,
                            res.fileMetadata.sizeBytes,
                            email
                        )
                        val kb = (res.fileMetadata.sizeBytes / 1024L).coerceAtLeast(1L)
                        val msg = "Google Drive Wealth backup updated ($email • $kb KB)."
                        _uiState.update {
                            it.copy(
                                isWealthBusy = false,
                                wealthAuthorized = true,
                                wealthLastBackupMillis = res.fileMetadata.modifiedTimeMillis,
                                wealthLastSizeBytes = res.fileMetadata.sizeBytes,
                                wealthStatusBanner = msg,
                                wealthError = null
                            )
                        }
                        onStatusNotice(msg)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Google Drive operation $operation failed", e)
            val errMsg = e.localizedMessage ?: "Google Drive operation failed. Please try again."
            setSlotBusy(slot, false)
            setSlotError(slot, errMsg)
            onStatusNotice(errMsg)
        }
    }

    private fun setSlotBusy(slot: DriveAccountSlot, busy: Boolean) {
        if (slot == DriveAccountSlot.EXPENSES) {
            _uiState.update { it.copy(isExpensesBusy = busy) }
        } else {
            _uiState.update { it.copy(isWealthBusy = busy) }
        }
    }

    private fun setSlotError(slot: DriveAccountSlot, error: String?) {
        if (slot == DriveAccountSlot.EXPENSES) {
            _uiState.update { it.copy(expensesError = error) }
        } else {
            _uiState.update { it.copy(wealthError = error) }
        }
    }

    private companion object {
        const val TAG = "GoogleDriveSyncVM"
    }
}

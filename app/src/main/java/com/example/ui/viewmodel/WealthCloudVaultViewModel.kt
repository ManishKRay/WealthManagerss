package com.example.ui.viewmodel

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.FamilyLiveSyncRepository
import com.example.data.cloud.WealthCloudBackupDoc
import com.example.data.cloud.friendlyFirestoreErrorMessage
import com.example.data.local.AppDatabase
import com.example.data.security.FreeCloudSyncManager
import com.example.data.security.VaultCryptoManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WealthCloudUiState(
    val isBusy: Boolean = false,
    val latestCloudBackup: WealthCloudBackupDoc? = null,
    val statusBanner: String? = null,
    val errorMessage: String? = null
)

/**
 * Auth-gated ViewModel for Google Account #2 (Private Wealth, Salary, Policies, Banks, Loans & Assets).
 * Runs on the secondary FirebaseApp ("wealth_vault_account") so it stays logged in simultaneously
 * alongside Google Account #1 (Expenses & Family Live Sync) with zero account switching and zero
 * manual backup passwords.
 */
class WealthCloudVaultViewModel(
    private val appContext: Context,
    private val repo: FamilyLiveSyncRepository,
    private val localDb: AppDatabase,
    private val wealthUserId: String,
    private val wealthUserEmail: String,
    private val isAutoFetchCloudEnabled: () -> Boolean,
    private val isFamilyMemberRestricted: () -> Boolean,
    private val getLastCloudBackupMillis: () -> Long,
    private val onCloudBackupMetadataSynced: (updatedAtMillis: Long, sizeBytes: Long, email: String) -> Unit,
    private val onStatusNotice: (String) -> Unit,
    private val onWidgetRefresh: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(WealthCloudUiState())
    val uiState: StateFlow<WealthCloudUiState> = _uiState.asStateFlow()

    private var cloudBackupJob: Job? = null
    private var autoFetchedBackupMillis: Long = 0L

    /**
     * Account-scoped automatic encryption key bound to the authenticated Google Account UID.
     * Eliminates manual backup/restore passwords while keeping cloud payloads AES-256-GCM encrypted.
     */
    private fun accountAutoEncryptionKey(): String = "WM_CLOUD_VAULT_KEY_V1:$wealthUserId"

    private suspend fun decryptAndRestorePayload(encryptedBase64: String): Int {
        val primaryAttempt = runCatching {
            VaultCryptoManager.restoreFromCompactCloudBackupBase64(
                context = appContext,
                db = localDb,
                encryptedBase64 = encryptedBase64,
                password = accountAutoEncryptionKey()
            )
        }
        if (primaryAttempt.isSuccess) return primaryAttempt.getOrThrow()

        // Backward-compatibility fallback for any earlier backup saved with a legacy Keystore password
        val legacySavedPwd = FreeCloudSyncManager.readAutoBackupPasswordSecurely(appContext).orEmpty()
        if (legacySavedPwd.length >= 4) {
            return VaultCryptoManager.restoreFromCompactCloudBackupBase64(
                context = appContext,
                db = localDb,
                encryptedBase64 = encryptedBase64,
                password = legacySavedPwd
            )
        }
        throw primaryAttempt.exceptionOrNull() ?: IllegalStateException("Could not restore cloud backup.")
    }

    init {
        if (wealthUserId.isNotBlank()) {
            startObservingPrivateWealthBackup()
        }
    }

    private fun startObservingPrivateWealthBackup() {
        cloudBackupJob?.cancel()
        cloudBackupJob = viewModelScope.launch {
            repo.observeLatestWealthBackup(wealthUserId)
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Wealth cloud backup listener warning: ${err.message}")
                    _uiState.update { it.copy(errorMessage = friendlyFirestoreErrorMessage(err)) }
                }
                .collect { doc ->
                    _uiState.update { it.copy(latestCloudBackup = doc) }
                    if (doc != null && doc.updatedAtMillis > 0L) {
                        onCloudBackupMetadataSynced(doc.updatedAtMillis, doc.sizeBytes, wealthUserEmail)
                        maybeAutoFetchLatestCloudEdit(doc)
                    }
                }
        }
    }

    private fun maybeAutoFetchLatestCloudEdit(doc: WealthCloudBackupDoc) {
        if (isFamilyMemberRestricted()) return
        if (!isAutoFetchCloudEnabled()) return
        if (doc.encryptedPayload.isBlank()) return
        val localKnown = maxOf(getLastCloudBackupMillis(), autoFetchedBackupMillis)
        if (doc.updatedAtMillis <= localKnown) return

        autoFetchedBackupMillis = doc.updatedAtMillis
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                decryptAndRestorePayload(doc.encryptedPayload)
            }.onSuccess { restoredCount ->
                onCloudBackupMetadataSynced(doc.updatedAtMillis, doc.sizeBytes, wealthUserEmail)
                onWidgetRefresh()
                val msg = "Auto-fetched latest Wealth, Salary & Policy edit from $wealthUserEmail ($restoredCount records)."
                _uiState.update { it.copy(isBusy = false, statusBanner = msg) }
                onStatusNotice(msg)
            }.onFailure { err ->
                Log.w(TAG, "Auto-fetch cloud backup skipped: ${err.message}")
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun backupWealthToCloudNow() {
        if (isFamilyMemberRestricted()) {
            onStatusNotice("Blocked in Family Member mode. Wealth, Salary & Policy backups require the Owner device.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                VaultCryptoManager.createCompactCloudBackupBase64(appContext, localDb, accountAutoEncryptionKey())
            }.onSuccess { payload ->
                val now = System.currentTimeMillis()
                val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60).ifBlank { "Android Phone" }
                repo.uploadWealthCloudBackup(
                    encryptedBase64 = payload.encryptedBase64,
                    sizeBytes = payload.sizeBytes,
                    recordCount = payload.recordCount,
                    deviceLabel = deviceName,
                    updatedAtMillis = now
                ).onSuccess { doc ->
                    autoFetchedBackupMillis = doc.updatedAtMillis
                    onCloudBackupMetadataSynced(doc.updatedAtMillis, doc.sizeBytes, wealthUserEmail)
                    val kb = (doc.sizeBytes / 1024L).coerceAtLeast(1L)
                    val msg = "Wealth, Salary & Policies backed up to $wealthUserEmail ($kb KB, ${doc.recordCount} records)."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            latestCloudBackup = doc,
                            statusBanner = msg
                        )
                    }
                    onStatusNotice(msg)
                }.onFailure { err ->
                    val msg = friendlyFirestoreErrorMessage(err, "Cloud backup upload failed.")
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onStatusNotice(msg)
                }
            }.onFailure { err ->
                val msg = "Backup failed: ${err.message}"
                _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                onStatusNotice(msg)
            }
        }
    }

    fun restoreLatestWealthFromCloudNow() {
        if (isFamilyMemberRestricted()) {
            onStatusNotice("Blocked in Family Member mode. Only the Wealth Owner can restore data.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repo.fetchLatestWealthBackup()
                .onSuccess { doc ->
                    if (doc == null || doc.encryptedPayload.isBlank()) {
                        _uiState.update { it.copy(isBusy = false) }
                        onStatusNotice("No Wealth, Salary & Policy backup found for $wealthUserEmail yet.")
                        return@onSuccess
                    }
                    runCatching {
                        decryptAndRestorePayload(doc.encryptedPayload)
                    }.onSuccess { count ->
                        autoFetchedBackupMillis = doc.updatedAtMillis
                        onCloudBackupMetadataSynced(doc.updatedAtMillis, doc.sizeBytes, wealthUserEmail)
                        onWidgetRefresh()
                        val msg = "Fetched & restored $count Wealth, Salary & Policy records from $wealthUserEmail."
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                latestCloudBackup = doc,
                                statusBanner = msg
                            )
                        }
                        onStatusNotice(msg)
                    }.onFailure { err ->
                        _uiState.update { it.copy(isBusy = false) }
                        onStatusNotice("Could not restore cloud backup: ${err.message ?: "unknown error"}")
                    }
                }
                .onFailure { err ->
                    val msg = friendlyFirestoreErrorMessage(err, "Could not fetch cloud backup.")
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onStatusNotice(msg)
                }
        }
    }

    /**
     * One-tap smart sync for Account #2 (Wealth, Salary & Policies):
     * If cloud has a newer backup, fetches & restores it; otherwise uploads current local vault.
     */
    fun syncWealthNow() {
        if (isFamilyMemberRestricted()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repo.fetchLatestWealthBackup()
                .onSuccess { doc ->
                    val localKnown = maxOf(getLastCloudBackupMillis(), autoFetchedBackupMillis)
                    if (doc != null && doc.encryptedPayload.isNotBlank() && doc.updatedAtMillis > localKnown) {
                        runCatching {
                            decryptAndRestorePayload(doc.encryptedPayload)
                        }.onSuccess { count ->
                            autoFetchedBackupMillis = doc.updatedAtMillis
                            onCloudBackupMetadataSynced(doc.updatedAtMillis, doc.sizeBytes, wealthUserEmail)
                            onWidgetRefresh()
                            val msg = "Fetched $count latest Wealth, Salary & Policy records from $wealthUserEmail."
                            _uiState.update { it.copy(isBusy = false, latestCloudBackup = doc, statusBanner = msg) }
                            onStatusNotice(msg)
                        }.onFailure {
                            _uiState.update { it.copy(isBusy = false) }
                        }
                    } else {
                        _uiState.update { it.copy(isBusy = false) }
                        backupWealthToCloudNow()
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = friendlyFirestoreErrorMessage(err)) }
                }
        }
    }

    fun detachListenersForSignOut() {
        cloudBackupJob?.cancel()
        cloudBackupJob = null
    }

    override fun onCleared() {
        super.onCleared()
        detachListenersForSignOut()
    }

    private companion object {
        const val TAG = "WealthCloudVaultVM"
    }
}

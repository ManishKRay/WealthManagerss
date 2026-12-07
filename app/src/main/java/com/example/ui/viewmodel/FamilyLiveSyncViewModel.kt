package com.example.ui.viewmodel

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.FamilyHousehold
import com.example.data.cloud.FamilyLiveSyncRepository
import com.example.data.cloud.SharedHouseholdExpense
import com.example.data.cloud.UserSyncProfile
import com.example.data.cloud.WealthCloudBackupDoc
import com.example.data.cloud.friendlyFirestoreErrorMessage
import com.example.data.local.AppDatabase
import com.example.data.local.TransactionEntity
import com.example.data.security.FreeCloudSyncManager
import com.example.data.security.VaultCryptoManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class LiveSyncUiState(
    val isInitializing: Boolean = true,
    val isBusy: Boolean = false,
    val isCloudBackupBusy: Boolean = false,
    val userProfile: UserSyncProfile? = null,
    val myHouseholds: List<FamilyHousehold> = emptyList(),
    val activeHousehold: FamilyHousehold? = null,
    val latestCloudBackup: WealthCloudBackupDoc? = null,
    val syncedCloudCount: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val statusBanner: String? = null,
    val errorMessage: String? = null
)

/**
 * Auth-gated ViewModel (instantiated strictly inside key(uid) when Firebase.auth.currentUser != null).
 * Supports:
 * 1) Same-Gmail multi-device & invite-code Husband/Wife real-time expense sync (each phone keeps its own local member label).
 * 2) Private Gmail-linked AES-256 Wealth Cloud Backup & Auto-Fetch Latest Edit (strictly isolated by Gmail account).
 */
class FamilyLiveSyncViewModel(
    private val appContext: Context,
    private val repo: FamilyLiveSyncRepository,
    private val localDb: AppDatabase,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val initialDisplayName: String,
    private val getLocalDeviceMemberLabel: () -> String,
    private val getWealthOwnerEmail: () -> String,
    private val getFamilyExpenseEmail: () -> String,
    private val isAutoFetchCloudEnabled: () -> Boolean,
    private val isAutoFetchExpensesEnabled: () -> Boolean = { true },
    private val isFamilyMemberRestricted: () -> Boolean,
    private val getLastCloudBackupMillis: () -> Long,
    private val onCloudBackupMetadataSynced: (updatedAtMillis: Long, sizeBytes: Long, email: String) -> Unit,
    private val onMemberDiscovered: (String) -> Unit,
    private val onStatusNotice: (String) -> Unit,
    private val onWidgetRefresh: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(LiveSyncUiState())
    val uiState: StateFlow<LiveSyncUiState> = _uiState.asStateFlow()

    private var profileJob: Job? = null
    private var householdsJob: Job? = null
    private var expensesJob: Job? = null
    private var cloudBackupJob: Job? = null
    private var activeListeningHouseholdId: String? = null
    private var lastKnownMemberCount: Int = 0
    private var latestCloudExpenses: List<SharedHouseholdExpense> = emptyList()
    private var autoCreatedSameGmailHousehold = false
    private var autoFetchedBackupMillis: Long = 0L

    init {
        if (currentUserId.isNotBlank()) {
            startAuthenticatedSync()
        }
    }

    private fun startAuthenticatedSync() {
        viewModelScope.launch {
            val localLabel = getLocalDeviceMemberLabel().ifBlank { "Self" }
            repo.ensureUserProfile(
                displayName = initialDisplayName.ifBlank { localLabel },
                deviceMemberLabel = localLabel
            ).onFailure { err ->
                _uiState.update {
                    it.copy(
                        isInitializing = false,
                        errorMessage = friendlyFirestoreErrorMessage(err, "Could not initialize sync profile.")
                    )
                }
            }
            observeProfileAndHouseholds()
        }
    }

    private fun observeProfileAndHouseholds() {
        profileJob?.cancel()
        householdsJob?.cancel()

        profileJob = viewModelScope.launch {
            repo.observeUserProfile(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile observer error", fsErr ?: error)
                    _uiState.update {
                        it.copy(
                            isInitializing = false,
                            errorMessage = friendlyFirestoreErrorMessage(fsErr ?: error)
                        )
                    }
                }
                .collect { profile ->
                    _uiState.update { it.copy(userProfile = profile) }
                    resolveActiveHousehold()
                }
        }

        householdsJob = viewModelScope.launch {
            repo.observeMyHouseholds(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Households observer error", fsErr ?: error)
                    _uiState.update {
                        it.copy(
                            isInitializing = false,
                            errorMessage = friendlyFirestoreErrorMessage(fsErr ?: error)
                        )
                    }
                }
                .collect { households ->
                    _uiState.update {
                        it.copy(
                            isInitializing = false,
                            myHouseholds = households,
                            errorMessage = null
                        )
                    }
                    // Account #1 is dedicated to Expenses & Family Sync: if no household exists yet for this
                    // Gmail, auto-create one so multiple family devices signed into the same Expenses Gmail sync immediately.
                    if (households.isEmpty() && !autoCreatedSameGmailHousehold) {
                        autoCreatedSameGmailHousehold = true
                        createHousehold("Family Expenses", getLocalDeviceMemberLabel().ifBlank { "Self" })
                    } else {
                        resolveActiveHousehold()
                    }
                }
        }
    }

    private fun resolveActiveHousehold() {
        val state = _uiState.value
        val preferredId = state.userProfile?.activeHouseholdId.orEmpty()
        val chosen = state.myHouseholds.firstOrNull { it.id == preferredId }
            ?: state.myHouseholds.firstOrNull()

        _uiState.update { it.copy(activeHousehold = chosen) }

        if (chosen == null) {
            expensesJob?.cancel()
            expensesJob = null
            activeListeningHouseholdId = null
            lastKnownMemberCount = 0
            latestCloudExpenses = emptyList()
            return
        }

        // Register all household member labels into local dropdown choices
        chosen.memberLabels.values.forEach { label ->
            if (label.isNotBlank() && !label.equals("All", ignoreCase = true)) {
                onMemberDiscovered(label)
            }
        }

        if (activeListeningHouseholdId != chosen.id) {
            startListeningToHouseholdExpenses(chosen)
        } else if (chosen.memberUids.size > lastKnownMemberCount) {
            // Spouse just joined! Backfill memberUids onto existing cloud expenses immediately
            lastKnownMemberCount = chosen.memberUids.size
            viewModelScope.launch {
                repo.backfillMemberUids(chosen, latestCloudExpenses)
            }
        }
    }

    private fun startListeningToHouseholdExpenses(household: FamilyHousehold) {
        expensesJob?.cancel()
        activeListeningHouseholdId = household.id
        lastKnownMemberCount = household.memberUids.size

        expensesJob = viewModelScope.launch {
            repo.observeHouseholdExpenses(household.id, currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Household expenses observer error", fsErr ?: error)
                    _uiState.update {
                        it.copy(errorMessage = friendlyFirestoreErrorMessage(fsErr ?: error))
                    }
                }
                .collect { cloudList ->
                    latestCloudExpenses = cloudList
                    val activeCount = cloudList.count { !it.deleted }
                    if (!isAutoFetchExpensesEnabled()) {
                        _uiState.update {
                            it.copy(
                                syncedCloudCount = activeCount,
                                errorMessage = null
                            )
                        }
                        return@collect
                    }
                    val merged = applyCloudExpensesToRoom(cloudList)
                    _uiState.update {
                        it.copy(
                            syncedCloudCount = activeCount,
                            lastSyncedAtMillis = System.currentTimeMillis(),
                            errorMessage = null
                        )
                    }
                    if (merged > 0) {
                        onWidgetRefresh()
                    }
                    // Also backfill if our active household already has newer members than some docs
                    val currentHousehold = _uiState.value.activeHousehold
                    if (currentHousehold != null && currentHousehold.memberUids.size > 1) {
                        val needsBackfill = cloudList.any { !it.memberUids.containsAll(currentHousehold.memberUids) }
                        if (needsBackfill) {
                            repo.backfillMemberUids(currentHousehold, cloudList)
                        }
                    }
                }
        }
    }

    private fun txFingerprint(
        type: String,
        dateMillis: Long,
        amount: Double,
        category: String,
        merchantOrNote: String,
        familyMember: String
    ): String {
        val minuteBucket = dateMillis / 60_000L
        val paise = (amount * 100.0).roundToLong()
        return listOf(
            type.trim().uppercase(Locale.US),
            minuteBucket.toString(),
            paise.toString(),
            category.trim().lowercase(Locale.US),
            merchantOrNote.trim().lowercase(Locale.US),
            familyMember.trim().lowercase(Locale.US)
        ).joinToString("|")
    }

    private suspend fun applyCloudExpensesToRoom(cloudList: List<SharedHouseholdExpense>): Int =
        withContext(Dispatchers.IO) {
            val localTxs = localDb.transactionDao().getAllOnce()
            val byCloudRef = localTxs.associateBy { it.referenceId }.toMutableMap()
            val byFingerprint = localTxs
                .filter { !it.referenceId.startsWith(FamilyLiveSyncRepository.CLOUD_REF_PREFIX) }
                .associateBy {
                    txFingerprint(it.type, it.dateMillis, it.amount, it.category, it.merchantOrNote, it.familyMember)
                }.toMutableMap()

            var changed = 0
            for (exp in cloudList) {
                if (exp.id.isBlank()) continue
                val cloudRef = FamilyLiveSyncRepository.toCloudReferenceId(exp.id)
                val existingByRef = byCloudRef[cloudRef]

                if (exp.deleted) {
                    if (existingByRef != null) {
                        localDb.transactionDao().deleteById(existingByRef.id)
                        byCloudRef.remove(cloudRef)
                        changed++
                    }
                    continue
                }

                if (exp.familyMember.isNotBlank() && !exp.familyMember.equals("All", ignoreCase = true)) {
                    onMemberDiscovered(exp.familyMember)
                }

                if (existingByRef != null) {
                    val isDifferent =
                        existingByRef.type != exp.type ||
                            abs(existingByRef.amount - exp.amount) > 0.001 ||
                            existingByRef.category != exp.category ||
                            existingByRef.merchantOrNote != exp.merchantOrNote ||
                            existingByRef.dateMillis != exp.dateMillis ||
                            existingByRef.profileTag != exp.profileTag ||
                            existingByRef.familyMember != exp.familyMember ||
                            existingByRef.tags != exp.tags ||
                            existingByRef.reimbursementStatus != exp.reimbursementStatus

                    if (isDifferent) {
                        val updated = existingByRef.copy(
                            type = exp.type,
                            amount = exp.amount,
                            category = exp.category,
                            merchantOrNote = exp.merchantOrNote,
                            dateMillis = exp.dateMillis,
                            profileTag = exp.profileTag,
                            familyMember = exp.familyMember,
                            tags = exp.tags,
                            reimbursementStatus = exp.reimbursementStatus
                        )
                        localDb.transactionDao().upsert(updated)
                        byCloudRef[cloudRef] = updated
                        changed++
                    }
                } else {
                    val fp = txFingerprint(
                        exp.type, exp.dateMillis, exp.amount,
                        exp.category, exp.merchantOrNote, exp.familyMember
                    )
                    val matchedUnlinked = byFingerprint.remove(fp)
                    if (matchedUnlinked != null) {
                        // Link existing local entry to its cloud document ID without duplicating
                        val linked = matchedUnlinked.copy(referenceId = cloudRef)
                        localDb.transactionDao().upsert(linked)
                        byCloudRef[cloudRef] = linked
                        changed++
                    } else {
                        // Brand-new entry from spouse's phone! Insert cleanly into Room
                        val inserted = TransactionEntity(
                            id = 0L,
                            type = exp.type,
                            amount = exp.amount,
                            category = exp.category,
                            merchantOrNote = exp.merchantOrNote,
                            dateMillis = exp.dateMillis,
                            accountId = 0L,
                            referenceId = cloudRef,
                            profileTag = exp.profileTag,
                            familyMember = exp.familyMember,
                            tags = exp.tags,
                            reimbursementStatus = exp.reimbursementStatus
                        )
                        val rowId = localDb.transactionDao().upsert(inserted)
                        byCloudRef[cloudRef] = inserted.copy(id = rowId)
                        changed++
                    }
                }
            }
            changed
        }

    fun createHousehold(householdName: String, ownerLabel: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusBanner = null) }
            val result = repo.createHousehold(householdName, ownerLabel)
            result.onSuccess { household ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeHousehold = household,
                        statusBanner = "Household '${household.name}' created! Share code ${household.id} with your spouse."
                    )
                }
                onStatusNotice("Live Family Sync created! Share code ${household.id} with your spouse.")
                syncAllUnsyncedLocalExpenses(silent = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = friendlyFirestoreErrorMessage(err, "Could not create household.")
                    )
                }
            }
        }
    }

    fun joinHousehold(inviteCode: String, memberLabel: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusBanner = null) }
            val result = repo.joinHousehold(inviteCode, memberLabel)
            result.onSuccess { household ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeHousehold = household,
                        statusBanner = "Joined '${household.name}'! Expenses now sync live automatically."
                    )
                }
                onStatusNotice("Connected to '${household.name}'! Live two-phone sync is active.")
                syncAllUnsyncedLocalExpenses(silent = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = friendlyFirestoreErrorMessage(err, "Could not join household.")
                    )
                }
            }
        }
    }

    fun toggleJoinOpen(joinOpen: Boolean) {
        val household = _uiState.value.activeHousehold ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repo.setHouseholdJoinOpen(household.id, joinOpen)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusBanner = if (joinOpen) "Household invites unlocked." else "Household invites locked — no new members can join."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = friendlyFirestoreErrorMessage(err))
                    }
                }
        }
    }

    fun updateMyMemberLabel(newLabel: String) {
        val household = _uiState.value.activeHousehold
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = if (household != null) {
                repo.updateMemberLabelInHousehold(household, newLabel)
            } else {
                repo.updateUserProfileSelection(deviceMemberLabel = newLabel)
            }
            res.onSuccess {
                onMemberDiscovered(newLabel)
                _uiState.update { it.copy(isBusy = false, statusBanner = "Phone member tag set to $newLabel.") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = friendlyFirestoreErrorMessage(err)) }
            }
        }
    }

    fun leaveCurrentHousehold() {
        val household = _uiState.value.activeHousehold ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repo.leaveHousehold(household)
                .onSuccess {
                    expensesJob?.cancel()
                    activeListeningHouseholdId = null
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeHousehold = null,
                            syncedCloudCount = 0,
                            statusBanner = "Disconnected from '${household.name}'. Local expenses remain safe on your phone."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = friendlyFirestoreErrorMessage(err)) }
                }
        }
    }

    /**
     * Automatically called whenever the user adds or edits an expense/income on this phone.
     */
    fun pushLocalTransaction(tx: TransactionEntity) {
        val household = _uiState.value.activeHousehold ?: return
        if (tx.type != "EXPENSE" && tx.type != "INCOME") return
        if (tx.amount <= 0.0) return
        // Prefer this phone's local device member label so two phones sharing the same Gmail keep distinct tags (Wife / Husband)
        val fallbackLabel = getLocalDeviceMemberLabel().takeIf { it.isNotBlank() && it != "All" }
            ?: _uiState.value.userProfile?.deviceMemberLabel
            ?: household.memberLabels[currentUserId]
            ?: "Self"

        viewModelScope.launch {
            repo.upsertSharedExpense(
                household = household,
                tx = tx,
                fallbackMemberLabel = fallbackLabel
            ).onSuccess { docId ->
                val expectedRef = FamilyLiveSyncRepository.toCloudReferenceId(docId)
                if (tx.id > 0L && tx.referenceId != expectedRef) {
                    withContext(Dispatchers.IO) {
                        localDb.transactionDao().upsert(tx.copy(referenceId = expectedRef))
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = friendlyFirestoreErrorMessage(err, "Sync queued offline."))
                }
            }
        }
    }

    /**
     * Automatically called whenever the user deletes an expense/income on this phone.
     */
    fun pushLocalDelete(tx: TransactionEntity) {
        val household = _uiState.value.activeHousehold ?: return
        val docId = FamilyLiveSyncRepository.extractCloudDocId(tx.referenceId) ?: return
        viewModelScope.launch {
            repo.softDeleteSharedExpense(household.id, docId)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = friendlyFirestoreErrorMessage(err)) }
                }
        }
    }

    /**
     * Uploads any pre-existing local Room expenses that haven't been synced to the household yet.
     */
    fun syncAllUnsyncedLocalExpenses(silent: Boolean = false) {
        val household = _uiState.value.activeHousehold ?: return
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val fallbackLabel = _uiState.value.userProfile?.deviceMemberLabel
                ?: household.memberLabels[currentUserId]
                ?: "Self"

            val unsynced = withContext(Dispatchers.IO) {
                localDb.transactionDao().getAllOnce().filter { tx ->
                    (tx.type == "EXPENSE" || tx.type == "INCOME") &&
                        tx.amount > 0.0 &&
                        !tx.referenceId.startsWith(FamilyLiveSyncRepository.CLOUD_REF_PREFIX)
                }
            }

            var uploaded = 0
            for (tx in unsynced) {
                val res = repo.upsertSharedExpense(household, tx, fallbackLabel)
                res.onSuccess { docId ->
                    val ref = FamilyLiveSyncRepository.toCloudReferenceId(docId)
                    withContext(Dispatchers.IO) {
                        localDb.transactionDao().upsert(tx.copy(referenceId = ref))
                    }
                    uploaded++
                }
            }
            if (!silent) {
                val msg = if (uploaded > 0) "Synced $uploaded local expense(s) to '${household.name}'."
                else "All local expenses are already synced live."
                _uiState.update { it.copy(isBusy = false, statusBanner = msg) }
                onStatusNotice(msg)
            }
        }
    }

    /**
     * One-tap Expenses Sync (top-bar Auto-Sync icon & Settings → Backup & Export):
     * Fetches the latest cloud expenses from Firestore, merges them into Room, AND uploads any unsynced local edits.
     */
    fun syncExpensesNow() {
        val household = _uiState.value.activeHousehold
        if (household == null) {
            createHousehold("Family Expenses", getLocalDeviceMemberLabel().ifBlank { "Self" })
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            var fetchedChanges = 0
            var cloudTotal = _uiState.value.syncedCloudCount
            repo.fetchHouseholdExpensesOnce(household.id, currentUserId)
                .onSuccess { cloudList ->
                    latestCloudExpenses = cloudList
                    cloudTotal = cloudList.count { !it.deleted }
                    fetchedChanges = applyCloudExpensesToRoom(cloudList)
                    if (fetchedChanges > 0) onWidgetRefresh()
                }
                .onFailure { err ->
                    val msg = friendlyFirestoreErrorMessage(err, "Could not fetch cloud expenses.")
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onStatusNotice(msg)
                    return@launch
                }

            val fallbackLabel = getLocalDeviceMemberLabel().takeIf { it.isNotBlank() && it != "All" }
                ?: _uiState.value.userProfile?.deviceMemberLabel
                ?: household.memberLabels[currentUserId]
                ?: "Self"
            val unsynced = withContext(Dispatchers.IO) {
                localDb.transactionDao().getAllOnce().filter { tx ->
                    (tx.type == "EXPENSE" || tx.type == "INCOME") &&
                        tx.amount > 0.0 &&
                        !tx.referenceId.startsWith(FamilyLiveSyncRepository.CLOUD_REF_PREFIX)
                }
            }
            var uploaded = 0
            for (tx in unsynced) {
                repo.upsertSharedExpense(household, tx, fallbackLabel).onSuccess { docId ->
                    val ref = FamilyLiveSyncRepository.toCloudReferenceId(docId)
                    withContext(Dispatchers.IO) {
                        localDb.transactionDao().upsert(tx.copy(referenceId = ref))
                    }
                    uploaded++
                }
            }
            val msg = when {
                fetchedChanges > 0 && uploaded > 0 ->
                    "Expenses synced: fetched $fetchedChanges edit(s) & uploaded $uploaded."
                fetchedChanges > 0 ->
                    "Fetched $fetchedChanges latest expense edit(s) from '${household.name}'."
                uploaded > 0 ->
                    "Uploaded $uploaded local expense(s) to '${household.name}'."
                else ->
                    "Expenses up to date ($cloudTotal synced in '${household.name}')."
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    syncedCloudCount = maxOf(cloudTotal, cloudTotal + uploaded),
                    lastSyncedAtMillis = System.currentTimeMillis(),
                    statusBanner = msg,
                    errorMessage = null
                )
            }
            onStatusNotice(msg)
        }
    }

    /**
     * Detach all active Firestore listeners synchronously before signing out to prevent PERMISSION_DENIED races.
     */
    fun detachListenersForSignOut() {
        expensesJob?.cancel()
        householdsJob?.cancel()
        profileJob?.cancel()
        cloudBackupJob?.cancel()
        expensesJob = null
        householdsJob = null
        profileJob = null
        cloudBackupJob = null
        activeListeningHouseholdId = null
    }

    override fun onCleared() {
        super.onCleared()
        detachListenersForSignOut()
    }

    private companion object {
        const val TAG = "FamilyLiveSyncVM"
    }
}

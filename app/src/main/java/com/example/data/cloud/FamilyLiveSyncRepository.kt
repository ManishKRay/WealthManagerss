package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.local.TransactionEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID

/**
 * Firestore repository for real-time Husband & Wife multi-phone expense sync.
 * Strictly initializes with R.string.firestore_database_id (never default database),
 * delegates authentication to UI layer, validates all inputs against firestore.rules,
 * and returns Result<T> on all mutations with structured handleFirestoreError logging.
 */
class FamilyLiveSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val CLOUD_REF_PREFIX = "cloud:"
        private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val VALID_REIMB_STATUSES = setOf("NONE", "PENDING", "REIMBURSED")
        private val VALID_TX_TYPES = setOf("EXPENSE", "INCOME")
        private val secureRandom = SecureRandom()

        fun generateInviteCode(): String = buildString(8) {
            repeat(8) { append(CODE_CHARS[secureRandom.nextInt(CODE_CHARS.length)]) }
        }

        fun extractCloudDocId(referenceId: String): String? {
            return if (referenceId.startsWith(CLOUD_REF_PREFIX)) {
                referenceId.removePrefix(CLOUD_REF_PREFIX).takeIf { it.isNotBlank() }
            } else {
                null
            }
        }

        fun toCloudReferenceId(docId: String): String = "$CLOUD_REF_PREFIX$docId"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing live sync.")
    }

    private fun sanitizeLabel(raw: String, fallback: String, maxLen: Int): String {
        val cleaned = raw.trim().take(maxLen)
        return cleaned.ifBlank { fallback }
    }

    fun observeUserProfile(uid: String): Flow<UserSyncProfile?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserSyncProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyHouseholds(uid: String): Flow<List<FamilyHousehold>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "households"
        emitAll(
            db.collection("households")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FamilyHousehold::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHouseholdExpenses(householdId: String, uid: String): Flow<List<SharedHouseholdExpense>> = flow {
        require(householdId.isNotBlank() && uid.isNotBlank()) { "Household ID and UID required." }
        val path = "households/$householdId/expenses"
        emitAll(
            db.collection("households")
                .document(householdId)
                .collection("expenses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SharedHouseholdExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchHouseholdExpensesOnce(
        householdId: String,
        uid: String
    ): Result<List<SharedHouseholdExpense>> {
        val path = "households/$householdId/expenses"
        return try {
            requireUserId()
            require(householdId.isNotBlank() && uid.isNotBlank()) { "Household ID and UID required." }
            val snap = db.collection("households")
                .document(householdId)
                .collection("expenses")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val list = snap.toObjects(SharedHouseholdExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun ensureUserProfile(
        displayName: String,
        deviceMemberLabel: String
    ): Result<UserSyncProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid"
        return try {
            requireUserId()
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserSyncProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val safeDisplay = sanitizeLabel(displayName, "Family Member", 80)
            val safeMember = sanitizeLabel(deviceMemberLabel, "Self", 40)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeDisplay,
                "deviceMemberLabel" to safeMember,
                "activeHouseholdId" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(
                UserSyncProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeDisplay,
                    deviceMemberLabel = safeMember,
                    activeHouseholdId = ""
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfileSelection(
        deviceMemberLabel: String,
        activeHouseholdId: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid"
        return try {
            requireUserId()
            val safeMember = sanitizeLabel(deviceMemberLabel, "Self", 40)
            val updates = mutableMapOf<String, Any>(
                "deviceMemberLabel" to safeMember,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (activeHouseholdId != null) {
                val cleanCode = activeHouseholdId.trim().uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }.take(32)
                updates["activeHouseholdId"] = cleanCode
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createHousehold(
        householdName: String,
        ownerLabel: String
    ): Result<FamilyHousehold> {
        var path = "households"
        return try {
            val uid = requireUserId()
            val safeName = sanitizeLabel(householdName, "Our Family", 60)
            val safeLabel = sanitizeLabel(ownerLabel, "Husband", 40)
            val code = generateInviteCode()
            path = "households/$code"

            val payload = mapOf(
                "name" to safeName,
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "memberLabels" to mapOf(uid to safeLabel),
                "joinOpen" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("households").document(code).set(payload).await()

            // Persist activeHouseholdId in user profile
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "deviceMemberLabel" to safeLabel,
                        "activeHouseholdId" to code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to sanitizeLabel(auth.currentUser?.displayName.orEmpty(), safeLabel, 80),
                        "deviceMemberLabel" to safeLabel,
                        "activeHouseholdId" to code,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                FamilyHousehold(
                    id = code,
                    name = safeName,
                    ownerId = uid,
                    memberUids = listOf(uid),
                    memberLabels = mapOf(uid to safeLabel),
                    joinOpen = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinHousehold(
        rawInviteCode: String,
        memberLabel: String
    ): Result<FamilyHousehold> {
        val code = rawInviteCode.trim().uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }
        val path = "households/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 6..16) { "Enter a valid 8-character Household Code." }
            val safeLabel = sanitizeLabel(memberLabel, "Wife", 40)

            val docRef = db.collection("households").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Household code '$code' was not found."))
            }
            val household = snap.toObject(FamilyHousehold::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not read household details."))

            val alreadyMember = uid in household.memberUids
            if (!alreadyMember) {
                if (!household.joinOpen) {
                    return Result.failure(IllegalStateException("This household is locked. Ask the creator to unlock invites temporarily."))
                }
                if (household.memberUids.size >= 6) {
                    return Result.failure(IllegalStateException("This household already has the maximum of 6 members."))
                }
                val nextUids = (household.memberUids + uid).distinct()
                val nextLabels = household.memberLabels.toMutableMap().apply { put(uid, safeLabel) }
                docRef.update(
                    mapOf(
                        "memberUids" to nextUids,
                        "memberLabels" to nextLabels,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (household.memberLabels[uid] != safeLabel) {
                val nextLabels = household.memberLabels.toMutableMap().apply { put(uid, safeLabel) }
                docRef.update(
                    mapOf(
                        "memberLabels" to nextLabels,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Save active household in user's profile
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "deviceMemberLabel" to safeLabel,
                        "activeHouseholdId" to code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to sanitizeLabel(auth.currentUser?.displayName.orEmpty(), safeLabel, 80),
                        "deviceMemberLabel" to safeLabel,
                        "activeHouseholdId" to code,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                household.copy(
                    id = code,
                    memberUids = (household.memberUids + uid).distinct(),
                    memberLabels = household.memberLabels + (uid to safeLabel)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setHouseholdJoinOpen(householdId: String, joinOpen: Boolean): Result<Unit> {
        val path = "households/$householdId"
        return try {
            requireUserId()
            require(householdId.isNotBlank()) { "Household ID required." }
            db.collection("households").document(householdId).update(
                mapOf(
                    "joinOpen" to joinOpen,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberLabelInHousehold(
        household: FamilyHousehold,
        newLabel: String
    ): Result<Unit> {
        val path = "households/${household.id}"
        return try {
            val uid = requireUserId()
            val safeLabel = sanitizeLabel(newLabel, "Self", 40)
            val nextLabels = household.memberLabels.toMutableMap().apply { put(uid, safeLabel) }
            db.collection("households").document(household.id).update(
                mapOf(
                    "memberLabels" to nextLabels,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            updateUserProfileSelection(deviceMemberLabel = safeLabel)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveHousehold(household: FamilyHousehold): Result<Unit> {
        val path = "households/${household.id}"
        return try {
            val uid = requireUserId()
            if (household.ownerId != uid) {
                val remaining = household.memberUids.filter { it != uid }
                val remainingLabels = household.memberLabels.filterKeys { it != uid }
                db.collection("households").document(household.id).update(
                    mapOf(
                        "memberUids" to remaining,
                        "memberLabels" to remainingLabels,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            updateUserProfileSelection(
                deviceMemberLabel = household.memberLabels[uid] ?: "Self",
                activeHouseholdId = ""
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSharedExpense(
        household: FamilyHousehold,
        tx: TransactionEntity,
        fallbackMemberLabel: String,
        existingDocId: String? = null
    ): Result<String> {
        val safeType = tx.type.uppercase(Locale.US)
        if (safeType !in VALID_TX_TYPES) {
            return Result.failure(IllegalArgumentException("Only EXPENSE and INCOME transactions sync to family ledger."))
        }
        if (tx.amount <= 0.0 || tx.amount > 1_000_000_000.0) {
            return Result.failure(IllegalArgumentException("Amount must be between 0 and 1,000,000,000."))
        }
        var docPath = "households/${household.id}/expenses"
        return try {
            val uid = requireUserId()
            val memberUids = (household.memberUids + uid).distinct().take(6)
            val safeCategory = sanitizeLabel(tx.category, "General", 60)
            val safeMerchant = tx.merchantOrNote.trim().take(200)
            val safeDateMillis = if (tx.dateMillis > 0L) tx.dateMillis else System.currentTimeMillis()
            val safeProfile = sanitizeLabel(tx.profileTag, "Personal", 40)
            val safeMember = sanitizeLabel(tx.familyMember, fallbackMemberLabel.ifBlank { "Self" }, 40)
            val safeTags = tx.tags.trim().take(120)
            val safeReimb = tx.reimbursementStatus.uppercase(Locale.US).takeIf { it in VALID_REIMB_STATUSES } ?: "NONE"

            val expensesCol = db.collection("households").document(household.id).collection("expenses")
            val resolvedDocId = existingDocId?.takeIf { it.isNotBlank() }
                ?: extractCloudDocId(tx.referenceId)

            if (resolvedDocId != null) {
                val docRef = expensesCol.document(resolvedDocId)
                docPath = docRef.path
                val snap = docRef.get().await()
                if (snap.exists()) {
                    // Partial update preserving immutable createdAt, authorUid, householdId
                    docRef.update(
                        mapOf(
                            "type" to safeType,
                            "amount" to tx.amount,
                            "category" to safeCategory,
                            "merchantOrNote" to safeMerchant,
                            "dateMillis" to safeDateMillis,
                            "profileTag" to safeProfile,
                            "familyMember" to safeMember,
                            "tags" to safeTags,
                            "reimbursementStatus" to safeReimb,
                            "deleted" to false,
                            "memberUids" to memberUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    return Result.success(resolvedDocId)
                }
            }

            val newId = resolvedDocId ?: "exp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val docRef = expensesCol.document(newId)
            docPath = docRef.path
            val createPayload = mapOf(
                "householdId" to household.id,
                "authorUid" to uid,
                "memberUids" to memberUids,
                "type" to safeType,
                "amount" to tx.amount,
                "category" to safeCategory,
                "merchantOrNote" to safeMerchant,
                "dateMillis" to safeDateMillis,
                "profileTag" to safeProfile,
                "familyMember" to safeMember,
                "tags" to safeTags,
                "reimbursementStatus" to safeReimb,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(createPayload).await()
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun softDeleteSharedExpense(householdId: String, docId: String): Result<Unit> {
        val docPath = "households/$householdId/expenses/$docId"
        return try {
            requireUserId()
            require(householdId.isNotBlank() && docId.isNotBlank()) { "Household ID and document ID required." }
            db.collection("households")
                .document(householdId)
                .collection("expenses")
                .document(docId)
                .update(
                    mapOf(
                        "deleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * When a spouse joins the household, backfill the expanded memberUids onto existing
     * household expenses so the newly joined phone immediately sees full history via real-time query.
     */
    suspend fun backfillMemberUids(
        household: FamilyHousehold,
        cloudExpenses: List<SharedHouseholdExpense>
    ): Result<Int> {
        val path = "households/${household.id}/expenses"
        return try {
            val uid = requireUserId()
            val targetMembers = household.memberUids.distinct().take(6)
            if (uid !in targetMembers) return Result.success(0)
            val staleDocs = cloudExpenses.filter { exp ->
                exp.id.isNotBlank() && !exp.memberUids.containsAll(targetMembers)
            }
            if (staleDocs.isEmpty()) return Result.success(0)

            var updatedCount = 0
            staleDocs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { exp ->
                    val ref = db.collection("households")
                        .document(household.id)
                        .collection("expenses")
                        .document(exp.id)
                    batch.update(
                        ref,
                        mapOf(
                            "memberUids" to targetMembers,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    updatedCount++
                }
                batch.commit().await()
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Private Gmail-Linked AES-256 Encrypted Wealth Cloud Backup ---
    fun observeLatestWealthBackup(uid: String): Flow<WealthCloudBackupDoc?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$uid/wealth_backups/latest"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("wealth_backups")
                .document("latest")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WealthCloudBackupDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun uploadWealthCloudBackup(
        encryptedBase64: String,
        sizeBytes: Long,
        recordCount: Int,
        deviceLabel: String,
        updatedAtMillis: Long
    ): Result<WealthCloudBackupDoc> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sign in with Google first."))
        val path = "users/$uid/wealth_backups/latest"
        return try {
            requireUserId()
            require(encryptedBase64.isNotBlank() && encryptedBase64.length <= 920_000) {
                "Cloud backup exceeds 900 KB limit. Use local Drive / File AES-256 backup for very large vaults."
            }
            val safeSize = sizeBytes.coerceIn(1L, 1_048_576L)
            val safeRecords = recordCount.coerceIn(0, 100_000)
            val safeDevice = sanitizeLabel(deviceLabel, "Android Phone", 60)
            val safeUpdated = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis()

            val docRef = db.collection("users")
                .document(uid)
                .collection("wealth_backups")
                .document("latest")

            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "backupVersion" to 1,
                        "sizeBytes" to safeSize,
                        "recordCount" to safeRecords,
                        "deviceLabel" to safeDevice,
                        "encryptedPayload" to encryptedBase64,
                        "updatedAtMillis" to safeUpdated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "backupVersion" to 1,
                        "sizeBytes" to safeSize,
                        "recordCount" to safeRecords,
                        "deviceLabel" to safeDevice,
                        "encryptedPayload" to encryptedBase64,
                        "updatedAtMillis" to safeUpdated,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(
                WealthCloudBackupDoc(
                    id = "latest",
                    ownerUid = uid,
                    backupVersion = 1,
                    sizeBytes = safeSize,
                    recordCount = safeRecords,
                    deviceLabel = safeDevice,
                    encryptedPayload = encryptedBase64,
                    updatedAtMillis = safeUpdated
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchLatestWealthBackup(): Result<WealthCloudBackupDoc?> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sign in with Google first."))
        val path = "users/$uid/wealth_backups/latest"
        return try {
            requireUserId()
            val snap = db.collection("users")
                .document(uid)
                .collection("wealth_backups")
                .document("latest")
                .get()
                .await()
            val doc = if (snap.exists()) {
                snap.toObject(WealthCloudBackupDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }
}

package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserSyncProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val deviceMemberLabel: String = "Self",
    val activeHouseholdId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyHousehold(
    @DocumentId val id: String = "",
    val name: String = "Family Expenses",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val memberLabels: Map<String, String> = emptyMap(),
    val joinOpen: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedHouseholdExpense(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val authorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = "EXPENSE",
    val amount: Double = 0.0,
    val category: String = "General",
    val merchantOrNote: String = "",
    val dateMillis: Long = 0L,
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val tags: String = "",
    val reimbursementStatus: String = "NONE",
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WealthCloudBackupDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val backupVersion: Int = 1,
    val sizeBytes: Long = 0L,
    val recordCount: Int = 0,
    val deviceLabel: String = "Android Phone",
    val encryptedPayload: String = "",
    val updatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

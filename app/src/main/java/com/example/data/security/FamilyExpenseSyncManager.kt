package com.example.data.security

import android.content.Context
import android.net.Uri
import com.example.data.local.AppDatabase
import com.example.data.local.CustomCategoryEntity
import com.example.data.local.MemberSpendLimitEntity
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class FamilySyncMergeResult(
    val senderLabel: String,
    val addedTransactions: Int,
    val skippedDuplicates: Int,
    val addedCategories: Int,
    val discoveredMembers: List<String>
)

/**
 * 100% Free, Zero-Server Husband <-> Wife Smart-Merge Expense Sync.
 * Uses AES-256-GCM encryption so spouses can exchange expense sync files over WhatsApp,
 * Quick Share, Telegram, or a shared Google Drive folder and merge BOTH phones' entries
 * cleanly without ever overwriting or duplicating each other's expenses.
 */
object FamilyExpenseSyncManager {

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

    suspend fun createEncryptedFamilyExpensePack(
        db: AppDatabase,
        senderLabel: String,
        password: String
    ): Pair<ByteArray, Int> = withContext(Dispatchers.IO) {
        val txs = db.transactionDao().getAllOnce().filter { it.type != "TRANSFER" }
        val customCats = db.customCategoryDao().getAllOnce()
        val limits = db.memberSpendLimitDao().getAllOnce()

        val root = JSONObject().apply {
            put("packType", "FAMILY_EXPENSE_SYNC_V1")
            put("senderLabel", senderLabel.trim().ifBlank { "Family Member" })
            put("exportedAtMillis", System.currentTimeMillis())
        }

        val txArr = JSONArray()
        txs.forEach { t ->
            txArr.put(JSONObject().apply {
                put("type", t.type)
                put("amount", t.amount)
                put("category", t.category)
                put("merchantOrNote", t.merchantOrNote)
                put("dateMillis", t.dateMillis)
                put("profileTag", t.profileTag)
                put("familyMember", t.familyMember.ifBlank { senderLabel.ifBlank { "Self" } })
                put("tags", t.tags)
                put("reimbursementStatus", t.reimbursementStatus)
            })
        }
        root.put("transactions", txArr)

        val catArr = JSONArray()
        customCats.forEach { c ->
            catArr.put(JSONObject().apply {
                put("name", c.name)
                put("colorArgb", c.colorArgb)
                put("isHidden", c.isHidden)
                put("isCustom", c.isCustom)
                put("sortOrder", c.sortOrder)
            })
        }
        root.put("customCategories", catArr)

        val limitArr = JSONArray()
        limits.forEach { l ->
            limitArr.put(JSONObject().apply {
                put("memberName", l.memberName)
                put("monthlyLimit", l.monthlyLimit)
            })
        }
        root.put("memberSpendLimits", limitArr)

        val encrypted = VaultCryptoManager.encryptAes256Gcm(
            root.toString().toByteArray(Charsets.UTF_8),
            password
        )
        encrypted to txs.size
    }

    suspend fun prepareShareableSyncFile(
        context: Context,
        db: AppDatabase,
        senderLabel: String,
        password: String
    ): Pair<File, Int> = withContext(Dispatchers.IO) {
        val (bytes, count) = createEncryptedFamilyExpensePack(db, senderLabel, password)
        val dir = File(context.cacheDir, "sync_share").apply { mkdirs() }
        val safeSender = senderLabel.trim().replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "Family" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(dir, "FamilySync_${safeSender}_$stamp.dvexp")
        outFile.writeBytes(bytes)
        outFile to count
    }

    suspend fun writeSyncPackToUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        senderLabel: String,
        password: String
    ): Int = withContext(Dispatchers.IO) {
        val (bytes, count) = createEncryptedFamilyExpensePack(db, senderLabel, password)
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(bytes)
            os.flush()
        } ?: throw IllegalStateException("Could not write family sync file.")
        count
    }

    suspend fun mergeFromSyncUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        password: String
    ): FamilySyncMergeResult = withContext(Dispatchers.IO) {
        val encryptedBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected sync file.")
        val plainBytes = VaultCryptoManager.decryptAes256Gcm(encryptedBytes, password)
        val root = JSONObject(String(plainBytes, Charsets.UTF_8))

        val sender = root.optString("senderLabel", "Family Member")
        val existingTxs = db.transactionDao().getAllOnce()
        val existingFingerprints = existingTxs.map {
            txFingerprint(it.type, it.dateMillis, it.amount, it.category, it.merchantOrNote, it.familyMember)
        }.toMutableSet()

        var addedTx = 0
        var skippedDup = 0
        val discoveredMembers = linkedSetOf<String>()

        root.optJSONArray("transactions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val type = o.optString("type", "EXPENSE")
                if (type == "TRANSFER") continue
                val amount = o.optDouble("amount", 0.0)
                if (amount <= 0.0) continue
                val category = o.optString("category", "General")
                val merchant = o.optString("merchantOrNote", "")
                val dateMs = o.optLong("dateMillis", System.currentTimeMillis())
                val profileTag = o.optString("profileTag", "Personal")
                val member = o.optString("familyMember", sender).ifBlank { sender }
                val tags = o.optString("tags", "")
                val reimb = o.optString("reimbursementStatus", "NONE")

                if (member.isNotBlank() && !member.equals("All", ignoreCase = true)) {
                    discoveredMembers.add(member)
                }

                val fp = txFingerprint(type, dateMs, amount, category, merchant, member)
                if (fp in existingFingerprints) {
                    skippedDup++
                } else {
                    db.transactionDao().upsert(
                        TransactionEntity(
                            id = 0L,
                            type = type,
                            amount = amount,
                            category = category,
                            merchantOrNote = merchant,
                            dateMillis = dateMs,
                            accountId = 0L,
                            profileTag = profileTag,
                            familyMember = member,
                            tags = tags,
                            reimbursementStatus = reimb
                        )
                    )
                    existingFingerprints.add(fp)
                    addedTx++
                }
            }
        }

        // Merge any missing custom categories (never overwrite user's existing visibility prefs)
        val existingCats = db.customCategoryDao().getAllOnce().map { it.name.lowercase(Locale.US) }.toSet()
        var addedCats = 0
        root.optJSONArray("customCategories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val catName = o.optString("name", "").trim()
                if (catName.isNotBlank() && catName.lowercase(Locale.US) !in existingCats) {
                    db.customCategoryDao().upsert(
                        CustomCategoryEntity(
                            name = catName,
                            colorArgb = o.optLong("colorArgb", 0xFF0EA5E9L),
                            isHidden = o.optBoolean("isHidden", false),
                            isCustom = o.optBoolean("isCustom", true),
                            sortOrder = o.optInt("sortOrder", 100)
                        )
                    )
                    addedCats++
                }
            }
        }

        // Merge member spend limits if not already set locally
        val existingLimits = db.memberSpendLimitDao().getAllOnce().map { it.memberName.lowercase(Locale.US) }.toSet()
        root.optJSONArray("memberSpendLimits")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val memberName = o.optString("memberName", "").trim()
                val limit = o.optDouble("monthlyLimit", 0.0)
                if (memberName.isNotBlank() && limit > 0.0 && memberName.lowercase(Locale.US) !in existingLimits) {
                    db.memberSpendLimitDao().upsert(MemberSpendLimitEntity(memberName, limit))
                }
            }
        }

        FamilySyncMergeResult(
            senderLabel = sender,
            addedTransactions = addedTx,
            skippedDuplicates = skippedDup,
            addedCategories = addedCats,
            discoveredMembers = discoveredMembers.toList()
        )
    }
}

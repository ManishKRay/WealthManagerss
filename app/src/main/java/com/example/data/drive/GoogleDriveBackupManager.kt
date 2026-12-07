package com.example.data.drive

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.TransactionEntity
import com.example.data.security.FreeCloudSyncManager
import com.example.data.security.VaultCryptoManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong

enum class DriveAccountSlot {
    EXPENSES,
    WEALTH
}

sealed class DriveAuthResult {
    data class Authorized(val accessToken: String, val email: String) : DriveAuthResult()
    data class NeedsConsent(val intentSender: IntentSender) : DriveAuthResult()
    data class Error(val message: String) : DriveAuthResult()
}

data class DriveFileMetadata(
    val fileId: String,
    val fileName: String,
    val modifiedTimeMillis: Long,
    val sizeBytes: Long
)

data class ExpensesDriveSyncResult(
    val fileMetadata: DriveFileMetadata,
    val importedFromDriveCount: Int,
    val totalSyncedCount: Int,
    val discoveredMembers: List<String>
)

data class WealthDriveBackupResult(
    val fileMetadata: DriveFileMetadata,
    val recordCount: Int
)

data class WealthDriveRestoreResult(
    val fileMetadata: DriveFileMetadata,
    val restoredRecordCount: Int
)

/**
 * Real Google Drive OAuth2 + Drive REST API v3 Backup & Restore Manager.
 * Supports TWO completely independent Google Drive accounts simultaneously:
 *  - Account #1 (EXPENSES): WealthManager_Backup/wealthmanager_expenses_backup.json
 *  - Account #2 (WEALTH):   WealthManager_Backup/wealthmanager_wealth_vault.wmbackup
 */
object GoogleDriveBackupManager {
    private const val TAG = "GoogleDriveBackup"
    const val DRIVE_FOLDER_NAME = "WealthManager_Backup"
    const val EXPENSES_FILE_NAME = "wealthmanager_expenses_backup.json"
    const val WEALTH_FILE_NAME = "wealthmanager_wealth_vault.wmbackup"

    private const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    private const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    private const val MAX_DOWNLOAD_BYTES = 25L * 1024L * 1024L

    private val DRIVE_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_USERINFO_EMAIL)
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Native Android Google account chooser dialog (zero runtime permissions required).
     */
    fun buildChooseGoogleAccountIntent(currentEmail: String? = null): Intent {
        val preselected = currentEmail
            ?.trim()
            ?.takeIf { it.contains("@") }
            ?.let { Account(it, "com.google") }
        return AccountManager.newChooseAccountIntent(
            preselected,
            null,
            arrayOf("com.google"),
            null,
            null,
            null,
            null
        )
    }

    /**
     * Requests a Google Drive OAuth2 access token for a specific Gmail account via Play Services
     * AuthorizationClient. If the user has not yet granted Drive access for that account,
     * returns DriveAuthResult.NeedsConsent with an IntentSender for the official consent sheet.
     */
    suspend fun authorizeDrive(
        context: Context,
        accountEmail: String?
    ): DriveAuthResult {
        val cleanEmail = accountEmail?.trim().orEmpty()
        return try {
            val reqBuilder = AuthorizationRequest.builder()
                .setRequestedScopes(DRIVE_SCOPES)
            if (cleanEmail.contains("@")) {
                reqBuilder.setAccount(Account(cleanEmail, "com.google"))
            }
            val result = Identity.getAuthorizationClient(context)
                .authorize(reqBuilder.build())
                .awaitGmsTask()

            if (result.hasResolution() && result.pendingIntent != null) {
                DriveAuthResult.NeedsConsent(result.pendingIntent!!.intentSender)
            } else {
                val token = result.accessToken
                if (token.isNullOrBlank()) {
                    DriveAuthResult.Error("Google Drive did not return an access token. Tap to grant permission again.")
                } else {
                    val resolvedEmail = cleanEmail.ifBlank { fetchUserEmail(token).orEmpty() }
                    DriveAuthResult.Authorized(accessToken = token, email = resolvedEmail)
                }
            }
        } catch (e: ApiException) {
            Log.w(TAG, "Drive authorization ApiException status=${e.statusCode}: ${e.message}")
            DriveAuthResult.Error(friendlyDriveAuthError(e))
        } catch (e: Exception) {
            Log.w(TAG, "Drive authorization failed: ${e.message}")
            DriveAuthResult.Error(
                e.localizedMessage ?: "Google Drive authorization failed. Check internet & Google Play Services."
            )
        }
    }

    /**
     * Extracts the OAuth2 access token after the user completes the Google Drive consent IntentSender.
     */
    suspend fun handleConsentResult(
        context: Context,
        resultData: Intent?,
        expectedEmail: String?
    ): DriveAuthResult {
        return try {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(resultData)
            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                DriveAuthResult.Error("Google Drive permission was not granted.")
            } else {
                val email = expectedEmail?.trim().orEmpty().ifBlank { fetchUserEmail(token).orEmpty() }
                DriveAuthResult.Authorized(accessToken = token, email = email)
            }
        } catch (e: ApiException) {
            Log.w(TAG, "Consent result ApiException status=${e.statusCode}: ${e.message}")
            DriveAuthResult.Error(friendlyDriveAuthError(e))
        } catch (e: Exception) {
            Log.w(TAG, "Consent result error: ${e.message}")
            DriveAuthResult.Error(e.localizedMessage ?: "Could not complete Google Drive authorization.")
        }
    }

    private fun friendlyDriveAuthError(e: ApiException): String {
        return when (e.statusCode) {
            10 -> "App signing certificate mismatch (code 10). Install the signed APK built with the registered debug.keystore."
            7 -> "Network error while contacting Google Drive. Check your internet connection."
            12501 -> "Google Drive sign-in was cancelled."
            12500 -> "Google Drive permission failed (code 12500). Verify Google Play Services is updated and try again."
            else -> "Google Drive authorization error (code ${e.statusCode}): ${e.localizedMessage ?: "Please try again."}"
        }
    }

    private suspend fun fetchUserEmail(accessToken: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v2/userinfo")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                JSONObject(body).optString("email", "").trim().takeIf { it.contains("@") }
            }
        }.getOrNull()
    }

    private fun escapeDriveQuery(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    private fun parseRfc3339Millis(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (p in patterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(iso)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return 0L
    }

    private suspend fun ensureBackupFolder(accessToken: String): String = withContext(Dispatchers.IO) {
        val query = "mimeType = 'application/vnd.google-apps.folder' and name = '${escapeDriveQuery(DRIVE_FOLDER_NAME)}' and trashed = false"
        val listUrl = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "1")
            .build()

        val listReq = Request.Builder()
            .url(listUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(listReq).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseDriveApiError(resp.code, bodyStr))
            }
            val files = JSONObject(bodyStr).optJSONArray("files")
            if (files != null && files.length() > 0) {
                val existingId = files.getJSONObject(0).optString("id", "")
                if (existingId.isNotBlank()) return@withContext existingId
            }
        }

        // Folder not found — create WealthManager_Backup folder in Google Drive
        val createMeta = JSONObject().apply {
            put("name", DRIVE_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }
        val createReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(createMeta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(createReq).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseDriveApiError(resp.code, bodyStr))
            }
            val folderId = JSONObject(bodyStr).optString("id", "")
            require(folderId.isNotBlank()) { "Google Drive did not return a backup folder ID." }
            folderId
        }
    }

    suspend fun findBackupFile(
        accessToken: String,
        fileName: String
    ): Pair<String, DriveFileMetadata?> = withContext(Dispatchers.IO) {
        val folderId = ensureBackupFolder(accessToken)
        val query = "'${escapeDriveQuery(folderId)}' in parents and name = '${escapeDriveQuery(fileName)}' and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name,modifiedTime,size)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "1")
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseDriveApiError(resp.code, bodyStr))
            }
            val files = JSONObject(bodyStr).optJSONArray("files")
            if (files == null || files.length() == 0) {
                return@withContext folderId to null
            }
            val obj = files.getJSONObject(0)
            val meta = DriveFileMetadata(
                fileId = obj.optString("id", ""),
                fileName = obj.optString("name", fileName),
                modifiedTimeMillis = parseRfc3339Millis(obj.optString("modifiedTime", "")),
                sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L
            )
            folderId to meta.takeIf { it.fileId.isNotBlank() }
        }
    }

    private suspend fun uploadFileBytes(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        contentBytes: ByteArray,
        existingFileId: String?
    ): DriveFileMetadata = withContext(Dispatchers.IO) {
        val request = if (!existingFileId.isNullOrBlank()) {
            val patchUrl = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl().newBuilder()
                .addPathSegment(existingFileId)
                .addQueryParameter("uploadType", "media")
                .addQueryParameter("fields", "id,name,modifiedTime,size")
                .build()
            Request.Builder()
                .url(patchUrl)
                .header("Authorization", "Bearer $accessToken")
                .patch(contentBytes.toRequestBody(mimeType.toMediaType()))
                .build()
        } else {
            val boundary = "wm_drive_boundary_${UUID.randomUUID().toString().replace("-", "")}"
            val metadataJson = JSONObject().apply {
                put("name", fileName)
                put("parents", JSONArray().put(folderId))
            }.toString()

            val bodyBytes = ByteArrayOutputStream().apply {
                write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
                write(metadataJson.toByteArray(Charsets.UTF_8))
                write("\r\n--$boundary\r\n".toByteArray(Charsets.UTF_8))
                write("Content-Type: $mimeType\r\n\r\n".toByteArray(Charsets.UTF_8))
                write(contentBytes)
                write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }.toByteArray()

            val postUrl = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,size")
                .build()
            Request.Builder()
                .url(postUrl)
                .header("Authorization", "Bearer $accessToken")
                .post(bodyBytes.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
                .build()
        }

        httpClient.newCall(request).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseDriveApiError(resp.code, bodyStr))
            }
            val obj = JSONObject(bodyStr)
            DriveFileMetadata(
                fileId = obj.optString("id", existingFileId.orEmpty()),
                fileName = obj.optString("name", fileName),
                modifiedTimeMillis = parseRfc3339Millis(obj.optString("modifiedTime", ""))
                    .takeIf { it > 0L } ?: System.currentTimeMillis(),
                sizeBytes = obj.optString("size", "0").toLongOrNull()
                    ?.takeIf { it > 0L } ?: contentBytes.size.toLong()
            )
        }
    }

    private suspend fun downloadFileBytes(
        accessToken: String,
        fileId: String
    ): ByteArray = withContext(Dispatchers.IO) {
        val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addPathSegment(fileId)
            .addQueryParameter("alt", "media")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IllegalStateException(parseDriveApiError(resp.code, errBody))
            }
            val contentLength = resp.body?.contentLength() ?: -1L
            require(contentLength <= MAX_DOWNLOAD_BYTES) {
                "Google Drive backup file is too large to restore safely."
            }
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            require(bytes.size <= MAX_DOWNLOAD_BYTES) {
                "Google Drive backup file exceeded maximum size limit."
            }
            bytes
        }
    }

    private fun parseDriveApiError(code: Int, body: String): String {
        val detail = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message", "").orEmpty()
        }.getOrDefault("")
        return when (code) {
            401 -> "Google Drive session expired. Tap Sign In / Switch to re-authorize Google Drive."
            403 -> if (detail.contains("Drive API has not been used", ignoreCase = true) ||
                detail.contains("disabled", ignoreCase = true)
            ) {
                "Google Drive API is not enabled on the project yet. Enable Google Drive API in Google Cloud Console and retry."
            } else {
                "Google Drive permission denied: ${detail.ifBlank { "please re-authorize Drive access." }}"
            }
            404 -> "Backup file not found on Google Drive."
            else -> "Google Drive error ($code): ${detail.ifBlank { "please try again." }}"
        }
    }

    // =========================================================================
    // ACCOUNT #1: EXPENSES GOOGLE DRIVE SMART MERGE BACKUP & RESTORE
    // =========================================================================

    private fun txContentSignature(tx: TransactionEntity): String {
        val cents = (tx.amount * 100.0).roundToLong()
        val note = tx.merchantOrNote.trim().lowercase(Locale.US)
        val cat = tx.category.trim().lowercase(Locale.US)
        val member = tx.familyMember.trim().lowercase(Locale.US)
        return "${tx.type}|${tx.dateMillis}|$cents|$cat|$note|$member"
    }

    private fun ensureStableRefId(tx: TransactionEntity): String {
        return tx.referenceId.trim().takeIf { it.isNotBlank() }
            ?: "exp_${tx.dateMillis}_${(tx.amount * 100.0).roundToLong()}_${tx.id}"
    }

    /**
     * Downloads remote Expenses JSON from Account #1's Google Drive, smart-merges any new family
     * entries into local Room DB without overwriting other phones' edits, and optionally pushes
     * the merged snapshot back to Google Drive.
     */
    suspend fun syncExpensesWithDrive(
        accessToken: String,
        localDb: AppDatabase,
        localFamilyMembers: List<String>,
        deviceMemberLabel: String,
        pendingDeletedRefIds: Set<String> = emptySet(),
        uploadMergedBackToDrive: Boolean = true
    ): ExpensesDriveSyncResult = withContext(Dispatchers.IO) {
        val (folderId, existingMeta) = findBackupFile(accessToken, EXPENSES_FILE_NAME)

        val remoteTxs = mutableListOf<TransactionEntity>()
        val remoteMembers = linkedSetOf<String>()
        val mergedDeletedRefs = linkedSetOf<String>()
        mergedDeletedRefs.addAll(pendingDeletedRefIds.filter { it.isNotBlank() })

        if (existingMeta != null) {
            val rawBytes = downloadFileBytes(accessToken, existingMeta.fileId)
            val jsonStr = String(rawBytes, Charsets.UTF_8)
            if (jsonStr.isNotBlank()) {
                runCatching {
                    val root = JSONObject(jsonStr)
                    root.optJSONArray("familyMembers")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val name = arr.optString(i, "").trim()
                            if (name.isNotBlank() && !name.equals("All", ignoreCase = true)) {
                                remoteMembers.add(name)
                            }
                        }
                    }
                    root.optJSONArray("deletedRefIds")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val ref = arr.optString(i, "").trim()
                            if (ref.isNotBlank()) mergedDeletedRefs.add(ref)
                        }
                    }
                    root.optJSONArray("transactions")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val type = o.optString("type", "EXPENSE")
                            if (type == "TRANSFER") continue
                            val amount = o.optDouble("amount", 0.0)
                            if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) continue
                            val member = o.optString("familyMember", "Self").trim().ifBlank { "Self" }
                            remoteMembers.add(member)
                            remoteTxs.add(
                                TransactionEntity(
                                    id = 0L,
                                    type = type,
                                    amount = amount,
                                    category = o.optString("category", "General").trim().ifBlank { "General" },
                                    merchantOrNote = o.optString("merchantOrNote", "").take(200),
                                    dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                                    accountId = o.optLong("accountId", 0L),
                                    toAccountId = 0L,
                                    receiptPath = null,
                                    referenceId = o.optString("referenceId", "").trim(),
                                    profileTag = o.optString("profileTag", "Personal").ifBlank { "Personal" },
                                    familyMember = member,
                                    tripName = o.optString("tripName", ""),
                                    tags = o.optString("tags", ""),
                                    reimbursementStatus = o.optString("reimbursementStatus", "NONE")
                                )
                            )
                        }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed parsing existing Drive expenses JSON: ${err.message}")
                }
            }
        }

        // Load local expense/income rows & ensure each has a stable referenceId
        val localAll = localDb.transactionDao().getAllOnce().filter { it.type != "TRANSFER" }
        val localByRef = LinkedHashMap<String, TransactionEntity>()
        val localBySig = LinkedHashMap<String, TransactionEntity>()

        for (tx in localAll) {
            val stableRef = ensureStableRefId(tx)
            val normalized = if (tx.referenceId.isBlank()) {
                val updated = tx.copy(referenceId = stableRef)
                localDb.transactionDao().upsert(updated)
                updated
            } else tx

            if (stableRef in mergedDeletedRefs && stableRef !in pendingDeletedRefIds) {
                // Deleted on another synced family phone — remove locally too
                localDb.transactionDao().deleteById(normalized.id)
                continue
            }
            localByRef[stableRef] = normalized
            localBySig[txContentSignature(normalized)] = normalized
        }

        // Merge remote transactions into local Room DB (never overwrite newer/different entries)
        var importedCount = 0
        for (rTx in remoteTxs) {
            val rRef = rTx.referenceId.trim().takeIf { it.isNotBlank() }
                ?: "drv_${rTx.dateMillis}_${(rTx.amount * 100.0).roundToLong()}_${rTx.category.hashCode()}"
            if (rRef in mergedDeletedRefs) continue

            val existingByRef = localByRef[rRef]
            val existingBySig = localBySig[txContentSignature(rTx)]

            if (existingByRef == null && existingBySig == null) {
                val toInsert = rTx.copy(id = 0L, referenceId = rRef)
                val newId = localDb.transactionDao().upsert(toInsert)
                val saved = toInsert.copy(id = newId)
                localByRef[rRef] = saved
                localBySig[txContentSignature(saved)] = saved
                importedCount++
            }
        }

        val finalLocalExpenses = localDb.transactionDao().getAllOnce()
            .filter { it.type != "TRANSFER" }
            .sortedByDescending { it.dateMillis }

        val combinedMembers = (localFamilyMembers + remoteMembers)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("All", ignoreCase = true) }
            .distinct()

        val resultMeta = if (uploadMergedBackToDrive) {
            val payloadRoot = JSONObject().apply {
                put("schemaVersion", 2)
                put("updatedAtMillis", System.currentTimeMillis())
                put("updatedByDevice", "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60))
                put("updatedByMember", deviceMemberLabel.ifBlank { "Self" })
                put("familyMembers", JSONArray().apply { combinedMembers.forEach { put(it) } })
                put("deletedRefIds", JSONArray().apply {
                    mergedDeletedRefs.toList().takeLast(500).forEach { put(it) }
                })
                put("transactions", JSONArray().apply {
                    finalLocalExpenses.forEach { tx ->
                        val ref = ensureStableRefId(tx)
                        put(JSONObject().apply {
                            put("referenceId", ref)
                            put("type", tx.type)
                            put("amount", tx.amount)
                            put("category", tx.category)
                            put("merchantOrNote", tx.merchantOrNote)
                            put("dateMillis", tx.dateMillis)
                            put("accountId", tx.accountId)
                            put("profileTag", tx.profileTag)
                            put("familyMember", tx.familyMember)
                            put("tripName", tx.tripName)
                            put("tags", tx.tags)
                            put("reimbursementStatus", tx.reimbursementStatus)
                        })
                    }
                })
            }
            val bytes = payloadRoot.toString().toByteArray(Charsets.UTF_8)
            uploadFileBytes(
                accessToken = accessToken,
                folderId = folderId,
                fileName = EXPENSES_FILE_NAME,
                mimeType = "application/json",
                contentBytes = bytes,
                existingFileId = existingMeta?.fileId
            )
        } else {
            existingMeta ?: DriveFileMetadata(
                fileId = "",
                fileName = EXPENSES_FILE_NAME,
                modifiedTimeMillis = 0L,
                sizeBytes = 0L
            )
        }

        val discovered = remoteMembers.filter { rm ->
            localFamilyMembers.none { it.equals(rm, ignoreCase = true) }
        }

        ExpensesDriveSyncResult(
            fileMetadata = resultMeta,
            importedFromDriveCount = importedCount,
            totalSyncedCount = finalLocalExpenses.size,
            discoveredMembers = discovered
        )
    }

    // =========================================================================
    // ACCOUNT #2: WEALTH, SALARY & POLICIES GOOGLE DRIVE BACKUP & RESTORE
    // =========================================================================

    private fun wealthDriveAutoKey(accountEmail: String): String {
        val norm = accountEmail.trim().lowercase(Locale.US)
        return "WM_GDRIVE_VAULT_V1:$norm"
    }

    suspend fun backupWealthToDrive(
        context: Context,
        accessToken: String,
        accountEmail: String,
        localDb: AppDatabase
    ): WealthDriveBackupResult = withContext(Dispatchers.IO) {
        val (folderId, existingMeta) = findBackupFile(accessToken, WEALTH_FILE_NAME)
        val compact = VaultCryptoManager.createCompactCloudBackupBase64(
            context = context,
            db = localDb,
            password = wealthDriveAutoKey(accountEmail)
        )
        val envelope = JSONObject().apply {
            put("format", "wealthmanager_gdrive_v1")
            put("updatedAtMillis", System.currentTimeMillis())
            put("accountEmail", accountEmail.trim().lowercase(Locale.US))
            put("recordCount", compact.recordCount)
            put("deviceLabel", "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60))
            put("payload", compact.encryptedBase64)
        }
        val bytes = envelope.toString().toByteArray(Charsets.UTF_8)
        val uploadedMeta = uploadFileBytes(
            accessToken = accessToken,
            folderId = folderId,
            fileName = WEALTH_FILE_NAME,
            mimeType = "application/octet-stream",
            contentBytes = bytes,
            existingFileId = existingMeta?.fileId
        )
        WealthDriveBackupResult(
            fileMetadata = uploadedMeta,
            recordCount = compact.recordCount
        )
    }

    suspend fun restoreWealthFromDrive(
        context: Context,
        accessToken: String,
        accountEmail: String,
        localDb: AppDatabase
    ): WealthDriveRestoreResult = withContext(Dispatchers.IO) {
        val (_, existingMeta) = findBackupFile(accessToken, WEALTH_FILE_NAME)
        if (existingMeta == null) {
            throw IllegalStateException("No Wealth, Salary & Policies backup found in Google Drive ($DRIVE_FOLDER_NAME/$WEALTH_FILE_NAME) for $accountEmail.")
        }
        val bytes = downloadFileBytes(accessToken, existingMeta.fileId)
        val rawStr = String(bytes, Charsets.UTF_8)
        val envelope = JSONObject(rawStr)
        val payloadB64 = envelope.optString("payload", "")
        require(payloadB64.isNotBlank()) { "Google Drive backup file is empty or corrupted." }

        val primaryKey = wealthDriveAutoKey(accountEmail)
        val restored = runCatching {
            VaultCryptoManager.restoreFromCompactCloudBackupBase64(
                context = context,
                db = localDb,
                encryptedBase64 = payloadB64,
                password = primaryKey
            )
        }.recoverCatching { primaryErr ->
            // Fallback to legacy saved Keystore backup password if restoring an older encrypted vault
            val legacyPwd = FreeCloudSyncManager.readAutoBackupPasswordSecurely(context).orEmpty()
            if (legacyPwd.length >= 4) {
                VaultCryptoManager.restoreFromCompactCloudBackupBase64(
                    context = context,
                    db = localDb,
                    encryptedBase64 = payloadB64,
                    password = legacyPwd
                )
            } else {
                throw primaryErr
            }
        }.getOrThrow()

        WealthDriveRestoreResult(
            fileMetadata = existingMeta,
            restoredRecordCount = restored
        )
    }
}

private suspend fun <T> Task<T>.awaitGmsTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { e ->
        if (cont.isActive) cont.resumeWithException(e)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}

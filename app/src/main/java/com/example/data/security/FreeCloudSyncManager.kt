package com.example.data.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 100% Free Encrypted Cloud-File Sync & Auto-Backup Manager (Zero-server alternative to Firestore).
 *
 * Uses Android's Storage Access Framework (SAF) with persistable URI permissions so users can link
 * a single AES-256-GCM encrypted `.dhanvault` file stored inside their free Google Drive, OneDrive,
 * Dropbox, or Syncthing folder—or share it phone-to-phone via Quick Share / Nearby Share.
 *
 * The optional auto-backup/auto-sync passphrase is wrapped at rest using hardware-backed AndroidKeyStore.
 */
object FreeCloudSyncManager {

    private const val KEYSTORE_ALIAS = "DhanVault_AutoBackupKey_v1"
    private const val PREF_NAME = "dhanvault_keystore_wrap"
    private const val KEY_WRAPPED_PWD = "wrapped_auto_pwd"

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun storeAutoBackupPasswordSecurely(context: Context, password: String): Boolean {
        if (password.length < 4) return false
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            val packed = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(enc, Base64.NO_WRAP)}"
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_WRAPPED_PWD, packed)
                .apply()
            true
        }.getOrDefault(false)
    }

    fun readAutoBackupPasswordSecurely(context: Context): String? {
        return runCatching {
            val packed = context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_WRAPPED_PWD, null) ?: return null
            val parts = packed.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val enc = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(enc), Charsets.UTF_8)
        }.getOrNull()
    }

    fun clearAutoBackupPassword(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_WRAPPED_PWD)
            .apply()
    }

    fun hasStoredAutoBackupPassword(context: Context): Boolean {
        return !context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WRAPPED_PWD, null)
            .isNullOrBlank()
    }

    fun takePersistableAccess(context: Context, uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    suspend fun pushEncryptedSync(
        context: Context,
        db: AppDatabase,
        uriString: String,
        password: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            VaultCryptoManager.exportEncryptedToUri(context, db, uri, password)
        }
    }

    suspend fun pullEncryptedSync(
        context: Context,
        db: AppDatabase,
        uriString: String,
        password: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            VaultCryptoManager.restoreFromUri(context, db, uri, password)
        }
    }

    suspend fun buildShareSyncIntent(
        context: Context,
        db: AppDatabase,
        password: String
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "sync_share").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val outFile = File(dir, "WealthManager_Sync_$stamp.wealthmanager")
            val encrypted = VaultCryptoManager.createEncryptedPayload(context, db, password)
            outFile.writeBytes(encrypted)

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "Wealth Manager Encrypted Sync Vault")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}

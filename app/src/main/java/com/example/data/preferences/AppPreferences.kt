package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dhanvault_prefs")

enum class ThemeMode { LIGHT, DARK, AMOLED }

enum class AppFontOption(val displayName: String) {
    INTER("Inter"),
    PLUS_JAKARTA("Plus Jakarta"),
    DM_SANS("DM Sans"),
    ROBOTO("Roboto"),
    OPEN_SANS("Open Sans"),
    LATO("Lato")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val fontOption: AppFontOption = AppFontOption.INTER,
    val accentColorArgb: Int = 0xFF0F9D76.toInt(), // Emerald Jade
    val isPrivacyMasked: Boolean = false,
    val activeProfile: String = "All", // All, Personal, Family, Official
    val activeFamilyMember: String = "All", // All, Self, Spouse, Parents, Children
    val isFiscalYearAprMar: Boolean = true,
    val enableAutoSuggestions: Boolean = true,
    val enableLiveApiSync: Boolean = true,
    val enableHomeTab: Boolean = true,
    val enableWealthTab: Boolean = true,
    val enableSalaryModule: Boolean = true,
    val enableToolsTab: Boolean = true,
    val enableInsuranceVault: Boolean = true,
    val enableCalculators: Boolean = true,
    val enableQuickTools: Boolean = true,
    val suggestionClearedAtMillis: Long = 0L,
    val isAppLockEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = true,
    val isBiometricGateEnabled: Boolean = true,
    val biometricForSensitiveActions: Boolean = false,
    val quickExpenseBypassEnabled: Boolean = true,
    val allowMemberSwitchInQuickExpenses: Boolean = true,
    val customFamilyMembersCsv: String = "Self|Husband|Wife|Father|Mother",
    val offlineRemindersEnabled: Boolean = false,
    val autoBackupIntervalDays: Int = 0, // 0=Off, 1=Daily, 7=Weekly
    val linkedSyncUri: String = "",
    val linkedSyncLabel: String = "",
    val lastCloudSyncMillis: Long = 0L,
    val autoLockTimeoutSeconds: Int = 0,
    val pinHash: String = "",
    val decoyPinHash: String = "",
    val pinLength: Int = 0,
    val decoyPinLength: Int = 0,
    val lastBackupMillis: Long = 0L,
    val lastBackupSizeBytes: Long = 0L,
    val lastBackupLocation: String = "",
    // User-saved Gold & Silver Bullion rates (0.0 until user enters rates)
    val bullionCity: String = "Delhi",
    val gold24kPer10g: Double = 0.0,
    val gold22kPer10g: Double = 0.0,
    val silverPerKg: Double = 0.0,
    val bullionUpdatedMillis: Long = 0L,
    val currencyCode: String = "INR",
    val customCategoriesCsv: String = "",
    // Last visited screen & sub-tab memory (restored instantly on app reopen)
    val lastMainTab: String = "LEDGER",
    val lastWealthSection: String = "BANKS",
    val lastExpensesTab: String = "DAILY",
    val lastSalarySubTab: String = "SALARY",
    val lastVaultTab: String = "INSURANCE",
    val lastSettingsTab: Int = 0,
    // Saved AES-256 password, Gmail separation, Auto-Fetch, Data Management & Family Reset Guard
    val rememberBackupPassword: Boolean = true,
    val carryForwardBalanceEnabled: Boolean = true,
    val useFiscalYearByDefault: Boolean = true,
    val autoFetchCloudBackup: Boolean = true,
    val autoFetchExpensesSync: Boolean = true,
    val isFamilyMemberRestrictedMode: Boolean = false,
    val deviceExpenseMemberLabel: String = "Self",
    val familyExpenseEmail: String = "",
    val wealthOwnerEmail: String = "",
    val lastCloudBackupMillis: Long = 0L,
    val lastCloudBackupSizeBytes: Long = 0L,
    val lastCloudBackupEmail: String = ""
) {
    val hasVaultPin: Boolean
        get() = isAppLockEnabled && pinHash.isNotBlank()

    val isDashboardAuthRequired: Boolean
        get() = isBiometricGateEnabled || hasVaultPin
}

class AppPreferencesRepository(private val context: Context) {
    private val syncPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("dhanvault_prefs_sync", Context.MODE_PRIVATE)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_OPTION = stringPreferencesKey("font_option")
        val ACCENT_COLOR = intPreferencesKey("accent_color")
        val PRIVACY_MASKED = booleanPreferencesKey("privacy_masked")
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile")
        val ACTIVE_FAMILY = stringPreferencesKey("active_family")
        val FISCAL_YEAR = booleanPreferencesKey("fiscal_year_apr_mar")
        val ENABLE_AUTO_SUGGESTIONS = booleanPreferencesKey("enable_auto_suggestions")
        val ENABLE_LIVE_API = booleanPreferencesKey("enable_live_api")
        val ENABLE_HOME_TAB = booleanPreferencesKey("enable_home_tab")
        val ENABLE_WEALTH_TAB = booleanPreferencesKey("enable_wealth_tab")
        val ENABLE_SALARY = booleanPreferencesKey("enable_salary")
        val ENABLE_TOOLS_TAB = booleanPreferencesKey("enable_tools_tab")
        val ENABLE_INSURANCE = booleanPreferencesKey("enable_insurance")
        val ENABLE_CALCULATORS = booleanPreferencesKey("enable_calculators")
        val ENABLE_QUICK_TOOLS = booleanPreferencesKey("enable_quick_tools")
        val SUGGESTION_CLEARED_AT = longPreferencesKey("suggestion_cleared_at")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val BIOMETRIC_GATE_ENABLED = booleanPreferencesKey("biometric_gate_enabled")
        val BIOMETRIC_SENSITIVE_ACTIONS = booleanPreferencesKey("biometric_sensitive_actions")
        val QUICK_EXPENSE_BYPASS = booleanPreferencesKey("quick_expense_bypass")
        val QUICK_EXPENSE_MEMBER_SWITCH = booleanPreferencesKey("quick_expense_member_switch")
        val CUSTOM_FAMILY_MEMBERS_CSV = stringPreferencesKey("custom_family_members_csv")
        val OFFLINE_REMINDERS_ENABLED = booleanPreferencesKey("offline_reminders_enabled")
        val AUTO_BACKUP_INTERVAL_DAYS = intPreferencesKey("auto_backup_interval_days")
        val LINKED_SYNC_URI = stringPreferencesKey("linked_sync_uri")
        val LINKED_SYNC_LABEL = stringPreferencesKey("linked_sync_label")
        val LAST_CLOUD_SYNC_MILLIS = longPreferencesKey("last_cloud_sync_millis")
        val AUTO_LOCK_TIMEOUT_SEC = intPreferencesKey("auto_lock_timeout_sec")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val DECOY_PIN_HASH = stringPreferencesKey("decoy_pin_hash")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val DECOY_PIN_LENGTH = intPreferencesKey("decoy_pin_length")
        val LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val LAST_BACKUP_SIZE = longPreferencesKey("last_backup_size")
        val LAST_BACKUP_LOCATION = stringPreferencesKey("last_backup_location")
        val BULLION_CITY = stringPreferencesKey("bullion_city")
        val GOLD_24K_10G = doublePreferencesKey("gold_24k_10g")
        val GOLD_22K_10G = doublePreferencesKey("gold_22k_10g")
        val SILVER_1KG = doublePreferencesKey("silver_1kg")
        val BULLION_UPDATED_MILLIS = longPreferencesKey("bullion_updated_millis")
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val CUSTOM_CATEGORIES_CSV = stringPreferencesKey("custom_categories_csv")
        val LAST_MAIN_TAB = stringPreferencesKey("last_main_tab")
        val LAST_WEALTH_SECTION = stringPreferencesKey("last_wealth_section")
        val LAST_EXPENSES_TAB = stringPreferencesKey("last_expenses_tab")
        val LAST_SALARY_SUB_TAB = stringPreferencesKey("last_salary_sub_tab")
        val LAST_VAULT_TAB = stringPreferencesKey("last_vault_tab")
        val LAST_SETTINGS_TAB = intPreferencesKey("last_settings_tab")
        val REMEMBER_BACKUP_PASSWORD = booleanPreferencesKey("remember_backup_password")
        val CARRY_FORWARD_BALANCE = booleanPreferencesKey("carry_forward_balance")
        val USE_FISCAL_YEAR_DEFAULT = booleanPreferencesKey("use_fiscal_year_default")
        val AUTO_FETCH_CLOUD_BACKUP = booleanPreferencesKey("auto_fetch_cloud_backup")
        val AUTO_FETCH_EXPENSES_SYNC = booleanPreferencesKey("auto_fetch_expenses_sync")
        val FAMILY_MEMBER_RESTRICTED = booleanPreferencesKey("family_member_restricted")
        val DEVICE_EXPENSE_MEMBER_LABEL = stringPreferencesKey("device_expense_member_label")
        val FAMILY_EXPENSE_EMAIL = stringPreferencesKey("family_expense_email")
        val WEALTH_OWNER_EMAIL = stringPreferencesKey("wealth_owner_email")
        val LAST_CLOUD_BACKUP_MILLIS = longPreferencesKey("last_cloud_backup_millis")
        val LAST_CLOUD_BACKUP_SIZE = longPreferencesKey("last_cloud_backup_size")
        val LAST_CLOUD_BACKUP_EMAIL = stringPreferencesKey("last_cloud_backup_email")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { p ->
        val resolved = UserPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(p[Keys.THEME_MODE] ?: syncPrefs.getString("theme_mode", "DARK") ?: "DARK")
            }.getOrDefault(ThemeMode.DARK),
            fontOption = runCatching {
                AppFontOption.valueOf(p[Keys.FONT_OPTION] ?: syncPrefs.getString("font_option", "INTER") ?: "INTER")
            }.getOrDefault(AppFontOption.INTER),
            accentColorArgb = p[Keys.ACCENT_COLOR] ?: syncPrefs.getInt("accent_color", 0xFF0F9D76.toInt()),
            isPrivacyMasked = p[Keys.PRIVACY_MASKED] ?: syncPrefs.getBoolean("privacy_masked", false),
            activeProfile = p[Keys.ACTIVE_PROFILE] ?: syncPrefs.getString("active_profile", "All") ?: "All",
            activeFamilyMember = p[Keys.ACTIVE_FAMILY] ?: syncPrefs.getString("active_family", "All") ?: "All",
            isFiscalYearAprMar = p[Keys.FISCAL_YEAR] ?: syncPrefs.getBoolean("fiscal_year_apr_mar", true),
            enableAutoSuggestions = p[Keys.ENABLE_AUTO_SUGGESTIONS] ?: syncPrefs.getBoolean("enable_auto_suggestions", true),
            enableLiveApiSync = p[Keys.ENABLE_LIVE_API] ?: syncPrefs.getBoolean("enable_live_api", true),
            enableHomeTab = p[Keys.ENABLE_HOME_TAB] ?: syncPrefs.getBoolean("enable_home_tab", true),
            enableWealthTab = p[Keys.ENABLE_WEALTH_TAB] ?: syncPrefs.getBoolean("enable_wealth_tab", true),
            enableSalaryModule = p[Keys.ENABLE_SALARY] ?: syncPrefs.getBoolean("enable_salary", true),
            enableToolsTab = p[Keys.ENABLE_TOOLS_TAB] ?: syncPrefs.getBoolean("enable_tools_tab", true),
            enableInsuranceVault = p[Keys.ENABLE_INSURANCE] ?: syncPrefs.getBoolean("enable_insurance", true),
            enableCalculators = p[Keys.ENABLE_CALCULATORS] ?: syncPrefs.getBoolean("enable_calculators", true),
            enableQuickTools = p[Keys.ENABLE_QUICK_TOOLS] ?: syncPrefs.getBoolean("enable_quick_tools", true),
            suggestionClearedAtMillis = p[Keys.SUGGESTION_CLEARED_AT] ?: syncPrefs.getLong("suggestion_cleared_at", 0L),
            isAppLockEnabled = p[Keys.APP_LOCK_ENABLED] ?: syncPrefs.getBoolean("app_lock_enabled", false),
            isBiometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: syncPrefs.getBoolean("biometric_enabled", true),
            isBiometricGateEnabled = p[Keys.BIOMETRIC_GATE_ENABLED] ?: syncPrefs.getBoolean("biometric_gate_enabled", true),
            biometricForSensitiveActions = p[Keys.BIOMETRIC_SENSITIVE_ACTIONS] ?: syncPrefs.getBoolean("biometric_sensitive_actions", false),
            quickExpenseBypassEnabled = p[Keys.QUICK_EXPENSE_BYPASS] ?: syncPrefs.getBoolean("quick_expense_bypass", true),
            allowMemberSwitchInQuickExpenses = p[Keys.QUICK_EXPENSE_MEMBER_SWITCH] ?: syncPrefs.getBoolean("quick_expense_member_switch", true),
            customFamilyMembersCsv = p[Keys.CUSTOM_FAMILY_MEMBERS_CSV] ?: syncPrefs.getString("custom_family_members_csv", "Self|Husband|Wife|Father|Mother") ?: "Self|Husband|Wife|Father|Mother",
            offlineRemindersEnabled = p[Keys.OFFLINE_REMINDERS_ENABLED] ?: syncPrefs.getBoolean("offline_reminders_enabled", false),
            autoBackupIntervalDays = p[Keys.AUTO_BACKUP_INTERVAL_DAYS] ?: syncPrefs.getInt("auto_backup_interval_days", 0),
            linkedSyncUri = p[Keys.LINKED_SYNC_URI] ?: syncPrefs.getString("linked_sync_uri", "") ?: "",
            linkedSyncLabel = p[Keys.LINKED_SYNC_LABEL] ?: syncPrefs.getString("linked_sync_label", "") ?: "",
            lastCloudSyncMillis = p[Keys.LAST_CLOUD_SYNC_MILLIS] ?: syncPrefs.getLong("last_cloud_sync_millis", 0L),
            autoLockTimeoutSeconds = p[Keys.AUTO_LOCK_TIMEOUT_SEC] ?: syncPrefs.getInt("auto_lock_timeout_sec", 0),
            pinHash = p[Keys.PIN_HASH] ?: syncPrefs.getString("pin_hash", "") ?: "",
            decoyPinHash = p[Keys.DECOY_PIN_HASH] ?: syncPrefs.getString("decoy_pin_hash", "") ?: "",
            pinLength = p[Keys.PIN_LENGTH] ?: syncPrefs.getInt("pin_length", 0),
            decoyPinLength = p[Keys.DECOY_PIN_LENGTH] ?: syncPrefs.getInt("decoy_pin_length", 0),
            lastBackupMillis = p[Keys.LAST_BACKUP_MILLIS] ?: syncPrefs.getLong("last_backup_millis", 0L),
            lastBackupSizeBytes = p[Keys.LAST_BACKUP_SIZE] ?: syncPrefs.getLong("last_backup_size", 0L),
            lastBackupLocation = p[Keys.LAST_BACKUP_LOCATION] ?: syncPrefs.getString("last_backup_location", "") ?: "",
            bullionCity = p[Keys.BULLION_CITY] ?: syncPrefs.getString("bullion_city", "Delhi") ?: "Delhi",
            gold24kPer10g = p[Keys.GOLD_24K_10G] ?: Double.fromBits(syncPrefs.getLong("gold_24k_10g_bits", 0.0.toRawBits())),
            gold22kPer10g = p[Keys.GOLD_22K_10G] ?: Double.fromBits(syncPrefs.getLong("gold_22k_10g_bits", 0.0.toRawBits())),
            silverPerKg = p[Keys.SILVER_1KG] ?: Double.fromBits(syncPrefs.getLong("silver_1kg_bits", 0.0.toRawBits())),
            bullionUpdatedMillis = p[Keys.BULLION_UPDATED_MILLIS] ?: syncPrefs.getLong("bullion_updated_millis", 0L),
            currencyCode = p[Keys.CURRENCY_CODE] ?: syncPrefs.getString("currency_code", "INR") ?: "INR",
            customCategoriesCsv = p[Keys.CUSTOM_CATEGORIES_CSV] ?: syncPrefs.getString("custom_categories_csv", "") ?: "",
            lastMainTab = p[Keys.LAST_MAIN_TAB] ?: syncPrefs.getString("last_main_tab", "LEDGER") ?: "LEDGER",
            lastWealthSection = p[Keys.LAST_WEALTH_SECTION] ?: syncPrefs.getString("last_wealth_section", "BANKS") ?: "BANKS",
            lastExpensesTab = p[Keys.LAST_EXPENSES_TAB] ?: syncPrefs.getString("last_expenses_tab", "DAILY") ?: "DAILY",
            lastSalarySubTab = p[Keys.LAST_SALARY_SUB_TAB] ?: syncPrefs.getString("last_salary_sub_tab", "SALARY") ?: "SALARY",
            lastVaultTab = p[Keys.LAST_VAULT_TAB] ?: syncPrefs.getString("last_vault_tab", "INSURANCE") ?: "INSURANCE",
            lastSettingsTab = p[Keys.LAST_SETTINGS_TAB] ?: syncPrefs.getInt("last_settings_tab", 0),
            rememberBackupPassword = p[Keys.REMEMBER_BACKUP_PASSWORD] ?: syncPrefs.getBoolean("remember_backup_password", true),
            carryForwardBalanceEnabled = p[Keys.CARRY_FORWARD_BALANCE] ?: syncPrefs.getBoolean("carry_forward_balance", true),
            useFiscalYearByDefault = p[Keys.USE_FISCAL_YEAR_DEFAULT] ?: syncPrefs.getBoolean("use_fiscal_year_default", true),
            autoFetchCloudBackup = p[Keys.AUTO_FETCH_CLOUD_BACKUP] ?: syncPrefs.getBoolean("auto_fetch_cloud_backup", true),
            autoFetchExpensesSync = p[Keys.AUTO_FETCH_EXPENSES_SYNC] ?: syncPrefs.getBoolean("auto_fetch_expenses_sync", true),
            isFamilyMemberRestrictedMode = p[Keys.FAMILY_MEMBER_RESTRICTED] ?: syncPrefs.getBoolean("family_member_restricted", false),
            deviceExpenseMemberLabel = p[Keys.DEVICE_EXPENSE_MEMBER_LABEL] ?: syncPrefs.getString("device_expense_member_label", "Self") ?: "Self",
            familyExpenseEmail = p[Keys.FAMILY_EXPENSE_EMAIL] ?: syncPrefs.getString("family_expense_email", "") ?: "",
            wealthOwnerEmail = p[Keys.WEALTH_OWNER_EMAIL] ?: syncPrefs.getString("wealth_owner_email", "") ?: "",
            lastCloudBackupMillis = p[Keys.LAST_CLOUD_BACKUP_MILLIS] ?: syncPrefs.getLong("last_cloud_backup_millis", 0L),
            lastCloudBackupSizeBytes = p[Keys.LAST_CLOUD_BACKUP_SIZE] ?: syncPrefs.getLong("last_cloud_backup_size", 0L),
            lastCloudBackupEmail = p[Keys.LAST_CLOUD_BACKUP_EMAIL] ?: syncPrefs.getString("last_cloud_backup_email", "") ?: ""
        )
        writeSnapshotToSyncPrefs(resolved)
        resolved
    }

    /**
     * Reads the exact last saved settings synchronously for the very first Compose frame,
     * preventing any theme, font, accent, or currency flash/reset when reopening the app.
     */
    fun readSnapshotSync(): UserPreferences {
        if (syncPrefs.getBoolean("has_snapshot", false)) {
            return UserPreferences(
                themeMode = runCatching { ThemeMode.valueOf(syncPrefs.getString("theme_mode", "DARK") ?: "DARK") }.getOrDefault(ThemeMode.DARK),
                fontOption = runCatching { AppFontOption.valueOf(syncPrefs.getString("font_option", "INTER") ?: "INTER") }.getOrDefault(AppFontOption.INTER),
                accentColorArgb = syncPrefs.getInt("accent_color", 0xFF0F9D76.toInt()),
                isPrivacyMasked = syncPrefs.getBoolean("privacy_masked", false),
                activeProfile = syncPrefs.getString("active_profile", "All") ?: "All",
                activeFamilyMember = syncPrefs.getString("active_family", "All") ?: "All",
                isFiscalYearAprMar = syncPrefs.getBoolean("fiscal_year_apr_mar", true),
                enableAutoSuggestions = syncPrefs.getBoolean("enable_auto_suggestions", true),
                enableLiveApiSync = syncPrefs.getBoolean("enable_live_api", true),
                enableHomeTab = syncPrefs.getBoolean("enable_home_tab", true),
                enableWealthTab = syncPrefs.getBoolean("enable_wealth_tab", true),
                enableSalaryModule = syncPrefs.getBoolean("enable_salary", true),
                enableToolsTab = syncPrefs.getBoolean("enable_tools_tab", true),
                enableInsuranceVault = syncPrefs.getBoolean("enable_insurance", true),
                enableCalculators = syncPrefs.getBoolean("enable_calculators", true),
                enableQuickTools = syncPrefs.getBoolean("enable_quick_tools", true),
                suggestionClearedAtMillis = syncPrefs.getLong("suggestion_cleared_at", 0L),
                isAppLockEnabled = syncPrefs.getBoolean("app_lock_enabled", false),
                isBiometricEnabled = syncPrefs.getBoolean("biometric_enabled", true),
                isBiometricGateEnabled = syncPrefs.getBoolean("biometric_gate_enabled", true),
                biometricForSensitiveActions = syncPrefs.getBoolean("biometric_sensitive_actions", false),
                quickExpenseBypassEnabled = syncPrefs.getBoolean("quick_expense_bypass", true),
                allowMemberSwitchInQuickExpenses = syncPrefs.getBoolean("quick_expense_member_switch", true),
                customFamilyMembersCsv = syncPrefs.getString("custom_family_members_csv", "Self|Husband|Wife|Father|Mother") ?: "Self|Husband|Wife|Father|Mother",
                offlineRemindersEnabled = syncPrefs.getBoolean("offline_reminders_enabled", false),
                autoBackupIntervalDays = syncPrefs.getInt("auto_backup_interval_days", 0),
                linkedSyncUri = syncPrefs.getString("linked_sync_uri", "") ?: "",
                linkedSyncLabel = syncPrefs.getString("linked_sync_label", "") ?: "",
                lastCloudSyncMillis = syncPrefs.getLong("last_cloud_sync_millis", 0L),
                autoLockTimeoutSeconds = syncPrefs.getInt("auto_lock_timeout_sec", 0),
                pinHash = syncPrefs.getString("pin_hash", "") ?: "",
                decoyPinHash = syncPrefs.getString("decoy_pin_hash", "") ?: "",
                pinLength = syncPrefs.getInt("pin_length", 0),
                decoyPinLength = syncPrefs.getInt("decoy_pin_length", 0),
                lastBackupMillis = syncPrefs.getLong("last_backup_millis", 0L),
                lastBackupSizeBytes = syncPrefs.getLong("last_backup_size", 0L),
                lastBackupLocation = syncPrefs.getString("last_backup_location", "") ?: "",
                bullionCity = syncPrefs.getString("bullion_city", "Delhi") ?: "Delhi",
                gold24kPer10g = Double.fromBits(syncPrefs.getLong("gold_24k_10g_bits", 0.0.toRawBits())),
                gold22kPer10g = Double.fromBits(syncPrefs.getLong("gold_22k_10g_bits", 0.0.toRawBits())),
                silverPerKg = Double.fromBits(syncPrefs.getLong("silver_1kg_bits", 0.0.toRawBits())),
                bullionUpdatedMillis = syncPrefs.getLong("bullion_updated_millis", 0L),
                currencyCode = syncPrefs.getString("currency_code", "INR") ?: "INR",
                customCategoriesCsv = syncPrefs.getString("custom_categories_csv", "") ?: "",
                lastMainTab = syncPrefs.getString("last_main_tab", "LEDGER") ?: "LEDGER",
                lastWealthSection = syncPrefs.getString("last_wealth_section", "BANKS") ?: "BANKS",
                lastExpensesTab = syncPrefs.getString("last_expenses_tab", "DAILY") ?: "DAILY",
                lastSalarySubTab = syncPrefs.getString("last_salary_sub_tab", "SALARY") ?: "SALARY",
                lastVaultTab = syncPrefs.getString("last_vault_tab", "INSURANCE") ?: "INSURANCE",
                lastSettingsTab = syncPrefs.getInt("last_settings_tab", 0),
                rememberBackupPassword = syncPrefs.getBoolean("remember_backup_password", true),
                carryForwardBalanceEnabled = syncPrefs.getBoolean("carry_forward_balance", true),
                useFiscalYearByDefault = syncPrefs.getBoolean("use_fiscal_year_default", true),
                autoFetchCloudBackup = syncPrefs.getBoolean("auto_fetch_cloud_backup", true),
                autoFetchExpensesSync = syncPrefs.getBoolean("auto_fetch_expenses_sync", true),
                isFamilyMemberRestrictedMode = syncPrefs.getBoolean("family_member_restricted", false),
                deviceExpenseMemberLabel = syncPrefs.getString("device_expense_member_label", "Self") ?: "Self",
                familyExpenseEmail = syncPrefs.getString("family_expense_email", "") ?: "",
                wealthOwnerEmail = syncPrefs.getString("wealth_owner_email", "") ?: "",
                lastCloudBackupMillis = syncPrefs.getLong("last_cloud_backup_millis", 0L),
                lastCloudBackupSizeBytes = syncPrefs.getLong("last_cloud_backup_size", 0L),
                lastCloudBackupEmail = syncPrefs.getString("last_cloud_backup_email", "") ?: ""
            )
        }
        return runCatching {
            runBlocking(Dispatchers.IO) { preferencesFlow.first() }
        }.getOrDefault(UserPreferences())
    }

    private fun writeSnapshotToSyncPrefs(u: UserPreferences) {
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putString("theme_mode", u.themeMode.name)
            .putString("font_option", u.fontOption.name)
            .putInt("accent_color", u.accentColorArgb)
            .putBoolean("privacy_masked", u.isPrivacyMasked)
            .putString("active_profile", u.activeProfile)
            .putString("active_family", u.activeFamilyMember)
            .putBoolean("fiscal_year_apr_mar", u.isFiscalYearAprMar)
            .putBoolean("enable_auto_suggestions", u.enableAutoSuggestions)
            .putBoolean("enable_live_api", u.enableLiveApiSync)
            .putBoolean("enable_home_tab", u.enableHomeTab)
            .putBoolean("enable_wealth_tab", u.enableWealthTab)
            .putBoolean("enable_salary", u.enableSalaryModule)
            .putBoolean("enable_tools_tab", u.enableToolsTab)
            .putBoolean("enable_insurance", u.enableInsuranceVault)
            .putBoolean("enable_calculators", u.enableCalculators)
            .putBoolean("enable_quick_tools", u.enableQuickTools)
            .putLong("suggestion_cleared_at", u.suggestionClearedAtMillis)
            .putBoolean("app_lock_enabled", u.isAppLockEnabled)
            .putBoolean("biometric_enabled", u.isBiometricEnabled)
            .putBoolean("biometric_gate_enabled", u.isBiometricGateEnabled)
            .putBoolean("biometric_sensitive_actions", u.biometricForSensitiveActions)
            .putBoolean("quick_expense_bypass", u.quickExpenseBypassEnabled)
            .putBoolean("quick_expense_member_switch", u.allowMemberSwitchInQuickExpenses)
            .putString("custom_family_members_csv", u.customFamilyMembersCsv)
            .putBoolean("offline_reminders_enabled", u.offlineRemindersEnabled)
            .putInt("auto_backup_interval_days", u.autoBackupIntervalDays)
            .putString("linked_sync_uri", u.linkedSyncUri)
            .putString("linked_sync_label", u.linkedSyncLabel)
            .putLong("last_cloud_sync_millis", u.lastCloudSyncMillis)
            .putInt("auto_lock_timeout_sec", u.autoLockTimeoutSeconds)
            .putString("pin_hash", u.pinHash)
            .putString("decoy_pin_hash", u.decoyPinHash)
            .putInt("pin_length", u.pinLength)
            .putInt("decoy_pin_length", u.decoyPinLength)
            .putLong("last_backup_millis", u.lastBackupMillis)
            .putLong("last_backup_size", u.lastBackupSizeBytes)
            .putString("last_backup_location", u.lastBackupLocation)
            .putString("bullion_city", u.bullionCity)
            .putLong("gold_24k_10g_bits", u.gold24kPer10g.toRawBits())
            .putLong("gold_22k_10g_bits", u.gold22kPer10g.toRawBits())
            .putLong("silver_1kg_bits", u.silverPerKg.toRawBits())
            .putLong("bullion_updated_millis", u.bullionUpdatedMillis)
            .putString("currency_code", u.currencyCode)
            .putString("custom_categories_csv", u.customCategoriesCsv)
            .putString("last_main_tab", u.lastMainTab)
            .putString("last_wealth_section", u.lastWealthSection)
            .putString("last_expenses_tab", u.lastExpensesTab)
            .putString("last_salary_sub_tab", u.lastSalarySubTab)
            .putString("last_vault_tab", u.lastVaultTab)
            .putInt("last_settings_tab", u.lastSettingsTab)
            .putBoolean("remember_backup_password", u.rememberBackupPassword)
            .putBoolean("carry_forward_balance", u.carryForwardBalanceEnabled)
            .putBoolean("use_fiscal_year_default", u.useFiscalYearByDefault)
            .putBoolean("auto_fetch_cloud_backup", u.autoFetchCloudBackup)
            .putBoolean("auto_fetch_expenses_sync", u.autoFetchExpensesSync)
            .putBoolean("family_member_restricted", u.isFamilyMemberRestrictedMode)
            .putString("device_expense_member_label", u.deviceExpenseMemberLabel)
            .putString("family_expense_email", u.familyExpenseEmail)
            .putString("wealth_owner_email", u.wealthOwnerEmail)
            .putLong("last_cloud_backup_millis", u.lastCloudBackupMillis)
            .putLong("last_cloud_backup_size", u.lastCloudBackupSizeBytes)
            .putString("last_cloud_backup_email", u.lastCloudBackupEmail)
            .apply()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("theme_mode", mode.name).apply()
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setFontOption(font: AppFontOption) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("font_option", font.name).apply()
        context.dataStore.edit { it[Keys.FONT_OPTION] = font.name }
    }

    suspend fun setAccentColor(argb: Int) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putInt("accent_color", argb).apply()
        context.dataStore.edit { it[Keys.ACCENT_COLOR] = argb }
    }

    suspend fun togglePrivacyMasked(masked: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("privacy_masked", masked).apply()
        context.dataStore.edit { it[Keys.PRIVACY_MASKED] = masked }
    }

    suspend fun setActiveProfile(profile: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("active_profile", profile).apply()
        context.dataStore.edit { it[Keys.ACTIVE_PROFILE] = profile }
    }

    suspend fun setActiveFamilyMember(member: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("active_family", member).apply()
        context.dataStore.edit { it[Keys.ACTIVE_FAMILY] = member }
    }

    suspend fun setFiscalYearMode(isAprMar: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("fiscal_year_apr_mar", isAprMar).apply()
        context.dataStore.edit { it[Keys.FISCAL_YEAR] = isAprMar }
    }

    suspend fun setModuleToggle(moduleKey: String, enabled: Boolean) {
        val syncKey = when (moduleKey) {
            "auto_suggestions" -> "enable_auto_suggestions"
            "live_api" -> "enable_live_api"
            "home_tab" -> "enable_home_tab"
            "wealth_tab" -> "enable_wealth_tab"
            "salary" -> "enable_salary"
            "tools_tab" -> "enable_tools_tab"
            "insurance" -> "enable_insurance"
            "calculators" -> "enable_calculators"
            "quick_tools" -> "enable_quick_tools"
            "quick_expense_member_switch" -> "quick_expense_member_switch"
            else -> null
        }
        if (syncKey != null) {
            syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean(syncKey, enabled).apply()
        }
        context.dataStore.edit {
            when (moduleKey) {
                "auto_suggestions" -> it[Keys.ENABLE_AUTO_SUGGESTIONS] = enabled
                "live_api" -> it[Keys.ENABLE_LIVE_API] = enabled
                "home_tab" -> it[Keys.ENABLE_HOME_TAB] = enabled
                "wealth_tab" -> it[Keys.ENABLE_WEALTH_TAB] = enabled
                "salary" -> it[Keys.ENABLE_SALARY] = enabled
                "tools_tab" -> it[Keys.ENABLE_TOOLS_TAB] = enabled
                "insurance" -> it[Keys.ENABLE_INSURANCE] = enabled
                "calculators" -> it[Keys.ENABLE_CALCULATORS] = enabled
                "quick_tools" -> it[Keys.ENABLE_QUICK_TOOLS] = enabled
                "quick_expense_member_switch" -> it[Keys.QUICK_EXPENSE_MEMBER_SWITCH] = enabled
            }
        }
    }

    suspend fun setExpensesOnlyMode(enabled: Boolean) {
        val showOthers = !enabled
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putBoolean("enable_home_tab", showOthers)
            .putBoolean("enable_wealth_tab", showOthers)
            .putBoolean("enable_salary", showOthers)
            .putBoolean("enable_tools_tab", showOthers)
            .apply()
        context.dataStore.edit {
            it[Keys.ENABLE_HOME_TAB] = showOthers
            it[Keys.ENABLE_WEALTH_TAB] = showOthers
            it[Keys.ENABLE_SALARY] = showOthers
            it[Keys.ENABLE_TOOLS_TAB] = showOthers
        }
    }

    suspend fun addCustomFamilyMember(memberName: String) {
        val cleaned = memberName.trim().replace("|", "")
        if (cleaned.isBlank() || cleaned.equals("All", ignoreCase = true)) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_FAMILY_MEMBERS_CSV] ?: "Self|Husband|Wife|Father|Mother")
                .split("|")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(cleaned)
                val joined = current.joinToString("|")
                prefs[Keys.CUSTOM_FAMILY_MEMBERS_CSV] = joined
                syncPrefs.edit().putBoolean("has_snapshot", true).putString("custom_family_members_csv", joined).apply()
            }
        }
    }

    suspend fun renameCustomFamilyMember(oldName: String, newName: String): Boolean {
        val cleanedOld = oldName.trim().replace("|", "")
        val cleanedNew = newName.trim().replace("|", "")
        if (cleanedOld.isBlank() || cleanedNew.isBlank()) return false
        if (cleanedOld.equals("Self", ignoreCase = true) || cleanedOld.equals("All", ignoreCase = true)) return false
        if (cleanedNew.equals("All", ignoreCase = true) || cleanedNew.equals("Self", ignoreCase = true)) return false

        var renamed = false
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_FAMILY_MEMBERS_CSV] ?: "Self|Husband|Wife|Father|Mother")
                .split("|")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()
            val idx = current.indexOfFirst { it.equals(cleanedOld, ignoreCase = true) }
            if (idx < 0) return@edit
            val conflictIdx = current.indexOfFirst { it.equals(cleanedNew, ignoreCase = true) }
            if (conflictIdx >= 0 && conflictIdx != idx) return@edit

            current[idx] = cleanedNew
            val joined = current.joinToString("|")
            prefs[Keys.CUSTOM_FAMILY_MEMBERS_CSV] = joined

            val editor = syncPrefs.edit()
                .putBoolean("has_snapshot", true)
                .putString("custom_family_members_csv", joined)

            val active = prefs[Keys.ACTIVE_FAMILY] ?: syncPrefs.getString("active_family", "All") ?: "All"
            if (active.equals(cleanedOld, ignoreCase = true)) {
                prefs[Keys.ACTIVE_FAMILY] = cleanedNew
                editor.putString("active_family", cleanedNew)
            }

            val deviceTag = prefs[Keys.DEVICE_EXPENSE_MEMBER_LABEL]
                ?: syncPrefs.getString("device_expense_member_label", "Self") ?: "Self"
            if (deviceTag.equals(cleanedOld, ignoreCase = true)) {
                prefs[Keys.DEVICE_EXPENSE_MEMBER_LABEL] = cleanedNew
                editor.putString("device_expense_member_label", cleanedNew)
            }

            editor.apply()
            renamed = true
        }
        return renamed
    }

    suspend fun deleteCustomFamilyMember(memberName: String): Boolean {
        val cleaned = memberName.trim().replace("|", "")
        if (cleaned.isBlank() || cleaned.equals("Self", ignoreCase = true) || cleaned.equals("All", ignoreCase = true)) {
            return false
        }
        var removed = false
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_FAMILY_MEMBERS_CSV] ?: "Self|Husband|Wife|Father|Mother")
                .split("|")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()
            val didRemove = current.removeAll { it.equals(cleaned, ignoreCase = true) }
            if (!didRemove) return@edit
            if (current.none { it.equals("Self", ignoreCase = true) }) {
                current.add(0, "Self")
            }
            val joined = current.joinToString("|")
            prefs[Keys.CUSTOM_FAMILY_MEMBERS_CSV] = joined

            val editor = syncPrefs.edit()
                .putBoolean("has_snapshot", true)
                .putString("custom_family_members_csv", joined)

            val active = prefs[Keys.ACTIVE_FAMILY] ?: syncPrefs.getString("active_family", "All") ?: "All"
            if (active.equals(cleaned, ignoreCase = true)) {
                prefs[Keys.ACTIVE_FAMILY] = "Self"
                editor.putString("active_family", "Self")
            }

            val deviceTag = prefs[Keys.DEVICE_EXPENSE_MEMBER_LABEL]
                ?: syncPrefs.getString("device_expense_member_label", "Self") ?: "Self"
            if (deviceTag.equals(cleaned, ignoreCase = true)) {
                prefs[Keys.DEVICE_EXPENSE_MEMBER_LABEL] = "Self"
                editor.putString("device_expense_member_label", "Self")
            }

            editor.apply()
            removed = true
        }
        return removed
    }

    suspend fun clearSuggestionHistory() {
        val now = System.currentTimeMillis()
        syncPrefs.edit().putBoolean("has_snapshot", true).putLong("suggestion_cleared_at", now).apply()
        context.dataStore.edit { it[Keys.SUGGESTION_CLEARED_AT] = now }
    }

    suspend fun saveAppLock(
        enabled: Boolean,
        pinHash: String,
        decoyPinHash: String,
        pinLength: Int = 0,
        decoyPinLength: Int = 0
    ) {
        val safePinLen = if (enabled) pinLength.coerceIn(0, 8) else 0
        val safeDecoyLen = if (enabled && decoyPinHash.isNotEmpty()) decoyPinLength.coerceIn(0, 8) else 0
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putBoolean("app_lock_enabled", enabled)
            .putString("pin_hash", pinHash)
            .putString("decoy_pin_hash", decoyPinHash)
            .putInt("pin_length", safePinLen)
            .putInt("decoy_pin_length", safeDecoyLen)
            .apply()
        context.dataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = enabled
            it[Keys.PIN_HASH] = pinHash
            it[Keys.DECOY_PIN_HASH] = decoyPinHash
            it[Keys.PIN_LENGTH] = safePinLen
            it[Keys.DECOY_PIN_LENGTH] = safeDecoyLen
        }
    }

    suspend fun setQuickExpenseBypassEnabled(enabled: Boolean) {
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putBoolean("quick_expense_bypass", enabled)
            .apply()
        context.dataStore.edit {
            it[Keys.QUICK_EXPENSE_BYPASS] = enabled
        }
    }

    suspend fun setBiometricForSensitiveActions(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("biometric_sensitive_actions", enabled).apply()
        context.dataStore.edit { it[Keys.BIOMETRIC_SENSITIVE_ACTIONS] = enabled }
    }

    suspend fun setOfflineRemindersEnabled(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("offline_reminders_enabled", enabled).apply()
        context.dataStore.edit { it[Keys.OFFLINE_REMINDERS_ENABLED] = enabled }
    }

    suspend fun setAutoBackupIntervalDays(days: Int) {
        val safe = days.coerceIn(0, 30)
        syncPrefs.edit().putBoolean("has_snapshot", true).putInt("auto_backup_interval_days", safe).apply()
        context.dataStore.edit { it[Keys.AUTO_BACKUP_INTERVAL_DAYS] = safe }
    }

    suspend fun saveLinkedSyncFile(uri: String, label: String) {
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putString("linked_sync_uri", uri)
            .putString("linked_sync_label", label)
            .apply()
        context.dataStore.edit {
            it[Keys.LINKED_SYNC_URI] = uri
            it[Keys.LINKED_SYNC_LABEL] = label
        }
    }

    suspend fun recordCloudSyncTimestamp() {
        val now = System.currentTimeMillis()
        syncPrefs.edit().putBoolean("has_snapshot", true).putLong("last_cloud_sync_millis", now).apply()
        context.dataStore.edit { it[Keys.LAST_CLOUD_SYNC_MILLIS] = now }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putBoolean("biometric_enabled", enabled)
            .putBoolean("biometric_gate_enabled", enabled)
            .apply()
        context.dataStore.edit {
            it[Keys.BIOMETRIC_ENABLED] = enabled
            it[Keys.BIOMETRIC_GATE_ENABLED] = enabled
        }
    }

    suspend fun setAutoLockTimeoutSeconds(seconds: Int) {
        val safe = seconds.coerceIn(0, 3600)
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putInt("auto_lock_timeout_sec", safe)
            .apply()
        context.dataStore.edit {
            it[Keys.AUTO_LOCK_TIMEOUT_SEC] = safe
        }
    }

    suspend fun saveBullionRates(city: String, gold24k10g: Double, gold22k10g: Double, silverKg: Double) {
        val now = System.currentTimeMillis()
        val g24 = gold24k10g.coerceAtLeast(0.0)
        val g22 = gold22k10g.coerceAtLeast(0.0)
        val sil = silverKg.coerceAtLeast(0.0)
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putString("bullion_city", city)
            .putLong("gold_24k_10g_bits", g24.toRawBits())
            .putLong("gold_22k_10g_bits", g22.toRawBits())
            .putLong("silver_1kg_bits", sil.toRawBits())
            .putLong("bullion_updated_millis", now)
            .apply()
        context.dataStore.edit {
            it[Keys.BULLION_CITY] = city
            it[Keys.GOLD_24K_10G] = g24
            it[Keys.GOLD_22K_10G] = g22
            it[Keys.SILVER_1KG] = sil
            it[Keys.BULLION_UPDATED_MILLIS] = now
        }
    }

    suspend fun setCurrencyCode(code: String) {
        val upper = code.uppercase()
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("currency_code", upper).apply()
        context.dataStore.edit { it[Keys.CURRENCY_CODE] = upper }
    }

    suspend fun addCustomCategory(categoryName: String) {
        val cleaned = categoryName.trim().replace("|", "")
        if (cleaned.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_CATEGORIES_CSV] ?: "")
                .split("|")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(cleaned)
                val joined = current.joinToString("|")
                prefs[Keys.CUSTOM_CATEGORIES_CSV] = joined
                syncPrefs.edit().putBoolean("has_snapshot", true).putString("custom_categories_csv", joined).apply()
            }
        }
    }

    suspend fun recordBackupMetadata(sizeBytes: Long, locationLabel: String) {
        val now = System.currentTimeMillis()
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putLong("last_backup_millis", now)
            .putLong("last_backup_size", sizeBytes)
            .putString("last_backup_location", locationLabel)
            .apply()
        context.dataStore.edit {
            it[Keys.LAST_BACKUP_MILLIS] = now
            it[Keys.LAST_BACKUP_SIZE] = sizeBytes
            it[Keys.LAST_BACKUP_LOCATION] = locationLabel
        }
    }

    suspend fun setLastMainTab(tabName: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("last_main_tab", tabName).apply()
        context.dataStore.edit { it[Keys.LAST_MAIN_TAB] = tabName }
    }

    suspend fun setLastWealthSection(sectionName: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("last_wealth_section", sectionName).apply()
        context.dataStore.edit { it[Keys.LAST_WEALTH_SECTION] = sectionName }
    }

    suspend fun setLastExpensesTab(tabName: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("last_expenses_tab", tabName).apply()
        context.dataStore.edit { it[Keys.LAST_EXPENSES_TAB] = tabName }
    }

    suspend fun setLastSalarySubTab(tabName: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("last_salary_sub_tab", tabName).apply()
        context.dataStore.edit { it[Keys.LAST_SALARY_SUB_TAB] = tabName }
    }

    suspend fun setLastVaultTab(tabName: String) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("last_vault_tab", tabName).apply()
        context.dataStore.edit { it[Keys.LAST_VAULT_TAB] = tabName }
    }

    suspend fun setLastSettingsTab(tabIndex: Int) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putInt("last_settings_tab", tabIndex).apply()
        context.dataStore.edit { it[Keys.LAST_SETTINGS_TAB] = tabIndex }
    }

    suspend fun setRememberBackupPassword(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("remember_backup_password", enabled).apply()
        context.dataStore.edit { it[Keys.REMEMBER_BACKUP_PASSWORD] = enabled }
    }

    suspend fun setCarryForwardBalanceEnabled(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("carry_forward_balance", enabled).apply()
        context.dataStore.edit { it[Keys.CARRY_FORWARD_BALANCE] = enabled }
    }

    suspend fun setUseFiscalYearByDefault(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("use_fiscal_year_default", enabled).apply()
        context.dataStore.edit { it[Keys.USE_FISCAL_YEAR_DEFAULT] = enabled }
    }

    suspend fun setAutoFetchCloudBackup(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("auto_fetch_cloud_backup", enabled).apply()
        context.dataStore.edit { it[Keys.AUTO_FETCH_CLOUD_BACKUP] = enabled }
    }

    suspend fun setAutoFetchExpensesSync(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("auto_fetch_expenses_sync", enabled).apply()
        context.dataStore.edit { it[Keys.AUTO_FETCH_EXPENSES_SYNC] = enabled }
    }

    suspend fun setFamilyMemberRestrictedMode(enabled: Boolean) {
        syncPrefs.edit().putBoolean("has_snapshot", true).putBoolean("family_member_restricted", enabled).apply()
        context.dataStore.edit { it[Keys.FAMILY_MEMBER_RESTRICTED] = enabled }
    }

    suspend fun setDeviceExpenseMemberLabel(label: String) {
        val cleaned = label.trim().ifBlank { "Self" }
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("device_expense_member_label", cleaned).apply()
        context.dataStore.edit { it[Keys.DEVICE_EXPENSE_MEMBER_LABEL] = cleaned }
    }

    suspend fun setFamilyExpenseEmail(email: String) {
        val cleaned = email.trim().lowercase()
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("family_expense_email", cleaned).apply()
        context.dataStore.edit { it[Keys.FAMILY_EXPENSE_EMAIL] = cleaned }
    }

    suspend fun setWealthOwnerEmail(email: String) {
        val cleaned = email.trim().lowercase()
        syncPrefs.edit().putBoolean("has_snapshot", true).putString("wealth_owner_email", cleaned).apply()
        context.dataStore.edit { it[Keys.WEALTH_OWNER_EMAIL] = cleaned }
    }

    suspend fun recordCloudBackupMetadata(updatedAtMillis: Long, sizeBytes: Long, email: String) {
        val cleanedEmail = email.trim().lowercase()
        syncPrefs.edit()
            .putBoolean("has_snapshot", true)
            .putLong("last_cloud_backup_millis", updatedAtMillis)
            .putLong("last_cloud_backup_size", sizeBytes)
            .putString("last_cloud_backup_email", cleanedEmail)
            .apply()
        context.dataStore.edit {
            it[Keys.LAST_CLOUD_BACKUP_MILLIS] = updatedAtMillis
            it[Keys.LAST_CLOUD_BACKUP_SIZE] = sizeBytes
            it[Keys.LAST_CLOUD_BACKUP_EMAIL] = cleanedEmail
        }
    }
}

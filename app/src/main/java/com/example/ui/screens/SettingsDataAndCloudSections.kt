package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomCategoryEntity
import com.example.data.preferences.UserPreferences
import com.example.domain.FinanceCalculators
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.viewmodel.DhanVaultViewModel
import com.example.ui.viewmodel.LiveSyncUiState
import com.example.ui.viewmodel.WealthCloudUiState
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dual Independent Google Account Login & Cloud Sync Card:
 *  - Account #1: Dedicated Google login for Day-to-Day Expenses & Family Multi-Device Sync
 *  - Account #2: Separate private Google login for Wealth, Salary, Insurance Policies, Banks, Loans & Assets
 * Plus Last Cloud Backup, Auto-Fetch Latest Edit, and Save as Excel.
 */
@Composable
fun CloudBackupAndExcelCard(
    prefs: UserPreferences,
    expensesUser: FirebaseUser?,
    wealthUser: FirebaseUser?,
    liveSyncState: LiveSyncUiState?,
    wealthCloudState: WealthCloudUiState?,
    isExpensesAuthLoading: Boolean,
    isWealthAuthLoading: Boolean,
    onChooseOrSwitchExpensesAccount: () -> Unit,
    onSignOutExpensesAccount: () -> Unit,
    onToggleExpensesAutoFetch: (Boolean) -> Unit,
    onExpensesSyncNow: () -> Unit,
    onChooseOrSwitchWealthAccount: () -> Unit,
    onSignOutWealthAccount: () -> Unit,
    onToggleAutoFetch: (Boolean) -> Unit,
    onCloudBackupNow: () -> Unit,
    onCloudRestoreLatestNow: () -> Unit,
    onSaveAsExcel: () -> Unit
) {
    val expensesEmail = expensesUser?.email.orEmpty().trim().lowercase(Locale.US)
    val wealthEmail = wealthUser?.email.orEmpty().trim().lowercase(Locale.US)
    val isSameEmailWarning = expensesEmail.isNotBlank() && wealthEmail.isNotBlank() && expensesEmail == wealthEmail
    val isRestricted = prefs.isFamilyMemberRestrictedMode

    val cloudDoc = wealthCloudState?.latestCloudBackup
    val displayMillis = cloudDoc?.updatedAtMillis?.takeIf { it > 0L } ?: prefs.lastCloudBackupMillis
    val displaySizeBytes = cloudDoc?.sizeBytes?.takeIf { it > 0L } ?: prefs.lastCloudBackupSizeBytes
    val isWealthBusy = wealthCloudState?.isBusy == true || isWealthAuthLoading

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // =========================================================================
        // ACCOUNT #1: DEDICATED GOOGLE LOGIN FOR EXPENSES & FAMILY LIVE SYNC
        // =========================================================================
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "1. Expenses Google Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Day-to-Day Expenses & shared Husband / Wife / Family live sync",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = if (expensesUser != null) "Expenses Live" else "Not Linked",
                        color = if (expensesUser != null) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isExpensesAuthLoading && !isRestricted) {
                            onChooseOrSwitchExpensesAccount()
                        }
                        .testTag("settings_expenses_google_account_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = "Expenses Google account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Expenses & Family Gmail",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (expensesUser != null) {
                                    expensesEmail.ifBlank { expensesUser.displayName ?: "Signed in" }
                                } else {
                                    "Tap to sign in with Google for Expenses"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isExpensesAuthLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (!isRestricted) {
                            FilledTonalButton(
                                onClick = onChooseOrSwitchExpensesAccount,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("settings_choose_expenses_google_btn")
                            ) {
                                Text(if (expensesUser == null) "Sign In" else "Switch")
                            }
                        }
                    }
                }

                // Auto-Fetch Expenses Backup Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            "Auto-Fetch Expenses Backup",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Automatically fetch & live-sync latest expense edits across family phones using Account #1",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.autoFetchExpensesSync,
                        onCheckedChange = onToggleExpensesAutoFetch,
                        modifier = Modifier.testTag("auto_fetch_expenses_sync_switch")
                    )
                }

                if (expensesUser != null) {
                    val activeHousehold = liveSyncState?.activeHousehold
                    val isExpBusy = liveSyncState?.isBusy == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onExpensesSyncNow,
                            enabled = !isExpBusy,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("expenses_sync_now_btn")
                        ) {
                            if (isExpBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("Fetch & Sync Expenses", fontWeight = FontWeight.Bold)
                        }
                        if (!isRestricted) {
                            OutlinedButton(
                                onClick = onSignOutExpensesAccount,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("settings_expenses_google_sign_out_btn")
                            ) {
                                Text("Sign Out", color = LossRed)
                            }
                        }
                    }
                    Text(
                        text = if (activeHousehold != null) {
                            "Synced: ${activeHousehold.name} • ${liveSyncState.syncedCloudCount} expense(s) • This phone: ${prefs.deviceExpenseMemberLabel}"
                        } else {
                            "Connected for Expenses sync • This phone: ${prefs.deviceExpenseMemberLabel}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = GainGreen
                    )
                } else {
                    Text(
                        text = "Family members can sign into the same Expenses Gmail on different phones while keeping Wealth, Salary & Policies completely separate below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // =========================================================================
        // ACCOUNT #2: SEPARATE GOOGLE LOGIN FOR WEALTH, SALARY, POLICIES & ASSETS
        // =========================================================================
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                if (isRestricted) LossRed.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "2. Wealth, Salary & Policies Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isRestricted) LossRed else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Separate private Google login for Wealth, Banks, Investments, Salary, Policies & Loans",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = when {
                            isRestricted -> "Locked"
                            wealthUser != null -> "Private Vault"
                            else -> "Not Linked"
                        },
                        color = when {
                            isRestricted -> LossRed
                            wealthUser != null -> GainGreen
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                // Private Wealth Google Account Row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isWealthBusy && !isRestricted) {
                            onChooseOrSwitchWealthAccount()
                        }
                        .testTag("settings_wealth_google_account_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Wealth, Salary & Policies Google account",
                            tint = if (isRestricted) LossRed else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wealth, Salary & Policy Gmail",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    isRestricted -> "Locked in Family Member Mode"
                                    wealthUser != null -> wealthEmail.ifBlank { wealthUser.displayName ?: "Signed in" }
                                    else -> "Choose a separate private Google account"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isWealthAuthLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (!isRestricted) {
                            FilledTonalButton(
                                onClick = onChooseOrSwitchWealthAccount,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("settings_choose_wealth_google_btn")
                            ) {
                                Text(if (wealthUser == null) "Sign In" else "Switch")
                            }
                        }
                    }
                }

                // Advisory banner if user signed into the exact same Gmail for both Expenses & Wealth
                if (isSameEmailWarning && !isRestricted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LossRed.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, LossRed.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = LossRed, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Both accounts are using $wealthEmail. Tap Switch above to pick a separate private Gmail for Wealth, Salary & Policies so family members sharing the Expenses Gmail cannot access it.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LossRed
                            )
                        }
                    }
                }

                if (isRestricted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LossRed.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, LossRed.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = LossRed, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Family Member Mode is ON: Only Account #1 (Expenses) is active on this device. Private Wealth, Salary, Policies, and Reset/Restore are locked.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LossRed
                            )
                        }
                    }
                }

                // Last Cloud Backup Status Block
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = "Last cloud backup",
                        tint = if (displayMillis > 0L) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp).size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Last Private Vault Cloud Backup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (displayMillis > 0L) {
                            val fmt = SimpleDateFormat("dd MMMM yyyy, hh:mm a", Locale.US)
                            val kb = (displaySizeBytes / 1024L).coerceAtLeast(1L)
                            val ownerTag = prefs.lastCloudBackupEmail.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                            Text(
                                text = "${fmt.format(Date(displayMillis))} • Size: $kb KB$ownerTag",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = GainGreen
                            )
                        } else {
                            Text(
                                text = "No cloud backup taken yet for Wealth, Salary & Policies.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Stays logged in simultaneously alongside your Expenses Gmail. Backs up & auto-fetches encrypted Wealth, Salary Slips, Insurance Policies, Banks, Investments & Loans.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Auto-Fetch Latest Edit switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            "Auto-Fetch Latest Cloud Edit",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Automatically downloads newer Wealth, Salary & Policy edits after Google Sign-In",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.autoFetchCloudBackup,
                        onCheckedChange = onToggleAutoFetch,
                        enabled = !isRestricted,
                        modifier = Modifier.testTag("auto_fetch_cloud_backup_switch")
                    )
                }

                // Primary Cloud Back Up & Fetch Latest Buttons (Account #2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (wealthUser == null) onChooseOrSwitchWealthAccount() else onCloudBackupNow()
                        },
                        enabled = !isWealthBusy && !isRestricted,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cloud_backup_now_btn")
                    ) {
                        if (wealthCloudState?.isBusy == true) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (wealthUser == null) "Sign In & Back Up" else "Back Up", fontWeight = FontWeight.Bold)
                    }

                    FilledTonalButton(
                        onClick = {
                            if (wealthUser == null) onChooseOrSwitchWealthAccount() else onCloudRestoreLatestNow()
                        },
                        enabled = !isWealthBusy && !isRestricted,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cloud_fetch_latest_btn")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fetch Latest", fontWeight = FontWeight.SemiBold)
                    }
                }

                if (wealthUser != null && !isRestricted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Encrypted automatically with Google Account",
                            style = MaterialTheme.typography.labelSmall,
                            color = GainGreen
                        )
                        TextButton(
                            onClick = onSignOutWealthAccount,
                            modifier = Modifier.testTag("settings_wealth_google_sign_out_btn")
                        ) {
                            Text("Sign Out Wealth", color = LossRed)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Save as Excel row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSaveAsExcel() }
                        .padding(vertical = 8.dp)
                        .testTag("settings_save_as_excel_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Save as Excel",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save as Excel",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Save the data as excel sheet (.csv with UTF-8 Excel formatting)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Data Management Tab Content (matches both Data Management reference screenshots:
 * Carry Forward Balance, Use Fiscal Year by Default, Fiscal Year selector,
 * Profiles and Accounts, Recalculate Carryforward, Custom and Default Categories,
 * plus Family Member Protection blocking Reset while allowing Expense edits).
 */
fun LazyListScope.dataManagementTabItems(
    prefs: UserPreferences,
    accountsCount: Int,
    customCategoriesCount: Int,
    onToggleCarryForward: (Boolean) -> Unit,
    onRecalculateCarryForward: () -> Unit,
    onToggleUseFiscalYear: (Boolean) -> Unit,
    onOpenFiscalYearDialog: () -> Unit,
    onOpenProfilesAndAccountsDialog: () -> Unit,
    onOpenCategoriesDialog: () -> Unit,
    onToggleFamilyMemberRestricted: (Boolean) -> Unit,
    onSetupFamilyMemberPhone: () -> Unit
) {
    // Card 1: Carry Forward & Fiscal Year (matches Screenshot 223842)
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Balance Carry Forward & Fiscal Year",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Carry forward balance checkbox row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleCarryForward(!prefs.carryForwardBalanceEnabled) }
                        .padding(vertical = 4.dp)
                        .testTag("dm_carry_forward_row"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Carry forward balance from one month to another.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Carry forward balance from one month to another.\nFor example, today's income - 1000, expense - 400, balance 600 is taken forward as tomorrow's opening balance.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(
                        checked = prefs.carryForwardBalanceEnabled,
                        onCheckedChange = onToggleCarryForward,
                        modifier = Modifier.testTag("dm_carry_forward_checkbox")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Use Fiscal Year by default checkbox row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleUseFiscalYear(!prefs.useFiscalYearByDefault) }
                        .padding(vertical = 4.dp)
                        .testTag("dm_use_fiscal_year_row"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Use Fiscal Year by default",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Turn on to use fiscal year by default for calculations",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(
                        checked = prefs.useFiscalYearByDefault,
                        onCheckedChange = onToggleUseFiscalYear,
                        modifier = Modifier.testTag("dm_use_fiscal_year_checkbox")
                    )
                }

                // Fiscal year selector row ("April to March" / "January to December")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFiscalYearDialog() }
                        .padding(start = 36.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("dm_fiscal_year_selector_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fiscal year",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (prefs.isFiscalYearAprMar) "April to March" else "January to December",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Choose fiscal year",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Card 2: Profiles & Accounts, Recalculate Carryforward, Custom & Default Categories (matches Screenshot 223846)
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Data Management",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))

                // Profiles and Accounts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenProfilesAndAccountsDialog() }
                        .padding(vertical = 10.dp)
                        .testTag("dm_profiles_accounts_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Profiles and Accounts",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Manage your profiles (${prefs.activeProfile}) and $accountsCount account(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Recalculate Carryforward
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRecalculateCarryForward() }
                        .padding(vertical = 10.dp)
                        .testTag("dm_recalculate_carryforward_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Recalculate Carryforward",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Recompute exact daily & monthly opening C/F balances from all entries",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Custom and Default Categories
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCategoriesDialog() }
                        .padding(vertical = 10.dp)
                        .testTag("dm_categories_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Custom and Default Categories",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Edit, hide, or add your own categories ($customCategoriesCount customized)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    // Card 3: Family Member Permission Guard (Edit Expenses Allowed, Reset/Wipe & Wealth Blocked)
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (prefs.isFamilyMemberRestrictedMode) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                } else MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                1.dp,
                if (prefs.isFamilyMemberRestrictedMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                "Family Member Protection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Expense edits allowed • Reset/Restore & Wealth locked",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Switch(
                        checked = prefs.isFamilyMemberRestrictedMode,
                        onCheckedChange = onToggleFamilyMemberRestricted,
                        modifier = Modifier.testTag("dm_family_restricted_switch")
                    )
                }
                Text(
                    text = "Turn ON on family members' phones sharing the same Expenses Gmail: they can freely add, edit, and live-sync daily expenses, while Reset/Wipe, Overwrite-Restore, Household Disconnect, and Private Wealth Backups remain strictly locked (requires Owner Biometric/PIN to disable).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!prefs.isFamilyMemberRestrictedMode) {
                    FilledTonalButton(
                        onClick = onSetupFamilyMemberPhone,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("dm_setup_family_phone_btn")
                    ) {
                        Icon(Icons.Rounded.FamilyRestroom, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Configure This Phone for Family Member (Expenses Only + No Reset)")
                    }
                }
            }
        }
    }
}

@Composable
fun FiscalYearPickerDialog(
    isAprMar: Boolean,
    onSelectAprMar: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    FullBoxThemedDialog(
        title = "Select Fiscal Year",
        subtitle = "Used for yearly expense totals and financial year grouping",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss
    ) {
        val options = listOf(
            true to ("April to March" to "Standard Indian Financial Year (Apr 1 – Mar 31)"),
            false to ("January to December" to "Calendar Year (Jan 1 – Dec 31)")
        )
        options.forEach { (aprMar, pair) ->
            val selected = isAprMar == aprMar
            Surface(
                onClick = {
                    onSelectAprMar(aprMar)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pair.first, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(pair.second, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilesAndAccountsQuickDialog(
    prefs: UserPreferences,
    accountsCount: Int,
    onSelectProfile: (String) -> Unit,
    onSelectDeviceMember: (String) -> Unit,
    onOpenWealthAccounts: () -> Unit,
    onManageFamilyMembers: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val members = remember(prefs.customFamilyMembersCsv) {
        FinanceCalculators.parseFamilyMembers(prefs.customFamilyMembersCsv, includeAll = false)
    }
    FullBoxThemedDialog(
        title = "Profiles and Accounts",
        subtitle = "Switch active profile, manage family members, or open bank accounts",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss
    ) {
        Text("Active Profile", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CleanTabStrip(
            tabs = FinanceCalculators.profiles,
            selectedIndex = FinanceCalculators.profiles.indexOf(prefs.activeProfile).coerceAtLeast(0),
            onSelect = { onSelectProfile(FinanceCalculators.profiles[it]) },
            scrollable = false
        )
        Text("This Phone's Expense Tag (Same-Gmail Sync)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CleanTabStrip(
            tabs = members,
            selectedIndex = members.indexOfFirst { it.equals(prefs.deviceExpenseMemberLabel, ignoreCase = true) }.coerceAtLeast(0),
            onSelect = { onSelectDeviceMember(members[it]) },
            scrollable = true
        )
        if (onManageFamilyMembers != null) {
            OutlinedButton(
                onClick = onManageFamilyMembers,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profiles_manage_family_members_btn")
            ) {
                Icon(Icons.Rounded.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Edit, Rename or Delete Family Members")
            }
        }
        if (!prefs.isFamilyMemberRestrictedMode) {
            FilledTonalButton(
                onClick = {
                    onDismiss()
                    onOpenWealthAccounts()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Bank & Wallet Accounts ($accountsCount)")
            }
        }
    }
}

@Composable
fun SettingsCategoriesManagerDialog(
    customCategoryConfigs: List<CustomCategoryEntity>,
    viewModel: DhanVaultViewModel,
    onDismiss: () -> Unit
) {
    var newCategoryInput by remember { mutableStateOf("") }
    val configByName = remember(customCategoryConfigs) {
        customCategoryConfigs.associateBy { it.name.lowercase(Locale.US) }
    }
    val allNames = remember(customCategoryConfigs) {
        (FinanceCalculators.expenseCategories + customCategoryConfigs.map { it.name }).distinct()
    }

    FullBoxThemedDialog(
        title = "Custom & Default Categories",
        subtitle = "Add your own categories or hide/show default expense categories",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newCategoryInput,
                onValueChange = { newCategoryInput = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("New Category Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.weight(1f).testTag("settings_new_category_input")
            )
            Button(
                onClick = {
                    val cleaned = newCategoryInput.trim()
                    if (cleaned.isNotBlank()) {
                        viewModel.saveCustomCategoryConfig(name = cleaned, isHidden = false, isCustom = true)
                        newCategoryInput = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(52.dp).testTag("settings_add_category_btn")
            ) {
                Text("Add")
            }
        }

        HorizontalDivider()

        allNames.forEach { catName ->
            val cfg = configByName[catName.lowercase(Locale.US)]
            val isHidden = cfg?.isHidden == true
            val isCustom = cfg?.isCustom == true || catName !in FinanceCalculators.expenseCategories
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = catName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isCustom) "Custom category" else "Default category",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            viewModel.saveCustomCategoryConfig(
                                name = catName,
                                isHidden = !isHidden,
                                isCustom = isCustom
                            )
                        }
                    ) {
                        Text(if (isHidden) "Show" else "Hide")
                    }
                    if (isCustom) {
                        IconButton(onClick = { viewModel.deleteCustomCategoryConfig(catName) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete $catName", tint = LossRed)
                        }
                    }
                }
            }
        }
    }
}

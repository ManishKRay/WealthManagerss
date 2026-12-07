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
import com.example.ui.viewmodel.GoogleDriveSyncUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dual Independent Google Drive Backup & Restore Card:
 *  - Account #1: Dedicated Google Drive for Day-to-Day Expenses & Family Multi-Phone Sync
 *  - Account #2: Separate private Google Drive for Wealth, Salary, Insurance Policies, Banks, Loans & Assets
 * Stores directly inside "WealthManager_Backup" folder in the user's Google Drive (not cloud server).
 */
@Composable
fun CloudBackupAndExcelCard(
    prefs: UserPreferences,
    driveState: GoogleDriveSyncUiState,
    onChooseOrSwitchExpensesDrive: () -> Unit,
    onDisconnectExpensesDrive: () -> Unit,
    onToggleExpensesAutoFetch: (Boolean) -> Unit,
    onExpensesDriveSyncNow: () -> Unit,
    onExpensesDriveRestoreNow: () -> Unit,
    onChooseOrSwitchWealthDrive: () -> Unit,
    onDisconnectWealthDrive: () -> Unit,
    onToggleWealthAutoFetch: (Boolean) -> Unit,
    onWealthDriveBackupNow: () -> Unit,
    onWealthDriveRestoreNow: () -> Unit,
    onSaveAsExcel: () -> Unit
) {
    val expensesEmail = prefs.familyExpenseEmail.trim().lowercase(Locale.US)
    val wealthEmail = prefs.wealthOwnerEmail.trim().lowercase(Locale.US)
    val isExpensesLinked = expensesEmail.contains("@")
    val isWealthLinked = wealthEmail.contains("@")
    val isSameEmailWarning = isExpensesLinked && isWealthLinked && expensesEmail == wealthEmail
    val isRestricted = prefs.isFamilyMemberRestrictedMode

    val wealthDisplayMillis = driveState.wealthLastBackupMillis.takeIf { it > 0L } ?: prefs.lastCloudBackupMillis
    val wealthDisplaySize = driveState.wealthLastSizeBytes.takeIf { it > 0L } ?: prefs.lastCloudBackupSizeBytes
    val fmt = remember { SimpleDateFormat("dd MMMM yyyy, hh:mm a", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // =========================================================================
        // ACCOUNT #1: DEDICATED GOOGLE DRIVE FOR EXPENSES & FAMILY SYNC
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
                            text = "1. Expenses Google Drive",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Day-to-Day Expenses & shared Family Google Drive backup (WealthManager_Backup)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = if (isExpensesLinked) "Drive Linked" else "Not Linked",
                        color = if (isExpensesLinked) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !driveState.isExpensesBusy && !isRestricted) {
                            onChooseOrSwitchExpensesDrive()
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
                            imageVector = Icons.Rounded.AddToDrive,
                            contentDescription = "Expenses Google Drive account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Drive Account (Expenses)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isExpensesLinked) expensesEmail else "Tap to choose Google account for Drive backup",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (driveState.isExpensesBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (!isRestricted) {
                            FilledTonalButton(
                                onClick = onChooseOrSwitchExpensesDrive,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("settings_choose_expenses_google_btn")
                            ) {
                                Text(if (isExpensesLinked) "Switch" else "Choose")
                            }
                        }
                    }
                }

                if (!driveState.expensesError.isNullOrBlank()) {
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
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = LossRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = driveState.expensesError,
                                style = MaterialTheme.typography.labelSmall,
                                color = LossRed
                            )
                        }
                    }
                }

                // Auto-Fetch & Auto-Sync Expenses on Google Drive Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            "Auto-Fetch & Sync Expenses on Drive",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Automatically merges & fetches latest expense edits from Account #1 Google Drive",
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

                if (isExpensesLinked) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onExpensesDriveSyncNow,
                            enabled = !driveState.isExpensesBusy,
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("expenses_sync_now_btn")
                        ) {
                            if (driveState.isExpensesBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("Sync Now", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onExpensesDriveRestoreNow,
                            enabled = !driveState.isExpensesBusy,
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("expenses_restore_drive_btn")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (driveState.expensesLastSyncMillis > 0L) {
                                val kb = (driveState.expensesLastSizeBytes / 1024L).coerceAtLeast(1L)
                                "Last Drive sync: ${fmt.format(Date(driveState.expensesLastSyncMillis))} • $kb KB"
                            } else {
                                "Folder: Google Drive / WealthManager_Backup • Phone: ${prefs.deviceExpenseMemberLabel}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = GainGreen,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isRestricted) {
                            TextButton(
                                onClick = onDisconnectExpensesDrive,
                                modifier = Modifier.testTag("settings_expenses_google_sign_out_btn")
                            ) {
                                Text("Disconnect", color = LossRed)
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Family members can link the same Expenses Gmail on different phones — expenses merge cleanly via Google Drive while Wealth, Salary & Policies stay private in Account #2 below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // =========================================================================
        // ACCOUNT #2: SEPARATE GOOGLE DRIVE FOR WEALTH, SALARY, POLICIES & ASSETS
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
                            text = "2. Wealth, Salary & Policies Google Drive",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isRestricted) LossRed else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Separate private Google Drive backup for Wealth, Banks, Investments, Salary, Policies & Loans",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = when {
                            isRestricted -> "Locked"
                            isWealthLinked -> "Drive Linked"
                            else -> "Not Linked"
                        },
                        color = when {
                            isRestricted -> LossRed
                            isWealthLinked -> GainGreen
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                // Private Wealth Google Drive Account Row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !driveState.isWealthBusy && !isRestricted) {
                            onChooseOrSwitchWealthDrive()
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
                            contentDescription = "Wealth, Salary & Policies Google Drive account",
                            tint = if (isRestricted) LossRed else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Drive Account (Private Wealth)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    isRestricted -> "Locked in Family Member Mode"
                                    isWealthLinked -> wealthEmail
                                    else -> "Choose a separate private Google account"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (driveState.isWealthBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (!isRestricted) {
                            FilledTonalButton(
                                onClick = onChooseOrSwitchWealthDrive,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("settings_choose_wealth_google_btn")
                            ) {
                                Text(if (isWealthLinked) "Switch" else "Choose")
                            }
                        }
                    }
                }

                if (!driveState.wealthError.isNullOrBlank()) {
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
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = LossRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = driveState.wealthError,
                                style = MaterialTheme.typography.labelSmall,
                                color = LossRed
                            )
                        }
                    }
                }

                // Optional info note if user is using the same Gmail for both Expenses & Wealth
                if (isSameEmailWarning && !isRestricted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Using $wealthEmail for both Expenses and Wealth (stored as two separate files in WealthManager_Backup). Tap Switch anytime if you want a separate Gmail for Wealth.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                text = "Family Member Mode is ON: Only Account #1 (Expenses Drive) is active on this device. Private Wealth, Salary, Policies, and Restore/Reset are locked.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LossRed
                            )
                        }
                    }
                }

                // Last Google Drive Backup Status Block
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Backup,
                        contentDescription = "Last Google Drive backup",
                        tint = if (wealthDisplayMillis > 0L) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp).size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Last Google Drive Backup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (wealthDisplayMillis > 0L) {
                            val kb = (wealthDisplaySize / 1024L).coerceAtLeast(1L)
                            val ownerTag = prefs.lastCloudBackupEmail.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                            Text(
                                text = "${fmt.format(Date(wealthDisplayMillis))} • Size: $kb KB$ownerTag",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = GainGreen
                            )
                        } else {
                            Text(
                                text = "No Google Drive backup taken yet for Wealth, Salary & Policies.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Saved directly to your Google Drive folder WealthManager_Backup/ (AES-256 encrypted automatically with your Google account — no manual password required).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Auto-Fetch Latest Drive Edit switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            "Auto-Fetch Latest Drive Backup",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Automatically restores newer Wealth, Salary & Policy edits from Google Drive",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.autoFetchCloudBackup,
                        onCheckedChange = onToggleWealthAutoFetch,
                        enabled = !isRestricted,
                        modifier = Modifier.testTag("auto_fetch_cloud_backup_switch")
                    )
                }

                // Primary Google Drive Back Up & Restore Buttons (Account #2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (!isWealthLinked) onChooseOrSwitchWealthDrive() else onWealthDriveBackupNow()
                        },
                        enabled = !driveState.isWealthBusy && !isRestricted,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cloud_backup_now_btn")
                    ) {
                        if (driveState.isWealthBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (!isWealthLinked) "Link & Back Up" else "Back Up", fontWeight = FontWeight.Bold)
                    }

                    FilledTonalButton(
                        onClick = {
                            if (!isWealthLinked) onChooseOrSwitchWealthDrive() else onWealthDriveRestoreNow()
                        },
                        enabled = !driveState.isWealthBusy && !isRestricted,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cloud_fetch_latest_btn")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore", fontWeight = FontWeight.SemiBold)
                    }
                }

                if (isWealthLinked && !isRestricted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stored in Google Drive / WealthManager_Backup",
                            style = MaterialTheme.typography.labelSmall,
                            color = GainGreen
                        )
                        TextButton(
                            onClick = onDisconnectWealthDrive,
                            modifier = Modifier.testTag("settings_wealth_google_sign_out_btn")
                        ) {
                            Text("Disconnect", color = LossRed)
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
                    text = "Turn ON on family members' phones sharing the same Expenses Gmail: they can freely add, edit, and sync daily expenses via Google Drive, while Reset/Wipe, Restore, Account Disconnect, and Private Wealth Backups remain strictly locked (requires Owner Biometric/PIN to disable).",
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

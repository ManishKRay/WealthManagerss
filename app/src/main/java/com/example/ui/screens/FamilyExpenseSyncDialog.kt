package com.example.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.drive.DriveAccountSlot
import com.example.data.drive.GoogleDriveBackupManager
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.viewmodel.GoogleDriveSyncViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Google Drive Family Expense Sync Dialog (Account #1 — Expenses Google Drive).
 * Multiple family phones signed into the same Expenses Gmail merge & sync daily expenses
 * via Google Drive (WealthManager_Backup/wealthmanager_expenses_backup.json) while keeping
 * Private Wealth, Salary & Policies completely separate in Account #2.
 */
@Composable
fun FamilyExpenseSyncDialog(
    driveSyncViewModel: GoogleDriveSyncViewModel,
    expensesDriveEmail: String,
    autoFetchEnabled: Boolean,
    memberOptions: List<String>,
    defaultMember: String,
    isFamilyMemberRestricted: Boolean = false,
    onToggleAutoFetch: (Boolean) -> Unit,
    onSelectLocalPhoneMember: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val driveState by driveSyncViewModel.uiState.collectAsStateWithLifecycle()
    val cleanEmail = expensesDriveEmail.trim().lowercase(Locale.US)
    val isLinked = cleanEmail.contains("@")
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }

    var senderMember by remember(defaultMember) {
        mutableStateOf(defaultMember.takeIf { it.isNotBlank() && it != "All" } ?: "Self")
    }
    val memberChoices = remember(memberOptions) {
        (listOf("Self", "Husband", "Wife") + memberOptions.filter { it != "All" }).distinct()
    }

    val accountPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty().trim()
            if (picked.contains("@")) {
                driveSyncViewModel.onAccountChosen(DriveAccountSlot.EXPENSES, picked)
            } else {
                driveSyncViewModel.connectWithoutPreselectedEmail(DriveAccountSlot.EXPENSES)
            }
        }
    }

    fun launchAccountPicker() {
        val intent = GoogleDriveBackupManager.buildChooseGoogleAccountIntent(cleanEmail)
        runCatching {
            accountPickerLauncher.launch(intent)
        }.onFailure {
            driveSyncViewModel.connectWithoutPreselectedEmail(DriveAccountSlot.EXPENSES)
        }
    }

    FullBoxThemedDialog(
        title = "Expenses Google Drive Sync",
        subtitle = "Account #1 • Multi-phone Family Expense Backup & Merge",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss,
        dismissLabel = "Close"
    ) {
        if (!isLinked) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AddToDrive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Google Drive Family Expense Sync",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        "• Dedicated Expenses Drive (Account #1): Stores daily expenses directly in your Google Drive folder WealthManager_Backup.\n" +
                            "• Same-Gmail Family Mode: Husband, Wife & family phones can link the same Expenses Gmail — entries merge cleanly without overwriting each other.\n" +
                            "• Private Wealth Stays Separate: Wealth, Salary & Policies use a separate Google Drive account in Settings → Backup & Export.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (!driveState.expensesError.isNullOrBlank()) {
                Surface(
                    color = LossRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = driveState.expensesError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = LossRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = { launchAccountPicker() },
                enabled = !driveState.isExpensesBusy && !isFamilyMemberRestricted,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("google_sign_in_live_sync_btn")
            ) {
                if (driveState.isExpensesBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Connecting Google Drive...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.AddToDrive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose Google Drive Account", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Connected Expenses Google Drive panel
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(GainGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.AddToDrive,
                                contentDescription = null,
                                tint = GainGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Expenses Google Drive",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = cleanEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    if (!isFamilyMemberRestricted) {
                        TextButton(
                            onClick = { launchAccountPicker() },
                            modifier = Modifier.testTag("live_sync_switch_account_btn")
                        ) {
                            Text("Switch")
                        }
                    }
                }
            }

            if (!driveState.expensesError.isNullOrBlank()) {
                Surface(
                    color = LossRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = driveState.expensesError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = LossRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Local device member label (Husband / Wife / Self)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "This Phone's Family Member Tag",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(memberChoices) { member ->
                        FilterChip(
                            selected = senderMember.equals(member, ignoreCase = true),
                            onClick = {
                                senderMember = member
                                onSelectLocalPhoneMember(member)
                            },
                            label = { Text(member, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // Auto-Fetch switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        "Auto-Sync with Google Drive",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Auto-fetches latest family edits & backs up new entries to Drive",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoFetchEnabled,
                    onCheckedChange = onToggleAutoFetch
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { driveSyncViewModel.syncExpensesDriveNow(allowConsentUi = true) },
                    enabled = !driveState.isExpensesBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("drive_expenses_sync_now_btn")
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
                    Text("Back Up & Sync", fontWeight = FontWeight.Bold)
                }

                FilledTonalButton(
                    onClick = { driveSyncViewModel.restoreExpensesFromDriveNow() },
                    enabled = !driveState.isExpensesBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("drive_expenses_restore_btn")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore", fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = if (driveState.expensesLastSyncMillis > 0L) {
                    val kb = (driveState.expensesLastSizeBytes / 1024L).coerceAtLeast(1L)
                    "Last synced: ${fmt.format(Date(driveState.expensesLastSyncMillis))} • ${driveState.syncedExpensesCount} expenses ($kb KB)"
                } else {
                    "Backup location: Google Drive / WealthManager_Backup"
                },
                style = MaterialTheme.typography.labelSmall,
                color = GainGreen
            )

            if (!isFamilyMemberRestricted) {
                TextButton(
                    onClick = { driveSyncViewModel.disconnectDriveAccount(DriveAccountSlot.EXPENSES) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("live_sync_sign_out_btn")
                ) {
                    Text("Disconnect Drive", color = LossRed)
                }
            }
        }
    }
}

package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.cloud.signOutGoogle
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.viewmodel.FamilyLiveSyncViewModel
import com.google.firebase.auth.FirebaseUser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unified Family Expense Sync Dialog (FullBoxThemedDialog):
 * - Tab 0: Automatic Instant Live Sync via Firebase Firestore + Google Sign-In (free tier)
 * - Tab 1: 100% Offline AES-256 Encrypted File Smart-Merge (WhatsApp / Drive / Quick Share)
 */
@Composable
fun FamilyExpenseSyncDialog(
    firebaseUser: FirebaseUser?,
    liveSyncViewModel: FamilyLiveSyncViewModel?,
    memberOptions: List<String>,
    defaultMember: String,
    onExportToUri: (uri: Uri, senderLabel: String, password: String) -> Unit,
    onPrepareAndShare: (senderLabel: String, password: String, onReady: (File, Int) -> Unit) -> Unit,
    onMergeFromUri: (uri: Uri, password: String) -> Unit,
    onSelectLocalPhoneMember: (String) -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Live Cloud Sync, 1 = Offline File Sync
    var senderMember by remember {
        mutableStateOf(defaultMember.takeIf { it.isNotBlank() && it != "All" } ?: "Husband")
    }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Household create / join inputs
    var householdNameInput by remember { mutableStateOf("Our Family") }
    var joinCodeInput by remember { mutableStateOf("") }

    // Offline file sync inputs
    var familyPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var offlineErrorMsg by remember { mutableStateOf<String?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            onExportToUri(uri, senderMember, familyPin.trim())
        }
    }

    val mergeFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onMergeFromUri(uri, familyPin.trim())
        }
    }

    fun validatePin(): Boolean {
        if (familyPin.trim().length < 4) {
            offlineErrorMsg = "Enter a shared Family Sync PIN/password (minimum 4 characters, same on both phones)."
            return false
        }
        offlineErrorMsg = null
        return true
    }

    val memberChoices = remember(memberOptions) {
        (listOf("Wife", "Husband", "Self") + memberOptions.filter { it != "All" }).distinct()
    }

    FullBoxThemedDialog(
        title = "Family Expense Sync",
        subtitle = "Instant two-phone live sync (Husband & Wife) or offline encrypted merge",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss,
        dismissLabel = "Close"
    ) {
        CleanTabStrip(
            tabs = listOf("Live Cloud Sync", "Offline File"),
            selectedIndex = activeTab,
            onSelect = { activeTab = it }
        )

        if (activeTab == 0) {
            // --- TAB 0: AUTOMATIC INSTANT LIVE CLOUD SYNC (FIREBASE FIRESTORE + GOOGLE SIGN-IN) ---
            if (firebaseUser == null || liveSyncViewModel == null) {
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
                                Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Instant Automatic Two-Phone Sync",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "• Wife and Husband each sign in with Google on their own phone.\n" +
                                "• Create a private Household on one phone and enter the 8-letter code once on the other phone.\n" +
                                "• Every expense added, edited, or deleted on either phone appears live on both phones in under 1 second — no tapping Share!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (authError != null) {
                    Surface(
                        color = LossRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authError!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = LossRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        authError = null
                        authLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                authLoading = false
                                authError = null
                                onMessage("Signed in with Google! Live Family Sync ready.")
                            },
                            onAuthError = { msg ->
                                authLoading = false
                                authError = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                authLoading = false
                            }
                        )
                    },
                    enabled = !authLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("google_sign_in_live_sync_btn")
                ) {
                    if (authLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Signing in...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign in with Google", fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    "Secured by Firebase Auth + zero-trust household rules. Only linked members of your household can view or add expenses.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Signed-in Live Cloud Sync Panel (strictly keyed by firebaseUser.uid)
                val liveState by liveSyncViewModel.uiState.collectAsStateWithLifecycle()
                val activeHousehold = liveState.activeHousehold
                val currentPhoneTag = liveState.userProfile?.deviceMemberLabel
                    ?.takeIf { it.isNotBlank() }
                    ?: senderMember

                // Account strip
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
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = GainGreen, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = firebaseUser.email ?: "Signed in for Live Sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                signOutGoogle(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeSignOut = { liveSyncViewModel.detachListenersForSignOut() },
                                    onSignOutComplete = { onMessage("Signed out of Live Cloud Sync.") }
                                )
                            },
                            modifier = Modifier.testTag("live_sync_sign_out_btn")
                        ) {
                            Text("Sign Out", color = LossRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (liveState.statusBanner != null) {
                    Surface(
                        color = GainGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GainGreen.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = liveState.statusBanner!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = GainGreen,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (liveState.errorMessage != null) {
                    Surface(
                        color = LossRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LossRed.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = liveState.errorMessage!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = LossRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Phone member tag selector
                Text("Tag expenses from this phone as:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(memberChoices) { m ->
                        val isSelected = currentPhoneTag.equals(m, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                senderMember = m
                                onSelectLocalPhoneMember(m)
                                liveSyncViewModel.updateMyMemberLabel(m)
                            },
                            label = { Text(m, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                if (liveState.isInitializing) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Checking linked household...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (activeHousehold == null) {
                    // Not linked yet: Create or Join Household
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Option 1: Create Family Household (First Phone)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = householdNameInput,
                                onValueChange = { householdNameInput = it.take(60) },
                                label = { Text("Household Name") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                modifier = Modifier.fillMaxWidth().testTag("live_sync_household_name_input")
                            )
                            Button(
                                onClick = {
                                    onSelectLocalPhoneMember(senderMember)
                                    liveSyncViewModel.createHousehold(householdNameInput, senderMember)
                                },
                                enabled = !liveState.isBusy && householdNameInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("live_sync_create_household_btn")
                            ) {
                                Icon(Icons.Rounded.AddHome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Create Household & Get Code", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Option 2: Join Spouse's Household (Second Phone)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { raw ->
                                    joinCodeInput = raw.uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }.take(12)
                                },
                                label = { Text("8-Character Household Code") },
                                placeholder = { Text("e.g. K7M9P2X4") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier.fillMaxWidth().testTag("live_sync_join_code_input")
                            )
                            FilledTonalButton(
                                onClick = {
                                    onSelectLocalPhoneMember(senderMember)
                                    liveSyncViewModel.joinHousehold(joinCodeInput, senderMember)
                                },
                                enabled = !liveState.isBusy && joinCodeInput.length >= 6,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("live_sync_join_household_btn")
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Join Live Sync Household", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    // LINKED & ACTIVE LIVE SYNC!
                    Surface(
                        color = GainGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GainGreen.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(GainGreen)
                                    )
                                    Text(
                                        text = "Auto-Sync Live • ${activeHousehold.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = GainGreen
                                    )
                                }
                                Text(
                                    text = "${liveState.syncedCloudCount} synced",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val memberListText = activeHousehold.memberUids.mapIndexed { idx, uid ->
                                activeHousehold.memberLabels[uid]?.takeIf { it.isNotBlank() } ?: "Member ${idx + 1}"
                            }.joinToString(" • ")

                            Text(
                                text = "Linked Phones (${activeHousehold.memberUids.size}/6): $memberListText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Invite code box
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            "Household Invite Code",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = activeHousehold.id,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 2.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Household Code", activeHousehold.id))
                                                onMessage("Household code ${activeHousehold.id} copied!")
                                            },
                                            modifier = Modifier.testTag("live_sync_copy_code_btn")
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy household code")
                                        }
                                        IconButton(
                                            onClick = {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Join our Wealth Manager Live Family Sync! Open Expenses → Family Sync → Sign in with Google → Join Household with code: ${activeHousehold.id}"
                                                    )
                                                }
                                                runCatching {
                                                    context.startActivity(Intent.createChooser(shareIntent, "Share Household Code"))
                                                }
                                            },
                                            modifier = Modifier.testTag("live_sync_share_code_btn")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Share household code")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Owner Invite Lock Toggle
                    if (activeHousehold.ownerId == firebaseUser.uid) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Allow Spouse to Join via Code", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (activeHousehold.joinOpen) "Open — turn off after your spouse joins for maximum privacy"
                                    else "Locked — only current members can access",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = activeHousehold.joinOpen,
                                onCheckedChange = { liveSyncViewModel.toggleJoinOpen(it) },
                                enabled = !liveState.isBusy,
                                modifier = Modifier.testTag("live_sync_join_lock_switch")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { liveSyncViewModel.syncAllUnsyncedLocalExpenses(silent = false) },
                            enabled = !liveState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("live_sync_upload_history_btn")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Local History", maxLines = 1, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { liveSyncViewModel.leaveCurrentHousehold() },
                            enabled = !liveState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("live_sync_leave_btn")
                        ) {
                            Text("Disconnect", color = LossRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            // --- TAB 1: OFFLINE AES-256 ENCRYPTED SMART-MERGE FILE SYNC ---
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Offline AES-256 File Smart-Merge (Zero Cloud)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Share an encrypted expense file over WhatsApp, Quick Share, or Google Drive using a shared PIN. Smart Merge adds only new entries without overwriting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Text("Who is using this phone?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(memberChoices) { m ->
                    FilterChip(
                        selected = senderMember.equals(m, ignoreCase = true),
                        onClick = { senderMember = m },
                        label = { Text(m, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            OutlinedTextField(
                value = familyPin,
                onValueChange = { familyPin = it; offlineErrorMsg = null },
                label = { Text("Shared Family Sync PIN / Password *") },
                placeholder = { Text("Same 4+ char PIN on both phones") },
                singleLine = true,
                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPin = !showPin }) {
                        Icon(
                            if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle PIN visibility"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("family_sync_pin_input")
            )

            if (offlineErrorMsg != null) {
                Text(offlineErrorMsg!!, style = MaterialTheme.typography.labelMedium, color = LossRed)
            }

            Button(
                onClick = {
                    if (!validatePin()) return@Button
                    onPrepareAndShare(senderMember, familyPin.trim()) { file, count ->
                        runCatching {
                            val contentUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_STREAM, contentUri)
                                putExtra(Intent.EXTRA_SUBJECT, "Family Expense Sync ($senderMember • $count entries)")
                                putExtra(Intent.EXTRA_TEXT, "Encrypted Family Expense Sync file from $senderMember ($count entries). Open Wealth Manager → Expenses → Family Sync → Offline File → Import & Merge.")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Encrypted Sync Pack"))
                        }.onFailure {
                            onMessage("Share sheet unavailable. Use Save to Folder instead.")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("family_sync_share_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share via WhatsApp / Quick Share", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    if (!validatePin()) return@OutlinedButton
                    val safeSender = senderMember.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "Family" }
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    runCatching { saveFileLauncher.launch("FamilySync_${safeSender}_$stamp.dvexp") }
                        .onFailure { onMessage("File picker unavailable.") }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("family_sync_save_btn")
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save to Shared Google Drive / Folder", fontWeight = FontWeight.SemiBold)
            }

            FilledTonalButton(
                onClick = {
                    if (!validatePin()) return@FilledTonalButton
                    runCatching { mergeFileLauncher.launch(arrayOf("*/*")) }
                        .onFailure { onMessage("File picker unavailable.") }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("family_sync_merge_btn")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import & Merge Spouse Sync File", fontWeight = FontWeight.Bold)
            }
        }
    }
}

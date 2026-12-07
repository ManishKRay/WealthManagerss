package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LossRed
import java.util.Locale

/**
 * Unified Family Members Manager (FullBoxThemedDialog):
 * - Add new family members
 * - Rename existing family members (updates all expenses, accounts, investments, loans, goals & policies)
 * - Delete family members (automatically reassigns all their expenses & records under "Self")
 */
@Composable
fun FamilyMembersManagerDialog(
    members: List<String>,
    transactions: List<TransactionEntity>,
    onAddMember: (String) -> Unit,
    onRenameMember: (oldName: String, newName: String) -> Unit,
    onDeleteMember: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newMemberInput by remember { mutableStateOf("") }
    var editingMember by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var pendingDeleteMember by remember { mutableStateOf<String?>(null) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    val txCountByMember = remember(transactions) {
        transactions.groupingBy {
            it.familyMember.trim().ifBlank { "Self" }.lowercase(Locale.US)
        }.eachCount()
    }

    FullBoxThemedDialog(
        title = "Manage Family Members",
        subtitle = "Add, rename, or remove members. Deleting a member moves all their expenses under Self.",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss,
        dismissLabel = "Close"
    ) {
        // Add New Member Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newMemberInput,
                onValueChange = {
                    newMemberInput = FinanceCalculators.capitalizeAfterSpaces(it)
                    inlineError = null
                },
                label = { Text("Add Member (e.g. Wife, Son, Papa)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("new_member_name_input")
            )
            Button(
                onClick = {
                    val cleaned = FinanceCalculators.capitalizeAfterSpaces(newMemberInput).trim().replace("|", "")
                    when {
                        cleaned.isBlank() -> inlineError = "Enter a member name first."
                        cleaned.equals("All", ignoreCase = true) -> inlineError = "\"All\" is reserved."
                        members.any { it.equals(cleaned, ignoreCase = true) } -> inlineError = "\"$cleaned\" already exists."
                        else -> {
                            inlineError = null
                            onAddMember(cleaned)
                            newMemberInput = ""
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("save_new_member_btn")
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add", fontWeight = FontWeight.Bold)
            }
        }

        if (inlineError != null) {
            Surface(
                color = LossRed.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = inlineError!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = LossRed,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Delete Confirmation Banner (inline inside FullBoxThemedDialog — no AlertDialog)
        pendingDeleteMember?.let { target ->
            val count = txCountByMember[target.lowercase(Locale.US)] ?: 0
            Surface(
                color = LossRed.copy(alpha = 0.11f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LossRed.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = LossRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Delete \"$target\"?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = LossRed
                        )
                    }
                    Text(
                        text = if (count > 0) {
                            "All $count expense(s)/entries and linked items under \"$target\" will automatically move under Self. No data will be lost."
                        } else {
                            "\"$target\" will be removed from your family list. Any linked records will automatically move under Self."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pendingDeleteMember = null },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onDeleteMember(target)
                                pendingDeleteMember = null
                                if (editingMember.equals(target, ignoreCase = true)) {
                                    editingMember = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LossRed),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_delete_member_btn")
                        ) {
                            Text("Delete & Move to Self", maxLines = 1)
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = "Family Members (${members.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        members.forEach { member ->
            val isSelf = member.equals("Self", ignoreCase = true)
            val isEditingThis = editingMember.equals(member, ignoreCase = true)
            val txCount = txCountByMember[member.lowercase(Locale.US)] ?: 0
            val slug = member.lowercase(Locale.US).replace(" ", "_")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isEditingThis) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                },
                border = BorderStroke(
                    1.dp,
                    if (isEditingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = member.take(1).uppercase(Locale.US),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column {
                                Text(
                                    text = member,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isSelf) {
                                        "Primary default • $txCount entry(s)"
                                    } else {
                                        "$txCount expense(s) / entry(s)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isSelf) {
                            StatusPill(text = "Primary", color = MaterialTheme.colorScheme.primary)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        inlineError = null
                                        pendingDeleteMember = null
                                        if (isEditingThis) {
                                            editingMember = null
                                        } else {
                                            editingMember = member
                                            renameInput = member
                                        }
                                    },
                                    modifier = Modifier.testTag("rename_member_btn_$slug")
                                ) {
                                    Icon(
                                        imageVector = if (isEditingThis) Icons.Rounded.Close else Icons.Rounded.Edit,
                                        contentDescription = "Rename $member",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        inlineError = null
                                        editingMember = null
                                        pendingDeleteMember = member
                                    },
                                    modifier = Modifier.testTag("delete_member_btn_$slug")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete $member",
                                        tint = LossRed
                                    )
                                }
                            }
                        }
                    }

                    if (isEditingThis) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = renameInput,
                                onValueChange = {
                                    renameInput = FinanceCalculators.capitalizeAfterSpaces(it)
                                    inlineError = null
                                },
                                label = { Text("New Name for $member") },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rename_member_input_$slug")
                            )
                            Button(
                                onClick = {
                                    val cleaned = FinanceCalculators.capitalizeAfterSpaces(renameInput).trim().replace("|", "")
                                    when {
                                        cleaned.isBlank() -> inlineError = "Enter a new name."
                                        cleaned.equals("Self", ignoreCase = true) || cleaned.equals("All", ignoreCase = true) ->
                                            inlineError = "Choose a name other than \"Self\" or \"All\"."
                                        members.any { it.equals(cleaned, ignoreCase = true) && !it.equals(member, ignoreCase = true) } ->
                                            inlineError = "\"$cleaned\" already exists."
                                        else -> {
                                            inlineError = null
                                            onRenameMember(member, cleaned)
                                            editingMember = null
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("save_rename_member_btn_$slug")
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

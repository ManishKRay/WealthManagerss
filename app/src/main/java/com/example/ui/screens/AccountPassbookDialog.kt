package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BankAccountEntity
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.theme.*

@Composable
fun AccountPassbookDialog(
    account: BankAccountEntity,
    allTransactions: List<TransactionEntity>,
    masked: Boolean,
    onAddTransactionForAccount: () -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val accountTxs = remember(account.id, allTransactions) {
        allTransactions.filter { it.accountId == account.id || it.toAccountId == account.id }
            .sortedByDescending { it.dateMillis }
    }

    val totalCredits = remember(accountTxs, account.id) {
        accountTxs.sumOf { tx ->
            when {
                tx.type == "INCOME" && tx.accountId == account.id -> tx.amount
                tx.type == "TRANSFER" && tx.toAccountId == account.id -> tx.amount
                else -> 0.0
            }
        }
    }
    val totalDebits = remember(accountTxs, account.id) {
        accountTxs.sumOf { tx ->
            when {
                tx.type == "EXPENSE" && tx.accountId == account.id -> tx.amount
                tx.type == "TRANSFER" && tx.accountId == account.id -> tx.amount
                else -> 0.0
            }
        }
    }

    FullBoxThemedDialog(
        title = "${account.bankName} Passbook",
        subtitle = "${account.accountLabel} • ${account.accountType.replace("_", " ")}",
        onDismiss = onDismiss,
        confirmLabel = "+ Log Entry",
        onConfirm = onAddTransactionForAccount,
        dismissLabel = "Close"
    ) {
        // Account summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BankLogoBadge(
                        bankCode = account.bankCode,
                        bankName = account.bankName,
                        size = 44.dp,
                        ifscCode = account.ifscCode
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(account.bankName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = account.accountLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            FinanceCalculators.formatInr(account.balance, masked),
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Total Credits", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "+${FinanceCalculators.formatInr(totalCredits, masked)}",
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = GainGreen
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Entries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${accountTxs.size}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Total Debits", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "-${FinanceCalculators.formatInr(totalDebits, masked)}",
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = LossRed
                        )
                    }
                }
            }
        }

        if (accountTxs.isEmpty()) {
            Text(
                "No transactions linked to this account yet. Tap '+ Log Entry' below to record one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            Text("Transaction History (${accountTxs.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            accountTxs.take(40).forEach { tx ->
                val isCredit = (tx.type == "INCOME" && tx.accountId == account.id) ||
                    (tx.type == "TRANSFER" && tx.toAccountId == account.id)
                val color = if (isCredit) GainGreen else LossRed
                val prefix = if (isCredit) "+" else "-"
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditTransaction(tx) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CategoryIconBadge(
                            categoryName = if (tx.type == "TRANSFER") "Transfer" else tx.category,
                            isIncome = isCredit,
                            size = 34.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tx.merchantOrNote.ifBlank { tx.category },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${tx.category} • ${FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "$prefix${FinanceCalculators.formatInr(tx.amount, masked, showDecimals = true)}",
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                    }
                }
            }
        }
    }
}

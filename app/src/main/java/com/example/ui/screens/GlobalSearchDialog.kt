package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.FinanceCalculators
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CryptoLogoBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel

private data class GlobalSearchHit(
    val id: String,
    val category: String, // Banks, Txns, Investments, Crypto, Loans, Insurance, Goals
    val title: String,
    val subtitle: String,
    val amountText: String,
    val targetTab: String, // LEDGER, EXPENSES, WEALTH, VAULT
    val bankCode: String? = null,
    val institutionName: String? = null,
    val ifscCode: String? = null,
    val cryptoCoinId: String? = null,
    val cryptoSymbol: String? = null
)

@Composable
fun GlobalSearchDialog(
    viewModel: DhanVaultViewModel,
    onNavigateToTab: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val banks by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val investments by viewModel.investments.collectAsStateWithLifecycle()
    val crypto by viewModel.cryptoHoldings.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val goals by viewModel.financialGoals.collectAsStateWithLifecycle()
    val policies by viewModel.insurancePolicies.collectAsStateWithLifecycle()
    val masked = prefs.isPrivacyMasked

    var query by remember { mutableStateOf("") }
    val filters = listOf("All", "Banks", "Txns", "Investments", "Crypto", "Loans", "Insurance")
    var selectedFilter by remember { mutableStateOf("All") }

    val hits = remember(query, selectedFilter, banks, transactions, investments, crypto, loans, goals, policies, masked) {
        val q = query.trim().lowercase()
        val list = mutableListOf<GlobalSearchHit>()

        fun matches(vararg fields: String?): Boolean {
            if (q.isBlank()) return true
            return fields.any { it != null && it.lowercase().contains(q) }
        }

        if (selectedFilter == "All" || selectedFilter == "Banks") {
            banks.filter { matches(it.bankName, it.accountLabel, it.accountNumber, it.ifscCode, it.upiId, it.nomineeName, it.accountType) }
                .take(if (q.isBlank()) 4 else 20)
                .forEach { b ->
                    list += GlobalSearchHit(
                        id = "bank_${b.id}",
                        category = "Banks",
                        title = b.accountLabel,
                        subtitle = "${b.bankName} • ${b.accountType}${if (b.ifscCode.isNotBlank()) " • ${b.ifscCode}" else ""}",
                        amountText = FinanceCalculators.compactInr(b.balance, masked),
                        targetTab = "WEALTH",
                        bankCode = b.bankCode,
                        institutionName = b.bankName,
                        ifscCode = b.ifscCode
                    )
                }
        }

        if (selectedFilter == "All" || selectedFilter == "Investments") {
            investments.filter { matches(it.name, it.bankOrInstitutionName, it.assetClass, it.tickerOrSchemeCode, it.nomineeName, it.notes) }
                .take(if (q.isBlank()) 4 else 20)
                .forEach { inv ->
                    list += GlobalSearchHit(
                        id = "inv_${inv.id}",
                        category = "Investments",
                        title = inv.name,
                        subtitle = "${inv.assetClass} • ${inv.bankOrInstitutionName}",
                        amountText = FinanceCalculators.compactInr(FinanceCalculators.investmentEffectiveValue(inv), masked),
                        targetTab = "WEALTH",
                        bankCode = inv.bankOrInstitutionCode,
                        institutionName = inv.bankOrInstitutionName
                    )
                }
        }

        if (selectedFilter == "All" || selectedFilter == "Crypto") {
            crypto.filter { matches(it.coinName, it.symbol, it.walletName, it.network, it.publicAddress, it.destinationTag, it.notes) }
                .take(if (q.isBlank()) 4 else 20)
                .forEach { c ->
                    val price = if (c.currentPriceInr > 0.0) c.currentPriceInr else c.avgBuyPriceInr
                    list += GlobalSearchHit(
                        id = "cry_${c.id}",
                        category = "Crypto",
                        title = "${c.coinName} (${c.symbol})",
                        subtitle = "${c.quantity} ${c.symbol} • ${c.walletName}${if (c.network.isNotBlank()) " (${c.network})" else ""}",
                        amountText = FinanceCalculators.compactInr(c.quantity * price, masked),
                        targetTab = "WEALTH",
                        cryptoCoinId = c.coinId,
                        cryptoSymbol = c.symbol
                    )
                }
        }

        if (selectedFilter == "All" || selectedFilter == "Loans") {
            loans.filter { matches(it.loanTitle, it.lenderName, it.loanType, it.accountNumber, it.notes) }
                .take(if (q.isBlank()) 3 else 15)
                .forEach { l ->
                    list += GlobalSearchHit(
                        id = "loan_${l.id}",
                        category = "Loans",
                        title = l.loanTitle.ifBlank { "${l.lenderName} ${l.loanType} Loan" },
                        subtitle = "${l.lenderName} • ${l.interestRate}% • EMI ${FinanceCalculators.compactInr(l.emiAmount, masked)}",
                        amountText = FinanceCalculators.compactInr(l.outstandingPrincipal, masked),
                        targetTab = "WEALTH",
                        bankCode = "CUSTOM",
                        institutionName = l.lenderName
                    )
                }
            goals.filter { matches(it.title, it.category, it.notes) }
                .take(if (q.isBlank()) 2 else 10)
                .forEach { g ->
                    list += GlobalSearchHit(
                        id = "goal_${g.id}",
                        category = "Goals",
                        title = g.title,
                        subtitle = "Financial Goal • ${g.category} • Priority ${g.priority}",
                        amountText = FinanceCalculators.compactInr(g.targetAmount, masked),
                        targetTab = "WEALTH"
                    )
                }
        }

        if (selectedFilter == "All" || selectedFilter == "Insurance") {
            policies.filter { matches(it.insurerName, it.planName, it.policyNumber, it.policyType, it.nomineeName, it.coveredMember) }
                .take(if (q.isBlank()) 3 else 15)
                .forEach { p ->
                    list += GlobalSearchHit(
                        id = "pol_${p.id}",
                        category = "Insurance",
                        title = "${p.insurerName} • ${p.planName}",
                        subtitle = "${p.policyType} • #${p.policyNumber.ifBlank { "-" }} • Nominee: ${p.nomineeName.ifBlank { "None" }}",
                        amountText = FinanceCalculators.compactInr(p.sumAssured, masked),
                        targetTab = "VAULT",
                        bankCode = "CUSTOM",
                        institutionName = p.insurerName
                    )
                }
        }

        if (selectedFilter == "All" || selectedFilter == "Txns") {
            transactions.filter { matches(it.merchantOrNote, it.category, it.tripName, it.referenceId) }
                .take(if (q.isBlank()) 6 else 30)
                .forEach { tx ->
                    list += GlobalSearchHit(
                        id = "tx_${tx.id}",
                        category = "Txns",
                        title = tx.merchantOrNote.ifBlank { tx.category },
                        subtitle = buildString {
                            append("${tx.category} • ${FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis)}")
                            if (tx.tripName.isNotBlank()) append(" • Trip: ${tx.tripName}")
                        },
                        amountText = FinanceCalculators.compactInr(tx.amount, masked),
                        targetTab = "EXPENSES"
                    )
                }
        }

        list
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Global Search", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close search")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search bank, IFSC, policy #, crypto addr, trip, note...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("global_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filters) { f ->
                        FilterChip(
                            selected = selectedFilter == f,
                            onClick = { selectedFilter = f },
                            label = { Text(f) }
                        )
                    }
                }

                Text(
                    "${hits.size} result${if (hits.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hits.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No matching records found for \"$query\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(hits, key = { it.id }) { hit ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onNavigateToTab(hit.targetTab)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    when {
                                        hit.cryptoCoinId != null && hit.cryptoSymbol != null -> {
                                            CryptoLogoBadge(hit.cryptoCoinId, hit.cryptoSymbol, size = 34.dp)
                                        }
                                        hit.bankCode != null -> {
                                            BankLogoBadge(hit.bankCode, hit.institutionName, size = 34.dp, ifscCode = hit.ifscCode)
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = when (hit.category) {
                                                    "Txns" -> Icons.Rounded.ReceiptLong
                                                    "Goals" -> Icons.Rounded.Flag
                                                    else -> Icons.Rounded.Search
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            hit.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            hit.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            hit.amountText,
                                            style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusPill(text = hit.category, color = InfoIndigo)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.FinanceCalculators
import com.example.domain.HouseholdPlanningEngine
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * #8 — Annual Sinking-Fund Buckets Section (Diwali, School Fees, Car Insurance, Property Tax, Vacation).
 */
@Composable
fun SinkingFundsSection(
    funds: List<SinkingFundEntity>,
    masked: Boolean,
    onSaveFund: (SinkingFundEntity) -> Unit,
    onDepositFund: (SinkingFundEntity, Double, Boolean) -> Unit,
    onDeleteFund: (Long) -> Unit
) {
    val summary = remember(funds) { HouseholdPlanningEngine.computeSinkingFundPlan(funds) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingFund by remember { mutableStateOf<SinkingFundEntity?>(null) }
    var depositingFund by remember { mutableStateOf<SinkingFundEntity?>(null) }

    val nextYr = Calendar.getInstance().get(Calendar.YEAR) + 1

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Annual Sinking-Fund Buckets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Save a little each month for yearly spikes (School Fees, Diwali, Insurance, Travel)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_sinking_fund_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bucket")
                }
            }

            if (summary.items.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Saved / Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${FinanceCalculators.formatCompactInr(summary.totalSaved, masked)} / ${FinanceCalculators.formatCompactInr(summary.totalTarget, masked)}",
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    Surface(
                        color = GainGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Monthly Set-Aside", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${FinanceCalculators.formatCompactInr(summary.totalMonthlyNeeded, masked)}/mo",
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                color = GainGreen
                            )
                        }
                    }
                }
            } else {
                Text("Quick Bucket Presets:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val presets = listOf(
                        SinkingFundEntity(name = "Festival & Diwali", category = "FESTIVAL", targetAmount = 30000.0, targetMonthYear = "$nextYr-10"),
                        SinkingFundEntity(name = "School Fees", category = "EDUCATION", targetAmount = 60000.0, targetMonthYear = "$nextYr-04"),
                        SinkingFundEntity(name = "Car Insurance & Service", category = "INSURANCE", targetAmount = 25000.0, targetMonthYear = "$nextYr-08"),
                        SinkingFundEntity(name = "Family Vacation", category = "TRAVEL", targetAmount = 50000.0, targetMonthYear = "$nextYr-05")
                    )
                    items(presets) { preset ->
                        AssistChip(
                            onClick = { onSaveFund(preset) },
                            label = { Text("+ ${preset.name}", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            summary.items.forEach { item ->
                val fund = item.fund
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fund.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Target ${fund.targetMonthYear.ifBlank { "Upcoming" }} (${item.monthsRemaining}m left) • Save ${FinanceCalculators.formatCompactInr(item.requiredMonthlySave, masked)}/mo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "${(item.progress * 100).toInt()}%",
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                color = if (item.progress >= 1f) GainGreen else MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { item.progress },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (item.progress >= 1f) GainGreen else MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${FinanceCalculators.formatCompactInr(fund.savedAmount, masked)} / ${FinanceCalculators.formatCompactInr(fund.targetAmount, masked)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { depositingFund = fund },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("+ Deposit", style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { editingFund = fund }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit bucket", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onDeleteFund(fund.id) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bucket", tint = LossRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingFund != null) {
        val existing = editingFund
        var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
        var category by remember(existing) { mutableStateOf(existing?.category ?: "FESTIVAL") }
        var targetText by remember(existing) { mutableStateOf(existing?.targetAmount?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
        var savedText by remember(existing) { mutableStateOf(existing?.savedAmount?.takeIf { it > 0 }?.toLong()?.toString() ?: "0") }
        var targetYm by remember(existing) { mutableStateOf(existing?.targetMonthYear?.ifBlank { "$nextYr-10" } ?: "$nextYr-10") }

        FullBoxThemedDialog(
            title = if (existing == null) "New Sinking-Fund Bucket" else "Edit ${existing.name}",
            subtitle = "Break annual bills into painless monthly savings jars",
            onDismiss = {
                showAddDialog = false
                editingFund = null
            },
            confirmLabel = "Save Bucket",
            onConfirm = {
                val cleaned = FinanceCalculators.capitalizeAfterSpaces(name).trim()
                val target = targetText.toDoubleOrNull() ?: 0.0
                if (cleaned.isNotBlank() && target > 0.0) {
                    onSaveFund(
                        SinkingFundEntity(
                            id = existing?.id ?: 0L,
                            name = cleaned,
                            category = category,
                            targetAmount = target,
                            savedAmount = savedText.toDoubleOrNull() ?: 0.0,
                            targetMonthYear = targetYm.trim()
                        )
                    )
                    showAddDialog = false
                    editingFund = null
                }
            }
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("Bucket Name (e.g. Diwali, School Fees)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("FESTIVAL", "EDUCATION", "INSURANCE", "TRAVEL", "TAX", "HOME")) { cat ->
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Target (${FinanceCalculators.activeCurrencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { savedText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Saved So Far") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = targetYm,
                onValueChange = { targetYm = it.take(7) },
                label = { Text("Target Month (YYYY-MM, e.g. $nextYr-10)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    depositingFund?.let { fund ->
        var depAmt by remember(fund.id) { mutableStateOf("") }
        var alsoExpense by remember { mutableStateOf(false) }
        FullBoxThemedDialog(
            title = "Deposit to ${fund.name}",
            subtitle = "Add savings toward your ${FinanceCalculators.formatCompactInr(fund.targetAmount, masked)} target",
            onDismiss = { depositingFund = null },
            confirmLabel = "Add Deposit",
            onConfirm = {
                val amt = depAmt.toDoubleOrNull() ?: 0.0
                if (amt > 0.0) {
                    onDepositFund(fund, amt, alsoExpense)
                    depositingFund = null
                }
            }
        ) {
            OutlinedTextField(
                value = depAmt,
                onValueChange = { depAmt = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Deposit Amount (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Also log as an expense entry", style = MaterialTheme.typography.bodySmall)
                Switch(checked = alsoExpense, onCheckedChange = { alsoExpense = it })
            }
        }
    }
}

/**
 * #11 — Emergency Fund Runway & Debt Snowball vs. Avalanche Planner (in Wealth -> Loans & Debt).
 */
@Composable
fun EmergencyRunwayAndDebtPlannerSection(
    bankAccounts: List<BankAccountEntity>,
    investments: List<InvestmentEntity>,
    transactions: List<TransactionEntity>,
    loans: List<LoanEntity>,
    masked: Boolean
) {
    val runway = remember(bankAccounts, investments, transactions) {
        HouseholdPlanningEngine.computeEmergencyRunway(bankAccounts, investments, transactions)
    }
    var extraMonthly by remember { mutableFloatStateOf(5000f) }
    var selectedStrategy by remember { mutableStateOf("AVALANCHE") }

    val creditCards = remember(bankAccounts) {
        bankAccounts.filter { it.accountType == "CREDIT_CARD" && it.balance > 0.0 }
    }
    val debtComp = remember(loans, creditCards, extraMonthly) {
        HouseholdPlanningEngine.simulateDebtPayoff(loans, creditCards, extraMonthly.toDouble())
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Emergency Fund Runway Card
        val statusColor = when (runway.statusLabel) {
            "STRONG" -> GainGreen
            "CRITICAL" -> LossRed
            else -> WarningAmber
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Emergency Fund Runway", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Liquid Banks + Cash + FDs vs Avg Monthly Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusPill(
                        text = if (masked) "•• mo" else "${"%.1f".format(runway.runwayMonths)} Months",
                        color = statusColor
                    )
                }
                LinearProgressIndicator(
                    progress = { (runway.runwayMonths / 6.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = statusColor
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Liquid: ${FinanceCalculators.formatCompactInr(runway.liquidCash, masked)}", style = MaterialTheme.typography.labelSmall)
                    Text("Avg Spend: ${FinanceCalculators.formatCompactInr(runway.avgMonthlyExpense, masked)}/mo", style = MaterialTheme.typography.labelSmall)
                }
                if (runway.gapToSixMonths > 0.0) {
                    Text(
                        "Need ${FinanceCalculators.formatCompactInr(runway.gapToSixMonths, masked)} more to reach the recommended 6-month safety cushion.",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                } else if (runway.avgMonthlyExpense > 0.0) {
                    Text(
                        "Excellent! Your liquid reserves comfortably cover 6+ months of household expenses.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GainGreen
                    )
                }
            }
        }

        // Debt Snowball vs Avalanche Planner Card
        if (debtComp.totalDebt > 0.0) {
            val activeResult = if (selectedStrategy == "AVALANCHE") debtComp.avalanche else debtComp.snowball
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Debt-Free Snowball vs. Avalanche", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Total Debt: ${FinanceCalculators.formatCompactInr(debtComp.totalDebt, masked)} • Min EMI: ${FinanceCalculators.formatCompactInr(debtComp.totalMinEmi, masked)}/mo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.TrendingDown, contentDescription = null, tint = GainGreen)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedStrategy == "AVALANCHE",
                            onClick = { selectedStrategy = "AVALANCHE" },
                            label = { Text("Avalanche (Lowest Interest)") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = selectedStrategy == "SNOWBALL",
                            onClick = { selectedStrategy = "SNOWBALL" },
                            label = { Text("Snowball (Fastest Wins)") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Extra Monthly Payment", style = MaterialTheme.typography.labelSmall)
                            Text(
                                FinanceCalculators.formatCompactInr(extraMonthly.toDouble(), masked),
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = extraMonthly,
                            onValueChange = { extraMonthly = it },
                            valueRange = 0f..50000f,
                            steps = 49
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = GainGreen.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Debt-Free In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${activeResult.monthsToDebtFree} months",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GainGreen
                                )
                                if (activeResult.monthsSavedVsMin > 0) {
                                    Text("${activeResult.monthsSavedVsMin}m faster", style = MaterialTheme.typography.labelSmall, color = GainGreen)
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Interest Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    FinanceCalculators.formatCompactInr(activeResult.interestSavedVsMin, masked),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text("Total Int: ${FinanceCalculators.formatCompactInr(activeResult.totalInterestPaid, masked)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Text("Recommended Payoff Order:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    activeResult.orderedPayoff.forEachIndexed { idx, d ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${idx + 1}. ${d.name} (${"%.1f".format(d.annualRate)}%)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "Month ${d.payoffMonth}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = GainGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bank Lockers Manager in Wealth (Locker #, Size, Annual Rent, Security Deposit FD, Holders, Nominee, Contents, Visits, Photo).
 */
@Composable
fun BankLockersSection(
    lockers: List<BankLockerEntity>,
    masked: Boolean,
    onSaveLocker: (BankLockerEntity) -> Unit,
    onLogVisitToday: (BankLockerEntity) -> Unit,
    onDeleteLocker: (Long) -> Unit,
    onCompressAttachment: suspend (android.net.Uri, String) -> String?,
    onViewAttachment: (path: String, title: String) -> Unit,
    onConfirmSensitiveAction: (reason: String, onConfirmed: () -> Unit) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingLocker by remember { mutableStateOf<BankLockerEntity?>(null) }
    var revealedIds by remember { mutableStateOf(setOf<Long>()) }

    val totalAnnualRent = remember(lockers) { lockers.sumOf { it.annualRent } }
    val totalSecurityFd = remember(lockers) { lockers.sumOf { it.securityDepositFd } }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bank Lockers & Safe Deposit Vaults", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Track locker numbers, annual rent, linked security FDs, nominees & contents inventory",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_bank_locker_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Annual Rent (${lockers.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.formatCompactInr(totalAnnualRent, masked),
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Security Deposit FD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.formatCompactInr(totalSecurityFd, masked),
                                style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                color = GainGreen
                            )
                        }
                    }
                }
            }
        }

        if (lockers.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Text("No Bank Lockers Added", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Store bank branch, masked locker/key number, annual rent reminders, nominee details, and stored valuables.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            lockers.forEach { locker ->
                val isRevealed = locker.id in revealedIds
                val displayLockerNo = if (isRevealed) {
                    locker.lockerNumber
                } else {
                    val last = locker.lockerNumber.takeLast(3)
                    "••••$last"
                }
                val daysToRent = if (locker.nextRentDueMillis > 0L) {
                    TimeUnit.MILLISECONDS.toDays(locker.nextRentDueMillis - System.currentTimeMillis())
                } else null

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${locker.bankName}${if (locker.branchName.isNotBlank()) " — ${locker.branchName}" else ""}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Locker #$displayLockerNo • ${locker.lockerSize.replace('_', ' ')}${if (locker.keyNumber.isNotBlank() && isRevealed) " • Key #${locker.keyNumber}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        if (isRevealed) {
                                            revealedIds = revealedIds - locker.id
                                        } else {
                                            onConfirmSensitiveAction("Verify identity to reveal Bank Locker & Key numbers") {
                                                revealedIds = revealedIds + locker.id
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        if (isRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Reveal locker number",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { editingLocker = locker }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit locker", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteLocker(locker.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete locker", tint = LossRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                text = "Rent: ${FinanceCalculators.formatCompactInr(locker.annualRent, masked)}/yr",
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (daysToRent != null) {
                                StatusPill(
                                    text = when {
                                        daysToRent < 0 -> "Rent Overdue ${-daysToRent}d"
                                        daysToRent == 0L -> "Rent Due Today"
                                        else -> "Rent in ${daysToRent}d"
                                    },
                                    color = when {
                                        daysToRent <= 7 -> LossRed
                                        daysToRent <= 30 -> WarningAmber
                                        else -> GainGreen
                                    }
                                )
                            }
                        }

                        if (locker.securityDepositFd > 0.0) {
                            Text(
                                "Linked Security FD: ${FinanceCalculators.formatCompactInr(locker.securityDepositFd, masked)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GainGreen
                            )
                        }
                        Text(
                            "Holders: ${locker.holders.ifBlank { "Self" }}${if (locker.nomineeName.isNotBlank()) "  •  Nominee: ${locker.nomineeName} (${locker.nomineeRelation.ifBlank { "Family" }})" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (locker.contentsSummary.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Stored Contents Inventory", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                    Text(locker.contentsSummary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (locker.lastVisitedMillis > 0L) "Last Visited: ${dateFmt.format(Date(locker.lastVisitedMillis))}" else "No visit logged yet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!locker.attachmentPath.isNullOrBlank()) {
                                    TextButton(onClick = { onViewAttachment(locker.attachmentPath, "${locker.bankName} Locker") }) {
                                        Text("View Photo", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onLogVisitToday(locker) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Log Visit Today", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingLocker != null) {
        AddEditBankLockerDialog(
            existing = editingLocker,
            onCompressAttachment = onCompressAttachment,
            onSave = {
                onSaveLocker(it)
                showAddDialog = false
                editingLocker = null
            },
            onDismiss = {
                showAddDialog = false
                editingLocker = null
            }
        )
    }
}

@Composable
private fun AddEditBankLockerDialog(
    existing: BankLockerEntity?,
    onCompressAttachment: suspend (android.net.Uri, String) -> String?,
    onSave: (BankLockerEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var bankName by remember { mutableStateOf(existing?.bankName ?: "") }
    var branchName by remember { mutableStateOf(existing?.branchName ?: "") }
    var lockerNumber by remember { mutableStateOf(existing?.lockerNumber ?: "") }
    var keyNumber by remember { mutableStateOf(existing?.keyNumber ?: "") }
    var lockerSize by remember { mutableStateOf(existing?.lockerSize ?: "MEDIUM") }
    var annualRent by remember { mutableStateOf(existing?.annualRent?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var securityFd by remember { mutableStateOf(existing?.securityDepositFd?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var rentDueText by remember {
        mutableStateOf(
            if ((existing?.nextRentDueMillis ?: 0L) > 0L) {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(existing!!.nextRentDueMillis))
            } else {
                val cal = Calendar.getInstance().apply { add(Calendar.YEAR, 1) }
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            }
        )
    }
    var holders by remember { mutableStateOf(existing?.holders ?: "Self & Wife") }
    var nomineeName by remember { mutableStateOf(existing?.nomineeName ?: "") }
    var nomineeRelation by remember { mutableStateOf(existing?.nomineeRelation ?: "") }
    var contentsSummary by remember { mutableStateOf(existing?.contentsSummary ?: "") }
    var attachmentPath by remember { mutableStateOf(existing?.attachmentPath) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                attachmentPath = onCompressAttachment(uri, "locker")
            }
        }
    }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Bank Locker" else "Edit Bank Locker",
        subtitle = "Store locker rent, linked FD, nominees, and valuables inventory offline",
        onDismiss = onDismiss,
        confirmLabel = "Save Locker",
        onConfirm = {
            val cleanedBank = FinanceCalculators.capitalizeAfterSpaces(bankName).trim()
            val cleanedNo = lockerNumber.trim()
            if (cleanedBank.isNotBlank() && cleanedNo.isNotBlank()) {
                val parsedDue = runCatching {
                    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(rentDueText.trim())?.time ?: 0L
                }.getOrDefault(0L)
                onSave(
                    BankLockerEntity(
                        id = existing?.id ?: 0L,
                        bankName = cleanedBank,
                        branchName = FinanceCalculators.capitalizeAfterSpaces(branchName).trim(),
                        lockerNumber = cleanedNo,
                        lockerSize = lockerSize,
                        annualRent = annualRent.toDoubleOrNull() ?: 0.0,
                        nextRentDueMillis = parsedDue,
                        securityDepositFd = securityFd.toDoubleOrNull() ?: 0.0,
                        keyNumber = keyNumber.trim(),
                        holders = FinanceCalculators.capitalizeAfterSpaces(holders).trim(),
                        nomineeName = FinanceCalculators.capitalizeAfterSpaces(nomineeName).trim(),
                        nomineeRelation = FinanceCalculators.capitalizeAfterSpaces(nomineeRelation).trim(),
                        contentsSummary = contentsSummary.trim(),
                        lastVisitedMillis = existing?.lastVisitedMillis ?: System.currentTimeMillis(),
                        attachmentPath = attachmentPath
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = bankName,
            onValueChange = { bankName = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Bank Name (e.g. SBI, HDFC Bank)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("locker_bank_input")
        )
        OutlinedTextField(
            value = branchName,
            onValueChange = { branchName = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Branch Name / City") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lockerNumber,
                onValueChange = { lockerNumber = it },
                label = { Text("Locker #") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("locker_number_input")
            )
            OutlinedTextField(
                value = keyNumber,
                onValueChange = { keyNumber = it },
                label = { Text("Key # (Optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("SMALL", "MEDIUM", "LARGE", "EXTRA_LARGE")) { sz ->
                FilterChip(
                    selected = lockerSize == sz,
                    onClick = { lockerSize = sz },
                    label = { Text(sz.replace('_', ' ')) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = annualRent,
                onValueChange = { annualRent = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Annual Rent (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = securityFd,
                onValueChange = { securityFd = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Security FD") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = rentDueText,
            onValueChange = { rentDueText = it.take(10) },
            label = { Text("Next Rent Due Date (YYYY-MM-DD)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = holders,
            onValueChange = { holders = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Joint Holders (e.g. Self & Wife — Either or Survivor)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = nomineeName,
                onValueChange = { nomineeName = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("Nominee Name") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = nomineeRelation,
                onValueChange = { nomineeRelation = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("Relation") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = contentsSummary,
            onValueChange = { contentsSummary = it },
            label = { Text("Stored Contents (Gold jewellery, property deeds, etc.)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (attachmentPath.isNullOrBlank()) "Attach Agreement / Contents Photo" else "Photo Attached (Tap to Replace)")
        }
    }
}

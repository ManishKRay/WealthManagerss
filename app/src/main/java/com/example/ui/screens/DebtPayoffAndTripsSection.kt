package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BankAccountEntity
import com.example.data.local.LendingEntryEntity
import com.example.data.local.LoanEntity
import com.example.data.local.TransactionEntity
import com.example.domain.DebtPayoffStrategyResult
import com.example.domain.FinanceCalculators
import com.example.domain.HealthAndDebtPlanner
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import kotlin.math.roundToInt

/**
 * Interactive Avalanche vs Snowball Debt Payoff & Prepayment Planner powered by actual Loans & Credit Cards.
 */
@Composable
fun DebtPayoffPlannerCard(
    loans: List<LoanEntity>,
    bankAccounts: List<BankAccountEntity>,
    masked: Boolean
) {
    var extraMonthlyText by remember { mutableStateOf("5000") }
    var lumpSumText by remember { mutableStateOf("0") }

    val comparison = remember(loans, bankAccounts, extraMonthlyText, lumpSumText) {
        HealthAndDebtPlanner.simulateDebtPayoff(
            loans = loans,
            creditCards = bankAccounts,
            extraMonthlyPayment = extraMonthlyText.toDoubleOrNull() ?: 0.0,
            lumpSumPrepayment = lumpSumText.toDoubleOrNull() ?: 0.0
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Prepayment & Debt Payoff Planner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Avalanche (Highest Rate) vs Snowball (Smallest First)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (comparison == null) {
                Surface(
                    color = GainGreen.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "You have no active Loans or Credit Card dues! Add any active loan above to simulate extra monthly prepayments and interest savings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = extraMonthlyText,
                        onValueChange = { extraMonthlyText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Extra Monthly (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_extra_monthly_input")
                    )
                    OutlinedTextField(
                        value = lumpSumText,
                        onValueChange = { lumpSumText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Lump-Sum Now (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_lumpsum_input")
                    )
                }

                // Quick Extra chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("2000", "5000", "10000", "25000")) { amt ->
                        FilterChip(
                            selected = extraMonthlyText == amt,
                            onClick = { extraMonthlyText = amt },
                            label = { Text("+₹$amt/mo") }
                        )
                    }
                }

                // Side-by-side Avalanche vs Snowball
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StrategyCard(
                        res = comparison.avalanche,
                        isWinner = comparison.recommendedStrategy == "Avalanche",
                        masked = masked,
                        modifier = Modifier.weight(1f)
                    )
                    StrategyCard(
                        res = comparison.snowball,
                        isWinner = comparison.recommendedStrategy == "Snowball",
                        masked = masked,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Recommended Order strip
                val best = if (comparison.recommendedStrategy == "Avalanche") comparison.avalanche else comparison.snowball
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Recommended Payoff Order (${comparison.recommendedStrategy})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            best.payoffOrder.mapIndexed { idx, name -> "${idx + 1}. $name" }.joinToString("  →  "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StrategyCard(
    res: DebtPayoffStrategyResult,
    isWinner: Boolean,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    val yrs = res.monthsToDebtFree / 12
    val mos = res.monthsToDebtFree % 12
    val durationLabel = if (yrs > 0) "${yrs}y ${mos}m" else "${mos}m"

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isWinner) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            if (isWinner) 1.5.dp else 1.dp,
            if (isWinner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(res.strategyName.substringBefore(" ("), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
                "Debt-Free: $durationLabel",
                style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Saves ${FinanceCalculators.compactInr(res.interestSaved, masked)}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = GainGreen
            )
            Text(
                "${res.monthsSaved} mo faster • Int ${FinanceCalculators.compactInr(res.totalInterestPaid, masked)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Trip / Event Expense Tracker + Quick Bill Splitter (with 1-tap Push to Udhaar / Lending).
 */
@Composable
fun TripAndSplitSection(
    transactions: List<TransactionEntity>,
    accounts: List<BankAccountEntity>,
    masked: Boolean,
    defaultProfile: String,
    defaultMember: String,
    onAddTripExpense: (TransactionEntity) -> Unit,
    onPushSplitToUdhaar: (LendingEntryEntity) -> Unit
) {
    // --- Quick Bill Splitter State ---
    var splitTitle by remember { mutableStateOf("") }
    var splitTotalText by remember { mutableStateOf("") }
    var splitPeopleText by remember { mutableStateOf("2") }
    var friendName by remember { mutableStateOf("") }

    val splitTotal = splitTotalText.toDoubleOrNull() ?: 0.0
    val peopleCount = (splitPeopleText.toIntOrNull() ?: 2).coerceIn(2, 50)
    val perPersonShare = if (splitTotal > 0.0) splitTotal / peopleCount else 0.0

    // --- Trip / Event Dialog State ---
    var showAddTripTxDialog by remember { mutableStateOf(false) }
    var prefillTripName by remember { mutableStateOf("") }

    val groupedTrips = remember(transactions) {
        transactions
            .filter { it.tripName.isNotBlank() && it.type == "EXPENSE" }
            .groupBy { it.tripName.trim() }
            .entries
            .map { (trip, list) ->
                val total = list.sumOf { it.amount }
                val topCat = list.groupBy { it.category }.maxByOrNull { (_, l) -> l.sumOf { it.amount } }?.key ?: "General"
                Triple(trip, total, list.sortedByDescending { it.dateMillis }) to topCat
            }
            .sortedByDescending { it.first.third.firstOrNull()?.dateMillis ?: 0L }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Quick Bill Splitter -> Push to Udhaar
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Quick Bill Split → Udhaar", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Split dinner, travel or group bills & log unpaid shares", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = splitTotalText,
                        onValueChange = { splitTotalText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Total Bill (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.3f).testTag("split_total_input")
                    )
                    OutlinedTextField(
                        value = splitPeopleText,
                        onValueChange = { splitPeopleText = it.filter(Char::isDigit).take(2) },
                        label = { Text("People") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f).testTag("split_people_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = friendName,
                        onValueChange = { friendName = it },
                        label = { Text("Friend / Group Name") },
                        placeholder = { Text("e.g. Rahul") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("split_friend_input")
                    )
                    OutlinedTextField(
                        value = splitTitle,
                        onValueChange = { splitTitle = it },
                        label = { Text("Event / Note") },
                        placeholder = { Text("e.g. Goa Dinner") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (perPersonShare > 0.0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Each Person's Share", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    FinanceCalculators.formatInr(perPersonShare, masked),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = {
                                    val person = friendName.trim().ifBlank { "Split Friend" }
                                    onPushSplitToUdhaar(
                                        LendingEntryEntity(
                                            personName = person,
                                            type = "LENT",
                                            principalAmount = perPersonShare.roundToInt().toDouble(),
                                            notes = buildString {
                                                append("Split Bill ($peopleCount people, Total ${FinanceCalculators.formatInr(splitTotal)})")
                                                if (splitTitle.isNotBlank()) append(" • ${splitTitle.trim()}")
                                            }
                                        )
                                    )
                                    friendName = ""
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("push_split_udhaar_btn")
                            ) {
                                Icon(Icons.Rounded.Handshake, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log to Udhaar")
                            }
                        }
                    }
                }
            }
        }

        // 2. Trips & Events Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Trips & Events Tracker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Group vacation, wedding or renovation expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(
                onClick = { prefillTripName = ""; showAddTripTxDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_trip_expense_btn")
            ) {
                Icon(Icons.Rounded.Luggage, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Trip")
            }
        }

        if (groupedTrips.isEmpty()) {
            EmptyVaultState(
                icon = Icons.Rounded.FlightTakeoff,
                title = "No Trips or Events Logged Yet",
                subtitle = "Log expenses under a Trip or Event tag (like Goa Trip, Sister's Wedding, or Home Renovation) to track total spend separately from regular daily costs.",
                actionLabel = "Log First Trip Expense",
                onAction = { prefillTripName = ""; showAddTripTxDialog = true }
            )
        } else {
            groupedTrips.forEach { (triple, topCat) ->
                val (tripTitle, totalSpent, txs) = triple
                var expanded by remember(tripTitle) { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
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
                                Text(tripTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${txs.size} expense${if (txs.size == 1) "" else "s"} • Top: $topCat",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FinanceCalculators.formatInr(totalSpent, masked),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                StatusPill(text = if (expanded) "Hide" else "Details", color = InfoIndigo)
                            }
                        }

                        if (expanded) {
                            HorizontalDivider()
                            txs.take(10).forEach { tx ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            tx.merchantOrNote.ifBlank { tx.category },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${tx.category} • ${FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        FinanceCalculators.formatInr(tx.amount, masked),
                                        style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { prefillTripName = tripTitle; showAddTripTxDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Expense to $tripTitle")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTripTxDialog) {
        AddTripExpenseDialog(
            initialTripName = prefillTripName,
            existingTrips = groupedTrips.map { it.first.first },
            accounts = accounts,
            defaultProfile = defaultProfile,
            defaultMember = defaultMember,
            onSave = { tx ->
                onAddTripExpense(tx)
                showAddTripTxDialog = false
            },
            onDismiss = { showAddTripTxDialog = false }
        )
    }
}

@Composable
private fun AddTripExpenseDialog(
    initialTripName: String,
    existingTrips: List<String>,
    accounts: List<BankAccountEntity>,
    defaultProfile: String,
    defaultMember: String,
    onSave: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var tripName by remember { mutableStateOf(initialTripName) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Travel") }
    var selectedAccountId by remember { mutableLongStateOf(accounts.firstOrNull()?.id ?: 0L) }

    FullBoxThemedDialog(
        title = "Add Trip / Event Expense",
        subtitle = "Tagged to a Trip or Event while still updating your main Expense ledger",
        onDismiss = onDismiss,
        confirmLabel = "Save Expense",
        confirmTestTag = "save_trip_expense_btn",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            val trip = tripName.trim()
            if (amt > 0.0 && trip.isNotBlank()) {
                onSave(
                    TransactionEntity(
                        type = "EXPENSE",
                        amount = amt,
                        category = category,
                        merchantOrNote = noteText.trim().ifBlank { "$trip Expense" },
                        dateMillis = System.currentTimeMillis(),
                        accountId = selectedAccountId,
                        profileTag = defaultProfile,
                        familyMember = defaultMember,
                        tripName = trip
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = tripName,
            onValueChange = { tripName = it },
            label = { Text("Trip / Event Name") },
            placeholder = { Text("e.g. Goa Vacation, Home Renovation") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("trip_name_input")
        )
        if (existingTrips.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(existingTrips) { t ->
                    FilterChip(selected = tripName == t, onClick = { tripName = t }, label = { Text(t) })
                }
            }
        }
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("trip_amount_input")
        )
        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("What was it for?") },
            placeholder = { Text("e.g. Hotel stay, Flight tickets, Dinner") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Category", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("Travel", "Food & Dining", "Shopping", "Fuel & Commute", "Entertainment", "Rent & Home", "Other")) { cat ->
                FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
            }
        }
        if (accounts.isNotEmpty()) {
            Text("Paid From", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(accounts) { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { selectedAccountId = acc.id },
                        label = { Text(acc.accountLabel) }
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.FinanceCalculators
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel
import java.util.*

@Composable
fun RecurringBillsSection(
    items: List<RecurringItemEntity>,
    accounts: List<BankAccountEntity>,
    investments: List<InvestmentEntity>,
    policies: List<InsurancePolicyEntity>,
    customCategories: List<String>,
    masked: Boolean,
    viewModel: DhanVaultViewModel,
    modifier: Modifier = Modifier
) {
    var editingItem by remember { mutableStateOf<RecurringItemEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val accountLookup = remember(accounts) { accounts.associateBy { it.id } }
    val curMonthKey = remember { FinanceCalculators.currentMonthKey() }
    val activeMonthlyTotal = remember(items) {
        items.filter { it.isActive && it.type != "INCOME" }.sumOf { it.amount }
    }

    // Upcoming FD/RD maturities & Insurance renewals within 45 days
    val now = System.currentTimeMillis()
    val horizonMillis = now + 45L * 24L * 3600L * 1000L
    val upcomingFds = remember(investments) {
        investments.filter {
            (it.assetClass == "FD" || it.assetClass == "RD" || it.assetClass == "BOND") &&
                it.maturityDateMillis in now..horizonMillis
        }.sortedBy { it.maturityDateMillis }
    }
    val upcomingPolicies = remember(policies) {
        policies.filter { it.nextRenewalMillis in now..horizonMillis }
            .sortedBy { it.nextRenewalMillis }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Recurring Bills, EMIs, RDs & SIPs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Active outflow: ${FinanceCalculators.formatInr(activeMonthlyTotal, masked)}/mo",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_recurring_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Bill")
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item {
                EmptyVaultState(
                    icon = Icons.Rounded.EventRepeat,
                    title = "No Recurring Bills or SIPs Yet",
                    subtitle = "Track monthly EMIs, Rent, Electricity, Broadband, or Mutual Fund SIPs and log them in 1 tap.",
                    actionLabel = "Add Bill / EMI / SIP",
                    onAction = { showAddDialog = true }
                )
            }
        } else {
            items(items.sortedBy { it.dayOfMonth }, key = { "rec_${it.id}" }) { rec ->
                val isLoggedThisMonth = rec.lastLoggedMonthKey == curMonthKey
                val daysUntil = FinanceCalculators.daysUntilDayOfMonth(rec.dayOfMonth)
                val statusText = when {
                    !rec.isActive -> "Paused"
                    isLoggedThisMonth -> "Paid this month"
                    daysUntil == 0 -> "Due Today"
                    daysUntil <= 5 -> "Due in ${daysUntil}d"
                    else -> "Day ${rec.dayOfMonth}"
                }
                val statusColor = when {
                    !rec.isActive -> MaterialTheme.colorScheme.onSurfaceVariant
                    isLoggedThisMonth -> GainGreen
                    daysUntil <= 3 -> LossRed
                    daysUntil <= 7 -> WarningAmber
                    else -> MaterialTheme.colorScheme.primary
                }
                val accName = accountLookup[rec.accountId]?.accountLabel

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingItem = rec },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CategoryIconBadge(
                                categoryName = rec.category,
                                isIncome = rec.type == "INCOME",
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    rec.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append("${rec.type} • ${rec.category}")
                                        if (!accName.isNullOrBlank()) append(" • $accName")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FinanceCalculators.formatInr(rec.amount, masked),
                                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = if (rec.type == "INCOME") GainGreen else MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(statusText, statusColor)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Switch(
                                    checked = rec.isActive,
                                    onCheckedChange = { viewModel.toggleRecurringItemActive(rec) }
                                )
                                Text(
                                    if (rec.isActive) "Active" else "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (rec.isActive && !isLoggedThisMonth) {
                                    FilledTonalButton(
                                        onClick = { viewModel.logRecurringItemNow(rec) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("log_rec_btn_${rec.id}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Log Now", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                IconButton(onClick = { editingItem = rec }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit recurring item", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (upcomingFds.isNotEmpty() || upcomingPolicies.isNotEmpty()) {
            item {
                Text(
                    "Upcoming Maturities & Renewals (Next 45 Days)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(upcomingFds, key = { "fd_due_${it.id}" }) { fd ->
                val daysLeft = ((fd.maturityDateMillis - now) / (24L * 3600L * 1000L)).toInt().coerceAtLeast(0)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val prefix = when (fd.assetClass) {
                                "RD" -> "RD Maturity"
                                "BOND" -> "Bond Maturity"
                                else -> "FD Maturity"
                            }
                            Text("$prefix: ${fd.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Matures ${FinanceCalculators.formatDateDdMmYyyy(fd.maturityDateMillis)} (${daysLeft}d left)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            FinanceCalculators.formatInr(FinanceCalculators.investmentEffectiveValue(fd), masked),
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = GainGreen
                        )
                    }
                }
            }
            items(upcomingPolicies, key = { "pol_due_${it.id}" }) { pol ->
                val daysLeft = ((pol.nextRenewalMillis - now) / (24L * 3600L * 1000L)).toInt().coerceAtLeast(0)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Insurance Renewal: ${pol.insurerName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${pol.planName} • Due ${FinanceCalculators.formatDateDdMmYyyy(pol.nextRenewalMillis)} (${daysLeft}d left)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            FinanceCalculators.formatInr(pol.premiumAmount, masked),
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = WarningAmber
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog || editingItem != null) {
        AddEditRecurringItemDialog(
            existing = editingItem,
            accounts = accounts,
            customCategories = customCategories,
            onSave = {
                viewModel.saveRecurringItem(it)
                showAddDialog = false
                editingItem = null
            },
            onDelete = { id ->
                viewModel.deleteRecurringItem(id)
                editingItem = null
            },
            onAddCustomCategory = { viewModel.addCustomCategory(it) },
            onDismiss = {
                showAddDialog = false
                editingItem = null
            }
        )
    }
}

@Composable
private fun AddEditRecurringItemDialog(
    existing: RecurringItemEntity?,
    accounts: List<BankAccountEntity>,
    customCategories: List<String>,
    onSave: (RecurringItemEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: "BILL") }
    var amountText by remember { mutableStateOf(existing?.amount?.takeIf { it > 0 }?.toString() ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Bills & Utilities") }
    var categoryManuallySet by remember { mutableStateOf(existing != null) }
    var dayOfMonth by remember { mutableStateOf((existing?.dayOfMonth ?: 5).toString()) }
    var accountId by remember { mutableLongStateOf(existing?.accountId ?: (accounts.firstOrNull()?.id ?: 0L)) }
    var note by remember { mutableStateOf(existing?.notes ?: "") }
    var showCategorySheet by remember { mutableStateOf(false) }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Recurring Bill / EMI / RD / SIP" else "Edit Recurring Item",
        subtitle = "Monthly reminder with 1-tap logging, auto-categorization & balance update",
        onDismiss = onDismiss,
        confirmLabel = "Save",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            if (title.isNotBlank() && amt > 0.0) {
                onSave(
                    RecurringItemEntity(
                        id = existing?.id ?: 0L,
                        title = title.trim(),
                        type = type,
                        amount = amt,
                        category = category.ifBlank { "Bills & Utilities" },
                        accountId = accountId,
                        dayOfMonth = (dayOfMonth.toIntOrNull() ?: 1).coerceIn(1, 28),
                        isActive = existing?.isActive ?: true,
                        lastLoggedMonthKey = existing?.lastLoggedMonthKey ?: "",
                        notes = note.trim()
                    )
                )
            }
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { onDelete(existing.id) } } else null
    ) {
        Text("Type", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("BILL", "EMI", "SIP", "RD", "INCOME")) { t ->
                FilterChip(
                    selected = type == t,
                    onClick = {
                        type = t
                        if (!categoryManuallySet) {
                            category = when (t) {
                                "EMI" -> "EMI & Loans"
                                "SIP", "RD" -> "Investment"
                                "INCOME" -> "Salary"
                                else -> "Bills & Utilities"
                            }
                        }
                    },
                    label = { Text(t) }
                )
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { raw ->
                title = raw
                if (!categoryManuallySet) {
                    FinanceCalculators.autoCategorizeTransaction(raw, isExpense = type != "INCOME")?.let { cat ->
                        category = cat
                    }
                }
            },
            label = { Text("Title (e.g. Electricity, Home Loan EMI, SBI RD)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1.3f)
            )
            OutlinedTextField(
                value = dayOfMonth,
                onValueChange = { dayOfMonth = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text("Due Day (1-28)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        // Category selector row with colorful icon badge
        Surface(
            onClick = { showCategorySheet = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CategoryIconBadge(categoryName = category, isIncome = type == "INCOME", size = 34.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(category, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                }
                Icon(Icons.Rounded.GridView, contentDescription = "Pick category", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (accounts.isNotEmpty()) {
            Text("Linked Bank / App Wallet", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(accounts) { acc ->
                    FilterChip(
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id },
                        leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                        label = { Text("${acc.bankCode} • ${acc.accountLabel}") }
                    )
                }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Notes (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showCategorySheet) {
        CategoryPickerBottomSheet(
            isExpense = type != "INCOME",
            selectedCategory = category,
            customCategories = customCategories,
            onSelectCategory = {
                category = it
                categoryManuallySet = true
            },
            onAddCustomCategory = onAddCustomCategory,
            onDismiss = { showCategorySheet = false }
        )
    }
}

/**
 * Charts Dialog matching the attached Day-to-Day Expenses Charts screenshot:
 * All-time / Monthly stepper + Income (Credit) | Expense (Debit) toggle + Category Donut + Breakdown list.
 */
@Composable
fun ExpenseChartsDialog(
    transactions: List<TransactionEntity>,
    initialYear: Int,
    initialMonth: Int,
    masked: Boolean,
    onDismiss: () -> Unit
) {
    var isAllTime by remember { mutableStateOf(false) }
    var chartYear by remember { mutableIntStateOf(initialYear) }
    var chartMonth by remember { mutableIntStateOf(initialMonth) } // 0..11
    var showExpense by remember { mutableStateOf(true) }

    val periodTxs = remember(transactions, isAllTime, chartYear, chartMonth) {
        if (isAllTime) transactions
        else transactions.filter {
            val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            c.get(Calendar.YEAR) == chartYear && c.get(Calendar.MONTH) == chartMonth
        }
    }
    val typeFiltered = remember(periodTxs, showExpense) {
        val target = if (showExpense) "EXPENSE" else "INCOME"
        periodTxs.filter { it.type == target }
    }
    val slices = remember(typeFiltered) {
        typeFiltered.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
    }
    val total = slices.sumOf { it.second }

    FullBoxThemedDialog(
        title = "Expense & Income Charts",
        subtitle = "Category breakdown for monthly or all-time entries",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = !isAllTime, onClick = { isAllTime = false }, label = { Text("Monthly") })
                FilterChip(selected = isAllTime, onClick = { isAllTime = true }, label = { Text("All Time") })
            }
            if (!isAllTime) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val c = Calendar.getInstance().apply { set(chartYear, chartMonth, 1); add(Calendar.MONTH, -1) }
                        chartYear = c.get(Calendar.YEAR); chartMonth = c.get(Calendar.MONTH)
                    }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month") }
                    Text(
                        FinanceCalculators.formatMonthYear(chartYear, chartMonth + 1),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = {
                        val c = Calendar.getInstance().apply { set(chartYear, chartMonth, 1); add(Calendar.MONTH, 1) }
                        chartYear = c.get(Calendar.YEAR); chartMonth = c.get(Calendar.MONTH)
                    }) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month") }
                }
            }
        }

        // Segmented Income (Credit) | Expense (Debit) toggle matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(if (!showExpense) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { showExpense = false }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (!showExpense) "✓ Income (Credit)" else "Income (Credit)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (!showExpense) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(if (showExpense) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { showExpense = true }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (showExpense) "✓ Expense (Debit)" else "Expense (Debit)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (showExpense) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (slices.isEmpty()) {
            EmptyVaultState(
                icon = Icons.Rounded.PieChart,
                title = "No Data Available",
                subtitle = "No ${if (showExpense) "expenses" else "income entries"} recorded for this period."
            )
        } else {
            CategoryDonutChart(slices = slices, privacyMasked = masked)
            HorizontalDivider()
            slices.forEach { (cat, amt) ->
                val pct = if (total > 0.0) (amt / total * 100.0) else 0.0
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryIconBadge(categoryName = cat, isIncome = !showExpense, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cat, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("%.1f%%".format(pct), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        FinanceCalculators.formatInr(amt, masked, showDecimals = true),
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (showExpense) LossRed else GainGreen
                    )
                }
            }
        }
    }
}

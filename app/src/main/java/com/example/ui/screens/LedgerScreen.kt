package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BankAccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private enum class LedgerViewMode(val label: String) {
    DAILY("Daily"),
    CALENDAR("Calendar"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly C/F")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LedgerScreen(
    viewModel: DhanVaultViewModel,
    onOpenAddTransaction: () -> Unit,
    showAddSheetExternal: Boolean,
    onDismissAddSheetExternal: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val investments by viewModel.investments.collectAsStateWithLifecycle()
    val cryptoHoldings by viewModel.cryptoHoldings.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val recurringItems by viewModel.recurringItems.collectAsStateWithLifecycle()
    val salaryEntries by viewModel.salaryEntries.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val isDecoy by viewModel.isDecoyMode.collectAsStateWithLifecycle()

    val masked = prefs.isPrivacyMasked
    var viewMode by remember { mutableStateOf(LedgerViewMode.DAILY) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var viewingReceipt by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showCsvImportDialog by remember { mutableStateOf(false) }
    var showSelfTransferDialog by remember { mutableStateOf(false) }
    var selectedCalendarDay by remember { mutableStateOf<String?>(null) }

    // Net Worth, All Balance Tracking & Interest Earned Metrics
    val pureBankTotal = remember(bankAccounts) {
        bankAccounts.filter { it.accountType == "SAVINGS" || it.accountType == "CURRENT" }.sumOf { it.balance }
    }
    val appWalletTotal = remember(bankAccounts) {
        bankAccounts.filter { it.accountType == "APP_WALLET" }.sumOf { it.balance }
    }
    val cashTotal = remember(bankAccounts) {
        bankAccounts.filter { it.accountType == "CASH" }.sumOf { it.balance }
    }
    val bankTotal = pureBankTotal + appWalletTotal + cashTotal
    val creditDebt = remember(bankAccounts) {
        bankAccounts.filter { it.accountType == "CREDIT_CARD" }.sumOf { it.balance.coerceAtLeast(0.0) }
    }
    val loansDebt = remember(loans) {
        loans.sumOf { it.outstandingPrincipal.coerceAtLeast(0.0) }
    }
    val totalDebt = creditDebt + loansDebt
    val invTotal = remember(investments) { investments.sumOf { FinanceCalculators.investmentEffectiveValue(it) } }
    val cryptoTotal = remember(cryptoHoldings) {
        cryptoHoldings.sumOf { h ->
            val p = if (h.currentPriceInr > 0.0) h.currentPriceInr else h.avgBuyPriceInr
            h.quantity * p
        }
    }
    val savingsAnnualInterest = remember(bankAccounts) {
        bankAccounts.filter { it.accountType == "SAVINGS" }.sumOf {
            FinanceCalculators.calculateProgressiveInterest(it.balance, it.interestSlabsSpec).annualInterest
        }
    }
    val fdInterestEarned = remember(investments) {
        investments.filter {
            it.assetClass == "FD" || it.assetClass == "RD" || it.assetClass == "BOND" || FinanceCalculators.isGovtScheme(it.assetClass)
        }.sumOf {
            (FinanceCalculators.investmentEffectiveValue(it) - it.investedAmount).coerceAtLeast(0.0)
        }
    }
    val loggedInterestIncome = remember(transactions) {
        transactions.filter { it.type == "INCOME" && it.category.contains("interest", ignoreCase = true) }.sumOf { it.amount }
    }
    val totalInterestEarned = fdInterestEarned + loggedInterestIncome
    val netWorth = (bankTotal + invTotal + cryptoTotal) - totalDebt

    val curMonthKey = remember { FinanceCalculators.currentMonthKey() }
    val dueSoonBills = remember(recurringItems, curMonthKey) {
        recurringItems.filter {
            it.isActive &&
                it.lastLoggedMonthKey != curMonthKey &&
                FinanceCalculators.daysUntilDayOfMonth(it.dayOfMonth) <= 5
        }.sortedBy { FinanceCalculators.daysUntilDayOfMonth(it.dayOfMonth) }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) viewModel.exportCsvToUri(uri, onlyExpenses = false) }
    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> if (uri != null) viewModel.exportPdfToUri(uri, onlyExpenses = false) }

    val nowCal = remember { Calendar.getInstance() }
    val curYear = nowCal.get(Calendar.YEAR)
    val curMonth = nowCal.get(Calendar.MONTH)

    val currentMonthTxs = remember(transactions, curYear, curMonth) {
        transactions.filter {
            val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth
        }
    }
    val monthIncome = currentMonthTxs.filter { it.type == "INCOME" }.sumOf { it.amount }
    val monthExpense = currentMonthTxs.filter { it.type == "EXPENSE" }.sumOf { it.amount }

    // Category breakdown for donut chart
    val categorySlices = remember(currentMonthTxs) {
        currentMonthTxs.filter { it.type == "EXPENSE" }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    // 4-month Income vs Expense bars
    val monthlyBars = remember(transactions) {
        val fmt = SimpleDateFormat("MMM", Locale.US)
        (3 downTo 0).map { offset ->
            val c = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
            val y = c.get(Calendar.YEAR)
            val m = c.get(Calendar.MONTH)
            val list = transactions.filter {
                val tc = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                tc.get(Calendar.YEAR) == y && tc.get(Calendar.MONTH) == m
            }
            Triple(
                fmt.format(c.time),
                list.filter { it.type == "INCOME" }.sumOf { it.amount },
                list.filter { it.type == "EXPENSE" }.sumOf { it.amount }
            )
        }
    }

    // Carry-Forward (C/F) running closing balances by month
    val monthlyCfRows = remember(transactions) {
        val grouped = transactions.groupBy {
            val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            c.get(Calendar.YEAR) to (c.get(Calendar.MONTH) + 1)
        }.toSortedMap(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })

        var runningCf = 0.0
        val rows = mutableListOf<MonthCfRow>()
        for ((ym, list) in grouped) {
            val inc = list.filter { it.type == "INCOME" }.sumOf { it.amount }
            val exp = list.filter { it.type == "EXPENSE" }.sumOf { it.amount }
            val opening = runningCf
            runningCf += (inc - exp)
            rows.add(MonthCfRow(ym.first, ym.second, opening, inc, exp, runningCf))
        }
        rows.reversed()
    }

    val accountLookup = remember(bankAccounts) { bankAccounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
    ) {
        if (isDecoy) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(
                            "Clean Secondary Profile Active",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Net Worth & Cash Flow Hero Card (Full Overview Restored + Ambient Depth Glow)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.80f),
                                    Color(0xFF071B18)
                                )
                            )
                        )
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                                    center = Offset(size.width * 0.88f, size.height * 0.12f),
                                    radius = size.width * 0.52f
                                ),
                                radius = size.width * 0.52f,
                                center = Offset(size.width * 0.88f, size.height * 0.12f)
                            )
                        }
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "NET WORTH • ${prefs.activeProfile.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.84f)
                                )
                                if (totalDebt > 0.0) {
                                    Surface(
                                        color = Color(0xFF7F1D1D).copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "Debt -${FinanceCalculators.compactInr(totalDebt, masked)}",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFFECACA),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = FinanceCalculators.formatInr(netWorth, masked),
                                style = MaterialTheme.typography.displaySmall.merge(TabularNumberStyle),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HeroMetricChip(
                                label = "Banks",
                                value = FinanceCalculators.compactInr(pureBankTotal, masked),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricChip(
                                label = "App Wallets",
                                value = FinanceCalculators.compactInr(appWalletTotal, masked),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricChip(
                                label = "FD & Inv",
                                value = FinanceCalculators.compactInr(invTotal, masked),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricChip(
                                label = "Crypto",
                                value = FinanceCalculators.compactInr(cryptoTotal, masked),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Interest Earned & Savings highlight strip
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Interest Earned (FD + Logged)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        FinanceCalculators.formatInr(totalInterestEarned, masked),
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                        color = Color(0xFF86EFAC),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Est. Bank Interest/yr", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        FinanceCalculators.formatInr(savingsAnnualInterest, masked),
                                        style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(16.dp))
                                Text(
                                    "In: ${FinanceCalculators.formatInr(monthIncome, masked)}",
                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                    color = Color.White
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                                Text(
                                    "Out: ${FinanceCalculators.formatInr(monthExpense, masked)}",
                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Upcoming Bills / EMIs / SIPs Due Within 5 Days
        if (dueSoonBills.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                            Text("Bills Due Soon (${dueSoonBills.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        dueSoonBills.take(3).forEach { bill ->
                            val days = FinanceCalculators.daysUntilDayOfMonth(bill.dayOfMonth)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bill.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${if (days == 0) "Due Today" else "In ${days}d"} • ${FinanceCalculators.formatInr(bill.amount, masked)}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.logRecurringItemNow(bill) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Log Now", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Strip (Add, CSV Import/Export, PDF Export, Budget)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpenAddTransaction,
                        modifier = Modifier.weight(1f).testTag("quick_add_tx_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Log Entry", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showSelfTransferDialog = true },
                        modifier = Modifier.weight(1f).testTag("home_self_transfer_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Transfer", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showCsvImportDialog = true },
                        modifier = Modifier.testTag("csv_import_btn"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Import CSV", modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = { showBudgetDialog = true },
                        modifier = Modifier.testTag("budget_btn"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.TrackChanges, contentDescription = "Set category budgets", modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            runCatching { exportCsvLauncher.launch("WealthManager_Ledger_$stamp.csv") }
                                .onFailure { viewModel.showMessage("CSV export unavailable.") }
                        },
                        modifier = Modifier.weight(1f).testTag("home_export_csv_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export CSV", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            runCatching { exportPdfLauncher.launch("WealthManager_Report_$stamp.pdf") }
                                .onFailure { viewModel.showMessage("PDF export unavailable.") }
                        },
                        modifier = Modifier.weight(1f).testTag("home_export_pdf_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export PDF", maxLines = 1)
                    }
                }
            }
        }

        // #10 Cashflow Forecast (Next 30 / 90 Days)
        item {
            CashflowForecastCard(
                bankAccounts = bankAccounts,
                salaryEntries = salaryEntries,
                loans = loans,
                recurringItems = recurringItems,
                subscriptions = subscriptions,
                masked = masked
            )
        }

        // 5 Ledger Views Selector (Clean Tab Form)
        item {
            CleanTabStrip(
                tabs = LedgerViewMode.entries.map { it.label },
                selectedIndex = LedgerViewMode.entries.indexOf(viewMode).coerceAtLeast(0),
                onSelect = { viewMode = LedgerViewMode.entries[it] },
                scrollable = true
            )
        }

        // Monthly Budget Progress Caps (Overall + Category limits with visual progress)
        if (budgets.isNotEmpty()) {
            item {
                val nowCal = remember { Calendar.getInstance() }
                val budgetSnap = remember(transactions, budgets) {
                    FinanceCalculators.computeMonthlyBudgetSnapshot(
                        transactions = transactions,
                        budgets = budgets,
                        year = nowCal.get(Calendar.YEAR),
                        month = nowCal.get(Calendar.MONTH)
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
                            Column {
                                Text("Monthly Budgets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (budgetSnap.effectiveOverallLimit > 0.0) {
                                    Text(
                                        text = "${FinanceCalculators.compactInr(budgetSnap.totalSpent, masked)} of ${FinanceCalculators.compactInr(budgetSnap.effectiveOverallLimit, masked)} used",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { showBudgetDialog = true }) { Text("Manage") }
                        }

                        if (budgetSnap.effectiveOverallLimit > 0.0) {
                            val ovColor = budgetStatusColor(budgetSnap.overallStatus)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = if (budgetSnap.explicitOverallLimit != null) "Overall Monthly Limit" else "Combined Limits",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${budgetSnap.overallPercentUsed.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = ovColor
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { budgetSnap.overallProgressRatio },
                                    modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                                    color = ovColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }

                        if (budgetSnap.categoryItems.isNotEmpty()) {
                            BudgetComparisonBarChart(
                                items = budgetSnap.categoryItems,
                                privacyMasked = masked
                            )
                        }
                    }
                }
            }
        }

        // Visual Analytics Card when there are transactions
        if (categorySlices.isNotEmpty() || transactions.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Spending & Cash-Flow Analytics", style = MaterialTheme.typography.titleMedium)
                        if (categorySlices.isNotEmpty()) {
                            CategoryDonutChart(slices = categorySlices, privacyMasked = masked)
                        }
                        IncomeExpenseBarChart(bars = monthlyBars)
                    }
                }
            }
        }

        // Dynamic Ledger View Content
        when (viewMode) {
            LedgerViewMode.CALENDAR -> {
                item {
                    CalendarLedgerCard(
                        transactions = currentMonthTxs,
                        year = curYear,
                        monthZeroBased = curMonth,
                        masked = masked,
                        selectedDayKey = selectedCalendarDay,
                        onSelectDay = { selectedCalendarDay = if (selectedCalendarDay == it) null else it }
                    )
                }
                val filteredDayTxs = if (selectedCalendarDay != null) {
                    currentMonthTxs.filter { FinanceCalculators.dayKey(it.dateMillis) == selectedCalendarDay }
                } else currentMonthTxs
                items(filteredDayTxs, key = { it.id }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        accountName = accountLookup[tx.accountId]?.bankName,
                        masked = masked,
                        onClick = { editingTx = tx },
                        onViewReceipt = { path -> viewingReceipt = path to tx.merchantOrNote }
                    )
                }
            }
            LedgerViewMode.WEEKLY -> {
                val weeklyGroups = transactions.groupBy {
                    val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                    "Week ${c.get(Calendar.WEEK_OF_YEAR)}, ${c.get(Calendar.YEAR)}"
                }
                if (weeklyGroups.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.CalendarViewWeek,
                            title = "No Weekly Ledger Entries Yet",
                            subtitle = "Log your daily income, expenses, or bank transfers to view weekly cash flow.",
                            actionLabel = "Add First Entry",
                            onAction = onOpenAddTransaction
                        )
                    }
                } else {
                    items(weeklyGroups.entries.toList()) { (weekLabel, list) ->
                        val inc = list.filter { it.type == "INCOME" }.sumOf { it.amount }
                        val exp = list.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                        SummaryPeriodCard(weekLabel, inc, exp, list.size, masked)
                    }
                }
            }
            LedgerViewMode.MONTHLY, LedgerViewMode.YEARLY -> {
                if (monthlyCfRows.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "Carry-Forward Ledger Ready",
                            subtitle = "Closing balances automatically carry forward (C/F) across months and years.",
                            actionLabel = "Log First Transaction",
                            onAction = onOpenAddTransaction
                        )
                    }
                } else {
                    items(monthlyCfRows) { row ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        FinanceCalculators.formatMonthYear(row.year, row.month),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    StatusPill(
                                        text = "C/F ${FinanceCalculators.compactInr(row.closingCf, masked)}",
                                        color = if (row.closingCf >= 0) GainGreen else LossRed
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Open: ${FinanceCalculators.compactInr(row.openingCf, masked)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("+${FinanceCalculators.compactInr(row.income, masked)}", style = MaterialTheme.typography.labelMedium, color = GainGreen)
                                    Text("-${FinanceCalculators.compactInr(row.expense, masked)}", style = MaterialTheme.typography.labelMedium, color = LossRed)
                                }
                            }
                        }
                    }
                }
            }
            LedgerViewMode.DAILY -> {
                if (transactions.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "Start Your Money Ledger",
                            subtitle = "Track daily expenses, income, and bank transfers with compressed receipt screenshots and smart auto-suggestions.",
                            actionLabel = "Add Transaction",
                            onAction = onOpenAddTransaction
                        )
                    }
                } else {
                    items(transactions, key = { it.id }) { tx ->
                        TransactionRowCard(
                            tx = tx,
                            accountName = accountLookup[tx.accountId]?.bankName,
                            masked = masked,
                            onClick = { editingTx = tx },
                            onViewReceipt = { path -> viewingReceipt = path to tx.merchantOrNote }
                        )
                    }
                }
            }
        }
    }

    if (showAddSheetExternal || editingTx != null) {
        AddEditTransactionDialog(
            existing = editingTx,
            accounts = bankAccounts,
            pastTransactions = transactions.filter { it.dateMillis >= prefs.suggestionClearedAtMillis },
            enableSuggestions = prefs.enableAutoSuggestions,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            viewModel = viewModel,
            onDismiss = {
                editingTx = null
                onDismissAddSheetExternal()
            }
        )
    }

    if (showBudgetDialog) {
        val customCategories = remember(prefs.customCategoriesCsv) {
            CategoryCatalog.parseCustomCategories(prefs.customCategoriesCsv)
        }
        BudgetLimitDialog(
            existingBudgets = budgets,
            customCategories = customCategories,
            transactions = transactions,
            onSave = { cat, lim -> viewModel.saveBudget(cat, lim) },
            onDelete = { viewModel.deleteBudget(it) },
            onDismiss = { showBudgetDialog = false }
        )
    }

    if (showCsvImportDialog) {
        CsvImportDialog(
            accounts = bankAccounts,
            onImport = { uri, accId, dCol, descCol, debCol, credCol ->
                viewModel.importCsvFromUri(uri, accId, dCol, descCol, debCol, credCol)
                showCsvImportDialog = false
            },
            onDismiss = { showCsvImportDialog = false }
        )
    }

    if (showSelfTransferDialog) {
        SelfTransferDialog(
            accounts = bankAccounts,
            onDismiss = { showSelfTransferDialog = false },
            onConfirmTransfer = { fromId, toId, amt, isAtm, note ->
                viewModel.performSelfTransfer(fromId, toId, amt, isAtm, note)
            }
        )
    }

    viewingReceipt?.let { (path, title) ->
        AttachmentViewerDialog(
            imagePath = path,
            title = title.ifBlank { "Receipt Attachment" },
            onDismiss = { viewingReceipt = null }
        )
    }
}

private data class MonthCfRow(
    val year: Int,
    val month: Int,
    val openingCf: Double,
    val income: Double,
    val expense: Double,
    val closingCf: Double
)

@Composable
private fun HeroMetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.80f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SummaryPeriodCard(title: String, inc: Double, exp: Double, count: Int, masked: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text("$count transactions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("+${FinanceCalculators.formatInr(inc, masked)}", style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle), color = GainGreen)
                Text("-${FinanceCalculators.formatInr(exp, masked)}", style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle), color = LossRed)
            }
        }
    }
}

@Composable
private fun CalendarLedgerCard(
    transactions: List<TransactionEntity>,
    year: Int,
    monthZeroBased: Int,
    masked: Boolean,
    selectedDayKey: String?,
    onSelectDay: (String) -> Unit
) {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val startDayOffset = cal.get(Calendar.DAY_OF_WEEK) - 1 // Sun = 0
    val dayTotals = remember(transactions) {
        transactions.groupBy { FinanceCalculators.dayKey(it.dateMillis) }.mapValues { (_, list) ->
            list.filter { it.type == "INCOME" }.sumOf { it.amount } to
                list.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                FinanceCalculators.formatMonthYear(year, monthZeroBased + 1),
                style = MaterialTheme.typography.titleMedium
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                    Text(d, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                }
            }
            val totalCells = startDayOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0 until 7) {
                        val dayNum = r * 7 + c - startDayOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val key = "%04d-%02d-%02d".format(year, monthZeroBased + 1, dayNum)
                            val (inc, exp) = dayTotals[key] ?: (0.0 to 0.0)
                            val isSelected = selectedDayKey == key
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    .clickable { onSelectDay(key) }
                                    .padding(vertical = 6.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("$dayNum", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                if (inc > 0) Text(if (masked) "+" else "+${(inc / 1000).toInt()}k", style = MaterialTheme.typography.labelSmall, color = GainGreen, maxLines = 1)
                                if (exp > 0) Text(if (masked) "-" else "-${(exp / 1000).toInt()}k", style = MaterialTheme.typography.labelSmall, color = LossRed, maxLines = 1)
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionRowCard(
    tx: TransactionEntity,
    accountName: String?,
    masked: Boolean,
    onClick: () -> Unit,
    onViewReceipt: (String) -> Unit
) {
    val amountColor = when (tx.type) {
        "INCOME" -> GainGreen
        "TRANSFER" -> InfoIndigo
        else -> LossRed
    }
    val prefix = when (tx.type) {
        "INCOME" -> "+"
        "TRANSFER" -> "⇄ "
        else -> "-"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryIconBadge(
                categoryName = if (tx.type == "TRANSFER") "Transfer" else tx.category,
                isIncome = tx.type == "INCOME",
                size = 42.dp
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.merchantOrNote.ifBlank { tx.category },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(tx.category)
                        if (!accountName.isNullOrBlank()) append(" • $accountName")
                        append(" • ${FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$prefix${FinanceCalculators.formatInr(tx.amount, masked)}",
                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                    color = amountColor,
                    fontWeight = FontWeight.Bold
                )
                if (!tx.receiptPath.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { onViewReceipt(tx.receiptPath) }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = "View receipt", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Receipt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddEditTransactionDialog(
    existing: TransactionEntity?,
    accounts: List<BankAccountEntity>,
    pastTransactions: List<TransactionEntity>,
    enableSuggestions: Boolean,
    defaultProfile: String,
    defaultMember: String,
    viewModel: DhanVaultViewModel,
    onDismiss: () -> Unit,
    preselectedAccountId: Long? = null
) {
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val visibleExpenseCategories by viewModel.visibleExpenseCategories.collectAsStateWithLifecycle()
    val customCategories = remember(prefs.customCategoriesCsv, visibleExpenseCategories) {
        (CategoryCatalog.parseCustomCategories(prefs.customCategoriesCsv) + visibleExpenseCategories).distinct()
    }
    var type by remember { mutableStateOf(existing?.type ?: "EXPENSE") }
    var amountText by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var merchant by remember { mutableStateOf(existing?.merchantOrNote ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Food & Dining") }
    var categoryManuallyPicked by remember { mutableStateOf(existing != null) }
    var autoCategorized by remember { mutableStateOf(false) }
    var accountId by remember { mutableLongStateOf(existing?.accountId ?: preselectedAccountId ?: (accounts.firstOrNull()?.id ?: 0L)) }
    var toAccountId by remember { mutableLongStateOf(existing?.toAccountId ?: (accounts.getOrNull(1)?.id ?: 0L)) }
    var receiptPath by remember { mutableStateOf(existing?.receiptPath) }
    var profileTag by remember { mutableStateOf(existing?.profileTag ?: defaultProfile) }
    var familyMember by remember { mutableStateOf(existing?.familyMember ?: defaultMember) }
    var tagsText by remember { mutableStateOf(existing?.tags ?: "") }
    var reimbursementStatus by remember { mutableStateOf(existing?.reimbursementStatus ?: "NONE") }
    var pendingDuplicateTx by remember { mutableStateOf<Pair<TransactionEntity, List<TransactionEntity>>?>(null) }
    var showCategorySheet by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = viewModel.compressAttachment(uri, "receipt")
                if (saved != null) {
                    receiptPath = saved
                    viewModel.showMessage("Receipt screenshot compressed & attached.")
                }
            }
        }
    }

    // Smart Auto-Suggestions filtered by active type (Credit / Debit / Transfer)
    val typedPastTransactions = remember(pastTransactions, type) {
        pastTransactions.filter { it.type == type && it.merchantOrNote.isNotBlank() }
    }

    val frequentChips = remember(typedPastTransactions, enableSuggestions) {
        if (!enableSuggestions) emptyList()
        else typedPastTransactions
            .groupBy { it.merchantOrNote.trim().lowercase() }
            .entries.sortedByDescending { it.value.size }
            .take(5)
            .map { it.value.first() }
    }

    val matchingSuggestions = remember(merchant, typedPastTransactions, enableSuggestions) {
        val q = merchant.trim()
        if (!enableSuggestions || q.isEmpty()) emptyList()
        else {
            val grouped = typedPastTransactions
                .filter {
                    it.merchantOrNote.contains(q, ignoreCase = true) ||
                        it.category.contains(q, ignoreCase = true)
                }
                .groupBy { it.merchantOrNote.trim().lowercase() }
                .values
                .map { group ->
                    val latest = group.maxByOrNull { it.dateMillis } ?: group.first()
                    latest to group.size
                }
            grouped.sortedWith(
                compareByDescending<Pair<TransactionEntity, Int>> {
                    it.first.merchantOrNote.trim().startsWith(q, ignoreCase = true)
                }.thenByDescending { it.first.dateMillis }
            ).take(6)
        }
    }

    val categories = if (type == "INCOME") FinanceCalculators.incomeCategories else visibleExpenseCategories

    val txTypes = listOf("EXPENSE", "INCOME", "TRANSFER")
    val txLabels = listOf("Expense", "Income", "Transfer")

    FullBoxThemedDialog(
        title = if (existing == null) "Log Transaction" else "Edit Transaction",
        subtitle = "Auto-updates linked bank balance & compresses receipt screenshots",
        onDismiss = onDismiss,
        confirmLabel = "Save Entry",
        confirmTestTag = "save_tx_btn",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            if (amt <= 0.0) {
                viewModel.showMessage("Enter a valid amount.")
                return@FullBoxThemedDialog
            }
            val resolvedCat = if (type == "TRANSFER") "Transfer" else category
            val nowTs = existing?.dateMillis ?: System.currentTimeMillis()
            val candidate = TransactionEntity(
                id = existing?.id ?: 0,
                type = type,
                amount = amt,
                category = resolvedCat,
                merchantOrNote = merchant.ifBlank { resolvedCat },
                dateMillis = nowTs,
                accountId = accountId,
                toAccountId = if (type == "TRANSFER") toAccountId else 0L,
                receiptPath = receiptPath,
                profileTag = profileTag,
                familyMember = familyMember,
                tripName = existing?.tripName ?: "",
                tags = com.example.domain.HouseholdPlanningEngine.normalizeTagsInput(tagsText),
                reimbursementStatus = if (type == "EXPENSE") reimbursementStatus else "NONE"
            )
            if (existing == null && type == "EXPENSE") {
                val dups = com.example.domain.HouseholdPlanningEngine.findPotentialDuplicates(
                    transactions = pastTransactions,
                    amount = amt,
                    category = resolvedCat,
                    dateMillis = nowTs
                )
                if (dups.isNotEmpty()) {
                    pendingDuplicateTx = candidate to dups
                    return@FullBoxThemedDialog
                }
            }
            viewModel.saveTransaction(candidate, isEdit = existing != null)
            onDismiss()
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) {
            {
                viewModel.deleteTransaction(existing)
                onDismiss()
            }
        } else null
    ) {
        CleanTabStrip(
            tabs = txLabels,
            selectedIndex = txTypes.indexOf(type).coerceAtLeast(0),
            onSelect = { idx ->
                val t = txTypes[idx]
                type = t
                category = if (t == "INCOME") "Salary" else if (t == "TRANSFER") "Transfer" else "Food & Dining"
            },
            scrollable = false
        )

        if (frequentChips.isNotEmpty() && existing == null) {
            Text("Frequent Quick-Tap", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(frequentChips) { sample ->
                    AssistChip(
                        onClick = {
                            merchant = sample.merchantOrNote
                            category = sample.category
                            amountText = sample.amount.toString()
                            if (sample.accountId > 0) accountId = sample.accountId
                        },
                        label = { Text("${sample.merchantOrNote} (${FinanceCalculators.compactInr(sample.amount)})") }
                    )
                }
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
        )

        OutlinedTextField(
            value = merchant,
            onValueChange = { raw ->
                val formatted = FinanceCalculators.capitalizeAfterSpaces(raw)
                merchant = formatted
                if (type != "TRANSFER" && !categoryManuallyPicked) {
                    val predicted = FinanceCalculators.autoCategorizeTransaction(
                        description = formatted,
                        isExpense = type != "INCOME",
                        pastTransactions = pastTransactions
                    )
                    if (predicted != null) {
                        category = predicted
                        autoCategorized = true
                    }
                }
            },
            label = { Text("Merchant / Note (Auto-Categorizes)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("tx_note_input")
        )

        if (matchingSuggestions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (type == "INCOME") "Previous Credit Entries" else if (type == "EXPENSE") "Previous Debit Entries" else "Previous Transfers",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    matchingSuggestions.forEach { (sug, count) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    merchant = sug.merchantOrNote
                                    category = sug.category
                                    amountText = if (sug.amount % 1.0 == 0.0) sug.amount.toLong().toString() else sug.amount.toString()
                                    if (sug.accountId > 0) accountId = sug.accountId
                                }
                                .testTag("tx_autofill_row_${sug.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CategoryIconBadge(
                                    categoryName = sug.category,
                                    isIncome = type == "INCOME",
                                    size = 32.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sug.merchantOrNote,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${sug.category}${if (count > 1) " • $count entries" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = FinanceCalculators.formatInr(sug.amount, false),
                                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = if (type == "INCOME") GainGreen else LossRed
                                )
                            }
                        }
                    }
                }
            }
        }

        if (type != "TRANSFER") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    if (autoCategorized) {
                        StatusPill("Auto", GainGreen)
                    }
                }
                TextButton(onClick = { showCategorySheet = true }) {
                    Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("All Icons")
                }
            }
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
                    Text(category, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Pick category")
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = category.equals(cat, ignoreCase = true),
                        onClick = {
                            category = cat
                            categoryManuallyPicked = true
                            autoCategorized = false
                        },
                        label = { Text(cat) }
                    )
                }
            }
        }

        if (accounts.isNotEmpty()) {
            Text(if (type == "TRANSFER") "From Account" else "Payment Account", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(accounts) { acc ->
                    FilterChip(
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id },
                        leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                        label = { Text("${acc.bankCode} • ${acc.accountLabel}") }
                    )
                }
            }
            if (type == "TRANSFER" && accounts.size > 1) {
                Text("To Account", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(accounts.filter { it.id != accountId }) { acc ->
                        FilterChip(
                            selected = toAccountId == acc.id,
                            onClick = { toAccountId = acc.id },
                            leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                            label = { Text("${acc.bankCode} • ${acc.accountLabel}") }
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                runCatching {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }.onFailure { viewModel.showMessage("Image picker unavailable on this device.") }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("attach_receipt_btn"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (receiptPath == null) "Attach Receipt Screenshot (Compressed)" else "Receipt Attached ✓ (Replace)")
        }

        if (type == "EXPENSE") {
            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("#Tags (e.g. #OfficeClaim #MedicalClaim #GoaTrip)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tx_tags_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("NONE" to "Regular", "PENDING" to "Reimbursable (Pending)", "REIMBURSED" to "Reimbursed").forEach { (code, lbl) ->
                    FilterChip(
                        selected = reimbursementStatus == code,
                        onClick = { reimbursementStatus = code },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        Text("Profile", style = MaterialTheme.typography.labelLarge)
        val profileOpts = listOf("Personal", "Family", "Official")
        CleanTabStrip(
            tabs = profileOpts,
            selectedIndex = profileOpts.indexOf(profileTag).coerceAtLeast(0),
            onSelect = { profileTag = profileOpts[it] },
            scrollable = false
        )

        val memberOpts = remember(prefs.customFamilyMembersCsv) {
            FinanceCalculators.parseFamilyMembers(prefs.customFamilyMembersCsv, includeAll = false)
        }
        Text("Family Member (Wife / Husband / Other)", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(memberOpts) { m ->
                FilterChip(
                    selected = familyMember.equals(m, ignoreCase = true),
                    onClick = { familyMember = m },
                    label = { Text(m) }
                )
            }
        }
    }

    if (showCategorySheet) {
        CategoryPickerBottomSheet(
            isExpense = type != "INCOME",
            selectedCategory = category,
            customCategories = customCategories,
            onSelectCategory = {
                category = it
                categoryManuallyPicked = true
                autoCategorized = false
            },
            onAddCustomCategory = { viewModel.addCustomCategory(it) },
            onDismiss = { showCategorySheet = false }
        )
    }

    pendingDuplicateTx?.let { (candidate, dups) ->
        DuplicateExpenseGuardDialog(
            matchingTransactions = dups,
            amount = candidate.amount,
            category = candidate.category,
            masked = prefs.isPrivacyMasked,
            onLogAnyway = {
                viewModel.saveTransaction(candidate, isEdit = false)
                pendingDuplicateTx = null
                onDismiss()
            },
            onDismiss = { pendingDuplicateTx = null }
        )
    }
}

@Composable
internal fun CsvImportDialog(
    accounts: List<BankAccountEntity>,
    onImport: (android.net.Uri, Long, Int, Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var template by remember { mutableStateOf("SBI / Standard") }
    var selectedAccId by remember { mutableLongStateOf(accounts.firstOrNull()?.id ?: 0L) }
    var dateCol by remember { mutableStateOf("0") }
    var descCol by remember { mutableStateOf("1") }
    var debitCol by remember { mutableStateOf("2") }
    var creditCol by remember { mutableStateOf("3") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onImport(
                uri,
                selectedAccId,
                dateCol.toIntOrNull() ?: 0,
                descCol.toIntOrNull() ?: 1,
                debitCol.toIntOrNull() ?: 2,
                creditCol.toIntOrNull() ?: 3
            )
        }
    }

    FullBoxThemedDialog(
        title = "Universal CSV Statement Importer",
        subtitle = "Pick a bank preset or map columns • Duplicate entries are auto-skipped",
        onDismiss = onDismiss,
        confirmLabel = "Choose CSV File",
        onConfirm = {
            runCatching { launcher.launch(arrayOf("text/*", "application/csv", "*/*")) }
        }
    ) {
        val templates = listOf(
            "SBI / Standard" to listOf(0, 1, 2, 3),
            "HDFC Bank" to listOf(0, 1, 4, 5),
            "ICICI Bank" to listOf(2, 5, 6, 7),
            "Axis Bank" to listOf(0, 2, 3, 4)
        )
        Text("Bank Template", style = MaterialTheme.typography.labelLarge)
        CleanTabStrip(
            tabs = templates.map { it.first },
            selectedIndex = templates.indexOfFirst { it.first == template }.coerceAtLeast(0),
            onSelect = { idx ->
                val (name, cols) = templates[idx]
                template = name
                dateCol = cols[0].toString()
                descCol = cols[1].toString()
                debitCol = cols[2].toString()
                creditCol = cols[3].toString()
            },
            scrollable = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(dateCol, { dateCol = it.filter(Char::isDigit) }, label = { Text("Date#") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(descCol, { descCol = it.filter(Char::isDigit) }, label = { Text("Desc#") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(debitCol, { debitCol = it.filter(Char::isDigit) }, label = { Text("Dr#") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(creditCol, { creditCol = it.filter(Char::isDigit) }, label = { Text("Cr#") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        if (accounts.isNotEmpty()) {
            Text("Link to Bank Account", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(accounts) { acc ->
                    FilterChip(
                        selected = selectedAccId == acc.id,
                        onClick = { selectedAccId = acc.id },
                        leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                        label = { Text("${acc.bankCode} • ${acc.accountLabel}") }
                    )
                }
            }
        }
    }
}

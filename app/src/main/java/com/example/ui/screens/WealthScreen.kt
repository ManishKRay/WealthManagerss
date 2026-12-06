package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.local.*
import com.example.data.network.LiveMarketApi
import com.example.domain.AdvancedFinanceCalculators
import com.example.domain.FinanceCalculators
import com.example.domain.HealthAndDebtPlanner
import com.example.domain.IndianBanks
import com.example.ui.components.AttachmentViewerDialog
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.CryptoAddressImportExportDialog
import com.example.ui.components.CryptoLogoBadge
import com.example.ui.components.CryptoWalletLogoBadge
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.PortfolioStatementImportDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel
import java.util.concurrent.TimeUnit

private enum class WealthSection(val label: String) {
    OVERVIEW("Overview & Goals"),
    BANKS("Banks & Wallets"),
    PROPERTY("Property"),
    LOCKERS("Bank Lockers"),
    FD_BONDS("FD, RD & Govt PF"),
    STOCKS_MF("Stocks, MF & NPS"),
    GOLD_LENDING("Gold, SGB & Udhaar"),
    LOANS("Loans & Debt"),
    CRYPTO("Live Crypto")
}

@Composable
fun WealthScreen(
    viewModel: DhanVaultViewModel,
    onConfirmSensitiveAction: (reason: String, onConfirmed: () -> Unit) -> Unit = { _, action -> action() }
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val investments by viewModel.investments.collectAsStateWithLifecycle()
    val cryptoHoldings by viewModel.cryptoHoldings.collectAsStateWithLifecycle()
    val lendingEntries by viewModel.lendingEntries.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val financialGoals by viewModel.financialGoals.collectAsStateWithLifecycle()
    val insurancePolicies by viewModel.insurancePolicies.collectAsStateWithLifecycle()
    val recurringItems by viewModel.recurringItems.collectAsStateWithLifecycle()
    val netWorthSnapshots by viewModel.netWorthSnapshots.collectAsStateWithLifecycle()
    val capitalGainsDividends by viewModel.capitalGainsDividends.collectAsStateWithLifecycle()
    val bankLockers by viewModel.bankLockers.collectAsStateWithLifecycle()
    val properties by viewModel.properties.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingLivePrices.collectAsStateWithLifecycle()

    val masked = prefs.isPrivacyMasked
    var section by remember {
        mutableStateOf(
            runCatching { WealthSection.valueOf(prefs.lastWealthSection) }.getOrDefault(WealthSection.OVERVIEW)
        )
    }
    var cryptoByWallet by remember { mutableStateOf(true) }
    var showMissingNominees by remember { mutableStateOf(false) }

    LaunchedEffect(section) {
        if (prefs.lastWealthSection != section.name) {
            viewModel.setLastWealthSection(section.name)
        }
    }

    var editingBank by remember { mutableStateOf<BankAccountEntity?>(null) }
    var showAddBank by remember { mutableStateOf(false) }
    var initialBankDialogType by remember { mutableStateOf("SAVINGS") }
    var passbookAccount by remember { mutableStateOf<BankAccountEntity?>(null) }
    var quickAddAccountId by remember { mutableStateOf<Long?>(null) }
    var editingPassbookTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var showBullionRateDialog by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }
    var addInvestmentClass by remember { mutableStateOf<String?>(null) }
    var showPortfolioImport by remember { mutableStateOf(false) }
    var editingCrypto by remember { mutableStateOf<CryptoHoldingEntity?>(null) }
    var showAddCrypto by remember { mutableStateOf(false) }
    var showCryptoBulkDialog by remember { mutableStateOf(false) }
    var showAddLending by remember { mutableStateOf(false) }
    var showAddLoan by remember { mutableStateOf(false) }
    var editingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var payingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var showAddGoal by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<FinancialGoalEntity?>(null) }
    var toppingUpGoal by remember { mutableStateOf<FinancialGoalEntity?>(null) }
    var showManualSnapshotDialog by remember { mutableStateOf(false) }
    var payingCreditCard by remember { mutableStateOf<BankAccountEntity?>(null) }
    var showSelfTransferDialog by remember { mutableStateOf(false) }
    var pendingDossierMasked by remember { mutableStateOf(false) }
    var viewingLockerPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    val exportDossierPdfLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportWealthDossierPdf(uri, maskSensitive = pendingDossierMasked)
    }

    val wealthAudit = remember(bankAccounts, investments, cryptoHoldings, loans, lendingEntries, insurancePolicies, properties) {
        FinanceCalculators.computeWealthAuditSummary(
            bankAccounts = bankAccounts,
            investments = investments,
            cryptoHoldings = cryptoHoldings,
            loans = loans,
            lendingEntries = lendingEntries,
            insurancePolicies = insurancePolicies,
            properties = properties
        )
    }

    val healthReport = remember(bankAccounts, transactions, investments, cryptoHoldings, loans, lendingEntries, insurancePolicies) {
        HealthAndDebtPlanner.computeFinancialHealthReport(
            bankAccounts = bankAccounts,
            transactions = transactions,
            investments = investments,
            cryptoHoldings = cryptoHoldings,
            loans = loans,
            lendingEntries = lendingEntries,
            insurancePolicies = insurancePolicies
        )
    }

    val upcomingEvents = remember(bankAccounts, investments, insurancePolicies, loans, recurringItems) {
        AdvancedFinanceCalculators.buildUpcomingTimeline(
            bankAccounts = bankAccounts,
            investments = investments,
            insurancePolicies = insurancePolicies,
            loans = loans,
            recurringItems = recurringItems
        )
    }

    val fdBonds = remember(investments) {
        investments.filter {
            it.assetClass == "FD" || it.assetClass == "RD" || it.assetClass == "BOND" ||
                FinanceCalculators.isGovtScheme(it.assetClass)
        }
    }
    val stocksMfs = remember(investments) {
        investments.filter {
            it.assetClass == "STOCK" ||
                it.assetClass == "MUTUAL_FUND" ||
                it.assetClass == "NPS_TIER_1" ||
                it.assetClass == "NPS_TIER_2"
        }
    }
    val goldRealEstate = remember(investments) {
        investments.filter { it.assetClass == "GOLD_SILVER" || it.assetClass == "SGB" || it.assetClass == "REAL_ESTATE" }
    }

    LaunchedEffect(section, cryptoHoldings.size, stocksMfs.size, goldRealEstate.size) {
        if (!prefs.enableLiveApiSync || isSyncing) return@LaunchedEffect
        val now = System.currentTimeMillis()
        when (section) {
            WealthSection.CRYPTO -> {
                if (cryptoHoldings.isNotEmpty()) {
                    val needsSync = cryptoHoldings.any { it.currentPriceInr <= 0.0 || (now - it.lastSyncedMillis) > 10 * 60 * 1000L }
                    if (needsSync) viewModel.syncLiveCryptoPrices(silentIfEmpty = true)
                }
            }
            WealthSection.STOCKS_MF -> {
                val needsLive = stocksMfs.any {
                    (it.assetClass == "STOCK" || it.assetClass == "MUTUAL_FUND") && it.currentUnitPrice <= 0.0
                }
                if (needsLive) viewModel.syncMutualFundNavs(silentIfEmpty = true)
            }
            WealthSection.GOLD_LENDING -> {
                val bullionStale = prefs.gold24kPer10g <= 0.0 || (now - prefs.bullionUpdatedMillis) > 15 * 60 * 1000L
                val holdingNeedsPrice = goldRealEstate.any { it.assetClass == "GOLD_SILVER" && it.units > 0.0 && it.currentUnitPrice <= 0.0 }
                if (bullionStale || holdingNeedsPrice) {
                    viewModel.syncLiveBullionRates(silentIfEmpty = true)
                }
            }
            else -> Unit
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
    ) {
        // Wealth Hub Tabs (Clean Tab Form)
        item {
            CleanTabStrip(
                tabs = WealthSection.entries.map { it.label },
                selectedIndex = WealthSection.entries.indexOf(section).coerceAtLeast(0),
                onSelect = { section = WealthSection.entries[it] },
                scrollable = true
            )
        }

        when (section) {
            WealthSection.OVERVIEW -> {
                wealthOverviewAndGoalsItems(
                    audit = wealthAudit,
                    healthReport = healthReport,
                    goals = financialGoals,
                    snapshots = netWorthSnapshots,
                    upcomingEvents = upcomingEvents,
                    masked = masked,
                    showMissingNominees = showMissingNominees,
                    onToggleMissingNominees = { showMissingNominees = !showMissingNominees },
                    onExportFamilyDossier = { maskDoc ->
                        onConfirmSensitiveAction("Verify identity to export Family Wealth Dossier PDF") {
                            pendingDossierMasked = maskDoc
                            val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
                            runCatching { exportDossierPdfLauncher.launch("Family_Wealth_Dossier_$stamp.pdf") }
                                .onFailure { viewModel.showMessage("PDF picker unavailable.") }
                        }
                    },
                    onLogSnapshotNow = {
                        viewModel.saveNetWorthSnapshot(
                            monthKey = FinanceCalculators.currentMonthKey(),
                            totalAssets = wealthAudit.totalAssets,
                            totalLiabilities = wealthAudit.totalLiabilities,
                            banksTotal = wealthAudit.cashAndBanks,
                            investmentsTotal = wealthAudit.debtAndGovtSchemes + wealthAudit.equityAndNps + wealthAudit.goldAndSgb + wealthAudit.realEstate,
                            cryptoTotal = wealthAudit.crypto
                        )
                    },
                    onOpenManualSnapshot = { showManualSnapshotDialog = true },
                    onDeleteSnapshot = { viewModel.deleteNetWorthSnapshot(it) },
                    onAddGoal = { showAddGoal = true },
                    onEditGoal = { editingGoal = it },
                    onTopUpGoal = { toppingUpGoal = it },
                    lockersCount = bankLockers.size,
                    lockersAnnualRent = bankLockers.sumOf { it.annualRent },
                    onOpenLockers = { section = WealthSection.LOCKERS },
                    propertiesCount = properties.size,
                    propertiesTotalValue = properties.sumOf { if (it.currentMarketValue > 0.0) it.currentMarketValue else it.purchasePrice },
                    propertiesMonthlyRent = properties.sumOf { it.monthlyRentIncome },
                    onOpenProperties = { section = WealthSection.PROPERTY }
                )
            }

            WealthSection.PROPERTY -> {
                item {
                    PropertyPortfolioSection(
                        properties = properties,
                        masked = masked,
                        onSaveProperty = { viewModel.saveProperty(it) },
                        onDeleteProperty = { viewModel.deleteProperty(it) },
                        onLogRentIncome = { viewModel.logPropertyRentIncome(it) },
                        onLogTaxExpense = { viewModel.logPropertyTaxExpense(it) },
                        onCompressAttachment = { uri, prefix -> viewModel.compressAttachment(uri, prefix) },
                        onViewAttachment = { path, title -> viewingLockerPhoto = path to title },
                        onConfirmSensitiveAction = onConfirmSensitiveAction
                    )
                }
            }

            WealthSection.LOCKERS -> {
                item {
                    BankLockersSection(
                        lockers = bankLockers,
                        masked = masked,
                        onSaveLocker = { viewModel.saveBankLocker(it) },
                        onLogVisitToday = { viewModel.logBankLockerVisitToday(it) },
                        onDeleteLocker = { viewModel.deleteBankLocker(it) },
                        onCompressAttachment = { uri, prefix -> viewModel.compressAttachment(uri, prefix) },
                        onViewAttachment = { path, title -> viewingLockerPhoto = path to title },
                        onConfirmSensitiveAction = onConfirmSensitiveAction
                    )
                }
            }

            WealthSection.LOANS -> {
                item {
                    EmergencyRunwayAndDebtPlannerSection(
                        bankAccounts = bankAccounts,
                        investments = investments,
                        transactions = transactions,
                        loans = loans,
                        masked = masked
                    )
                }
                wealthLoansItems(
                    loans = loans,
                    bankAccounts = bankAccounts,
                    creditCardDebt = wealthAudit.creditCardDebt,
                    masked = masked,
                    onAddLoan = { showAddLoan = true },
                    onEditLoan = { editingLoan = it },
                    onRecordPayment = { payingLoan = it }
                )
            }

            WealthSection.BANKS -> {
                val pureBankBal = bankAccounts.filter { it.accountType == "SAVINGS" || it.accountType == "CURRENT" }.sumOf { it.balance }
                val appWalletBal = bankAccounts.filter { it.accountType == "APP_WALLET" }.sumOf { it.balance }
                val cashBal = bankAccounts.filter { it.accountType == "CASH" }.sumOf { it.balance }
                val totalLiquidBal = pureBankBal + appWalletBal + cashBal
                val totalAnnualBankInterest = bankAccounts.filter { it.accountType == "SAVINGS" }.sumOf {
                    FinanceCalculators.calculateProgressiveInterest(it.balance, it.interestSlabsSpec).annualInterest
                }
                val fdInterestEarned = fdBonds.sumOf {
                    (FinanceCalculators.investmentEffectiveValue(it) - it.investedAmount).coerceAtLeast(0.0)
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("All Liquid Balances (Banks + App Wallets + Cash)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.formatInr(totalLiquidBal, masked),
                                style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniBalanceTile("Banks", FinanceCalculators.compactInr(pureBankBal, masked), Modifier.weight(1f))
                                MiniBalanceTile("App Wallets", FinanceCalculators.compactInr(appWalletBal, masked), Modifier.weight(1f))
                                MiniBalanceTile("Cash", FinanceCalculators.compactInr(cashBal, masked), Modifier.weight(1f))
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Interest Earned — Savings Slabs: ${FinanceCalculators.formatInr(totalAnnualBankInterest, masked)}/yr (${FinanceCalculators.formatInr(totalAnnualBankInterest / 12.0, masked)}/mo)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = GainGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "FD / Bond Accrued Interest Earned: ${FinanceCalculators.formatInr(fdInterestEarned, masked)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { initialBankDialogType = "SAVINGS"; showAddBank = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Bank")
                                }
                                FilledTonalButton(
                                    onClick = { initialBankDialogType = "APP_WALLET"; showAddBank = true },
                                    modifier = Modifier.weight(1f).testTag("add_app_wallet_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("App Wallet")
                                }
                            }
                            OutlinedButton(
                                onClick = { showSelfTransferDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("wealth_self_transfer_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Self-Transfer / ATM Cash Withdrawal", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (bankAccounts.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.AccountBalance,
                            title = "Track All Bank & App Wallet Balances",
                            subtitle = "Add SBI, HDFC, ICICI, Axis, Kotak, Suryoday SFB, Paytm Wallet, Amazon Pay, PhonePe Wallet, UPI Lite, FASTag & Cash with progressive slab interest.",
                            actionLabel = "Add Bank / Wallet",
                            onAction = { initialBankDialogType = "SAVINGS"; showAddBank = true }
                        )
                    }
                } else {
                    items(bankAccounts, key = { it.id }) { acc ->
                        BankAccountCard(
                            account = acc,
                            masked = masked,
                            onEdit = { editingBank = acc },
                            onOpenPassbook = { passbookAccount = acc },
                            onPayCreditCard = if (acc.accountType == "CREDIT_CARD" && acc.balance > 0.0) {
                                { payingCreditCard = acc }
                            } else null
                        )
                    }
                }
            }

            WealthSection.FD_BONDS -> {
                val totalInvested = fdBonds.sumOf { inv ->
                    if (inv.assetClass == "RD" && inv.monthlySipAmount > 0.0 && inv.maturityDateMillis > inv.startDateMillis) {
                        FinanceCalculators.calculateRdMaturityValue(
                            inv.monthlySipAmount, inv.interestRate, inv.compoundingFrequency,
                            inv.startDateMillis, inv.maturityDateMillis
                        ).depositedSoFar
                    } else inv.investedAmount
                }
                val totalCurrent = fdBonds.sumOf { FinanceCalculators.investmentEffectiveValue(it) }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("FDs, RDs, Bonds & Govt Schemes (EPF / PPF / SSY)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.formatInr(totalCurrent, masked),
                                style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Deposited: ${FinanceCalculators.formatInr(totalInvested, masked)} • Accrued Gain: +${FinanceCalculators.formatInr((totalCurrent - totalInvested).coerceAtLeast(0.0), masked)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = GainGreen
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { addInvestmentClass = "FD" },
                                    modifier = Modifier.weight(1f).testTag("add_fd_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text("Add FD")
                                }
                                FilledTonalButton(
                                    onClick = { addInvestmentClass = "RD" },
                                    modifier = Modifier.weight(1f).testTag("add_rd_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text("Add RD")
                                }
                                FilledTonalButton(
                                    onClick = { addInvestmentClass = "PPF" },
                                    modifier = Modifier.weight(1.2f).testTag("add_govt_pf_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text("EPF / PPF")
                                }
                                OutlinedButton(
                                    onClick = { addInvestmentClass = "BOND" },
                                    modifier = Modifier.weight(0.9f).testTag("add_bond_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text("Bond")
                                }
                            }
                        }
                    }
                }
                if (fdBonds.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.AssuredWorkload,
                            title = "Track FDs, RDs, Bonds & Govt PF Schemes",
                            subtitle = "Record Fixed Deposits, Recurring Deposits (RD), EPF, PPF, Sukanya Samriddhi (SSY), NSC, KVP, Post Office MIS, or SCSS with interest accrual & maturity dates.",
                            actionLabel = "Add FD / PPF / RD",
                            onAction = { addInvestmentClass = "FD" }
                        )
                    }
                } else {
                    items(fdBonds, key = { it.id }) { inv ->
                        FdBondCard(
                            inv = inv,
                            linkedAccount = bankAccounts.find { it.id == inv.linkedBankAccountId },
                            masked = masked,
                            onEdit = { editingInvestment = inv }
                        )
                    }
                }
            }

            WealthSection.CRYPTO -> {
                val cryptoInvested = cryptoHoldings.sumOf { it.quantity * it.avgBuyPriceInr }
                val cryptoCurrent = cryptoHoldings.sumOf {
                    val p = if (it.currentPriceInr > 0) it.currentPriceInr else it.avgBuyPriceInr
                    it.quantity * p
                }
                val pnl = cryptoCurrent - cryptoInvested
                val pnlPct = if (cryptoInvested > 0) (pnl / cryptoInvested) * 100.0 else 0.0

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Crypto Portfolio (Live INR / USD)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        FinanceCalculators.formatInr(cryptoCurrent, masked),
                                        style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Invested: ${FinanceCalculators.formatInr(cryptoInvested, masked)} • P&L: ${if (pnl >= 0) "+" else ""}${FinanceCalculators.formatInr(pnl, masked)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (pnl >= 0) GainGreen else LossRed
                                    )
                                }
                                StatusPill(
                                    text = "${if (pnl >= 0) "+" else ""}${"%.1f".format(pnlPct)}%",
                                    color = if (pnl >= 0) GainGreen else LossRed
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showAddCrypto = true },
                                    modifier = Modifier.weight(1f).testTag("add_crypto_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Buy / Add Coin")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.syncLiveCryptoPrices() },
                                    enabled = !isSyncing,
                                    modifier = Modifier.weight(1f).testTag("sync_crypto_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text("Live Sync")
                                }
                            }
                            FilledTonalButton(
                                onClick = { showCryptoBulkDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("crypto_bulk_import_export_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.ImportExport, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Bulk Import / Export Addresses (PDF & Excel)", fontWeight = FontWeight.SemiBold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = cryptoByWallet, onClick = { cryptoByWallet = true }, label = { Text("By Wallet") })
                                FilterChip(selected = !cryptoByWallet, onClick = { cryptoByWallet = false }, label = { Text("By Coin") })
                            }
                        }
                    }
                }

                if (cryptoHoldings.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.CurrencyBitcoin,
                            title = "Real-Time Crypto Wallet Tracker",
                            subtitle = "Track MetaMask, Trust Wallet, Ledger, Binance, CoinDCX, or watch-only public addresses with live INR & USD prices and 24h changes.",
                            actionLabel = "Add Crypto Holding",
                            onAction = { showAddCrypto = true }
                        )
                    }
                } else if (cryptoByWallet) {
                    val byWallet = cryptoHoldings.groupBy { it.walletName }
                    items(byWallet.entries.toList()) { (wallet, list) ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CryptoWalletLogoBadge(walletName = wallet, size = 24.dp)
                                Text(
                                    text = "$wallet (${list.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            list.forEach { holding ->
                                CryptoHoldingCard(holding = holding, masked = masked, onEdit = { editingCrypto = holding })
                            }
                        }
                    }
                } else {
                    items(cryptoHoldings, key = { it.id }) { holding ->
                        CryptoHoldingCard(holding = holding, masked = masked, onEdit = { editingCrypto = holding })
                    }
                }
            }

            WealthSection.STOCKS_MF -> {
                val invested = stocksMfs.sumOf { it.investedAmount }
                val current = stocksMfs.sumOf { FinanceCalculators.investmentEffectiveValue(it) }
                val stockTotal = stocksMfs.filter { it.assetClass == "STOCK" }.sumOf { FinanceCalculators.investmentEffectiveValue(it) }
                val mfTotal = stocksMfs.filter { it.assetClass == "MUTUAL_FUND" }.sumOf { FinanceCalculators.investmentEffectiveValue(it) }
                val npsTotal = stocksMfs.filter { it.assetClass == "NPS_TIER_1" || it.assetClass == "NPS_TIER_2" }.sumOf { FinanceCalculators.investmentEffectiveValue(it) }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Stocks, Mutual Funds & NPS (Live Wealth)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                FinanceCalculators.formatInr(current, masked),
                                style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Invested: ${FinanceCalculators.formatInr(invested, masked)} • P&L: ${if (current >= invested) "+" else ""}${FinanceCalculators.formatInr(current - invested, masked)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (current >= invested) GainGreen else LossRed
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniBalanceTile("Stocks", FinanceCalculators.compactInr(stockTotal, masked), Modifier.weight(1f))
                                MiniBalanceTile("Mutual Funds", FinanceCalculators.compactInr(mfTotal, masked), Modifier.weight(1f))
                                MiniBalanceTile("NPS I & II", FinanceCalculators.compactInr(npsTotal, masked), Modifier.weight(1f))
                            }

                            // Primary Statement Importer CTA (CDSL, NSDL, MFCentral, Broker — CSV / Excel / PDF)
                            Button(
                                onClick = { showPortfolioImport = true },
                                modifier = Modifier.fillMaxWidth().testTag("import_portfolio_statement_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import CDSL / NSDL / MFCentral (CSV, Excel, PDF)", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = { addInvestmentClass = "NPS_TIER_1" },
                                    modifier = Modifier.weight(1f).testTag("add_nps_manual_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add NPS", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { addInvestmentClass = "MUTUAL_FUND" },
                                    modifier = Modifier.weight(1f).testTag("add_manual_stock_mf_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Text("Manual", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.syncMutualFundNavs() },
                                    enabled = !isSyncing,
                                    modifier = Modifier.weight(1.1f).testTag("sync_stocks_mf_live_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(3.dp))
                                    Text("Live Sync", maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (stocksMfs.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.UploadFile,
                            title = "Import Your Portfolio Automatically",
                            subtitle = "Upload CDSL CAS, NSDL e-CAS, MFCentral, or Broker statements in CSV, Excel (.xlsx/.xls), or PDF (password supported) — or add NPS Tier I & II manually.",
                            actionLabel = "Import CSV / Excel / PDF",
                            onAction = { showPortfolioImport = true }
                        )
                    }
                } else {
                    items(stocksMfs, key = { it.id }) { inv ->
                        EquityMfCard(inv = inv, masked = masked, onEdit = { editingInvestment = inv })
                    }
                }

                // #9 Capital Gains (STCG / LTCG) & Dividend Log
                item {
                    CapitalGainsAndDividendsCard(
                        entries = capitalGainsDividends,
                        masked = masked,
                        onAddEntry = { viewModel.saveCapitalGainDividend(it) },
                        onDeleteEntry = { viewModel.deleteCapitalGainDividend(it) }
                    )
                }
            }

            WealthSection.GOLD_LENDING -> {
                val bullionHoldings = goldRealEstate.filter { it.assetClass == "GOLD_SILVER" }
                val goldGrams = bullionHoldings
                    .filter { FinanceCalculators.resolveBullionMetalType(it) != "SILVER_999" }
                    .sumOf { it.units }
                val silverGrams = bullionHoldings
                    .filter { FinanceCalculators.resolveBullionMetalType(it) == "SILVER_999" }
                    .sumOf { it.units }
                val bullionInvestedTotal = bullionHoldings.sumOf { it.investedAmount }
                val bullionCurrentTotal = bullionHoldings.sumOf { inv ->
                    val rateFromPrefs = FinanceCalculators.bullionPerGramFromRates(
                        metalCode = FinanceCalculators.resolveBullionMetalType(inv),
                        gold24k10g = prefs.gold24kPer10g,
                        gold22k10g = prefs.gold22kPer10g,
                        silverKg = prefs.silverPerKg
                    )
                    when {
                        inv.units > 0.0 && inv.currentUnitPrice > 0.0 -> inv.units * inv.currentUnitPrice
                        inv.units > 0.0 && rateFromPrefs > 0.0 -> inv.units * rateFromPrefs
                        else -> FinanceCalculators.investmentEffectiveValue(inv)
                    }
                }
                val gold24kPerG = if (prefs.gold24kPer10g > 0.0) prefs.gold24kPer10g / 10.0 else 0.0
                val gold22kPerG = if (prefs.gold22kPer10g > 0.0) prefs.gold22kPer10g / 10.0 else 0.0
                val silverPerG = if (prefs.silverPerKg > 0.0) prefs.silverPerKg / 1000.0 else 0.0

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Diamond, contentDescription = null, tint = WarningAmber)
                                    Column {
                                        Text("Live Gold & Silver Bullion", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            if (prefs.bullionUpdatedMillis > 0L)
                                                "${prefs.bullionCity} • ${FinanceCalculators.formatDateDdMmYyyy(prefs.bullionUpdatedMillis)}"
                                            else "Tap Fetch Live to pull rates from bullion website",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = { viewModel.syncLiveBullionRates() },
                                        enabled = !isSyncing,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("fetch_live_bullion_btn")
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text("Fetch Live", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedIconButton(
                                        onClick = { showBullionRateDialog = true },
                                        modifier = Modifier.size(36.dp).testTag("update_bullion_rates_btn")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Manual bullion rates", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            // Per-gram live bullion tiles (for gram / gold bar buyers)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniBalanceTile(
                                    "24K Gold / 1g",
                                    if (gold24kPerG > 0.0) FinanceCalculators.formatInr(gold24kPerG, masked) else "—",
                                    Modifier.weight(1f)
                                )
                                MiniBalanceTile(
                                    "22K Gold / 1g",
                                    if (gold22kPerG > 0.0) FinanceCalculators.formatInr(gold22kPerG, masked) else "—",
                                    Modifier.weight(1f)
                                )
                                MiniBalanceTile(
                                    "Silver / 1g",
                                    if (silverPerG > 0.0) FinanceCalculators.formatInr(silverPerG, masked, showDecimals = true) else "—",
                                    Modifier.weight(1f)
                                )
                            }

                            if (prefs.gold24kPer10g > 0.0 || prefs.silverPerKg > 0.0) {
                                Text(
                                    text = "10g 24K: ${FinanceCalculators.formatInr(prefs.gold24kPer10g, masked)} • " +
                                        "10g 22K: ${FinanceCalculators.formatInr(prefs.gold22kPer10g, masked)} • " +
                                        "1kg Silver: ${FinanceCalculators.formatInr(prefs.silverPerKg, masked)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (bullionHoldings.isNotEmpty() && (goldGrams > 0.0 || silverGrams > 0.0 || bullionCurrentTotal > 0.0)) {
                                val bullionPnl = bullionCurrentTotal - bullionInvestedTotal
                                val gStr = "%.2f".format(goldGrams).trimEnd('0').trimEnd('.')
                                val sStr = "%.2f".format(silverGrams).trimEnd('0').trimEnd('.')
                                val wtSummary = buildList {
                                    if (goldGrams > 0.0) add("${gStr}g Gold")
                                    if (silverGrams > 0.0) add("${sStr}g Silver")
                                }.joinToString(" • ")
                                Surface(
                                    color = WarningAmber.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Bullion Holdings ($wtSummary)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (bullionInvestedTotal > 0.0) {
                                                Text(
                                                    "Bought: ${FinanceCalculators.formatInr(bullionInvestedTotal, masked)} • " +
                                                        "P&L: ${if (bullionPnl >= 0) "+" else ""}${FinanceCalculators.formatInr(bullionPnl, masked)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (bullionPnl >= 0) GainGreen else LossRed,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        Text(
                                            FinanceCalculators.formatInr(bullionCurrentTotal, masked),
                                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = GainGreen
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { addInvestmentClass = "GOLD_SILVER" },
                            modifier = Modifier.weight(1.1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text("Gold / Silver", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { addInvestmentClass = "SGB" },
                            modifier = Modifier.weight(0.9f).testTag("add_sgb_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text("Add SGB", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showAddLending = true },
                            modifier = Modifier.weight(0.9f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text("Udhaar", maxLines = 1)
                        }
                    }
                }
                if (goldRealEstate.isEmpty() && lendingEntries.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.Diamond,
                            title = "Gold, Silver Bars & Personal Lending",
                            subtitle = "Add Gold or Silver bars, coins & jewellery in grams with purchase cost — current value updates automatically from live bullion websites."
                        )
                    }
                } else {
                    items(goldRealEstate, key = { it.id }) { inv ->
                        EquityMfCard(inv = inv, masked = masked, onEdit = { editingInvestment = inv })
                    }
                    items(lendingEntries, key = { "lend_${it.id}" }) { lend ->
                        LendingRowCard(
                            entry = lend,
                            masked = masked,
                            onDelete = { viewModel.deleteLendingEntry(lend.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddBank || editingBank != null) {
        AddEditBankDialog(
            existing = editingBank,
            initialAccountType = initialBankDialogType,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            onSave = { viewModel.saveBankAccount(it); showAddBank = false; editingBank = null },
            onDelete = { viewModel.deleteBankAccount(it); editingBank = null },
            onDismiss = { showAddBank = false; editingBank = null }
        )
    }

    if (addInvestmentClass != null || editingInvestment != null) {
        AddEditInvestmentDialog(
            initialClass = editingInvestment?.assetClass ?: (addInvestmentClass ?: "FD"),
            existing = editingInvestment,
            bankAccounts = bankAccounts,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            savedGold24k10g = prefs.gold24kPer10g,
            savedGold22k10g = prefs.gold22kPer10g,
            savedSilverKg = prefs.silverPerKg,
            onLiveBullionFetched = { q ->
                viewModel.saveBullionRates(
                    city = "Live • ${q.sourceName}",
                    gold24k10g = q.gold24kPer10g,
                    gold22k10g = q.gold22kPer10g,
                    silverKg = q.silverPerKg
                )
            },
            onSave = { viewModel.saveInvestment(it); addInvestmentClass = null; editingInvestment = null },
            onDelete = { viewModel.deleteInvestment(it); editingInvestment = null },
            onDismiss = { addInvestmentClass = null; editingInvestment = null }
        )
    }

    if (showAddCrypto || editingCrypto != null) {
        AddEditCryptoDialog(
            existing = editingCrypto,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            onSave = { viewModel.saveCryptoHolding(it); showAddCrypto = false; editingCrypto = null },
            onDelete = { viewModel.deleteCryptoHolding(it); editingCrypto = null },
            onDismiss = { showAddCrypto = false; editingCrypto = null }
        )
    }

    if (showCryptoBulkDialog) {
        CryptoAddressImportExportDialog(
            existingHoldings = cryptoHoldings,
            onParseUri = { uri -> viewModel.parseCryptoAddressesFromUri(uri) },
            onImportAddresses = { items, autoSync ->
                viewModel.importParsedCryptoAddresses(items, autoSyncBalances = autoSync)
            },
            onExportExcel = { uri -> viewModel.exportCryptoAddressesToExcel(uri) },
            onExportPdf = { uri -> viewModel.exportCryptoAddressesToPdf(uri) },
            onShowMessage = { viewModel.showMessage(it) },
            onDismiss = { showCryptoBulkDialog = false }
        )
    }

    if (showAddLending) {
        AddLendingDialog(
            onSave = { viewModel.saveLendingEntry(it); showAddLending = false },
            onDismiss = { showAddLending = false }
        )
    }

    if (showAddLoan || editingLoan != null) {
        AddEditLoanDialog(
            existing = editingLoan,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            onSave = { viewModel.saveLoan(it) },
            onDelete = { viewModel.deleteLoan(it) },
            onDismiss = { showAddLoan = false; editingLoan = null }
        )
    }

    payingLoan?.let { ln ->
        RecordLoanPaymentDialog(
            loan = ln,
            onConfirmPayment = { reduction, countAsEmi ->
                viewModel.recordLoanPayment(ln, reduction, countAsEmi)
            },
            onDismiss = { payingLoan = null }
        )
    }

    if (showAddGoal || editingGoal != null) {
        AddEditGoalDialog(
            existing = editingGoal,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            onSave = { viewModel.saveFinancialGoal(it) },
            onDelete = { viewModel.deleteFinancialGoal(it) },
            onDismiss = { showAddGoal = false; editingGoal = null }
        )
    }

    toppingUpGoal?.let { g ->
        QuickGoalTopUpDialog(
            goal = g,
            onTopUp = { delta -> viewModel.topUpFinancialGoal(g, delta) },
            onDismiss = { toppingUpGoal = null }
        )
    }

    if (showPortfolioImport) {
        PortfolioStatementImportDialog(
            viewModel = viewModel,
            masked = masked,
            onDismiss = { showPortfolioImport = false }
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

    viewingLockerPhoto?.let { (path, title) ->
        AttachmentViewerDialog(
            imagePath = path,
            title = title,
            onDismiss = { viewingLockerPhoto = null }
        )
    }

    passbookAccount?.let { acc ->
        val freshAcc = bankAccounts.find { it.id == acc.id } ?: acc
        AccountPassbookDialog(
            account = freshAcc,
            allTransactions = transactions,
            masked = masked,
            onAddTransactionForAccount = {
                quickAddAccountId = freshAcc.id
            },
            onEditTransaction = { tx ->
                editingPassbookTx = tx
            },
            onDismiss = { passbookAccount = null }
        )
    }

    if (quickAddAccountId != null || editingPassbookTx != null) {
        AddEditTransactionDialog(
            existing = editingPassbookTx,
            accounts = bankAccounts,
            pastTransactions = transactions.filter { it.dateMillis >= prefs.suggestionClearedAtMillis },
            enableSuggestions = prefs.enableAutoSuggestions,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            viewModel = viewModel,
            preselectedAccountId = quickAddAccountId,
            onDismiss = {
                quickAddAccountId = null
                editingPassbookTx = null
            }
        )
    }

    if (showBullionRateDialog) {
        var city by remember { mutableStateOf(prefs.bullionCity) }
        var g24 by remember { mutableStateOf(prefs.gold24kPer10g.takeIf { it > 0 }?.toString() ?: "") }
        var g22 by remember { mutableStateOf(prefs.gold22kPer10g.takeIf { it > 0 }?.toString() ?: "") }
        var sil by remember { mutableStateOf(prefs.silverPerKg.takeIf { it > 0 }?.toString() ?: "") }

        FullBoxThemedDialog(
            title = "Update Gold & Silver Rates",
            subtitle = "Enter your local jeweller or IBJA rates for bullion valuation",
            onDismiss = { showBullionRateDialog = false },
            confirmLabel = "Save Rates",
            onConfirm = {
                viewModel.saveBullionRates(
                    city = city,
                    gold24k10g = g24.toDoubleOrNull() ?: 0.0,
                    gold22k10g = g22.toDoubleOrNull() ?: 0.0,
                    silverKg = sil.toDoubleOrNull() ?: 0.0
                )
                showBullionRateDialog = false
            }
        ) {
            Text("City", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(FinanceCalculators.bullionCities) { c ->
                    FilterChip(selected = city == c, onClick = { city = c }, label = { Text(c) })
                }
            }
            OutlinedTextField(
                value = g24,
                onValueChange = { g24 = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("24K Gold per 10g (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = g22,
                onValueChange = { g22 = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("22K Gold per 10g (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sil,
                onValueChange = { sil = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Silver per 1kg (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showManualSnapshotDialog) {
        AddNetWorthSnapshotDialog(
            liveAudit = wealthAudit,
            onSave = { mk, assets, debt ->
                viewModel.saveNetWorthSnapshot(
                    monthKey = mk,
                    totalAssets = assets,
                    totalLiabilities = debt,
                    banksTotal = wealthAudit.cashAndBanks,
                    investmentsTotal = wealthAudit.debtAndGovtSchemes + wealthAudit.equityAndNps + wealthAudit.goldAndSgb + wealthAudit.realEstate,
                    cryptoTotal = wealthAudit.crypto
                )
                showManualSnapshotDialog = false
            },
            onDismiss = { showManualSnapshotDialog = false }
        )
    }

    payingCreditCard?.let { card ->
        val fundingBanks = remember(bankAccounts) {
            bankAccounts.filter { it.accountType == "SAVINGS" || it.accountType == "CURRENT" }
        }
        PayCreditCardBillDialog(
            card = card,
            fundingBanks = fundingBanks,
            masked = masked,
            onPay = { fromBank, amt ->
                viewModel.payCreditCardBill(card, fromBank, amt)
                payingCreditCard = null
            },
            onDismiss = { payingCreditCard = null }
        )
    }
}

@Composable
private fun WealthBannerCard(
    title: String,
    primaryValue: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(primaryValue, style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                }
                Button(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(actionLabel)
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * Displays the official-style Bank Logo Badge prominently ABOVE the bank account card,
 * along with balance, multi-tier progressive interest slab breakdown, effective yield %,
 * and low-yield idle surplus detector.
 */
@Composable
private fun BankAccountCard(
    account: BankAccountEntity,
    masked: Boolean,
    onEdit: () -> Unit,
    onOpenPassbook: () -> Unit,
    onPayCreditCard: (() -> Unit)? = null
) {
    val preset = IndianBanks.findByCode(account.bankCode)
    val prog = remember(account.balance, account.interestSlabsSpec) {
        FinanceCalculators.calculateProgressiveInterest(account.balance, account.interestSlabsSpec)
    }
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Bank logo ribbon positioned prominently above the account card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BankLogoBadge(
                bankCode = account.bankCode,
                bankName = account.bankName,
                size = 34.dp,
                showNameChip = true,
                ifscCode = account.ifscCode
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onOpenPassbook,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier.testTag("passbook_btn_${account.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MenuBook,
                            contentDescription = "Open passbook",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            "Passbook",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                StatusPill(account.familyMember, MaterialTheme.colorScheme.primary)
                if (account.accountType == "CREDIT_CARD") {
                    val util = if (account.creditLimit > 0) ((account.balance / account.creditLimit) * 100).toInt() else 0
                    StatusPill("Util $util%", if (util > 30) LossRed else GainGreen)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().clickable { onEdit() },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, Color(preset.primaryHex).copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.accountLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${account.accountType} • ${account.profileTag} • ${account.familyMember}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val detailMeta = buildList {
                            if (account.accountNumber.isNotBlank()) {
                                val shownAcc = if (masked && account.accountNumber.length > 4) {
                                    "••••${account.accountNumber.takeLast(4)}"
                                } else account.accountNumber
                                add("A/c: $shownAcc")
                            }
                            if (account.ifscCode.isNotBlank()) add("IFSC: ${account.ifscCode}")
                            if (account.walletMobileNumber.isNotBlank()) {
                                val shownMob = if (masked && account.walletMobileNumber.length > 4) {
                                    "••••••${account.walletMobileNumber.takeLast(4)}"
                                } else account.walletMobileNumber
                                add("Mob: $shownMob")
                            }
                            if (account.upiId.isNotBlank()) add("UPI: ${account.upiId}")
                        }
                        if (detailMeta.isNotEmpty()) {
                            Text(
                                text = detailMeta.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = FinanceCalculators.formatInr(account.balance, masked),
                            style = MaterialTheme.typography.titleLarge.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold
                        )
                        if (account.accountType == "SAVINGS") {
                            Text(
                                text = "Eff. ${"%.2f".format(prog.effectiveRatePercent)}% p.a.",
                                style = MaterialTheme.typography.labelSmall,
                                color = GainGreen
                            )
                        }
                    }
                }

                if (account.accountType == "SAVINGS") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Interest: ${FinanceCalculators.formatInr(prog.annualInterest, masked)}/yr • ${FinanceCalculators.formatInr(prog.monthlyInterest, masked)}/mo",
                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Toggle progressive interest slabs",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "Slabs: ${FinanceCalculators.formatSlabsSummary(account.interestSlabsSpec)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (expanded && prog.slabBreakdown.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                prog.slabBreakdown.forEach { (slabLbl, amtInSlab, slabInt) ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(slabLbl, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            "${FinanceCalculators.compactInr(amtInSlab, masked)} → +${FinanceCalculators.formatInr(slabInt, masked)}/yr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GainGreen
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (prog.isLowYieldIdleAlert) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                            Text(
                                "Idle Cash Tip: Yield <3.5% on ₹1L+. Consider moving surplus to high-yield FD or Bond.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber
                            )
                        }
                    }
                } else if (account.accountType == "CREDIT_CARD") {
                    val limit = account.creditLimit.coerceAtLeast(0.0)
                    val utilRatio = if (limit > 0.0) (account.balance / limit).toFloat().coerceIn(0f, 1f) else 0f
                    val utilPct = (utilRatio * 100f).toInt()
                    val utilColor = when {
                        utilPct <= 30 -> GainGreen
                        utilPct <= 70 -> WarningAmber
                        else -> LossRed
                    }
                    val nextDueMillis = remember(account.dueDay) {
                        AdvancedFinanceCalculators.nextOccurrenceOfDayOfMonth(account.dueDay)
                    }
                    val daysToDue = TimeUnit.MILLISECONDS.toDays(nextDueMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                    val availCredit = (limit - account.balance).coerceAtLeast(0.0)

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (limit > 0.0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Utilization: $utilPct% (${if (utilPct <= 30) "Healthy ≤30%" else if (utilPct <= 70) "Moderate" else "High"})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = utilColor
                                    )
                                    Text(
                                        "Avail: ${FinanceCalculators.compactInr(availCredit, masked)}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { utilRatio },
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                                    color = utilColor,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Stmt Day ${account.statementDay} • Due Day ${account.dueDay} (in ${daysToDue}d)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (onPayCreditCard != null) {
                                    FilledTonalButton(
                                        onClick = onPayCreditCard,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(34.dp).testTag("pay_cc_btn_${account.id}")
                                    ) {
                                        Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Pay Bill", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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

@Composable
private fun FdBondCard(
    inv: InvestmentEntity,
    linkedAccount: BankAccountEntity?,
    masked: Boolean,
    onEdit: () -> Unit
) {
    val isRd = inv.assetClass == "RD"
    val rdResult = remember(inv) {
        if (isRd) {
            val monthly = inv.monthlySipAmount.takeIf { it > 0.0 } ?: inv.investedAmount
            FinanceCalculators.calculateRdMaturityValue(
                monthlyDeposit = monthly,
                annualRatePercent = inv.interestRate,
                compoundingFrequency = inv.compoundingFrequency,
                startMillis = inv.startDateMillis,
                maturityMillis = inv.maturityDateMillis
            )
        } else null
    }
    val (maturityVal, currentAccrued) = remember(inv, rdResult) {
        if (rdResult != null) {
            rdResult.maturityValue to rdResult.currentAccruedValue
        } else {
            val (mat, accrued) = FinanceCalculators.calculateMaturityValue(
                inv.investedAmount, inv.interestRate, inv.compoundingFrequency,
                inv.startDateMillis, inv.maturityDateMillis
            )
            if (FinanceCalculators.isGovtScheme(inv.assetClass) && inv.currentValue > 0.0) {
                val eff = FinanceCalculators.investmentEffectiveValue(inv)
                maxOf(mat, eff) to eff
            } else {
                mat to accrued
            }
        }
    }
    val baseDeposited = rdResult?.depositedSoFar ?: inv.investedAmount
    val daysToMature = if (inv.maturityDateMillis > System.currentTimeMillis()) {
        TimeUnit.MILLISECONDS.toDays(inv.maturityDateMillis - System.currentTimeMillis())
    } else 0L

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BankLogoBadge(
                bankCode = inv.bankOrInstitutionCode,
                bankName = inv.bankOrInstitutionName,
                size = 32.dp,
                showNameChip = true
            )
            StatusPill(
                text = when {
                    FinanceCalculators.isGovtScheme(inv.assetClass) -> "${FinanceCalculators.govtSchemePreset(inv.assetClass).shortLabel} • ${inv.interestRate}%"
                    inv.assetClass == "BOND" -> "BOND • ${inv.interestRate}%"
                    inv.assetClass == "RD" -> "RD • ${inv.interestRate}%"
                    else -> "FD • ${inv.interestRate}%"
                },
                color = when {
                    FinanceCalculators.isGovtScheme(inv.assetClass) -> InfoIndigo
                    isRd -> MaterialTheme.colorScheme.primary
                    else -> GoldAccent
                }
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onEdit() },
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(inv.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            buildString {
                                append("Held at ${inv.bankOrInstitutionName}")
                                if (linkedAccount != null) append(" (${linkedAccount.accountLabel})")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            FinanceCalculators.formatInr(currentAccrued, masked),
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Maturity: ${FinanceCalculators.formatInr(maturityVal, masked)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GainGreen
                        )
                    }
                }
                if (isRd && rdResult != null) {
                    Text(
                        "Monthly RD: ${FinanceCalculators.formatInr(inv.monthlySipAmount, masked)}/mo • Paid ${rdResult.completedInstallments}/${rdResult.totalMonths} mo",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Start: ${FinanceCalculators.formatDateDdMmYyyy(inv.startDateMillis)} • ${inv.compoundingFrequency}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (inv.maturityDateMillis > 0L) {
                        Text(
                            "Matures ${FinanceCalculators.formatDateDdMmYyyy(inv.maturityDateMillis)} (${daysToMature}d)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (daysToMature in 1..30) WarningAmber else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (isRd) "Deposited: ${FinanceCalculators.compactInr(baseDeposited, masked)}"
                        else "Principal: ${FinanceCalculators.compactInr(baseDeposited, masked)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Interest Earned: +${FinanceCalculators.formatInr((currentAccrued - baseDeposited).coerceAtLeast(0.0), masked)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = GainGreen
                    )
                }
                if (inv.notes.isNotBlank()) {
                    Text(
                        "Notes: ${inv.notes}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    buildString {
                        append("Holder: ${inv.familyMember}")
                        if (inv.nomineeName.isNotBlank()) append(" • Nominee: ${inv.nomineeName}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MiniBalanceTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CryptoHoldingCard(
    holding: CryptoHoldingEntity,
    masked: Boolean,
    onEdit: () -> Unit
) {
    val liveInr = if (holding.currentPriceInr > 0) holding.currentPriceInr else holding.avgBuyPriceInr
    val curVal = holding.quantity * liveInr
    val cost = holding.quantity * holding.avgBuyPriceInr
    val pnl = curVal - cost
    val changeColor = if (holding.change24hPercent >= 0) GainGreen else LossRed

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CryptoLogoBadge(
                        coinId = holding.coinId,
                        symbol = holding.symbol,
                        size = 42.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("${holding.coinName} (${holding.symbol})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (holding.network.isNotBlank()) {
                                StatusPill(
                                    text = LiveMarketApi.networkDisplayLabel(holding.coinId, holding.network),
                                    color = VioletCrypto
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            CryptoWalletLogoBadge(walletName = holding.walletName, size = 16.dp)
                            Text(
                                "${holding.quantity} ${holding.symbol} • ${holding.walletName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        FinanceCalculators.formatInr(curVal, masked),
                        style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "24h: ${if (holding.change24hPercent >= 0) "+" else ""}${"%.2f".format(holding.change24hPercent)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = changeColor
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Live: ${FinanceCalculators.formatInr(liveInr, masked)}" +
                        if (holding.currentPriceUsd > 0) " ($${"%.2f".format(holding.currentPriceUsd)})" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "P&L: ${if (pnl >= 0) "+" else ""}${FinanceCalculators.compactInr(pnl, masked)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (pnl >= 0) GainGreen else LossRed
                )
            }
            if (holding.avgBuyPriceInr > 0.0) {
                Text(
                    "Avg Buy: ${FinanceCalculators.formatInr(holding.avgBuyPriceInr, masked)} • Invested: ${FinanceCalculators.formatInr(cost, masked)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (holding.publicAddress.isNotBlank()) {
                val addrPreview = if (holding.publicAddress.length > 20) {
                    "${holding.publicAddress.take(10)}...${holding.publicAddress.takeLast(6)}"
                } else holding.publicAddress
                val tagSuffix = if (holding.destinationTag.isNotBlank()) " • Tag: ${holding.destinationTag}" else ""
                val netPrefix = if (holding.network.isNotBlank()) "${LiveMarketApi.networkDisplayLabel(holding.coinId, holding.network)} " else ""
                Text(
                    "${netPrefix}Addr (Auto-Synced): $addrPreview$tagSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (holding.notes.isNotBlank()) {
                Text(
                    "Notes: ${holding.notes}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EquityMfCard(inv: InvestmentEntity, masked: Boolean, onEdit: () -> Unit) {
    val curVal = FinanceCalculators.investmentEffectiveValue(inv)
    val pnl = curVal - inv.investedAmount
    val pct = if (inv.investedAmount > 0) (pnl / inv.investedAmount) * 100.0 else 0.0
    val isBullion = inv.assetClass == "GOLD_SILVER"
    val isSgb = inv.assetClass == "SGB"
    val bullionCode = if (isBullion) FinanceCalculators.resolveBullionMetalType(inv) else ""
    val isSilver = bullionCode == "SILVER_999"
    val badgeLabel = when (inv.assetClass) {
        "MUTUAL_FUND" -> "MUTUAL FUND"
        "NPS_TIER_1" -> "NPS TIER I"
        "NPS_TIER_2" -> "NPS TIER II"
        "GOLD_SILVER" -> FinanceCalculators.bullionShortBadge(bullionCode)
        "SGB" -> "SGB • ${FinanceCalculators.trimRate(if (inv.interestRate > 0) inv.interestRate else 2.5)}%"
        "REAL_ESTATE" -> "REAL ESTATE"
        else -> inv.assetClass.replace('_', ' ')
    }
    val badgeColor = when (inv.assetClass) {
        "MUTUAL_FUND" -> MaterialTheme.colorScheme.primary
        "NPS_TIER_1", "NPS_TIER_2" -> GoldAccent
        "GOLD_SILVER" -> if (isSilver) MaterialTheme.colorScheme.secondary else GoldAccent
        "SGB" -> GoldAccent
        "STOCK" -> VioletCrypto
        else -> MaterialTheme.colorScheme.secondary
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isBullion || isSgb) badgeColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (isBullion || isSgb) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(badgeColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isSgb) Icons.Rounded.WorkspacePremium else Icons.Rounded.Diamond,
                                contentDescription = badgeLabel,
                                tint = badgeColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else if (inv.bankOrInstitutionName.isNotBlank() || inv.bankOrInstitutionCode.isNotBlank()) {
                        BankLogoBadge(
                            bankCode = inv.bankOrInstitutionCode,
                            bankName = inv.bankOrInstitutionName,
                            size = 34.dp
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(badgeLabel, badgeColor)
                            if ((isBullion || isSgb) && inv.units > 0.0) {
                                val gStr = "%.3f".format(inv.units).trimEnd('0').trimEnd('.')
                                Text(
                                    text = "${gStr}g",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            } else if (inv.tickerOrSchemeCode.isNotBlank()) {
                                Text(
                                    text = inv.tickerOrSchemeCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(inv.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(inv.bankOrInstitutionName)
                                if (isBullion || isSgb) {
                                    if (inv.investedAmount > 0.0) {
                                        append(" • Issue/Buy ${FinanceCalculators.formatInr(inv.investedAmount, masked)}")
                                        if (inv.avgBuyPrice > 0.0) {
                                            append(" (${FinanceCalculators.formatInr(inv.avgBuyPrice, masked)}/g)")
                                        }
                                    }
                                    if (inv.currentUnitPrice > 0.0) {
                                        append(" • Live ${FinanceCalculators.formatInr(inv.currentUnitPrice, masked, showDecimals = isSilver)}/g")
                                    }
                                } else {
                                    if (inv.units > 0.0) {
                                        val uStr = "%.3f".format(inv.units).trimEnd('0').trimEnd('.')
                                        append(" • $uStr units")
                                    }
                                    if (inv.currentUnitPrice > 0.0 && (inv.assetClass == "STOCK" || inv.assetClass == "MUTUAL_FUND")) {
                                        val lbl = if (inv.assetClass == "MUTUAL_FUND") "NAV" else "LTP"
                                        append(" • $lbl ${FinanceCalculators.formatInr(inv.currentUnitPrice, masked, showDecimals = true)}")
                                    } else if (inv.investedAmount > 0.0) {
                                        append(" • Inv ${FinanceCalculators.compactInr(inv.investedAmount, masked)}")
                                    }
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(FinanceCalculators.formatInr(curVal, masked), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                    Text(
                        "${if (pnl >= 0) "+" else ""}${"%.1f".format(pct)}% (${FinanceCalculators.compactInr(pnl, masked)})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (pnl >= 0) GainGreen else LossRed
                    )
                }
            }
            if (isSgb) {
                val annualInt = FinanceCalculators.calculateSgbAnnualInterest(inv)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "RBI Interest: ${FinanceCalculators.formatInr(annualInt, masked)}/yr (${FinanceCalculators.formatInr(annualInt / 2.0, masked)} semi-annual)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GainGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (inv.maturityDateMillis > 0L) {
                        Text(
                            "Matures ${FinanceCalculators.formatDateDdMmYyyy(inv.maturityDateMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (inv.monthlySipAmount > 0) {
                Text(
                    text = if (inv.assetClass.startsWith("NPS_")) {
                        "Monthly NPS Contribution: ${FinanceCalculators.formatInr(inv.monthlySipAmount, masked)}"
                    } else {
                        "Monthly SIP: ${FinanceCalculators.formatInr(inv.monthlySipAmount, masked)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (inv.monthlyRentalIncome > 0) {
                Text("Rental Yield: ${FinanceCalculators.formatInr(inv.monthlyRentalIncome, masked)}/mo", style = MaterialTheme.typography.labelSmall, color = GainGreen)
            }
            if (inv.notes.isNotBlank()) {
                Text(inv.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LendingRowCard(entry: LendingEntryEntity, masked: Boolean, onDelete: () -> Unit) {
    val outstanding = (entry.principalAmount - entry.repaidAmount).coerceAtLeast(0.0)
    val isLent = entry.type == "LENT"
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
            Column(modifier = Modifier.weight(1f)) {
                Text("${entry.personName} (${if (isLent) "Lent" else "Borrowed"})", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Principal: ${FinanceCalculators.formatInr(entry.principalAmount, masked)} • Repaid: ${FinanceCalculators.formatInr(entry.repaidAmount, masked)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.interestRate > 0) {
                    val unit = if (entry.isRupeesPer100Mode) "₹/₹100/mo" else "% p.a."
                    Text("Rate: ${entry.interestRate} $unit", style = MaterialTheme.typography.labelSmall, color = GoldAccent)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    FinanceCalculators.formatInr(outstanding, masked),
                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                    color = if (isLent) GainGreen else LossRed,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete lending entry", tint = LossRed)
                }
            }
        }
    }
}

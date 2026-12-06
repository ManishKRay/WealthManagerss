package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentEntity
import com.example.domain.AdvancedFinanceCalculators
import com.example.domain.FinanceCalculators
import com.example.ui.components.AttachmentViewerDialog
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private enum class VaultTab(val label: String) {
    INSURANCE("Insurance"),
    ASSETS_DOCS("Assets & Docs"),
    TAX_ESTIMATOR("Tax & CA Pack"),
    SIP_FIRE_CALC("SIP & Goals"),
    RD_CALC("RD Calc"),
    INTEREST_CALC("SI / CI Calc"),
    EMI_CALC("EMI & Loans")
}

@Composable
fun VaultScreen(
    viewModel: DhanVaultViewModel,
    onConfirmSensitiveAction: (reason: String, onConfirmed: () -> Unit) -> Unit = { _, action -> action() }
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val policies by viewModel.insurancePolicies.collectAsStateWithLifecycle()
    val salaryEntries by viewModel.salaryEntries.collectAsStateWithLifecycle()
    val extraIncomes by viewModel.extraIncomes.collectAsStateWithLifecycle()
    val investments by viewModel.investments.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val capitalGainsDividends by viewModel.capitalGainsDividends.collectAsStateWithLifecycle()
    val maintenanceLogs by viewModel.maintenanceLogs.collectAsStateWithLifecycle()
    val documentVaultItems by viewModel.documentVaultItems.collectAsStateWithLifecycle()
    val sinkingFunds by viewModel.sinkingFunds.collectAsStateWithLifecycle()
    val masked = prefs.isPrivacyMasked

    val exportCaTaxPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportCaTaxSummaryPdf(uri)
    }

    val availableTabs = remember(prefs.enableInsuranceVault, prefs.enableCalculators) {
        buildList {
            if (prefs.enableInsuranceVault) {
                add(VaultTab.INSURANCE)
            }
            add(VaultTab.ASSETS_DOCS)
            if (prefs.enableCalculators) {
                add(VaultTab.TAX_ESTIMATOR)
                add(VaultTab.SIP_FIRE_CALC)
                add(VaultTab.RD_CALC)
                add(VaultTab.INTEREST_CALC)
                add(VaultTab.EMI_CALC)
            }
            if (isEmpty()) add(VaultTab.INSURANCE)
        }
    }

    var activeTab by remember {
        mutableStateOf(
            runCatching { VaultTab.valueOf(prefs.lastVaultTab) }
                .getOrDefault(availableTabs.first())
                .let { if (it in availableTabs) it else availableTabs.first() }
        )
    }
    LaunchedEffect(availableTabs) {
        if (activeTab !in availableTabs) activeTab = availableTabs.first()
    }
    LaunchedEffect(activeTab) {
        if (prefs.lastVaultTab != activeTab.name) {
            viewModel.setLastVaultTab(activeTab.name)
        }
    }

    var showAddPolicy by remember { mutableStateOf(false) }
    var editingPolicy by remember { mutableStateOf<InsurancePolicyEntity?>(null) }
    var viewingDoc by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
    ) {
        item {
            CleanTabStrip(
                tabs = availableTabs.map { it.label },
                selectedIndex = availableTabs.indexOf(activeTab).coerceAtLeast(0),
                onSelect = { activeTab = availableTabs[it] },
                scrollable = true
            )
        }

        when (activeTab) {
            VaultTab.INSURANCE -> {
                val totalHealthCover = policies.filter { it.policyType == "HEALTH" }.sumOf { it.sumAssured }
                val totalTermCover = policies.filter { it.policyType == "TERM_LIFE" }.sumOf { it.sumAssured }
                val totalAnnualPremium = policies.sumOf {
                    when (it.premiumFrequency) {
                        "MONTHLY" -> it.premiumAmount * 12
                        "QUARTERLY" -> it.premiumAmount * 4
                        "HALF_YEARLY" -> it.premiumAmount * 2
                        else -> it.premiumAmount
                    }
                }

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
                                    Text("All-in-One Insurance Vault", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Annual Premium Outflow: ${FinanceCalculators.formatInr(totalAnnualPremium, masked)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { showAddPolicy = true },
                                    modifier = Modifier.testTag("add_policy_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Policy")
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Health Cover", style = MaterialTheme.typography.labelSmall)
                                        Text(FinanceCalculators.compactInr(totalHealthCover, masked), style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = GainGreen)
                                    }
                                }
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Term Life Cover", style = MaterialTheme.typography.labelSmall)
                                        Text(FinanceCalculators.compactInr(totalTermCover, masked), style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = InfoIndigo)
                                    }
                                }
                            }
                        }
                    }
                }

                if (policies.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.HealthAndSafety,
                            title = "Centralized Health, Term & Vehicle Policies",
                            subtitle = "Track insurer, policy number, sum assured, renewal reminders, and compressed policy document screenshots in one encrypted vault.",
                            actionLabel = "Add First Policy",
                            onAction = { showAddPolicy = true }
                        )
                    }
                } else {
                    items(policies, key = { it.id }) { policy ->
                        InsurancePolicyCard(
                            policy = policy,
                            masked = masked,
                            onEdit = { editingPolicy = policy },
                            onViewDoc = { path -> viewingDoc = path to "${policy.insurerName} — ${policy.planName}" }
                        )
                    }
                }
            }

            VaultTab.ASSETS_DOCS -> {
                item {
                    AssetsAndDocsVaultSection(
                        maintenanceLogs = maintenanceLogs,
                        documents = documentVaultItems,
                        masked = masked,
                        onSaveMaintenance = { log, alsoExp ->
                            viewModel.saveMaintenanceLog(log, alsoLogExpense = alsoExp)
                        },
                        onDeleteMaintenance = { viewModel.deleteMaintenanceLog(it) },
                        onSaveDocument = { viewModel.saveDocumentVaultItem(it) },
                        onDeleteDocument = { viewModel.deleteDocumentVaultItem(it) },
                        onCompressAttachment = { uri, prefix -> viewModel.compressAttachment(uri, prefix) },
                        onViewAttachment = { path, title -> viewingDoc = path to title },
                        onConfirmSensitiveAction = onConfirmSensitiveAction
                    )
                }
            }

            VaultTab.TAX_ESTIMATOR -> {
                item {
                    val taxPack = remember(salaryEntries, extraIncomes, investments, policies, loans, capitalGainsDividends) {
                        com.example.domain.TaxAndInsightsEngine.computeTaxDeductionPack(
                            salaryEntries = salaryEntries,
                            extraIncomes = extraIncomes,
                            investments = investments,
                            insurancePolicies = policies,
                            loans = loans,
                            capitalGainsDividends = capitalGainsDividends
                        )
                    }
                    TaxDeductionPackCard(
                        pack = taxPack,
                        masked = masked,
                        onExportCaTaxPdf = {
                            onConfirmSensitiveAction("Verify identity to export CA Tax Summary Pack PDF") {
                                val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
                                runCatching { exportCaTaxPdfLauncher.launch("CA_Tax_Summary_Pack_$stamp.pdf") }
                                    .onFailure { viewModel.showMessage("PDF picker unavailable.") }
                            }
                        }
                    )
                }
                item {
                    val autoTaxInput = remember(salaryEntries, extraIncomes, investments, policies, loans, bankAccounts) {
                        AdvancedFinanceCalculators.autoEstimateTaxInput(
                            salaryEntries = salaryEntries,
                            extraIncomes = extraIncomes,
                            investments = investments,
                            insurancePolicies = policies,
                            loans = loans,
                            bankAccounts = bankAccounts
                        )
                    }
                    IndiaTaxEstimatorCard(autoInput = autoTaxInput, masked = masked)
                }
            }

            VaultTab.SIP_FIRE_CALC -> {
                item {
                    SinkingFundsSection(
                        funds = sinkingFunds,
                        masked = masked,
                        onSaveFund = { viewModel.saveSinkingFund(it) },
                        onDepositFund = { fund, amt, alsoExp ->
                            viewModel.depositToSinkingFund(fund, amt, alsoExp)
                        },
                        onDeleteFund = { viewModel.deleteSinkingFund(it) }
                    )
                }
                item {
                    LifeGoalsCorpusPlannerCard(
                        masked = masked,
                        defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
                        defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
                        onSaveGoal = { goal -> viewModel.saveFinancialGoal(goal) }
                    )
                }
                item {
                    val existingCorpus = remember(investments) {
                        investments.sumOf { FinanceCalculators.investmentEffectiveValue(it) }
                    }
                    SipSwpFireSuiteCard(existingCorpus = existingCorpus, masked = masked)
                }
            }

            VaultTab.RD_CALC -> {
                item {
                    RdCalculatorCard(
                        onSaveAsRd = { rd -> viewModel.saveInvestment(rd) }
                    )
                }
            }

            VaultTab.INTEREST_CALC -> {
                item { InterestCalculatorCard() }
            }

            VaultTab.EMI_CALC -> {
                item { EmiLoanSuiteCard() }
            }
        }
    }

    if (showAddPolicy || editingPolicy != null) {
        AddEditPolicyDialog(
            existing = editingPolicy,
            viewModel = viewModel,
            onDismiss = { showAddPolicy = false; editingPolicy = null }
        )
    }

    viewingDoc?.let { (path, title) ->
        AttachmentViewerDialog(imagePath = path, title = title, onDismiss = { viewingDoc = null })
    }
}

@Composable
private fun InsurancePolicyCard(
    policy: InsurancePolicyEntity,
    masked: Boolean,
    onEdit: () -> Unit,
    onViewDoc: (String) -> Unit
) {
    val daysToRenewal = TimeUnit.MILLISECONDS.toDays(policy.nextRenewalMillis - System.currentTimeMillis())
    val badgeColor = when (policy.policyType) {
        "HEALTH" -> GainGreen
        "TERM_LIFE" -> InfoIndigo
        "VEHICLE" -> WarningAmber
        else -> VioletCrypto
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                StatusPill(policy.policyType.replace('_', ' '), badgeColor)
                StatusPill(
                    text = if (daysToRenewal >= 0) "Renews in ${daysToRenewal}d" else "Renewal Overdue",
                    color = if (daysToRenewal in 0..30 || daysToRenewal < 0) LossRed else MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BankLogoBadge(
                    bankCode = "CUSTOM",
                    bankName = policy.insurerName,
                    size = 36.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("${policy.insurerName} • ${policy.planName}", style = MaterialTheme.typography.titleMedium)
                    Text("Policy #${policy.policyNumber} • Covered: ${policy.coveredMember}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(FinanceCalculators.compactInr(policy.sumAssured, masked), style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                    Text("Sum Assured", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Premium: ${FinanceCalculators.formatInr(policy.premiumAmount, masked)} (${policy.premiumFrequency})",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle)
                )
                if (!policy.policyImagePath.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { onViewDoc(policy.policyImagePath) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = "View policy attachment", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Policy Copy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InterestCalculatorCard() {
    var isCompound by remember { mutableStateOf(false) }
    var principalText by remember { mutableStateOf("100000") }
    var rateText by remember { mutableStateOf("1.5") }
    var rupeesPer100Mode by remember { mutableStateOf(true) }
    var useDatesMode by remember { mutableStateOf(true) }

    val todayMillis = remember { System.currentTimeMillis() }
    val oneYearAgoMillis = remember {
        java.util.Calendar.getInstance().apply {
            timeInMillis = todayMillis
            add(java.util.Calendar.YEAR, -1)
        }.timeInMillis
    }
    var fromDateMillis by remember { mutableLongStateOf(oneYearAgoMillis) }
    var toDateMillis by remember { mutableLongStateOf(todayMillis) }
    var fromDateText by remember { mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(oneYearAgoMillis)) }
    var toDateText by remember { mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(todayMillis)) }
    var pickingDateTarget by remember { mutableStateOf<String?>(null) } // "FROM" or "TO"

    var compFreq by remember { mutableIntStateOf(1) } // 1=Yearly, 2=Half-Yr, 4=Quarterly, 12=Monthly
    var yearsText by remember { mutableStateOf("1") }
    var monthsText by remember { mutableStateOf("0") }
    var daysText by remember { mutableStateOf("0") }

    val resolvedFrom = FinanceCalculators.parseDateDdMmYyyy(fromDateText) ?: fromDateMillis
    val resolvedTo = FinanceCalculators.parseDateDdMmYyyy(toDateText) ?: toDateMillis
    val (ymdDiff, dateYears) = FinanceCalculators.dateRangeBreakdown(resolvedFrom, resolvedTo)

    val totalYears = if (useDatesMode) {
        dateYears
    } else {
        (yearsText.toDoubleOrNull() ?: 0.0) +
            (monthsText.toDoubleOrNull() ?: 0.0) / 12.0 +
            (daysText.toDoubleOrNull() ?: 0.0) / 365.0
    }

    val principalVal = principalText.toDoubleOrNull() ?: 0.0
    val rateVal = rateText.toDoubleOrNull() ?: 0.0
    val (interest, total) = FinanceCalculators.calculateInterest(
        principal = principalVal,
        rateInput = rateVal,
        isRupeesPer100PerMonth = rupeesPer100Mode,
        totalYears = totalYears,
        isCompound = isCompound,
        compoundingPeriodsPerYear = compFreq
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Interest Calculator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            // Simple Interest vs Compound Interest tabs
            CleanTabStrip(
                tabs = listOf("Simple Interest", "Compound Interest"),
                selectedIndex = if (isCompound) 1 else 0,
                onSelect = { isCompound = it == 1 },
                scrollable = false
            )

            OutlinedTextField(
                value = principalText,
                onValueChange = { principalText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Principal Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("calc_principal_input")
            )

            // Interest Type: rupees vs % (percentage)
            Text("Interest Type", style = MaterialTheme.typography.labelLarge)
            CleanTabStrip(
                tabs = listOf("₹ Rupees (/100/mo)", "% Percentage (p.a.)"),
                selectedIndex = if (rupeesPer100Mode) 0 else 1,
                onSelect = { rupeesPer100Mode = it == 0 },
                scrollable = false
            )

            OutlinedTextField(
                value = rateText,
                onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text(if (rupeesPer100Mode) "Interest (₹ per ₹100 / month)" else "Interest Rate (% per annum)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("calc_rate_input")
            )

            // Dates vs Duration toggle
            CleanTabStrip(
                tabs = listOf("Dates (From–To)", "Duration (Y/M/D)"),
                selectedIndex = if (useDatesMode) 0 else 1,
                onSelect = { useDatesMode = it == 0 },
                scrollable = false
            )

            if (useDatesMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromDateText,
                        onValueChange = {
                            fromDateText = it
                            FinanceCalculators.parseDateDdMmYyyy(it)?.let { ms -> fromDateMillis = ms }
                        },
                        label = { Text("From Date") },
                        trailingIcon = {
                            IconButton(onClick = { pickingDateTarget = "FROM" }) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick from date")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = toDateText,
                        onValueChange = {
                            toDateText = it
                            FinanceCalculators.parseDateDdMmYyyy(it)?.let { ms -> toDateMillis = ms }
                        },
                        label = { Text("To Date") },
                        trailingIcon = {
                            IconButton(onClick = { pickingDateTarget = "TO" }) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick to date")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "Duration: ${ymdDiff.first} yr, ${ymdDiff.second} mo, ${ymdDiff.third} day(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(yearsText, { yearsText = it.filter(Char::isDigit) }, label = { Text("Years") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(monthsText, { monthsText = it.filter(Char::isDigit) }, label = { Text("Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(daysText, { daysText = it.filter(Char::isDigit) }, label = { Text("Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
            }

            if (isCompound) {
                Text("Compounding Frequency", style = MaterialTheme.typography.labelLarge)
                val freqOptions = listOf(1 to "Yearly", 2 to "Half-Yr", 4 to "Quarterly", 12 to "Monthly")
                CleanTabStrip(
                    tabs = freqOptions.map { it.second },
                    selectedIndex = freqOptions.indexOfFirst { it.first == compFreq }.coerceAtLeast(0),
                    onSelect = { compFreq = freqOptions[it].first },
                    scrollable = false
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        principalText = ""
                        rateText = ""
                        yearsText = "0"
                        monthsText = "0"
                        daysText = "0"
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Clear")
                }
                FilledTonalButton(
                    onClick = {
                        principalText = "100000"
                        rateText = if (rupeesPer100Mode) "1.5" else "12"
                        yearsText = "1"
                        monthsText = "0"
                        daysText = "0"
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Reset Sample")
                }
            }

            // Result Card
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Principal", style = MaterialTheme.typography.bodySmall)
                        Text(FinanceCalculators.formatInr(principalVal, showDecimals = true), style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Interest Earned", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            FinanceCalculators.formatInr(interest, showDecimals = true),
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            color = GainGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Payable / Receivable", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            FinanceCalculators.formatInr(total, showDecimals = true),
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (rupeesPer100Mode && rateVal > 0.0) {
                        Text(
                            "Equivalent Annual Rate: ${"%.2f".format(rateVal * 12.0)}% p.a.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    pickingDateTarget?.let { target ->
        val initial = if (target == "FROM") resolvedFrom else resolvedTo
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { pickingDateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        if (target == "FROM") {
                            fromDateMillis = picked
                            fromDateText = FinanceCalculators.formatDateDdMmYyyy(picked)
                        } else {
                            toDateMillis = picked
                            toDateText = FinanceCalculators.formatDateDdMmYyyy(picked)
                        }
                    }
                    pickingDateTarget = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDateTarget = null }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RdCalculatorCard(
    onSaveAsRd: (InvestmentEntity) -> Unit
) {
    val todayMillis = remember { System.currentTimeMillis() }
    var monthlyText by remember { mutableStateOf("5000") }
    var rateText by remember { mutableStateOf("7.25") }
    var tenureText by remember { mutableStateOf("24") }
    var tenureInYears by remember { mutableStateOf(false) }
    var compFreq by remember { mutableStateOf("QUARTERLY") }
    var startMillis by remember { mutableLongStateOf(todayMillis) }
    var startDateText by remember { mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(todayMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showYearBreakdown by remember { mutableStateOf(false) }

    val monthlyVal = monthlyText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val rateVal = rateText.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: 0.0
    val rawTenure = tenureText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val totalMonths = (if (tenureInYears) rawTenure * 12 else rawTenure).coerceIn(0, 360)

    val resolvedStart = FinanceCalculators.parseDateDdMmYyyy(startDateText) ?: startMillis
    val maturityMillis = remember(resolvedStart, totalMonths) {
        if (totalMonths > 0) FinanceCalculators.addCalendarMonths(resolvedStart, totalMonths) else resolvedStart
    }

    val rdResult = remember(monthlyVal, rateVal, compFreq, totalMonths) {
        FinanceCalculators.calculateRdForMonths(
            monthlyDeposit = monthlyVal,
            annualRatePercent = rateVal,
            compoundingFrequency = compFreq,
            totalMonths = totalMonths
        )
    }

    val effectiveGainPct = if (rdResult.totalTargetDeposit > 0.0) {
        (rdResult.totalInterestAtMaturity / rdResult.totalTargetDeposit) * 100.0
    } else 0.0
    val investedShare = if (rdResult.maturityValue > 0.0) {
        (rdResult.totalTargetDeposit / rdResult.maturityValue).toFloat().coerceIn(0f, 1f)
    } else 1f

    val depositPresets = listOf(1000, 2000, 5000, 10000, 25000)
    val ratePresets = listOf("6.5", "7.0", "7.25", "7.5", "8.0")
    val monthPresets = listOf(6, 12, 18, 24, 36, 60)
    val freqOptions = listOf(
        "QUARTERLY" to "Quarterly",
        "MONTHLY" to "Monthly",
        "HALF_YEARLY" to "Half-Yr",
        "YEARLY" to "Yearly"
    )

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
                    Text("RD Maturity Calculator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Recurring Deposit returns with Indian bank compounding",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (totalMonths >= 12 && totalMonths % 12 == 0) "${totalMonths / 12} Yr" else "${totalMonths} Mo",
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Monthly Deposit
            OutlinedTextField(
                value = monthlyText,
                onValueChange = { monthlyText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Monthly Deposit (${FinanceCalculators.activeCurrencySymbol})") },
                leadingIcon = { Icon(Icons.Rounded.Savings, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("rd_calc_monthly_input")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(depositPresets) { preset ->
                    val selected = monthlyVal.toInt() == preset
                    FilterChip(
                        selected = selected,
                        onClick = { monthlyText = preset.toString() },
                        label = { Text(FinanceCalculators.compactInr(preset.toDouble())) }
                    )
                }
            }

            // Interest Rate
            OutlinedTextField(
                value = rateText,
                onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Interest Rate (% per annum)") },
                leadingIcon = { Icon(Icons.Rounded.Percent, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("rd_calc_rate_input")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ratePresets) { preset ->
                    FilterChip(
                        selected = rateText == preset,
                        onClick = { rateText = preset },
                        label = { Text("$preset%") }
                    )
                }
            }

            // Tenure Input + Months/Years toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = tenureText,
                    onValueChange = { tenureText = it.filter(Char::isDigit).take(3) },
                    label = { Text(if (tenureInYears) "Tenure (Years)" else "Tenure (Months)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("rd_calc_tenure_input")
                )
                FilterChip(
                    selected = !tenureInYears,
                    onClick = {
                        if (tenureInYears) {
                            tenureInYears = false
                            tenureText = (rawTenure * 12).coerceAtMost(360).toString()
                        }
                    },
                    label = { Text("Mo") }
                )
                FilterChip(
                    selected = tenureInYears,
                    onClick = {
                        if (!tenureInYears) {
                            tenureInYears = true
                            tenureText = (rawTenure / 12).coerceAtLeast(1).toString()
                        }
                    },
                    label = { Text("Yr") }
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(monthPresets) { months ->
                    val selected = totalMonths == months
                    val label = if (months >= 12 && months % 12 == 0) "${months / 12} Yr (${months}m)" else "$months Mo"
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (tenureInYears && months % 12 == 0) {
                                tenureText = (months / 12).toString()
                            } else {
                                tenureInYears = false
                                tenureText = months.toString()
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }

            // Compounding Frequency
            Text("Compounding Frequency", style = MaterialTheme.typography.labelLarge)
            CleanTabStrip(
                tabs = freqOptions.map { it.second },
                selectedIndex = freqOptions.indexOfFirst { it.first == compFreq }.coerceAtLeast(0),
                onSelect = { compFreq = freqOptions[it].first },
                scrollable = false
            )

            // Start Date & Auto Maturity Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = startDateText,
                    onValueChange = {
                        startDateText = it
                        FinanceCalculators.parseDateDdMmYyyy(it)?.let { ms -> startMillis = ms }
                    },
                    label = { Text("Start Date") },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick RD start date")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            "Maturity Date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            FinanceCalculators.formatDateDdMmYyyy(maturityMillis),
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Clear / Reset buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        monthlyText = ""
                        rateText = ""
                        tenureText = ""
                    },
                    modifier = Modifier.weight(1f).testTag("rd_calc_clear_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Clear")
                }
                FilledTonalButton(
                    onClick = {
                        monthlyText = "5000"
                        rateText = "7.25"
                        tenureInYears = false
                        tenureText = "24"
                        compFreq = "QUARTERLY"
                    },
                    modifier = Modifier.weight(1f).testTag("rd_calc_reset_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Reset Sample")
                }
            }

            // Live Result Card
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Maturity Value", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            FinanceCalculators.formatInr(rdResult.maturityValue, showDecimals = true),
                            style = MaterialTheme.typography.titleLarge.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Invested vs Interest visual split bar
                    if (rdResult.maturityValue > 0.0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(GainGreen)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(investedShare)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Total Invested (${rdResult.totalMonths} installments)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            FinanceCalculators.formatInr(rdResult.totalTargetDeposit, showDecimals = true),
                            style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Interest Earned", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "+${FinanceCalculators.formatInr(rdResult.totalInterestAtMaturity, showDecimals = true)}",
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            color = GainGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Absolute Gain: +${"%.2f".format(effectiveGainPct)}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = GainGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Matures ${FinanceCalculators.formatDateDdMmYyyy(maturityMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Optional Year-by-Year Growth Breakdown
            if (totalMonths >= 12 && monthlyVal > 0.0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showYearBreakdown = !showYearBreakdown }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Yearly Milestone Breakdown",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        if (showYearBreakdown) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showYearBreakdown) "Hide breakdown" else "Show breakdown",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (showYearBreakdown) {
                    val milestones = remember(totalMonths) {
                        buildList {
                            var m = 12
                            while (m < totalMonths) {
                                add(m)
                                m += 12
                            }
                            add(totalMonths)
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("Month", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.7f), fontWeight = FontWeight.Bold)
                                Text("Invested", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Text("Interest", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Text("Value", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.1f), fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider()
                            milestones.forEach { m ->
                                val snap = FinanceCalculators.calculateRdForMonths(monthlyVal, rateVal, compFreq, m)
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text("${m}m", style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), modifier = Modifier.weight(0.7f))
                                    Text(FinanceCalculators.compactInr(snap.totalTargetDeposit), style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), modifier = Modifier.weight(1f))
                                    Text(FinanceCalculators.compactInr(snap.totalInterestAtMaturity), style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), color = GainGreen, modifier = Modifier.weight(1f))
                                    Text(FinanceCalculators.compactInr(snap.maturityValue), style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.1f))
                                }
                            }
                        }
                    }
                }
            }

            // 1-Tap Save to Wealth (FDs, RDs & Bonds)
            Button(
                onClick = {
                    val tenureLabel = if (totalMonths >= 12 && totalMonths % 12 == 0) {
                        "${totalMonths / 12}Y"
                    } else {
                        "${totalMonths}M"
                    }
                    onSaveAsRd(
                        InvestmentEntity(
                            assetClass = "RD",
                            name = "RD ${FinanceCalculators.compactInr(monthlyVal)}/mo ($tenureLabel @ ${rateText}%)",
                            investedAmount = rdResult.totalTargetDeposit,
                            currentValue = rdResult.maturityValue,
                            interestRate = rateVal,
                            compoundingFrequency = compFreq,
                            startDateMillis = resolvedStart,
                            maturityDateMillis = maturityMillis,
                            monthlySipAmount = monthlyVal,
                            notes = "Created from RD Calculator ($totalMonths months, $compFreq compounding)"
                        )
                    )
                },
                enabled = monthlyVal > 0.0 && totalMonths > 0,
                modifier = Modifier.fillMaxWidth().testTag("rd_calc_save_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save RD to Wealth Portfolio")
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = resolvedStart)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        startMillis = picked
                        startDateText = FinanceCalculators.formatDateDdMmYyyy(picked)
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun EmiLoanSuiteCard() {
    var subMode by remember { mutableIntStateOf(0) } // 0 = EMI Calc, 1 = Part Payment, 2 = EMI Compare

    // EMI Calculator state
    var loanAmt by remember { mutableStateOf("1000000") }
    var loanRate by remember { mutableStateOf("8.5") }
    var tenureVal by remember { mutableStateOf("10") }
    var tenureInYears by remember { mutableStateOf(true) }

    // Part Payment state
    var ppOutstanding by remember { mutableStateOf("1000000") }
    var ppRate by remember { mutableStateOf("8.5") }
    var ppTenure by remember { mutableStateOf("10") }
    var ppTenureInYears by remember { mutableStateOf(true) }
    var ppAmount by remember { mutableStateOf("200000") }
    var ppReduceEmi by remember { mutableStateOf(true) } // true = Reduce EMI, false = Reduce Tenure

    // EMI Comparison state
    var c1Amt by remember { mutableStateOf("1000000") }
    var c1Rate by remember { mutableStateOf("8.5") }
    var c1Tenure by remember { mutableStateOf("10") }
    var c1InYears by remember { mutableStateOf(true) }

    var c2Amt by remember { mutableStateOf("1000000") }
    var c2Rate by remember { mutableStateOf("9.25") }
    var c2Tenure by remember { mutableStateOf("10") }
    var c2InYears by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("EMI & Loan Suite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            CleanTabStrip(
                tabs = listOf("EMI Calc", "Part Payment", "EMI Compare"),
                selectedIndex = subMode,
                onSelect = { subMode = it },
                scrollable = false
            )

            when (subMode) {
                0 -> {
                    val p = loanAmt.toDoubleOrNull() ?: 0.0
                    val r = loanRate.toDoubleOrNull() ?: 0.0
                    val rawT = (tenureVal.toIntOrNull() ?: 1).coerceAtLeast(1)
                    val months = if (tenureInYears) rawT * 12 else rawT
                    val (emi, totalInt, totalPay) = FinanceCalculators.calculateEmi(p, r, months)

                    OutlinedTextField(loanAmt, { loanAmt = it.filter(Char::isDigit) }, label = { Text("Loan Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(loanRate, { loanRate = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Interest Rate (% p.a.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(tenureVal, { tenureVal = it.filter(Char::isDigit) }, label = { Text("Loan Tenure") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        FilterChip(selected = tenureInYears, onClick = { tenureInYears = true }, label = { Text("Years") })
                        FilterChip(selected = !tenureInYears, onClick = { tenureInYears = false }, label = { Text("Months") })
                    }

                    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Monthly EMI: ${FinanceCalculators.formatInr(emi)}", style = MaterialTheme.typography.titleLarge.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("Total Interest: ${FinanceCalculators.formatInr(totalInt)}", style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle), color = LossRed)
                            Text("Total Payment ($months EMIs): ${FinanceCalculators.formatInr(totalPay)}", style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                1 -> {
                    val outP = ppOutstanding.toDoubleOrNull() ?: 0.0
                    val r = ppRate.toDoubleOrNull() ?: 0.0
                    val rawRem = (ppTenure.toIntOrNull() ?: 1).coerceAtLeast(1)
                    val remMonths = if (ppTenureInYears) rawRem * 12 else rawRem
                    val pp = (ppAmount.toDoubleOrNull() ?: 0.0).coerceIn(0.0, outP)

                    val (origEmi, origInt, _) = FinanceCalculators.calculateEmi(outP, r, remMonths)
                    val (reducedEmi, reducedEmiInt, _) = FinanceCalculators.calculateEmi((outP - pp).coerceAtLeast(0.0), r, remMonths)
                    val reduceTenureRes = FinanceCalculators.calculatePartPaymentReduceTenure(outP, r, remMonths, pp)
                    val newTenureMonths = reduceTenureRes[0].toInt()
                    val tenureIntSaved = reduceTenureRes[2]
                    val monthsSaved = reduceTenureRes[3].toInt()

                    OutlinedTextField(ppOutstanding, { ppOutstanding = it.filter(Char::isDigit) }, label = { Text("Outstanding Loan Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(ppRate, { ppRate = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Interest Rate (% p.a.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(ppTenure, { ppTenure = it.filter(Char::isDigit) }, label = { Text("Remaining Tenure") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        FilterChip(selected = ppTenureInYears, onClick = { ppTenureInYears = true }, label = { Text("Years") })
                        FilterChip(selected = !ppTenureInYears, onClick = { ppTenureInYears = false }, label = { Text("Months") })
                    }
                    OutlinedTextField(ppAmount, { ppAmount = it.filter(Char::isDigit) }, label = { Text("Part Payment Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())

                    Text("Reduction Type", style = MaterialTheme.typography.labelLarge)
                    CleanTabStrip(
                        tabs = listOf("Reduce EMI", "Reduce Tenure"),
                        selectedIndex = if (ppReduceEmi) 0 else 1,
                        onSelect = { ppReduceEmi = it == 0 },
                        scrollable = false
                    )

                    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (ppReduceEmi) {
                                Text("Original EMI: ${FinanceCalculators.formatInr(origEmi)} → New EMI: ${FinanceCalculators.formatInr(reducedEmi)}", style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                                Text("Monthly Savings: ${FinanceCalculators.formatInr((origEmi - reducedEmi).coerceAtLeast(0.0))}/mo", style = MaterialTheme.typography.bodyMedium, color = GainGreen, fontWeight = FontWeight.SemiBold)
                                Text("Total Interest Saved: ${FinanceCalculators.formatInr((origInt - reducedEmiInt).coerceAtLeast(0.0))}", style = MaterialTheme.typography.bodyMedium, color = GainGreen, fontWeight = FontWeight.Bold)
                            } else {
                                Text("EMI Unchanged: ${FinanceCalculators.formatInr(origEmi)}/mo", style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                                Text("Tenure Drops: $remMonths mo → $newTenureMonths mo (Saves $monthsSaved months!)", style = MaterialTheme.typography.bodyMedium, color = GainGreen, fontWeight = FontWeight.SemiBold)
                                Text("Total Interest Saved: ${FinanceCalculators.formatInr(tenureIntSaved)}", style = MaterialTheme.typography.bodyMedium, color = GainGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                2 -> {
                    val m1 = ((c1Tenure.toIntOrNull() ?: 1).coerceAtLeast(1)) * (if (c1InYears) 12 else 1)
                    val m2 = ((c2Tenure.toIntOrNull() ?: 1).coerceAtLeast(1)) * (if (c2InYears) 12 else 1)
                    val (emi1, int1, tot1) = FinanceCalculators.calculateEmi(c1Amt.toDoubleOrNull() ?: 0.0, c1Rate.toDoubleOrNull() ?: 0.0, m1)
                    val (emi2, int2, tot2) = FinanceCalculators.calculateEmi(c2Amt.toDoubleOrNull() ?: 0.0, c2Rate.toDoubleOrNull() ?: 0.0, m2)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Loan 1 Card
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Loan 1", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                OutlinedTextField(c1Amt, { c1Amt = it.filter(Char::isDigit) }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                OutlinedTextField(c1Rate, { c1Rate = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Rate %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                                OutlinedTextField(c1Tenure, { c1Tenure = it.filter(Char::isDigit) }, label = { Text(if (c1InYears) "Years" else "Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                FilterChip(selected = c1InYears, onClick = { c1InYears = !c1InYears }, label = { Text(if (c1InYears) "Yr" else "Mo") })
                            }
                        }
                        // Loan 2 Card
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Loan 2", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfoIndigo)
                                OutlinedTextField(c2Amt, { c2Amt = it.filter(Char::isDigit) }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                OutlinedTextField(c2Rate, { c2Rate = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Rate %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                                OutlinedTextField(c2Tenure, { c2Tenure = it.filter(Char::isDigit) }, label = { Text(if (c2InYears) "Years" else "Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                FilterChip(selected = c2InYears, onClick = { c2InYears = !c2InYears }, label = { Text(if (c2InYears) "Yr" else "Mo") })
                            }
                        }
                    }

                    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("EMI", style = MaterialTheme.typography.labelMedium)
                                Text("${FinanceCalculators.formatInr(emi1)}  vs  ${FinanceCalculators.formatInr(emi2)}", style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Interest", style = MaterialTheme.typography.labelMedium)
                                Text("${FinanceCalculators.compactInr(int1)}  vs  ${FinanceCalculators.compactInr(int2)}", style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total Pay", style = MaterialTheme.typography.labelMedium)
                                Text("${FinanceCalculators.compactInr(tot1)}  vs  ${FinanceCalculators.compactInr(tot2)}", style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle))
                            }
                            HorizontalDivider()
                            val better = if (int1 <= int2) "Loan 1" else "Loan 2"
                            Text(
                                "$better saves ${FinanceCalculators.formatInr(kotlin.math.abs(int2 - int1))} in total interest!",
                                style = MaterialTheme.typography.labelLarge,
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

@Composable
private fun AddEditPolicyDialog(
    existing: InsurancePolicyEntity?,
    viewModel: DhanVaultViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var policyType by remember { mutableStateOf(existing?.policyType ?: "HEALTH") }
    var insurer by remember { mutableStateOf(existing?.insurerName ?: "") }
    var plan by remember { mutableStateOf(existing?.planName ?: "") }
    var policyNum by remember { mutableStateOf(existing?.policyNumber ?: "") }
    var sumAssured by remember { mutableStateOf(existing?.sumAssured?.toLong()?.toString() ?: "") }
    var premium by remember { mutableStateOf(existing?.premiumAmount?.toLong()?.toString() ?: "") }
    var frequency by remember { mutableStateOf(existing?.premiumFrequency ?: "ANNUAL") }
    var renewalDays by remember { mutableStateOf("365") }
    var covered by remember { mutableStateOf(existing?.coveredMember ?: "Self") }
    var docPath by remember { mutableStateOf(existing?.policyImagePath) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = viewModel.compressAttachment(uri, "policy")
                if (saved != null) {
                    docPath = saved
                    viewModel.showMessage("Policy screenshot compressed & attached.")
                }
            }
        }
    }

    val policyTypes = listOf("HEALTH", "TERM_LIFE", "VEHICLE", "GENERAL")
    val policyLabels = listOf("Health", "Term Life", "Vehicle", "General")
    val freqs = listOf("ANNUAL", "HALF_YEARLY", "QUARTERLY", "MONTHLY")

    FullBoxThemedDialog(
        title = if (existing == null) "Add Insurance Policy" else "Edit Insurance Policy",
        subtitle = "Store Health, Term Life & Vehicle policies with renewal reminders & compressed copy",
        onDismiss = onDismiss,
        confirmLabel = "Save Policy",
        onConfirm = {
            val days = (renewalDays.toLongOrNull() ?: 365L).coerceAtLeast(1L)
            val renewMillis = existing?.nextRenewalMillis ?: (System.currentTimeMillis() + days * 24 * 3600 * 1000L)
            viewModel.saveInsurancePolicy(
                InsurancePolicyEntity(
                    id = existing?.id ?: 0,
                    policyType = policyType,
                    insurerName = insurer.ifBlank { "Insurer" },
                    planName = plan.ifBlank { policyType },
                    policyNumber = policyNum.ifBlank { "N/A" },
                    sumAssured = sumAssured.toDoubleOrNull() ?: 0.0,
                    premiumAmount = premium.toDoubleOrNull() ?: 0.0,
                    premiumFrequency = frequency,
                    nextRenewalMillis = renewMillis,
                    coveredMember = covered.ifBlank { "Self" },
                    policyImagePath = docPath
                )
            )
            onDismiss()
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { viewModel.deleteInsurancePolicy(existing.id); onDismiss() } } else null
    ) {
        Text("Policy Category", style = MaterialTheme.typography.labelLarge)
        CleanTabStrip(
            tabs = policyLabels,
            selectedIndex = policyTypes.indexOf(policyType).coerceAtLeast(0),
            onSelect = { policyType = policyTypes[it] },
            scrollable = false
        )
        OutlinedTextField(insurer, { insurer = it }, label = { Text("Insurer (e.g. HDFC ERGO, LIC, Max)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(plan, { plan = it }, label = { Text("Plan Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(policyNum, { policyNum = it }, label = { Text("Policy Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(sumAssured, { sumAssured = it.filter(Char::isDigit) }, label = { Text("Sum Assured (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(premium, { premium = it.filter(Char::isDigit) }, label = { Text("Premium (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        }
        Text("Premium Frequency", style = MaterialTheme.typography.labelLarge)
        CleanTabStrip(
            tabs = listOf("Annual", "Half-Yr", "Quarterly", "Monthly"),
            selectedIndex = freqs.indexOf(frequency).coerceAtLeast(0),
            onSelect = { frequency = freqs[it] },
            scrollable = false
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(renewalDays, { renewalDays = it.filter(Char::isDigit) }, label = { Text("Renewal in (Days)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(covered, { covered = it }, label = { Text("Covered Member") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedButton(
            onClick = {
                runCatching {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }.onFailure { viewModel.showMessage("Image picker unavailable on this device.") }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (docPath == null) "Attach Policy Screenshot (Compressed)" else "Policy Copy Attached ✓")
        }
    }
}

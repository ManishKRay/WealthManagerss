package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.*
import com.example.domain.FinanceCalculators
import com.example.ui.components.AttachmentViewerDialog
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel
import java.text.SimpleDateFormat
import java.util.*

private enum class SalarySubTab(val label: String) {
    SALARY("Salary"),
    DA_ARREAR("DA Arrear"),
    EXTRA_MISC("Misc / Extra")
}

private const val ALL_FAMILY_KEY = "__ALL_FAMILY__"

@Composable
fun SalaryScreen(viewModel: DhanVaultViewModel) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val members by viewModel.salaryMembers.collectAsStateWithLifecycle()
    val allSalaries by viewModel.salaryEntries.collectAsStateWithLifecycle()
    val allArrears by viewModel.daArrears.collectAsStateWithLifecycle()
    val allExtras by viewModel.extraIncomes.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val masked = prefs.isPrivacyMasked

    val effectiveMembers = remember(members) {
        if (members.isNotEmpty()) members
        else listOf(SalaryMemberEntity(id = 0, name = "Self", relation = "Self", isDefaultSelf = true))
    }

    var selectedMemberName by remember { mutableStateOf("Self") }
    LaunchedEffect(effectiveMembers) {
        val validKeys = effectiveMembers.map { it.name } + ALL_FAMILY_KEY
        if (selectedMemberName !in validKeys) {
            selectedMemberName = effectiveMembers.first().name
        }
    }

    val isAllFamilySelected = selectedMemberName == ALL_FAMILY_KEY
    val activeMember = remember(effectiveMembers, selectedMemberName) {
        if (isAllFamilySelected) null else effectiveMembers.find { it.name == selectedMemberName } ?: effectiveMembers.first()
    }
    val writeTargetMemberName = activeMember?.name ?: "Self"

    var activeSubTab by remember {
        mutableStateOf(
            runCatching { SalarySubTab.valueOf(prefs.lastSalarySubTab) }.getOrDefault(SalarySubTab.SALARY)
        )
    }
    LaunchedEffect(activeSubTab) {
        if (prefs.lastSalarySubTab != activeSubTab.name) {
            viewModel.setLastSalarySubTab(activeSubTab.name)
        }
    }
    var filterFyOnly by remember { mutableStateOf(false) }

    // Dialog states
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<SalaryMemberEntity?>(null) }
    var showPeriodDialog by remember { mutableStateOf(false) }
    var showBulkUpdateDialog by remember { mutableStateOf(false) }
    var showAddSalaryDialog by remember { mutableStateOf(false) }
    var editingSalary by remember { mutableStateOf<SalaryEntryEntity?>(null) }
    var showAddArrearDialog by remember { mutableStateOf(false) }
    var editingArrear by remember { mutableStateOf<DaArrearEntity?>(null) }
    var showAddExtraDialog by remember { mutableStateOf(false) }
    var editingExtra by remember { mutableStateOf<ExtraIncomeEntity?>(null) }
    var viewingSlip by remember { mutableStateOf<Pair<String, String>?>(null) }

    // CSV Import & CSV/PDF Export launchers for Salary + DA Arrear + Extra/Misc bundle
    val importSalaryCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSalaryBundleCsvFromUri(uri, writeTargetMemberName)
        }
    }
    val exportSalaryCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSalaryBundleCsvToUri(uri, if (isAllFamilySelected) null else writeTargetMemberName)
        }
    }
    val exportSalaryPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSalaryBundlePdfToUri(uri, if (isAllFamilySelected) null else writeTargetMemberName)
        }
    }

    val nowCal = remember { Calendar.getInstance() }
    val currentFyStartYear = if (nowCal.get(Calendar.MONTH) >= Calendar.APRIL) nowCal.get(Calendar.YEAR) else nowCal.get(Calendar.YEAR) - 1

    // Member-filtered datasets
    val memberSalaries = remember(allSalaries, selectedMemberName) {
        if (isAllFamilySelected) allSalaries else allSalaries.filter { it.memberName.equals(selectedMemberName, ignoreCase = true) }
    }
    val filteredSalaries = remember(memberSalaries, filterFyOnly) {
        if (!filterFyOnly) memberSalaries else memberSalaries.filter {
            (it.year == currentFyStartYear && it.month >= 4) || (it.year == currentFyStartYear + 1 && it.month <= 3)
        }
    }
    val memberArrears = remember(allArrears, selectedMemberName) {
        if (isAllFamilySelected) allArrears else allArrears.filter { it.memberName.equals(selectedMemberName, ignoreCase = true) }
    }
    val memberExtras = remember(allExtras, selectedMemberName) {
        if (isAllFamilySelected) allExtras else allExtras.filter { it.memberName.equals(selectedMemberName, ignoreCase = true) }
    }

    // Cumulative totals per salary row (chronological order)
    val cumulativeMaps = remember(filteredSalaries) {
        var cGross = 0.0
        var cNet = 0.0
        var cCtc = 0.0
        val map = mutableMapOf<Long, Triple<Double, Double, Double>>()
        filteredSalaries.sortedWith(compareBy<SalaryEntryEntity> { it.year }.thenBy { it.month }).forEach {
            val comp = FinanceCalculators.computeSalary(it)
            cGross += comp.grossPay
            cNet += comp.netInHand
            cCtc += comp.totalCtc
            map[it.id] = Triple(cGross, cNet, cCtc)
        }
        map
    }

    // Career KPI totals
    val salaryGrossTotal = remember(filteredSalaries) { filteredSalaries.sumOf { FinanceCalculators.computeSalary(it).grossPay } }
    val salaryDedTotal = remember(filteredSalaries) { filteredSalaries.sumOf { FinanceCalculators.computeSalary(it).totalDeductions } }
    val salaryNetTotal = remember(filteredSalaries) { filteredSalaries.sumOf { FinanceCalculators.computeSalary(it).netInHand } }
    val salaryEmprNpsTotal = remember(filteredSalaries) { filteredSalaries.sumOf { FinanceCalculators.computeSalary(it).employerNps } }
    val salaryTotalNpsDeposit = remember(filteredSalaries) { filteredSalaries.sumOf { FinanceCalculators.computeSalary(it).totalNpsDeposit } }
    val salaryCtcTotal = remember(filteredSalaries) { filteredSalaries.sumOf { FinanceCalculators.computeSalary(it).totalCtc } }

    val arrearGrossTotal = remember(memberArrears) { memberArrears.sumOf { FinanceCalculators.computeDaArrear(it).grossArrear } }
    val arrearEmpNpsTotal = remember(memberArrears) { memberArrears.sumOf { FinanceCalculators.computeDaArrear(it).employeeNps } }
    val arrearNetTotal = remember(memberArrears) { memberArrears.sumOf { FinanceCalculators.computeDaArrear(it).netCashInHand } }
    val arrearEmprNpsTotal = remember(memberArrears) { memberArrears.sumOf { FinanceCalculators.computeDaArrear(it).employerNps } }

    val extraTotal = remember(memberExtras) { memberExtras.sumOf { it.amount } }
    val extraAvg = if (memberExtras.isNotEmpty()) extraTotal / memberExtras.size else 0.0
    val extraTaxableTotal = remember(memberExtras) { memberExtras.filter { it.isTaxable }.sumOf { it.amount } }

    val grandTotalReceived = salaryNetTotal + arrearNetTotal + extraTotal

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
    ) {
        // 1. Self & Family Member Tab Switcher + "+ Add Member"
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(effectiveMembers, key = { "mem_${it.id}_${it.name}" }) { mem ->
                    val selected = selectedMemberName == mem.name
                    FilterChip(
                        selected = selected,
                        onClick = { selectedMemberName = mem.name },
                        leadingIcon = {
                            Icon(
                                imageVector = if (mem.isDefaultSelf) Icons.Rounded.Person else Icons.Rounded.Group,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = mem.name,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("salary_member_tab_${mem.name.lowercase()}")
                    )
                }
                if (effectiveMembers.size > 1) {
                    item {
                        FilterChip(
                            selected = isAllFamilySelected,
                            onClick = { selectedMemberName = ALL_FAMILY_KEY },
                            leadingIcon = { Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Family Total", fontWeight = if (isAllFamilySelected) FontWeight.Bold else FontWeight.Medium) },
                            modifier = Modifier.testTag("salary_member_tab_all")
                        )
                    }
                }
                item {
                    AssistChip(
                        onClick = { showAddMemberDialog = true },
                        leadingIcon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Add Member") },
                        modifier = Modifier.testTag("salary_add_member_btn")
                    )
                }
            }
        }

        // 2. Total Received Hero + Manual Joining Date + Export CSV / PDF Card
        item {
            val memberLabel = if (isAllFamilySelected) "All Family Members" else (activeMember?.name ?: "Self")
            val joiningText = if (isAllFamilySelected) {
                "${effectiveMembers.size} family member profiles combined"
            } else if ((activeMember?.joiningDateMillis ?: 0L) > 0L) {
                val jMs = activeMember!!.joiningDateMillis
                val (ymd, _) = FinanceCalculators.dateRangeBreakdown(jMs, System.currentTimeMillis())
                val tenure = buildString {
                    if (ymd.first > 0) append("${ymd.first}y ")
                    if (ymd.second > 0) append("${ymd.second}m")
                    if (ymd.first == 0 && ymd.second == 0) append("${ymd.third}d")
                }.trim()
                "Joined ${FinanceCalculators.formatDateDdMmYyyy(jMs)}" + if (tenure.isNotEmpty()) " • $tenure" else ""
            } else {
                "Tap edit to set manual joining date"
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.80f),
                                    Color(0xFF0A2A24)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$memberLabel • TOTAL RECEIVED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                                Text(
                                    text = FinanceCalculators.formatInr(grandTotalReceived, masked, showDecimals = true),
                                    style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable(enabled = !isAllFamilySelected && activeMember != null) {
                                            editingMember = activeMember
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.Event, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = joiningText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!isAllFamilySelected) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit joining date", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                            if (!isAllFamilySelected && activeMember?.designation?.isNotBlank() == true) {
                                Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = activeMember.designation,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Breakdown of Salary Net + DA Arrear Net + Extra Misc
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HeroPillTile("Salary Net", FinanceCalculators.compactInr(salaryNetTotal, masked), Modifier.weight(1f))
                            HeroPillTile("DA Arrear", FinanceCalculators.compactInr(arrearNetTotal, masked), Modifier.weight(1f))
                            HeroPillTile("Misc / Extra", FinanceCalculators.compactInr(extraTotal, masked), Modifier.weight(1f))
                        }

                        // Import CSV (CSV / Google Sheets XLSX) & Export CSV (with Auto-Formulas) & PDF
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        runCatching {
                                            importSalaryCsvLauncher.launch(
                                                arrayOf(
                                                    "text/csv",
                                                    "text/comma-separated-values",
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                    "text/plain",
                                                    "*/*"
                                                )
                                            )
                                        }.onFailure { viewModel.showMessage("CSV import unavailable.") }
                                    }
                                    .testTag("salary_import_csv_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = "Import CSV", tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import CSV", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                        val safeName = memberLabel.replace(" ", "_")
                                        runCatching { exportSalaryCsvLauncher.launch("WealthManager_Salary_${safeName}_$stamp.csv") }
                                            .onFailure { viewModel.showMessage("CSV export unavailable.") }
                                    }
                                    .testTag("salary_export_csv_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.TableChart, contentDescription = "Export CSV", tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export CSV", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                        val safeName = memberLabel.replace(" ", "_")
                                        runCatching { exportSalaryPdfLauncher.launch("WealthManager_Salary_${safeName}_$stamp.pdf") }
                                            .onFailure { viewModel.showMessage("PDF export unavailable.") }
                                    }
                                    .testTag("salary_export_pdf_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export PDF", tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Three Focused Sub-Tabs (Salary | DA Arrear | Misc / Extra)
        item {
            CleanTabStrip(
                tabs = SalarySubTab.entries.map { it.label },
                selectedIndex = SalarySubTab.entries.indexOf(activeSubTab).coerceAtLeast(0),
                onSelect = { activeSubTab = SalarySubTab.entries[it] },
                scrollable = false
            )
        }

        when (activeSubTab) {
            SalarySubTab.SALARY -> {
                // 6-Metric Career KPI Card matching Screenshot 3
                item {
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
                                Text(
                                    text = if (filterFyOnly) "FY $currentFyStartYear–${(currentFyStartYear + 1) % 100} Totals (${filteredSalaries.size} mo)"
                                    else "Career Salary Totals (${filteredSalaries.size} mo)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                FilterChip(
                                    selected = filterFyOnly,
                                    onClick = { filterFyOnly = !filterFyOnly },
                                    label = { Text(if (filterFyOnly) "FY Only" else "All Time", style = MaterialTheme.typography.labelSmall) }
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Total Gross", FinanceCalculators.formatInr(salaryGrossTotal, masked), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                KpiBox("Deductions", FinanceCalculators.formatInr(salaryDedTotal, masked), LossRed, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Net In-Hand", FinanceCalculators.formatInr(salaryNetTotal, masked), GainGreen, Modifier.weight(1f))
                                KpiBox("Employer NPS", FinanceCalculators.formatInr(salaryEmprNpsTotal, masked), InfoIndigo, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Total NPS Deposit", FinanceCalculators.formatInr(salaryTotalNpsDeposit, masked), VioletCrypto, Modifier.weight(1f))
                                KpiBox("Total CTC / Sum", FinanceCalculators.formatInr(salaryCtcTotal, masked), GoldAccent, Modifier.weight(1f))
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showAddSalaryDialog = true },
                                    modifier = Modifier.weight(1f).testTag("add_salary_month_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Month", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { showPeriodDialog = true },
                                    modifier = Modifier.weight(1f).testTag("generate_salary_period_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Gen. Period", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { showBulkUpdateDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Rounded.TrendingUp, contentDescription = "Bulk update DA / HRA", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                if (filteredSalaries.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.WorkHistory,
                            title = "No Salary Months for $writeTargetMemberName Yet",
                            subtitle = "Add an individual month manually with Basic, DA%, HRA, TA, Medical, NPS, TDS, PT & GIS, or auto-generate months from your manual Joining Date.",
                            actionLabel = "Add Salary Month",
                            onAction = { showAddSalaryDialog = true }
                        )
                    }
                } else {
                    items(filteredSalaries, key = { "sal_${it.id}" }) { row ->
                        val cums = cumulativeMaps[row.id] ?: Triple(0.0, 0.0, 0.0)
                        SalaryMonthLedgerCard(
                            entry = row,
                            showMemberBadge = isAllFamilySelected,
                            cumGross = cums.first,
                            cumNet = cums.second,
                            cumCtc = cums.third,
                            masked = masked,
                            onEdit = { editingSalary = row },
                            onViewSlip = { path -> viewingSlip = path to "Salary Slip • ${FinanceCalculators.formatMonthYear(row.year, row.month)}" }
                        )
                    }
                }
            }

            SalarySubTab.DA_ARREAR -> {
                // 4-Metric DA Arrear Audit Banner matching Screenshot 2
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("DA Arrear & Retrospective Pay Audit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Gross Arrears", FinanceCalculators.formatInr(arrearGrossTotal, masked), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                KpiBox("NPS Ded (10%)", FinanceCalculators.formatInr(arrearEmpNpsTotal, masked), LossRed, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Net Cash In-Hand", FinanceCalculators.formatInr(arrearNetTotal, masked), GainGreen, Modifier.weight(1f))
                                KpiBox("Employer NPS (14%)", FinanceCalculators.formatInr(arrearEmprNpsTotal, masked), InfoIndigo, Modifier.weight(1f))
                            }
                            Button(
                                onClick = { showAddArrearDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("add_da_arrear_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Log DA Arrear / Pay Bill")
                            }
                        }
                    }
                }

                if (memberArrears.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.FactCheck,
                            title = "DA Arrear Audit Ledger",
                            subtitle = "Track DA hikes (e.g., 58% → 60%), joining pay arrears, months covered, credit date or Pending status, 10% NPS deduction & 14% Employer NPS.",
                            actionLabel = "Add DA Arrear",
                            onAction = { showAddArrearDialog = true }
                        )
                    }
                } else {
                    items(memberArrears, key = { "arr_${it.id}" }) { arrear ->
                        DaArrearAuditCard(
                            arrear = arrear,
                            showMemberBadge = isAllFamilySelected,
                            masked = masked,
                            onEdit = { editingArrear = arrear }
                        )
                    }
                }
            }

            SalarySubTab.EXTRA_MISC -> {
                // 4-Metric Extra & Miscellaneous Income Banner matching Screenshot 1
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Extra & Miscellaneous Income Ledger", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Non-salary incomes, honorariums, reimbursements, bank interest & miscellaneous credits",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Total Extra Income", FinanceCalculators.formatInr(extraTotal, masked, true), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                KpiBox("Transactions", "${memberExtras.size}", WarningAmber, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiBox("Average Credit", FinanceCalculators.formatInr(extraAvg, masked, true), GainGreen, Modifier.weight(1f))
                                KpiBox("Taxable Amount", FinanceCalculators.formatInr(extraTaxableTotal, masked, true), VioletCrypto, Modifier.weight(1f))
                            }
                            Button(
                                onClick = { showAddExtraDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("add_extra_income_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Extra / Misc Income")
                            }
                        }
                    }
                }

                if (memberExtras.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Rounded.CurrencyRupee,
                            title = "Extra & Miscellaneous Income",
                            subtitle = "Record Honorarium, Board Exam Duty, Bank Interest, Medical/Travel Reimbursements, Bonus, or Side Income with Taxable/Exempt tracking.",
                            actionLabel = "Add Extra Income",
                            onAction = { showAddExtraDialog = true }
                        )
                    }
                } else {
                    items(memberExtras, key = { "ext_${it.id}" }) { item ->
                        ExtraIncomeRowCard(
                            item = item,
                            showMemberBadge = isAllFamilySelected,
                            masked = masked,
                            onEdit = { editingExtra = item }
                        )
                    }
                }
            }
        }
    }

    // --- Dialogs ---
    if (showAddMemberDialog || editingMember != null) {
        val prevName = editingMember?.name
        AddEditSalaryMemberDialog(
            existing = editingMember,
            onSave = { saved ->
                viewModel.saveSalaryMember(saved, previousName = prevName)
                selectedMemberName = saved.name.trim().ifBlank { "Self" }
                showAddMemberDialog = false
                editingMember = null
            },
            onDelete = { toDel ->
                viewModel.deleteSalaryMember(toDel)
                selectedMemberName = "Self"
                editingMember = null
            },
            onDismiss = { showAddMemberDialog = false; editingMember = null }
        )
    }

    if (showAddSalaryDialog || editingSalary != null) {
        val targetMember = editingSalary?.memberName ?: writeTargetMemberName
        val latest = allSalaries
            .filter { it.memberName.equals(targetMember, ignoreCase = true) }
            .maxWithOrNull(compareBy<SalaryEntryEntity> { it.year }.thenBy { it.month })
        AddEditSalaryEntryDialog(
            memberName = targetMember,
            existing = editingSalary,
            latestTemplate = latest,
            viewModel = viewModel,
            onDismiss = { showAddSalaryDialog = false; editingSalary = null }
        )
    }

    if (showPeriodDialog) {
        GenerateSalaryPeriodDialog(
            memberName = writeTargetMemberName,
            defaultJoiningMillis = activeMember?.joiningDateMillis ?: 0L,
            onGenerate = { sy, sm, ey, em, basic, da, hra, ta, med, incM, incPct ->
                viewModel.generateSalaryPeriod(writeTargetMemberName, sy, sm, ey, em, basic, da, hra, ta, med, incM, incPct)
                showPeriodDialog = false
            },
            onDismiss = { showPeriodDialog = false }
        )
    }

    if (showBulkUpdateDialog) {
        BulkSalaryUpdateDialog(
            memberName = writeTargetMemberName,
            onApply = { y, m, da, hra ->
                viewModel.bulkUpdateSalaryRates(writeTargetMemberName, y, m, da, hra)
                showBulkUpdateDialog = false
            },
            onDismiss = { showBulkUpdateDialog = false }
        )
    }

    if (showAddArrearDialog || editingArrear != null) {
        AddEditDaArrearDialog(
            memberName = editingArrear?.memberName ?: writeTargetMemberName,
            existing = editingArrear,
            defaultBasic = memberSalaries.firstOrNull()?.basicPay ?: 28840.0,
            onSave = {
                viewModel.saveDaArrear(it)
                showAddArrearDialog = false
                editingArrear = null
            },
            onDelete = {
                viewModel.deleteDaArrear(it)
                editingArrear = null
            },
            onDismiss = { showAddArrearDialog = false; editingArrear = null }
        )
    }

    if (showAddExtraDialog || editingExtra != null) {
        AddEditExtraIncomeDialog(
            memberName = editingExtra?.memberName ?: writeTargetMemberName,
            existing = editingExtra,
            accounts = bankAccounts,
            onSave = {
                viewModel.saveExtraIncome(it)
                showAddExtraDialog = false
                editingExtra = null
            },
            onDelete = {
                viewModel.deleteExtraIncome(it)
                editingExtra = null
            },
            onDismiss = { showAddExtraDialog = false; editingExtra = null }
        )
    }

    viewingSlip?.let { (path, title) ->
        AttachmentViewerDialog(imagePath = path, title = title, onDismiss = { viewingSlip = null })
    }
}

@Composable
private fun HeroPillTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.13f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun KpiBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SalaryMonthLedgerCard(
    entry: SalaryEntryEntity,
    showMemberBadge: Boolean,
    cumGross: Double,
    cumNet: Double,
    cumCtc: Double,
    masked: Boolean,
    onEdit: () -> Unit,
    onViewSlip: (String) -> Unit
) {
    val c = remember(entry) { FinanceCalculators.computeSalary(entry) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(FinanceCalculators.formatMonthYear(entry.year, entry.month), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (showMemberBadge) StatusPill(entry.memberName, MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        buildString {
                            if (entry.creditDateMillis > 0L) append("Credited ${FinanceCalculators.formatDateDdMmYyyy(entry.creditDateMillis)} • ")
                            append("Basic ${FinanceCalculators.formatInr(c.basicPay, masked)} • DA ${FinanceCalculators.trimRate(entry.daPercent)}%")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        FinanceCalculators.formatInr(c.netInHand, masked, true),
                        style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                        color = GainGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Net In-Hand", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Earnings breakdown row
            Text(
                "DA ${FinanceCalculators.compactInr(c.daAmount, masked)} • HRA ${FinanceCalculators.compactInr(c.hraAmount, masked)}" +
                    (if (c.taAmount > 0) " • TA ${FinanceCalculators.compactInr(c.taAmount, masked)}" else "") +
                    (if (c.medicalAllowance > 0) " • Med ${FinanceCalculators.compactInr(c.medicalAllowance, masked)}" else ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Gross / Deductions / CTC row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Gross: ${FinanceCalculators.formatInr(c.grossPay, masked)}", style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Medium)
                Text("Ded: -${FinanceCalculators.formatInr(c.totalDeductions, masked)}", style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), color = LossRed)
                Text("CTC: ${FinanceCalculators.formatInr(c.totalCtc, masked)}", style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), color = MaterialTheme.colorScheme.primary)
            }

            // Deductions detail (NPS, TDS, PT, GIS)
            val dedParts = buildList {
                if (c.employeeNps > 0) add("NPS ${FinanceCalculators.compactInr(c.employeeNps, masked)}")
                if (c.tdsAmount > 0) add("TDS ${FinanceCalculators.compactInr(c.tdsAmount, masked)}")
                if (c.profTaxAmount > 0) add("PT ${FinanceCalculators.compactInr(c.profTaxAmount, masked)}")
                if (c.gisInsAmount > 0) add("GIS ${FinanceCalculators.compactInr(c.gisInsAmount, masked)}")
                if (c.otherDeductions > 0) add("Other ${FinanceCalculators.compactInr(c.otherDeductions, masked)}")
            }
            if (dedParts.isNotEmpty()) {
                Text(
                    "Deductions: ${dedParts.joinToString(" • ")} | Empr NPS: ${FinanceCalculators.compactInr(c.employerNps, masked)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Cum. Gross ${FinanceCalculators.compactInr(cumGross, masked)} • Net ${FinanceCalculators.compactInr(cumNet, masked)} • CTC ${FinanceCalculators.compactInr(cumCtc, masked)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!entry.slipImagePath.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { onViewSlip(entry.slipImagePath) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Receipt, contentDescription = "View salary slip", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Slip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DaArrearAuditCard(
    arrear: DaArrearEntity,
    showMemberBadge: Boolean,
    masked: Boolean,
    onEdit: () -> Unit
) {
    val comp = remember(arrear) { FinanceCalculators.computeDaArrear(arrear) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(arrear.eventTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (showMemberBadge) StatusPill(arrear.memberName, MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        arrear.periodLabel.ifBlank { "${arrear.monthsCovered} Months" } +
                            if (arrear.status == "CREDITED" && arrear.creditDateMillis > 0L) " • Credited ${FinanceCalculators.formatDateDdMmYyyy(arrear.creditDateMillis)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = arrear.status,
                    color = if (arrear.status == "CREDITED") GainGreen else WarningAmber
                )
            }

            Text(
                "DA ${FinanceCalculators.trimRate(arrear.receivedDaPercent)}% → ${FinanceCalculators.trimRate(arrear.announcedDaPercent)}% (Diff +${FinanceCalculators.trimRate(comp.daDiffPercent)}%)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Gross: ${FinanceCalculators.formatInr(comp.grossArrear, masked)}", style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle))
                Text("NPS(10%): -${FinanceCalculators.formatInr(comp.employeeNps, masked)}", style = MaterialTheme.typography.labelSmall, color = LossRed)
                Text("Net: ${FinanceCalculators.formatInr(comp.netCashInHand, masked)}", style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), color = GainGreen, fontWeight = FontWeight.Bold)
            }
            Text(
                "Employer NPS (14%): ${FinanceCalculators.formatInr(comp.employerNps, masked)} • Tap to edit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ExtraIncomeRowCard(
    item: ExtraIncomeEntity,
    showMemberBadge: Boolean,
    masked: Boolean,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(item.description.ifBlank { item.category }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (showMemberBadge) StatusPill(item.memberName, MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "${FinanceCalculators.formatDateDdMmYyyy(item.creditDateMillis)} • ${item.category}" +
                            if (item.paymentModeOrBank.isNotBlank()) " • ${item.paymentModeOrBank}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        FinanceCalculators.formatInr(item.amount, masked, true),
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                        color = GainGreen,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(
                        text = if (item.isTaxable) "Taxable" else "Exempt",
                        color = if (item.isTaxable) VioletCrypto else GainGreen
                    )
                }
            }
        }
    }
}

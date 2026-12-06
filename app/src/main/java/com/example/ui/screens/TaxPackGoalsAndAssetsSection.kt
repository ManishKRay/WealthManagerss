package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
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
import com.example.domain.TaxAndInsightsEngine
import com.example.domain.TaxDeductionPack
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * #6 Section 80C / 80D / NPS Deduction Tracker + 1-Tap CA Tax Summary PDF Exporter.
 */
@Composable
fun TaxDeductionPackCard(
    pack: TaxDeductionPack,
    masked: Boolean,
    onExportCaTaxPdf: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tax_deduction_pack_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Tax Deduction Tracker (${pack.financialYearLabel})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${pack.daysRemainingInFy} days left before March 31",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pack.daysRemainingInFy <= 45) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = pack.taxComparison.recommendedRegime,
                    color = GainGreen
                )
            }

            DeductionProgressRow(
                label = "Section 80C (EPF/PPF/SSY/ELSS/Term)",
                used = pack.sec80CUsed,
                limit = pack.sec80CLimit,
                masked = masked,
                barColor = MaterialTheme.colorScheme.primary
            )
            DeductionProgressRow(
                label = "Section 80D (Health Insurance)",
                used = pack.sec80DUsed,
                limit = pack.sec80DLimit,
                masked = masked,
                barColor = GainGreen
            )
            DeductionProgressRow(
                label = "Section 80CCD(1B) (NPS Tier 1)",
                used = pack.sec80Ccd1bUsed,
                limit = pack.sec80Ccd1bLimit,
                masked = masked,
                barColor = InfoIndigo
            )
            if (pack.sec24bHomeLoanInterest > 0.0) {
                DeductionProgressRow(
                    label = "Section 24(b) (Home Loan Interest)",
                    used = pack.sec24bHomeLoanInterest,
                    limit = pack.sec24bLimit,
                    masked = masked,
                    barColor = WarningAmber
                )
            }

            if (pack.sec80CBreakdown.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("80C Auto-Aggregated Sources", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        pack.sec80CBreakdown.forEach { (src, amt) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(src, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(FinanceCalculators.formatInr(amt, masked), style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Capital Gains + TDS Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Salary TDS Paid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FinanceCalculators.formatInr(pack.salaryTdsPaid, masked), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Est. Cap. Gains Tax", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FinanceCalculators.formatInr(pack.estimatedCapitalGainsTax, masked), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = LossRed)
                    }
                }
            }

            Button(
                onClick = onExportCaTaxPdf,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_ca_tax_pdf_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export CA Tax Summary Pack (PDF)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DeductionProgressRow(
    label: String,
    used: Double,
    limit: Double,
    masked: Boolean,
    barColor: Color
) {
    val ratio = if (limit > 0.0) (used / limit).toFloat().coerceIn(0f, 1f) else 0f
    val rem = (limit - used).coerceAtLeast(0.0)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${FinanceCalculators.compactInr(used, masked)} / ${FinanceCalculators.compactInr(limit, masked)}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold
            )
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Text(
            if (rem > 0.0) "${FinanceCalculators.formatInr(rem, masked)} remaining headroom"
            else "Limit fully utilized ✓",
            style = MaterialTheme.typography.labelSmall,
            color = if (rem > 0.0) MaterialTheme.colorScheme.onSurfaceVariant else GainGreen
        )
    }
}

/**
 * #11 Inflation-Adjusted Retirement & Child Education Corpus Planner + 1-Tap Save as Goal.
 */
@Composable
fun LifeGoalsCorpusPlannerCard(
    masked: Boolean,
    defaultProfile: String,
    defaultMember: String,
    onSaveGoal: (FinancialGoalEntity) -> Unit
) {
    var goalType by remember { mutableStateOf("EDUCATION") } // EDUCATION or RETIREMENT
    var goalName by remember { mutableStateOf("Child Higher Education") }
    var currentCostText by remember { mutableStateOf("1500000") }
    var yearsText by remember { mutableStateOf("15") }
    var inflationText by remember { mutableStateOf("8") }
    var returnText by remember { mutableStateOf("12") }
    var existingSavingsText by remember { mutableStateOf("100000") }
    var stepUpText by remember { mutableStateOf("10") }

    val result = remember(goalType, currentCostText, yearsText, inflationText, returnText, existingSavingsText, stepUpText) {
        TaxAndInsightsEngine.computeLifeGoalCorpus(
            goalType = goalType,
            currentCostOrAnnualExpense = currentCostText.toDoubleOrNull() ?: 0.0,
            yearsToGoal = yearsText.toIntOrNull() ?: 10,
            inflationPct = inflationText.toDoubleOrNull() ?: 6.0,
            expectedReturnPct = returnText.toDoubleOrNull() ?: 12.0,
            existingSavings = existingSavingsText.toDoubleOrNull() ?: 0.0,
            annualStepUpPct = stepUpText.toDoubleOrNull() ?: 10.0
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("life_goals_corpus_planner_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Inflation-Adjusted Goal & Retirement Planner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Child Education, Marriage & 25-Yr Retirement Corpus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            CleanTabStrip(
                tabs = listOf("Education / Goal", "Retirement Corpus"),
                selectedIndex = if (goalType == "EDUCATION") 0 else 1,
                onSelect = { idx ->
                    goalType = if (idx == 0) "EDUCATION" else "RETIREMENT"
                    if (idx == 0) {
                        goalName = "Child Higher Education"
                        currentCostText = "1500000"
                        inflationText = "8"
                    } else {
                        goalName = "Retirement Corpus"
                        currentCostText = "720000"
                        inflationText = "6"
                    }
                },
                scrollable = false
            )

            OutlinedTextField(
                value = goalName,
                onValueChange = { goalName = it },
                label = { Text("Goal Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = currentCostText,
                    onValueChange = { currentCostText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (goalType == "RETIREMENT") "Annual Expense Now (₹)" else "Today's Cost (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = yearsText,
                    onValueChange = { yearsText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Years") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.7f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = inflationText,
                    onValueChange = { inflationText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Inflation %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = returnText,
                    onValueChange = { returnText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Return %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = stepUpText,
                    onValueChange = { stepUpText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Step-Up %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = existingSavingsText,
                onValueChange = { existingSavingsText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Existing Earmarked Savings (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (goalType == "RETIREMENT") "Required Corpus (25 yrs)" else "Inflation-Adjusted Target", style = MaterialTheme.typography.labelMedium)
                        Text(FinanceCalculators.compactInr(result.requiredRetirementCorpus, masked), style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Existing Savings Grow To", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FinanceCalculators.compactInr(result.existingCorpusFutureValue, masked), style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle), color = GainGreen, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Required Flat Monthly SIP", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(FinanceCalculators.formatInr(result.requiredMonthlySipFlat, masked), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Or Step-Up SIP (${stepUpText}%/yr)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${FinanceCalculators.formatInr(result.requiredMonthlySipStepUp, masked)}/mo start", style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = GainGreen)
                    }
                }
            }

            FilledTonalButton(
                onClick = {
                    val targetCal = Calendar.getInstance().apply { add(Calendar.YEAR, result.yearsToGoal) }
                    onSaveGoal(
                        FinancialGoalEntity(
                            title = goalName.trim().ifBlank { if (goalType == "RETIREMENT") "Retirement Corpus" else "Education Goal" },
                            category = if (goalType == "RETIREMENT") "RETIREMENT" else "EDUCATION",
                            targetAmount = result.requiredRetirementCorpus,
                            savedAmount = existingSavingsText.toDoubleOrNull() ?: 0.0,
                            monthlyContribution = result.requiredMonthlySipStepUp,
                            targetDateMillis = targetCal.timeInMillis,
                            priority = "HIGH",
                            profileTag = defaultProfile,
                            familyMember = defaultMember,
                            notes = "Inflation ${inflationText}% • Return ${returnText}% • Step-Up ${stepUpText}%/yr"
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_life_goal_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save as Financial Goal in Wealth", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * #12 Vehicle & Home Maintenance Log + #13 Document & Warranty Vault (with Biometric Reveal).
 */
@Composable
fun AssetsAndDocsVaultSection(
    maintenanceLogs: List<MaintenanceLogEntity>,
    documents: List<DocumentVaultEntity>,
    masked: Boolean,
    onSaveMaintenance: (MaintenanceLogEntity, Boolean) -> Unit,
    onDeleteMaintenance: (Long) -> Unit,
    onSaveDocument: (DocumentVaultEntity) -> Unit,
    onDeleteDocument: (Long) -> Unit,
    onCompressAttachment: suspend (android.net.Uri, String) -> String?,
    onViewAttachment: (String, String) -> Unit,
    onConfirmSensitiveAction: (String, () -> Unit) -> Unit
) {
    var subMode by remember { mutableIntStateOf(0) } // 0 = Maintenance Log, 1 = Docs & Warranties
    var showAddMaint by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
    var revealedDocIds by remember { mutableStateOf(setOf<Long>()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CleanTabStrip(
            tabs = listOf("Vehicle & Home (${maintenanceLogs.size})", "Docs & Warranties (${documents.size})"),
            selectedIndex = subMode,
            onSelect = { subMode = it },
            scrollable = false
        )

        if (subMode == 0) {
            // Vehicle mileage summary cards
            val vehicleNames = remember(maintenanceLogs) {
                maintenanceLogs.filter { it.assetCategory == "VEHICLE" }.map { it.assetName }.distinct()
            }
            val totalMaintSpend = remember(maintenanceLogs) { maintenanceLogs.sumOf { it.amount } }

            Card(
                modifier = Modifier.fillMaxWidth().testTag("maintenance_vault_card"),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vehicle & Home Maintenance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Total Logged: ${FinanceCalculators.formatInr(totalMaintSpend, masked)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { showAddMaint = true },
                            modifier = Modifier.testTag("add_maintenance_log_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Log")
                        }
                    }

                    if (vehicleNames.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(vehicleNames) { vName ->
                                val kmpl = TaxAndInsightsEngine.computeVehicleMileageKmpl(maintenanceLogs, vName)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = GainGreen.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = GainGreen, modifier = Modifier.size(16.dp))
                                        Text(
                                            if (kmpl != null) "$vName • ${"%.1f".format(Locale.US, kmpl)} km/L" else "$vName • Log 2+ fuels for km/L",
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

            if (maintenanceLogs.isEmpty()) {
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
                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Log Fuel, Servicing, PUC & Home Repairs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Track real km/L mileage, service history, society maintenance, and property tax in one offline log.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                maintenanceLogs.forEach { log ->
                    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(log.dateMillis))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(log.assetName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    StatusPill(text = log.serviceType.replace("_", " "), color = if (log.assetCategory == "VEHICLE") MaterialTheme.colorScheme.primary else WarningAmber)
                                }
                                val detail = buildString {
                                    append(dateStr)
                                    if (log.odometerKm > 0.0) append(" • ${log.odometerKm.toInt()} km")
                                    if (log.fuelLiters > 0.0) append(" • ${"%.1f".format(Locale.US, log.fuelLiters)} L")
                                }
                                Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (log.nextDueDateMillis > 0L) {
                                    val dueStr = SimpleDateFormat("dd MMM yy", Locale.US).format(Date(log.nextDueDateMillis))
                                    Text("Next due: $dueStr", style = MaterialTheme.typography.labelSmall, color = WarningAmber, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(FinanceCalculators.formatInr(log.amount, masked), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                                IconButton(onClick = { onDeleteMaintenance(log.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete maintenance log", tint = LossRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // #13 Document & Warranty Vault
            Card(
                modifier = Modifier.fillMaxWidth().testTag("document_vault_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Document & Warranty Vault", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Masked ID refs, warranties & invoice photos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(
                        onClick = { showAddDoc = true },
                        modifier = Modifier.testTag("add_vault_doc_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Doc")
                    }
                }
            }

            if (documents.isEmpty()) {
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
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Store Warranties & Masked ID References", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Attach appliance invoices, laptop warranties, property papers, or masked PAN/Passport numbers with expiry reminders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                documents.forEach { doc ->
                    val isRevealed = doc.id in revealedDocIds
                    val maskedRef = remember(doc.referenceNumber, isRevealed) {
                        if (doc.referenceNumber.isBlank()) ""
                        else if (isRevealed || doc.referenceNumber.length <= 4) doc.referenceNumber
                        else "•••• " + doc.referenceNumber.takeLast(4)
                    }
                    val daysToExp = if (doc.expiryDateMillis > 0L) {
                        TimeUnit.MILLISECONDS.toDays(doc.expiryDateMillis - System.currentTimeMillis())
                    } else null

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(doc.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        StatusPill(text = doc.docType.replace("_", " "), color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (doc.issuerOrBrand.isNotBlank()) {
                                        Text(doc.issuerOrBrand, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (daysToExp != null) {
                                    val expColor = when {
                                        daysToExp < 0 -> LossRed
                                        daysToExp <= 30 -> WarningAmber
                                        else -> GainGreen
                                    }
                                    StatusPill(
                                        text = if (daysToExp < 0) "Expired" else "${daysToExp}d left",
                                        color = expColor
                                    )
                                }
                            }

                            if (maskedRef.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Ref: $maskedRef", style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle), fontWeight = FontWeight.SemiBold)
                                    TextButton(
                                        onClick = {
                                            if (isRevealed) {
                                                revealedDocIds = revealedDocIds - doc.id
                                            } else {
                                                onConfirmSensitiveAction("Verify identity to reveal ${doc.title} reference") {
                                                    revealedDocIds = revealedDocIds + doc.id
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            if (isRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isRevealed) "Hide" else "Reveal", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!doc.attachmentPath.isNullOrBlank()) {
                                    FilledTonalButton(
                                        onClick = { onViewAttachment(doc.attachmentPath, doc.title) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("View Photo", style = MaterialTheme.typography.labelSmall)
                                    }
                                } else {
                                    Spacer(Modifier.width(1.dp))
                                }
                                IconButton(onClick = { onDeleteDocument(doc.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete document", tint = LossRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddMaint) {
        AddMaintenanceLogDialog(
            onDismiss = { showAddMaint = false },
            onSave = { entity, alsoExpense ->
                onSaveMaintenance(entity, alsoExpense)
                showAddMaint = false
            }
        )
    }

    if (showAddDoc) {
        AddDocumentVaultDialog(
            onDismiss = { showAddDoc = false },
            onCompressAttachment = onCompressAttachment,
            onSave = {
                onSaveDocument(it)
                showAddDoc = false
            }
        )
    }
}

@Composable
private fun AddMaintenanceLogDialog(
    onDismiss: () -> Unit,
    onSave: (MaintenanceLogEntity, Boolean) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    var category by remember { mutableStateOf("VEHICLE") }
    var assetName by remember { mutableStateOf("") }
    var serviceType by remember { mutableStateOf("FUEL") }
    var amountText by remember { mutableStateOf("") }
    var odoText by remember { mutableStateOf("") }
    var fuelText by remember { mutableStateOf("") }
    var nextDueText by remember { mutableStateOf("") }
    var alsoLogExpense by remember { mutableStateOf(true) }

    val types = if (category == "VEHICLE") {
        listOf("FUEL", "SERVICE", "PUC_INSURANCE", "FASTAG", "REPAIR")
    } else {
        listOf("SOCIETY_MAINT", "PROPERTY_TAX", "REPAIR")
    }

    FullBoxThemedDialog(
        title = "Add Maintenance Log",
        subtitle = "Track vehicle fuel, mileage, servicing, PUC & home maintenance with due reminders",
        onDismiss = onDismiss,
        confirmLabel = "Save Log",
        confirmTestTag = "save_maintenance_log_btn",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            if (assetName.isBlank() || amt <= 0.0) return@FullBoxThemedDialog
            val dueMs = runCatching { fmt.parse(nextDueText)?.time }.getOrNull() ?: 0L
            onSave(
                MaintenanceLogEntity(
                    assetCategory = category,
                    assetName = FinanceCalculators.capitalizeAfterSpaces(assetName).trim(),
                    serviceType = serviceType,
                    dateMillis = System.currentTimeMillis(),
                    amount = amt,
                    odometerKm = odoText.toDoubleOrNull() ?: 0.0,
                    fuelLiters = fuelText.toDoubleOrNull() ?: 0.0,
                    nextDueDateMillis = dueMs
                ),
                alsoLogExpense
            )
        }
    ) {
        Text("Asset Category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        CleanTabStrip(
            tabs = listOf("Vehicle", "Home"),
            selectedIndex = if (category == "VEHICLE") 0 else 1,
            onSelect = { idx ->
                if (idx == 0) {
                    category = "VEHICLE"
                    serviceType = "FUEL"
                } else {
                    category = "HOME"
                    serviceType = "SOCIETY_MAINT"
                }
            },
            scrollable = false
        )

        OutlinedTextField(
            value = assetName,
            onValueChange = { assetName = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text(if (category == "VEHICLE") "Vehicle Name (e.g. Car / Bike)" else "Property Name (e.g. Home)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Service Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(types) { t ->
                FilterChip(
                    selected = serviceType == t,
                    onClick = { serviceType = t },
                    label = { Text(t.replace("_", " "), style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Amount (${FinanceCalculators.activeCurrencySymbol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (category == "VEHICLE") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = odoText,
                    onValueChange = { odoText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Odometer (km)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (serviceType == "FUEL") {
                    OutlinedTextField(
                        value = fuelText,
                        onValueChange = { fuelText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Fuel (Liters)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        OutlinedTextField(
            value = nextDueText,
            onValueChange = { nextDueText = it },
            label = { Text("Next Service / PUC Due (dd/MM/yyyy)") },
            placeholder = { Text("Optional") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = alsoLogExpense, onCheckedChange = { alsoLogExpense = it })
            Text("Also log as Expense transaction", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AddDocumentVaultDialog(
    onDismiss: () -> Unit,
    onCompressAttachment: suspend (android.net.Uri, String) -> String?,
    onSave: (DocumentVaultEntity) -> Unit
) {
    val scope = rememberCoroutineScope()
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    var docType by remember { mutableStateOf("WARRANTY") }
    var title by remember { mutableStateOf("") }
    var issuer by remember { mutableStateOf("") }
    var refNum by remember { mutableStateOf("") }
    var expiryText by remember { mutableStateOf("") }
    var attachmentPath by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = onCompressAttachment(uri, "vault_doc")
                if (path != null) attachmentPath = path
            }
        }
    }

    FullBoxThemedDialog(
        title = "Add Document / Warranty",
        subtitle = "Store warranties, invoices, property docs & masked ID references with expiry alerts",
        onDismiss = onDismiss,
        confirmLabel = "Save Document",
        confirmTestTag = "save_vault_doc_btn",
        onConfirm = {
            if (title.isBlank()) return@FullBoxThemedDialog
            val expMs = runCatching { fmt.parse(expiryText)?.time }.getOrNull() ?: 0L
            onSave(
                DocumentVaultEntity(
                    docType = docType,
                    title = FinanceCalculators.capitalizeAfterSpaces(title).trim(),
                    issuerOrBrand = FinanceCalculators.capitalizeAfterSpaces(issuer).trim(),
                    referenceNumber = refNum.trim(),
                    purchaseDateMillis = System.currentTimeMillis(),
                    expiryDateMillis = expMs,
                    attachmentPath = attachmentPath
                )
            )
        }
    ) {
        Text("Document Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("WARRANTY", "INVOICE", "ID_REF", "PROPERTY", "OTHER")) { t ->
                FilterChip(
                    selected = docType == t,
                    onClick = { docType = t },
                    label = { Text(t.replace("_", " "), style = MaterialTheme.typography.labelMedium) }
                )
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Title (e.g. Laptop Warranty / PAN Ref)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = issuer,
            onValueChange = { issuer = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Brand / Issuer") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = refNum,
            onValueChange = { refNum = it },
            label = { Text("Reference / Serial / ID Number (masked)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = expiryText,
            onValueChange = { expiryText = it },
            label = { Text("Expiry Date (dd/MM/yyyy, optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = {
                runCatching { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (attachmentPath == null) "Attach Invoice / Photo (Compressed)" else "Photo Attached ✓")
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.FinanceCalculators
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.DhanVaultViewModel
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
internal fun AddEditSalaryMemberDialog(
    existing: SalaryMemberEntity?,
    onSave: (SalaryMemberEntity) -> Unit,
    onDelete: (SalaryMemberEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var relation by remember { mutableStateOf(existing?.relation ?: if (existing?.isDefaultSelf == true) "Self" else "Spouse") }
    var designation by remember { mutableStateOf(existing?.designation ?: "") }
    var joiningDateText by remember {
        mutableStateOf(
            if ((existing?.joiningDateMillis ?: 0L) > 0L) {
                FinanceCalculators.formatDateDdMmYyyy(existing!!.joiningDateMillis)
            } else ""
        )
    }
    var targetEndDateText by remember {
        mutableStateOf(
            if ((existing?.targetEndDateMillis ?: 0L) > 0L) {
                FinanceCalculators.formatDateDdMmYyyy(existing!!.targetEndDateMillis)
            } else ""
        )
    }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Family Member Salary Tab" else "Edit ${existing.name} Profile",
        subtitle = "Set manual joining date, relation & designation for this member's salary ledger",
        onDismiss = onDismiss,
        confirmLabel = "Save Member",
        onConfirm = {
            val jMs = FinanceCalculators.parseDateDdMmYyyy(joiningDateText) ?: 0L
            val eMs = FinanceCalculators.parseDateDdMmYyyy(targetEndDateText) ?: 0L
            onSave(
                SalaryMemberEntity(
                    id = existing?.id ?: 0L,
                    name = name.trim().ifBlank { relation },
                    relation = relation,
                    designation = designation.trim(),
                    joiningDateMillis = jMs,
                    targetEndDateMillis = eMs,
                    isDefaultSelf = existing?.isDefaultSelf ?: false
                )
            )
        },
        deleteLabel = if (existing != null && !existing.isDefaultSelf) "Delete" else null,
        onDelete = if (existing != null && !existing.isDefaultSelf) { { onDelete(existing) } } else null
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Member Name (e.g., Self, Spouse, Father)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("salary_member_name_input")
        )
        Text("Relation", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(FinanceCalculators.salaryMemberRelations) { rel ->
                FilterChip(
                    selected = relation == rel,
                    onClick = {
                        relation = rel
                        if (name.isBlank()) name = rel
                    },
                    label = { Text(rel) }
                )
            }
        }
        OutlinedTextField(
            value = designation,
            onValueChange = { designation = it },
            label = { Text("Designation / Pay Level (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = joiningDateText,
            onValueChange = { joiningDateText = it },
            label = { Text("Manual Joining Date (dd-MM-yyyy)") },
            placeholder = { Text("e.g. 14-05-2025") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("salary_joining_date_input")
        )
        OutlinedTextField(
            value = targetEndDateText,
            onValueChange = { targetEndDateText = it },
            label = { Text("Target / Retirement Date (dd-MM-yyyy, optional)") },
            placeholder = { Text("e.g. 31-10-2060") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun AddEditSalaryEntryDialog(
    memberName: String,
    existing: SalaryEntryEntity?,
    latestTemplate: SalaryEntryEntity?,
    viewModel: DhanVaultViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val nowCal = remember { Calendar.getInstance() }
    val nextSuggestedYearMonth = remember(existing, latestTemplate) {
        if (existing != null) {
            existing.year to existing.month
        } else if (latestTemplate != null) {
            if (latestTemplate.month >= 12) (latestTemplate.year + 1) to 1
            else latestTemplate.year to (latestTemplate.month + 1)
        } else {
            nowCal.get(Calendar.YEAR) to (nowCal.get(Calendar.MONTH) + 1)
        }
    }
    var yearText by remember { mutableStateOf(nextSuggestedYearMonth.first.toString()) }
    var monthText by remember { mutableStateOf(nextSuggestedYearMonth.second.toString()) }
    var creditDateText by remember {
        mutableStateOf(
            if ((existing?.creditDateMillis ?: 0L) > 0L) FinanceCalculators.formatDateDdMmYyyy(existing!!.creditDateMillis)
            else FinanceCalculators.formatDateDdMmYyyy(System.currentTimeMillis())
        )
    }
    fun fmtNum(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    var basic by remember { mutableStateOf(fmtNum(existing?.basicPay ?: latestTemplate?.basicPay ?: 28000.0)) }
    var daPct by remember { mutableStateOf(fmtNum(existing?.daPercent ?: latestTemplate?.daPercent ?: 53.0)) }
    var hraPct by remember { mutableStateOf(fmtNum(existing?.hraPercent ?: latestTemplate?.hraPercent ?: 10.0)) }
    var hraOverride by remember {
        mutableStateOf(
            when {
                (existing?.hraAmountOverride ?: -1.0) >= 0.0 -> fmtNum(existing!!.hraAmountOverride)
                existing == null && (latestTemplate?.hraAmountOverride ?: -1.0) >= 0.0 -> fmtNum(latestTemplate!!.hraAmountOverride)
                else -> ""
            }
        )
    }
    var ta by remember { mutableStateOf(fmtNum(existing?.taAmount ?: latestTemplate?.taAmount ?: 0.0)) }
    var medical by remember { mutableStateOf(fmtNum(existing?.medicalAllowance ?: latestTemplate?.medicalAllowance ?: 1000.0)) }
    var empNpsPct by remember { mutableStateOf(fmtNum(existing?.employeeNpsPercent ?: latestTemplate?.employeeNpsPercent ?: 10.0)) }
    var emprNpsPct by remember { mutableStateOf(fmtNum(existing?.employerNpsPercent ?: latestTemplate?.employerNpsPercent ?: 14.0)) }
    var tds by remember { mutableStateOf(fmtNum(existing?.tdsAmount ?: latestTemplate?.tdsAmount ?: 0.0)) }
    var profTax by remember { mutableStateOf(fmtNum(existing?.profTaxAmount ?: latestTemplate?.profTaxAmount ?: 0.0)) }
    var gisIns by remember { mutableStateOf(fmtNum(existing?.gisInsAmount ?: latestTemplate?.gisInsAmount ?: 30.0)) }
    var otherDed by remember { mutableStateOf(fmtNum(existing?.taxAndOtherDeductions ?: latestTemplate?.taxAndOtherDeductions ?: 0.0)) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var slipPath by remember { mutableStateOf(existing?.slipImagePath) }

    val previewEntry = SalaryEntryEntity(
        id = existing?.id ?: 0L,
        memberName = memberName,
        year = yearText.toIntOrNull() ?: nowCal.get(Calendar.YEAR),
        month = (monthText.toIntOrNull() ?: 1).coerceIn(1, 12),
        creditDateMillis = FinanceCalculators.parseDateDdMmYyyy(creditDateText) ?: 0L,
        basicPay = basic.toDoubleOrNull() ?: 0.0,
        daPercent = daPct.toDoubleOrNull() ?: 0.0,
        hraPercent = hraPct.toDoubleOrNull() ?: 0.0,
        hraAmountOverride = hraOverride.toDoubleOrNull() ?: -1.0,
        taAmount = ta.toDoubleOrNull() ?: 0.0,
        medicalAllowance = medical.toDoubleOrNull() ?: 0.0,
        employeeNpsPercent = empNpsPct.toDoubleOrNull() ?: 10.0,
        employerNpsPercent = emprNpsPct.toDoubleOrNull() ?: 14.0,
        tdsAmount = tds.toDoubleOrNull() ?: 0.0,
        profTaxAmount = profTax.toDoubleOrNull() ?: 0.0,
        gisInsAmount = gisIns.toDoubleOrNull() ?: 0.0,
        taxAndOtherDeductions = otherDed.toDoubleOrNull() ?: 0.0,
        slipImagePath = slipPath,
        notes = notes.trim()
    )
    val previewComp = FinanceCalculators.computeSalary(previewEntry)

    val slipPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = viewModel.compressAttachment(uri, "salary_${previewEntry.year}_${previewEntry.month}")
                if (saved != null) {
                    slipPath = saved
                    viewModel.showMessage("Salary slip compressed & attached.")
                }
            }
        }
    }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Salary Month ($memberName)" else "Edit ${FinanceCalculators.formatMonthYear(existing.year, existing.month)}",
        subtitle = "Full earnings & deductions breakdown with automatic Net In-Hand & CTC calculation",
        onDismiss = onDismiss,
        confirmLabel = "Save Month",
        onConfirm = {
            viewModel.saveSalaryEntry(previewEntry)
            onDismiss()
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) {
            {
                viewModel.deleteSalaryEntry(existing.id)
                onDismiss()
            }
        } else null
    ) {
        // Remembered-from-previous-slip banner when adding a new month
        if (existing == null && latestTemplate != null) {
            Surface(
                color = GainGreen.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("salary_remembered_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = GainGreen, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Remembered Basic (${FinanceCalculators.formatInr(latestTemplate.basicPay)}) & allowances from ${FinanceCalculators.formatMonthYear(latestTemplate.year, latestTemplate.month)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GainGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Live computed preview pill
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Gross", style = MaterialTheme.typography.labelSmall)
                    Text(FinanceCalculators.formatInr(previewComp.grossPay), style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Deductions", style = MaterialTheme.typography.labelSmall)
                    Text("-${FinanceCalculators.formatInr(previewComp.totalDeductions)}", style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), color = LossRed)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Net In-Hand", style = MaterialTheme.typography.labelSmall)
                    Text(FinanceCalculators.formatInr(previewComp.netInHand), style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), color = GainGreen, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(yearText, { yearText = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(monthText, { monthText = it.filter(Char::isDigit).take(2) }, label = { Text("Month (1-12)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        OutlinedTextField(creditDateText, { creditDateText = it }, label = { Text("Date of Credit (dd-MM-yyyy)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("Earnings", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(basic, { basic = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Basic Pay (₹)") }, singleLine = true, modifier = Modifier.weight(1.3f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(daPct, { daPct = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("DA %") }, singleLine = true, modifier = Modifier.weight(0.7f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(hraPct, { hraPct = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("HRA %") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(hraOverride, { hraOverride = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("or Exact HRA (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(ta, { ta = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("TA (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(medical, { medical = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Medical (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }

        Text("Deductions & NPS", style = MaterialTheme.typography.labelLarge, color = LossRed)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(empNpsPct, { empNpsPct = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Emp NPS %") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(emprNpsPct, { emprNpsPct = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Empr NPS %") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(tds, { tds = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("TDS / Tax (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(profTax, { profTax = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Prof. Tax (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(gisIns, { gisIns = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("GIS / Ins. (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(otherDed, { otherDed = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Other Ded. (₹)") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        OutlinedButton(
            onClick = {
                runCatching {
                    slipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }.onFailure { viewModel.showMessage("Image picker unavailable on this device.") }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("attach_salary_slip_btn"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (slipPath == null) "Attach Salary Slip Screenshot" else "Slip Attached ✓ (Replace)")
        }
    }
}

@Composable
internal fun GenerateSalaryPeriodDialog(
    memberName: String,
    defaultJoiningMillis: Long,
    onGenerate: (Int, Int, Int, Int, Double, Double, Double, Double, Double, Int, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val startCal = remember(defaultJoiningMillis) {
        Calendar.getInstance().apply {
            if (defaultJoiningMillis > 0L) timeInMillis = defaultJoiningMillis
        }
    }
    val curCal = remember { Calendar.getInstance() }
    var startYear by remember { mutableStateOf(startCal.get(Calendar.YEAR).toString()) }
    var startMonth by remember { mutableStateOf((startCal.get(Calendar.MONTH) + 1).toString()) }
    var endYear by remember { mutableStateOf(curCal.get(Calendar.YEAR).toString()) }
    var endMonth by remember { mutableStateOf((curCal.get(Calendar.MONTH) + 1).toString()) }
    var basic by remember { mutableStateOf("28000") }
    var da by remember { mutableStateOf("50") }
    var hra by remember { mutableStateOf("10") }
    var ta by remember { mutableStateOf("0") }
    var med by remember { mutableStateOf("1000") }
    var incMonth by remember { mutableStateOf("1") }
    var incPct by remember { mutableStateOf("3") }

    FullBoxThemedDialog(
        title = "Generate Salary Period ($memberName)",
        subtitle = "Pre-filled from manual joining date • auto-applies annual increment while keeping existing slips intact",
        onDismiss = onDismiss,
        confirmLabel = "Generate Months",
        onConfirm = {
            onGenerate(
                startYear.toIntOrNull() ?: curCal.get(Calendar.YEAR),
                (startMonth.toIntOrNull() ?: 1).coerceIn(1, 12),
                endYear.toIntOrNull() ?: curCal.get(Calendar.YEAR),
                (endMonth.toIntOrNull() ?: 12).coerceIn(1, 12),
                basic.toDoubleOrNull() ?: 28000.0,
                da.toDoubleOrNull() ?: 50.0,
                hra.toDoubleOrNull() ?: 10.0,
                ta.toDoubleOrNull() ?: 0.0,
                med.toDoubleOrNull() ?: 1000.0,
                (incMonth.toIntOrNull() ?: 1).coerceIn(1, 12),
                incPct.toDoubleOrNull() ?: 3.0
            )
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(startYear, { startYear = it.filter(Char::isDigit).take(4) }, label = { Text("Start Year") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(startMonth, { startMonth = it.filter(Char::isDigit).take(2) }, label = { Text("Start Month") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(endYear, { endYear = it.filter(Char::isDigit).take(4) }, label = { Text("End Year") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(endMonth, { endMonth = it.filter(Char::isDigit).take(2) }, label = { Text("End Month") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        OutlinedTextField(basic, { basic = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Starting Basic Pay (₹)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(da, { da = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("DA %") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(hra, { hra = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("HRA %") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(ta, { ta = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("TA (₹)") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(med, { med = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Medical (₹)") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(incMonth, { incMonth = it.filter(Char::isDigit).take(2) }, label = { Text("Increment Mo (1/7)") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(incPct, { incPct = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Annual Inc %") }, modifier = Modifier.weight(1f), singleLine = true)
        }
    }
}

@Composable
internal fun BulkSalaryUpdateDialog(
    memberName: String,
    onApply: (Int, Int, Double?, Double?) -> Unit,
    onDismiss: () -> Unit
) {
    val curYear = Calendar.getInstance().get(Calendar.YEAR)
    var year by remember { mutableStateOf(curYear.toString()) }
    var month by remember { mutableStateOf("7") }
    var da by remember { mutableStateOf("58") }
    var hra by remember { mutableStateOf("") }

    FullBoxThemedDialog(
        title = "Bulk Update DA% / HRA% ($memberName)",
        subtitle = "Apply rate revision from any effective month onward",
        onDismiss = onDismiss,
        confirmLabel = "Apply Forward",
        onConfirm = {
            onApply(
                year.toIntOrNull() ?: curYear,
                (month.toIntOrNull() ?: 1).coerceIn(1, 12),
                da.toDoubleOrNull(),
                hra.toDoubleOrNull()
            )
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("From Year") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(month, { month = it.filter(Char::isDigit).take(2) }, label = { Text("From Month") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        OutlinedTextField(da, { da = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("New DA % (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(hra, { hra = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("New HRA % (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    }
}

@Composable
internal fun AddEditDaArrearDialog(
    memberName: String,
    existing: DaArrearEntity?,
    defaultBasic: Double,
    onSave: (DaArrearEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var status by remember { mutableStateOf(existing?.status ?: "PENDING") }
    var title by remember { mutableStateOf(existing?.eventTitle ?: "DA Hike Arrear") }
    var periodLabel by remember { mutableStateOf(existing?.periodLabel ?: "") }
    var creditDateText by remember {
        mutableStateOf(
            if ((existing?.creditDateMillis ?: 0L) > 0L) FinanceCalculators.formatDateDdMmYyyy(existing!!.creditDateMillis)
            else ""
        )
    }
    var months by remember { mutableStateOf((existing?.monthsCovered ?: 4).toString()) }
    var basic by remember { mutableStateOf((existing?.basicPayBasis ?: defaultBasic).toLong().toString()) }
    var recDa by remember { mutableStateOf((existing?.receivedDaPercent ?: 50.0).toString()) }
    var annDa by remember { mutableStateOf((existing?.announcedDaPercent ?: 53.0).toString()) }
    var grossOverride by remember {
        mutableStateOf(if ((existing?.grossArrearOverride ?: -1.0) >= 0.0) existing!!.grossArrearOverride.toString() else "")
    }
    var empNpsOverride by remember {
        mutableStateOf(if ((existing?.employeeNpsOverride ?: -1.0) >= 0.0) existing!!.employeeNpsOverride.toString() else "")
    }
    var emprNpsOverride by remember {
        mutableStateOf(if ((existing?.employerNpsOverride ?: -1.0) >= 0.0) existing!!.employerNpsOverride.toString() else "")
    }

    FullBoxThemedDialog(
        title = if (existing == null) "Log DA Arrear ($memberName)" else "Edit DA Arrear",
        subtitle = "Auto-computes Gross, 10% Employee NPS, Net In-Hand & 14% Employer NPS (or enter exact bill figures)",
        onDismiss = onDismiss,
        confirmLabel = "Save Arrear",
        onConfirm = {
            val creditMs = if (status == "CREDITED") {
                FinanceCalculators.parseDateDdMmYyyy(creditDateText) ?: System.currentTimeMillis()
            } else 0L
            onSave(
                DaArrearEntity(
                    id = existing?.id ?: 0L,
                    memberName = memberName,
                    eventTitle = title.trim().ifBlank { "DA Arrear" },
                    periodLabel = periodLabel.trim(),
                    monthsCovered = (months.toIntOrNull() ?: 1).coerceAtLeast(1),
                    basicPayBasis = basic.toDoubleOrNull() ?: defaultBasic,
                    receivedDaPercent = recDa.toDoubleOrNull() ?: 50.0,
                    announcedDaPercent = annDa.toDoubleOrNull() ?: 53.0,
                    status = status,
                    creditDateMillis = creditMs,
                    grossArrearOverride = grossOverride.toDoubleOrNull() ?: -1.0,
                    employeeNpsOverride = empNpsOverride.toDoubleOrNull() ?: -1.0,
                    employerNpsOverride = emprNpsOverride.toDoubleOrNull() ?: -1.0
                )
            )
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { onDelete(existing.id) } } else null
    ) {
        CleanTabStrip(
            tabs = listOf("Pending", "Credited"),
            selectedIndex = if (status == "PENDING") 0 else 1,
            onSelect = { status = if (it == 0) "PENDING" else "CREDITED" },
            scrollable = false
        )
        OutlinedTextField(title, { title = it }, label = { Text("Arrear Event & Pay Level") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(periodLabel, { periodLabel = it }, label = { Text("For Which Months (e.g. Jan–Apr 2026)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (status == "CREDITED") {
            OutlinedTextField(creditDateText, { creditDateText = it }, label = { Text("Date of Credit (dd-MM-yyyy)") }, placeholder = { Text("e.g. 24-05-2026") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(months, { months = it.filter(Char::isDigit) }, label = { Text("Months") }, singleLine = true, modifier = Modifier.weight(0.7f))
            OutlinedTextField(basic, { basic = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Basic Pay (₹)") }, singleLine = true, modifier = Modifier.weight(1.3f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(recDa, { recDa = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Received DA %") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(annDa, { annDa = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Announced DA %") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(grossOverride, { grossOverride = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Exact Gross Arrear ₹ (optional override)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(empNpsOverride, { empNpsOverride = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Exact 10% NPS ₹") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(emprNpsOverride, { emprNpsOverride = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Exact 14% Empr ₹") }, singleLine = true, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun AddEditExtraIncomeDialog(
    memberName: String,
    existing: ExtraIncomeEntity?,
    accounts: List<BankAccountEntity>,
    onSave: (ExtraIncomeEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var dateText by remember {
        mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(existing?.creditDateMillis ?: System.currentTimeMillis()))
    }
    var amountText by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Honorarium") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var paymentMode by remember {
        mutableStateOf(
            existing?.paymentModeOrBank
                ?: accounts.firstOrNull()?.let { "${it.bankName} ${it.accountLabel}".trim() }
                ?: ""
        )
    }
    var isTaxable by remember { mutableStateOf(existing?.isTaxable ?: true) }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Extra / Misc Income ($memberName)" else "Edit Extra Income",
        subtitle = "Track Honorarium, Bank Interest, Reimbursements, Bonus & Miscellaneous Credits",
        onDismiss = onDismiss,
        confirmLabel = "Save Entry",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            if (amt > 0.0) {
                val dateMs = FinanceCalculators.parseDateDdMmYyyy(dateText) ?: System.currentTimeMillis()
                onSave(
                    ExtraIncomeEntity(
                        id = existing?.id ?: 0L,
                        memberName = memberName,
                        creditDateMillis = dateMs,
                        amount = amt,
                        category = category,
                        description = description.trim(),
                        paymentModeOrBank = paymentMode.trim(),
                        isTaxable = isTaxable
                    )
                )
            }
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { onDelete(existing.id) } } else null
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(dateText, { dateText = it }, label = { Text("Date (dd-MM-yyyy)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Text("Category", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(FinanceCalculators.extraIncomeCategories) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat) }
                )
            }
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("For What (Description)") },
            placeholder = { Text("e.g. Board Exam Duty / Medical Claim") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = paymentMode,
            onValueChange = { paymentMode = it },
            label = { Text("Payment Mode / Bank Account") },
            placeholder = { Text("e.g. SBI Salary A/c") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (accounts.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(accounts) { acc ->
                    val label = "${acc.bankCode} ${acc.accountLabel}".trim()
                    AssistChip(
                        onClick = { paymentMode = label },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        CleanTabStrip(
            tabs = listOf("Taxable", "Exempt"),
            selectedIndex = if (isTaxable) 0 else 1,
            onSelect = { isTaxable = (it == 0) },
            scrollable = false
        )
    }
}

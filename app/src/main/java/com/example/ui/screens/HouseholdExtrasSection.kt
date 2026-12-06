package com.example.ui.screens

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.FinanceCalculators
import com.example.domain.HouseholdPlanningEngine
import com.example.domain.MemberSpendStatus
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.*

private val categoryColorChoices = listOf(
    0xFF0EA5E9L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L,
    0xFF8B5CF6L, 0xFFEC4899L, 0xFF14B8A6L, 0xFF6366F1L
)

/**
 * #2 — Custom Expense Categories Manager Dialog (Add, Hide/Show, Delete custom categories).
 */
@Composable
fun CustomCategoriesManagerDialog(
    customConfigs: List<CustomCategoryEntity>,
    onSaveCategory: (name: String, colorArgb: Long, isHidden: Boolean, isCustom: Boolean) -> Unit,
    onDeleteCategory: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(categoryColorChoices.first()) }
    val configMap = remember(customConfigs) { customConfigs.associateBy { it.name.lowercase() } }

    FullBoxThemedDialog(
        title = "Manage Expense Categories",
        subtitle = "Add your own categories (like Milk & Maid, Kids School, Festivals) or hide unused defaults",
        onDismiss = onDismiss,
        confirmLabel = "Done",
        onConfirm = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("New Category Name") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("custom_cat_name_input")
            )
            Button(
                onClick = {
                    val trimmed = FinanceCalculators.capitalizeAfterSpaces(newName).trim()
                    if (trimmed.isNotBlank()) {
                        onSaveCategory(trimmed, selectedColor, false, true)
                        newName = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("custom_cat_add_btn")
            ) {
                Text("Add")
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categoryColorChoices) { argb ->
                val isSel = selectedColor == argb
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .clickable { selectedColor = argb },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSel) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Selected color",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider()
        Text("Custom Categories", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        val onlyCustom = customConfigs.filter { it.isCustom && FinanceCalculators.expenseCategories.none { b -> b.equals(it.name, true) } }
        if (onlyCustom.isEmpty()) {
            Text(
                "No custom categories yet. Add one above (e.g. Milk & Maid, Kids School, Puja).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            onlyCustom.forEach { cat ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(cat.colorArgb)))
                        Text(cat.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Row {
                        IconButton(onClick = { onSaveCategory(cat.name, cat.colorArgb, !cat.isHidden, true) }) {
                            Icon(
                                if (cat.isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (cat.isHidden) "Show category" else "Hide category",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteCategory(cat.name) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete category", tint = LossRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        Text("Built-In Categories (Tap Eye to Hide/Show)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FinanceCalculators.expenseCategories.forEach { baseName ->
            val cfg = configMap[baseName.lowercase()]
            val hidden = cfg?.isHidden == true
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = baseName,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = { onSaveCategory(baseName, cfg?.colorArgb ?: 0xFF0EA5E9L, !hidden, false) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (hidden) "Show $baseName" else "Hide $baseName",
                        tint = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else GainGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * #3 — Member-Wise Spend Limits & Side-by-Side Comparison Card.
 */
@Composable
fun MemberSpendLimitsCard(
    breakdown: List<MemberSpendStatus>,
    monthLabel: String,
    masked: Boolean,
    onSetMemberLimit: (memberName: String, limit: Double) -> Unit
) {
    var editingMember by remember { mutableStateOf<MemberSpendStatus?>(null) }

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
                    Text("Family Member Spend & Limits", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("$monthLabel • Tap any member to set monthly limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }

            if (breakdown.isEmpty()) {
                Text("No member expenses yet this month.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                breakdown.forEach { row ->
                    val barColor = when {
                        row.isOverLimit -> LossRed
                        row.isNearLimit -> WarningAmber
                        else -> GainGreen
                    }
                    Surface(
                        onClick = { editingMember = row },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth().testTag("member_limit_row_${row.memberName.lowercase()}")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(row.memberName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${"%.0f".format(row.householdSharePercent)}% share • ${row.txCount} tx",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (row.monthlyLimit > 0.0) {
                                        "${FinanceCalculators.formatCompactInr(row.spent, masked)} / ${FinanceCalculators.formatCompactInr(row.monthlyLimit, masked)}"
                                    } else {
                                        FinanceCalculators.formatCompactInr(row.spent, masked)
                                    },
                                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (row.isOverLimit) LossRed else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            val displayProgress = if (row.monthlyLimit > 0.0) {
                                row.progress
                            } else {
                                (row.householdSharePercent / 100.0).toFloat().coerceIn(0f, 1f)
                            }
                            LinearProgressIndicator(
                                progress = { displayProgress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                                color = if (row.monthlyLimit > 0.0) barColor else MaterialTheme.colorScheme.primary
                            )
                            if (row.monthlyLimit <= 0.0) {
                                Text("Tap to set monthly allowance limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            } else if (row.isOverLimit) {
                                Text(
                                    "Over limit by ${FinanceCalculators.formatCompactInr(-row.remaining, masked)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LossRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingMember?.let { target ->
        var limitText by remember(target.memberName) {
            mutableStateOf(if (target.monthlyLimit > 0.0) target.monthlyLimit.toLong().toString() else "")
        }
        FullBoxThemedDialog(
            title = "Monthly Limit — ${target.memberName}",
            subtitle = "Set a monthly spend limit for ${target.memberName} (leave 0 to remove limit)",
            onDismiss = { editingMember = null },
            confirmLabel = "Save Limit",
            onConfirm = {
                onSetMemberLimit(target.memberName, limitText.toDoubleOrNull() ?: 0.0)
                editingMember = null
            }
        ) {
            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Monthly Limit (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("member_limit_input")
            )
        }
    }
}

/**
 * #4 — Accidental Duplicate Expense Guard Dialog.
 */
@Composable
fun DuplicateExpenseGuardDialog(
    matchingTransactions: List<TransactionEntity>,
    amount: Double,
    category: String,
    masked: Boolean,
    onLogAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val first = matchingTransactions.firstOrNull()
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
    FullBoxThemedDialog(
        title = "Possible Duplicate Expense",
        subtitle = "A matching expense was already logged within the last 24 hours",
        onDismiss = onDismiss,
        confirmLabel = "Log Anyway",
        onConfirm = onLogAnyway
    ) {
        Surface(
            color = WarningAmber.copy(alpha = 0.14f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${FinanceCalculators.formatCompactInr(amount, masked)} • $category",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (first != null) {
                    Text(
                        "Existing entry by ${first.familyMember.ifBlank { "Self" }} on ${timeFmt.format(Date(first.dateMillis))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (first.merchantOrNote.isNotBlank()) {
                        Text("Note: ${first.merchantOrNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text(
            "Avoid double-counting when two family members log the same bill. Tap \"Log Anyway\" if this is a separate purchase.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * #5 — Daily Utility Attendance & Monthly Bill Tracker (Milk, Maid, Tiffin, Newspaper).
 */
@Composable
fun DailyUtilityTrackerSection(
    services: List<UtilityServiceEntity>,
    attendance: List<UtilityAttendanceEntity>,
    selectedYear: Int,
    selectedMonthZeroBased: Int,
    masked: Boolean,
    onSaveService: (UtilityServiceEntity) -> Unit,
    onDeleteService: (Long) -> Unit,
    onSetDayQuantity: (serviceId: Long, year: Int, monthOneBased: Int, day: Int, qty: Double) -> Unit,
    onFillMonthDefault: (UtilityServiceEntity, Int, Int) -> Unit,
    onLogBillAsExpense: (UtilityServiceEntity, String, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val monthOneBased = selectedMonthZeroBased + 1
    val monthLabel = FinanceCalculators.formatMonthYear(selectedYear, monthOneBased)
    var showAddDialog by remember { mutableStateOf(false) }
    var editingService by remember { mutableStateOf<UtilityServiceEntity?>(null) }
    var editingDayTarget by remember { mutableStateOf<Pair<UtilityServiceEntity, Int>?>(null) }

    val summaries = remember(services, attendance, selectedYear, monthOneBased) {
        services.map { svc ->
            HouseholdPlanningEngine.computeUtilityMonthBill(svc, attendance, selectedYear, monthOneBased)
        }
    }
    val totalMonthlyUtilityBill = remember(summaries) { summaries.sumOf { it.calculatedBill } }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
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
                            Text("Daily Utility & Attendance Bills", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("$monthLabel • Milk, Maid, Tiffin & Newspaper", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier.testTag("add_utility_service_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Estimated Month-End Total", style = MaterialTheme.typography.bodySmall)
                        Text(
                            FinanceCalculators.formatCompactInr(totalMonthlyUtilityBill, masked),
                            style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    // Quick one-tap household presets when empty
                    if (services.isEmpty()) {
                        Text("Quick Presets:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val presets = listOf(
                                UtilityServiceEntity(name = "Daily Milk", serviceType = "PER_UNIT", unitLabel = "L", ratePerUnit = 66.0, defaultDailyQty = 1.0),
                                UtilityServiceEntity(name = "House Maid", serviceType = "MONTHLY_FIXED", unitLabel = "Day", monthlyRate = 3000.0, defaultDailyQty = 1.0),
                                UtilityServiceEntity(name = "Tiffin Service", serviceType = "PER_UNIT", unitLabel = "Tiffin", ratePerUnit = 100.0, defaultDailyQty = 1.0),
                                UtilityServiceEntity(name = "Newspaper", serviceType = "PER_UNIT", unitLabel = "Paper", ratePerUnit = 8.0, defaultDailyQty = 1.0)
                            )
                            items(presets) { preset ->
                                AssistChip(
                                    onClick = { onSaveService(preset) },
                                    label = { Text("+ ${preset.name}", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        items(summaries, key = { it.service.id }) { summary ->
            val svc = summary.service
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
                            Text(svc.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (svc.serviceType == "MONTHLY_FIXED") {
                                    "Fixed ${FinanceCalculators.formatCompactInr(svc.monthlyRate, masked)}/mo • Absent: ${summary.absentDays}d"
                                } else {
                                    "${FinanceCalculators.formatCompactInr(svc.ratePerUnit, masked)}/${svc.unitLabel} • Delivered: ${"%.1f".format(summary.totalQuantity)} ${svc.unitLabel} (${summary.presentDays}d)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            FinanceCalculators.formatCompactInr(summary.calculatedBill, masked),
                            style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Interactive day grid (7 columns)
                    val rows = (1..summary.daysInMonth).chunked(7)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        rows.forEach { weekDays ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                weekDays.forEach { day ->
                                    val qty = summary.dayQuantities[day]
                                    val bg = when {
                                        qty == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        qty <= 0.0 -> LossRed.copy(alpha = 0.18f)
                                        else -> GainGreen.copy(alpha = 0.22f)
                                    }
                                    val txtColor = when {
                                        qty == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                        qty <= 0.0 -> LossRed
                                        else -> GainGreen
                                    }
                                    Surface(
                                        onClick = {
                                            if (svc.serviceType == "MONTHLY_FIXED") {
                                                // Toggle Present (1.0) <-> Absent (0.0)
                                                val nextQty = if (qty == null || qty > 0.0) 0.0 else 1.0
                                                onSetDayQuantity(svc.id, selectedYear, monthOneBased, day, nextQty)
                                            } else {
                                                // Quick toggle unmarked -> defaultQty -> 0 (absent) -> custom dialog on repeat
                                                when {
                                                    qty == null -> onSetDayQuantity(svc.id, selectedYear, monthOneBased, day, svc.defaultDailyQty)
                                                    qty > 0.0 -> editingDayTarget = svc to day
                                                    else -> onSetDayQuantity(svc.id, selectedYear, monthOneBased, day, svc.defaultDailyQty)
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = bg,
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text("$day", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = txtColor)
                                            val sub = when {
                                                qty == null -> "·"
                                                qty <= 0.0 -> "X"
                                                svc.serviceType == "MONTHLY_FIXED" -> "P"
                                                else -> if (qty % 1.0 == 0.0) "${qty.toInt()}" else "%.1f".format(qty)
                                            }
                                            Text(sub, style = MaterialTheme.typography.labelSmall, color = txtColor)
                                        }
                                    }
                                }
                                repeat(7 - weekDays.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Text(
                        text = if (svc.serviceType == "MONTHLY_FIXED") {
                            "Tap any day to mark Absent (X) or Present (P) — bill deducts absent days automatically."
                        } else {
                            "Tap day to mark ${svc.defaultDailyQty} ${svc.unitLabel}; tap again to change quantity or mark skipped (0)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onFillMonthDefault(svc, selectedYear, monthOneBased) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("Fill Days", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        Button(
                            onClick = { onLogBillAsExpense(svc, monthLabel, summary.calculatedBill) },
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("Log Bill Expense", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        IconButton(onClick = { editingService = svc }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit utility", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteService(svc.id) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete utility", tint = LossRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingService != null) {
        AddEditUtilityServiceDialog(
            existing = editingService,
            onSave = {
                onSaveService(it)
                showAddDialog = false
                editingService = null
            },
            onDismiss = {
                showAddDialog = false
                editingService = null
            }
        )
    }

    editingDayTarget?.let { (svc, day) ->
        val currentQty = summaries.firstOrNull { it.service.id == svc.id }?.dayQuantities?.get(day) ?: svc.defaultDailyQty
        var qtyInput by remember(svc.id, day) { mutableStateOf(currentQty.toString()) }
        FullBoxThemedDialog(
            title = "${svc.name} — Day $day",
            subtitle = "Enter quantity in ${svc.unitLabel} (0 = skipped / not delivered)",
            onDismiss = { editingDayTarget = null },
            confirmLabel = "Save",
            onConfirm = {
                onSetDayQuantity(svc.id, selectedYear, monthOneBased, day, qtyInput.toDoubleOrNull() ?: 0.0)
                editingDayTarget = null
            }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.0, 0.5, 1.0, 1.5, 2.0).forEach { quick ->
                    FilterChip(
                        selected = qtyInput.toDoubleOrNull() == quick,
                        onClick = { qtyInput = quick.toString() },
                        label = { Text(if (quick == 0.0) "Skip" else "$quick") }
                    )
                }
            }
            OutlinedTextField(
                value = qtyInput,
                onValueChange = { qtyInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Quantity (${svc.unitLabel})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AddEditUtilityServiceDialog(
    existing: UtilityServiceEntity?,
    onSave: (UtilityServiceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var serviceType by remember { mutableStateOf(existing?.serviceType ?: "PER_UNIT") }
    var unitLabel by remember { mutableStateOf(existing?.unitLabel ?: "L") }
    var rateText by remember {
        mutableStateOf(
            if (existing?.serviceType == "MONTHLY_FIXED") existing.monthlyRate.toString()
            else (existing?.ratePerUnit ?: 66.0).toString()
        )
    }
    var defaultQtyText by remember { mutableStateOf((existing?.defaultDailyQty ?: 1.0).toString()) }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Daily Utility" else "Edit ${existing.name}",
        subtitle = "Track Milk, Maid, Tiffin, Newspaper or Water Can daily attendance & monthly bill",
        onDismiss = onDismiss,
        confirmLabel = "Save",
        onConfirm = {
            val cleaned = FinanceCalculators.capitalizeAfterSpaces(name).trim()
            val rate = rateText.toDoubleOrNull() ?: 0.0
            if (cleaned.isNotBlank() && rate > 0.0) {
                onSave(
                    UtilityServiceEntity(
                        id = existing?.id ?: 0L,
                        name = cleaned,
                        serviceType = serviceType,
                        unitLabel = unitLabel.trim().ifBlank { "Unit" },
                        ratePerUnit = if (serviceType == "PER_UNIT") rate else 0.0,
                        monthlyRate = if (serviceType == "MONTHLY_FIXED") rate else 0.0,
                        defaultDailyQty = (defaultQtyText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.5)
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Utility Name (e.g. Milk, Maid, Tiffin)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("utility_name_input")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = serviceType == "PER_UNIT",
                onClick = { serviceType = "PER_UNIT" },
                label = { Text("Per Unit (Milk/Tiffin)") }
            )
            FilterChip(
                selected = serviceType == "MONTHLY_FIXED",
                onClick = { serviceType = "MONTHLY_FIXED" },
                label = { Text("Monthly Fixed (Maid)") }
            )
        }
        OutlinedTextField(
            value = rateText,
            onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
            label = {
                Text(
                    if (serviceType == "MONTHLY_FIXED") "Monthly Fixed Rate (${FinanceCalculators.activeCurrencySymbol})"
                    else "Rate per Unit (${FinanceCalculators.activeCurrencySymbol})"
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (serviceType == "PER_UNIT") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = unitLabel,
                    onValueChange = { unitLabel = FinanceCalculators.capitalizeAfterSpaces(it) },
                    label = { Text("Unit (L/Tiffin/Can)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = defaultQtyText,
                    onValueChange = { defaultQtyText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Default Daily Qty") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * #6 — Reimbursable Claims & #Tag Filter Strip Card inside Expenses.
 */
@Composable
fun ReimbursementAndTagsCard(
    transactions: List<TransactionEntity>,
    selectedTag: String?,
    showPendingOnly: Boolean,
    masked: Boolean,
    onSelectTag: (String?) -> Unit,
    onTogglePendingOnly: () -> Unit,
    onCycleReimbursement: (TransactionEntity) -> Unit
) {
    val summary = remember(transactions) { HouseholdPlanningEngine.computeReimbursementSummary(transactions) }
    val pendingList = remember(transactions) {
        transactions.filter { it.type == "EXPENSE" && it.reimbursementStatus == "PENDING" }.take(5)
    }

    if (summary.pendingCount == 0 && summary.reimbursedCount == 0 && summary.tagBreakdown.isEmpty()) return

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Claims & #Tags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (summary.pendingCount > 0) {
                    FilterChip(
                        selected = showPendingOnly,
                        onClick = onTogglePendingOnly,
                        label = {
                            Text(
                                "Pending: ${FinanceCalculators.formatCompactInr(summary.pendingAmount, masked)} (${summary.pendingCount})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("filter_pending_claims_chip")
                    )
                } else if (summary.reimbursedCount > 0) {
                    StatusPill(
                        text = "Reimbursed: ${FinanceCalculators.formatCompactInr(summary.reimbursedAmount, masked)}",
                        color = GainGreen
                    )
                }
            }

            if (summary.tagBreakdown.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedTag == null,
                            onClick = { onSelectTag(null) },
                            label = { Text("All Tags", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(summary.tagBreakdown.take(10)) { tagRow ->
                        FilterChip(
                            selected = selectedTag.equals(tagRow.tag, ignoreCase = true),
                            onClick = { onSelectTag(if (selectedTag.equals(tagRow.tag, true)) null else tagRow.tag) },
                            label = {
                                Text(
                                    "${tagRow.tag} • ${FinanceCalculators.formatCompactInr(tagRow.totalAmount, masked)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            if (pendingList.isNotEmpty()) {
                pendingList.forEach { tx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tx.merchantOrNote.ifBlank { tx.category },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${FinanceCalculators.formatCompactInr(tx.amount, masked)} • ${tx.tags.ifBlank { tx.category }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onCycleReimbursement(tx) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Mark Reimbursed", style = MaterialTheme.typography.labelSmall, color = GainGreen)
                        }
                    }
                }
            }
        }
    }
}

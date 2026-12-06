package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NetWorthSnapshotEntity
import com.example.domain.FinanceCalculators
import com.example.domain.UpcomingEventItem
import com.example.domain.WealthAuditSummary
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import kotlin.math.abs

@Composable
fun NetWorthHistoryCard(
    snapshots: List<NetWorthSnapshotEntity>,
    liveAudit: WealthAuditSummary,
    masked: Boolean,
    onLogSnapshotNow: () -> Unit,
    onOpenManualSnapshot: () -> Unit,
    onDeleteSnapshot: (Long) -> Unit
) {
    val curMonthKey = remember { FinanceCalculators.currentMonthKey() }
    val displayPoints = remember(snapshots, liveAudit, curMonthKey) {
        val sorted = snapshots.sortedBy { it.monthKey }.toMutableList()
        val livePoint = NetWorthSnapshotEntity(
            id = -1L,
            monthKey = curMonthKey,
            totalAssets = liveAudit.totalAssets,
            totalLiabilities = liveAudit.totalLiabilities,
            netWorth = liveAudit.netWorth
        )
        val idx = sorted.indexOfFirst { it.monthKey == curMonthKey }
        if (idx >= 0) {
            sorted[idx] = sorted[idx].copy(
                totalAssets = liveAudit.totalAssets,
                totalLiabilities = liveAudit.totalLiabilities,
                netWorth = liveAudit.netWorth
            )
        } else if (liveAudit.totalAssets > 0.0 || liveAudit.totalLiabilities > 0.0) {
            sorted.add(livePoint)
        }
        sorted.takeLast(12)
    }

    var showHistoryList by remember { mutableStateOf(false) }

    val momDelta = remember(displayPoints) {
        if (displayPoints.size >= 2) {
            val prev = displayPoints[displayPoints.size - 2].netWorth
            val curr = displayPoints.last().netWorth
            val diff = curr - prev
            val pct = if (abs(prev) > 1.0) (diff / abs(prev)) * 100.0 else 0.0
            diff to pct
        } else null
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
                    Icon(Icons.Rounded.ShowChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Net Worth History & Growth", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${displayPoints.size} month${if (displayPoints.size == 1) "" else "s"} tracked",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (momDelta != null) {
                    val (diff, pct) = momDelta
                    val positive = diff >= 0.0
                    StatusPill(
                        text = "${if (positive) "+" else ""}${FinanceCalculators.compactInr(diff, masked)} (${if (positive) "+" else ""}${"%.1f".format(pct)}%)",
                        color = if (positive) GainGreen else LossRed
                    )
                }
            }

            if (displayPoints.size >= 2) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                val maxVal = displayPoints.maxOf { maxOf(it.netWorth, it.totalAssets) }.coerceAtLeast(1.0)
                val minVal = displayPoints.minOf { minOf(it.netWorth, 0.0) }
                val range = (maxVal - minVal).coerceAtLeast(1.0)

                Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp)) {
                        val w = size.width
                        val h = size.height
                        val stepX = if (displayPoints.size > 1) w / (displayPoints.size - 1) else w

                        // Subtle horizontal grid lines
                        for (i in 0..3) {
                            val y = h * (i / 3f)
                            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                        }

                        val nwCoords = displayPoints.mapIndexed { idx, pt ->
                            val x = idx * stepX
                            val norm = ((pt.netWorth - minVal) / range).toFloat().coerceIn(0f, 1f)
                            Offset(x, h - norm * h)
                        }

                        // Area fill under Net Worth curve
                        val fillPath = Path().apply {
                            moveTo(nwCoords.first().x, h)
                            nwCoords.forEach { lineTo(it.x, it.y) }
                            lineTo(nwCoords.last().x, h)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(primaryColor.copy(alpha = 0.28f), Color.Transparent)
                            )
                        )

                        // Net Worth trend line
                        val linePath = Path().apply {
                            nwCoords.forEachIndexed { idx, pt ->
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }
                        drawPath(
                            path = linePath,
                            color = primaryColor,
                            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Data nodes
                        nwCoords.forEach { pt ->
                            drawCircle(Color.White, radius = 9f, center = pt)
                            drawCircle(primaryColor, radius = 5.5f, center = pt)
                        }
                    }
                }

                // Month labels strip
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val labels = if (displayPoints.size <= 5) displayPoints else listOf(
                        displayPoints.first(),
                        displayPoints[displayPoints.size / 2],
                        displayPoints.last()
                    )
                    labels.forEach { pt ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = pt.monthKey,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FinanceCalculators.compactInr(pt.netWorth, masked),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Log today's snapshot or add a past month to unlock your monthly Net Worth growth chart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onLogSnapshotNow,
                    modifier = Modifier.weight(1f).testTag("log_nw_snapshot_now_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save $curMonthKey")
                }
                OutlinedButton(
                    onClick = onOpenManualSnapshot,
                    modifier = Modifier.weight(1f).testTag("add_past_nw_snapshot_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Month")
                }
            }

            if (snapshots.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { showHistoryList = !showHistoryList }.padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (showHistoryList) "Hide Monthly Log (${snapshots.size})" else "View Monthly Log (${snapshots.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        if (showHistoryList) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (showHistoryList) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        snapshots.sortedByDescending { it.monthKey }.take(12).forEach { snap ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(snap.monthKey, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Assets ${FinanceCalculators.compactInr(snap.totalAssets, masked)} • Debt ${FinanceCalculators.compactInr(snap.totalLiabilities, masked)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            FinanceCalculators.compactInr(snap.netWorth, masked),
                                            style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = if (snap.netWorth >= 0) GainGreen else LossRed
                                        )
                                        IconButton(
                                            onClick = { onDeleteSnapshot(snap.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete snapshot", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

@Composable
fun AddNetWorthSnapshotDialog(
    liveAudit: WealthAuditSummary,
    onSave: (monthKey: String, assets: Double, liabilities: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var monthKey by remember { mutableStateOf(FinanceCalculators.currentMonthKey()) }
    var assetsText by remember { mutableStateOf(if (liveAudit.totalAssets > 0) "%.0f".format(liveAudit.totalAssets) else "") }
    var debtText by remember { mutableStateOf(if (liveAudit.totalLiabilities > 0) "%.0f".format(liveAudit.totalLiabilities) else "0") }

    val previewNw = (assetsText.toDoubleOrNull() ?: 0.0) - (debtText.toDoubleOrNull() ?: 0.0)

    FullBoxThemedDialog(
        title = "Log Monthly Net Worth",
        subtitle = "Record current or past months (YYYY-MM) to track long-term growth",
        onDismiss = onDismiss,
        confirmLabel = "Save Snapshot",
        confirmTestTag = "save_nw_snapshot_dialog_btn",
        onConfirm = {
            val mk = monthKey.trim().ifBlank { FinanceCalculators.currentMonthKey() }
            onSave(mk, assetsText.toDoubleOrNull() ?: 0.0, debtText.toDoubleOrNull() ?: 0.0)
        }
    ) {
        OutlinedTextField(
            value = monthKey,
            onValueChange = { monthKey = it.take(7) },
            label = { Text("Month (YYYY-MM)") },
            placeholder = { Text("e.g. 2026-11") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("nw_month_input")
        )
        OutlinedTextField(
            value = assetsText,
            onValueChange = { assetsText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Total Assets (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("nw_assets_input")
        )
        OutlinedTextField(
            value = debtText,
            onValueChange = { debtText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Total Liabilities / Loans (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("nw_debt_input")
        )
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
                Text("Resulting Net Worth", style = MaterialTheme.typography.labelMedium)
                Text(
                    FinanceCalculators.formatInr(previewNw),
                    style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = if (previewNw >= 0.0) GainGreen else LossRed
                )
            }
        }
    }
}

@Composable
fun UpcomingTimelineCard(
    events: List<UpcomingEventItem>,
    masked: Boolean,
    compactLimit: Int? = null
) {
    val windows = listOf(30L to "30 Days", 90L to "90 Days", 180L to "180 Days")
    var selectedWindowIdx by remember { mutableIntStateOf(1) } // Default 90 Days
    val windowDays = windows[selectedWindowIdx].first

    val filtered = remember(events, windowDays) {
        events.filter { it.daysUntil <= windowDays }
    }
    val displayed = if (compactLimit != null) filtered.take(compactLimit) else filtered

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
                    Icon(Icons.Rounded.EventAvailable, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Upcoming Maturities & Renewals", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "FD/RD/SGB, Insurance, EMIs, Cards & Bills",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = "${filtered.size} due",
                    color = if (filtered.any { it.daysUntil <= 7 }) WarningAmber else MaterialTheme.colorScheme.primary
                )
            }

            if (compactLimit == null) {
                CleanTabStrip(
                    tabs = windows.map { it.second },
                    selectedIndex = selectedWindowIdx,
                    onSelect = { selectedWindowIdx = it }
                )
            }

            if (displayed.isEmpty()) {
                Text(
                    "No maturities, policy renewals, EMIs, or bills due in the next $windowDays days.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayed.forEach { ev ->
                        val pillColor = when {
                            ev.daysUntil < 0 -> LossRed
                            ev.daysUntil <= 5 -> WarningAmber
                            ev.category == "MATURITY" -> GainGreen
                            else -> InfoIndigo
                        }
                        val dueLabel = when {
                            ev.daysUntil < 0 -> "Overdue ${abs(ev.daysUntil)}d"
                            ev.daysUntil == 0L -> "Due Today"
                            ev.daysUntil == 1L -> "Tomorrow"
                            else -> "In ${ev.daysUntil}d"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BankLogoBadge(
                                    bankCode = ev.bankCode,
                                    bankName = ev.institutionName.ifBlank { ev.title },
                                    size = 34.dp,
                                    ifscCode = ev.ifscCode
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        ev.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${ev.subtitle} • ${FinanceCalculators.formatDateDdMmYyyy(ev.dueDateMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        FinanceCalculators.compactInr(ev.amount, masked),
                                        style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = if (ev.category == "MATURITY") GainGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                    StatusPill(text = dueLabel, color = pillColor)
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
fun PayCreditCardBillDialog(
    card: com.example.data.local.BankAccountEntity,
    fundingBanks: List<com.example.data.local.BankAccountEntity>,
    masked: Boolean,
    onPay: (fromBank: com.example.data.local.BankAccountEntity, amount: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val fullDue = card.balance.coerceAtLeast(0.0)
    val minDue = (fullDue * 0.05).coerceAtLeast(if (fullDue > 0.0) 200.0.coerceAtMost(fullDue) else 0.0)
    var selectedBankId by remember { mutableLongStateOf(fundingBanks.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf(if (fullDue > 0) "%.2f".format(fullDue).trimEnd('0').trimEnd('.') else "") }
    val selectedBank = fundingBanks.firstOrNull { it.id == selectedBankId }

    FullBoxThemedDialog(
        title = "Pay Credit Card Bill",
        subtitle = "${card.accountLabel} • Due ${FinanceCalculators.formatInr(fullDue, masked)}",
        onDismiss = onDismiss,
        confirmLabel = "Pay Bill",
        confirmTestTag = "confirm_pay_cc_bill_btn",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            if (selectedBank != null && amt > 0.0) {
                onPay(selectedBank, amt)
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BankLogoBadge(
                bankCode = card.bankCode,
                bankName = card.bankName,
                size = 38.dp,
                ifscCode = card.ifscCode
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(card.accountLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Limit ${FinanceCalculators.compactInr(card.creditLimit, masked)} • Due Day ${card.dueDay}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = amountText.toDoubleOrNull()?.let { abs(it - fullDue) < 1.0 } == true,
                onClick = { amountText = "%.2f".format(fullDue).trimEnd('0').trimEnd('.') },
                label = { Text("Full Due") }
            )
            FilterChip(
                selected = amountText.toDoubleOrNull()?.let { abs(it - minDue) < 1.0 } == true,
                onClick = { amountText = "%.0f".format(minDue) },
                label = { Text("Min Due (5%)") }
            )
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Payment Amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("cc_pay_amount_input")
        )

        Text("Pay From Bank Account", style = MaterialTheme.typography.labelLarge)
        if (fundingBanks.isEmpty()) {
            Text(
                "Add a Savings or Current Bank account first to pay your credit card bill.",
                style = MaterialTheme.typography.bodySmall,
                color = LossRed
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                fundingBanks.forEach { bank ->
                    val isSel = bank.id == selectedBankId
                    Surface(
                        onClick = { selectedBankId = bank.id },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BankLogoBadge(bank.bankCode, bank.bankName, size = 30.dp, ifscCode = bank.ifscCode)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bank.accountLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(bank.bankName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                FinanceCalculators.compactInr(bank.balance, masked),
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}


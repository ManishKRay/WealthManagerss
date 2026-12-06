package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.FinanceCalculators
import com.example.domain.TaxAndInsightsEngine
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * #10 Cashflow Forecast (Next 30 / 90 Days) combining Liquid Balances, Expected Salary, EMIs, Bills, Subscriptions & Card Dues.
 */
@Composable
fun CashflowForecastCard(
    bankAccounts: List<BankAccountEntity>,
    salaryEntries: List<SalaryEntryEntity>,
    loans: List<LoanEntity>,
    recurringItems: List<RecurringItemEntity>,
    subscriptions: List<SubscriptionEntity>,
    masked: Boolean
) {
    var horizonDays by remember { mutableIntStateOf(30) }
    var showEvents by remember { mutableStateOf(false) }

    val report = remember(horizonDays, bankAccounts, salaryEntries, loans, recurringItems, subscriptions) {
        TaxAndInsightsEngine.computeCashflowForecast(
            horizonDays = horizonDays,
            bankAccounts = bankAccounts,
            salaryEntries = salaryEntries,
            loans = loans,
            recurringItems = recurringItems,
            subscriptions = subscriptions
        )
    }

    val lineColor = if (report.lowestProjectedBalance < 0.0) LossRed else MaterialTheme.colorScheme.primary

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cashflow_forecast_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Timeline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            "Cashflow Forecast",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Salary, EMIs, Bills, Subs & Card Dues",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = horizonDays == 30,
                        onClick = { horizonDays = 30 },
                        label = { Text("30D", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("forecast_30d_chip")
                    )
                    FilterChip(
                        selected = horizonDays == 90,
                        onClick = { horizonDays = 90 },
                        label = { Text("90D", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("forecast_90d_chip")
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForecastKpiTile(
                    label = "Today Liquid",
                    value = FinanceCalculators.compactInr(report.startingLiquidCash, masked),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ForecastKpiTile(
                    label = "In ${horizonDays}D",
                    value = FinanceCalculators.compactInr(report.endingProjectedBalance, masked),
                    color = if (report.endingProjectedBalance >= report.startingLiquidCash) GainGreen else WarningAmber,
                    modifier = Modifier.weight(1f)
                )
                ForecastKpiTile(
                    label = "Lowest Dip",
                    value = FinanceCalculators.compactInr(report.lowestProjectedBalance, masked),
                    color = if (report.lowestProjectedBalance < 0.0) LossRed else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (report.lowestProjectedBalance < 0.0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LossRed.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = LossRed, modifier = Modifier.size(18.dp))
                        Text(
                            "Projected balance dips below ₹0 around ${TaxAndInsightsEngine.formatShortDay(report.lowestBalanceDateMillis)}. Review upcoming dues.",
                            style = MaterialTheme.typography.labelSmall,
                            color = LossRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Projected Balance Trajectory Canvas
            if (report.points.size >= 2) {
                val minVal = report.points.minOf { it.projectedBalance }
                val maxVal = report.points.maxOf { it.projectedBalance }
                val range = (maxVal - minVal).coerceAtLeast(1.0)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .padding(vertical = 4.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val stepX = w / (report.points.size - 1).coerceAtLeast(1)

                    // Zero reference line if crossing 0
                    if (minVal < 0.0 && maxVal > 0.0) {
                        val zeroY = h - (((0.0 - minVal) / range).toFloat() * h)
                        drawLine(
                            color = LossRed.copy(alpha = 0.35f),
                            start = Offset(0f, zeroY),
                            end = Offset(w, zeroY),
                            strokeWidth = 2f
                        )
                    }

                    val strokePath = Path()
                    val fillPath = Path()
                    report.points.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val normY = ((pt.projectedBalance - minVal) / range).toFloat()
                        val y = h - (normY * (h - 14f)) - 7f
                        if (idx == 0) {
                            strokePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            strokePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.26f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = lineColor,
                        style = Stroke(width = 5f, cap = StrokeCap.Round)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "In: +${FinanceCalculators.compactInr(report.totalExpectedInflow, masked)}  •  Out: -${FinanceCalculators.compactInr(report.totalExpectedOutflow, masked)}",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.upcomingEvents.isNotEmpty()) {
                    TextButton(
                        onClick = { showEvents = !showEvents },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text(if (showEvents) "Hide Events" else "Events (${report.upcomingEvents.size})", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (showEvents && report.upcomingEvents.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.upcomingEvents.take(8).forEach { ev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${TaxAndInsightsEngine.formatShortDay(ev.dateMillis)} • ${ev.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "${if (ev.delta >= 0) "+" else "-"}${FinanceCalculators.formatInr(kotlin.math.abs(ev.delta), masked)}",
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (ev.delta >= 0) GainGreen else LossRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastKpiTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        }
    }
}

/**
 * #14 Multi-Account Self-Transfer & ATM Cash Withdrawal Reconciler Dialog.
 */
@Composable
fun SelfTransferDialog(
    accounts: List<BankAccountEntity>,
    onDismiss: () -> Unit,
    onConfirmTransfer: (fromAccountId: Long, toAccountId: Long?, amount: Double, isAtmWithdrawal: Boolean, note: String) -> Unit
) {
    val liquidAccounts = remember(accounts) { accounts.filter { it.accountType != "CREDIT_CARD" } }
    var isAtmMode by remember { mutableStateOf(false) }
    var fromId by remember(liquidAccounts) { mutableLongStateOf(liquidAccounts.firstOrNull()?.id ?: 0L) }
    var toId by remember(liquidAccounts) { mutableLongStateOf(liquidAccounts.getOrNull(1)?.id ?: liquidAccounts.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    FullBoxThemedDialog(
        title = "Self-Transfer / ATM Cash",
        subtitle = "Moves money between your accounts atomically as a TRANSFER without inflating Expenses or Income",
        onDismiss = onDismiss,
        confirmLabel = "Transfer",
        confirmTestTag = "confirm_self_transfer_btn",
        onConfirm = if (liquidAccounts.isNotEmpty()) {
            {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (fromId > 0L && amt > 0.0) {
                    val target = if (isAtmMode) null else toId.takeIf { it > 0L && it != fromId }
                    if (isAtmMode || target != null) {
                        onConfirmTransfer(fromId, target, amt, isAtmMode, note.trim())
                        onDismiss()
                    }
                }
            }
        } else null
    ) {
        Text("Transfer Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        CleanTabStrip(
            tabs = listOf("Account Transfer", "ATM Cash"),
            selectedIndex = if (!isAtmMode) 0 else 1,
            onSelect = { isAtmMode = it == 1 },
            scrollable = false
        )

        if (liquidAccounts.isEmpty()) {
            Text(
                "Add at least one Bank / Wallet account in Wealth first.",
                style = MaterialTheme.typography.bodySmall,
                color = LossRed
            )
        } else {
            Text("From Account", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(liquidAccounts) { acc ->
                    FilterChip(
                        selected = fromId == acc.id,
                        onClick = { fromId = acc.id },
                        leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                        label = { Text("${acc.accountLabel} (${FinanceCalculators.compactInr(acc.balance)})", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (!isAtmMode) {
                Text("To Account", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(liquidAccounts.filter { it.id != fromId }) { acc ->
                        FilterChip(
                            selected = toId == acc.id,
                            onClick = { toId = acc.id },
                            leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                            label = { Text(acc.accountLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GainGreen.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Credits your Cash Wallet automatically (creates one if not present).",
                        style = MaterialTheme.typography.labelSmall,
                        color = GainGreen,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("self_transfer_amount_input")
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * #9 Capital Gains (STCG / LTCG / Crypto) & Dividend Log Card for Indian Tax Planning.
 */
@Composable
fun CapitalGainsAndDividendsCard(
    entries: List<CapitalGainDividendEntity>,
    masked: Boolean,
    onAddEntry: (CapitalGainDividendEntity) -> Unit,
    onDeleteEntry: (Long) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val fyLabel = remember { TaxAndInsightsEngine.currentIndianFyLabel() }

    val summary = remember(entries) {
        var stcg = 0.0
        var ltcg = 0.0
        var crypto = 0.0
        var dividends = 0.0
        entries.forEach { e ->
            if (e.entryType == "DIVIDEND") {
                dividends += e.sellOrDividendValue.coerceAtLeast(0.0)
            } else {
                val gain = e.sellOrDividendValue - e.buyValue
                val days = if (e.buyDateMillis > 0L) {
                    TimeUnit.MILLISECONDS.toDays((e.sellOrPayDateMillis - e.buyDateMillis).coerceAtLeast(0L))
                } else 0L
                when (e.assetClass) {
                    "CRYPTO" -> crypto += gain.coerceAtLeast(0.0)
                    "DEBT_GOLD" -> stcg += gain
                    else -> if (days >= 365L) ltcg += gain else stcg += gain
                }
            }
        }
        val ltcgExemption = 125_000.0
        val estTax = (stcg.coerceAtLeast(0.0) * 0.20) +
            ((ltcg - ltcgExemption).coerceAtLeast(0.0) * 0.125) +
            (crypto * 0.30)
        mapOf(
            "stcg" to stcg,
            "ltcg" to ltcg,
            "crypto" to crypto,
            "dividends" to dividends,
            "tax" to estTax
        )
    }

    val ltcgVal = summary["ltcg"] ?: 0.0
    val ltcgExemptionRatio = (ltcgVal.coerceAtLeast(0.0) / 125_000.0).toFloat().coerceIn(0f, 1f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("capital_gains_dividends_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Capital Gains & Dividends ($fyLabel)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "STCG 20% • LTCG 12.5% (>₹1.25L) • Crypto 30%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_capital_gain_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log", style = MaterialTheme.typography.labelSmall)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForecastKpiTile("STCG", FinanceCalculators.compactInr(summary["stcg"] ?: 0.0, masked), WarningAmber, Modifier.weight(1f))
                ForecastKpiTile("LTCG", FinanceCalculators.compactInr(ltcgVal, masked), GainGreen, Modifier.weight(1f))
                ForecastKpiTile("Dividends", FinanceCalculators.compactInr(summary["dividends"] ?: 0.0, masked), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }

            // ₹1.25L LTCG Tax-Free Exemption Progress
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("LTCG ₹1.25L Exemption Used", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${FinanceCalculators.compactInr(ltcgVal.coerceAtMost(125_000.0), masked)} / ₹1.25L",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { ltcgExemptionRatio },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = if (ltcgVal > 125_000.0) WarningAmber else GainGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Est. Capital Gains Tax", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        FinanceCalculators.formatInr(summary["tax"] ?: 0.0, masked),
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = LossRed
                    )
                }
            }

            if (entries.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                entries.take(8).forEach { entry ->
                    val isDiv = entry.entryType == "DIVIDEND"
                    val gain = if (isDiv) entry.sellOrDividendValue else (entry.sellOrDividendValue - entry.buyValue)
                    val dateStr = SimpleDateFormat("dd MMM yy", Locale.US).format(Date(entry.sellOrPayDateMillis))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(entry.assetName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                StatusPill(
                                    text = if (isDiv) "DIV" else entry.assetClass.replace("_", " "),
                                    color = if (isDiv) GainGreen else MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                if (isDiv) "Dividend • $dateStr"
                                else "Buy ${FinanceCalculators.compactInr(entry.buyValue, masked)} → Sell ${FinanceCalculators.compactInr(entry.sellOrDividendValue, masked)} • $dateStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${if (gain >= 0) "+" else ""}${FinanceCalculators.formatInr(gain, masked)}",
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (gain >= 0) GainGreen else LossRed
                            )
                            IconButton(onClick = { onDeleteEntry(entry.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", tint = LossRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCapitalGainDividendDialog(
            defaultFy = fyLabel,
            onDismiss = { showAddDialog = false },
            onSave = {
                onAddEntry(it)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddCapitalGainDividendDialog(
    defaultFy: String,
    onDismiss: () -> Unit,
    onSave: (CapitalGainDividendEntity) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    var entryType by remember { mutableStateOf("CAPITAL_GAIN") }
    var assetClass by remember { mutableStateOf("EQUITY_MF") }
    var assetName by remember { mutableStateOf("") }
    var buyValText by remember { mutableStateOf("") }
    var sellOrDivText by remember { mutableStateOf("") }
    var buyDateText by remember { mutableStateOf(fmt.format(Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(400)))) }
    var sellDateText by remember { mutableStateOf(fmt.format(Date())) }
    var notes by remember { mutableStateOf("") }

    FullBoxThemedDialog(
        title = "Log Capital Gain / Dividend",
        subtitle = "Track STCG (20%), LTCG (12.5% above ₹1.25L), Crypto (30%) & Dividends",
        onDismiss = onDismiss,
        confirmLabel = "Save Entry",
        confirmTestTag = "save_capital_gain_btn",
        onConfirm = {
            val sellAmt = sellOrDivText.toDoubleOrNull() ?: 0.0
            if (assetName.isBlank() || sellAmt <= 0.0) return@FullBoxThemedDialog
            val buyAmt = if (entryType == "CAPITAL_GAIN") (buyValText.toDoubleOrNull() ?: 0.0) else 0.0
            val buyTs = if (entryType == "CAPITAL_GAIN") (runCatching { fmt.parse(buyDateText)?.time }.getOrNull() ?: 0L) else 0L
            val sellTs = runCatching { fmt.parse(sellDateText)?.time }.getOrNull() ?: System.currentTimeMillis()
            onSave(
                CapitalGainDividendEntity(
                    entryType = entryType,
                    assetName = FinanceCalculators.capitalizeAfterSpaces(assetName).trim(),
                    assetClass = if (entryType == "DIVIDEND") "STOCK" else assetClass,
                    buyDateMillis = buyTs,
                    sellOrPayDateMillis = sellTs,
                    buyValue = buyAmt,
                    sellOrDividendValue = sellAmt,
                    financialYear = defaultFy,
                    notes = notes.trim()
                )
            )
        }
    ) {
        Text("Entry Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        CleanTabStrip(
            tabs = listOf("Realized Sale", "Dividend"),
            selectedIndex = if (entryType == "CAPITAL_GAIN") 0 else 1,
            onSelect = { entryType = if (it == 0) "CAPITAL_GAIN" else "DIVIDEND" },
            scrollable = false
        )
        if (entryType == "CAPITAL_GAIN") {
            Text("Asset Class", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("EQUITY_MF" to "Equity/MF", "STOCK" to "Stock", "DEBT_GOLD" to "Debt/Gold", "CRYPTO" to "Crypto")) { (code, lbl) ->
                    FilterChip(selected = assetClass == code, onClick = { assetClass = code }, label = { Text(lbl, style = MaterialTheme.typography.labelMedium) })
                }
            }
        }
        OutlinedTextField(
            value = assetName,
            onValueChange = { assetName = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Stock / Fund / Coin Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("cg_asset_name_input")
        )
        if (entryType == "CAPITAL_GAIN") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = buyValText,
                    onValueChange = { buyValText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Buy Value (${FinanceCalculators.activeCurrencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sellOrDivText,
                    onValueChange = { sellOrDivText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Sell Value (${FinanceCalculators.activeCurrencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = buyDateText,
                    onValueChange = { buyDateText = it },
                    label = { Text("Buy Date") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sellDateText,
                    onValueChange = { sellDateText = it },
                    label = { Text("Sell Date") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            OutlinedTextField(
                value = sellOrDivText,
                onValueChange = { sellOrDivText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Dividend Received (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sellDateText,
                onValueChange = { sellDateText = it },
                label = { Text("Credit Date (dd/MM/yyyy)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

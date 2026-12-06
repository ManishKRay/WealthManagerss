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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BankAccountEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import com.example.domain.TaxAndInsightsEngine
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

@Composable
fun MonthlyHeatmapAndInsightsCard(
    year: Int,
    month: Int,
    transactions: List<TransactionEntity>,
    masked: Boolean,
    onSelectDay: (Int) -> Unit
) {
    val insights = remember(year, month, transactions) {
        TaxAndInsightsEngine.computeMonthlySpendingInsights(year, month, transactions)
    }
    var inspectedDay by remember(year, month) { mutableStateOf<Int?>(null) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monthly_heatmap_insights_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = WarningAmber)
                Column {
                    Text(
                        "Spending Heatmap & Streaks",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Tap any day to inspect or open that day",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InsightMiniStat("No-Spend Days", "${insights.noSpendDaysCount}d", GainGreen, Modifier.weight(1f))
                InsightMiniStat("Current Streak", "${insights.currentNoSpendStreak}d", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                InsightMiniStat("Best Streak", "${insights.longestNoSpendStreak}d", WarningAmber, Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val totalCells = insights.firstDayOfWeekOffset + insights.daysInMonth
            val rows = ceil(totalCells / 7.0).toInt()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (c in 0 until 7) {
                            val dayNum = (r * 7 + c) - insights.firstDayOfWeekOffset + 1
                            if (dayNum in 1..insights.daysInMonth) {
                                val spend = insights.dailySpendMap[dayNum] ?: 0.0
                                val ratio = if (insights.maxDailySpend > 0.0) (spend / insights.maxDailySpend).toFloat() else 0f
                                val cellBg = when {
                                    spend <= 0.0 -> GainGreen.copy(alpha = 0.14f)
                                    ratio < 0.35f -> WarningAmber.copy(alpha = 0.24f)
                                    ratio < 0.70f -> LossRed.copy(alpha = 0.32f)
                                    else -> LossRed.copy(alpha = 0.64f)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(cellBg)
                                        .then(
                                            if (inspectedDay == dayNum) Modifier.border(
                                                1.5.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(8.dp)
                                            ) else Modifier
                                        )
                                        .clickable { inspectedDay = dayNum },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                        fontWeight = if (spend > 0.0) FontWeight.Bold else FontWeight.Medium,
                                        color = if (ratio >= 0.70f) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).height(34.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeatmapLegendItem(GainGreen.copy(alpha = 0.25f), "Zero")
                    HeatmapLegendItem(WarningAmber.copy(alpha = 0.35f), "Low")
                    HeatmapLegendItem(LossRed.copy(alpha = 0.64f), "High")
                }
                inspectedDay?.let { d ->
                    val spend = insights.dailySpendMap[d] ?: 0.0
                    TextButton(
                        onClick = { onSelectDay(d) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "Day $d: ${FinanceCalculators.formatInr(spend, masked)} • Open",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (insights.spikeAlerts.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    "Category Spike Alerts (vs 3-Mo Avg)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = LossRed
                )
                insights.spikeAlerts.forEach { spike ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LossRed.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spike.category, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Avg ${FinanceCalculators.formatInr(spike.threeMonthAvg, masked)} → ${FinanceCalculators.formatInr(spike.currentMonthSpend, masked)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(text = "+${spike.increasePercent.toInt()}%", color = LossRed)
                        }
                    }
                }
            }

            if (insights.topMerchants.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Top Merchants This Month", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                val maxAmt = insights.topMerchants.maxOf { it.second }.coerceAtLeast(1.0)
                insights.topMerchants.forEach { (merchant, amt) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                merchant,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                FinanceCalculators.formatInr(amt, masked),
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (amt / maxAmt).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightMiniStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = color.copy(alpha = 0.11f)) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HeatmapLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SubscriptionsBurnRadarSection(
    subscriptions: List<SubscriptionEntity>,
    accounts: List<BankAccountEntity>,
    masked: Boolean,
    onSaveSubscription: (SubscriptionEntity) -> Unit,
    onDeleteSubscription: (Long) -> Unit,
    onLogPayment: (SubscriptionEntity, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingSub by remember { mutableStateOf<SubscriptionEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val activeSubs = remember(subscriptions) { subscriptions.filter { it.isActive } }
    val monthlyBurn = remember(activeSubs) {
        activeSubs.sumOf {
            when (it.billingCycle) {
                "YEARLY" -> it.amount / 12.0
                "QUARTERLY" -> it.amount / 3.0
                else -> it.amount
            }
        }
    }
    val defaultAccountId = accounts.firstOrNull { it.accountType != "CREDIT_CARD" }?.id
        ?: accounts.firstOrNull()?.id ?: 0L

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("subs_burn_summary_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Subscription Burn Radar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${activeSubs.size} active • ${subscriptions.size - activeSubs.size} paused",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { editingSub = null; showDialog = true },
                            modifier = Modifier.testTag("add_subscription_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Sub")
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Monthly Burn", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(FinanceCalculators.formatInr(monthlyBurn, masked), style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = LossRed)
                            }
                        }
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Annualized Cost", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(FinanceCalculators.formatInr(monthlyBurn * 12.0, masked), style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = WarningAmber)
                            }
                        }
                    }
                }
            }
        }

        if (subscriptions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("No Subscriptions Tracked", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Add streaming, broadband, gym, cloud storage, or recurring auto-debit memberships to track annual burn and get renewal alerts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(subscriptions, key = { "sub_${it.id}" }) { sub ->
                val daysLeft = TimeUnit.MILLISECONDS.toDays(sub.nextBillingMillis - System.currentTimeMillis())
                val dueColor = when {
                    !sub.isActive -> MaterialTheme.colorScheme.onSurfaceVariant
                    daysLeft <= 3 -> LossRed
                    daysLeft <= 7 -> WarningAmber
                    else -> GainGreen
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (sub.isActive) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(sub.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        text = if (sub.isActive) sub.billingCycle else "PAUSED",
                                        color = if (sub.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${sub.category}${if (sub.paymentMethod.isNotBlank()) " • ${sub.paymentMethod}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                FinanceCalculators.formatInr(sub.amount, masked),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (sub.isActive) LossRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val nextDate = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(sub.nextBillingMillis))
                            val dueLabel = when {
                                !sub.isActive -> "Paused"
                                daysLeft < 0 -> "Overdue by ${-daysLeft}d"
                                daysLeft == 0L -> "Renews Today"
                                else -> "Renews $nextDate (${daysLeft}d)"
                            }
                            Text(dueLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = dueColor)

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (sub.isActive) {
                                    FilledTonalButton(
                                        onClick = { onLogPayment(sub, defaultAccountId) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Log Paid", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                IconButton(
                                    onClick = { onSaveSubscription(sub.copy(isActive = !sub.isActive)) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        if (sub.isActive) Icons.Rounded.PauseCircleOutline else Icons.Rounded.PlayCircleOutline,
                                        contentDescription = if (sub.isActive) "Pause" else "Resume",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { editingSub = sub; showDialog = true }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteSubscription(sub.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = LossRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AddEditSubscriptionDialog(
            existing = editingSub,
            onDismiss = { showDialog = false },
            onSave = {
                onSaveSubscription(it)
                showDialog = false
            }
        )
    }
}

@Composable
private fun AddEditSubscriptionDialog(
    existing: SubscriptionEntity?,
    onDismiss: () -> Unit,
    onSave: (SubscriptionEntity) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var amountText by remember { mutableStateOf(existing?.amount?.takeIf { it > 0 }?.toString() ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "OTT & Streaming") }
    var cycle by remember { mutableStateOf(existing?.billingCycle ?: "MONTHLY") }
    var nextDateText by remember {
        mutableStateOf(
            dateFmt.format(Date(existing?.nextBillingMillis ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30))))
        )
    }
    var paymentMethod by remember { mutableStateOf(existing?.paymentMethod ?: "UPI AutoPay") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val categories = listOf("OTT & Streaming", "Broadband & Mobile", "Cloud & SaaS", "Gym & Fitness", "Music & News", "Other")
    val cycles = listOf("MONTHLY", "QUARTERLY", "YEARLY")

    FullBoxThemedDialog(
        title = if (existing == null) "Add Subscription" else "Edit Subscription",
        subtitle = "Track recurring OTT, broadband, gym & SaaS auto-debits with renewal alerts",
        onDismiss = onDismiss,
        confirmLabel = if (existing == null) "Save Subscription" else "Update",
        confirmTestTag = "save_subscription_btn",
        onConfirm = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            if (name.isBlank() || amt <= 0.0) return@FullBoxThemedDialog
            val parsedDate = runCatching { dateFmt.parse(nextDateText)?.time }.getOrNull()
                ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30))
            onSave(
                SubscriptionEntity(
                    id = existing?.id ?: 0L,
                    name = FinanceCalculators.capitalizeAfterSpaces(name).trim(),
                    category = category,
                    amount = amt,
                    billingCycle = cycle,
                    nextBillingMillis = parsedDate,
                    paymentMethod = paymentMethod.trim(),
                    isActive = existing?.isActive ?: true,
                    notes = notes.trim()
                )
            )
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Service Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sub_name_input")
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Amount (${FinanceCalculators.activeCurrencySymbol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sub_amount_input")
        )
        Text("Billing Cycle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cycles) { c ->
                FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c, style = MaterialTheme.typography.labelMedium) })
            }
        }
        Text("Category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat, style = MaterialTheme.typography.labelMedium) })
            }
        }
        OutlinedTextField(
            value = nextDateText,
            onValueChange = { nextDateText = it },
            label = { Text("Next Renewal Date (dd/MM/yyyy)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = paymentMethod,
            onValueChange = { paymentMethod = it },
            label = { Text("Auto-Debit Source (UPI / Card)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

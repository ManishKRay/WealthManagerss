package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.FinancialGoalEntity
import com.example.data.local.NetWorthSnapshotEntity
import com.example.domain.FinanceCalculators
import com.example.domain.FinancialHealthReport
import com.example.domain.UpcomingEventItem
import com.example.domain.WealthAuditSummary
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import kotlin.math.roundToInt

/**
 * LazyListScope extension rendering Asset Allocation, Net Worth vs Liabilities,
 * Nominee Coverage Audit, and Financial Goals Tracker inside WealthScreen.
 */
fun LazyListScope.wealthOverviewAndGoalsItems(
    audit: WealthAuditSummary,
    healthReport: FinancialHealthReport,
    goals: List<FinancialGoalEntity>,
    snapshots: List<NetWorthSnapshotEntity>,
    upcomingEvents: List<UpcomingEventItem>,
    masked: Boolean,
    showMissingNominees: Boolean,
    onToggleMissingNominees: () -> Unit,
    onExportFamilyDossier: (maskSensitive: Boolean) -> Unit,
    onLogSnapshotNow: () -> Unit,
    onOpenManualSnapshot: () -> Unit,
    onDeleteSnapshot: (Long) -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (FinancialGoalEntity) -> Unit,
    onTopUpGoal: (FinancialGoalEntity) -> Unit,
    lockersCount: Int = 0,
    lockersAnnualRent: Double = 0.0,
    onOpenLockers: () -> Unit = {},
    propertiesCount: Int = 0,
    propertiesTotalValue: Double = 0.0,
    propertiesMonthlyRent: Double = 0.0,
    onOpenProperties: () -> Unit = {}
) {
    // 1. Net Worth & Asset Allocation Card
    item(key = "wealth_allocation_hero") {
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
                    Column {
                        Text("True Net Worth", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = FinanceCalculators.formatInr(audit.netWorth, masked),
                            style = MaterialTheme.typography.headlineSmall.merge(TabularNumberStyle),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (audit.netWorth >= 0.0) MaterialTheme.colorScheme.primary else LossRed
                        )
                    }
                    StatusPill(
                        text = if (audit.totalLiabilities > 0.0) "Debt ${FinanceCalculators.compactInr(audit.totalLiabilities, masked)}" else "Debt Free",
                        color = if (audit.totalLiabilities > 0.0) LossRed else GainGreen
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Total Assets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.compactInr(audit.totalAssets, masked),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = GainGreen
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Total Liabilities", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.compactInr(audit.totalLiabilities, masked),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (audit.totalLiabilities > 0.0) LossRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (audit.allocationSlices.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Asset Allocation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    CategoryDonutChart(slices = audit.allocationSlices, privacyMasked = masked)
                } else {
                    Text(
                        "Add bank balances, FDs, PF/PPF, stocks, gold, or crypto to view your live asset allocation chart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 1.05 Real Estate & Property Quick-Access Card
    item(key = "wealth_property_shortcut") {
        Card(
            onClick = onOpenProperties,
            modifier = Modifier.fillMaxWidth().testTag("wealth_overview_property_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = GainGreen.copy(alpha = 0.16f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.HomeWork,
                                contentDescription = "Property Portfolio",
                                tint = GainGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Real Estate & Property",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (propertiesCount == 0) {
                                "Flats, Houses, Plots, Commercial, Rent & Tax Due"
                            } else {
                                buildString {
                                    append("$propertiesCount property(s) • ${FinanceCalculators.compactInr(propertiesTotalValue, masked)}")
                                    if (propertiesMonthlyRent > 0.0) {
                                        append(" • Rent ${FinanceCalculators.compactInr(propertiesMonthlyRent, masked)}/mo")
                                    }
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenProperties,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(if (propertiesCount == 0) "+ Add" else "Open", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    // 1.1 Bank Lockers Quick-Access Card
    item(key = "wealth_bank_lockers_shortcut") {
        Card(
            onClick = onOpenLockers,
            modifier = Modifier.fillMaxWidth().testTag("wealth_overview_lockers_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Bank Lockers",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Bank Lockers",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (lockersCount == 0) {
                                "Store locker #, key #, rent due, nominee & contents"
                            } else {
                                "$lockersCount active locker(s) • Annual rent ${FinanceCalculators.compactInr(lockersAnnualRent, masked)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenLockers,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(if (lockersCount == 0) "+ Add" else "Open", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    // 1a. Financial Health Score (0-100), Emergency Runway & Family Emergency Dossier PDF
    item(key = "wealth_health_and_dossier") {
        FinancialHealthScoreCard(
            report = healthReport,
            masked = masked,
            onExportFamilyDossier = onExportFamilyDossier
        )
    }

    // 1b. Net Worth History & Growth Chart
    item(key = "wealth_nw_history") {
        NetWorthHistoryCard(
            snapshots = snapshots,
            liveAudit = audit,
            masked = masked,
            onLogSnapshotNow = onLogSnapshotNow,
            onOpenManualSnapshot = onOpenManualSnapshot,
            onDeleteSnapshot = onDeleteSnapshot
        )
    }

    // 1c. Upcoming Maturities, Renewals, EMIs & Bills Timeline
    item(key = "wealth_upcoming_timeline") {
        UpcomingTimelineCard(
            events = upcomingEvents,
            masked = masked
        )
    }

    // 2. Nominee Coverage Audit Card
    item(key = "wealth_nominee_audit") {
        val covPct = audit.nomineeCoveragePercent
        val covColor = when {
            audit.totalNomineeTrackable == 0 || covPct >= 100 -> GainGreen
            covPct >= 60 -> WarningAmber
            else -> LossRed
        }
        val animProgress by animateFloatAsState(
            targetValue = if (audit.totalNomineeTrackable > 0) covPct / 100f else 1f,
            animationSpec = tween(550, easing = FastOutSlowInEasing),
            label = "nominee_cov_anim"
        )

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
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = covColor, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Nominee Coverage Audit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (audit.totalNomineeTrackable == 0) {
                                    "No accounts or policies to audit yet"
                                } else {
                                    "${audit.nomineeCoveredCount} of ${audit.totalNomineeTrackable} holdings have a nominee"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(text = "$covPct%", color = covColor)
                }

                if (audit.totalNomineeTrackable > 0) {
                    LinearProgressIndicator(
                        progress = { animProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = covColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }

                if (audit.missingNomineeItems.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleMissingNominees() }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${audit.missingNomineeItems.size} item(s) missing a nominee",
                            style = MaterialTheme.typography.labelMedium,
                            color = LossRed,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            if (showMissingNominees) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle missing nominees",
                            tint = LossRed
                        )
                    }

                    AnimatedVisibility(visible = showMissingNominees) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            audit.missingNomineeItems.take(10).forEach { missing ->
                                Surface(
                                    color = LossRed.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(missing.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${missing.sourceType} • ${missing.subtitle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(
                                            FinanceCalculators.compactInr(missing.value, masked),
                                            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. Financial Goals Header
    item(key = "wealth_goals_header") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Financial Goals (${goals.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Track emergency fund, home, education & retirement", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(
                onClick = onAddGoal,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("wealth_add_goal_btn")
            ) {
                Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Goal")
            }
        }
    }

    if (goals.isEmpty()) {
        item(key = "wealth_goals_empty") {
            EmptyVaultState(
                icon = Icons.Rounded.Flag,
                title = "Plan Your Financial Milestones",
                subtitle = "Set targets for Emergency Fund, Home Down Payment, Child Education, or Retirement—and optionally auto-link them to your Cash, FD/PF, Equity, or Gold buckets.",
                actionLabel = "Create First Goal",
                onAction = onAddGoal
            )
        }
    } else {
        items(goals, key = { "goal_${it.id}" }) { goal ->
            FinancialGoalCard(
                goal = goal,
                audit = audit,
                masked = masked,
                onEdit = { onEditGoal(goal) },
                onTopUp = { onTopUpGoal(goal) }
            )
        }
    }
}

@Composable
private fun FinancialGoalCard(
    goal: FinancialGoalEntity,
    audit: WealthAuditSummary,
    masked: Boolean,
    onEdit: () -> Unit,
    onTopUp: () -> Unit
) {
    val currentAmt = remember(goal, audit) { FinanceCalculators.resolveGoalCurrentAmount(goal, audit) }
    val target = goal.targetAmount.coerceAtLeast(1.0)
    val ratio = (currentAmt / target).toFloat().coerceIn(0f, 1f)
    val pct = ((currentAmt / target) * 100.0).roundToInt().coerceAtLeast(0)
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "goal_bar_${goal.id}"
    )
    val barColor = when {
        pct >= 100 -> GainGreen
        pct >= 60 -> InfoIndigo
        else -> WarningAmber
    }
    val reqMonthly = remember(goal, currentAmt) {
        FinanceCalculators.requiredMonthlyForGoal(goal.targetAmount, currentAmt, goal.targetDateMillis)
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(goal.category.replace('_', ' '), InfoIndigo)
                    if (goal.linkedAssetBucket != "MANUAL") {
                        StatusPill("Auto: ${goal.linkedAssetBucket.replace('_', ' ')}", GainGreen)
                    }
                }
                StatusPill(if (pct >= 100) "Achieved!" else "$pct%", barColor)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(goal.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (goal.targetDateMillis > 0L) {
                        Text(
                            "Target Date: ${FinanceCalculators.formatDateDdMmYyyy(goal.targetDateMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onTopUp,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Top Up", style = MaterialTheme.typography.labelSmall)
                }
            }

            LinearProgressIndicator(
                progress = { animRatio },
                modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${FinanceCalculators.compactInr(currentAmt, masked)} / ${FinanceCalculators.compactInr(goal.targetAmount, masked)}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.SemiBold
                )
                val remaining = (goal.targetAmount - currentAmt).coerceAtLeast(0.0)
                Text(
                    if (remaining > 0.0) "${FinanceCalculators.compactInr(remaining, masked)} to go" else "Target reached",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = if (remaining > 0.0) MaterialTheme.colorScheme.onSurfaceVariant else GainGreen
                )
            }

            if (reqMonthly > 0.0) {
                Text(
                    "Needs ~${FinanceCalculators.compactInr(reqMonthly, masked)}/month to hit target on time",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditGoalDialog(
    existing: FinancialGoalEntity?,
    defaultProfile: String,
    defaultMember: String,
    onSave: (FinancialGoalEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val goalCategories = listOf("EMERGENCY", "HOME", "EDUCATION", "RETIREMENT", "CAR", "TRAVEL", "WEDDING", "CUSTOM")
    val bucketOptions = listOf(
        "MANUAL" to "Manual Savings",
        "CASH_BANKS" to "Cash & Banks",
        "FD_RD_PF" to "FD, RD & Govt PF",
        "EQUITY_MF" to "Equity & MF",
        "GOLD_SGB" to "Gold & SGB"
    )
    val defaultTargetMillis = remember { FinanceCalculators.addCalendarMonths(System.currentTimeMillis(), 24) }

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "EMERGENCY") }
    var targetText by remember { mutableStateOf(existing?.targetAmount?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var savedText by remember { mutableStateOf(existing?.savedAmount?.takeIf { it > 0 }?.toLong()?.toString() ?: "0") }
    var monthlyText by remember { mutableStateOf(existing?.monthlyContribution?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var targetMillis by remember { mutableLongStateOf(existing?.targetDateMillis?.takeIf { it > 0L } ?: defaultTargetMillis) }
    var targetDateText by remember { mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(targetMillis)) }
    var linkedBucket by remember { mutableStateOf(existing?.linkedAssetBucket ?: "MANUAL") }
    var priority by remember { mutableStateOf(existing?.priority ?: "HIGH") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    FullBoxThemedDialog(
        title = if (existing == null) "Create Financial Goal" else "Edit Financial Goal",
        subtitle = "Track target corpus, deadline & linked wealth bucket",
        onDismiss = onDismiss,
        confirmLabel = "Save Goal",
        onConfirm = {
            val target = targetText.toDoubleOrNull() ?: 0.0
            if (title.isNotBlank() && target > 0.0) {
                val parsedDate = FinanceCalculators.parseDateDdMmYyyy(targetDateText) ?: targetMillis
                onSave(
                    FinancialGoalEntity(
                        id = existing?.id ?: 0L,
                        title = title.trim(),
                        category = category,
                        targetAmount = target,
                        savedAmount = savedText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        monthlyContribution = monthlyText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        targetDateMillis = parsedDate,
                        linkedAssetBucket = linkedBucket,
                        priority = priority,
                        profileTag = existing?.profileTag ?: defaultProfile,
                        familyMember = existing?.familyMember ?: defaultMember,
                        notes = notes.trim()
                    )
                )
                onDismiss()
            }
        }
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Goal Name (e.g., 6-Month Emergency Fund)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("goal_title_input")
        )

        Text("Category", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(goalCategories) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = {
                        category = cat
                        if (title.isBlank()) title = cat.lowercase().replaceFirstChar { it.uppercase() } + " Goal"
                    },
                    label = { Text(cat.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = targetText,
                onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Target (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("goal_target_input")
            )
            OutlinedTextField(
                value = savedText,
                onValueChange = { savedText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Saved So Far") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = monthlyText,
                onValueChange = { monthlyText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Monthly SIP") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = targetDateText,
                onValueChange = {
                    targetDateText = it
                    FinanceCalculators.parseDateDdMmYyyy(it)?.let { ms -> targetMillis = ms }
                },
                label = { Text("Target Date") },
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick target date")
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Text("Auto-Link Wealth Bucket (Optional)", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(bucketOptions) { (code, label) ->
                FilterChip(
                    selected = linkedBucket == code,
                    onClick = { linkedBucket = code },
                    label = { Text(label) }
                )
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (existing != null) {
            TextButton(
                onClick = { onDelete(existing.id); onDismiss() },
                colors = ButtonDefaults.textButtonColors(contentColor = LossRed)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Delete Goal")
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = targetMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        targetMillis = picked
                        targetDateText = FinanceCalculators.formatDateDdMmYyyy(picked)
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
fun QuickGoalTopUpDialog(
    goal: FinancialGoalEntity,
    onTopUp: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    val presets = listOf(2000.0, 5000.0, 10000.0, 25000.0, 50000.0)

    FullBoxThemedDialog(
        title = "Top Up '${goal.title}'",
        subtitle = "Add savings toward your goal target",
        onDismiss = onDismiss,
        confirmLabel = "Add Savings",
        onConfirm = {
            amountText.toDoubleOrNull()?.takeIf { it > 0.0 }?.let {
                onTopUp(it)
                onDismiss()
            }
        }
    ) {
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Amount to Add (${FinanceCalculators.activeCurrencySymbol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(presets) { p ->
                FilterChip(
                    selected = amountText.toDoubleOrNull() == p,
                    onClick = { amountText = p.toLong().toString() },
                    label = { Text("+${FinanceCalculators.compactInr(p)}") }
                )
            }
        }
    }
}

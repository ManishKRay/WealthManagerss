package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BudgetEntity
import com.example.data.local.TransactionEntity
import com.example.domain.BudgetStatus
import com.example.domain.CategoryBudgetItem
import com.example.domain.FinanceCalculators
import com.example.ui.components.BudgetComparisonBarChart
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.MonthlySpendingPaceChart
import com.example.ui.components.OverallBudgetRadialGauge
import com.example.ui.components.StatusPill
import com.example.ui.components.budgetStatusColor
import com.example.ui.theme.GainGreen
import com.example.ui.theme.InfoIndigo
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-featured Monthly Budget Tracking section inside the Expenses screen.
 * Supports Overall Monthly Spending Limit, per-category limits, interactive progress charts,
 * daily spending pace visualization, and 1-tap limit creation for unbudgeted categories.
 */
@Composable
fun MonthlyBudgetSection(
    transactions: List<TransactionEntity>,
    budgets: List<BudgetEntity>,
    customCategories: List<String>,
    selectedYear: Int,
    selectedMonth: Int,
    onStepMonth: (Int) -> Unit,
    masked: Boolean,
    onSaveBudget: (String, Double) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot = remember(transactions, budgets, selectedYear, selectedMonth) {
        FinanceCalculators.computeMonthlyBudgetSnapshot(
            transactions = transactions,
            budgets = budgets,
            year = selectedYear,
            month = selectedMonth
        )
    }

    val monthLabel = remember(selectedYear, selectedMonth) {
        val c = Calendar.getInstance().apply { set(selectedYear, selectedMonth, 1, 12, 0, 0) }
        SimpleDateFormat("MMMM yyyy", Locale.US).format(c.time)
    }

    var chartMode by remember { mutableIntStateOf(0) } // 0 = Category Bar, 1 = Daily Pace
    var dialogOpen by remember { mutableStateOf(false) }
    var dialogInitialOverall by remember { mutableStateOf(false) }
    var dialogInitialCategory by remember { mutableStateOf<String?>(null) }

    fun openLimitDialog(isOverall: Boolean, prefillCategory: String? = null) {
        dialogInitialOverall = isOverall
        dialogInitialCategory = prefillCategory
        dialogOpen = true
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month Stepper + Add Limit Action
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onStepMonth(-1) }) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { onStepMonth(1) }) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                        }
                    }
                    Button(
                        onClick = { openLimitDialog(isOverall = snapshot.explicitOverallLimit == null) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("budget_add_limit_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Set Limit", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (!snapshot.hasAnyBudget) {
            item {
                EmptyVaultState(
                    icon = Icons.Rounded.TrackChanges,
                    title = "Set Your Monthly Spending Limits",
                    subtitle = "Create an overall monthly spending cap or per-category budgets to visualize your live spending pace and stay ahead of bills.",
                    actionLabel = "Set Overall Monthly Cap",
                    onAction = { openLimitDialog(isOverall = true) }
                )
            }
        } else {
            // Overall Monthly Budget Hero Card with Radial Gauge
            item {
                val statusLabel = when (snapshot.overallStatus) {
                    BudgetStatus.SAFE -> "On Track"
                    BudgetStatus.WARNING -> "Near Limit"
                    BudgetStatus.OVER -> "Over Budget"
                }
                val statusColor = budgetStatusColor(snapshot.overallStatus)
                val limitSourceLabel = if (snapshot.explicitOverallLimit != null) {
                    "Overall Monthly Limit"
                } else {
                    "Combined Category Limits"
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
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
                                Text(limitSourceLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (snapshot.remainingDays > 0) {
                                        "Day ${snapshot.elapsedDays} of ${snapshot.daysInMonth} · ${snapshot.remainingDays}d left"
                                    } else {
                                        "${snapshot.daysInMonth} days completed"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(text = statusLabel, color = statusColor)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OverallBudgetRadialGauge(
                                spent = snapshot.totalSpent,
                                limit = snapshot.effectiveOverallLimit,
                                status = snapshot.overallStatus,
                                privacyMasked = masked
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BudgetMetricRow(
                                    label = "Monthly Limit",
                                    value = FinanceCalculators.formatInr(snapshot.effectiveOverallLimit, masked),
                                    valueColor = MaterialTheme.colorScheme.onSurface
                                )
                                BudgetMetricRow(
                                    label = "Total Spent",
                                    value = FinanceCalculators.formatInr(snapshot.totalSpent, masked),
                                    valueColor = statusColor
                                )
                                BudgetMetricRow(
                                    label = if (snapshot.overallRemaining >= 0.0) "Remaining" else "Over Limit By",
                                    value = FinanceCalculators.formatInr(kotlin.math.abs(snapshot.overallRemaining), masked),
                                    valueColor = if (snapshot.overallRemaining >= 0.0) GainGreen else LossRed
                                )
                                OutlinedButton(
                                    onClick = { openLimitDialog(isOverall = true) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("budget_edit_overall_btn")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (snapshot.explicitOverallLimit != null) "Edit Overall Cap" else "Set Overall Cap",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        // Safe Daily Spend & Projected Month-End Strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Safe Daily Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = if (snapshot.remainingDays > 0) {
                                            "${FinanceCalculators.compactInr(snapshot.safeDailyAllowance, masked)}/day"
                                        } else "Month Ended",
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = if (snapshot.safeDailyAllowance > 0.0) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Projected Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    val projOver = snapshot.effectiveOverallLimit > 0.0 && snapshot.projectedMonthEndSpend > snapshot.effectiveOverallLimit
                                    Text(
                                        text = FinanceCalculators.compactInr(snapshot.projectedMonthEndSpend, masked),
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = if (projOver) LossRed else InfoIndigo
                                    )
                                }
                            }
                        }

                        // Alert banner if any category is over or near limit
                        if (snapshot.overBudgetCount > 0 || snapshot.nearLimitCount > 0) {
                            val alertColor = if (snapshot.overBudgetCount > 0) LossRed else WarningAmber
                            Surface(
                                color = alertColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, alertColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = alertColor, modifier = Modifier.size(18.dp))
                                    val msg = buildString {
                                        if (snapshot.overBudgetCount > 0) {
                                            append("${snapshot.overBudgetCount} categor${if (snapshot.overBudgetCount == 1) "y" else "ies"} over limit")
                                        }
                                        if (snapshot.nearLimitCount > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${snapshot.nearLimitCount} near limit (75%+)")
                                        }
                                    }
                                    Text(msg, style = MaterialTheme.typography.labelMedium, color = alertColor, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Visualizations Card (Budget vs Actual Bar Chart & Daily Pace Area Chart)
            item {
                val hasCategoryBudgets = snapshot.categoryItems.isNotEmpty()
                val effectiveMode = if (hasCategoryBudgets) chartMode else 1

                Card(
                    modifier = Modifier.fillMaxWidth(),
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
                            Text("Budget Progress Charts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Icon(Icons.Rounded.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }

                        if (hasCategoryBudgets) {
                            CleanTabStrip(
                                tabs = listOf("Category vs Limit", "Daily Pace"),
                                selectedIndex = effectiveMode,
                                onSelect = { chartMode = it },
                                scrollable = false
                            )
                        }

                        if (effectiveMode == 0 && hasCategoryBudgets) {
                            BudgetComparisonBarChart(
                                items = snapshot.categoryItems,
                                privacyMasked = masked
                            )
                        } else {
                            MonthlySpendingPaceChart(
                                points = snapshot.dailyPacePoints,
                                overallLimit = snapshot.effectiveOverallLimit,
                                privacyMasked = masked
                            )
                        }
                    }
                }
            }

            // Category Spending Limits Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Category Budgets (${snapshot.categoryItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { openLimitDialog(isOverall = false) },
                        modifier = Modifier.testTag("budget_add_category_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Category")
                    }
                }
            }

            if (snapshot.categoryItems.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Add per-category limits to see the Category vs Limit chart.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { openLimitDialog(isOverall = false) }) {
                                Text("Add")
                            }
                        }
                    }
                }
            } else {
                items(snapshot.categoryItems, key = { it.budgetId }) { item ->
                    CategoryBudgetProgressCard(
                        item = item,
                        masked = masked,
                        onEdit = { openLimitDialog(isOverall = false, prefillCategory = item.category) },
                        onDelete = { onDeleteBudget(item.budgetId) }
                    )
                }
            }
        }

        // Unbudgeted Spending This Month (1-Tap Limit Creation)
        if (snapshot.unbudgetedCategories.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Unbudgeted Spending", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Categories with expenses this month but no spending limit yet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        snapshot.unbudgetedCategories.take(6).forEach { (cat, spent) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CategoryIconBadge(categoryName = cat, size = 34.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "Spent ${FinanceCalculators.formatInr(spent, masked)}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { openLimitDialog(isOverall = false, prefillCategory = cat) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("+ Set Cap", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (dialogOpen) {
        BudgetLimitDialog(
            existingBudgets = budgets,
            customCategories = customCategories,
            transactions = transactions,
            year = selectedYear,
            month = selectedMonth,
            initialIsOverall = dialogInitialOverall,
            initialCategory = dialogInitialCategory,
            onSave = onSaveBudget,
            onDelete = onDeleteBudget,
            onDismiss = { dialogOpen = false }
        )
    }
}

@Composable
private fun BudgetMetricRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CategoryBudgetProgressCard(
    item: CategoryBudgetItem,
    masked: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val barColor = budgetStatusColor(item.status)
    val animatedProgress by animateFloatAsState(
        targetValue = item.progressRatio,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "cat_budget_bar_${item.budgetId}"
    )

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (item.status == BudgetStatus.OVER) LossRed.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CategoryIconBadge(categoryName = item.category, size = 38.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.txCount} transaction${if (item.txCount == 1) "" else "s"} this month",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "${item.percentUsed.roundToInt()}%",
                    color = barColor
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${item.category} budget", tint = LossRed, modifier = Modifier.size(18.dp))
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${FinanceCalculators.formatInr(item.spent, masked)} / ${FinanceCalculators.formatInr(item.limit, masked)}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.Medium
                )
                val rightText = if (item.remaining >= 0.0) {
                    "${FinanceCalculators.compactInr(item.remaining, masked)} left"
                } else {
                    "Over by ${FinanceCalculators.compactInr(-item.remaining, masked)}"
                }
                Text(
                    text = rightText,
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.remaining >= 0.0) GainGreen else LossRed
                )
            }
        }
    }
}

/**
 * Unified dialog for creating/editing both the Overall Monthly Spending Limit and per-category limits.
 * Shared across the Expenses -> Budgets tab and the Home/Ledger screen.
 */
@Composable
fun BudgetLimitDialog(
    existingBudgets: List<BudgetEntity>,
    customCategories: List<String> = emptyList(),
    transactions: List<TransactionEntity> = emptyList(),
    year: Int = Calendar.getInstance().get(Calendar.YEAR),
    month: Int = Calendar.getInstance().get(Calendar.MONTH),
    initialIsOverall: Boolean = false,
    initialCategory: String? = null,
    onSave: (String, Double) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val allCategories = remember(customCategories, existingBudgets) {
        (FinanceCalculators.expenseCategories + customCategories + existingBudgets
            .filterNot { FinanceCalculators.isOverallBudget(it.category) }
            .map { it.category })
            .distinct()
    }

    var isOverallMode by remember { mutableStateOf(initialIsOverall) }
    var selectedCategory by remember {
        mutableStateOf(
            initialCategory?.takeIf { it.isNotBlank() && !FinanceCalculators.isOverallBudget(it) }
                ?: allCategories.firstOrNull()
                ?: "Food & Dining"
        )
    }

    val existingForTarget = remember(isOverallMode, selectedCategory, existingBudgets) {
        if (isOverallMode) {
            existingBudgets.firstOrNull { FinanceCalculators.isOverallBudget(it.category) }
        } else {
            existingBudgets.firstOrNull { it.category.equals(selectedCategory, ignoreCase = true) }
        }
    }

    var limitText by remember(isOverallMode, selectedCategory, existingForTarget?.monthlyLimit) {
        mutableStateOf(
            existingForTarget?.monthlyLimit?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else "%.2f".format(Locale.US, it)
            } ?: ""
        )
    }

    val snapshot = remember(transactions, existingBudgets, year, month) {
        FinanceCalculators.computeMonthlyBudgetSnapshot(transactions, existingBudgets, year, month)
    }
    val currentSpentForTarget = remember(isOverallMode, selectedCategory, snapshot) {
        if (isOverallMode) {
            snapshot.totalSpent
        } else {
            snapshot.categoryItems.firstOrNull { it.category.equals(selectedCategory, ignoreCase = true) }?.spent
                ?: snapshot.unbudgetedCategories.firstOrNull { it.first.equals(selectedCategory, ignoreCase = true) }?.second
                ?: 0.0
        }
    }

    val presets = if (isOverallMode) {
        listOf(15000.0, 25000.0, 40000.0, 60000.0, 100000.0)
    } else {
        listOf(2000.0, 5000.0, 10000.0, 15000.0, 25000.0)
    }

    FullBoxThemedDialog(
        title = "Monthly Budget Limits",
        subtitle = "Set an overall monthly cap or category-wise spending limits",
        onDismiss = onDismiss,
        confirmLabel = if (existingForTarget != null) "Update Limit" else "Save Limit",
        onConfirm = {
            limitText.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { amt ->
                val key = if (isOverallMode) FinanceCalculators.OVERALL_BUDGET_CATEGORY else selectedCategory
                onSave(key, amt)
                if (!isOverallMode) {
                    limitText = ""
                } else {
                    onDismiss()
                }
            }
        },
        dismissLabel = "Done"
    ) {
        CleanTabStrip(
            tabs = listOf("Overall Monthly", "By Category"),
            selectedIndex = if (isOverallMode) 0 else 1,
            onSelect = { isOverallMode = (it == 0) },
            scrollable = false
        )

        if (!isOverallMode) {
            Text("Select Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(allCategories) { cat ->
                    val hasLimit = existingBudgets.any { it.category.equals(cat, ignoreCase = true) }
                    FilterChip(
                        selected = selectedCategory.equals(cat, ignoreCase = true),
                        onClick = { selectedCategory = cat },
                        label = { Text(if (hasLimit) "$cat ✓" else cat, maxLines = 1) }
                    )
                }
            }
        }

        // Contextual current month spend info
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isOverallMode) "Spent this month (All)" else "Spent on $selectedCategory",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FinanceCalculators.formatInr(currentSpentForTarget),
                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        OutlinedTextField(
            value = limitText,
            onValueChange = { limitText = it.filter { c -> c.isDigit() || c == '.' } },
            label = {
                val targetLabel = if (isOverallMode) "Overall Monthly Cap" else "$selectedCategory Cap"
                Text("$targetLabel (${FinanceCalculators.activeCurrencySymbol})")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("budget_limit_amount_input")
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (currentSpentForTarget > 0.0) {
                item {
                    val buffered = ((currentSpentForTarget * 1.1) / 100.0).roundToInt() * 100.0
                    SuggestionChip(
                        onClick = { limitText = buffered.toLong().toString() },
                        label = { Text("+10% (${FinanceCalculators.compactInr(buffered)})") }
                    )
                }
            }
            items(presets) { preset ->
                FilterChip(
                    selected = limitText.toDoubleOrNull() == preset,
                    onClick = { limitText = preset.toLong().toString() },
                    label = { Text(FinanceCalculators.compactInr(preset)) }
                )
            }
        }

        if (existingBudgets.isNotEmpty()) {
            HorizontalDivider()
            Text("Active Monthly Limits", style = MaterialTheme.typography.labelLarge)
            val orderedBudgets = remember(existingBudgets) {
                existingBudgets.sortedByDescending { FinanceCalculators.isOverallBudget(it.category) }
            }
            orderedBudgets.forEach { b ->
                val isOv = FinanceCalculators.isOverallBudget(b.category)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            isOverallMode = isOv
                            if (!isOv) selectedCategory = b.category
                        }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = FinanceCalculators.budgetDisplayLabel(b.category),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isOv) FontWeight.Bold else FontWeight.Medium,
                            color = if (isOv) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = FinanceCalculators.formatInr(b.monthlyLimit),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onDelete(b.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete budget", tint = LossRed)
                    }
                }
            }
        }
    }
}

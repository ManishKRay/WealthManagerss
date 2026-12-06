package com.example.ui.screens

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
import com.example.data.local.BankAccountEntity
import com.example.data.local.LoanEntity
import com.example.domain.FinanceCalculators
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import kotlin.math.roundToInt

/**
 * LazyListScope extension rendering Active Loans & Liabilities Tracker inside WealthScreen.
 */
fun LazyListScope.wealthLoansItems(
    loans: List<LoanEntity>,
    bankAccounts: List<BankAccountEntity>,
    creditCardDebt: Double,
    masked: Boolean,
    onAddLoan: () -> Unit,
    onEditLoan: (LoanEntity) -> Unit,
    onRecordPayment: (LoanEntity) -> Unit
) {
    val totalOriginal = loans.sumOf { it.originalPrincipal.coerceAtLeast(0.0) }
    val totalOutstanding = loans.sumOf { it.outstandingPrincipal.coerceAtLeast(0.0) }
    val totalPaid = (totalOriginal - totalOutstanding).coerceAtLeast(0.0)
    val totalMonthlyEmi = loans.filter { it.outstandingPrincipal > 0.0 }.sumOf { it.emiAmount.coerceAtLeast(0.0) }
    val repaidPct = if (totalOriginal > 0.0) ((totalPaid / totalOriginal) * 100.0).roundToInt().coerceIn(0, 100) else 0

    item(key = "loans_summary_hero") {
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
                        Text("Active Loans & Liabilities", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Automatically deducted from your True Net Worth",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onAddLoan,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("wealth_add_loan_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Loan")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Loan Principal Left", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.compactInr(totalOutstanding, masked),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (totalOutstanding > 0.0) LossRed else GainGreen
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Monthly EMI Outflow", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FinanceCalculators.compactInr(totalMonthlyEmi, masked),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = WarningAmber
                            )
                        }
                    }
                }

                if (totalOriginal > 0.0) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Overall Principal Repaid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "$repaidPct% (${FinanceCalculators.compactInr(totalPaid, masked)})",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = GainGreen
                            )
                        }
                        LinearProgressIndicator(
                            progress = { repaidPct / 100f },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = GainGreen,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }

                if (creditCardDebt > 0.0) {
                    Text(
                        "Plus Credit Card Dues: ${FinanceCalculators.formatInr(creditCardDebt, masked)} (tracked under Banks & Wallets)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LossRed
                    )
                }
            }
        }
    }

    if (loans.isEmpty()) {
        item(key = "loans_empty") {
            EmptyVaultState(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "Track Home, Car, Personal & Education Loans",
                subtitle = "Monitor remaining principal, monthly EMIs, payoff progress, and see exact Net Worth after deducting all liabilities.",
                actionLabel = "Add First Loan",
                onAction = onAddLoan
            )
        }
    } else {
        items(loans, key = { "loan_${it.id}" }) { loan ->
            LoanProgressCard(
                loan = loan,
                masked = masked,
                onEdit = { onEditLoan(loan) },
                onRecordPayment = { onRecordPayment(loan) }
            )
        }
    }

    item(key = "debt_payoff_planner") {
        DebtPayoffPlannerCard(
            loans = loans,
            bankAccounts = bankAccounts,
            masked = masked
        )
    }
}

@Composable
private fun LoanProgressCard(
    loan: LoanEntity,
    masked: Boolean,
    onEdit: () -> Unit,
    onRecordPayment: () -> Unit
) {
    val orig = loan.originalPrincipal.coerceAtLeast(loan.outstandingPrincipal).coerceAtLeast(1.0)
    val paid = (orig - loan.outstandingPrincipal).coerceAtLeast(0.0)
    val ratio = (paid / orig).toFloat().coerceIn(0f, 1f)
    val pct = (ratio * 100f).roundToInt()
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "loan_bar_${loan.id}"
    )
    val isPaidOff = loan.outstandingPrincipal <= 0.0
    val typeLabel = loan.loanType.lowercase().replaceFirstChar { it.uppercase() } + " Loan"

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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(typeLabel, if (isPaidOff) GainGreen else LossRed)
                    StatusPill("${FinanceCalculators.trimRate(loan.interestRate)}% p.a.", InfoIndigo)
                }
                StatusPill(if (isPaidOff) "Closed" else "$pct% Paid", if (isPaidOff) GainGreen else WarningAmber)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BankLogoBadge(
                    bankCode = "CUSTOM",
                    bankName = loan.lenderName,
                    size = 38.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = loan.loanTitle.ifBlank { "${loan.lenderName} $typeLabel" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(loan.lenderName)
                            if (loan.emiAmount > 0.0) append(" • EMI ${FinanceCalculators.compactInr(loan.emiAmount, masked)}/mo (Day ${loan.emiDueDay})")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FinanceCalculators.compactInr(loan.outstandingPrincipal, masked),
                        style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (isPaidOff) GainGreen else LossRed
                    )
                    Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            LinearProgressIndicator(
                progress = { animRatio },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                color = GainGreen,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Paid ${FinanceCalculators.compactInr(paid, masked)} of ${FinanceCalculators.compactInr(orig, masked)} • ${loan.paidInstallments}/${loan.tenureMonths} EMIs",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (!isPaidOff) {
                    FilledTonalButton(
                        onClick = onRecordPayment,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Pay / Prepay", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun AddEditLoanDialog(
    existing: LoanEntity?,
    defaultProfile: String,
    defaultMember: String,
    onSave: (LoanEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val loanTypes = listOf("HOME", "CAR", "PERSONAL", "EDUCATION", "GOLD", "BUSINESS", "OTHER")

    var loanType by remember { mutableStateOf(existing?.loanType ?: "HOME") }
    var lenderName by remember { mutableStateOf(existing?.lenderName ?: "") }
    var loanTitle by remember { mutableStateOf(existing?.loanTitle ?: "") }
    var originalText by remember { mutableStateOf(existing?.originalPrincipal?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var outstandingText by remember { mutableStateOf(existing?.outstandingPrincipal?.takeIf { it >= 0 }?.toLong()?.toString() ?: "") }
    var rateText by remember { mutableStateOf(existing?.interestRate?.toString() ?: "8.5") }
    var tenureText by remember { mutableStateOf((existing?.tenureMonths ?: 120).toString()) }
    var emiText by remember { mutableStateOf(existing?.emiAmount?.takeIf { it > 0 }?.roundToInt()?.toString() ?: "") }
    var paidEmisText by remember { mutableStateOf((existing?.paidInstallments ?: 0).toString()) }
    var dueDayText by remember { mutableStateOf((existing?.emiDueDay ?: 5).toString()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Active Loan" else "Edit Loan Details",
        subtitle = "Track remaining principal, interest rate & EMI schedule",
        onDismiss = onDismiss,
        confirmLabel = "Save Loan",
        onConfirm = {
            val orig = originalText.toDoubleOrNull() ?: 0.0
            val out = outstandingText.toDoubleOrNull() ?: orig
            if (lenderName.isNotBlank() && orig > 0.0) {
                val tenure = tenureText.toIntOrNull()?.coerceAtLeast(1) ?: 60
                val rate = rateText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 8.5
                val computedEmi = emiText.toDoubleOrNull()?.takeIf { it > 0.0 }
                    ?: FinanceCalculators.calculateEmi(orig, rate, tenure).first
                onSave(
                    LoanEntity(
                        id = existing?.id ?: 0L,
                        loanType = loanType,
                        lenderName = lenderName.trim(),
                        loanTitle = loanTitle.trim(),
                        originalPrincipal = orig,
                        outstandingPrincipal = out.coerceAtLeast(0.0),
                        interestRate = rate,
                        emiAmount = computedEmi,
                        tenureMonths = tenure,
                        paidInstallments = paidEmisText.toIntOrNull()?.coerceIn(0, tenure) ?: 0,
                        startDateMillis = existing?.startDateMillis ?: System.currentTimeMillis(),
                        emiDueDay = dueDayText.toIntOrNull()?.coerceIn(1, 31) ?: 5,
                        profileTag = existing?.profileTag ?: defaultProfile,
                        familyMember = existing?.familyMember ?: defaultMember,
                        notes = notes.trim()
                    )
                )
                onDismiss()
            }
        }
    ) {
        Text("Loan Type", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(loanTypes) { t ->
                FilterChip(
                    selected = loanType == t,
                    onClick = { loanType = t },
                    label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lenderName,
                onValueChange = { lenderName = it },
                label = { Text("Bank / Lender *") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("loan_lender_input")
            )
            OutlinedTextField(
                value = loanTitle,
                onValueChange = { loanTitle = it },
                label = { Text("Label (Optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = originalText,
                onValueChange = {
                    val clean = it.filter { c -> c.isDigit() || c == '.' }
                    if (outstandingText == originalText || outstandingText.isBlank()) {
                        outstandingText = clean
                    }
                    originalText = clean
                },
                label = { Text("Loan Amount (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("loan_principal_input")
            )
            OutlinedTextField(
                value = outstandingText,
                onValueChange = { outstandingText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Outstanding Left") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = rateText,
                onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Interest %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = tenureText,
                onValueChange = { tenureText = it.filter(Char::isDigit).take(3) },
                label = { Text("Tenure (Mo)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = emiText,
                onValueChange = { emiText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Monthly EMI") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = {
                    val p = originalText.toDoubleOrNull() ?: 0.0
                    val r = rateText.toDoubleOrNull() ?: 8.5
                    val n = tenureText.toIntOrNull() ?: 60
                    if (p > 0.0 && n > 0) {
                        emiText = FinanceCalculators.calculateEmi(p, r, n).first.roundToInt().toString()
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Auto EMI")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = paidEmisText,
                onValueChange = { paidEmisText = it.filter(Char::isDigit).take(3) },
                label = { Text("EMIs Paid") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = dueDayText,
                onValueChange = { dueDayText = it.filter(Char::isDigit).take(2) },
                label = { Text("EMI Day (1-31)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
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
                Text("Delete Loan")
            }
        }
    }
}

@Composable
fun RecordLoanPaymentDialog(
    loan: LoanEntity,
    onConfirmPayment: (principalReduction: Double, countAsEmi: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Monthly EMI, 1 = Part Prepayment
    val monthlyInterest = loan.outstandingPrincipal * (loan.interestRate / 12.0 / 100.0)
    val defaultEmiPrincipal = (loan.emiAmount - monthlyInterest).coerceAtLeast(0.0)
    var prepayText by remember { mutableStateOf("") }

    FullBoxThemedDialog(
        title = "Update Loan Balance",
        subtitle = loan.loanTitle.ifBlank { loan.lenderName },
        onDismiss = onDismiss,
        confirmLabel = if (mode == 0) "Record EMI" else "Apply Prepayment",
        onConfirm = {
            if (mode == 0) {
                onConfirmPayment(defaultEmiPrincipal, true)
                onDismiss()
            } else {
                prepayText.toDoubleOrNull()?.takeIf { it > 0.0 }?.let {
                    onConfirmPayment(it, false)
                    onDismiss()
                }
            }
        }
    ) {
        CleanTabStrip(
            tabs = listOf("Regular EMI", "Part Prepayment"),
            selectedIndex = mode,
            onSelect = { mode = it },
            scrollable = false
        )

        if (mode == 0) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("EMI Amount: ${FinanceCalculators.formatInr(loan.emiAmount)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Est. Interest Portion: ${FinanceCalculators.formatInr(monthlyInterest)}", style = MaterialTheme.typography.bodySmall, color = LossRed)
                    Text("Principal Reduced: ${FinanceCalculators.formatInr(defaultEmiPrincipal)}", style = MaterialTheme.typography.bodySmall, color = GainGreen, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            OutlinedTextField(
                value = prepayText,
                onValueChange = { prepayText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Prepayment Amount (${FinanceCalculators.activeCurrencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "100% of part prepayment directly reduces your remaining principal.",
                style = MaterialTheme.typography.labelSmall,
                color = GainGreen
            )
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import com.example.domain.AdvancedFinanceCalculators
import com.example.domain.FinanceCalculators
import com.example.domain.RegimeTaxResult
import com.example.domain.TaxEstimateInput
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun IndiaTaxEstimatorCard(
    autoInput: TaxEstimateInput,
    masked: Boolean
) {
    var grossSalaryText by remember(autoInput) { mutableStateOf(formatNum(autoInput.annualSalaryGross)) }
    var otherIncomeText by remember(autoInput) { mutableStateOf(formatNum(autoInput.otherTaxableIncome)) }
    var sec80cText by remember(autoInput) { mutableStateOf(formatNum(autoInput.sec80C)) }
    var sec80dText by remember(autoInput) { mutableStateOf(formatNum(autoInput.sec80D)) }
    var nps1bText by remember(autoInput) { mutableStateOf(formatNum(autoInput.sec80Ccd1B)) }
    var empNpsText by remember(autoInput) { mutableStateOf(formatNum(autoInput.employerNps80Ccd2)) }
    var homeLoanIntText by remember(autoInput) { mutableStateOf(formatNum(autoInput.homeLoanInterest24b)) }
    var hraText by remember(autoInput) { mutableStateOf(formatNum(autoInput.hraExemption)) }
    var savingsIntText by remember(autoInput) { mutableStateOf(formatNum(autoInput.savingsInterest80Tta)) }
    var isSenior by remember { mutableStateOf(autoInput.isSeniorCitizen) }

    val currentInput = TaxEstimateInput(
        annualSalaryGross = grossSalaryText.toDoubleOrNull() ?: 0.0,
        otherTaxableIncome = otherIncomeText.toDoubleOrNull() ?: 0.0,
        sec80C = sec80cText.toDoubleOrNull() ?: 0.0,
        sec80D = sec80dText.toDoubleOrNull() ?: 0.0,
        sec80Ccd1B = nps1bText.toDoubleOrNull() ?: 0.0,
        employerNps80Ccd2 = empNpsText.toDoubleOrNull() ?: 0.0,
        homeLoanInterest24b = homeLoanIntText.toDoubleOrNull() ?: 0.0,
        hraExemption = hraText.toDoubleOrNull() ?: 0.0,
        savingsInterest80Tta = savingsIntText.toDoubleOrNull() ?: 0.0,
        isSeniorCitizen = isSenior
    )
    val comparison = remember(currentInput) {
        AdvancedFinanceCalculators.calculateIndiaIncomeTax(currentInput)
    }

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
                    Text("India Income Tax Estimator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Old vs Updated New Regime (FY 2025-26 / 26-27)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        grossSalaryText = formatNum(autoInput.annualSalaryGross)
                        otherIncomeText = formatNum(autoInput.otherTaxableIncome)
                        sec80cText = formatNum(autoInput.sec80C)
                        sec80dText = formatNum(autoInput.sec80D)
                        nps1bText = formatNum(autoInput.sec80Ccd1B)
                        empNpsText = formatNum(autoInput.employerNps80Ccd2)
                        homeLoanIntText = formatNum(autoInput.homeLoanInterest24b)
                        savingsIntText = formatNum(autoInput.savingsInterest80Tta)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("tax_autofill_btn")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Auto-Fill", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            // Recommendation Winner Banner
            val bestTax = minOf(comparison.newRegime.totalTax, comparison.oldRegime.totalTax)
            Surface(
                color = GainGreen.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GainGreen.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (bestTax <= 0.0 && comparison.newRegime.grossIncome > 0.0) {
                                "₹0 Tax under ${comparison.recommendedRegime}!"
                            } else {
                                "${comparison.recommendedRegime} is Better"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = GainGreen
                        )
                        Text(
                            text = if (comparison.taxSavings > 0.0) {
                                "Saves ${FinanceCalculators.formatInr(comparison.taxSavings, masked)} compared to the other regime"
                            } else {
                                "Both regimes result in identical tax liability"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(text = comparison.recommendedRegime, color = GainGreen)
                }
            }

            // Side-by-Side Regime Breakdown
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RegimeSummaryBox(
                    result = comparison.newRegime,
                    isRecommended = comparison.recommendedRegime == "New Regime",
                    masked = masked,
                    modifier = Modifier.weight(1f)
                )
                RegimeSummaryBox(
                    result = comparison.oldRegime,
                    isRecommended = comparison.recommendedRegime == "Old Regime",
                    masked = masked,
                    modifier = Modifier.weight(1f)
                )
            }

            // Tax-Saving Headroom (Old Regime)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tax-Saving Headroom (Before Mar 31)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    TaxHeadroomBar("Sec 80C (EPF/PPF/SSY/ELSS/LIC)", currentInput.sec80C, 150_000.0, masked)
                    TaxHeadroomBar("Sec 80D (Health Insurance)", currentInput.sec80D, if (isSenior) 50_000.0 else 25_000.0, masked)
                    TaxHeadroomBar("Sec 80CCD(1B) (NPS Tier I)", currentInput.sec80Ccd1B, 50_000.0, masked)
                }
            }

            HorizontalDivider()

            Text("Income & Deductions (Editable)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Annual Salary Gross (₹)", grossSalaryText, { grossSalaryText = it }, Modifier.weight(1f).testTag("tax_salary_input"))
                NumField("FD / Other Income (₹)", otherIncomeText, { otherIncomeText = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Sec 80C (Max ₹1.5L)", sec80cText, { sec80cText = it }, Modifier.weight(1f))
                NumField("Sec 80D Health Ins", sec80dText, { sec80dText = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("NPS 80CCD(1B) (₹50k)", nps1bText, { nps1bText = it }, Modifier.weight(1f))
                NumField("Employer NPS 80CCD(2)", empNpsText, { empNpsText = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Home Loan Int 24(b)", homeLoanIntText, { homeLoanIntText = it }, Modifier.weight(1f))
                NumField("HRA Exemption (₹)", hraText, { hraText = it }, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NumField("Savings Interest 80TTA", savingsIntText, { savingsIntText = it }, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isSenior, onCheckedChange = { isSenior = it })
                    Text("60+ yrs", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun RegimeSummaryBox(
    result: RegimeTaxResult,
    isRecommended: Boolean,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isRecommended) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            if (isRecommended) 1.5.dp else 1.dp,
            if (isRecommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(result.regimeName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
                FinanceCalculators.formatInr(result.totalTax, masked),
                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                fontWeight = FontWeight.ExtraBold,
                color = if (isRecommended) GainGreen else MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Eff. ${"%.1f".format(result.effectiveRatePct)}% • Ded ${FinanceCalculators.compactInr(result.totalDeductions, masked)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Taxable: ${FinanceCalculators.compactInr(result.taxableIncome, masked)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (result.rebate87A > 0.0) {
                Text(
                    "87A Rebate: -${FinanceCalculators.compactInr(result.rebate87A, masked)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GainGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TaxHeadroomBar(label: String, used: Double, limit: Double, masked: Boolean) {
    val ratio = (used / limit.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    val rem = (limit - used).coerceAtLeast(0.0)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (rem <= 0.0) "Maxed Out" else "Left: ${FinanceCalculators.compactInr(rem, masked)}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = if (rem <= 0.0) GainGreen else WarningAmber
            )
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = if (rem <= 0.0) GainGreen else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
fun SipSwpFireSuiteCard(
    existingCorpus: Double,
    masked: Boolean
) {
    val modes = listOf("Step-Up SIP", "SWP Payout", "FIRE Retire")
    var modeIdx by remember { mutableIntStateOf(0) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("SIP, SWP & Retirement Planner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Step-Up SIP wealth projection, SWP pension drawdown & FIRE corpus",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CleanTabStrip(
                tabs = modes,
                selectedIndex = modeIdx,
                onSelect = { modeIdx = it }
            )

            when (modeIdx) {
                0 -> StepUpSipCalculatorContent(masked)
                1 -> SwpCalculatorContent(masked)
                else -> FireCalculatorContent(existingCorpus, masked)
            }
        }
    }
}

@Composable
private fun StepUpSipCalculatorContent(masked: Boolean) {
    var sipText by remember { mutableStateOf("10000") }
    var stepUpText by remember { mutableStateOf("10") }
    var rateText by remember { mutableStateOf("12") }
    var yearsText by remember { mutableStateOf("15") }
    var lumpsumText by remember { mutableStateOf("0") }

    val res = remember(sipText, stepUpText, rateText, yearsText, lumpsumText) {
        AdvancedFinanceCalculators.calculateStepUpSip(
            monthlySip = sipText.toDoubleOrNull() ?: 0.0,
            annualStepUpPct = stepUpText.toDoubleOrNull() ?: 0.0,
            annualReturnPct = rateText.toDoubleOrNull() ?: 0.0,
            years = yearsText.toIntOrNull() ?: 1,
            initialLumpsum = lumpsumText.toDoubleOrNull() ?: 0.0
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Monthly SIP (₹)", sipText, { sipText = it }, Modifier.weight(1f).testTag("sip_monthly_input"))
        NumField("Annual Step-Up (%)", stepUpText, { stepUpText = it }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Expected Return (%)", rateText, { rateText = it }, Modifier.weight(1f))
        NumField("Years", yearsText, { yearsText = it }, Modifier.weight(1f))
        NumField("Lumpsum (₹)", lumpsumText, { lumpsumText = it }, Modifier.weight(1f))
    }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Projected Corpus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        FinanceCalculators.formatInr(res.maturityValue, masked),
                        style = MaterialTheme.typography.headlineSmall.merge(TabularNumberStyle),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                val gainRatio = if (res.totalInvested > 0.0) res.maturityValue / res.totalInvested else 1.0
                StatusPill("${"%.1f".format(gainRatio)}x Wealth", GainGreen)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Invested: ${FinanceCalculators.compactInr(res.totalInvested, masked)}", style = MaterialTheme.typography.labelMedium)
                Text("Wealth Gain: +${FinanceCalculators.compactInr(res.estimatedReturns, masked)}", style = MaterialTheme.typography.labelMedium, color = GainGreen, fontWeight = FontWeight.Bold)
            }
            if (res.yearlyCorpusPoints.size >= 2) {
                val primary = MaterialTheme.colorScheme.primary
                val maxV = res.yearlyCorpusPoints.maxOf { it.second }.coerceAtLeast(1.0)
                Canvas(modifier = Modifier.fillMaxWidth().height(90.dp).padding(top = 4.dp)) {
                    val w = size.width
                    val h = size.height
                    val stepX = w / (res.yearlyCorpusPoints.size - 1).coerceAtLeast(1)
                    val corpusPath = Path()
                    val invPath = Path()
                    res.yearlyCorpusPoints.forEachIndexed { idx, (_, v) ->
                        val x = idx * stepX
                        val y = h - ((v / maxV).toFloat().coerceIn(0f, 1f) * h)
                        if (idx == 0) corpusPath.moveTo(x, y) else corpusPath.lineTo(x, y)
                    }
                    res.yearlyInvestedPoints.forEachIndexed { idx, (_, v) ->
                        val x = idx * stepX
                        val y = h - ((v / maxV).toFloat().coerceIn(0f, 1f) * h)
                        if (idx == 0) invPath.moveTo(x, y) else invPath.lineTo(x, y)
                    }
                    val fill = Path().apply {
                        addPath(corpusPath)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = 0.25f), Color.Transparent)))
                    drawPath(invPath, Color.Gray.copy(alpha = 0.6f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                    drawPath(corpusPath, primary, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
private fun SwpCalculatorContent(masked: Boolean) {
    var corpusText by remember { mutableStateOf("5000000") }
    var withdrawText by remember { mutableStateOf("35000") }
    var rateText by remember { mutableStateOf("9") }
    var yearsText by remember { mutableStateOf("20") }

    val res = remember(corpusText, withdrawText, rateText, yearsText) {
        AdvancedFinanceCalculators.calculateSwp(
            startingCorpus = corpusText.toDoubleOrNull() ?: 0.0,
            monthlyWithdrawal = withdrawText.toDoubleOrNull() ?: 0.0,
            annualReturnPct = rateText.toDoubleOrNull() ?: 0.0,
            years = yearsText.toIntOrNull() ?: 1
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Starting Corpus (₹)", corpusText, { corpusText = it }, Modifier.weight(1f))
        NumField("Monthly Payout (₹)", withdrawText, { withdrawText = it }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Expected Return (%)", rateText, { rateText = it }, Modifier.weight(1f))
        NumField("Withdrawal Years", yearsText, { yearsText = it }, Modifier.weight(1f))
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Final Balance After ${res.monthsLasted / 12}y ${res.monthsLasted % 12}m", style = MaterialTheme.typography.labelMedium)
                StatusPill(
                    text = if (res.isPerpetual) "Perpetual Corpus!" else if (res.remainingCorpus > 0.0) "Sustained" else "Depleted Early",
                    color = if (res.remainingCorpus > 0.0) GainGreen else LossRed
                )
            }
            Text(
                FinanceCalculators.formatInr(res.remainingCorpus, masked),
                style = MaterialTheme.typography.headlineSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.ExtraBold,
                color = if (res.remainingCorpus > 0.0) GainGreen else LossRed
            )
            Text(
                "Total Withdrawn: ${FinanceCalculators.formatInr(res.totalWithdrawn, masked)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun FireCalculatorContent(existingCorpus: Double, masked: Boolean) {
    var curAgeText by remember { mutableStateOf("30") }
    var retireAgeText by remember { mutableStateOf("55") }
    var monthlyExpText by remember { mutableStateOf("50000") }
    var inflationText by remember { mutableStateOf("6") }
    var preReturnText by remember { mutableStateOf("12") }
    var postReturnText by remember { mutableStateOf("8") }
    var existingText by remember(existingCorpus) { mutableStateOf(formatNum(existingCorpus)) }

    val res = remember(curAgeText, retireAgeText, monthlyExpText, inflationText, preReturnText, postReturnText, existingText) {
        AdvancedFinanceCalculators.calculateFireRetirement(
            currentAge = curAgeText.toIntOrNull() ?: 30,
            retireAge = retireAgeText.toIntOrNull() ?: 55,
            monthlyExpenseToday = monthlyExpText.toDoubleOrNull() ?: 50_000.0,
            inflationPct = inflationText.toDoubleOrNull() ?: 6.0,
            preRetireReturnPct = preReturnText.toDoubleOrNull() ?: 12.0,
            postRetireReturnPct = postReturnText.toDoubleOrNull() ?: 8.0,
            yearsInRetirement = 25,
            existingCorpus = existingText.toDoubleOrNull() ?: 0.0
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Current Age", curAgeText, { curAgeText = it }, Modifier.weight(1f))
        NumField("Retire Age", retireAgeText, { retireAgeText = it }, Modifier.weight(1f))
        NumField("Inflation (%)", inflationText, { inflationText = it }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Monthly Expense Today", monthlyExpText, { monthlyExpText = it }, Modifier.weight(1f))
        NumField("Existing Corpus (₹)", existingText, { existingText = it }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("Pre-Retire Return (%)", preReturnText, { preReturnText = it }, Modifier.weight(1f))
        NumField("Post-Retire Return (%)", postReturnText, { postReturnText = it }, Modifier.weight(1f))
    }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Target Retirement Corpus (in ${res.yearsToRetire} yrs)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                FinanceCalculators.formatInr(res.requiredCorpus, masked),
                style = MaterialTheme.typography.headlineSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Future Monthly Expense at Retire: ${FinanceCalculators.formatInr(res.futureMonthlyExpense, masked)}/mo",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Monthly SIP Needed Today", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (res.requiredMonthlySip <= 0.0) "Already On Track!" else "${FinanceCalculators.formatInr(res.requiredMonthlySip, masked)}/mo",
                    style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.ExtraBold,
                    color = GainGreen
                )
            }
        }
    }
}

@Composable
private fun NumField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { c -> c.isDigit() || c == '.' }) },
        label = { Text(label, maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier
    )
}

private fun formatNum(v: Double): String {
    if (v <= 0.0) return "0"
    return v.roundToInt().toString()
}

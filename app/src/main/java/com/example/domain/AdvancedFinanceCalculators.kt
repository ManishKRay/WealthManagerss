package com.example.domain

import com.example.data.local.BankAccountEntity
import com.example.data.local.ExtraIncomeEntity
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.RecurringItemEntity
import com.example.data.local.SalaryEntryEntity
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import kotlin.math.roundToLong

data class UpcomingEventItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String, // MATURITY, INSURANCE, LOAN_EMI, CREDIT_CARD, RECURRING_BILL
    val dueDateMillis: Long,
    val daysUntil: Long,
    val amount: Double,
    val bankCode: String = "CUSTOM",
    val institutionName: String = "",
    val ifscCode: String = ""
)

data class TaxEstimateInput(
    val annualSalaryGross: Double = 0.0,
    val otherTaxableIncome: Double = 0.0,
    val sec80C: Double = 0.0,
    val sec80D: Double = 0.0,
    val sec80Ccd1B: Double = 0.0,
    val employerNps80Ccd2: Double = 0.0,
    val homeLoanInterest24b: Double = 0.0,
    val hraExemption: Double = 0.0,
    val savingsInterest80Tta: Double = 0.0,
    val isSeniorCitizen: Boolean = false
)

data class RegimeTaxResult(
    val regimeName: String,
    val grossIncome: Double,
    val totalDeductions: Double,
    val taxableIncome: Double,
    val baseTax: Double,
    val rebate87A: Double,
    val cess4Pct: Double,
    val totalTax: Double,
    val effectiveRatePct: Double
)

data class TaxComparisonResult(
    val oldRegime: RegimeTaxResult,
    val newRegime: RegimeTaxResult,
    val recommendedRegime: String,
    val taxSavings: Double,
    val remaining80C: Double,
    val remaining80D: Double,
    val remainingNps1B: Double
)

data class StepUpSipResult(
    val totalInvested: Double,
    val estimatedReturns: Double,
    val maturityValue: Double,
    val yearlyCorpusPoints: List<Pair<Int, Double>>,
    val yearlyInvestedPoints: List<Pair<Int, Double>>
)

data class SwpResult(
    val startingCorpus: Double,
    val totalWithdrawn: Double,
    val remainingCorpus: Double,
    val monthsLasted: Int,
    val targetMonths: Int,
    val isPerpetual: Boolean
)

data class FireRetirementResult(
    val yearsToRetire: Int,
    val futureMonthlyExpense: Double,
    val requiredCorpus: Double,
    val existingCorpusFutureValue: Double,
    val corpusGap: Double,
    val requiredMonthlySip: Double
)

object AdvancedFinanceCalculators {

    fun nextOccurrenceOfDayOfMonth(dayOfMonth: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val targetDay = dayOfMonth.coerceIn(1, 31)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val maxDayThisMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val effectiveThisMonth = targetDay.coerceAtMost(maxDayThisMonth)
        if (effectiveThisMonth >= today) {
            cal.set(Calendar.DAY_OF_MONTH, effectiveThisMonth)
        } else {
            cal.add(Calendar.MONTH, 1)
            val maxNext = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxNext))
        }
        return cal.timeInMillis
    }

    /**
     * Builds a unified chronological timeline of maturities, renewals, EMIs, card bills & recurring bills.
     */
    fun buildUpcomingTimeline(
        bankAccounts: List<BankAccountEntity>,
        investments: List<InvestmentEntity>,
        insurancePolicies: List<InsurancePolicyEntity>,
        loans: List<LoanEntity>,
        recurringItems: List<RecurringItemEntity>,
        maxDays: Long = 180L,
        nowMillis: Long = System.currentTimeMillis()
    ): List<UpcomingEventItem> {
        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val events = mutableListOf<UpcomingEventItem>()

        // 1. Investment Maturities (FD, RD, SGB, Bonds, EPF/PPF/SSY/NSC/KVP/POMIS/SCSS)
        investments.forEach { inv ->
            if (inv.maturityDateMillis > 0L) {
                val days = TimeUnit.MILLISECONDS.toDays(inv.maturityDateMillis - startOfToday)
                if (days in -14L..maxDays) {
                    val matAmount = when {
                        inv.assetClass == "RD" -> {
                            val monthly = inv.monthlySipAmount.takeIf { it > 0.0 } ?: inv.investedAmount
                            FinanceCalculators.calculateRdMaturityValue(
                                monthly, inv.interestRate, inv.compoundingFrequency,
                                inv.startDateMillis, inv.maturityDateMillis
                            ).maturityValue
                        }
                        inv.assetClass == "SGB" -> FinanceCalculators.investmentEffectiveValue(inv)
                        else -> {
                            val (m, _) = FinanceCalculators.calculateMaturityValue(
                                inv.investedAmount, inv.interestRate, inv.compoundingFrequency,
                                inv.startDateMillis, inv.maturityDateMillis
                            )
                            maxOf(m, FinanceCalculators.investmentEffectiveValue(inv))
                        }
                    }
                    val typeLbl = when {
                        FinanceCalculators.isGovtScheme(inv.assetClass) -> FinanceCalculators.govtSchemePreset(inv.assetClass).shortLabel
                        inv.assetClass == "SGB" -> "SGB"
                        else -> inv.assetClass
                    }
                    events += UpcomingEventItem(
                        id = "mat_${inv.id}",
                        title = inv.name,
                        subtitle = "$typeLbl Maturity • ${inv.bankOrInstitutionName}",
                        category = "MATURITY",
                        dueDateMillis = inv.maturityDateMillis,
                        daysUntil = days,
                        amount = matAmount,
                        bankCode = inv.bankOrInstitutionCode,
                        institutionName = inv.bankOrInstitutionName
                    )
                }
            }
        }

        // 2. Insurance Policy Renewals
        insurancePolicies.forEach { pol ->
            if (pol.nextRenewalMillis > 0L) {
                val days = TimeUnit.MILLISECONDS.toDays(pol.nextRenewalMillis - startOfToday)
                if (days in -14L..maxDays) {
                    events += UpcomingEventItem(
                        id = "ins_${pol.id}",
                        title = "${pol.insurerName} • ${pol.planName}",
                        subtitle = "${pol.policyType.replace('_', ' ')} Renewal (${pol.coveredMember})",
                        category = "INSURANCE",
                        dueDateMillis = pol.nextRenewalMillis,
                        daysUntil = days,
                        amount = pol.premiumAmount,
                        bankCode = "CUSTOM",
                        institutionName = pol.insurerName
                    )
                }
            }
        }

        // 3. Active Loan EMIs
        loans.filter { it.outstandingPrincipal > 0.0 && it.emiAmount > 0.0 }.forEach { loan ->
            val dueMillis = nextOccurrenceOfDayOfMonth(loan.emiDueDay, startOfToday)
            val days = TimeUnit.MILLISECONDS.toDays(dueMillis - startOfToday)
            if (days in 0L..maxDays) {
                events += UpcomingEventItem(
                    id = "loan_${loan.id}",
                    title = loan.loanTitle.ifBlank { "${loan.lenderName} EMI" },
                    subtitle = "Loan EMI • ${loan.lenderName} (Day ${loan.emiDueDay})",
                    category = "LOAN_EMI",
                    dueDateMillis = dueMillis,
                    daysUntil = days,
                    amount = loan.emiAmount,
                    bankCode = "CUSTOM",
                    institutionName = loan.lenderName
                )
            }
        }

        // 4. Credit Card Bills
        bankAccounts.filter { it.accountType == "CREDIT_CARD" && it.balance > 0.0 }.forEach { card ->
            val dueMillis = nextOccurrenceOfDayOfMonth(card.dueDay, startOfToday)
            val days = TimeUnit.MILLISECONDS.toDays(dueMillis - startOfToday)
            if (days in 0L..maxDays) {
                events += UpcomingEventItem(
                    id = "cc_${card.id}",
                    title = card.accountLabel,
                    subtitle = "Credit Card Bill Due • ${card.bankName}",
                    category = "CREDIT_CARD",
                    dueDateMillis = dueMillis,
                    daysUntil = days,
                    amount = card.balance,
                    bankCode = card.bankCode,
                    institutionName = card.bankName,
                    ifscCode = card.ifscCode
                )
            }
        }

        // 5. Active Recurring Bills (not yet logged this month)
        val curMonthKey = FinanceCalculators.currentMonthKey()
        recurringItems.filter { it.isActive && it.lastLoggedMonthKey != curMonthKey }.forEach { rec ->
            val dueMillis = nextOccurrenceOfDayOfMonth(rec.dayOfMonth, startOfToday)
            val days = TimeUnit.MILLISECONDS.toDays(dueMillis - startOfToday)
            if (days in 0L..maxDays) {
                events += UpcomingEventItem(
                    id = "rec_${rec.id}",
                    title = rec.title,
                    subtitle = "Recurring ${rec.type} • ${rec.category}",
                    category = "RECURRING_BILL",
                    dueDateMillis = dueMillis,
                    daysUntil = days,
                    amount = rec.amount,
                    bankCode = "CUSTOM",
                    institutionName = rec.title
                )
            }
        }

        return events.sortedBy { it.daysUntil }
    }

    /**
     * Auto-populates India Income Tax Estimate inputs from logged Salary, Investments, Insurance & Loans.
     */
    fun autoEstimateTaxInput(
        salaryEntries: List<SalaryEntryEntity>,
        extraIncomes: List<ExtraIncomeEntity>,
        investments: List<InvestmentEntity>,
        insurancePolicies: List<InsurancePolicyEntity>,
        loans: List<LoanEntity>,
        bankAccounts: List<BankAccountEntity>
    ): TaxEstimateInput {
        val nowCal = Calendar.getInstance()
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH) + 1
        // Indian Financial Year: April -> March
        val fyStartYear = if (curMonth >= 4) curYear else curYear - 1

        val fySalaries = salaryEntries.filter { s ->
            (s.year == fyStartYear && s.month >= 4) || (s.year == fyStartYear + 1 && s.month <= 3)
        }
        val annualSalaryGross = if (fySalaries.isNotEmpty()) {
            val sumGross = fySalaries.sumOf { FinanceCalculators.computeSalary(it).grossPay }
            // Annualize if fewer than 12 months logged so projection is meaningful
            if (fySalaries.size < 12) (sumGross / fySalaries.size) * 12.0 else sumGross
        } else 0.0

        val employerNps = if (fySalaries.isNotEmpty()) {
            val sumEmpNps = fySalaries.sumOf { FinanceCalculators.computeSalary(it).employerNps }
            if (fySalaries.size < 12) (sumEmpNps / fySalaries.size) * 12.0 else sumEmpNps
        } else 0.0

        val fyStartMillis = Calendar.getInstance().apply {
            set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val fyExtraTaxable = extraIncomes.filter { it.isTaxable && it.creditDateMillis >= fyStartMillis }
            .sumOf { it.amount }

        val savingsInterest = bankAccounts.filter { it.accountType == "SAVINGS" }.sumOf {
            FinanceCalculators.calculateProgressiveInterest(it.balance, it.interestSlabsSpec).annualInterest
        }
        val fdInterest = investments.filter {
            it.assetClass == "FD" || it.assetClass == "RD" || it.assetClass == "BOND" || it.assetClass == "POMIS" || it.assetClass == "SCSS"
        }.sumOf { inv ->
            val base = if (inv.assetClass == "RD") inv.monthlySipAmount * 6.0 else inv.investedAmount
            base * (inv.interestRate / 100.0)
        }

        // 80C: EPF, PPF, SSY, NSC + Life Insurance annual premiums
        val sec80cInvestments = investments.filter {
            it.assetClass in setOf("EPF", "PPF", "SSY", "NSC") ||
                (it.assetClass == "MUTUAL_FUND" && it.name.contains("ELSS", ignoreCase = true))
        }.sumOf { inv ->
            if (inv.monthlySipAmount > 0.0) inv.monthlySipAmount * 12.0 else inv.investedAmount.coerceAtMost(150_000.0)
        }
        val lifePrem = insurancePolicies.filter { it.policyType == "TERM_LIFE" }.sumOf { annualizePremium(it) }
        val healthPrem = insurancePolicies.filter { it.policyType == "HEALTH" }.sumOf { annualizePremium(it) }

        val nps1b = investments.filter { it.assetClass == "NPS_TIER_1" }.sumOf {
            if (it.monthlySipAmount > 0.0) it.monthlySipAmount * 12.0 else it.investedAmount.coerceAtMost(50_000.0)
        }

        // Section 24(b): Estimated annual Home Loan interest (~ outstanding * rate%)
        val homeLoanInterest = loans.filter { it.loanType == "HOME" && it.outstandingPrincipal > 0.0 }
            .sumOf { it.outstandingPrincipal * (it.interestRate / 100.0) }

        return TaxEstimateInput(
            annualSalaryGross = annualSalaryGross.roundToLong().toDouble(),
            otherTaxableIncome = (fyExtraTaxable + savingsInterest + fdInterest).roundToLong().toDouble(),
            sec80C = (sec80cInvestments + lifePrem).roundToLong().toDouble(),
            sec80D = healthPrem.roundToLong().toDouble(),
            sec80Ccd1B = nps1b.roundToLong().toDouble(),
            employerNps80Ccd2 = employerNps.roundToLong().toDouble(),
            homeLoanInterest24b = homeLoanInterest.roundToLong().toDouble(),
            hraExemption = 0.0,
            savingsInterest80Tta = savingsInterest.roundToLong().toDouble(),
            isSeniorCitizen = false
        )
    }

    private fun annualizePremium(policy: InsurancePolicyEntity): Double = when (policy.premiumFrequency) {
        "MONTHLY" -> policy.premiumAmount * 12.0
        "QUARTERLY" -> policy.premiumAmount * 4.0
        "HALF_YEARLY" -> policy.premiumAmount * 2.0
        else -> policy.premiumAmount
    }

    /**
     * Compares India Old Tax Regime vs Updated New Tax Regime (Budget FY 2025-26 / 2026-27 slabs).
     */
    fun calculateIndiaIncomeTax(input: TaxEstimateInput): TaxComparisonResult {
        val gross = (input.annualSalaryGross + input.otherTaxableIncome).coerceAtLeast(0.0)
        val hasSalary = input.annualSalaryGross > 0.0

        // --- NEW REGIME (FY 2025-26 / 2026-27) ---
        val newStdDed = if (hasSalary) 75_000.0.coerceAtMost(input.annualSalaryGross) else 0.0
        val newEmpNps = input.employerNps80Ccd2.coerceAtLeast(0.0)
        val newTotalDed = newStdDed + newEmpNps
        val newTaxable = (gross - newTotalDed).coerceAtLeast(0.0)

        val newBaseTax = computeNewRegimeSlabTax(newTaxable)
        // Section 87A rebate: up to ₹12,00,000 taxable income -> ₹60,000 max rebate (marginal relief above 12L)
        val newRebate = when {
            newTaxable <= 1_200_000.0 -> newBaseTax
            else -> {
                val excessOver12L = newTaxable - 1_200_000.0
                if (newBaseTax > excessOver12L) newBaseTax - excessOver12L else 0.0
            }
        }
        val newAfterRebate = (newBaseTax - newRebate).coerceAtLeast(0.0)
        val newCess = newAfterRebate * 0.04
        val newTotalTax = newAfterRebate + newCess
        val newEffRate = if (gross > 0.0) (newTotalTax / gross) * 100.0 else 0.0

        val newResult = RegimeTaxResult(
            regimeName = "New Regime",
            grossIncome = gross,
            totalDeductions = newTotalDed,
            taxableIncome = newTaxable,
            baseTax = newBaseTax,
            rebate87A = newRebate,
            cess4Pct = newCess,
            totalTax = newTotalTax,
            effectiveRatePct = newEffRate
        )

        // --- OLD REGIME ---
        val oldStdDed = if (hasSalary) 50_000.0.coerceAtMost(input.annualSalaryGross) else 0.0
        val cap80C = input.sec80C.coerceIn(0.0, 150_000.0)
        val max80D = if (input.isSeniorCitizen) 50_000.0 else 25_000.0
        val cap80D = input.sec80D.coerceIn(0.0, 100_000.0) // Allows self + senior parents up to 1L
        val capNps1B = input.sec80Ccd1B.coerceIn(0.0, 50_000.0)
        val cap24b = input.homeLoanInterest24b.coerceIn(0.0, 200_000.0)
        val capHra = input.hraExemption.coerceAtLeast(0.0)
        val cap80Tta = input.savingsInterest80Tta.coerceIn(0.0, if (input.isSeniorCitizen) 50_000.0 else 10_000.0)
        val oldTotalDed = oldStdDed + cap80C + cap80D + capNps1B + input.employerNps80Ccd2.coerceAtLeast(0.0) + cap24b + capHra + cap80Tta
        val oldTaxable = (gross - oldTotalDed).coerceAtLeast(0.0)

        val oldBaseTax = computeOldRegimeSlabTax(oldTaxable, input.isSeniorCitizen)
        val oldRebate = if (oldTaxable <= 500_000.0) oldBaseTax.coerceAtMost(12_500.0) else 0.0
        val oldAfterRebate = (oldBaseTax - oldRebate).coerceAtLeast(0.0)
        val oldCess = oldAfterRebate * 0.04
        val oldTotalTax = oldAfterRebate + oldCess
        val oldEffRate = if (gross > 0.0) (oldTotalTax / gross) * 100.0 else 0.0

        val oldResult = RegimeTaxResult(
            regimeName = "Old Regime",
            grossIncome = gross,
            totalDeductions = oldTotalDed,
            taxableIncome = oldTaxable,
            baseTax = oldBaseTax,
            rebate87A = oldRebate,
            cess4Pct = oldCess,
            totalTax = oldTotalTax,
            effectiveRatePct = oldEffRate
        )

        val recommended = if (newTotalTax <= oldTotalTax) "New Regime" else "Old Regime"
        val savings = kotlin.math.abs(oldTotalTax - newTotalTax)

        return TaxComparisonResult(
            oldRegime = oldResult,
            newRegime = newResult,
            recommendedRegime = recommended,
            taxSavings = savings,
            remaining80C = (150_000.0 - cap80C).coerceAtLeast(0.0),
            remaining80D = (max80D - input.sec80D.coerceAtLeast(0.0)).coerceAtLeast(0.0),
            remainingNps1B = (50_000.0 - capNps1B).coerceAtLeast(0.0)
        )
    }

    private fun computeNewRegimeSlabTax(taxable: Double): Double {
        if (taxable <= 400_000.0) return 0.0
        var tax = 0.0
        fun band(low: Double, high: Double, rate: Double) {
            if (taxable > low) {
                tax += (taxable.coerceAtMost(high) - low) * rate
            }
        }
        band(400_000.0, 800_000.0, 0.05)
        band(800_000.0, 1_200_000.0, 0.10)
        band(1_200_000.0, 1_600_000.0, 0.15)
        band(1_600_000.0, 2_000_000.0, 0.20)
        band(2_000_000.0, 2_400_000.0, 0.25)
        if (taxable > 2_400_000.0) {
            tax += (taxable - 2_400_000.0) * 0.30
        }
        return tax
    }

    private fun computeOldRegimeSlabTax(taxable: Double, isSenior: Boolean): Double {
        val exempt = if (isSenior) 300_000.0 else 250_000.0
        if (taxable <= exempt) return 0.0
        var tax = 0.0
        if (taxable > exempt) {
            tax += (taxable.coerceAtMost(500_000.0) - exempt) * 0.05
        }
        if (taxable > 500_000.0) {
            tax += (taxable.coerceAtMost(1_000_000.0) - 500_000.0) * 0.20
        }
        if (taxable > 1_000_000.0) {
            tax += (taxable - 1_000_000.0) * 0.30
        }
        return tax
    }

    /**
     * Calculates Step-Up Mutual Fund SIP + optional Lumpsum projection with yearly milestones.
     */
    fun calculateStepUpSip(
        monthlySip: Double,
        annualStepUpPct: Double,
        annualReturnPct: Double,
        years: Int,
        initialLumpsum: Double = 0.0
    ): StepUpSipResult {
        val safeYears = years.coerceIn(1, 50)
        val monthlyRate = (annualReturnPct.coerceAtLeast(0.0) / 100.0) / 12.0
        val stepFactor = 1.0 + (annualStepUpPct.coerceAtLeast(0.0) / 100.0)

        var corpus = initialLumpsum.coerceAtLeast(0.0)
        var totalInvested = initialLumpsum.coerceAtLeast(0.0)
        var currentSip = monthlySip.coerceAtLeast(0.0)

        val corpusPoints = mutableListOf<Pair<Int, Double>>()
        val investedPoints = mutableListOf<Pair<Int, Double>>()

        for (y in 1..safeYears) {
            for (m in 1..12) {
                corpus = (corpus + currentSip) * (1.0 + monthlyRate)
                totalInvested += currentSip
            }
            corpusPoints += y to corpus
            investedPoints += y to totalInvested
            currentSip *= stepFactor
        }

        return StepUpSipResult(
            totalInvested = totalInvested,
            estimatedReturns = (corpus - totalInvested).coerceAtLeast(0.0),
            maturityValue = corpus,
            yearlyCorpusPoints = corpusPoints,
            yearlyInvestedPoints = investedPoints
        )
    }

    /**
     * Calculates Systematic Withdrawal Plan (SWP) monthly pension drawdown.
     */
    fun calculateSwp(
        startingCorpus: Double,
        monthlyWithdrawal: Double,
        annualReturnPct: Double,
        years: Int
    ): SwpResult {
        val safeYears = years.coerceIn(1, 50)
        val targetMonths = safeYears * 12
        val monthlyRate = (annualReturnPct.coerceAtLeast(0.0) / 100.0) / 12.0
        var balance = startingCorpus.coerceAtLeast(0.0)
        var withdrawn = 0.0
        var monthsLasted = 0

        for (m in 1..targetMonths) {
            val interest = balance * monthlyRate
            balance += interest
            if (balance >= monthlyWithdrawal) {
                balance -= monthlyWithdrawal
                withdrawn += monthlyWithdrawal
                monthsLasted = m
            } else {
                withdrawn += balance
                balance = 0.0
                monthsLasted = m
                break
            }
        }

        val isPerpetual = balance >= startingCorpus && monthsLasted == targetMonths && startingCorpus > 0.0
        return SwpResult(
            startingCorpus = startingCorpus,
            totalWithdrawn = withdrawn,
            remainingCorpus = balance,
            monthsLasted = monthsLasted,
            targetMonths = targetMonths,
            isPerpetual = isPerpetual
        )
    }

    /**
     * Calculates Retirement / FIRE Corpus and Monthly SIP needed today.
     */
    fun calculateFireRetirement(
        currentAge: Int,
        retireAge: Int,
        monthlyExpenseToday: Double,
        inflationPct: Double,
        preRetireReturnPct: Double,
        postRetireReturnPct: Double,
        yearsInRetirement: Int = 25,
        existingCorpus: Double = 0.0
    ): FireRetirementResult {
        val yearsToRetire = (retireAge - currentAge).coerceIn(1, 50)
        val inf = inflationPct.coerceAtLeast(0.0) / 100.0
        val preR = preRetireReturnPct.coerceAtLeast(0.0) / 100.0
        val postR = postRetireReturnPct.coerceAtLeast(0.0) / 100.0

        val futureMonthlyExpense = monthlyExpenseToday.coerceAtLeast(0.0) * (1.0 + inf).pow(yearsToRetire)
        val annualExpenseAtRetire = futureMonthlyExpense * 12.0

        // Real return during retirement
        val realReturn = ((1.0 + postR) / (1.0 + inf)) - 1.0
        val retYears = yearsInRetirement.coerceIn(5, 50)
        val requiredCorpus = if (kotlin.math.abs(realReturn) < 1e-6) {
            annualExpenseAtRetire * retYears
        } else {
            annualExpenseAtRetire * ((1.0 - (1.0 + realReturn).pow(-retYears)) / realReturn) * (1.0 + realReturn)
        }

        val existingFv = existingCorpus.coerceAtLeast(0.0) * (1.0 + preR).pow(yearsToRetire)
        val gap = (requiredCorpus - existingFv).coerceAtLeast(0.0)

        val months = yearsToRetire * 12
        val mRate = preR / 12.0
        val requiredSip = if (gap <= 0.0) {
            0.0
        } else if (mRate <= 0.0) {
            gap / months
        } else {
            val factor = (((1.0 + mRate).pow(months) - 1.0) / mRate) * (1.0 + mRate)
            gap / factor
        }

        return FireRetirementResult(
            yearsToRetire = yearsToRetire,
            futureMonthlyExpense = futureMonthlyExpense,
            requiredCorpus = requiredCorpus,
            existingCorpusFutureValue = existingFv,
            corpusGap = gap,
            requiredMonthlySip = requiredSip
        )
    }
}

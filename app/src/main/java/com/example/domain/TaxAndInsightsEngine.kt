package com.example.domain

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow

data class TaxDeductionPack(
    val financialYearLabel: String,
    val daysRemainingInFy: Int,
    val sec80CUsed: Double,
    val sec80CLimit: Double = 150_000.0,
    val sec80CBreakdown: List<Pair<String, Double>>,
    val sec80DUsed: Double,
    val sec80DLimit: Double = 50_000.0,
    val sec80Ccd1bUsed: Double,
    val sec80Ccd1bLimit: Double = 50_000.0,
    val sec24bHomeLoanInterest: Double,
    val sec24bLimit: Double = 200_000.0,
    val realizedStcgEquity: Double,
    val realizedLtcgEquity: Double,
    val realizedDebtGoldGain: Double,
    val realizedCryptoGain: Double,
    val totalDividends: Double,
    val estimatedCapitalGainsTax: Double,
    val annualGrossSalary: Double,
    val salaryTdsPaid: Double,
    val taxComparison: TaxComparisonResult
) {
    val sec80CRemaining: Double get() = (sec80CLimit - sec80CUsed).coerceAtLeast(0.0)
    val sec80DRemaining: Double get() = (sec80DLimit - sec80DUsed).coerceAtLeast(0.0)
    val sec80Ccd1bRemaining: Double get() = (sec80Ccd1bLimit - sec80Ccd1bUsed).coerceAtLeast(0.0)
}

data class ForecastEvent(
    val dateMillis: Long,
    val title: String,
    val delta: Double,
    val category: String
)

data class ForecastPoint(
    val dayOffset: Int,
    val dateMillis: Long,
    val projectedBalance: Double
)

data class CashflowForecastReport(
    val horizonDays: Int,
    val startingLiquidCash: Double,
    val endingProjectedBalance: Double,
    val lowestProjectedBalance: Double,
    val lowestBalanceDateMillis: Long,
    val totalExpectedInflow: Double,
    val totalExpectedOutflow: Double,
    val points: List<ForecastPoint>,
    val upcomingEvents: List<ForecastEvent>
)

data class CategorySpikeAlert(
    val category: String,
    val currentMonthSpend: Double,
    val threeMonthAvg: Double,
    val increasePercent: Double
)

data class MonthlySpendingInsights(
    val year: Int,
    val month: Int, // 0..11
    val daysInMonth: Int,
    val firstDayOfWeekOffset: Int, // 0=Sun..6=Sat
    val dailySpendMap: Map<Int, Double>,
    val maxDailySpend: Double,
    val noSpendDaysCount: Int,
    val longestNoSpendStreak: Int,
    val currentNoSpendStreak: Int,
    val topMerchants: List<Pair<String, Double>>,
    val spikeAlerts: List<CategorySpikeAlert>
)

data class LifeGoalCorpusResult(
    val goalType: String, // EDUCATION or RETIREMENT
    val yearsToGoal: Int,
    val futureTargetCost: Double,
    val requiredRetirementCorpus: Double,
    val existingCorpusFutureValue: Double,
    val netGapToFund: Double,
    val requiredMonthlySipFlat: Double,
    val requiredMonthlySipStepUp: Double
)

object TaxAndInsightsEngine {

    fun currentIndianFyLabel(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH)
        val startY = if (m >= Calendar.APRIL) y else y - 1
        return "FY $startY-${(startY + 1) % 100}"
    }

    fun computeTaxDeductionPack(
        salaryEntries: List<SalaryEntryEntity>,
        extraIncomes: List<ExtraIncomeEntity>,
        investments: List<InvestmentEntity>,
        insurancePolicies: List<InsurancePolicyEntity>,
        loans: List<LoanEntity>,
        capitalGainsDividends: List<CapitalGainDividendEntity>
    ): TaxDeductionPack {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val fyStartYear = if (month >= Calendar.APRIL) year else year - 1
        val fyLabel = "FY $fyStartYear-${(fyStartYear + 1) % 100}"

        val fyEndCal = Calendar.getInstance().apply {
            set(fyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
        }
        val daysRemaining = TimeUnit.MILLISECONDS.toDays(
            (fyEndCal.timeInMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        ).toInt()

        val fyStartMs = Calendar.getInstance().apply {
            set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val fyEndMs = fyEndCal.timeInMillis

        // Salary in active FY
        val fySalaries = salaryEntries.filter {
            (it.year == fyStartYear && it.month >= 4) || (it.year == fyStartYear + 1 && it.month <= 3)
        }
        val fyGrossSalary = fySalaries.sumOf { FinanceCalculators.computeSalary(it).grossPay }
        val fyTds = fySalaries.sumOf { it.tdsAmount }
        val fyExtraTaxable = extraIncomes.filter {
            it.isTaxable && it.creditDateMillis in fyStartMs..fyEndMs
        }.sumOf { it.amount }

        // 80C components (EPF/PPF/SSY/NSC/Tax-Saver FD/ELSS + Term Life Insurance)
        val epfPpfSsyNsc = investments.filter {
            it.assetClass in setOf("EPF", "VPF", "PPF", "SSY", "NSC")
        }.sumOf { it.investedAmount.coerceAtMost(150_000.0) }

        val elssAndTaxFd = investments.filter {
            (it.assetClass == "MUTUAL_FUND" && (it.name.contains("elss", ignoreCase = true) || it.name.contains("tax", ignoreCase = true))) ||
                (it.assetClass == "FD" && it.name.contains("tax", ignoreCase = true))
        }.sumOf { it.investedAmount }

        val termLifeAnnual = insurancePolicies.filter { it.policyType == "TERM_LIFE" }.sumOf { annualizePremium(it) }

        val breakdown80C = buildList {
            if (epfPpfSsyNsc > 0.0) add("EPF / PPF / SSY / NSC" to epfPpfSsyNsc)
            if (elssAndTaxFd > 0.0) add("ELSS / Tax-Saver FD" to elssAndTaxFd)
            if (termLifeAnnual > 0.0) add("Term Life Premiums" to termLifeAnnual)
        }
        val sec80CUsed = (epfPpfSsyNsc + elssAndTaxFd + termLifeAnnual).coerceAtMost(150_000.0)

        // 80D Health Insurance
        val sec80DUsed = insurancePolicies.filter { it.policyType == "HEALTH" }
            .sumOf { annualizePremium(it) }
            .coerceAtMost(100_000.0)

        // 80CCD(1B) NPS Tier 1
        val npsFromInv = investments.filter { it.assetClass == "NPS_TIER_1" }.sumOf { it.investedAmount }
        val npsFromSalary = fySalaries.sumOf { FinanceCalculators.computeSalary(it).employeeNps }
        val sec80Ccd1bUsed = (npsFromInv + npsFromSalary).coerceAtMost(50_000.0)

        // Section 24(b) Home Loan annual interest estimate
        val sec24bInterest = loans.filter { it.loanType == "HOME" && it.outstandingPrincipal > 0.0 }
            .sumOf { it.outstandingPrincipal * (it.interestRate / 100.0) }
            .coerceAtMost(200_000.0)

        // Capital Gains & Dividends in active FY
        val fyCgItems = capitalGainsDividends.filter {
            it.financialYear.equals(fyLabel, ignoreCase = true) || it.sellOrPayDateMillis in fyStartMs..fyEndMs
        }
        var stcgEquity = 0.0
        var ltcgEquity = 0.0
        var debtGoldGain = 0.0
        var cryptoGain = 0.0
        var dividends = 0.0

        fyCgItems.forEach { item ->
            if (item.entryType == "DIVIDEND") {
                dividends += item.sellOrDividendValue.coerceAtLeast(0.0)
            } else {
                val gain = item.sellOrDividendValue - item.buyValue
                val heldDays = if (item.buyDateMillis > 0L) {
                    TimeUnit.MILLISECONDS.toDays((item.sellOrPayDateMillis - item.buyDateMillis).coerceAtLeast(0L))
                } else 0L
                when (item.assetClass) {
                    "CRYPTO" -> cryptoGain += gain.coerceAtLeast(0.0)
                    "DEBT_GOLD" -> debtGoldGain += gain
                    else -> {
                        if (heldDays >= 365L) ltcgEquity += gain else stcgEquity += gain
                    }
                }
            }
        }

        // Indian FY 2024-25+ Capital Gains Rates: Equity STCG 20%, Equity LTCG 12.5% above ₹1.25L, Crypto 30%
        val taxableLtcg = (ltcgEquity - 125_000.0).coerceAtLeast(0.0)
        val cgTax = (stcgEquity.coerceAtLeast(0.0) * 0.20) +
            (taxableLtcg * 0.125) +
            (cryptoGain * 0.30)

        val taxComp = AdvancedFinanceCalculators.calculateIndiaIncomeTax(
            TaxEstimateInput(
                annualSalaryGross = fyGrossSalary,
                otherTaxableIncome = fyExtraTaxable + dividends + debtGoldGain.coerceAtLeast(0.0),
                sec80C = sec80CUsed,
                sec80D = sec80DUsed,
                sec80Ccd1B = sec80Ccd1bUsed,
                homeLoanInterest24b = sec24bInterest
            )
        )

        return TaxDeductionPack(
            financialYearLabel = fyLabel,
            daysRemainingInFy = daysRemaining,
            sec80CUsed = sec80CUsed,
            sec80CBreakdown = breakdown80C,
            sec80DUsed = sec80DUsed,
            sec80Ccd1bUsed = sec80Ccd1bUsed,
            sec24bHomeLoanInterest = sec24bInterest,
            realizedStcgEquity = stcgEquity,
            realizedLtcgEquity = ltcgEquity,
            realizedDebtGoldGain = debtGoldGain,
            realizedCryptoGain = cryptoGain,
            totalDividends = dividends,
            estimatedCapitalGainsTax = cgTax,
            annualGrossSalary = fyGrossSalary,
            salaryTdsPaid = fyTds,
            taxComparison = taxComp
        )
    }

    private fun annualizePremium(p: InsurancePolicyEntity): Double = when (p.premiumFrequency) {
        "MONTHLY" -> p.premiumAmount * 12.0
        "QUARTERLY" -> p.premiumAmount * 4.0
        "HALF_YEARLY" -> p.premiumAmount * 2.0
        else -> p.premiumAmount
    }

    /**
     * Projects liquid balance trajectory over [horizonDays] (30 or 90 days) by combining
     * current bank/cash/wallet balances, expected monthly salary, EMIs, recurring bills,
     * active subscriptions, and credit card dues.
     */
    fun computeCashflowForecast(
        horizonDays: Int,
        bankAccounts: List<BankAccountEntity>,
        salaryEntries: List<SalaryEntryEntity>,
        loans: List<LoanEntity>,
        recurringItems: List<RecurringItemEntity>,
        subscriptions: List<SubscriptionEntity>
    ): CashflowForecastReport {
        val startingCash = bankAccounts
            .filter { it.accountType != "CREDIT_CARD" }
            .sumOf { it.balance }

        val latestNetSalary = salaryEntries
            .maxWithOrNull(compareBy<SalaryEntryEntity> { it.year }.thenBy { it.month })
            ?.let { FinanceCalculators.computeSalary(it).netInHand }
            ?: 0.0

        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val events = mutableListOf<ForecastEvent>()
        val dayMs = 24L * 3600L * 1000L

        for (offset in 1..horizonDays) {
            val dayCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val dom = dayCal.get(Calendar.DAY_OF_MONTH)
            val maxDom = dayCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val ts = dayCal.timeInMillis

            // Expected salary credit on 1st or last day of month
            if (latestNetSalary > 0.0 && dom == 1) {
                events.add(ForecastEvent(ts, "Expected Net Salary Credit", +latestNetSalary, "Salary"))
            }

            // Active Loan EMIs
            loans.filter { it.outstandingPrincipal > 0.0 && it.emiAmount > 0.0 }.forEach { loan ->
                val targetDay = loan.emiDueDay.coerceIn(1, maxDom)
                if (dom == targetDay) {
                    events.add(
                        ForecastEvent(
                            ts,
                            "${loan.loanTitle.ifBlank { loan.lenderName }} EMI",
                            -loan.emiAmount,
                            "Loan EMI"
                        )
                    )
                }
            }

            // Recurring Bills / SIPs / Income
            recurringItems.filter { it.isActive && it.amount > 0.0 }.forEach { item ->
                val targetDay = item.dayOfMonth.coerceIn(1, maxDom)
                if (dom == targetDay) {
                    val delta = if (item.type == "INCOME") +item.amount else -item.amount
                    events.add(ForecastEvent(ts, item.title, delta, item.category))
                }
            }

            // Credit Card Bill Due (once in first 30 days if card has positive balance)
            if (offset <= 31) {
                bankAccounts.filter { it.accountType == "CREDIT_CARD" && it.balance > 0.0 }.forEach { cc ->
                    val targetDay = cc.dueDay.coerceIn(1, maxDom)
                    if (dom == targetDay) {
                        events.add(ForecastEvent(ts, "${cc.accountLabel} Card Bill", -cc.balance, "Credit Card"))
                    }
                }
            }
        }

        // Active Subscriptions within horizon
        val startMs = startCal.timeInMillis
        val endMs = startMs + horizonDays * dayMs
        subscriptions.filter { it.isActive && it.amount > 0.0 && it.nextBillingMillis > 0L }.forEach { sub ->
            var cursor = sub.nextBillingMillis
            val stepDays = when (sub.billingCycle) {
                "YEARLY" -> 365L
                "QUARTERLY" -> 90L
                else -> 30L
            }
            var guard = 0
            while (cursor < startMs && guard < 24) {
                cursor += stepDays * dayMs
                guard++
            }
            while (cursor in startMs..endMs && guard < 36) {
                events.add(ForecastEvent(cursor, "${sub.name} (${sub.billingCycle})", -sub.amount, "Subscription"))
                cursor += stepDays * dayMs
                guard++
            }
        }

        val sortedEvents = events.sortedBy { it.dateMillis }
        val eventsByDay = sortedEvents.groupBy { ((it.dateMillis - startMs) / dayMs).toInt().coerceIn(0, horizonDays) }

        var running = startingCash
        var minBal = startingCash
        var minDate = startMs
        val points = mutableListOf(ForecastPoint(0, startMs, startingCash))

        for (d in 1..horizonDays) {
            val dayDelta = eventsByDay[d]?.sumOf { it.delta } ?: 0.0
            running += dayDelta
            val ts = startMs + d * dayMs
            if (running < minBal) {
                minBal = running
                minDate = ts
            }
            points.add(ForecastPoint(d, ts, running))
        }

        val totalIn = sortedEvents.filter { it.delta > 0.0 }.sumOf { it.delta }
        val totalOut = sortedEvents.filter { it.delta < 0.0 }.sumOf { -it.delta }

        return CashflowForecastReport(
            horizonDays = horizonDays,
            startingLiquidCash = startingCash,
            endingProjectedBalance = running,
            lowestProjectedBalance = minBal,
            lowestBalanceDateMillis = minDate,
            totalExpectedInflow = totalIn,
            totalExpectedOutflow = totalOut,
            points = points,
            upcomingEvents = sortedEvents.take(18)
        )
    }

    /**
     * Builds monthly spending calendar heatmap, No-Spend streaks, top merchants, and category spike alerts.
     */
    fun computeMonthlySpendingInsights(
        year: Int,
        month: Int, // 0..11
        transactions: List<TransactionEntity>
    ): MonthlySpendingInsights {
        val monthStartCal = Calendar.getInstance().apply {
            set(year, month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = monthStartCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDayOffset = (monthStartCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        val monthStartMs = monthStartCal.timeInMillis
        val monthEndMs = (monthStartCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis

        val nowCal = Calendar.getInstance()
        val isCurrentMonth = nowCal.get(Calendar.YEAR) == year && nowCal.get(Calendar.MONTH) == month
        val elapsedDays = if (isCurrentMonth) nowCal.get(Calendar.DAY_OF_MONTH) else daysInMonth

        val monthExpenses = transactions.filter {
            it.type == "EXPENSE" && it.dateMillis in monthStartMs until monthEndMs
        }

        val dailyMap = mutableMapOf<Int, Double>()
        val calTmp = Calendar.getInstance()
        monthExpenses.forEach { tx ->
            calTmp.timeInMillis = tx.dateMillis
            val d = calTmp.get(Calendar.DAY_OF_MONTH)
            dailyMap[d] = (dailyMap[d] ?: 0.0) + tx.amount
        }

        var noSpendCount = 0
        var longestStreak = 0
        var runningStreak = 0
        for (d in 1..elapsedDays) {
            if ((dailyMap[d] ?: 0.0) <= 0.0) {
                noSpendCount++
                runningStreak++
                if (runningStreak > longestStreak) longestStreak = runningStreak
            } else {
                runningStreak = 0
            }
        }
        val currentStreak = runningStreak

        val topMerchants = monthExpenses
            .groupBy { it.merchantOrNote.trim().ifBlank { it.category } }
            .map { (m, list) -> m to list.sumOf { it.amount } }
            .sortedByDescending { it.second }
            .take(5)

        // Compare each category against 3-month rolling average
        val prev3StartMs = (monthStartCal.clone() as Calendar).apply { add(Calendar.MONTH, -3) }.timeInMillis
        val prev3Expenses = transactions.filter {
            it.type == "EXPENSE" && it.dateMillis in prev3StartMs until monthStartMs
        }
        val prevAvgByCat = prev3Expenses.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } / 3.0 }
        val curByCat = monthExpenses.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }

        val spikes = curByCat.mapNotNull { (cat, curAmt) ->
            val avg = prevAvgByCat[cat] ?: 0.0
            if (avg >= 500.0 && curAmt > avg * 1.25) {
                val pct = ((curAmt - avg) / avg) * 100.0
                CategorySpikeAlert(cat, curAmt, avg, pct)
            } else null
        }.sortedByDescending { it.increasePercent }.take(3)

        return MonthlySpendingInsights(
            year = year,
            month = month,
            daysInMonth = daysInMonth,
            firstDayOfWeekOffset = firstDayOffset,
            dailySpendMap = dailyMap,
            maxDailySpend = dailyMap.values.maxOrNull() ?: 0.0,
            noSpendDaysCount = noSpendCount,
            longestNoSpendStreak = longestStreak,
            currentNoSpendStreak = currentStreak,
            topMerchants = topMerchants,
            spikeAlerts = spikes
        )
    }

    /**
     * Inflation-Adjusted Retirement & Child Education / Marriage Corpus Calculator.
     */
    fun computeLifeGoalCorpus(
        goalType: String, // EDUCATION or RETIREMENT
        currentCostOrAnnualExpense: Double,
        yearsToGoal: Int,
        inflationPct: Double,
        expectedReturnPct: Double,
        existingSavings: Double,
        annualStepUpPct: Double = 10.0,
        retirementYears: Int = 25
    ): LifeGoalCorpusResult {
        val yrs = yearsToGoal.coerceIn(1, 50)
        val inf = inflationPct.coerceIn(0.0, 20.0) / 100.0
        val ret = expectedReturnPct.coerceIn(1.0, 30.0) / 100.0

        val inflatedAnnualOrCost = currentCostOrAnnualExpense * (1.0 + inf).pow(yrs)
        val targetCorpus = if (goalType == "RETIREMENT") {
            // Post-retirement real return ~ (1+postRet)/(1+inf) - 1, assuming conservative 7.5% post-retirement return
            val postRet = 0.075
            val realR = ((1.0 + postRet) / (1.0 + inf)) - 1.0
            if (kotlin.math.abs(realR) < 0.0005) {
                inflatedAnnualOrCost * retirementYears
            } else {
                inflatedAnnualOrCost * ((1.0 - (1.0 + realR).pow(-retirementYears)) / realR)
            }
        } else {
            inflatedAnnualOrCost
        }

        val existingFv = existingSavings.coerceAtLeast(0.0) * (1.0 + ret).pow(yrs)
        val gap = (targetCorpus - existingFv).coerceAtLeast(0.0)

        val monthlyR = ret / 12.0
        val months = yrs * 12
        val flatFactor = ((1.0 + monthlyR).pow(months) - 1.0) / monthlyR * (1.0 + monthlyR)
        val requiredFlatSip = if (flatFactor > 0.0) gap / flatFactor else 0.0

        // Compute Step-Up SIP factor via unit ₹1/month simulation
        var unitStepUpFv = 0.0
        var monthlyUnit = 1.0
        val step = annualStepUpPct.coerceIn(0.0, 30.0) / 100.0
        for (y in 0 until yrs) {
            for (m in 0 until 12) {
                unitStepUpFv = (unitStepUpFv + monthlyUnit) * (1.0 + monthlyR)
            }
            monthlyUnit *= (1.0 + step)
        }
        val requiredStepUpSip = if (unitStepUpFv > 0.0) gap / unitStepUpFv else requiredFlatSip

        return LifeGoalCorpusResult(
            goalType = goalType,
            yearsToGoal = yrs,
            futureTargetCost = inflatedAnnualOrCost,
            requiredRetirementCorpus = targetCorpus,
            existingCorpusFutureValue = existingFv,
            netGapToFund = gap,
            requiredMonthlySipFlat = requiredFlatSip,
            requiredMonthlySipStepUp = requiredStepUpSip
        )
    }

    fun computeVehicleMileageKmpl(logs: List<MaintenanceLogEntity>, assetName: String): Double? {
        val fuelLogs = logs
            .filter {
                it.assetCategory == "VEHICLE" &&
                    it.assetName.equals(assetName, ignoreCase = true) &&
                    it.serviceType == "FUEL" &&
                    it.odometerKm > 0.0
            }
            .sortedBy { it.odometerKm }
        if (fuelLogs.size < 2) return null
        val distance = fuelLogs.last().odometerKm - fuelLogs.first().odometerKm
        val liters = fuelLogs.drop(1).sumOf { it.fuelLiters }
        return if (distance > 0.0 && liters > 0.0) distance / liters else null
    }

    fun formatShortDay(millis: Long): String =
        SimpleDateFormat("dd MMM", Locale.US).format(Date(millis))
}

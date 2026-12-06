package com.example.domain

import com.example.data.local.BankAccountEntity
import com.example.data.local.CryptoHoldingEntity
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LendingEntryEntity
import com.example.data.local.LoanEntity
import com.example.data.local.TransactionEntity
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

data class HealthPillarScore(
    val title: String,
    val score: Int,
    val maxScore: Int = 20,
    val statusLabel: String,
    val detail: String,
    val isHealthy: Boolean
)

data class FinancialHealthReport(
    val totalScore: Int,
    val gradeLabel: String,
    val monthlySavingsRatePct: Double,
    val emergencyRunwayMonths: Double,
    val debtToAssetPct: Double,
    val creditUtilPct: Double,
    val avgMonthlyExpense: Double,
    val liquidEmergencyFund: Double,
    val pillars: List<HealthPillarScore>
)

data class DebtAccountSim(
    val id: String,
    val name: String,
    val balance: Double,
    val annualRatePct: Double,
    val minMonthlyPayment: Double
)

data class DebtPayoffStrategyResult(
    val strategyName: String,
    val monthsToDebtFree: Int,
    val totalInterestPaid: Double,
    val monthsSaved: Int,
    val interestSaved: Double,
    val payoffOrder: List<String>
)

data class DebtPayoffComparison(
    val totalDebt: Double,
    val totalMinEmi: Double,
    val baselineMonths: Int,
    val baselineInterest: Double,
    val avalanche: DebtPayoffStrategyResult,
    val snowball: DebtPayoffStrategyResult,
    val recommendedStrategy: String,
    val avalancheExtraSavings: Double
)

object HealthAndDebtPlanner {

    /**
     * Computes a 0-100 Financial Health Score across 5 real personal-finance pillars.
     */
    fun computeFinancialHealthReport(
        bankAccounts: List<BankAccountEntity>,
        transactions: List<TransactionEntity>,
        investments: List<InvestmentEntity>,
        cryptoHoldings: List<CryptoHoldingEntity>,
        loans: List<LoanEntity>,
        lendingEntries: List<LendingEntryEntity>,
        insurancePolicies: List<InsurancePolicyEntity>
    ): FinancialHealthReport {
        val audit = FinanceCalculators.computeWealthAuditSummary(
            bankAccounts = bankAccounts,
            investments = investments,
            cryptoHoldings = cryptoHoldings,
            loans = loans,
            lendingEntries = lendingEntries,
            insurancePolicies = insurancePolicies
        )

        // Average monthly income & expense over the last 3 active months (or current month)
        val cal = Calendar.getInstance()
        val threeMonthsAgo = Calendar.getInstance().apply {
            add(Calendar.MONTH, -3)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis

        val recentTxs = transactions.filter { it.dateMillis >= threeMonthsAgo }
        val activeMonthKeys = recentTxs.map {
            val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}"
        }.distinct()
        val monthDivisor = activeMonthKeys.size.coerceAtLeast(1).toDouble()

        val recentIncome = recentTxs.filter { it.type == "INCOME" }.sumOf { it.amount }
        val recentExpense = recentTxs.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val avgMonthlyIncome = recentIncome / monthDivisor
        val avgMonthlyExpense = recentExpense / monthDivisor

        // 1. Monthly Savings Rate (Target >= 20% = 20 pts)
        val savingsRatePct = if (avgMonthlyIncome > 0.0) {
            ((avgMonthlyIncome - avgMonthlyExpense) / avgMonthlyIncome) * 100.0
        } else 0.0
        val savingsScore = when {
            avgMonthlyIncome <= 0.0 && avgMonthlyExpense <= 0.0 -> 12
            savingsRatePct >= 30.0 -> 20
            savingsRatePct >= 20.0 -> 17
            savingsRatePct >= 10.0 -> 12
            savingsRatePct > 0.0 -> 7
            else -> 2
        }
        val savingsPillar = HealthPillarScore(
            title = "Monthly Savings Rate",
            score = savingsScore,
            statusLabel = if (avgMonthlyIncome <= 0.0) "No Income Logged" else "${"%.0f".format(savingsRatePct)}%",
            detail = if (avgMonthlyIncome > 0.0) {
                "Avg Income ${FinanceCalculators.compactInr(avgMonthlyIncome)} vs Spend ${FinanceCalculators.compactInr(avgMonthlyExpense)}"
            } else {
                "Log monthly income & expenses to calculate exact savings rate"
            },
            isHealthy = savingsRatePct >= 20.0
        )

        // 2. Emergency Fund Runway (Liquid Banks + Cash vs Avg Monthly Expense; Target >= 6 months)
        val liquidCash = audit.cashAndBanks
        val runwayMonths = if (avgMonthlyExpense > 0.0) {
            (liquidCash / avgMonthlyExpense).coerceAtMost(99.0)
        } else if (liquidCash > 0.0) {
            12.0
        } else 0.0

        val runwayScore = when {
            runwayMonths >= 6.0 -> 20
            runwayMonths >= 4.0 -> 15
            runwayMonths >= 2.0 -> 10
            runwayMonths >= 1.0 -> 5
            else -> 2
        }
        val runwayPillar = HealthPillarScore(
            title = "Emergency Runway",
            score = runwayScore,
            statusLabel = if (avgMonthlyExpense <= 0.0 && liquidCash <= 0.0) "0 mo" else "${"%.1f".format(runwayMonths)} mo",
            detail = "Liquid cash ${FinanceCalculators.compactInr(liquidCash)} (target 6+ months of expenses)",
            isHealthy = runwayMonths >= 6.0
        )

        // 3. Debt-to-Asset Ratio (Target <= 20% = 20 pts)
        val debtToAssetPct = when {
            audit.totalLiabilities <= 0.0 -> 0.0
            audit.totalAssets <= 0.0 -> 100.0
            else -> (audit.totalLiabilities / audit.totalAssets) * 100.0
        }
        val debtScore = when {
            audit.totalLiabilities <= 0.0 -> 20
            debtToAssetPct <= 20.0 -> 18
            debtToAssetPct <= 40.0 -> 13
            debtToAssetPct <= 65.0 -> 8
            else -> 3
        }
        val debtPillar = HealthPillarScore(
            title = "Debt-to-Asset Ratio",
            score = debtScore,
            statusLabel = if (audit.totalLiabilities <= 0.0) "Debt Free" else "${"%.0f".format(debtToAssetPct)}%",
            detail = "Liabilities ${FinanceCalculators.compactInr(audit.totalLiabilities)} vs Assets ${FinanceCalculators.compactInr(audit.totalAssets)}",
            isHealthy = debtToAssetPct <= 20.0
        )

        // 4. Credit Card Utilization (Target <= 30% = 20 pts)
        val creditCards = bankAccounts.filter { it.accountType == "CREDIT_CARD" }
        val totalCcLimit = creditCards.sumOf { it.creditLimit.coerceAtLeast(0.0) }
        val totalCcUsed = creditCards.sumOf { it.balance.coerceAtLeast(0.0) }
        val creditUtilPct = if (totalCcLimit > 0.0) (totalCcUsed / totalCcLimit) * 100.0 else 0.0
        val creditScore = when {
            creditCards.isEmpty() || totalCcUsed <= 0.0 -> 20
            totalCcLimit <= 0.0 -> 12
            creditUtilPct <= 30.0 -> 20
            creditUtilPct <= 50.0 -> 13
            creditUtilPct <= 75.0 -> 7
            else -> 2
        }
        val creditPillar = HealthPillarScore(
            title = "Credit Utilization",
            score = creditScore,
            statusLabel = if (creditCards.isEmpty()) "No Cards" else "${"%.0f".format(creditUtilPct)}%",
            detail = if (creditCards.isEmpty()) {
                "No credit card debt tracked"
            } else {
                "Used ${FinanceCalculators.compactInr(totalCcUsed)} of ${FinanceCalculators.compactInr(totalCcLimit)} (keep ≤30%)"
            },
            isHealthy = creditUtilPct <= 30.0
        )

        // 5. Protection & Nominee Coverage (Health + Term Insurance + Nominee Audit %)
        val hasHealth = insurancePolicies.any { it.policyType == "HEALTH" }
        val hasTerm = insurancePolicies.any { it.policyType == "TERM_LIFE" }
        val nomPct = audit.nomineeCoveragePercent
        val protScore = (if (hasHealth) 6 else 0) +
            (if (hasTerm) 6 else 0) +
            ((nomPct / 100.0) * 8.0).roundToInt()
        val protectionPillar = HealthPillarScore(
            title = "Insurance & Nominees",
            score = protScore.coerceIn(0, 20),
            statusLabel = "$nomPct% Nominees",
            detail = buildString {
                append(if (hasHealth) "Health ✓" else "No Health Ins")
                append(" • ")
                append(if (hasTerm) "Term ✓" else "No Term Ins")
                append(" • Nominees ${audit.nomineeCoveredCount}/${audit.totalNomineeTrackable}")
            },
            isHealthy = hasHealth && nomPct >= 80
        )

        val pillars = listOf(savingsPillar, runwayPillar, debtPillar, creditPillar, protectionPillar)
        val totalScore = pillars.sumOf { it.score }.coerceIn(0, 100)
        val grade = when {
            totalScore >= 85 -> "Excellent"
            totalScore >= 70 -> "Strong"
            totalScore >= 50 -> "Fair"
            else -> "Needs Attention"
        }

        // Prevent unused warning on cal
        cal.timeInMillis

        return FinancialHealthReport(
            totalScore = totalScore,
            gradeLabel = grade,
            monthlySavingsRatePct = savingsRatePct,
            emergencyRunwayMonths = runwayMonths,
            debtToAssetPct = debtToAssetPct,
            creditUtilPct = creditUtilPct,
            avgMonthlyExpense = avgMonthlyExpense,
            liquidEmergencyFund = liquidCash,
            pillars = pillars
        )
    }

    /**
     * Converts active Loans + Credit Cards into unified simulation accounts and compares
     * Baseline vs Avalanche (highest rate first) vs Snowball (smallest balance first).
     */
    fun simulateDebtPayoff(
        loans: List<LoanEntity>,
        creditCards: List<BankAccountEntity>,
        extraMonthlyPayment: Double,
        lumpSumPrepayment: Double
    ): DebtPayoffComparison? {
        val accounts = buildList {
            loans.filter { it.outstandingPrincipal > 0.0 }.forEach { l ->
                val rate = l.interestRate.coerceAtLeast(0.0)
                val fallbackEmi = FinanceCalculators.calculateEmi(
                    l.outstandingPrincipal,
                    rate,
                    (l.tenureMonths - l.paidInstallments).coerceIn(6, 360)
                ).first
                val emi = if (l.emiAmount > 0.0) l.emiAmount else fallbackEmi
                val safeMin = maxOf(emi, l.outstandingPrincipal * (rate / 1200.0) + 100.0)
                add(
                    DebtAccountSim(
                        id = "loan_${l.id}",
                        name = l.loanTitle.ifBlank { "${l.lenderName} ${l.loanType}" },
                        balance = l.outstandingPrincipal,
                        annualRatePct = rate,
                        minMonthlyPayment = safeMin
                    )
                )
            }
            creditCards.filter { it.accountType == "CREDIT_CARD" && it.balance > 0.0 }.forEach { cc ->
                // Standard Indian credit card revolving APR ~ 36% p.a., min due 5%
                val minDue = maxOf(cc.balance * 0.05, 500.0).coerceAtMost(cc.balance)
                add(
                    DebtAccountSim(
                        id = "cc_${cc.id}",
                        name = "${cc.accountLabel} (Card)",
                        balance = cc.balance,
                        annualRatePct = 36.0,
                        minMonthlyPayment = maxOf(minDue, cc.balance * (36.0 / 1200.0) + 100.0)
                    )
                )
            }
        }
        if (accounts.isEmpty()) return null

        val baseline = runPayoffSimulation(accounts, 0.0, 0.0, avalanche = true)
        val avalanche = runPayoffSimulation(accounts, extraMonthlyPayment.coerceAtLeast(0.0), lumpSumPrepayment.coerceAtLeast(0.0), avalanche = true)
        val snowball = runPayoffSimulation(accounts, extraMonthlyPayment.coerceAtLeast(0.0), lumpSumPrepayment.coerceAtLeast(0.0), avalanche = false)

        val avRes = DebtPayoffStrategyResult(
            strategyName = "Avalanche (Highest Rate)",
            monthsToDebtFree = avalanche.first,
            totalInterestPaid = avalanche.second,
            monthsSaved = (baseline.first - avalanche.first).coerceAtLeast(0),
            interestSaved = (baseline.second - avalanche.second).coerceAtLeast(0.0),
            payoffOrder = avalanche.third
        )
        val snRes = DebtPayoffStrategyResult(
            strategyName = "Snowball (Smallest First)",
            monthsToDebtFree = snowball.first,
            totalInterestPaid = snowball.second,
            monthsSaved = (baseline.first - snowball.first).coerceAtLeast(0),
            interestSaved = (baseline.second - snowball.second).coerceAtLeast(0.0),
            payoffOrder = snowball.third
        )

        val diff = (snRes.totalInterestPaid - avRes.totalInterestPaid)
        val rec = if (avRes.totalInterestPaid <= snRes.totalInterestPaid) "Avalanche" else "Snowball"

        return DebtPayoffComparison(
            totalDebt = accounts.sumOf { it.balance },
            totalMinEmi = accounts.sumOf { it.minMonthlyPayment },
            baselineMonths = baseline.first,
            baselineInterest = baseline.second,
            avalanche = avRes,
            snowball = snRes,
            recommendedStrategy = rec,
            avalancheExtraSavings = abs(diff)
        )
    }

    private data class SimAccountMutable(
        val name: String,
        var balance: Double,
        val monthlyRate: Double,
        val minPayment: Double,
        val annualRate: Double
    )

    private fun runPayoffSimulation(
        source: List<DebtAccountSim>,
        extraMonthly: Double,
        lumpSum: Double,
        avalanche: Boolean
    ): Triple<Int, Double, List<String>> {
        val list = source.map {
            SimAccountMutable(
                name = it.name,
                balance = it.balance,
                monthlyRate = (it.annualRatePct / 100.0) / 12.0,
                minPayment = it.minMonthlyPayment,
                annualRate = it.annualRatePct
            )
        }.toMutableList()

        val ordered = {
            if (avalanche) {
                list.filter { it.balance > 0.01 }.sortedByDescending { it.annualRate }
            } else {
                list.filter { it.balance > 0.01 }.sortedBy { it.balance }
            }
        }

        val paidOrder = mutableListOf<String>()
        // Apply Day-1 lump-sum prepayment according to chosen strategy
        var remLump = lumpSum
        if (remLump > 0.0) {
            for (acc in ordered()) {
                if (remLump <= 0.01) break
                val pay = minOf(acc.balance, remLump)
                acc.balance -= pay
                remLump -= pay
                if (acc.balance <= 0.01 && acc.name !in paidOrder) {
                    acc.balance = 0.0
                    paidOrder += acc.name
                }
            }
        }

        val totalMonthlyBudget = source.sumOf { it.minMonthlyPayment } + extraMonthly
        var months = 0
        var totalInterest = 0.0

        while (list.any { it.balance > 0.01 } && months < 360) {
            months++
            // 1. Accrue monthly interest
            list.filter { it.balance > 0.01 }.forEach { acc ->
                val interest = acc.balance * acc.monthlyRate
                acc.balance += interest
                totalInterest += interest
            }

            // 2. Pay minimums first
            var remainingBudget = totalMonthlyBudget
            list.filter { it.balance > 0.01 }.forEach { acc ->
                val pay = minOf(acc.balance, acc.minPayment, remainingBudget)
                acc.balance -= pay
                remainingBudget -= pay
                if (acc.balance <= 0.01 && acc.name !in paidOrder) {
                    acc.balance = 0.0
                    paidOrder += acc.name
                }
            }

            // 3. Rollover freed EMIs + extra monthly payment into priority target
            if (remainingBudget > 0.01) {
                for (acc in ordered()) {
                    if (remainingBudget <= 0.01) break
                    val pay = minOf(acc.balance, remainingBudget)
                    acc.balance -= pay
                    remainingBudget -= pay
                    if (acc.balance <= 0.01 && acc.name !in paidOrder) {
                        acc.balance = 0.0
                        paidOrder += acc.name
                    }
                }
            }
        }

        list.filter { it.name !in paidOrder }.forEach { paidOrder += it.name }
        return Triple(months, totalInterest, paidOrder)
    }
}

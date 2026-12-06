package com.example.domain

import com.example.data.local.*
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class MemberSpendStatus(
    val memberName: String,
    val spent: Double,
    val monthlyLimit: Double,
    val txCount: Int,
    val householdSharePercent: Double
) {
    val remaining: Double get() = if (monthlyLimit > 0.0) monthlyLimit - spent else 0.0
    val progress: Float
        get() = if (monthlyLimit > 0.0) (spent / monthlyLimit).toFloat().coerceIn(0f, 1f) else 0f
    val isOverLimit: Boolean get() = monthlyLimit > 0.0 && spent > monthlyLimit
    val isNearLimit: Boolean get() = monthlyLimit > 0.0 && !isOverLimit && spent >= monthlyLimit * 0.8
}

data class UtilityMonthSummary(
    val service: UtilityServiceEntity,
    val monthKey: String,
    val daysInMonth: Int,
    val presentDays: Int,
    val absentDays: Int,
    val unmarkedDays: Int,
    val totalQuantity: Double,
    val calculatedBill: Double,
    val dayQuantities: Map<Int, Double> // dayOfMonth (1..31) -> quantity (0.0 = absent, >0 = delivered)
)

data class TagSpendSummary(
    val tag: String,
    val totalAmount: Double,
    val txCount: Int,
    val pendingReimbursementAmount: Double
)

data class ReimbursementSummary(
    val pendingCount: Int,
    val pendingAmount: Double,
    val reimbursedCount: Int,
    val reimbursedAmount: Double,
    val tagBreakdown: List<TagSpendSummary>
)

data class SinkingFundPlanItem(
    val fund: SinkingFundEntity,
    val remainingAmount: Double,
    val monthsRemaining: Int,
    val requiredMonthlySave: Double,
    val progress: Float
)

data class SinkingFundSummary(
    val items: List<SinkingFundPlanItem>,
    val totalTarget: Double,
    val totalSaved: Double,
    val totalMonthlyNeeded: Double
)

data class EmergencyRunwayResult(
    val liquidCash: Double,
    val avgMonthlyExpense: Double,
    val runwayMonths: Double,
    val sixMonthTarget: Double,
    val gapToSixMonths: Double,
    val statusLabel: String // CRITICAL, BUILDING, STRONG
)

data class DebtItemSummary(
    val id: String,
    val name: String,
    val balance: Double,
    val annualRate: Double,
    val minMonthlyPayment: Double,
    val payoffMonth: Int
)

data class DebtStrategyResult(
    val strategyName: String,
    val monthsToDebtFree: Int,
    val totalInterestPaid: Double,
    val interestSavedVsMin: Double,
    val monthsSavedVsMin: Int,
    val orderedPayoff: List<DebtItemSummary>
)

data class HouseholdDebtPayoffComparison(
    val totalDebt: Double,
    val totalMinEmi: Double,
    val baselineMonths: Int,
    val baselineInterest: Double,
    val snowball: DebtStrategyResult,
    val avalanche: DebtStrategyResult
)

object HouseholdPlanningEngine {

    private val hashtagRegex = Regex("#[A-Za-z0-9_]+")

    fun resolveVisibleExpenseCategories(customCategories: List<CustomCategoryEntity>): List<String> {
        val hiddenLower = customCategories.filter { it.isHidden }.map { it.name.lowercase() }.toSet()
        val result = mutableListOf<String>()
        FinanceCalculators.expenseCategories.forEach { base ->
            if (base.lowercase() !in hiddenLower) result.add(base)
        }
        customCategories
            .filter { !it.isHidden }
            .sortedWith(compareBy<CustomCategoryEntity> { it.sortOrder }.thenBy { it.name.lowercase() })
            .forEach { custom ->
                if (result.none { it.equals(custom.name, ignoreCase = true) }) {
                    result.add(custom.name)
                }
            }
        return if (result.isEmpty()) listOf("General") else result
    }

    fun findPotentialDuplicates(
        transactions: List<TransactionEntity>,
        amount: Double,
        category: String,
        dateMillis: Long,
        excludeId: Long = 0L
    ): List<TransactionEntity> {
        if (amount <= 0.0) return emptyList()
        val windowMs = 24L * 3600L * 1000L
        return transactions.filter { tx ->
            tx.id != excludeId &&
                tx.type == "EXPENSE" &&
                abs(tx.amount - amount) < 0.01 &&
                tx.category.equals(category.trim(), ignoreCase = true) &&
                abs(tx.dateMillis - dateMillis) <= windowMs
        }.sortedByDescending { it.dateMillis }
    }

    fun computeMemberSpendBreakdown(
        transactions: List<TransactionEntity>,
        limits: List<MemberSpendLimitEntity>,
        familyMembers: List<String>,
        year: Int,
        monthZeroBased: Int
    ): List<MemberSpendStatus> {
        val monthExpenses = transactions.filter { tx ->
            if (tx.type != "EXPENSE") return@filter false
            val cal = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
            cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == monthZeroBased
        }
        val totalHousehold = monthExpenses.sumOf { it.amount }.coerceAtLeast(0.0)
        val limitMap = limits.associate { it.memberName.lowercase() to it.monthlyLimit }

        val memberNames = linkedSetOf<String>()
        familyMembers.filter { !it.equals("All", ignoreCase = true) }.forEach { memberNames.add(it) }
        monthExpenses.map { it.familyMember.ifBlank { "Self" } }.forEach { name ->
            if (memberNames.none { it.equals(name, ignoreCase = true) }) memberNames.add(name)
        }
        limits.forEach { lim ->
            if (memberNames.none { it.equals(lim.memberName, ignoreCase = true) }) memberNames.add(lim.memberName)
        }

        return memberNames.map { member ->
            val memberTxs = monthExpenses.filter { it.familyMember.equals(member, ignoreCase = true) }
            val spent = memberTxs.sumOf { it.amount }
            val lim = limitMap[member.lowercase()] ?: 0.0
            val share = if (totalHousehold > 0.0) (spent / totalHousehold) * 100.0 else 0.0
            MemberSpendStatus(
                memberName = member,
                spent = spent,
                monthlyLimit = lim,
                txCount = memberTxs.size,
                householdSharePercent = share
            )
        }.sortedWith(compareByDescending<MemberSpendStatus> { it.spent }.thenByDescending { it.monthlyLimit })
    }

    fun formatMonthKey(year: Int, monthOneBased: Int): String =
        "%04d-%02d".format(year, monthOneBased.coerceIn(1, 12))

    fun formatDateKey(year: Int, monthOneBased: Int, day: Int): String =
        "%04d-%02d-%02d".format(year, monthOneBased.coerceIn(1, 12), day.coerceIn(1, 31))

    fun computeUtilityMonthBill(
        service: UtilityServiceEntity,
        allAttendance: List<UtilityAttendanceEntity>,
        year: Int,
        monthOneBased: Int
    ): UtilityMonthSummary {
        val monthKey = formatMonthKey(year, monthOneBased)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (monthOneBased - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val entries = allAttendance.filter { it.serviceId == service.id && it.monthKey == monthKey }
        val dayMap = mutableMapOf<Int, Double>()
        entries.forEach { e ->
            val day = e.dateKey.takeLast(2).toIntOrNull()
            if (day != null && day in 1..daysInMonth) {
                dayMap[day] = e.quantity
            }
        }
        val presentDays = dayMap.values.count { it > 0.0 }
        val absentDays = dayMap.values.count { it <= 0.0 }
        val unmarkedDays = (daysInMonth - dayMap.size).coerceAtLeast(0)
        val totalQty = dayMap.values.filter { it > 0.0 }.sum()

        val bill = if (service.serviceType == "MONTHLY_FIXED") {
            val perDay = if (daysInMonth > 0) service.monthlyRate / daysInMonth else 0.0
            val payableDays = (daysInMonth - absentDays).coerceAtLeast(0)
            perDay * payableDays
        } else {
            totalQty * service.ratePerUnit
        }

        return UtilityMonthSummary(
            service = service,
            monthKey = monthKey,
            daysInMonth = daysInMonth,
            presentDays = presentDays,
            absentDays = absentDays,
            unmarkedDays = unmarkedDays,
            totalQuantity = totalQty,
            calculatedBill = bill.coerceAtLeast(0.0),
            dayQuantities = dayMap
        )
    }

    fun extractHashtags(tags: String, note: String = ""): List<String> {
        val combined = "$tags $note"
        val found = linkedSetOf<String>()
        hashtagRegex.findAll(combined).forEach { m ->
            found.add(m.value)
        }
        // Also support plain comma/space-separated words typed in the tags box without '#'
        tags.split(",", " ").map { it.trim() }.filter { it.isNotBlank() }.forEach { raw ->
            val normalized = if (raw.startsWith("#")) raw else "#$raw"
            if (normalized.length > 1) found.add(normalized)
        }
        return found.toList()
    }

    fun normalizeTagsInput(raw: String): String {
        if (raw.isBlank()) return ""
        return extractHashtags(raw, "").joinToString(" ")
    }

    fun computeReimbursementSummary(transactions: List<TransactionEntity>): ReimbursementSummary {
        val expenses = transactions.filter { it.type == "EXPENSE" }
        val pending = expenses.filter { it.reimbursementStatus == "PENDING" }
        val reimbursed = expenses.filter { it.reimbursementStatus == "REIMBURSED" }

        val tagTotals = mutableMapOf<String, Double>()
        val tagCounts = mutableMapOf<String, Int>()
        val tagPending = mutableMapOf<String, Double>()
        val canonicalName = mutableMapOf<String, String>()

        expenses.forEach { tx ->
            val tags = extractHashtags(tx.tags, tx.merchantOrNote)
            tags.forEach { tag ->
                val key = tag.lowercase()
                canonicalName.putIfAbsent(key, tag)
                tagTotals[key] = (tagTotals[key] ?: 0.0) + tx.amount
                tagCounts[key] = (tagCounts[key] ?: 0) + 1
                if (tx.reimbursementStatus == "PENDING") {
                    tagPending[key] = (tagPending[key] ?: 0.0) + tx.amount
                }
            }
        }

        val breakdown = tagTotals.entries.map { (key, amt) ->
            TagSpendSummary(
                tag = canonicalName[key] ?: key,
                totalAmount = amt,
                txCount = tagCounts[key] ?: 0,
                pendingReimbursementAmount = tagPending[key] ?: 0.0
            )
        }.sortedByDescending { it.totalAmount }

        return ReimbursementSummary(
            pendingCount = pending.size,
            pendingAmount = pending.sumOf { it.amount },
            reimbursedCount = reimbursed.size,
            reimbursedAmount = reimbursed.sumOf { it.amount },
            tagBreakdown = breakdown
        )
    }

    fun computeSinkingFundPlan(funds: List<SinkingFundEntity>): SinkingFundSummary {
        val nowCal = Calendar.getInstance()
        val nowYm = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH) // 0-based month

        val items = funds.map { fund ->
            val remaining = (fund.targetAmount - fund.savedAmount).coerceAtLeast(0.0)
            val monthsLeft = run {
                val parts = fund.targetMonthYear.split("-")
                val yr = parts.getOrNull(0)?.toIntOrNull()
                val mo = parts.getOrNull(1)?.toIntOrNull()
                if (yr != null && mo != null && mo in 1..12) {
                    val targetYm = yr * 12 + (mo - 1)
                    (targetYm - nowYm).coerceAtLeast(1)
                } else {
                    6
                }
            }
            val monthlyNeeded = if (remaining > 0.0) remaining / monthsLeft else 0.0
            val progress = if (fund.targetAmount > 0.0) {
                (fund.savedAmount / fund.targetAmount).toFloat().coerceIn(0f, 1f)
            } else 0f
            SinkingFundPlanItem(
                fund = fund,
                remainingAmount = remaining,
                monthsRemaining = monthsLeft,
                requiredMonthlySave = monthlyNeeded,
                progress = progress
            )
        }

        return SinkingFundSummary(
            items = items,
            totalTarget = funds.sumOf { it.targetAmount },
            totalSaved = funds.sumOf { it.savedAmount },
            totalMonthlyNeeded = items.sumOf { it.requiredMonthlySave }
        )
    }

    fun computeEmergencyRunway(
        bankAccounts: List<BankAccountEntity>,
        investments: List<InvestmentEntity>,
        transactions: List<TransactionEntity>
    ): EmergencyRunwayResult {
        val liquidAccounts = bankAccounts
            .filter { it.accountType != "CREDIT_CARD" }
            .sumOf { it.balance.coerceAtLeast(0.0) }
        val liquidFds = investments
            .filter { it.assetClass == "FD" || it.assetClass == "RD" }
            .sumOf { (if (it.currentValue > 0.0) it.currentValue else it.investedAmount).coerceAtLeast(0.0) }
        val liquidCash = liquidAccounts + liquidFds

        val cutoff90 = System.currentTimeMillis() - 90L * 24L * 3600L * 1000L
        val recentExpenses = transactions.filter { it.type == "EXPENSE" && it.dateMillis >= cutoff90 }
        val monthsObserved = recentExpenses.map {
            val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}"
        }.distinct().size.coerceAtLeast(1)
        val avgMonthly = if (recentExpenses.isNotEmpty()) {
            recentExpenses.sumOf { it.amount } / monthsObserved.toDouble()
        } else {
            val allExp = transactions.filter { it.type == "EXPENSE" }
            if (allExp.isNotEmpty()) allExp.sumOf { it.amount } / 1.0 else 0.0
        }

        val runway = if (avgMonthly > 0.0) (liquidCash / avgMonthly).coerceAtMost(99.9) else if (liquidCash > 0.0) 24.0 else 0.0
        val sixTarget = avgMonthly * 6.0
        val gap = (sixTarget - liquidCash).coerceAtLeast(0.0)
        val status = when {
            avgMonthly <= 0.0 && liquidCash <= 0.0 -> "BUILDING"
            runway >= 6.0 -> "STRONG"
            runway >= 3.0 -> "BUILDING"
            else -> "CRITICAL"
        }
        return EmergencyRunwayResult(
            liquidCash = liquidCash,
            avgMonthlyExpense = avgMonthly,
            runwayMonths = runway,
            sixMonthTarget = sixTarget,
            gapToSixMonths = gap,
            statusLabel = status
        )
    }

    private data class SimDebt(
        val id: String,
        val name: String,
        var balance: Double,
        val annualRate: Double,
        val minPayment: Double,
        var payoffMonth: Int = 0
    )

    fun simulateDebtPayoff(
        loans: List<LoanEntity>,
        creditCards: List<BankAccountEntity>,
        extraMonthlyPayment: Double
    ): HouseholdDebtPayoffComparison {
        val rawDebts = buildList {
            loans.filter { it.outstandingPrincipal > 1.0 }.forEach { l ->
                val minPay = if (l.emiAmount > 0.0) l.emiAmount else max(1000.0, l.outstandingPrincipal * 0.02)
                add(
                    SimDebt(
                        id = "L_${l.id}",
                        name = l.loanTitle.ifBlank { "${l.lenderName} ${l.loanType}" },
                        balance = l.outstandingPrincipal,
                        annualRate = l.interestRate.coerceIn(0.0, 48.0),
                        minPayment = minPay
                    )
                )
            }
            creditCards.filter { it.accountType == "CREDIT_CARD" && it.balance > 1.0 }.forEach { cc ->
                val minPay = max(500.0, cc.balance * 0.05)
                add(
                    SimDebt(
                        id = "CC_${cc.id}",
                        name = "${cc.bankName} ${cc.accountLabel}".trim(),
                        balance = cc.balance,
                        annualRate = 36.0, // standard Indian CC APR
                        minPayment = minPay
                    )
                )
            }
        }

        val totalDebt = rawDebts.sumOf { it.balance }
        val totalMin = rawDebts.sumOf { it.minPayment }

        if (rawDebts.isEmpty()) {
            val emptyRes = DebtStrategyResult("None", 0, 0.0, 0.0, 0, emptyList())
            return HouseholdDebtPayoffComparison(0.0, 0.0, 0, 0.0, emptyRes, emptyRes)
        }

        fun runSim(extra: Double, sortByAvalanche: Boolean, label: String): Triple<Int, Double, List<DebtItemSummary>> {
            val debts = rawDebts.map { it.copy() }
            var month = 0
            var totalInterest = 0.0
            val maxMonths = 360

            while (debts.any { it.balance > 0.5 } && month < maxMonths) {
                month++
                // 1. Accrue monthly interest
                debts.filter { it.balance > 0.5 }.forEach { d ->
                    val interest = d.balance * (d.annualRate / 1200.0)
                    d.balance += interest
                    totalInterest += interest
                }
                // 2. Pay minimums on all active debts; freed-up minimums roll into extra snowball pool
                var pool = extra.coerceAtLeast(0.0)
                debts.forEach { d ->
                    if (d.balance <= 0.5) {
                        pool += d.minPayment // Roll closed debt's EMI into next debt!
                    } else {
                        val pay = min(d.balance, d.minPayment)
                        d.balance -= pay
                        if (d.balance <= 0.5) {
                            pool += (d.minPayment - pay)
                            d.balance = 0.0
                            if (d.payoffMonth == 0) d.payoffMonth = month
                        }
                    }
                }
                // 3. Apply extra pool to target debt according to strategy
                val ordered = if (sortByAvalanche) {
                    debts.filter { it.balance > 0.5 }.sortedWith(compareByDescending<SimDebt> { it.annualRate }.thenBy { it.balance })
                } else {
                    debts.filter { it.balance > 0.5 }.sortedWith(compareBy<SimDebt> { it.balance }.thenByDescending { it.annualRate })
                }
                for (target in ordered) {
                    if (pool <= 0.01) break
                    val pay = min(target.balance, pool)
                    target.balance -= pay
                    pool -= pay
                    if (target.balance <= 0.5) {
                        target.balance = 0.0
                        if (target.payoffMonth == 0) target.payoffMonth = month
                    }
                }
            }

            val summaries = rawDebts.mapIndexed { idx, orig ->
                val sim = debts[idx]
                DebtItemSummary(
                    id = orig.id,
                    name = orig.name,
                    balance = orig.balance,
                    annualRate = orig.annualRate,
                    minMonthlyPayment = orig.minPayment,
                    payoffMonth = if (sim.payoffMonth > 0) sim.payoffMonth else month
                )
            }.sortedBy { it.payoffMonth }

            return Triple(month, totalInterest, summaries)
        }

        val (baseMonths, baseInterest, _) = runSim(0.0, sortByAvalanche = false, label = "Baseline")
        val (snowMonths, snowInterest, snowOrder) = runSim(extraMonthlyPayment, sortByAvalanche = false, label = "Snowball")
        val (avaMonths, avaInterest, avaOrder) = runSim(extraMonthlyPayment, sortByAvalanche = true, label = "Avalanche")

        return HouseholdDebtPayoffComparison(
            totalDebt = totalDebt,
            totalMinEmi = totalMin,
            baselineMonths = baseMonths,
            baselineInterest = baseInterest,
            snowball = DebtStrategyResult(
                strategyName = "Debt Snowball (Smallest First)",
                monthsToDebtFree = snowMonths,
                totalInterestPaid = snowInterest,
                interestSavedVsMin = (baseInterest - snowInterest).coerceAtLeast(0.0),
                monthsSavedVsMin = (baseMonths - snowMonths).coerceAtLeast(0),
                orderedPayoff = snowOrder
            ),
            avalanche = DebtStrategyResult(
                strategyName = "Debt Avalanche (Highest Rate First)",
                monthsToDebtFree = avaMonths,
                totalInterestPaid = avaInterest,
                interestSavedVsMin = (baseInterest - avaInterest).coerceAtLeast(0.0),
                monthsSavedVsMin = (baseMonths - avaMonths).coerceAtLeast(0),
                orderedPayoff = avaOrder
            )
        )
    }
}

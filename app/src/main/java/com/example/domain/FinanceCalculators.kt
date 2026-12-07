package com.example.domain

import com.example.data.local.BankAccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CryptoHoldingEntity
import com.example.data.local.DaArrearEntity
import com.example.data.local.FinancialGoalEntity
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LendingEntryEntity
import com.example.data.local.LoanEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.SalaryEntryEntity
import com.example.data.local.TransactionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

data class BankPreset(
    val code: String,
    val name: String,
    val shortLabel: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val defaultSlabsSpec: String
)

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val name: String
) {
    val displayLabel: String get() = "$code - $name"
}

data class InterestSlab(
    val maxAmount: Double?, // null means infinity (Above previous threshold)
    val ratePercent: Double
)

data class ProgressiveInterestResult(
    val annualInterest: Double,
    val monthlyInterest: Double,
    val dailyAccrual: Double,
    val effectiveRatePercent: Double,
    val slabBreakdown: List<Triple<String, Double, Double>>, // (label, slabBalance, slabAnnualInterest)
    val isLowYieldIdleAlert: Boolean
)

data class RdMaturityResult(
    val totalMonths: Int,
    val completedInstallments: Int,
    val totalTargetDeposit: Double,
    val depositedSoFar: Double,
    val maturityValue: Double,
    val currentAccruedValue: Double
) {
    val totalInterestAtMaturity: Double get() = (maturityValue - totalTargetDeposit).coerceAtLeast(0.0)
    val accruedInterestSoFar: Double get() = (currentAccruedValue - depositedSoFar).coerceAtLeast(0.0)
}

enum class BudgetStatus { SAFE, WARNING, OVER }

data class CategoryBudgetItem(
    val budgetId: Long,
    val category: String,
    val limit: Double,
    val spent: Double,
    val txCount: Int
) {
    val remaining: Double get() = limit - spent
    val percentUsed: Double get() = if (limit > 0.0) (spent / limit) * 100.0 else 0.0
    val progressRatio: Float get() = if (limit > 0.0) (spent / limit).toFloat().coerceIn(0f, 1f) else 0f
    val status: BudgetStatus
        get() = when {
            limit <= 0.0 -> BudgetStatus.SAFE
            spent >= limit -> BudgetStatus.OVER
            spent / limit >= 0.75 -> BudgetStatus.WARNING
            else -> BudgetStatus.SAFE
        }
}

data class DailyPacePoint(
    val dayOfMonth: Int,
    val cumulativeSpent: Double?, // null for future days in current month
    val idealPace: Double
)

data class MonthlyBudgetSnapshot(
    val year: Int,
    val month: Int, // 0..11
    val daysInMonth: Int,
    val elapsedDays: Int,
    val remainingDays: Int,
    val totalSpent: Double,
    val overallBudgetId: Long?,
    val explicitOverallLimit: Double?,
    val sumOfCategoryLimits: Double,
    val effectiveOverallLimit: Double,
    val overallStatus: BudgetStatus,
    val safeDailyAllowance: Double,
    val projectedMonthEndSpend: Double,
    val categoryItems: List<CategoryBudgetItem>,
    val unbudgetedCategories: List<Pair<String, Double>>,
    val dailyPacePoints: List<DailyPacePoint>,
    val overBudgetCount: Int,
    val nearLimitCount: Int
) {
    val hasAnyBudget: Boolean get() = explicitOverallLimit != null || categoryItems.isNotEmpty()
    val overallRemaining: Double get() = effectiveOverallLimit - totalSpent
    val overallPercentUsed: Double get() = if (effectiveOverallLimit > 0.0) (totalSpent / effectiveOverallLimit) * 100.0 else 0.0
    val overallProgressRatio: Float get() = if (effectiveOverallLimit > 0.0) (totalSpent / effectiveOverallLimit).toFloat().coerceIn(0f, 1f) else 0f
}

data class GovtSchemePreset(
    val code: String,
    val label: String,
    val shortLabel: String,
    val defaultRatePercent: Double,
    val defaultTenureYears: Int,
    val defaultCompounding: String,
    val description: String
)

data class NomineeAuditItem(
    val sourceType: String, // Bank, Investment, Crypto, Insurance
    val title: String,
    val subtitle: String,
    val value: Double
)

data class WealthAuditSummary(
    val cashAndBanks: Double,
    val debtAndGovtSchemes: Double,
    val equityAndNps: Double,
    val goldAndSgb: Double,
    val realEstate: Double,
    val crypto: Double,
    val creditCardDebt: Double,
    val activeLoansDebt: Double,
    val borrowedUdhaar: Double,
    val totalMonthlyEmi: Double,
    val allocationSlices: List<Pair<String, Double>>,
    val totalNomineeTrackable: Int,
    val nomineeCoveredCount: Int,
    val missingNomineeItems: List<NomineeAuditItem>
) {
    val totalAssets: Double get() = cashAndBanks + debtAndGovtSchemes + equityAndNps + goldAndSgb + realEstate + crypto
    val totalLiabilities: Double get() = creditCardDebt + activeLoansDebt + borrowedUdhaar
    val netWorth: Double get() = totalAssets - totalLiabilities
    val nomineeCoveragePercent: Int
        get() = if (totalNomineeTrackable > 0) ((nomineeCoveredCount * 100.0) / totalNomineeTrackable).toInt() else 100
}

data class SalaryComputation(
    val basicPay: Double,
    val daAmount: Double,
    val hraAmount: Double,
    val taAmount: Double,
    val medicalAllowance: Double,
    val grossPay: Double,
    val employeeNps: Double,
    val tdsAmount: Double,
    val profTaxAmount: Double,
    val gisInsAmount: Double,
    val otherDeductions: Double,
    val employerNps: Double,
    val totalNpsDeposit: Double,
    val totalDeductions: Double,
    val netInHand: Double,
    val totalCtc: Double
)

data class DaArrearComputation(
    val daDiffPercent: Double,
    val monthlyDiff: Double,
    val grossArrear: Double,
    val employeeNps: Double,
    val netCashInHand: Double,
    val employerNps: Double
)

object IndianBanks {
    val presets: List<BankPreset> = listOf(
        // Major Indian Banks
        BankPreset("SBI", "State Bank of India", "SBI", 0xFF1A4F9C, 0xFF00B5EF, "10000000:2.70;MAX:3.00"),
        BankPreset("HDFC", "HDFC Bank", "HDFC", 0xFF004C8F, 0xFFED232A, "5000000:3.00;MAX:3.50"),
        BankPreset("ICICI", "ICICI Bank", "ICICI", 0xFFB02A30, 0xFFF37021, "5000000:3.00;MAX:3.50"),
        BankPreset("AXIS", "Axis Bank", "Axis", 0xFF97144D, 0xFFD94A84, "5000000:3.00;MAX:3.50"),
        BankPreset("KOTAK", "Kotak Mahindra Bank", "Kotak", 0xFFED1C24, 0xFF003874, "5000000:3.50;MAX:4.00"),
        BankPreset("BOB", "Bank of Baroda", "BoB", 0xFFF26522, 0xFFFFB81C, "10000000:2.75;MAX:3.35"),
        BankPreset("PNB", "Punjab National Bank", "PNB", 0xFFA20A3A, 0xFFFBBB00, "1000000:2.70;MAX:3.00"),
        BankPreset("CANARA", "Canara Bank", "Canara", 0xFF0091D5, 0xFFFFC20E, "5000000:2.90;MAX:3.25"),
        BankPreset("UNION", "Union Bank of India", "Union", 0xFFD71920, 0xFF005DAA, "5000000:2.75;MAX:3.25"),
        BankPreset("IDFC", "IDFC FIRST Bank", "IDFC", 0xFF9C1D26, 0xFFE3A72F, "500000:3.00;MAX:7.25"),
        BankPreset("INDUSIND", "IndusInd Bank", "IndusInd", 0xFF832729, 0xFFE0A96D, "1000000:3.50;MAX:6.75"),
        BankPreset("YES", "YES Bank", "YES", 0xFF0051A2, 0xFFE31837, "1000000:3.00;MAX:5.00"),
        BankPreset("FEDERAL", "Federal Bank", "Federal", 0xFF004D99, 0xFFFDB913, "500000:3.05;MAX:3.50"),
        BankPreset("UNITY_SFB", "Unity Small Finance Bank", "Unity SFB", 0xFF0057A8, 0xFF00B4D8, "100000:6.00;500000:7.00;MAX:7.50"),
        BankPreset("SLICE_SFB", "slice Small Finance Bank", "slice Bank", 0xFF6B21A8, 0xFFE879F9, "MAX:5.50"),
        BankPreset("SURYODAY", "Suryoday Small Finance Bank", "Suryoday", 0xFFF47920, 0xFF1D428A, "100000:3.00;500000:5.00;MAX:7.25"),
        BankPreset("SARVODAYA", "Sarvodaya Bank", "Sarvodaya", 0xFF0D6E6E, 0xFFF59E0B, "100000:3.00;MAX:4.00"),
        BankPreset("AU_SFB", "AU Small Finance Bank", "AU SFB", 0xFF5B21B6, 0xFFF97316, "100000:3.50;1000000:5.00;MAX:7.00"),
        BankPreset("EQUITAS_SFB", "Equitas Small Finance Bank", "Equitas SFB", 0xFF1D4ED8, 0xFFF59E0B, "100000:3.50;500000:5.25;MAX:7.00"),
        BankPreset("JANA_SFB", "Jana Small Finance Bank", "Jana SFB", 0xFF9D174D, 0xFFFBBF24, "100000:3.50;500000:5.50;MAX:7.50"),
        BankPreset("UJJIVAN_SFB", "Ujjivan Small Finance Bank", "Ujjivan SFB", 0xFF0F766E, 0xFF84CC16, "100000:3.50;500000:5.50;MAX:7.25"),
        BankPreset("IPPB", "India Post Payments Bank", "IPPB", 0xFFB91C1C, 0xFFFACC15, "MAX:2.00"),
        BankPreset("AIRTEL_PB", "Airtel Payments Bank", "Airtel PB", 0xFFE40000, 0xFFFFFFFF, "100000:2.00;MAX:7.00"),
        BankPreset("JIO_PB", "Jio Payments Bank", "Jio PB", 0xFF0A2885, 0xFF38BDF8, "MAX:3.50"),
        // Digital App Wallets
        BankPreset("GPAY", "Google Pay", "GPay", 0xFF1A73E8, 0xFF34A853, "MAX:0.0"),
        BankPreset("PHONEPE", "PhonePe Wallet", "PhonePe", 0xFF5F259F, 0xFFC084FC, "MAX:0.0"),
        BankPreset("PAYTM", "Paytm Wallet", "Paytm", 0xFF002E6E, 0xFF00BAF2, "MAX:0.0"),
        BankPreset("AMAZON_PAY", "Amazon Pay", "Amazon Pay", 0xFF232F3E, 0xFFFF9900, "MAX:0.0"),
        BankPreset("UPI_LITE", "BHIM UPI Lite", "UPI Lite", 0xFF0B6E4F, 0xFFFF9933, "MAX:0.0"),
        BankPreset("CRED", "CRED Pay / Cash", "CRED", 0xFF18181B, 0xFFE4E4E7, "MAX:0.0"),
        BankPreset("MOBIKWIK", "MobiKwik Wallet", "MobiKwik", 0xFF1D4ED8, 0xFF38BDF8, "MAX:0.0"),
        BankPreset("FASTAG", "NETC FASTag", "FASTag", 0xFFEA580C, 0xFF14B8A6, "MAX:0.0"),
        BankPreset("APP_WALLET", "Other App Wallet", "Wallet", 0xFF4F46E5, 0xFF818CF8, "MAX:0.0"),
        BankPreset("CASH", "Cash in Hand", "Cash", 0xFF15803D, 0xFF4ADE80, "MAX:0.0"),
        BankPreset("CUSTOM", "Other Bank", "Other Bank", 0xFF334E68, 0xFF627D98, "100000:2.5;500000:3.5;MAX:5.0")
    )

    val walletCodes: Set<String> = setOf(
        "GPAY", "PHONEPE", "PAYTM", "AMAZON_PAY", "UPI_LITE", "CRED", "MOBIKWIK", "FASTAG", "APP_WALLET"
    )

    fun findByCode(code: String): BankPreset =
        presets.find { it.code.equals(code, ignoreCase = true) } ?: presets.last()
}

object FinanceCalculators {
    val expenseCategories = listOf(
        "Food & Dining", "Groceries", "Fuel & Commute", "Bills & Utilities",
        "Rent & Home", "Shopping", "Health & Medical", "Travel",
        "Entertainment", "Education", "EMI & Loans", "Investment", "Other"
    )

    val incomeCategories = listOf(
        "Salary", "Investment", "Returned Purchase", "Bonus",
        "Interest income", "Reimbursement", "Rental income",
        "DA Arrear", "Dividend", "Other Income"
    )

    val extraIncomeCategories = listOf(
        "Honorarium", "Bank Interest", "Reimbursement", "Bonus", "Dividend",
        "Exam / Evaluation Duty", "Side Income", "Gift", "Other"
    )

    val salaryMemberRelations = listOf(
        "Self", "Spouse", "Father", "Mother", "Brother", "Sister", "Child", "Other"
    )

    val bullionCities = listOf(
        "Delhi", "Mumbai", "Kolkata", "Chennai", "Bengaluru", "Hyderabad", "Ahmedabad"
    )

    val supportedCurrencies = listOf(
        CurrencyOption("INR", "₹", "Indian Rupee"),
        CurrencyOption("USD", "$", "US Dollar"),
        CurrencyOption("EUR", "€", "Euro"),
        CurrencyOption("GBP", "£", "British Pound"),
        CurrencyOption("AED", "د.إ", "UAE Dirham"),
        CurrencyOption("SGD", "S$", "Singapore Dollar"),
        CurrencyOption("AUD", "A$", "Australian Dollar"),
        CurrencyOption("CAD", "C$", "Canadian Dollar"),
        CurrencyOption("JPY", "¥", "Japanese Yen")
    )

    @Volatile
    var activeCurrencyCode: String = "INR"
        private set

    @Volatile
    var activeCurrencySymbol: String = "₹"
        private set

    fun setCurrency(code: String) {
        val opt = supportedCurrencies.find { it.code.equals(code, ignoreCase = true) } ?: supportedCurrencies.first()
        activeCurrencyCode = opt.code
        activeCurrencySymbol = opt.symbol
    }

    fun activeCurrencyOption(code: String = activeCurrencyCode): CurrencyOption =
        supportedCurrencies.find { it.code.equals(code, ignoreCase = true) } ?: supportedCurrencies.first()

    val profiles = listOf("All", "Personal", "Family", "Official")
    val familyMembers = listOf("All", "Self", "Spouse", "Parents", "Children")

    const val OVERALL_BUDGET_CATEGORY = "__OVERALL__"

    fun isOverallBudget(category: String): Boolean =
        category.equals(OVERALL_BUDGET_CATEGORY, ignoreCase = true) ||
            category.equals("Overall Monthly", ignoreCase = true)

    fun budgetDisplayLabel(category: String): String =
        if (isOverallBudget(category)) "Overall Monthly Budget" else category

    fun computeMonthlyBudgetSnapshot(
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        year: Int,
        month: Int, // 0..11
        nowMillis: Long = System.currentTimeMillis()
    ): MonthlyBudgetSnapshot {
        val monthStartCal = Calendar.getInstance().apply {
            set(year, month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStart = monthStartCal.timeInMillis
        val daysInMonth = monthStartCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val monthEnd = (monthStartCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }.timeInMillis

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowYear = nowCal.get(Calendar.YEAR)
        val nowMonth = nowCal.get(Calendar.MONTH)
        val elapsedDays = when {
            year < nowYear || (year == nowYear && month < nowMonth) -> daysInMonth
            year > nowYear || (year == nowYear && month > nowMonth) -> 0
            else -> nowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth)
        }
        val remainingDays = (daysInMonth - elapsedDays).coerceAtLeast(0)

        val monthExpenses = transactions.filter {
            it.type == "EXPENSE" && it.dateMillis in monthStart until monthEnd
        }
        val totalSpent = monthExpenses.sumOf { it.amount }

        val overallEntity = budgets.firstOrNull { isOverallBudget(it.category) }
        val categoryBudgets = budgets.filterNot { isOverallBudget(it.category) }
        val sumCategoryLimits = categoryBudgets.sumOf { it.monthlyLimit.coerceAtLeast(0.0) }
        val explicitOverall = overallEntity?.monthlyLimit?.takeIf { it > 0.0 }
        val effectiveOverall = explicitOverall ?: sumCategoryLimits

        val overallStatus = when {
            effectiveOverall <= 0.0 -> BudgetStatus.SAFE
            totalSpent >= effectiveOverall -> BudgetStatus.OVER
            totalSpent / effectiveOverall >= 0.75 -> BudgetStatus.WARNING
            else -> BudgetStatus.SAFE
        }

        val safeDailyAllowance = if (effectiveOverall > 0.0 && remainingDays > 0) {
            ((effectiveOverall - totalSpent) / remainingDays.toDouble()).coerceAtLeast(0.0)
        } else 0.0

        val projectedMonthEndSpend = when {
            elapsedDays <= 0 -> 0.0
            elapsedDays >= daysInMonth -> totalSpent
            else -> (totalSpent / elapsedDays.toDouble()) * daysInMonth.toDouble()
        }

        // Per-category spend aggregation (case-insensitive matching)
        val spendByCategoryLower = mutableMapOf<String, MutableList<TransactionEntity>>()
        monthExpenses.forEach { tx ->
            val key = tx.category.trim().lowercase(Locale.US)
            spendByCategoryLower.getOrPut(key) { mutableListOf() }.add(tx)
        }

        val budgetedKeys = mutableSetOf<String>()
        val categoryItems = categoryBudgets.map { b ->
            val key = b.category.trim().lowercase(Locale.US)
            budgetedKeys.add(key)
            val matching = spendByCategoryLower[key].orEmpty()
            CategoryBudgetItem(
                budgetId = b.id,
                category = b.category,
                limit = b.monthlyLimit,
                spent = matching.sumOf { it.amount },
                txCount = matching.size
            )
        }.sortedWith(
            compareByDescending<CategoryBudgetItem> { it.status == BudgetStatus.OVER }
                .thenByDescending { it.percentUsed }
                .thenByDescending { it.limit }
        )

        val unbudgeted = monthExpenses
            .filter { it.category.trim().lowercase(Locale.US) !in budgetedKeys }
            .groupBy { it.category.ifBlank { "Other" } }
            .map { (cat, list) -> cat to list.sumOf { it.amount } }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }

        // Daily cumulative spend & ideal pace curve
        val dailyTotals = DoubleArray(daysInMonth + 1)
        val dayCal = Calendar.getInstance()
        monthExpenses.forEach { tx ->
            dayCal.timeInMillis = tx.dateMillis
            val d = dayCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth)
            dailyTotals[d] += tx.amount
        }

        var running = 0.0
        val pacePoints = (1..daysInMonth).map { day ->
            val cum = if (day <= elapsedDays) {
                running += dailyTotals[day]
                running
            } else {
                null
            }
            val ideal = if (effectiveOverall > 0.0) {
                effectiveOverall * (day.toDouble() / daysInMonth.toDouble())
            } else 0.0
            DailyPacePoint(dayOfMonth = day, cumulativeSpent = cum, idealPace = ideal)
        }

        return MonthlyBudgetSnapshot(
            year = year,
            month = month,
            daysInMonth = daysInMonth,
            elapsedDays = elapsedDays,
            remainingDays = remainingDays,
            totalSpent = totalSpent,
            overallBudgetId = overallEntity?.id,
            explicitOverallLimit = explicitOverall,
            sumOfCategoryLimits = sumCategoryLimits,
            effectiveOverallLimit = effectiveOverall,
            overallStatus = overallStatus,
            safeDailyAllowance = safeDailyAllowance,
            projectedMonthEndSpend = projectedMonthEndSpend,
            categoryItems = categoryItems,
            unbudgetedCategories = unbudgeted,
            dailyPacePoints = pacePoints,
            overBudgetCount = categoryItems.count { it.status == BudgetStatus.OVER },
            nearLimitCount = categoryItems.count { it.status == BudgetStatus.WARNING }
        )
    }

    /**
     * Parses slab string e.g. "100000:2.5;500000:3.5;MAX:5.0" into ordered progressive slabs.
     * Capped tiers are sorted ascending by upper balance limit; MAX (uncapped) is always last.
     */
    fun parseSlabs(spec: String): List<InterestSlab> {
        val parsed = spec.split(";")
            .mapNotNull { token ->
                val parts = token.trim().split(":")
                if (parts.size != 2) return@mapNotNull null
                val maxAmt = if (parts[0].equals("MAX", ignoreCase = true) || parts[0].isBlank()) {
                    null
                } else {
                    parts[0].replace(",", "").trim().toDoubleOrNull()?.takeIf { it > 0.0 }
                }
                val rate = parts[1].replace("%", "").trim().toDoubleOrNull() ?: return@mapNotNull null
                InterestSlab(maxAmt, rate.coerceAtLeast(0.0))
            }
        if (parsed.isEmpty()) return listOf(InterestSlab(null, 2.5))
        val capped = parsed.filter { it.maxAmount != null }.sortedBy { it.maxAmount }
        val uncapped = parsed.lastOrNull { it.maxAmount == null }
        return if (uncapped != null) capped + uncapped else capped
    }

    /**
     * Encodes ordered InterestSlab list back into canonical storage spec ("100000:2.5;500000:3.5;MAX:5.0").
     */
    fun encodeSlabs(slabs: List<InterestSlab>): String {
        if (slabs.isEmpty()) return "MAX:2.5"
        val capped = slabs.filter { (it.maxAmount ?: 0.0) > 0.0 }.sortedBy { it.maxAmount }
        val uncapped = slabs.lastOrNull { it.maxAmount == null } ?: InterestSlab(null, capped.lastOrNull()?.ratePercent ?: 2.5)
        val ordered = capped + uncapped
        return ordered.joinToString(";") { slab ->
            val capStr = slab.maxAmount?.let { amt ->
                if (amt % 1.0 == 0.0) amt.roundToLong().toString() else "%.2f".format(Locale.US, amt)
            } ?: "MAX"
            val rateStr = trimRate(slab.ratePercent.coerceAtLeast(0.0))
            "$capStr:$rateStr"
        }
    }

    fun formatSlabsSummary(spec: String): String {
        val slabs = parseSlabs(spec)
        var prev = 0.0
        return slabs.joinToString(" • ") { slab ->
            val label = if (slab.maxAmount == null) {
                if (prev == 0.0) "All Balance" else "Above ${compactInr(prev)}"
            } else if (prev == 0.0) {
                "Up to ${compactInr(slab.maxAmount)}"
            } else {
                "${compactInr(prev)}–${compactInr(slab.maxAmount)}"
            }
            if (slab.maxAmount != null) prev = slab.maxAmount
            "$label @ ${trimRate(slab.ratePercent)}%"
        }
    }

    /**
     * Progressive / Tiered Slab Interest calculation (just like Indian SFB & private banks).
     * Example: Balance ₹6,00,000 with Up to ₹1L @ 2.5%, ₹1L–₹5L @ 3.5%, Above ₹5L @ 5.0%:
     *   Slab 1: ₹1L * 2.5% = ₹2,500
     *   Slab 2: ₹4L * 3.5% = ₹14,000
     *   Slab 3: ₹1L * 5.0% = ₹5,000
     *   Total = ₹21,500/yr (Effective 3.58%)
     */
    fun calculateProgressiveInterest(balance: Double, slabsSpec: String): ProgressiveInterestResult {
        if (balance <= 0.0) {
            return ProgressiveInterestResult(0.0, 0.0, 0.0, 0.0, emptyList(), false)
        }
        val slabs = parseSlabs(slabsSpec)
        var lowerBound = 0.0
        var totalAnnual = 0.0
        val breakdown = mutableListOf<Triple<String, Double, Double>>()

        for (slab in slabs) {
            val upper = slab.maxAmount ?: Double.POSITIVE_INFINITY
            if (balance <= lowerBound) break
            val applicable = (minOf(balance, upper) - lowerBound).coerceAtLeast(0.0)
            if (applicable > 0.0) {
                val annual = applicable * (slab.ratePercent / 100.0)
                totalAnnual += annual
                val rangeLabel = if (slab.maxAmount == null) {
                    if (lowerBound == 0.0) "All Balance @ ${trimRate(slab.ratePercent)}%"
                    else "Above ${compactInr(lowerBound)} @ ${trimRate(slab.ratePercent)}%"
                } else if (lowerBound == 0.0) {
                    "Up to ${compactInr(slab.maxAmount)} @ ${trimRate(slab.ratePercent)}%"
                } else {
                    "${compactInr(lowerBound)}–${compactInr(slab.maxAmount)} @ ${trimRate(slab.ratePercent)}%"
                }
                breakdown.add(Triple(rangeLabel, applicable, annual))
            }
            if (slab.maxAmount == null) break
            lowerBound = slab.maxAmount
        }

        val effectiveRate = if (balance > 0.0) (totalAnnual / balance) * 100.0 else 0.0
        val isIdleAlert = balance >= 100_000.0 && effectiveRate < 3.5

        return ProgressiveInterestResult(
            annualInterest = totalAnnual,
            monthlyInterest = totalAnnual / 12.0,
            dailyAccrual = totalAnnual / 365.0,
            effectiveRatePercent = effectiveRate,
            slabBreakdown = breakdown,
            isLowYieldIdleAlert = isIdleAlert
        )
    }

    /**
     * FD / Bond compounding maturity calculator.
     */
    fun calculateMaturityValue(
        principal: Double,
        annualRatePercent: Double,
        compoundingFrequency: String,
        startMillis: Long,
        maturityMillis: Long
    ): Pair<Double, Double> { // (maturityValue, currentAccruedValue)
        if (principal <= 0.0) return 0.0 to 0.0
        val n = when (compoundingFrequency.uppercase()) {
            "MONTHLY" -> 12.0
            "QUARTERLY" -> 4.0
            "HALF_YEARLY" -> 2.0
            else -> 1.0
        }
        val r = annualRatePercent / 100.0
        val totalYears = if (maturityMillis > startMillis) {
            (maturityMillis - startMillis).toDouble() / (365.25 * 24 * 3600 * 1000.0)
        } else 1.0
        val elapsedYears = ((System.currentTimeMillis() - startMillis).toDouble() / (365.25 * 24 * 3600 * 1000.0))
            .coerceIn(0.0, totalYears)

        val maturityValue = principal * (1.0 + r / n).pow(n * totalYears)
        val currentAccrued = principal * (1.0 + r / n).pow(n * elapsedYears)
        return maturityValue to currentAccrued
    }

    /**
     * Recurring Deposit (RD) compounding maturity & accrued-to-date calculator.
     * Standard Indian bank RD formula: each monthly deposit compounds independently
     * at the given compounding frequency (typically Quarterly: n = 4) for its remaining tenure.
     */
    fun calculateRdMaturityValue(
        monthlyDeposit: Double,
        annualRatePercent: Double,
        compoundingFrequency: String,
        startMillis: Long,
        maturityMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): RdMaturityResult {
        if (monthlyDeposit <= 0.0) {
            return RdMaturityResult(0, 0, 0.0, 0.0, 0.0, 0.0)
        }
        val n = when (compoundingFrequency.uppercase()) {
            "MONTHLY" -> 12.0
            "QUARTERLY" -> 4.0
            "HALF_YEARLY" -> 2.0
            else -> 1.0
        }
        val r = (annualRatePercent / 100.0).coerceAtLeast(0.0)
        val totalDays = daysBetween(startMillis, maturityMillis)
        val totalMonths = ((totalDays + 15.2) / 30.4375).toInt().coerceAtLeast(1)

        var maturitySum = 0.0
        for (i in 0 until totalMonths) {
            val remainingYears = (totalMonths - i).toDouble() / 12.0
            maturitySum += monthlyDeposit * (1.0 + r / n).pow(n * remainingYears)
        }

        val effectiveNow = nowMillis.coerceAtMost(maturityMillis.takeIf { it > startMillis } ?: nowMillis)
        val elapsedMonthsDouble = if (effectiveNow <= startMillis) {
            0.0
        } else {
            ((effectiveNow - startMillis).toDouble() / (30.4375 * 24.0 * 3600.0 * 1000.0))
                .coerceIn(0.0, totalMonths.toDouble())
        }
        val completedInstallments = if (effectiveNow < startMillis) {
            0
        } else {
            (kotlin.math.floor(elapsedMonthsDouble).toInt() + 1).coerceIn(1, totalMonths)
        }

        var currentAccrued = 0.0
        for (i in 0 until completedInstallments) {
            val yearsHeld = ((elapsedMonthsDouble - i.toDouble()) / 12.0).coerceAtLeast(0.0)
            currentAccrued += monthlyDeposit * (1.0 + r / n).pow(n * yearsHeld)
        }

        val totalTargetDeposit = monthlyDeposit * totalMonths
        val depositedSoFar = monthlyDeposit * completedInstallments
        return RdMaturityResult(
            totalMonths = totalMonths,
            completedInstallments = completedInstallments,
            totalTargetDeposit = totalTargetDeposit,
            depositedSoFar = depositedSoFar,
            maturityValue = maturitySum,
            currentAccruedValue = currentAccrued.coerceAtLeast(depositedSoFar)
        )
    }

    /**
     * Exact-month Recurring Deposit (RD) maturity calculation for calculators.
     */
    fun calculateRdForMonths(
        monthlyDeposit: Double,
        annualRatePercent: Double,
        compoundingFrequency: String,
        totalMonths: Int
    ): RdMaturityResult {
        if (monthlyDeposit <= 0.0 || totalMonths <= 0) {
            return RdMaturityResult(0, 0, 0.0, 0.0, 0.0, 0.0)
        }
        val n = when (compoundingFrequency.uppercase()) {
            "MONTHLY" -> 12.0
            "QUARTERLY" -> 4.0
            "HALF_YEARLY" -> 2.0
            else -> 1.0
        }
        val r = (annualRatePercent / 100.0).coerceAtLeast(0.0)
        var maturitySum = 0.0
        for (i in 0 until totalMonths) {
            val remainingYears = (totalMonths - i).toDouble() / 12.0
            maturitySum += monthlyDeposit * (1.0 + r / n).pow(n * remainingYears)
        }
        val totalTargetDeposit = monthlyDeposit * totalMonths
        return RdMaturityResult(
            totalMonths = totalMonths,
            completedInstallments = totalMonths,
            totalTargetDeposit = totalTargetDeposit,
            depositedSoFar = totalTargetDeposit,
            maturityValue = maturitySum,
            currentAccruedValue = maturitySum
        )
    }

    fun investmentEffectiveValue(inv: InvestmentEntity): Double {
        return when (inv.assetClass) {
            "FD", "BOND" -> {
                if (inv.maturityDateMillis > inv.startDateMillis) {
                    calculateMaturityValue(
                        inv.investedAmount,
                        inv.interestRate,
                        inv.compoundingFrequency,
                        inv.startDateMillis,
                        inv.maturityDateMillis
                    ).second
                } else {
                    if (inv.currentValue > 0.0) inv.currentValue else inv.investedAmount
                }
            }
            "RD" -> {
                val monthly = inv.monthlySipAmount.takeIf { it > 0.0 } ?: inv.investedAmount
                if (monthly > 0.0 && inv.maturityDateMillis > inv.startDateMillis) {
                    val rd = calculateRdMaturityValue(
                        monthlyDeposit = monthly,
                        annualRatePercent = inv.interestRate,
                        compoundingFrequency = inv.compoundingFrequency,
                        startMillis = inv.startDateMillis,
                        maturityMillis = inv.maturityDateMillis
                    )
                    if (rd.currentAccruedValue > 0.0) rd.currentAccruedValue else inv.investedAmount
                } else {
                    if (inv.currentValue > 0.0) inv.currentValue else inv.investedAmount
                }
            }
            "STOCK", "MUTUAL_FUND", "NPS_TIER_1", "NPS_TIER_2", "GOLD_SILVER", "SGB" -> {
                if (inv.units > 0.0 && inv.currentUnitPrice > 0.0) inv.units * inv.currentUnitPrice
                else if (inv.currentValue > 0.0) inv.currentValue
                else inv.investedAmount
            }
            "EPF", "PPF", "SSY", "NSC", "KVP", "POMIS", "SCSS" -> {
                if (inv.currentValue > 0.0) {
                    inv.currentValue
                } else if (inv.maturityDateMillis > inv.startDateMillis && inv.investedAmount > 0.0) {
                    calculateMaturityValue(
                        inv.investedAmount,
                        inv.interestRate,
                        inv.compoundingFrequency,
                        inv.startDateMillis,
                        inv.maturityDateMillis
                    ).second
                } else {
                    inv.investedAmount
                }
            }
            else -> if (inv.currentValue > 0.0) inv.currentValue else inv.investedAmount
        }
    }

    val govtSchemePresets: List<GovtSchemePreset> = listOf(
        GovtSchemePreset("EPF", "EPF / VPF (Provident Fund)", "EPF", 8.25, 15, "YEARLY", "Employee Provident Fund"),
        GovtSchemePreset("PPF", "Public Provident Fund (PPF)", "PPF", 7.10, 15, "YEARLY", "15-yr EEE tax-free compounding"),
        GovtSchemePreset("SSY", "Sukanya Samriddhi (SSY)", "SSY", 8.20, 21, "YEARLY", "Girl child savings scheme"),
        GovtSchemePreset("NSC", "National Savings Cert (NSC)", "NSC", 7.70, 5, "YEARLY", "5-yr Post Office fixed scheme"),
        GovtSchemePreset("KVP", "Kisan Vikas Patra (KVP)", "KVP", 7.50, 10, "YEARLY", "Doubles corpus in ~115 months"),
        GovtSchemePreset("POMIS", "Post Office MIS", "PO MIS", 7.40, 5, "MONTHLY", "Monthly Income Scheme"),
        GovtSchemePreset("SCSS", "Senior Citizen Savings (SCSS)", "SCSS", 8.20, 5, "QUARTERLY", "Quarterly interest payout")
    )

    val govtSchemeCodes: Set<String> = govtSchemePresets.map { it.code }.toSet()

    fun isGovtScheme(assetClass: String): Boolean = assetClass.uppercase(Locale.US) in govtSchemeCodes

    fun govtSchemePreset(code: String): GovtSchemePreset =
        govtSchemePresets.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: govtSchemePresets.first()

    /**
     * Sovereign Gold Bond (SGB) annual interest payout (default 2.5% p.a. on initial issue value).
     */
    fun calculateSgbAnnualInterest(inv: InvestmentEntity): Double {
        val issueCost = if (inv.units > 0.0 && inv.avgBuyPrice > 0.0) inv.units * inv.avgBuyPrice else inv.investedAmount
        val rate = if (inv.interestRate > 0.0) inv.interestRate else 2.5
        return issueCost * (rate / 100.0)
    }

    fun computeWealthAuditSummary(
        bankAccounts: List<BankAccountEntity>,
        investments: List<InvestmentEntity>,
        cryptoHoldings: List<CryptoHoldingEntity>,
        loans: List<LoanEntity>,
        lendingEntries: List<LendingEntryEntity>,
        insurancePolicies: List<InsurancePolicyEntity>,
        properties: List<PropertyEntity> = emptyList()
    ): WealthAuditSummary {
        val cashAndBanks = bankAccounts
            .filter { it.accountType != "CREDIT_CARD" }
            .sumOf { it.balance }
        val creditCardDebt = bankAccounts
            .filter { it.accountType == "CREDIT_CARD" }
            .sumOf { it.balance.coerceAtLeast(0.0) }

        var debtAndGovt = 0.0
        var equityAndNps = 0.0
        var goldAndSgb = 0.0
        var realEstate = 0.0
        investments.forEach { inv ->
            val v = investmentEffectiveValue(inv).coerceAtLeast(0.0)
            when {
                inv.assetClass == "FD" || inv.assetClass == "RD" || inv.assetClass == "BOND" || isGovtScheme(inv.assetClass) -> debtAndGovt += v
                inv.assetClass == "STOCK" || inv.assetClass == "MUTUAL_FUND" || inv.assetClass == "NPS_TIER_1" || inv.assetClass == "NPS_TIER_2" -> equityAndNps += v
                inv.assetClass == "GOLD_SILVER" || inv.assetClass == "SGB" -> goldAndSgb += v
                inv.assetClass == "REAL_ESTATE" -> realEstate += v
                else -> debtAndGovt += v
            }
        }
        properties.forEach { prop ->
            val v = (if (prop.currentMarketValue > 0.0) prop.currentMarketValue else prop.purchasePrice).coerceAtLeast(0.0)
            realEstate += v
        }

        val crypto = cryptoHoldings.sumOf { h ->
            val p = if (h.currentPriceInr > 0.0) h.currentPriceInr else h.avgBuyPriceInr
            (h.quantity * p).coerceAtLeast(0.0)
        }

        val activeLoansDebt = loans.sumOf { it.outstandingPrincipal.coerceAtLeast(0.0) }
        val totalMonthlyEmi = loans.filter { it.outstandingPrincipal > 0.0 }.sumOf { it.emiAmount.coerceAtLeast(0.0) }
        val borrowedUdhaar = lendingEntries
            .filter { it.type == "BORROWED" }
            .sumOf { (it.principalAmount - it.repaidAmount).coerceAtLeast(0.0) }

        val slices = listOf(
            "Cash & Banks" to cashAndBanks.coerceAtLeast(0.0),
            "FD, RD & PF" to debtAndGovt,
            "Equity & NPS" to equityAndNps,
            "Gold & SGB" to goldAndSgb,
            "Real Estate" to realEstate,
            "Crypto" to crypto
        ).filter { it.second > 0.0 }.sortedByDescending { it.second }

        // Nominee Audit across Banks (excl. Cash/App Wallets), Investments, Crypto, Insurance
        val missing = mutableListOf<NomineeAuditItem>()
        var totalTrackable = 0

        bankAccounts.filter { it.accountType == "SAVINGS" || it.accountType == "CURRENT" }.forEach { acc ->
            totalTrackable++
            if (acc.nomineeName.isBlank()) {
                missing.add(NomineeAuditItem("Bank", "${acc.bankName} • ${acc.accountLabel}", acc.accountType, acc.balance))
            }
        }
        investments.forEach { inv ->
            totalTrackable++
            if (inv.nomineeName.isBlank()) {
                missing.add(NomineeAuditItem(inv.assetClass.replace('_', ' '), inv.name, inv.bankOrInstitutionName, investmentEffectiveValue(inv)))
            }
        }
        cryptoHoldings.forEach { h ->
            totalTrackable++
            if (h.nomineeName.isBlank()) {
                val v = h.quantity * (if (h.currentPriceInr > 0.0) h.currentPriceInr else h.avgBuyPriceInr)
                missing.add(NomineeAuditItem("Crypto", "${h.coinName} (${h.symbol})", h.walletName, v))
            }
        }
        insurancePolicies.forEach { p ->
            totalTrackable++
            if (p.nomineeName.isBlank()) {
                missing.add(NomineeAuditItem("Insurance", "${p.insurerName} • ${p.planName}", "Policy #${p.policyNumber}", p.sumAssured))
            }
        }
        properties.forEach { prop ->
            totalTrackable++
            if (prop.nomineeName.isBlank()) {
                val v = (if (prop.currentMarketValue > 0.0) prop.currentMarketValue else prop.purchasePrice).coerceAtLeast(0.0)
                missing.add(NomineeAuditItem("Property", prop.name, prop.locationAddress.ifBlank { prop.propertyType.replace('_', ' ') }, v))
            }
        }

        val covered = (totalTrackable - missing.size).coerceAtLeast(0)
        return WealthAuditSummary(
            cashAndBanks = cashAndBanks,
            debtAndGovtSchemes = debtAndGovt,
            equityAndNps = equityAndNps,
            goldAndSgb = goldAndSgb,
            realEstate = realEstate,
            crypto = crypto,
            creditCardDebt = creditCardDebt,
            activeLoansDebt = activeLoansDebt,
            borrowedUdhaar = borrowedUdhaar,
            totalMonthlyEmi = totalMonthlyEmi,
            allocationSlices = slices,
            totalNomineeTrackable = totalTrackable,
            nomineeCoveredCount = covered,
            missingNomineeItems = missing.sortedByDescending { it.value }
        )
    }

    fun resolveGoalCurrentAmount(goal: FinancialGoalEntity, audit: WealthAuditSummary): Double {
        return when (goal.linkedAssetBucket.uppercase(Locale.US)) {
            "CASH_BANKS" -> audit.cashAndBanks.coerceAtLeast(0.0) + goal.savedAmount
            "FD_RD_PF" -> audit.debtAndGovtSchemes.coerceAtLeast(0.0) + goal.savedAmount
            "EQUITY_MF" -> audit.equityAndNps.coerceAtLeast(0.0) + goal.savedAmount
            "GOLD_SGB" -> audit.goldAndSgb.coerceAtLeast(0.0) + goal.savedAmount
            else -> goal.savedAmount.coerceAtLeast(0.0)
        }
    }

    fun requiredMonthlyForGoal(
        targetAmount: Double,
        currentSaved: Double,
        targetDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Double {
        val gap = (targetAmount - currentSaved).coerceAtLeast(0.0)
        if (gap <= 0.0 || targetDateMillis <= nowMillis) return 0.0
        val monthsLeft = ((targetDateMillis - nowMillis).toDouble() / (30.4375 * 24.0 * 3600.0 * 1000.0))
            .coerceAtLeast(1.0)
        return gap / monthsLeft
    }

    /**
     * Resolves canonical bullion metal/purity code ("GOLD_24K", "GOLD_22K", "GOLD_18K", "SILVER_999")
     * from tickerOrSchemeCode or name fallback for legacy entries.
     */
    fun resolveBullionMetalType(inv: InvestmentEntity): String {
        val code = inv.tickerOrSchemeCode.trim().uppercase(Locale.US)
        if (code in setOf("GOLD_24K", "GOLD_22K", "GOLD_18K", "SILVER_999")) return code
        val n = inv.name.lowercase(Locale.US)
        return when {
            "silver" in n || "ag " in n || code.contains("SILVER") || code == "XAG" -> "SILVER_999"
            "18k" in n || "750" in n -> "GOLD_18K"
            "22k" in n || "916" in n -> "GOLD_22K"
            else -> "GOLD_24K"
        }
    }

    fun bullionDisplayLabel(metalCode: String): String = when (metalCode.uppercase(Locale.US)) {
        "GOLD_24K" -> "24K Gold (999)"
        "GOLD_22K" -> "22K Gold (916)"
        "GOLD_18K" -> "18K Gold (750)"
        "SILVER_999" -> "Silver (999)"
        else -> "24K Gold (999)"
    }

    fun bullionShortBadge(metalCode: String): String = when (metalCode.uppercase(Locale.US)) {
        "GOLD_24K" -> "24K GOLD"
        "GOLD_22K" -> "22K GOLD"
        "GOLD_18K" -> "18K GOLD"
        "SILVER_999" -> "SILVER 999"
        else -> "GOLD / SILVER"
    }

    fun bullionPerGramFromRates(metalCode: String, gold24k10g: Double, gold22k10g: Double, silverKg: Double): Double {
        val g24PerG = if (gold24k10g > 0.0) gold24k10g / 10.0 else 0.0
        val g22PerG = if (gold22k10g > 0.0) gold22k10g / 10.0 else g24PerG * (22.0 / 24.0)
        val g18PerG = g24PerG * (18.0 / 24.0)
        val silPerG = if (silverKg > 0.0) silverKg / 1000.0 else 0.0
        return when (metalCode.uppercase(Locale.US)) {
            "SILVER_999" -> silPerG
            "GOLD_22K" -> g22PerG
            "GOLD_18K" -> g18PerG
            else -> g24PerG
        }
    }

    fun computeSalary(entry: SalaryEntryEntity): SalaryComputation {
        val da = entry.basicPay * (entry.daPercent / 100.0)
        val hra = if (entry.hraAmountOverride >= 0.0) entry.hraAmountOverride else entry.basicPay * (entry.hraPercent / 100.0)
        val gross = entry.basicPay + da + hra + entry.taAmount + entry.medicalAllowance
        val empNps = (entry.basicPay + da) * (entry.employeeNpsPercent / 100.0)
        val govtNps = (entry.basicPay + da) * (entry.employerNpsPercent / 100.0)
        val totalDed = empNps + entry.tdsAmount + entry.profTaxAmount + entry.gisInsAmount + entry.taxAndOtherDeductions
        val net = (gross - totalDed).coerceAtLeast(0.0)
        val ctc = gross + govtNps
        return SalaryComputation(
            basicPay = entry.basicPay,
            daAmount = da,
            hraAmount = hra,
            taAmount = entry.taAmount,
            medicalAllowance = entry.medicalAllowance,
            grossPay = gross,
            employeeNps = empNps,
            tdsAmount = entry.tdsAmount,
            profTaxAmount = entry.profTaxAmount,
            gisInsAmount = entry.gisInsAmount,
            otherDeductions = entry.taxAndOtherDeductions,
            employerNps = govtNps,
            totalNpsDeposit = empNps + govtNps,
            totalDeductions = totalDed,
            netInHand = net,
            totalCtc = ctc
        )
    }

    fun computeDaArrear(arrear: DaArrearEntity): DaArrearComputation {
        val diffPct = (arrear.announcedDaPercent - arrear.receivedDaPercent).coerceAtLeast(0.0)
        val monthlyDiff = arrear.basicPayBasis * (diffPct / 100.0)
        val gross = if (arrear.grossArrearOverride >= 0.0) arrear.grossArrearOverride else monthlyDiff * arrear.monthsCovered
        val empNps = if (arrear.employeeNpsOverride >= 0.0) arrear.employeeNpsOverride else gross * (arrear.employeeNpsPercent / 100.0)
        val net = (gross - empNps).coerceAtLeast(0.0)
        val govtNps = if (arrear.employerNpsOverride >= 0.0) arrear.employerNpsOverride else gross * (arrear.employerNpsPercent / 100.0)
        return DaArrearComputation(diffPct, monthlyDiff, gross, empNps, net, govtNps)
    }

    fun currentMonthKey(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    /**
     * Returns days remaining until the next occurrence of dayOfMonth (0 = due today).
     */
    fun daysUntilDayOfMonth(dayOfMonth: Int): Int {
        val now = Calendar.getInstance()
        val today = now.get(Calendar.DAY_OF_MONTH)
        val maxInCurrent = now.getActualMaximum(Calendar.DAY_OF_MONTH)
        val clampedCurrent = dayOfMonth.coerceIn(1, maxInCurrent)
        return if (clampedCurrent >= today) {
            clampedCurrent - today
        } else {
            val nextMonth = (now.clone() as Calendar).apply {
                add(Calendar.MONTH, 1)
                set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            ((nextMonth.timeInMillis - now.timeInMillis) / (24L * 3600L * 1000L)).toInt().coerceAtLeast(1)
        }
    }

    /**
     * Computes Indian Old vs New Tax Regime (FY 2025-26 slabs with ₹75,000 standard deduction in New Regime
     * and ₹50,000 + 80C/80D/NPS deductions in Old Regime).
     */
    fun computeIndianIncomeTax(
        annualGross: Double,
        deductionsOldRegime: Double = 200_000.0
    ): Pair<Double, Double> { // (oldRegimeTax, newRegimeTax)
        // New Regime (FY 25-26): Std Ded 75,000; 0-4L:0%, 4-8L:5%, 8-12L:10%, 12-16L:15%, 16-20L:20%, 20-24L:25%, >24L:30%
        // Sec 87A rebate up to ₹12L taxable income
        val taxableNew = (annualGross - 75_000.0).coerceAtLeast(0.0)
        val rawNewTax = if (taxableNew <= 1_200_000.0) 0.0 else {
            var tax = 0.0
            val slabs = listOf(
                400_000.0 to 0.0,
                800_000.0 to 0.05,
                1_200_000.0 to 0.10,
                1_600_000.0 to 0.15,
                2_000_000.0 to 0.20,
                2_400_000.0 to 0.25,
                Double.POSITIVE_INFINITY to 0.30
            )
            var prev = 0.0
            for ((limit, rate) in slabs) {
                if (taxableNew <= prev) break
                tax += (minOf(taxableNew, limit) - prev) * rate
                prev = limit
            }
            tax
        }
        val newTaxWithCess = rawNewTax * 1.04

        // Old Regime: Std Ded 50,000 + user deductions; 0-2.5L:0%, 2.5-5L:5%, 5-10L:20%, >10L:30%
        val taxableOld = (annualGross - 50_000.0 - deductionsOldRegime).coerceAtLeast(0.0)
        val rawOldTax = if (taxableOld <= 500_000.0) 0.0 else {
            var tax = 0.0
            if (taxableOld > 250_000.0) tax += (minOf(taxableOld, 500_000.0) - 250_000.0) * 0.05
            if (taxableOld > 500_000.0) tax += (minOf(taxableOld, 1_000_000.0) - 500_000.0) * 0.20
            if (taxableOld > 1_000_000.0) tax += (taxableOld - 1_000_000.0) * 0.30
            tax
        }
        val oldTaxWithCess = rawOldTax * 1.04
        return oldTaxWithCess to newTaxWithCess
    }

    /**
     * Simple & Compound Interest calculator supporting both % Annual and Rupees (₹ per ₹100/month).
     */
    fun calculateInterest(
        principal: Double,
        rateInput: Double,
        isRupeesPer100PerMonth: Boolean,
        totalYears: Double,
        isCompound: Boolean,
        compoundingPeriodsPerYear: Int
    ): Pair<Double, Double> { // (interest, totalAmount)
        if (principal <= 0.0 || rateInput < 0.0 || totalYears <= 0.0) return 0.0 to principal
        val annualRatePercent = if (isRupeesPer100PerMonth) rateInput * 12.0 else rateInput
        val r = annualRatePercent / 100.0
        val total = if (!isCompound) {
            principal * (1.0 + r * totalYears)
        } else {
            val n = compoundingPeriodsPerYear.coerceAtLeast(1).toDouble()
            principal * (1.0 + r / n).pow(n * totalYears)
        }
        return (total - principal) to total
    }

    /**
     * Standard EMI Calculator returning (monthlyEmi, totalInterest, totalPayment).
     */
    fun calculateEmi(principal: Double, annualRatePercent: Double, tenureMonths: Int): Triple<Double, Double, Double> {
        if (principal <= 0.0 || tenureMonths <= 0) return Triple(0.0, 0.0, 0.0)
        if (annualRatePercent <= 0.0) {
            val emi = principal / tenureMonths
            return Triple(emi, 0.0, principal)
        }
        val r = (annualRatePercent / 12.0) / 100.0
        val factor = (1.0 + r).pow(tenureMonths)
        val emi = principal * r * factor / (factor - 1.0)
        val totalPay = emi * tenureMonths
        return Triple(emi, totalPay - principal, totalPay)
    }

    /**
     * Calculates part-payment impact under Reduce Tenure mode (keeping original EMI constant).
     * Returns (newTenureMonths, newTotalInterest, interestSaved, monthsSaved).
     */
    fun calculatePartPaymentReduceTenure(
        outstandingPrincipal: Double,
        annualRatePercent: Double,
        remainingMonths: Int,
        partPaymentAmount: Double
    ): List<Double> {
        val (origEmi, origInterest, _) = calculateEmi(outstandingPrincipal, annualRatePercent, remainingMonths)
        val newPrincipal = (outstandingPrincipal - partPaymentAmount).coerceAtLeast(0.0)
        if (newPrincipal <= 0.0 || origEmi <= 0.0) {
            return listOf(0.0, 0.0, origInterest, remainingMonths.toDouble())
        }
        val r = (annualRatePercent / 12.0) / 100.0
        val newMonths: Int = if (r <= 0.0) {
            kotlin.math.ceil(newPrincipal / origEmi).toInt()
        } else {
            val ratio = (newPrincipal * r) / origEmi
            if (ratio >= 1.0) remainingMonths
            else kotlin.math.ceil(-kotlin.math.ln(1.0 - ratio) / kotlin.math.ln(1.0 + r)).toInt().coerceIn(1, remainingMonths)
        }
        val newTotalPaid = origEmi * newMonths
        val newInterest = (newTotalPaid - newPrincipal).coerceAtLeast(0.0)
        val saved = (origInterest - newInterest).coerceAtLeast(0.0)
        val monthsSaved = (remainingMonths - newMonths).coerceAtLeast(0)
        return listOf(newMonths.toDouble(), newInterest, saved, monthsSaved.toDouble())
    }

    /**
     * Parses dd-MM-yyyy or dd/MM/yyyy into epoch millis (local noon to avoid DST drift).
     */
    fun parseDateDdMmYyyy(raw: String): Long? {
        val cleaned = raw.trim().replace("/", "-")
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { isLenient = false }
        return runCatching {
            val parsed = fmt.parse(cleaned) ?: return@runCatching null
            Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.getOrNull()
    }

    /**
     * Adds exact calendar months to a timestamp (ideal for FD maturity calculation).
     */
    fun addCalendarMonths(startMillis: Long, months: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.MONTH, months.coerceAtLeast(1))
        }.timeInMillis
    }

    /**
     * Adds exact calendar days to a timestamp (ideal for special 399 / 400 / 444-day Indian FDs).
     */
    fun addCalendarDays(startMillis: Long, days: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.DAY_OF_YEAR, days.coerceAtLeast(1))
        }.timeInMillis
    }

    /**
     * Adds exact calendar years to a timestamp.
     */
    fun addCalendarYears(startMillis: Long, years: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.YEAR, years.coerceAtLeast(1))
        }.timeInMillis
    }

    /**
     * Returns whole calendar days between two timestamps (always >= 1 when end > start).
     */
    fun daysBetween(startMillis: Long, endMillis: Long): Long {
        if (endMillis <= startMillis) return 0L
        val diff = endMillis - startMillis
        return ((diff + 12L * 3600L * 1000L) / (24L * 3600L * 1000L)).coerceAtLeast(1L)
    }

    /**
     * Computes exact (years, months, days) difference between two dates + fractional totalYears.
     */
    fun dateRangeBreakdown(fromMillis: Long, toMillis: Long): Pair<Triple<Int, Int, Int>, Double> {
        if (toMillis <= fromMillis) return Triple(0, 0, 0) to 0.0
        val start = Calendar.getInstance().apply { timeInMillis = fromMillis }
        val end = Calendar.getInstance().apply { timeInMillis = toMillis }
        var years = end.get(Calendar.YEAR) - start.get(Calendar.YEAR)
        var months = end.get(Calendar.MONTH) - start.get(Calendar.MONTH)
        var days = end.get(Calendar.DAY_OF_MONTH) - start.get(Calendar.DAY_OF_MONTH)
        if (days < 0) {
            months -= 1
            val prevMonth = (end.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            days += prevMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        if (months < 0) {
            years -= 1
            months += 12
        }
        val totalDays = ((toMillis - fromMillis).toDouble() / (24.0 * 3600.0 * 1000.0)).coerceAtLeast(0.0)
        return Triple(years.coerceAtLeast(0), months.coerceAtLeast(0), days.coerceAtLeast(0)) to (totalDays / 365.0)
    }

    /**
     * Parses CSV statements (SBI, ICICI, HDFC, Axis, or Generic) into TransactionEntity list,
     * deduplicating against existing transactions using date + amount + reference/description.
     */
    fun parseCsvTransactions(
        csvText: String,
        existing: List<TransactionEntity>,
        targetAccountId: Long,
        dateCol: Int,
        descCol: Int,
        debitCol: Int,
        creditCol: Int
    ): Pair<List<TransactionEntity>, Int> { // (newTransactions, skippedDuplicates)
        val existingKeys = existing.map {
            "${dayKey(it.dateMillis)}|${it.amount.roundToLong()}|${it.merchantOrNote.lowercase().take(24)}"
        }.toMutableSet()

        val dateFormats = listOf(
            SimpleDateFormat("dd-MM-yyyy", Locale.US),
            SimpleDateFormat("dd/MM/yyyy", Locale.US),
            SimpleDateFormat("yyyy-MM-dd", Locale.US),
            SimpleDateFormat("dd-MMM-yyyy", Locale.US),
            SimpleDateFormat("dd MMM yyyy", Locale.US)
        )

        fun parseDate(raw: String): Long {
            val cleaned = raw.trim().replace("\"", "")
            for (fmt in dateFormats) {
                runCatching { return fmt.parse(cleaned)?.time ?: System.currentTimeMillis() }
            }
            return System.currentTimeMillis()
        }

        fun parseAmount(raw: String): Double {
            return raw.replace("\"", "").replace(",", "").replace("₹", "").trim().toDoubleOrNull() ?: 0.0
        }

        val added = mutableListOf<TransactionEntity>()
        var skipped = 0
        val lines = csvText.lines().filter { it.isNotBlank() }

        for (lineIndex in 1 until lines.size) { // skip header
            val cols = splitCsvRow(lines[lineIndex])
            val maxRequired = maxOf(dateCol, descCol, debitCol, creditCol)
            if (cols.size <= maxRequired) continue

            val dateMillis = parseDate(cols[dateCol])
            val desc = cols[descCol].replace("\"", "").trim().ifBlank { "Imported Entry" }
            val debit = parseAmount(cols[debitCol])
            val credit = parseAmount(cols[creditCol])

            val (type, amount) = when {
                debit > 0.0 -> "EXPENSE" to debit
                credit > 0.0 -> "INCOME" to credit
                else -> continue
            }

            val dedupKey = "${dayKey(dateMillis)}|${amount.roundToLong()}|${desc.lowercase().take(24)}"
            if (existingKeys.contains(dedupKey)) {
                skipped++
                continue
            }
            existingKeys.add(dedupKey)
            added.add(
                TransactionEntity(
                    type = type,
                    amount = amount,
                    category = autoCategorizeTransaction(desc, type != "INCOME", existing)
                        ?: if (type == "INCOME") "Other Income" else "Other",
                    merchantOrNote = desc,
                    dateMillis = dateMillis,
                    accountId = targetAccountId,
                    referenceId = "CSV-$lineIndex"
                )
            )
        }
        return added to skipped
    }

    private fun splitCsvRow(row: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in row) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }

    /**
     * Smart auto-categorization engine for Expenses & Income.
     * 1) Checks user's past transaction history for exact or partial merchant match.
     * 2) Applies rich Indian & global keyword/merchant rules.
     * Returns null when no confident match is found (so caller can keep current choice or fallback to "Other").
     */
    fun autoCategorizeTransaction(
        description: String,
        isExpense: Boolean,
        pastTransactions: List<TransactionEntity> = emptyList()
    ): String? {
        val cleaned = description.trim()
        if (cleaned.length < 2) return null
        val lower = cleaned.lowercase(Locale.US)
        val targetType = if (isExpense) "EXPENSE" else "INCOME"

        // 1. Learn from user's own history first (ignore generic "Other"/"General")
        if (pastTransactions.isNotEmpty() && cleaned.length >= 3) {
            val typed = pastTransactions.filter {
                it.type == targetType &&
                    it.merchantOrNote.isNotBlank() &&
                    !it.category.equals("Other", ignoreCase = true) &&
                    !it.category.equals("Other Income", ignoreCase = true) &&
                    !it.category.equals("General", ignoreCase = true)
            }
            val exact = typed.filter { it.merchantOrNote.trim().equals(cleaned, ignoreCase = true) }
            if (exact.isNotEmpty()) {
                return exact.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key
            }
            val partial = typed.filter {
                val noteL = it.merchantOrNote.trim().lowercase(Locale.US)
                noteL.length >= 3 && (lower.contains(noteL) || noteL.contains(lower))
            }
            if (partial.isNotEmpty()) {
                return partial.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key
            }
        }

        // 2. Deterministic keyword rules
        if (!isExpense) {
            val incomeRules: List<Pair<String, List<String>>> = listOf(
                "DA Arrear" to listOf("da arrear", "arrear", "dearness"),
                "Salary" to listOf("salary", "sal ", "payroll", "stipend", "wages", "pay slip", "monthly pay", "pension"),
                "Interest income" to listOf("interest", "int.", "int ", "fd int", "rd int", "sb int", "savings int"),
                "Dividend" to listOf("dividend", "div ", "ach cr div"),
                "Rental income" to listOf("rent received", "rental", "tenant", "lease"),
                "Bonus" to listOf("bonus", "incentive", "reward", "honorarium", "commission", "prize"),
                "Reimbursement" to listOf("reimburse", "claim", "ta/da", "allowance", "medical claim", "conveyance"),
                "Returned Purchase" to listOf("refund", "cashback", "cash back", "reversal", "return", "cb "),
                "Investment" to listOf("redemption", "maturity", "fd mature", "rd mature", "stock sale", "mf sale", "crypto sell", "zerodha", "groww")
            )
            for ((cat, keywords) in incomeRules) {
                if (keywords.any { lower.contains(it) }) return cat
            }
            return null
        }

        val expenseRules: List<Pair<String, List<String>>> = listOf(
            "Food & Dining" to listOf(
                "swiggy", "zomato", "domino", "pizza", "burger", "kfc", "mcdonald", "subway",
                "starbucks", "cafe", "coffee", "tea", "chai", "restaurant", "hotel food", "dining",
                "biryani", "bakery", "sweets", "haldiram", "bikaner", "barbeque", "lunch", "dinner",
                "breakfast", "snacks", "canteen", "mess", "tiffin", "ice cream", "juice", "eats", "food"
            ),
            "Groceries" to listOf(
                "blinkit", "zepto", "instamart", "bigbasket", "big basket", "dmart", "d-mart",
                "jiomart", "reliance fresh", "reliance smart", "more supermarket", "spencer",
                "milk", "amul", "mother dairy", "dairy", "vegetable", "sabzi", "fruit", "kirana",
                "grocery", "groceries", "supermarket", "ration", "atta", "rice", "bread", "eggs", "paneer", "meat", "fish"
            ),
            "Fuel & Commute" to listOf(
                "petrol", "diesel", "cng", "fuel", "hpcl", "iocl", "bpcl", "indian oil", "bharat petroleum",
                "nayara", "shell", "uber", "ola", "rapido", "auto", "cab", "taxi", "metro", "dmrc",
                "bus", "local train", "fastag", "toll", "parking", "puncture", "service center", "bike", "car wash"
            ),
            "Bills & Utilities" to listOf(
                "electricity", "bescom", "tata power", "adani elec", "bses", "mseb", "uppcl", "power bill",
                "water bill", "jal board", "gas", "indane", "hp gas", "bharat gas", "igl", "mgl", "png", "lpg",
                "jio", "airtel", "vi ", "vodafone", "bsnl", "broadband", "act fibernet", "wifi", "internet",
                "recharge", "postpaid", "prepaid", "dth", "tata play", "dish tv", "mobile bill", "utility", "bill"
            ),
            "Rent & Home" to listOf(
                "rent", "house rent", "flat rent", "pg ", "hostel", "maintenance", "society",
                "maid", "cook", "plumber", "electrician", "carpenter", "urban company", "furniture",
                "ikea", "repair", "paint", "hardware", "home", "laundry", "dry clean"
            ),
            "Shopping" to listOf(
                "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "tatacliq", "croma",
                "reliance digital", "vijay sales", "decathlon", "zara", "h&m", "uniqlo", "westside",
                "pantaloons", "shoppers stop", "max fashion", "lifestyle", "bata", "nike", "adidas",
                "shoes", "clothes", "shirt", "jeans", "watch", "gift", "electronics", "mall", "shopping"
            ),
            "Health & Medical" to listOf(
                "pharmacy", "medical", "medicine", "apollo", "1mg", "pharmeasy", "netmeds", "medplus",
                "hospital", "clinic", "doctor", "dr ", "dentist", "dental", "lab", "pathology",
                "lal path", "thyrocare", "scan", "x-ray", "mri", "checkup", "gym", "cult.fit", "health", "insurance"
            ),
            "Travel" to listOf(
                "irctc", "rail", "train", "indigo", "air india", "vistara", "akasa", "spicejet",
                "flight", "airline", "makemytrip", "mmt", "goibibo", "yatra", "easemytrip", "cleartrip",
                "redbus", "abhibus", "oyo", "airbnb", "booking.com", "agoda", "hotel", "resort", "trip", "vacation", "visa"
            ),
            "Entertainment" to listOf(
                "bookmyshow", "pvr", "inox", "cinepolis", "movie", "cinema", "netflix", "prime video",
                "hotstar", "jiohotstar", "sonyliv", "zee5", "spotify", "youtube premium", "apple music",
                "steam", "playstation", "xbox", "game", "gaming", "concert", "club", "pub", "bar", "bowling"
            ),
            "Education" to listOf(
                "school", "college", "university", "tuition", "coaching", "fees", "exam", "udemy",
                "coursera", "unacademy", "byju", "allen", "pw ", "physics wallah", "book", "books",
                "stationery", "notebook", "pen ", "xerox", "print", "course", "library"
            ),
            "EMI & Loans" to listOf(
                "emi", "loan", "home loan", "car loan", "personal loan", "bajaj finserv", "credit card",
                "card bill", "cred ", "slice", "simpl", "lazypay", "installment", "mortgage", "repayment"
            ),
            "Investment" to listOf(
                "sip", "mutual fund", "zerodha", "groww", "upstox", "kite", "coin", "kuvera", "angel one",
                "dhan", "nps", "ppf", "epf", "rd ", "recurring deposit", "fd ", "fixed deposit", "gold",
                "silver", "sovereign", "sgb", "crypto", "bitcoin", "usdt", "xrp", "binance", "coindcx", "stocks", "demat"
            )
        )
        for ((cat, keywords) in expenseRules) {
            if (keywords.any { lower.contains(it) }) return cat
        }
        return null
    }

    fun dayKey(millis: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    fun formatDateDdMmYyyy(millis: Long): String = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date(millis))

    fun formatMonthYear(year: Int, month: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM yyyy", Locale.US).format(cal.time)
    }

    /**
     * Multi-currency formatting: uses Indian Lakh/Crore grouping for INR and standard 3-digit grouping for other currencies.
     * Automatically masks when privacy mode is active.
     */
    fun formatCompactInr(amount: Double, masked: Boolean = false): String =
        formatInr(amount, masked = masked, showDecimals = false)

    fun formatInr(amount: Double, masked: Boolean = false, showDecimals: Boolean = false): String {
        val sym = activeCurrencySymbol
        if (masked) return "$sym •••••"
        val sign = if (amount < 0) "-" else ""
        val absVal = abs(amount)
        val whole = if (showDecimals) absVal.toLong() else absVal.roundToLong()
        val frac = if (showDecimals) {
            val cents = ((absVal - whole) * 100.0).roundToLong().coerceIn(0, 99)
            ".%02d".format(cents)
        } else ""

        val str = whole.toString()
        val formatted = if (str.length <= 3) {
            str
        } else if (activeCurrencyCode == "INR") {
            val last3 = str.takeLast(3)
            val rest = str.dropLast(3)
            val sb = StringBuilder()
            var count = 0
            for (i in rest.length - 1 downTo 0) {
                sb.append(rest[i])
                count++
                if (count % 2 == 0 && i != 0) sb.append(',')
            }
            sb.reverse().toString() + "," + last3
        } else {
            val sb = StringBuilder()
            var count = 0
            for (i in str.length - 1 downTo 0) {
                sb.append(str[i])
                count++
                if (count % 3 == 0 && i != 0) sb.append(',')
            }
            sb.reverse().toString()
        }
        return "${sign}$sym$formatted$frac"
    }

    fun compactInr(amount: Double, masked: Boolean = false): String {
        val sym = activeCurrencySymbol
        if (masked) return "$sym ••••"
        val sign = if (amount < 0) "-" else ""
        val absVal = abs(amount)
        return if (activeCurrencyCode == "INR") {
            when {
                absVal >= 1_00_00_000.0 -> "${sign}$sym%.2fCr".format(absVal / 1_00_00_000.0)
                absVal >= 1_00_000.0 -> "${sign}$sym%.2fL".format(absVal / 1_00_000.0)
                absVal >= 1_000.0 -> "${sign}$sym%.1fK".format(absVal / 1_000.0)
                else -> "${sign}$sym${absVal.roundToLong()}"
            }
        } else {
            when {
                absVal >= 1_000_000_000.0 -> "${sign}$sym%.2fB".format(absVal / 1_000_000_000.0)
                absVal >= 1_000_000.0 -> "${sign}$sym%.2fM".format(absVal / 1_000_000.0)
                absVal >= 1_000.0 -> "${sign}$sym%.1fK".format(absVal / 1_000.0)
                else -> "${sign}$sym${absVal.roundToLong()}"
            }
        }
    }

    fun trimRate(rate: Double): String {
        return if (rate % 1.0 == 0.0) "%.1f".format(rate) else "%.2f".format(rate).trimEnd('0').trimEnd('.')
    }

    /**
     * Capitalizes the very first letter and every first letter immediately after a space.
     * Preserves trailing spaces while the user is typing.
     */
    fun capitalizeAfterSpaces(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var capNext = true
        for (ch in input) {
            if (capNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capNext = false
            } else {
                sb.append(ch)
                if (ch == ' ') capNext = true
            }
        }
        return sb.toString()
    }

    /**
     * Parses customizable family member list (default includes Self, Husband, Wife, Father, Mother).
     */
    fun parseFamilyMembers(csv: String, includeAll: Boolean = false): List<String> {
        val parsed = csv.split("|")
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("All", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .toMutableList()
        if (parsed.isEmpty()) {
            parsed.addAll(listOf("Self", "Husband", "Wife", "Father", "Mother"))
        } else if (parsed.none { it.equals("Self", ignoreCase = true) }) {
            parsed.add(0, "Self")
        }
        return if (includeAll) listOf("All") + parsed else parsed
    }
}

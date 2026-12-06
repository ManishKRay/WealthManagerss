package com.example.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.local.BankAccountEntity
import com.example.data.local.CryptoHoldingEntity
import com.example.data.local.FinancialGoalEntity
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LendingEntryEntity
import com.example.data.local.LoanEntity
import com.example.domain.FinanceCalculators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a structured, multi-page "Family Emergency Wealth Dossier" PDF summarizing all
 * Bank Accounts, Investments (FD/RD/EPF/PPF/SGB/Stocks/MF), Insurance Policies, Active Loans,
 * Financial Goals, Crypto Wallet Addresses, and Nominee details.
 */
object WealthDossierPdfExporter {

    private const val PAGE_WIDTH = 595 // A4 @ 72dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        profileLabel: String,
        bankAccounts: List<BankAccountEntity>,
        investments: List<InvestmentEntity>,
        cryptoHoldings: List<CryptoHoldingEntity>,
        insurancePolicies: List<InsurancePolicyEntity>,
        loans: List<LoanEntity>,
        lendingEntries: List<LendingEntryEntity>,
        goals: List<FinancialGoalEntity>,
        maskSensitive: Boolean
    ): Int = withContext(Dispatchers.IO) {
        val audit = FinanceCalculators.computeWealthAuditSummary(
            bankAccounts = bankAccounts,
            investments = investments,
            cryptoHoldings = cryptoHoldings,
            loans = loans,
            lendingEntries = lendingEntries,
            insurancePolicies = insurancePolicies
        )

        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = MARGIN

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 9f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_HEIGHT - MARGIN - 16f) {
                canvas.drawText("Page $pageNum • Confidential Family Emergency Wealth Dossier", MARGIN, PAGE_HEIGHT - 16f, mutedPaint)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN
            }
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(32f)
            y += 6f
            canvas.drawText(title, MARGIN, y, sectionPaint)
            y += 5f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 13f
        }

        fun drawRow(primary: String, rightValue: String, secondary: String) {
            ensureSpace(28f)
            canvas.drawText(primary.take(66), MARGIN, y, bodyBoldPaint)
            val valWidth = bodyBoldPaint.measureText(rightValue)
            canvas.drawText(rightValue, PAGE_WIDTH - MARGIN - valWidth, y, bodyBoldPaint)
            y += 11f
            canvas.drawText(secondary.take(92), MARGIN, y, mutedPaint)
            y += 14f
        }

        // --- Header Banner ---
        val dateStamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        canvas.drawText("FAMILY EMERGENCY WEALTH DOSSIER", MARGIN, y + 14f, titlePaint)
        y += 28f
        canvas.drawText("Profile: $profileLabel  •  Generated: $dateStamp  •  Confidential Handover Summary", MARGIN, y, subtitlePaint)
        y += 14f

        // Net Worth Summary Box
        canvas.drawRoundRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 58f, 8f, 8f, cardBgPaint)
        canvas.drawText("TRUE NET WORTH: ${FinanceCalculators.formatInr(audit.netWorth, maskSensitive)}", MARGIN + 12f, y + 20f, titlePaint.apply { textSize = 14f })
        canvas.drawText(
            "Total Assets: ${FinanceCalculators.formatInr(audit.totalAssets, maskSensitive)}   |   Total Liabilities: ${FinanceCalculators.formatInr(audit.totalLiabilities, maskSensitive)}",
            MARGIN + 12f,
            y + 37f,
            bodyPaint
        )
        canvas.drawText(
            "Nominee Coverage: ${audit.nomineeCoveredCount}/${audit.totalNomineeTrackable} (${audit.nomineeCoveragePercent}%)   |   Monthly EMIs: ${FinanceCalculators.formatInr(audit.totalMonthlyEmi, maskSensitive)}",
            MARGIN + 12f,
            y + 50f,
            mutedPaint
        )
        y += 72f

        // 1. Bank Accounts & Credit Cards
        drawSectionHeader("1. Bank Accounts, App Wallets & Credit Cards (${bankAccounts.size})")
        if (bankAccounts.isEmpty()) {
            canvas.drawText("No bank accounts recorded.", MARGIN, y, mutedPaint)
            y += 16f
        } else {
            bankAccounts.forEach { acc ->
                val accNum = when {
                    acc.accountNumber.isBlank() -> "N/A"
                    maskSensitive && acc.accountNumber.length > 4 -> "••••${acc.accountNumber.takeLast(4)}"
                    else -> acc.accountNumber
                }
                val nom = acc.nomineeName.ifBlank { "Missing Nominee" }
                val right = FinanceCalculators.formatInr(acc.balance, maskSensitive)
                val sec = "${acc.accountType} • A/c: $accNum • IFSC: ${acc.ifscCode.ifBlank { "-" }} • Holder: ${acc.familyMember} • Nominee: $nom"
                drawRow("${acc.bankName} — ${acc.accountLabel}", right, sec)
            }
        }

        // 2. Investments (FD, RD, EPF/PPF/Govt PF, Stocks, MF, Gold, SGB, Real Estate)
        drawSectionHeader("2. Investments, FDs, EPF/PPF, SGB, Stocks & Gold (${investments.size})")
        if (investments.isEmpty()) {
            canvas.drawText("No investments recorded.", MARGIN, y, mutedPaint)
            y += 16f
        } else {
            investments.forEach { inv ->
                val eff = FinanceCalculators.investmentEffectiveValue(inv)
                val mat = if (inv.maturityDateMillis > 0L) FinanceCalculators.formatDateDdMmYyyy(inv.maturityDateMillis) else "-"
                val nom = inv.nomineeName.ifBlank { "Missing Nominee" }
                val sec = "${inv.assetClass} • ${inv.bankOrInstitutionName} • Rate ${inv.interestRate}% • Mat: $mat • Nominee: $nom"
                drawRow(inv.name, FinanceCalculators.formatInr(eff, maskSensitive), sec)
            }
        }

        // 3. Insurance Policies
        drawSectionHeader("3. Insurance Policies (${insurancePolicies.size})")
        if (insurancePolicies.isEmpty()) {
            canvas.drawText("No insurance policies recorded.", MARGIN, y, mutedPaint)
            y += 16f
        } else {
            insurancePolicies.forEach { pol ->
                val ren = if (pol.nextRenewalMillis > 0L) FinanceCalculators.formatDateDdMmYyyy(pol.nextRenewalMillis) else "-"
                val nom = pol.nomineeName.ifBlank { "Missing Nominee" }
                val sec = "${pol.policyType} • Policy #: ${pol.policyNumber.ifBlank { "-" }} • Renewal: $ren • Covered: ${pol.coveredMember} • Nominee: $nom"
                drawRow("${pol.insurerName} — ${pol.planName}", "Cover ${FinanceCalculators.compactInr(pol.sumAssured, maskSensitive)}", sec)
            }
        }

        // 4. Active Loans & Liabilities
        drawSectionHeader("4. Active Loans & Liabilities (${loans.size})")
        if (loans.isEmpty()) {
            canvas.drawText("No active loans recorded.", MARGIN, y, mutedPaint)
            y += 16f
        } else {
            loans.forEach { l ->
                val sec = "${l.loanType} Loan • ${l.lenderName} • Rate ${l.interestRate}% • EMI ${FinanceCalculators.compactInr(l.emiAmount, maskSensitive)} (Day ${l.emiDueDay}) • A/c: ${l.accountNumber.ifBlank { "-" }}"
                drawRow(l.loanTitle.ifBlank { "${l.lenderName} ${l.loanType} Loan" }, FinanceCalculators.formatInr(l.outstandingPrincipal, maskSensitive), sec)
            }
        }

        // 5. Crypto Wallets & Addresses
        drawSectionHeader("5. Crypto Holdings & Wallet Addresses (${cryptoHoldings.size})")
        if (cryptoHoldings.isEmpty()) {
            canvas.drawText("No crypto holdings recorded.", MARGIN, y, mutedPaint)
            y += 16f
        } else {
            cryptoHoldings.forEach { c ->
                val price = if (c.currentPriceInr > 0.0) c.currentPriceInr else c.avgBuyPriceInr
                val valInr = c.quantity * price
                val addr = if (c.publicAddress.isBlank()) "-" else if (maskSensitive && c.publicAddress.length > 14) "${c.publicAddress.take(6)}...${c.publicAddress.takeLast(6)}" else c.publicAddress
                val tag = if (c.destinationTag.isNotBlank()) " • Tag: ${c.destinationTag}" else ""
                val nom = c.nomineeName.ifBlank { "Missing Nominee" }
                val sec = "${c.quantity} ${c.symbol} (${c.network.ifBlank { "Native" }}) • Wallet: ${c.walletName} • Addr: $addr$tag • Nominee: $nom"
                drawRow("${c.coinName} (${c.symbol})", FinanceCalculators.formatInr(valInr, maskSensitive), sec)
            }
        }

        // 6. Financial Goals
        if (goals.isNotEmpty()) {
            drawSectionHeader("6. Financial Goals (${goals.size})")
            goals.forEach { g ->
                val cur = FinanceCalculators.resolveGoalCurrentAmount(g, audit)
                val targetDate = if (g.targetDateMillis > 0L) FinanceCalculators.formatDateDdMmYyyy(g.targetDateMillis) else "No date"
                drawRow(
                    g.title,
                    "${FinanceCalculators.compactInr(cur, maskSensitive)} / ${FinanceCalculators.compactInr(g.targetAmount, maskSensitive)}",
                    "Category: ${g.category} • Priority: ${g.priority} • Target: $targetDate"
                )
            }
        }

        canvas.drawText("Page $pageNum • Confidential Family Emergency Wealth Dossier", MARGIN, PAGE_HEIGHT - 16f, mutedPaint)
        pdf.finishPage(page)

        context.contentResolver.openOutputStream(uri)?.use { out ->
            pdf.writeTo(out)
        } ?: throw IllegalStateException("Could not open destination for PDF export.")
        pdf.close()
        pageNum
    }
}

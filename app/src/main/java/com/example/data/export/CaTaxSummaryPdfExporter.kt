package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.local.CapitalGainDividendEntity
import com.example.domain.FinanceCalculators
import com.example.domain.TaxDeductionPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CaTaxSummaryPdfExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        pack: TaxDeductionPack,
        capitalGainsItems: List<CapitalGainDividendEntity>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = PdfDocument()
            var pageNo = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            var canvas = page.canvas
            var y = 44f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(225, 255, 255, 255)
                textSize = 10f
            }
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 118, 110)
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 10f
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8.5f
            }
            val headerBg = Paint().apply { color = Color.rgb(15, 118, 110) }
            val dividerPaint = Paint().apply { color = Color.rgb(226, 232, 240); strokeWidth = 1f }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_H - 42f) {
                    canvas.drawText("Wealth Manager • CA Tax Summary Pack • Page $pageNo", MARGIN, PAGE_H - 18f, mutedPaint)
                    doc.finishPage(page)
                    pageNo++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                    canvas = page.canvas
                    y = 44f
                }
            }

            fun drawRow(label: String, value: String, bold: Boolean = false) {
                ensureSpace(18f)
                val p = if (bold) boldPaint else bodyPaint
                canvas.drawText(label.take(64), MARGIN, y, p)
                val w = p.measureText(value)
                canvas.drawText(value, PAGE_W - MARGIN - w, y, p)
                y += 16f
            }

            fun drawSection(title: String) {
                ensureSpace(32f)
                y += 8f
                canvas.drawText(title, MARGIN, y, secPaint)
                y += 6f
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, dividerPaint)
                y += 14f
            }

            // Banner Header
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 84f, headerBg)
            canvas.drawText("CA Tax & Deduction Summary (${pack.financialYearLabel})", MARGIN, 36f, titlePaint)
            val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
            canvas.drawText("Generated $stamp • Offline Wealth Manager Report", MARGIN, 58f, subTitlePaint)
            y = 104f

            // 1. Income & TDS Overview
            drawSection("1. Salary Income & Tax Regime Comparison")
            drawRow("Annual Gross Salary (${pack.financialYearLabel})", FinanceCalculators.formatInr(pack.annualGrossSalary), bold = true)
            drawRow("TDS Already Deducted (from Salary Slips)", FinanceCalculators.formatInr(pack.salaryTdsPaid))
            drawRow("Old Tax Regime — Estimated Tax (incl. 4% Cess)", FinanceCalculators.formatInr(pack.taxComparison.oldRegime.totalTax))
            drawRow("New Tax Regime — Estimated Tax (incl. 4% Cess)", FinanceCalculators.formatInr(pack.taxComparison.newRegime.totalTax))
            drawRow(
                "Recommended Regime (${pack.taxComparison.recommendedRegime})",
                "Saves ${FinanceCalculators.formatInr(pack.taxComparison.taxSavings)}",
                bold = true
            )

            // 2. Chapter VI-A Deductions
            drawSection("2. Tax-Saving Deductions Utilization (Old Regime)")
            drawRow(
                "Section 80C Used / Limit (₹1.50L)",
                "${FinanceCalculators.formatInr(pack.sec80CUsed)} / ${FinanceCalculators.formatInr(pack.sec80CLimit)}",
                bold = true
            )
            pack.sec80CBreakdown.forEach { (k, v) ->
                drawRow("   • $k", FinanceCalculators.formatInr(v))
            }
            drawRow("Section 80C Remaining Room (before 31 Mar)", FinanceCalculators.formatInr(pack.sec80CRemaining))
            drawRow(
                "Section 80D Health Insurance Premiums",
                "${FinanceCalculators.formatInr(pack.sec80DUsed)} / ${FinanceCalculators.formatInr(pack.sec80DLimit)}"
            )
            drawRow(
                "Section 80CCD(1B) NPS Contribution",
                "${FinanceCalculators.formatInr(pack.sec80Ccd1bUsed)} / ${FinanceCalculators.formatInr(pack.sec80Ccd1bLimit)}"
            )
            drawRow(
                "Section 24(b) Home Loan Interest Estimate",
                "${FinanceCalculators.formatInr(pack.sec24bHomeLoanInterest)} / ${FinanceCalculators.formatInr(pack.sec24bLimit)}"
            )

            // 3. Capital Gains & Dividends
            drawSection("3. Realized Capital Gains & Dividend Income")
            drawRow("Equity / Equity MF STCG (20% slab)", FinanceCalculators.formatInr(pack.realizedStcgEquity))
            drawRow("Equity / Equity MF LTCG (12.5% above ₹1.25L)", FinanceCalculators.formatInr(pack.realizedLtcgEquity))
            drawRow("Debt / Gold Realized Gains (Slab rate)", FinanceCalculators.formatInr(pack.realizedDebtGoldGain))
            drawRow("Crypto / VDA Realized Gains (30% flat)", FinanceCalculators.formatInr(pack.realizedCryptoGain))
            drawRow("Dividend Income (Taxable at slab)", FinanceCalculators.formatInr(pack.totalDividends))
            drawRow("Estimated Special-Rate Capital Gains Tax", FinanceCalculators.formatInr(pack.estimatedCapitalGainsTax), bold = true)

            if (capitalGainsItems.isNotEmpty()) {
                drawSection("4. Itemized Capital Gains & Dividend Ledger")
                capitalGainsItems.take(40).forEach { item ->
                    val label = if (item.entryType == "DIVIDEND") {
                        "Dividend • ${item.assetName}"
                    } else {
                        "${item.assetClass} • ${item.assetName} (Buy ${FinanceCalculators.formatCompactInr(item.buyValue)} → Sell ${FinanceCalculators.formatCompactInr(item.sellOrDividendValue)})"
                    }
                    val netVal = if (item.entryType == "DIVIDEND") item.sellOrDividendValue else (item.sellOrDividendValue - item.buyValue)
                    drawRow(label, FinanceCalculators.formatInr(netVal))
                }
            }

            canvas.drawText("Wealth Manager • CA Tax Summary Pack • Page $pageNo", MARGIN, PAGE_H - 18f, mutedPaint)
            doc.finishPage(page)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            } ?: error("Unable to open PDF destination")
            doc.close()
        }
    }
}

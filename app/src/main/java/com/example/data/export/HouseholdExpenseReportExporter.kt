package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.local.MemberSpendLimitEntity
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import com.example.domain.HouseholdPlanningEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object HouseholdExpenseReportExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    suspend fun exportCsv(
        context: Context,
        uri: Uri,
        transactions: List<TransactionEntity>
    ): Int = withContext(Dispatchers.IO) {
        val expenses = transactions.filter { it.type == "EXPENSE" }.sortedByDescending { it.dateMillis }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("Date,Member,Category,Description,Tags,Reimbursement,Amount")
        expenses.forEach { tx ->
            val date = dateFmt.format(Date(tx.dateMillis))
            sb.appendLine(
                listOf(
                    csvEsc(date),
                    csvEsc(tx.familyMember.ifBlank { "Self" }),
                    csvEsc(tx.category),
                    csvEsc(tx.merchantOrNote),
                    csvEsc(tx.tags),
                    csvEsc(tx.reimbursementStatus),
                    "%.2f".format(Locale.US, tx.amount)
                ).joinToString(",")
            )
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Unable to open destination file for CSV export.")
        expenses.size
    }

    suspend fun exportPdf(
        context: Context,
        uri: Uri,
        periodLabel: String,
        transactions: List<TransactionEntity>,
        memberLimits: List<MemberSpendLimitEntity>,
        familyMembers: List<String>
    ): Int = withContext(Dispatchers.IO) {
        val expenses = transactions.filter { it.type == "EXPENSE" }.sortedByDescending { it.dateMillis }
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 118, 110)
            style = Paint.Style.FILL
        }
        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 250, 245)
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
            textSize = 9f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - MARGIN) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN
            }
        }

        // Header banner
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 60f, headerPaint)
        canvas.drawText("Household Expense Report", MARGIN + 14f, y + 26f, whiteTitle)
        val genDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        canvas.drawText("Period: $periodLabel  •  Generated: $genDate", MARGIN + 14f, y + 46f, whiteSub)
        y += 78f

        // Summary KPIs
        val totalSpent = expenses.sumOf { it.amount }
        val reimb = HouseholdPlanningEngine.computeReimbursementSummary(expenses)
        canvas.drawText("Summary", MARGIN, y, sectionPaint)
        y += 16f
        canvas.drawText(
            "Total Expenses: ${FinanceCalculators.formatCompactInr(totalSpent)}   |   Entries: ${expenses.size}   |   Pending Claims: ${FinanceCalculators.formatCompactInr(reimb.pendingAmount)}",
            MARGIN,
            y,
            boldPaint
        )
        y += 18f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 18f

        // Member-wise Breakdown
        canvas.drawText("Member-Wise Spend Breakdown", MARGIN, y, sectionPaint)
        y += 16f
        val limitMap = memberLimits.associate { it.memberName.lowercase() to it.monthlyLimit }
        val byMember = expenses.groupBy { it.familyMember.ifBlank { "Self" } }
            .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
            .toList()
            .sortedByDescending { it.second.first }

        if (byMember.isEmpty()) {
            canvas.drawText("No expenses recorded in this period.", MARGIN, y, mutedPaint)
            y += 16f
        } else {
            byMember.forEach { (member, pair) ->
                ensureSpace(16f)
                val (amt, cnt) = pair
                val pct = if (totalSpent > 0.0) (amt / totalSpent) * 100.0 else 0.0
                val lim = limitMap[member.lowercase()] ?: 0.0
                val limText = if (lim > 0.0) " (Limit: ${FinanceCalculators.formatCompactInr(lim)})" else ""
                canvas.drawText(member, MARGIN, y, boldPaint)
                canvas.drawText(
                    "${FinanceCalculators.formatCompactInr(amt)} • ${"%.1f".format(Locale.US, pct)}% • $cnt entries$limText",
                    MARGIN + 130f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
        }

        y += 8f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 18f

        // Category-wise Breakdown
        ensureSpace(40f)
        canvas.drawText("Category-Wise Breakdown", MARGIN, y, sectionPaint)
        y += 16f
        val byCat = expenses.groupBy { it.category.ifBlank { "General" } }
            .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
            .toList()
            .sortedByDescending { it.second.first }

        byCat.forEach { (cat, pair) ->
            ensureSpace(16f)
            val (amt, cnt) = pair
            val pct = if (totalSpent > 0.0) (amt / totalSpent) * 100.0 else 0.0
            canvas.drawText(cat.take(24), MARGIN, y, boldPaint)
            canvas.drawText(
                "${FinanceCalculators.formatCompactInr(amt)}  (${"%.1f".format(Locale.US, pct)}% • $cnt tx)",
                MARGIN + 170f,
                y,
                bodyPaint
            )
            y += 15f
        }

        y += 10f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 18f

        // Itemized Ledger
        ensureSpace(40f)
        canvas.drawText("Itemized Expense Ledger (${expenses.size} entries)", MARGIN, y, sectionPaint)
        y += 16f
        canvas.drawText("Date", MARGIN, y, boldPaint)
        canvas.drawText("Member", MARGIN + 65f, y, boldPaint)
        canvas.drawText("Category & Note", MARGIN + 135f, y, boldPaint)
        canvas.drawText("Amount", PAGE_WIDTH - MARGIN - 75f, y, boldPaint)
        y += 8f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 13f

        val txDateFmt = SimpleDateFormat("dd MMM yy", Locale.US)
        expenses.take(250).forEach { tx ->
            ensureSpace(16f)
            canvas.drawText(txDateFmt.format(Date(tx.dateMillis)), MARGIN, y, mutedPaint)
            canvas.drawText(tx.familyMember.ifBlank { "Self" }.take(10), MARGIN + 65f, y, bodyPaint)
            val notePart = buildString {
                append(tx.category)
                if (tx.merchantOrNote.isNotBlank()) append(" — ${tx.merchantOrNote}")
                if (tx.tags.isNotBlank()) append(" ${tx.tags}")
                if (tx.reimbursementStatus != "NONE") append(" [${tx.reimbursementStatus}]")
            }.take(46)
            canvas.drawText(notePart, MARGIN + 135f, y, bodyPaint)
            canvas.drawText(
                FinanceCalculators.formatCompactInr(tx.amount),
                PAGE_WIDTH - MARGIN - 75f,
                y,
                boldPaint
            )
            y += 14f
        }

        pdf.finishPage(page)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            pdf.writeTo(out)
            out.flush()
        } ?: throw IllegalStateException("Unable to open destination file for PDF export.")
        pdf.close()
        expenses.size
    }

    private fun csvEsc(raw: String): String {
        val cleaned = raw.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
        return "\"$cleaned\""
    }
}

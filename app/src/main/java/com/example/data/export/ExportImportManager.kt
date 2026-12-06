package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Xml
import com.example.data.local.BankAccountEntity
import com.example.data.local.DaArrearEntity
import com.example.data.local.ExtraIncomeEntity
import com.example.data.local.SalaryEntryEntity
import com.example.data.local.SalaryMemberEntity
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.roundToLong

data class SalaryCsvImportResult(
    val salaries: List<SalaryEntryEntity>,
    val arrears: List<DaArrearEntity>,
    val extras: List<ExtraIncomeEntity>,
    val joiningDateMillis: Long = 0L,
    val designation: String = ""
)

object ExportImportManager {

    private fun csvEscape(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(',') || cleaned.contains('"')) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else cleaned
    }

    /**
     * Exports transactions to a clean RFC-4180 CSV file at the SAF destination URI.
     */
    suspend fun exportTransactionsToCsv(
        context: Context,
        uri: Uri,
        transactions: List<TransactionEntity>,
        accountsById: Map<Long, BankAccountEntity>
    ): Int = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        sb.appendLine("Date,Type,Category,MerchantOrNote,AmountINR,Account,Profile,FamilyMember,Reference")
        transactions.forEach { tx ->
            val dateStr = FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis)
            val accName = accountsById[tx.accountId]?.let { "${it.bankName} (${it.accountLabel})" } ?: "Unassigned"
            sb.appendLine(
                listOf(
                    csvEscape(dateStr),
                    csvEscape(tx.type),
                    csvEscape(tx.category),
                    csvEscape(tx.merchantOrNote),
                    "%.2f".format(Locale.US, tx.amount),
                    csvEscape(accName),
                    csvEscape(tx.profileTag),
                    csvEscape(tx.familyMember),
                    csvEscape(tx.referenceId)
                ).joinToString(",")
            )
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Could not open CSV output file.")
        transactions.size
    }

    /**
     * Generates a clean, multi-page A4 PDF financial statement using native Android PdfDocument.
     */
    suspend fun exportTransactionsToPdf(
        context: Context,
        uri: Uri,
        reportTitle: String,
        transactions: List<TransactionEntity>,
        accountsById: Map<Long, BankAccountEntity>
    ): Int = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            val pageWidth = 595 // A4 width in pt
            val pageHeight = 842 // A4 height in pt
            val margin = 34f
            val rowHeight = 20f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0A2520")
                textSize = 18f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val headerBgPaint = Paint().apply { color = Color.parseColor("#0F9D76") }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val creditPaint = Paint(bodyPaint).apply {
                color = Color.parseColor("#15803D")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val debitPaint = Paint(bodyPaint).apply {
                color = Color.parseColor("#B91C1C")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val stripePaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }

            val totalIncome = transactions.filter { it.type == "INCOME" }.sumOf { it.amount }
            val totalExpense = transactions.filter { it.type == "EXPENSE" }.sumOf { it.amount }
            val net = totalIncome - totalExpense
            val generatedAt = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.US).format(Date())

            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            var page = pdf.startPage(pageInfo)
            var canvas = page.canvas

            fun drawHeader(isFirstPage: Boolean): Float {
                var y = 44f
                canvas.drawText("Wealth Manager — $reportTitle", margin, y, titlePaint)
                y += 16f
                canvas.drawText("Generated: $generatedAt  •  Page $pageNum", margin, y, subPaint)
                y += 16f

                if (isFirstPage) {
                    val summary = "Income: ${FinanceCalculators.formatInr(totalIncome)}   |   " +
                        "Expense: ${FinanceCalculators.formatInr(totalExpense)}   |   " +
                        "Net: ${FinanceCalculators.formatInr(net)}   |   Entries: ${transactions.size}"
                    canvas.drawText(summary, margin, y, bodyPaint)
                    y += 18f
                }

                canvas.drawRect(margin, y, pageWidth - margin, y + 22f, headerBgPaint)
                val textY = y + 14.5f
                canvas.drawText("Date", margin + 6f, textY, headerTextPaint)
                canvas.drawText("Type", margin + 74f, textY, headerTextPaint)
                canvas.drawText("Category", margin + 132f, textY, headerTextPaint)
                canvas.drawText("Merchant / Note", margin + 236f, textY, headerTextPaint)
                canvas.drawText("Account", margin + 392f, textY, headerTextPaint)
                canvas.drawText("Amount", pageWidth - margin - 66f, textY, headerTextPaint)
                return y + 26f
            }

            var cursorY = drawHeader(isFirstPage = true)

            if (transactions.isEmpty()) {
                canvas.drawText("No transactions recorded in this view.", margin + 6f, cursorY + 18f, subPaint)
            } else {
                transactions.forEachIndexed { idx, tx ->
                    if (cursorY + rowHeight > pageHeight - 40f) {
                        pdf.finishPage(page)
                        pageNum++
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                        page = pdf.startPage(pageInfo)
                        canvas = page.canvas
                        cursorY = drawHeader(isFirstPage = false)
                    }

                    if (idx % 2 == 1) {
                        canvas.drawRect(margin, cursorY - 2f, pageWidth - margin, cursorY + rowHeight - 2f, stripePaint)
                    }
                    val textY = cursorY + 12f
                    val accCode = accountsById[tx.accountId]?.bankCode ?: "-"
                    val amtPaint = if (tx.type == "INCOME") creditPaint else if (tx.type == "EXPENSE") debitPaint else bodyPaint
                    val sign = if (tx.type == "INCOME") "+" else if (tx.type == "EXPENSE") "-" else ""

                    canvas.drawText(FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis), margin + 6f, textY, bodyPaint)
                    canvas.drawText(tx.type.take(7), margin + 74f, textY, bodyPaint)
                    canvas.drawText(tx.category.take(16), margin + 132f, textY, bodyPaint)
                    canvas.drawText(tx.merchantOrNote.take(26), margin + 236f, textY, bodyPaint)
                    canvas.drawText(accCode.take(10), margin + 392f, textY, bodyPaint)
                    canvas.drawText("$sign${FinanceCalculators.formatInr(tx.amount)}", pageWidth - margin - 74f, textY, amtPaint)

                    canvas.drawLine(margin, cursorY + rowHeight - 2f, pageWidth - margin, cursorY + rowHeight - 2f, dividerPaint)
                    cursorY += rowHeight
                }
            }

            pdf.finishPage(page)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                pdf.writeTo(out)
                out.flush()
            } ?: throw IllegalStateException("Could not open PDF output file.")
            transactions.size
        } finally {
            pdf.close()
        }
    }

    /**
     * Exports complete Salary + DA Arrear + Extra/Miscellaneous Income report for a member to CSV
     * with live Excel / Google Sheets auto-formulas in every calculated and summary cell.
     * Matches the exact column layout of Monthly Salary & Income Tracker, DA Arrear Audit Ledger,
     * and Extra & Miscellaneous Income Ledger — and round-trips seamlessly via [importSalaryBundleFromCsv].
     */
    suspend fun exportSalaryBundleToCsv(
        context: Context,
        uri: Uri,
        member: SalaryMemberEntity?,
        memberLabel: String,
        salaries: List<SalaryEntryEntity>,
        arrears: List<DaArrearEntity>,
        extras: List<ExtraIncomeEntity>
    ): Int = withContext(Dispatchers.IO) {
        val sortedSalaries = salaries.sortedWith(compareBy<SalaryEntryEntity> { it.year }.thenBy { it.month })
        val joinStr = if ((member?.joiningDateMillis ?: 0L) > 0L) {
            FinanceCalculators.formatDateDdMmYyyy(member!!.joiningDateMillis)
        } else "Not Set"

        fun fmt2(v: Double): String = "%.2f".format(Locale.US, v)
        fun fmtRate(v: Double): String = if (v % 1.0 == 0.0) "%.1f".format(Locale.US, v) else "%.2f".format(Locale.US, v)
        fun joinRow(cells: List<String>): String = cells.joinToString(",") { csvEscape(it) }

        val rows = mutableListOf<String>()
        // Row 1: Title
        rows.add(joinRow(listOf("WEALTH MANAGER — SALARY & CAREER EARNINGS REPORT (AUTO-FORMULA EDITION)")))
        // Row 2: Member Metadata
        rows.add(
            joinRow(
                listOf(
                    "Member", memberLabel,
                    "Relation", member?.relation ?: "Self",
                    "Designation", member?.designation ?: "",
                    "Joining Date", joinStr
                )
            )
        )
        // Row 3 & Row 4: Placeholders for top-level live KPI formulas (filled once total row indices are known)
        val kpiGrandRowIdx = rows.size // 0-based index (Row 3 in sheet)
        rows.add("")
        val kpiCareerRowIdx = rows.size // 0-based index (Row 4 in sheet)
        rows.add("")
        // Row 5: Blank separator
        rows.add("")

        // Section 1: Monthly Salary & Income Tracker
        rows.add(joinRow(listOf("=== MONTHLY SALARY & INCOME TRACKER ===")))
        rows.add(
            joinRow(
                listOf(
                    "S.No", "Month & Year", "Date of Credit", "Basic Pay", "DA %", "DA Amount",
                    "HRA", "TA", "Medical", "Gross Earnings", "Cumulative Gross",
                    "NPS (Employee 10%)", "TDS (Income Tax)", "Prof. Tax (PT)", "GIS / Ins.", "Other Ded.",
                    "Total Deductions", "Net In-Hand Received", "Cumulative In-Hand",
                    "NPS Employer (14%)", "Total Sum / CTC", "Cumulative Total Sum"
                )
            )
        )
        val salStartRow = rows.size + 1 // 1-based Excel/Sheets row number
        sortedSalaries.forEachIndexed { idx, row ->
            val r = rows.size + 1
            val c = FinanceCalculators.computeSalary(row)
            val creditStr = if (row.creditDateMillis > 0L) FinanceCalculators.formatDateDdMmYyyy(row.creditDateMillis) else ""
            val empNpsFormula = if (row.employeeNpsPercent <= 0.0) {
                "0.00"
            } else {
                "=ROUND((D$r+F$r)*${fmtRate(row.employeeNpsPercent)}/100,0)"
            }
            val emprNpsFormula = if (row.employerNpsPercent <= 0.0) {
                "0.00"
            } else {
                "=ROUND((D$r+F$r)*${fmtRate(row.employerNpsPercent)}/100,0)"
            }
            rows.add(
                joinRow(
                    listOf(
                        (idx + 1).toString(),                               // A: S.No
                        FinanceCalculators.formatMonthYear(row.year, row.month), // B: Month & Year
                        creditStr,                                          // C: Date of Credit
                        fmt2(c.basicPay),                                   // D: Basic Pay
                        fmtRate(row.daPercent),                             // E: DA %
                        "=ROUND(D$r*E$r/100,2)",                            // F: DA Amount
                        fmt2(c.hraAmount),                                  // G: HRA
                        fmt2(c.taAmount),                                   // H: TA
                        fmt2(c.medicalAllowance),                           // I: Medical
                        "=D$r+F$r+G$r+H$r+I$r",                             // J: Gross Earnings
                        "=SUM(\$J\$$salStartRow:J$r)",                      // K: Cumulative Gross
                        empNpsFormula,                                      // L: NPS (Employee)
                        fmt2(c.tdsAmount),                                  // M: TDS
                        fmt2(c.profTaxAmount),                              // N: Prof. Tax
                        fmt2(c.gisInsAmount),                               // O: GIS / Ins.
                        fmt2(c.otherDeductions),                            // P: Other Ded.
                        "=L$r+M$r+N$r+O$r+P$r",                             // Q: Total Deductions
                        "=J$r-Q$r",                                         // R: Net In-Hand Received
                        "=SUM(\$R\$$salStartRow:R$r)",                      // S: Cumulative In-Hand
                        emprNpsFormula,                                     // T: NPS Employer
                        "=J$r+T$r",                                         // U: Total Sum / CTC
                        "=SUM(\$U\$$salStartRow:U$r)"                       // V: Cumulative Total Sum
                    )
                )
            )
        }
        val salEndRow = rows.size // 1-based last data row (equals salStartRow - 1 if empty)
        val salTotalRow = rows.size + 1
        if (sortedSalaries.isNotEmpty()) {
            rows.add(
                joinRow(
                    listOf(
                        "", "Total Career Sum", "",
                        "=SUM(D$salStartRow:D$salEndRow)", "",
                        "=SUM(F$salStartRow:F$salEndRow)",
                        "=SUM(G$salStartRow:G$salEndRow)",
                        "=SUM(H$salStartRow:H$salEndRow)",
                        "=SUM(I$salStartRow:I$salEndRow)",
                        "=SUM(J$salStartRow:J$salEndRow)", "",
                        "=SUM(L$salStartRow:L$salEndRow)",
                        "=SUM(M$salStartRow:M$salEndRow)",
                        "=SUM(N$salStartRow:N$salEndRow)",
                        "=SUM(O$salStartRow:O$salEndRow)",
                        "=SUM(P$salStartRow:P$salEndRow)",
                        "=SUM(Q$salStartRow:Q$salEndRow)",
                        "=SUM(R$salStartRow:R$salEndRow)", "",
                        "=SUM(T$salStartRow:T$salEndRow)",
                        "=SUM(U$salStartRow:U$salEndRow)", ""
                    )
                )
            )
        } else {
            rows.add(joinRow(listOf("", "Total Career Sum", "", "0.00", "", "0.00", "0.00", "0.00", "0.00", "0.00", "", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "", "0.00", "0.00", "")))
        }
        rows.add("")

        // Section 2: DA Arrear & Retrospective Pay Audit Ledger
        rows.add(joinRow(listOf("=== DA ARREAR & RETROSPECTIVE PAY AUDIT LEDGER ===")))
        val arrSummaryRowIdx = rows.size
        rows.add("") // placeholder for live summary formulas referencing arrTotalRow
        rows.add(
            joinRow(
                listOf(
                    "S.No", "Arrear Event & Pay Level", "For Which Months", "Date of Credit", "Status",
                    "Received DA %", "Announced DA %", "DA % Difference", "Gross DA Arrear",
                    "NPS Deduction (10%)", "Net Arrear In-Hand", "NPS Contribution (Employer 14%)"
                )
            )
        )
        val arrStartRow = rows.size + 1
        arrears.forEachIndexed { idx, a ->
            val r = rows.size + 1
            val c = FinanceCalculators.computeDaArrear(a)
            val dateStr = if (a.status == "CREDITED" && a.creditDateMillis > 0L) {
                FinanceCalculators.formatDateDdMmYyyy(a.creditDateMillis)
            } else "Pending"
            val empNpsCell = when {
                a.employeeNpsOverride >= 0.0 -> fmt2(a.employeeNpsOverride)
                a.employeeNpsPercent <= 0.0 -> "0.00"
                else -> "=ROUND(I$r*${fmtRate(a.employeeNpsPercent)}/100,0)"
            }
            val emprNpsCell = when {
                a.employerNpsOverride >= 0.0 -> fmt2(a.employerNpsOverride)
                a.employerNpsPercent <= 0.0 -> "0.00"
                else -> "=ROUND(I$r*${fmtRate(a.employerNpsPercent)}/100,0)"
            }
            rows.add(
                joinRow(
                    listOf(
                        (idx + 1).toString(),                             // A
                        a.eventTitle,                                     // B
                        a.periodLabel.ifBlank { "${a.monthsCovered} Months" }, // C
                        dateStr,                                          // D
                        a.status,                                         // E
                        fmtRate(a.receivedDaPercent),                     // F
                        fmtRate(a.announcedDaPercent),                    // G
                        "=G$r-F$r",                                       // H: DA % Difference
                        fmt2(c.grossArrear),                              // I: Gross DA Arrear
                        empNpsCell,                                       // J: NPS Deduction (10%)
                        "=I$r-J$r",                                       // K: Net Arrear In-Hand
                        emprNpsCell                                       // L: NPS Contribution (Employer 14%)
                    )
                )
            )
        }
        val arrEndRow = rows.size
        val arrTotalRow = rows.size + 1
        if (arrears.isNotEmpty()) {
            rows.add(
                joinRow(
                    listOf(
                        "", "Total DA Arrears", "", "", "", "", "", "",
                        "=SUM(I$arrStartRow:I$arrEndRow)",
                        "=SUM(J$arrStartRow:J$arrEndRow)",
                        "=SUM(K$arrStartRow:K$arrEndRow)",
                        "=SUM(L$arrStartRow:L$arrEndRow)"
                    )
                )
            )
        } else {
            rows.add(joinRow(listOf("", "Total DA Arrears", "", "", "", "", "", "", "0.00", "0.00", "0.00", "0.00")))
        }
        rows[arrSummaryRowIdx] = joinRow(
            listOf(
                "Total Gross Arrears", "=I$arrTotalRow",
                "Total NPS Ded (10%)", "=J$arrTotalRow",
                "Net Arrear In-Hand", "=K$arrTotalRow",
                "Total Employer NPS (14%)", "=L$arrTotalRow"
            )
        )
        rows.add("")

        // Section 3: Extra & Miscellaneous Income Ledger
        rows.add(joinRow(listOf("=== EXTRA & MISCELLANEOUS INCOME LEDGER ===")))
        val extSummaryRowIdx = rows.size
        rows.add("") // placeholder for live summary formulas
        rows.add(
            joinRow(
                listOf(
                    "S.No", "Date of Credit", "Amount (INR)", "Category",
                    "For What (Description)", "Payment Mode / Bank Account", "Taxable Status"
                )
            )
        )
        val extStartRow = rows.size + 1
        extras.forEachIndexed { idx, e ->
            rows.add(
                joinRow(
                    listOf(
                        (idx + 1).toString(),
                        FinanceCalculators.formatDateDdMmYyyy(e.creditDateMillis),
                        fmt2(e.amount),
                        e.category,
                        e.description,
                        e.paymentModeOrBank,
                        if (e.isTaxable) "Taxable" else "Exempt"
                    )
                )
            )
        }
        val extEndRow = rows.size
        val extTotalRow = rows.size + 1
        if (extras.isNotEmpty()) {
            rows.add(
                joinRow(
                    listOf(
                        "", "Total Extra Income", "=SUM(C$extStartRow:C$extEndRow)",
                        "", "", "Taxable Total", "=SUMIF(G$extStartRow:G$extEndRow,\"Taxable\",C$extStartRow:C$extEndRow)"
                    )
                )
            )
            rows[extSummaryRowIdx] = joinRow(
                listOf(
                    "Total Extra Income", "=C$extTotalRow",
                    "Transactions", "=COUNTA(C$extStartRow:C$extEndRow)",
                    "Total Taxable", "=G$extTotalRow"
                )
            )
        } else {
            rows.add(joinRow(listOf("", "Total Extra Income", "0.00", "", "", "Taxable Total", "0.00")))
            rows[extSummaryRowIdx] = joinRow(listOf("Total Extra Income", "0.00", "Transactions", "0", "Total Taxable", "0.00"))
        }

        // Fill top-level live KPI formulas referencing exact section total rows
        rows[kpiGrandRowIdx] = joinRow(
            listOf(
                "Grand Total Received (Salary Net + DA Arrear Net + Extra Misc)",
                "=R$salTotalRow+K$arrTotalRow+C$extTotalRow"
            )
        )
        rows[kpiCareerRowIdx] = joinRow(
            listOf(
                "Total Gross Salary", "=J$salTotalRow",
                "Total Deductions", "=Q$salTotalRow",
                "Total Net In-Hand", "=R$salTotalRow",
                "Total Employer NPS", "=T$salTotalRow+L$arrTotalRow",
                "Total NPS Deposit", "=L$salTotalRow+T$salTotalRow+J$arrTotalRow+L$arrTotalRow",
                "Total Career CTC", "=U$salTotalRow+I$arrTotalRow+L$arrTotalRow"
            )
        )

        val content = rows.joinToString("\n") + "\n"
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Could not open Salary CSV output file.")

        sortedSalaries.size + arrears.size + extras.size
    }

    /**
     * Imports Salary, DA Arrear, and Extra/Miscellaneous Income records from either:
     * 1) Wealth Manager's own auto-formula CSV bundle (round-tripping seamlessly even with `=...` formulas), OR
     * 2) Direct CSV or Excel (.xlsx) exports of Google Sheets tabs (Monthly Salary & Income Tracker,
     *    DA Arrear Audit Ledger, Extra & Miscellaneous Income Ledger).
     * Automatically skips empty/zero future placeholder rows (e.g., blank rows through Oct 2060).
     */
    suspend fun importSalaryBundleFromCsv(
        context: Context,
        uri: Uri,
        targetMemberName: String
    ): SalaryCsvImportResult = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected file.")
        if (rawBytes.isEmpty()) throw IllegalStateException("Selected file is empty.")

        // Support both .csv/.tsv and .xlsx (Google Sheets Excel export)
        val tableRows: List<List<String>> = if (rawBytes.size >= 2 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()) {
            extractXlsxRowsAllSheets(rawBytes)
        } else {
            val text = rawBytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            parseCsvToRows(text)
        }

        val salaries = mutableListOf<SalaryEntryEntity>()
        val arrears = mutableListOf<DaArrearEntity>()
        val extras = mutableListOf<ExtraIncomeEntity>()
        var parsedJoiningMillis = 0L
        var parsedDesignation = ""

        var activeSection = 0 // 0=NONE, 1=SALARY, 2=DA_ARREAR, 3=EXTRA
        var colMap = emptyMap<String, Int>()

        for (row in tableRows) {
            if (row.all { it.isBlank() }) continue
            val normalized = row.map { it.trim().lowercase(Locale.US) }
            val joinedLower = normalized.joinToString(" ")

            // Metadata extraction (Member, ..., Designation, ..., Joining Date, dd-MM-yyyy)
            if (activeSection == 0 && normalized.firstOrNull() == "member") {
                for (i in 0 until normalized.size - 1) {
                    if (normalized[i] == "designation" && row[i + 1].isNotBlank()) {
                        parsedDesignation = row[i + 1].trim()
                    }
                    if (normalized[i].contains("joining date") && row[i + 1].isNotBlank()) {
                        parseFlexibleDateMillis(row[i + 1])?.let { parsedJoiningMillis = it }
                    }
                }
                continue
            }

            // Detect section banners
            if (joinedLower.contains("=== monthly salary") || joinedLower.contains("monthly salary & income tracker")) {
                activeSection = 0
                continue
            }
            if (joinedLower.contains("=== da arrear") || joinedLower.contains("da arrear & retrospective")) {
                activeSection = 0
                continue
            }
            if (joinedLower.contains("=== extra & miscellaneous") || joinedLower.contains("extra & miscellaneous income")) {
                activeSection = 0
                continue
            }

            // Detect Salary header row dynamically
            val hasBasicHeader = normalized.any { it.contains("basic pay") || it == "basic" }
            val hasMonthOrDaHeader = normalized.any { it.contains("month") } && normalized.any { it.contains("da %") || it.contains("da%") || it.contains("da amount") }
            if (hasBasicHeader && hasMonthOrDaHeader) {
                colMap = mapSalaryHeaderColumns(normalized)
                activeSection = 1
                continue
            }

            // Detect DA Arrear header row dynamically
            val hasArrearHeader = normalized.any { it.contains("arrear event") || it == "event" || it.contains("gross da arrear") } &&
                normalized.any { it.contains("received da") || it.contains("announced da") || it.contains("gross da") }
            if (hasArrearHeader) {
                colMap = mapArrearHeaderColumns(normalized)
                activeSection = 2
                continue
            }

            // Detect Extra / Misc Income header row dynamically
            val hasExtraHeader = (normalized.any { it.contains("for what") || it.contains("description") } &&
                normalized.any { it.contains("category") || it.contains("taxable") }) ||
                (normalized.any { it.contains("amount") } && normalized.any { it.contains("payment mode") || it.contains("taxable") })
            if (hasExtraHeader) {
                colMap = mapExtraHeaderColumns(normalized)
                activeSection = 3
                continue
            }

            // Skip summary/total rows
            if (normalized.any {
                    it.startsWith("total ") || it == "total" || it.contains("career sum") || it.startsWith("===")
                }
            ) {
                continue
            }

            when (activeSection) {
                1 -> {
                    val monthStr = cell(row, colMap["month"])
                    val ym = parseMonthYearPair(monthStr) ?: continue
                    val creditMillis = parseFlexibleDateMillis(cell(row, colMap["creditDate"])) ?: 0L
                    val basic = parseNumericCell(cell(row, colMap["basic"])) ?: 0.0
                    val daPct = parseNumericCell(cell(row, colMap["daPct"])) ?: 0.0
                    val hra = parseNumericCell(cell(row, colMap["hra"])) ?: 0.0
                    val ta = parseNumericCell(cell(row, colMap["ta"])) ?: 0.0
                    val medical = parseNumericCell(cell(row, colMap["medical"])) ?: 0.0
                    val tds = parseNumericCell(cell(row, colMap["tds"])) ?: 0.0
                    val pt = parseNumericCell(cell(row, colMap["pt"])) ?: 0.0
                    val gis = parseNumericCell(cell(row, colMap["gis"])) ?: 0.0
                    val otherDed = parseNumericCell(cell(row, colMap["otherDed"])) ?: 0.0

                    // Skip blank/zero future rows (e.g., Nov 2026 .. Oct 2060 where Basic Pay == 0 & Date blank)
                    if (basic <= 0.0 && hra <= 0.0 && ta <= 0.0 && medical <= 0.0 && creditMillis == 0L) {
                        continue
                    }

                    val daAmt = (basic * daPct) / 100.0
                    val npsBasis = basic + daAmt
                    val empNpsRaw = cell(row, colMap["empNps"])
                    val emprNpsRaw = cell(row, colMap["emprNps"])

                    val empNpsPct = resolveNpsPercent(empNpsRaw, npsBasis, defaultPercent = 10.0)
                    val emprNpsPct = resolveNpsPercent(emprNpsRaw, npsBasis, defaultPercent = 14.0)
                    val hraPct = if (basic > 0.0) (hra / basic) * 100.0 else 0.0

                    salaries.add(
                        SalaryEntryEntity(
                            memberName = targetMemberName,
                            year = ym.first,
                            month = ym.second,
                            creditDateMillis = creditMillis,
                            basicPay = basic,
                            daPercent = daPct,
                            hraPercent = hraPct,
                            hraAmountOverride = hra,
                            taAmount = ta,
                            medicalAllowance = medical,
                            employeeNpsPercent = empNpsPct,
                            employerNpsPercent = emprNpsPct,
                            tdsAmount = tds,
                            profTaxAmount = pt,
                            gisInsAmount = gis,
                            taxAndOtherDeductions = otherDed
                        )
                    )
                }

                2 -> {
                    val eventTitle = cell(row, colMap["event"]).trim()
                    if (eventTitle.isBlank()) continue
                    val periodLabel = cell(row, colMap["period"]).trim()
                    val creditRaw = cell(row, colMap["creditDate"]).trim()
                    val statusRaw = cell(row, colMap["status"]).trim().uppercase(Locale.US)
                    val creditMillis = parseFlexibleDateMillis(creditRaw) ?: 0L
                    val status = when {
                        statusRaw.contains("CREDIT") -> "CREDITED"
                        statusRaw.contains("PEND") -> "PENDING"
                        creditMillis > 0L -> "CREDITED"
                        else -> "PENDING"
                    }
                    val recDa = parseNumericCell(cell(row, colMap["recDa"])) ?: 0.0
                    val annDa = parseNumericCell(cell(row, colMap["annDa"])) ?: 0.0
                    val grossVal = parseNumericCell(cell(row, colMap["gross"])) ?: 0.0
                    val empNpsRaw = cell(row, colMap["empNps"]).trim()
                    val emprNpsRaw = cell(row, colMap["emprNps"]).trim()

                    if (grossVal <= 0.0 && recDa == 0.0 && annDa == 0.0) continue

                    val monthsCovered = extractMonthsCount(periodLabel)
                    val daDiff = (annDa - recDa).coerceAtLeast(0.0)
                    val basicFromTitle = extractBasicFromTitle(eventTitle)
                    val basicBasis = basicFromTitle
                        ?: if (grossVal > 0.0 && daDiff > 0.0 && monthsCovered > 0) {
                            (grossVal / (monthsCovered * (daDiff / 100.0))).roundToLong().toDouble()
                        } else 0.0

                    val empNpsNum = parseNumericCell(empNpsRaw)
                    val emprNpsNum = parseNumericCell(emprNpsRaw)
                    val empNpsPct = extractFormulaPercent(empNpsRaw) ?: 10.0
                    val emprNpsPct = extractFormulaPercent(emprNpsRaw) ?: 14.0

                    arrears.add(
                        DaArrearEntity(
                            memberName = targetMemberName,
                            eventTitle = eventTitle,
                            periodLabel = periodLabel,
                            monthsCovered = monthsCovered,
                            basicPayBasis = basicBasis,
                            receivedDaPercent = recDa,
                            announcedDaPercent = annDa,
                            status = status,
                            creditDateMillis = creditMillis,
                            employeeNpsPercent = empNpsPct,
                            employerNpsPercent = emprNpsPct,
                            grossArrearOverride = if (grossVal > 0.0) grossVal else -1.0,
                            employeeNpsOverride = if (empNpsNum != null && !empNpsRaw.startsWith("=")) empNpsNum else -1.0,
                            employerNpsOverride = if (emprNpsNum != null && !emprNpsRaw.startsWith("=")) emprNpsNum else -1.0
                        )
                    )
                }

                3 -> {
                    val amount = parseNumericCell(cell(row, colMap["amount"])) ?: 0.0
                    if (amount <= 0.0) continue
                    val creditMillis = parseFlexibleDateMillis(cell(row, colMap["date"])) ?: System.currentTimeMillis()
                    val category = cell(row, colMap["category"]).trim().ifBlank { "Other" }
                    val desc = cell(row, colMap["desc"]).trim()
                    val mode = cell(row, colMap["mode"]).trim()
                    val taxStr = cell(row, colMap["taxable"]).trim().lowercase(Locale.US)
                    val isTaxable = !(taxStr.contains("exempt") || taxStr == "no" || taxStr == "false" || taxStr.contains("non-tax"))

                    extras.add(
                        ExtraIncomeEntity(
                            memberName = targetMemberName,
                            creditDateMillis = creditMillis,
                            amount = amount,
                            category = category,
                            description = desc,
                            paymentModeOrBank = mode,
                            isTaxable = isTaxable
                        )
                    )
                }
            }
        }

        SalaryCsvImportResult(
            salaries = salaries,
            arrears = arrears,
            extras = extras,
            joiningDateMillis = parsedJoiningMillis,
            designation = parsedDesignation
        )
    }

    private fun cell(row: List<String>, idx: Int?): String =
        if (idx != null && idx in row.indices) row[idx] else ""

    private fun mapSalaryHeaderColumns(headers: List<String>): Map<String, Int> {
        val m = mutableMapOf<String, Int>()
        headers.forEachIndexed { idx, h ->
            when {
                h.contains("month") && "month" !in m -> m["month"] = idx
                (h.contains("date of credit") || h.contains("credit date")) && "creditDate" !in m -> m["creditDate"] = idx
                (h.contains("basic pay") || h == "basic") && "basic" !in m -> m["basic"] = idx
                (h.contains("da %") || h.contains("da%") || h.contains("da percent")) && "daPct" !in m -> m["daPct"] = idx
                h == "hra" || h.startsWith("hra ") -> m["hra"] = idx
                h == "ta" || h.startsWith("ta ") || h.contains("transport") -> m["ta"] = idx
                h.contains("medical") -> m["medical"] = idx
                h.contains("nps") && (h.contains("employer") || h.contains("14%") || h.contains("govt")) -> m["emprNps"] = idx
                h.contains("nps") && "empNps" !in m -> m["empNps"] = idx
                h.contains("tds") || h.contains("income tax") -> m["tds"] = idx
                h.contains("prof") || h == "pt" -> m["pt"] = idx
                h.contains("gis") || h.contains("ins") -> m["gis"] = idx
                h.contains("other ded") -> m["otherDed"] = idx
            }
        }
        return m
    }

    private fun mapArrearHeaderColumns(headers: List<String>): Map<String, Int> {
        val m = mutableMapOf<String, Int>()
        headers.forEachIndexed { idx, h ->
            when {
                (h.contains("arrear event") || h == "event") && "event" !in m -> m["event"] = idx
                (h.contains("for which") || h.contains("months") || h.contains("period")) && "period" !in m -> m["period"] = idx
                (h.contains("date of credit") || h.contains("credit date")) && "creditDate" !in m -> m["creditDate"] = idx
                h == "status" -> m["status"] = idx
                h.contains("received da") -> m["recDa"] = idx
                h.contains("announced da") -> m["annDa"] = idx
                h.contains("gross da") || h.contains("gross arrear") -> m["gross"] = idx
                h.contains("employer") || h.contains("14%") || h.contains("contribution") -> m["emprNps"] = idx
                h.contains("nps") && "empNps" !in m -> m["empNps"] = idx
            }
        }
        return m
    }

    private fun mapExtraHeaderColumns(headers: List<String>): Map<String, Int> {
        val m = mutableMapOf<String, Int>()
        headers.forEachIndexed { idx, h ->
            when {
                h.contains("date") && "date" !in m -> m["date"] = idx
                h.contains("amount") && "amount" !in m -> m["amount"] = idx
                h.contains("category") && "category" !in m -> m["category"] = idx
                (h.contains("for what") || h.contains("description") || h.contains("note")) && "desc" !in m -> m["desc"] = idx
                (h.contains("payment mode") || h.contains("bank") || h.contains("mode")) && "mode" !in m -> m["mode"] = idx
                h.contains("taxable") && "taxable" !in m -> m["taxable"] = idx
            }
        }
        return m
    }

    private fun parseNumericCell(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.startsWith("=") || trimmed == "-" || trimmed.equals("pending", ignoreCase = true)) {
            return null
        }
        val cleaned = trimmed
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace("%", "")
            .replace(",", "")
            .replace(" ", "")
            .trim()
        return cleaned.toDoubleOrNull()
    }

    private fun extractFormulaPercent(raw: String): Double? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("=")) return null
        val match = Regex("""\*\s*([0-9]+(?:\.[0-9]+)?)\s*/\s*100""").find(trimmed)
        return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    private fun resolveNpsPercent(raw: String, basis: Double, defaultPercent: Double): Double {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return defaultPercent
        extractFormulaPercent(trimmed)?.let { return it }
        val num = parseNumericCell(trimmed) ?: return defaultPercent
        if (num <= 0.01) return 0.0
        if (basis <= 0.0) return defaultPercent
        val computed = (num / basis) * 100.0
        // Snap close values to standard Indian NPS slabs (10% / 14%) to avoid ₹1 rounding noise
        return when {
            abs(computed - 10.0) <= 0.25 -> 10.0
            abs(computed - 14.0) <= 0.25 -> 14.0
            else -> ((computed * 100.0).roundToLong() / 100.0)
        }
    }

    private fun parseMonthYearPair(raw: String): Pair<Int, Int>? {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return null
        val formats = listOf("MMM yyyy", "MMMM yyyy", "MMM-yyyy", "yyyy-MM", "MM-yyyy", "MM/yyyy")
        for (pattern in formats) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val date = runCatching { sdf.parse(cleaned) }.getOrNull() ?: continue
            val cal = Calendar.getInstance().apply { time = date }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            if (year in 1980..2100 && month in 1..12) return year to month
        }
        return null
    }

    private fun parseFlexibleDateMillis(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned.equals("pending", ignoreCase = true) || cleaned.equals("not set", ignoreCase = true)) {
            return null
        }
        // Handle Excel serial date numbers (e.g., 45914)
        cleaned.toDoubleOrNull()?.let { serial ->
            if (serial in 25000.0..80000.0) {
                val baseCal = Calendar.getInstance().apply {
                    set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, serial.toInt())
                }
                return baseCal.timeInMillis
            }
        }
        val formats = listOf("dd-MMM-yyyy", "dd MMM yyyy", "dd-MM-yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "d-MMM-yyyy", "d-MM-yyyy")
        for (pattern in formats) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(cleaned) }.getOrNull() ?: continue
            return Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        return null
    }

    private fun extractMonthsCount(periodLabel: String): Int {
        Regex("""\(\s*(\d+)\s*month""", RegexOption.IGNORE_CASE).find(periodLabel)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }
        Regex("""(\d+)\s*month""", RegexOption.IGNORE_CASE).find(periodLabel)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }
        return 1
    }

    private fun extractBasicFromTitle(title: String): Double? {
        val match = Regex("""basic\s*[:₹\s]*([0-9,]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE).find(title)
        return match?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
    }

    private fun parseCsvToRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cellBuf = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        cellBuf.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    currentRow.add(cellBuf.toString())
                    cellBuf.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow.add(cellBuf.toString())
                    cellBuf.clear()
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> cellBuf.append(ch)
            }
            i++
        }
        if (cellBuf.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cellBuf.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    private fun extractXlsxRowsAllSheets(bytes: ByteArray): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        val sheetEntries = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (name == "xl/sharedStrings.xml") {
                    val xmlBytes = zis.readBytes()
                    parseSharedStringsXml(xmlBytes, sharedStrings)
                } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                    sheetEntries.add(name to zis.readBytes())
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val allRows = mutableListOf<List<String>>()
        sheetEntries.sortedBy { it.first }.forEach { (_, xmlBytes) ->
            allRows.addAll(parseSheetXmlRows(xmlBytes, sharedStrings))
        }
        return allRows
    }

    private fun parseSharedStringsXml(xmlBytes: ByteArray, out: MutableList<String>) {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        var inSi = false
        val sb = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb.clear()
                    } else if (inSi && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si" && inSi) {
                        out.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun parseSheetXmlRows(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        var currentRow = mutableListOf<Pair<Int, String>>()
        var cellColIdx = -1
        var cellType = ""
        var cellVal = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r") ?: ""
                            cellColIdx = excelRefToColIndex(ref)
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            cellVal = ""
                        }
                        "v" -> {
                            val raw = parser.nextText()
                            cellVal = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            } else raw
                        }
                        "t" -> {
                            if (cellType == "inlineStr") cellVal += parser.nextText()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "c" -> {
                            if (cellColIdx >= 0) currentRow.add(cellColIdx to cellVal)
                        }
                        "row" -> {
                            if (currentRow.isNotEmpty()) {
                                val maxCol = currentRow.maxOf { it.first }
                                val dense = MutableList(maxCol + 1) { "" }
                                currentRow.forEach { (idx, value) -> if (idx in dense.indices) dense[idx] = value }
                                if (dense.any { it.isNotBlank() }) rows.add(dense)
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun excelRefToColIndex(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else break
        }
        return col - 1
    }

    /**
     * Generates a clean multi-page A4 PDF Career Salary, DA Arrear & Extra Income Report.
     */
    suspend fun exportSalaryBundleToPdf(
        context: Context,
        uri: Uri,
        member: SalaryMemberEntity?,
        memberLabel: String,
        salaries: List<SalaryEntryEntity>,
        arrears: List<DaArrearEntity>,
        extras: List<ExtraIncomeEntity>
    ): Int = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 30f
            val rowHeight = 18f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0A2520")
                textSize = 16f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0E4235")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
            }
            val headerBgPaint = Paint().apply { color = Color.parseColor("#0F766E") }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.5f
            }
            val boldGreen = Paint(bodyPaint).apply {
                color = Color.parseColor("#15803D")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val stripePaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
            val dividerPaint = Paint().apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.6f }

            val sortedSalaries = salaries.sortedWith(compareBy<SalaryEntryEntity> { it.year }.thenBy { it.month })
            val totalGross = sortedSalaries.sumOf { FinanceCalculators.computeSalary(it).grossPay }
            val totalDed = sortedSalaries.sumOf { FinanceCalculators.computeSalary(it).totalDeductions }
            val totalNet = sortedSalaries.sumOf { FinanceCalculators.computeSalary(it).netInHand }
            val totalEmprNps = sortedSalaries.sumOf { FinanceCalculators.computeSalary(it).employerNps }
            val arrearNet = arrears.sumOf { FinanceCalculators.computeDaArrear(it).netCashInHand }
            val extraTotal = extras.sumOf { it.amount }
            val grandTotal = totalNet + arrearNet + extraTotal

            val joinStr = if ((member?.joiningDateMillis ?: 0L) > 0L) {
                FinanceCalculators.formatDateDdMmYyyy(member!!.joiningDateMillis)
            } else "Not Set"
            val generatedAt = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.US).format(Date())

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = 40f

            fun ensureSpace(needed: Float) {
                if (y + needed > pageHeight - 36f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 38f
                }
            }

            // Cover header
            canvas.drawText("Wealth Manager — Salary & Earnings Ledger ($memberLabel)", margin, y, titlePaint)
            y += 15f
            canvas.drawText("Joining Date: $joinStr   •   Designation: ${member?.designation?.ifBlank { "-" } ?: "-"}   •   Generated: $generatedAt", margin, y, subPaint)
            y += 16f
            canvas.drawText(
                "Grand Total Received: ${FinanceCalculators.formatInr(grandTotal, showDecimals = true)}   |   Salary Net: ${FinanceCalculators.formatInr(totalNet)}   |   DA Arrear Net: ${FinanceCalculators.formatInr(arrearNet)}   |   Extra: ${FinanceCalculators.formatInr(extraTotal)}",
                margin, y, boldGreen
            )
            y += 14f
            canvas.drawText(
                "Total Gross: ${FinanceCalculators.formatInr(totalGross)}   |   Deductions: ${FinanceCalculators.formatInr(totalDed)}   |   Employer NPS: ${FinanceCalculators.formatInr(totalEmprNps)}",
                margin, y, bodyPaint
            )
            y += 22f

            // Section 1: Monthly Salary
            canvas.drawText("1. Monthly Salary Tracker (${sortedSalaries.size} months)", margin, y, secPaint)
            y += 10f
            canvas.drawRect(margin, y, pageWidth - margin, y + 18f, headerBgPaint)
            canvas.drawText("Month", margin + 4f, y + 12f, headerTextPaint)
            canvas.drawText("Credit Date", margin + 62f, y + 12f, headerTextPaint)
            canvas.drawText("Basic", margin + 128f, y + 12f, headerTextPaint)
            canvas.drawText("DA%", margin + 188f, y + 12f, headerTextPaint)
            canvas.drawText("Gross", margin + 225f, y + 12f, headerTextPaint)
            canvas.drawText("Ded.", margin + 292f, y + 12f, headerTextPaint)
            canvas.drawText("Net In-Hand", margin + 352f, y + 12f, headerTextPaint)
            canvas.drawText("Cum. Net", margin + 432f, y + 12f, headerTextPaint)
            canvas.drawText("CTC", margin + 498f, y + 12f, headerTextPaint)
            y += 20f

            var cumNet = 0.0
            sortedSalaries.forEachIndexed { idx, row ->
                ensureSpace(rowHeight + 4f)
                val c = FinanceCalculators.computeSalary(row)
                cumNet += c.netInHand
                if (idx % 2 == 1) canvas.drawRect(margin, y - 2f, pageWidth - margin, y + rowHeight - 2f, stripePaint)
                val ty = y + 11f
                canvas.drawText(FinanceCalculators.formatMonthYear(row.year, row.month), margin + 4f, ty, bodyPaint)
                canvas.drawText(if (row.creditDateMillis > 0L) FinanceCalculators.formatDateDdMmYyyy(row.creditDateMillis) else "-", margin + 62f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.basicPay), margin + 128f, ty, bodyPaint)
                canvas.drawText("${"%.0f".format(row.daPercent)}%", margin + 188f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.grossPay), margin + 225f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.totalDeductions), margin + 292f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.netInHand), margin + 352f, ty, boldGreen)
                canvas.drawText(FinanceCalculators.compactInr(cumNet), margin + 432f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.compactInr(c.totalCtc), margin + 498f, ty, bodyPaint)
                canvas.drawLine(margin, y + rowHeight - 2f, pageWidth - margin, y + rowHeight - 2f, dividerPaint)
                y += rowHeight
            }
            y += 16f

            // Section 2: DA Arrears
            ensureSpace(50f)
            canvas.drawText("2. DA Arrear Audit Ledger (${arrears.size} records)", margin, y, secPaint)
            y += 10f
            canvas.drawRect(margin, y, pageWidth - margin, y + 18f, headerBgPaint)
            canvas.drawText("Arrear Event", margin + 4f, y + 12f, headerTextPaint)
            canvas.drawText("Period", margin + 150f, y + 12f, headerTextPaint)
            canvas.drawText("DA %", margin + 260f, y + 12f, headerTextPaint)
            canvas.drawText("Gross", margin + 320f, y + 12f, headerTextPaint)
            canvas.drawText("NPS 10%", margin + 382f, y + 12f, headerTextPaint)
            canvas.drawText("Net In-Hand", margin + 445f, y + 12f, headerTextPaint)
            y += 20f
            arrears.forEachIndexed { idx, a ->
                ensureSpace(rowHeight + 4f)
                val c = FinanceCalculators.computeDaArrear(a)
                if (idx % 2 == 1) canvas.drawRect(margin, y - 2f, pageWidth - margin, y + rowHeight - 2f, stripePaint)
                val ty = y + 11f
                canvas.drawText(a.eventTitle.take(26), margin + 4f, ty, bodyPaint)
                canvas.drawText((a.periodLabel.ifBlank { "${a.monthsCovered} mo" }).take(20), margin + 150f, ty, bodyPaint)
                canvas.drawText("${"%.0f".format(a.receivedDaPercent)}→${"%.0f".format(a.announcedDaPercent)}%", margin + 260f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.grossArrear), margin + 320f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.employeeNps), margin + 382f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(c.netCashInHand), margin + 445f, ty, boldGreen)
                canvas.drawLine(margin, y + rowHeight - 2f, pageWidth - margin, y + rowHeight - 2f, dividerPaint)
                y += rowHeight
            }
            y += 16f

            // Section 3: Extra / Misc Income
            ensureSpace(50f)
            canvas.drawText("3. Extra & Miscellaneous Income Ledger (${extras.size} records)", margin, y, secPaint)
            y += 10f
            canvas.drawRect(margin, y, pageWidth - margin, y + 18f, headerBgPaint)
            canvas.drawText("Date", margin + 4f, y + 12f, headerTextPaint)
            canvas.drawText("Category", margin + 68f, y + 12f, headerTextPaint)
            canvas.drawText("For What (Description)", margin + 155f, y + 12f, headerTextPaint)
            canvas.drawText("Mode / Bank", margin + 335f, y + 12f, headerTextPaint)
            canvas.drawText("Tax", margin + 425f, y + 12f, headerTextPaint)
            canvas.drawText("Amount", margin + 470f, y + 12f, headerTextPaint)
            y += 20f
            extras.forEachIndexed { idx, e ->
                ensureSpace(rowHeight + 4f)
                if (idx % 2 == 1) canvas.drawRect(margin, y - 2f, pageWidth - margin, y + rowHeight - 2f, stripePaint)
                val ty = y + 11f
                canvas.drawText(FinanceCalculators.formatDateDdMmYyyy(e.creditDateMillis), margin + 4f, ty, bodyPaint)
                canvas.drawText(e.category.take(16), margin + 68f, ty, bodyPaint)
                canvas.drawText(e.description.take(32), margin + 155f, ty, bodyPaint)
                canvas.drawText(e.paymentModeOrBank.take(16), margin + 335f, ty, bodyPaint)
                canvas.drawText(if (e.isTaxable) "Taxable" else "Exempt", margin + 425f, ty, bodyPaint)
                canvas.drawText(FinanceCalculators.formatInr(e.amount), margin + 470f, ty, boldGreen)
                canvas.drawLine(margin, y + rowHeight - 2f, pageWidth - margin, y + rowHeight - 2f, dividerPaint)
                y += rowHeight
            }

            pdf.finishPage(page)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                pdf.writeTo(out)
                out.flush()
            } ?: throw IllegalStateException("Could not open Salary PDF output file.")
            sortedSalaries.size + arrears.size + extras.size
        } finally {
            pdf.close()
        }
    }
}

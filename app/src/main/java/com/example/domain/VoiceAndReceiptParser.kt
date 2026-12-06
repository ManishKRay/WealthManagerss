package com.example.domain

import android.content.Context
import android.net.Uri
import com.example.data.local.TransactionEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume

data class ParsedExpenseInput(
    val isExpense: Boolean = true,
    val amount: Double = 0.0,
    val merchantOrNote: String = "",
    val category: String = "",
    val dateMillis: Long? = null,
    val rawText: String = ""
)

object VoiceAndReceiptParser {

    private val incomeHints = listOf(
        "received", "got ", "credited", "income", "salary", "refund", "cashback",
        "bonus", "dividend", "earned", "freelance", "interest received", "reimbursement"
    )

    private val amountRegex = Regex("""(?:₹|rs\.?|inr|\$)?\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

    /**
     * Parses spoken natural language such as:
     * "Spent 250 on metro", "Paid 1200 rupees for electricity bill", "Received 5000 freelance".
     */
    fun parseSpokenExpense(
        spokenText: String,
        pastTransactions: List<TransactionEntity>
    ): ParsedExpenseInput {
        val cleaned = spokenText.trim()
        if (cleaned.isBlank()) return ParsedExpenseInput()
        val lower = cleaned.lowercase(Locale.ROOT)
        val isExpense = incomeHints.none { lower.contains(it) }

        val match = amountRegex.find(cleaned)
        val parsedAmount = match?.groupValues?.getOrNull(1)
            ?.replace(",", "")
            ?.toDoubleOrNull()
            ?: 0.0

        // Remove amount token & filler words to extract clean merchant/note
        var note = if (match != null) cleaned.removeRange(match.range) else cleaned
        note = note.replace(
            Regex("""\b(spent|spend|paid|pay|bought|buy|received|got|credited|earned|rupees?|rs\.?|inr|dollars?|for|on|at|to|from|in|of|my|the|a|an)\b""", RegexOption.IGNORE_CASE),
            " "
        ).replace(Regex("""\s+"""), " ").trim()

        if (note.isBlank()) note = cleaned
        note = note.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

        val autoCategory = FinanceCalculators.autoCategorizeTransaction(
            description = note,
            isExpense = isExpense,
            pastTransactions = pastTransactions
        ) ?: if (isExpense) "Food & Dining" else "Other Income"

        return ParsedExpenseInput(
            isExpense = isExpense,
            amount = parsedAmount,
            merchantOrNote = note.take(60),
            category = autoCategory,
            rawText = cleaned
        )
    }

    /**
     * Parses OCR text extracted from a receipt/bill image to pull Grand Total, Merchant, Date, and Category.
     */
    fun parseReceiptText(
        ocrText: String,
        pastTransactions: List<TransactionEntity>
    ): ParsedExpenseInput {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return ParsedExpenseInput(rawText = ocrText)

        // 1. Find Total / Grand Total / Net Payable line first
        val totalKeywords = listOf(
            "grand total", "net payable", "total payable", "amount payable",
            "total amount", "net total", "bill total", "invoice total",
            "total due", "payable", "total"
        )
        var bestTotal = 0.0
        for (kw in totalKeywords) {
            val matchingLine = lines.lastOrNull { it.lowercase(Locale.ROOT).contains(kw) }
            if (matchingLine != null) {
                val nums = amountRegex.findAll(matchingLine)
                    .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
                    .filter { it in 1.0..10_000_000.0 }
                    .toList()
                if (nums.isNotEmpty()) {
                    bestTotal = nums.last()
                    break
                }
            }
        }

        // Fallback: pick largest plausible monetary amount with decimals or currency marker
        if (bestTotal <= 0.0) {
            val decimalMoneyRegex = Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})*\.\d{2}|\d+\.\d{2})""", RegexOption.IGNORE_CASE)
            val candidates = lines.flatMap { line ->
                decimalMoneyRegex.findAll(line)
                    .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
                    .filter { it in 1.0..500_000.0 }
                    .toList()
            }
            bestTotal = candidates.maxOrNull() ?: lines.flatMap { line ->
                amountRegex.findAll(line)
                    .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
                    .filter { it in 10.0..500_000.0 }
                    .toList()
            }.maxOrNull() ?: 0.0
        }

        // 2. Extract Merchant name from top meaningful text line
        val skipHeaderTokens = listOf("tax invoice", "invoice", "receipt", "cash memo", "gstin", "gst no", "phone", "tel:", "mob:", "date", "bill no", "original")
        val merchantLine = lines.take(6).firstOrNull { line ->
            val lower = line.lowercase(Locale.ROOT)
            val hasLetters = line.count { it.isLetter() } >= 3
            val mostlyDigits = line.count { it.isDigit() } > line.length / 2
            hasLetters && !mostlyDigits && skipHeaderTokens.none { lower.contains(it) }
        } ?: "Receipt Expense"

        // 3. Extract Receipt Date if present
        val dateMillis = extractReceiptDateMillis(ocrText)

        val autoCategory = FinanceCalculators.autoCategorizeTransaction(
            description = "$merchantLine ${lines.take(12).joinToString(" ")}",
            isExpense = true,
            pastTransactions = pastTransactions
        ) ?: "Shopping"

        return ParsedExpenseInput(
            isExpense = true,
            amount = bestTotal,
            merchantOrNote = merchantLine.take(55),
            category = autoCategory,
            dateMillis = dateMillis,
            rawText = ocrText
        )
    }

    private fun extractReceiptDateMillis(text: String): Long? {
        val patterns = listOf(
            Regex("""\b(\d{2}/\d{2}/\d{4})\b""") to "dd/MM/yyyy",
            Regex("""\b(\d{2}-\d{2}-\d{4})\b""") to "dd-MM-yyyy",
            Regex("""\b(\d{4}-\d{2}-\d{2})\b""") to "yyyy-MM-dd",
            Regex("""\b(\d{2}/\d{2}/\d{2})\b""") to "dd/MM/yy"
        )
        for ((regex, fmt) in patterns) {
            val match = regex.find(text)?.groupValues?.getOrNull(1) ?: continue
            val parsed = runCatching {
                SimpleDateFormat(fmt, Locale.US).apply { isLenient = false }.parse(match)?.time
            }.getOrNull()
            if (parsed != null && parsed > 946684800000L) return parsed
        }
        return null
    }

    /**
     * Runs Google ML Kit on-device Latin Text Recognition (100% offline & free).
     */
    suspend fun scanReceiptUri(
        context: Context,
        uri: Uri,
        pastTransactions: List<TransactionEntity>
    ): Result<ParsedExpenseInput> = suspendCancellableCoroutine { cont ->
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    recognizer.close()
                    val parsed = parseReceiptText(visionText.text, pastTransactions)
                    if (cont.isActive) cont.resume(Result.success(parsed))
                }
                .addOnFailureListener { err ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
        }.onFailure { err ->
            if (cont.isActive) cont.resume(Result.failure(err))
        }
    }
}

package com.example.data.export

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import kotlin.math.abs

enum class PortfolioStatementSource(
    val label: String,
    val shortCode: String,
    val institutionName: String,
    val helperHint: String
) {
    CDSL(
        label = "CDSL CAS",
        shortCode = "CDSL",
        institutionName = "CDSL Demat",
        helperHint = "Import CDSL Consolidated Account Statement (PDF, Excel or CSV). Password is usually your PAN in UPPERCASE."
    ),
    NSDL(
        label = "NSDL CAS",
        shortCode = "NSDL",
        institutionName = "NSDL Demat",
        helperHint = "Import NSDL e-CAS / Holdings Statement (PDF, Excel or CSV). Password is usually your PAN in UPPERCASE."
    ),
    MFCENTRAL(
        label = "MFCentral",
        shortCode = "MFCENTRAL",
        institutionName = "MFCentral CAS",
        helperHint = "Import MFCentral CAS / Portfolio Valuation (PDF, Excel or CSV) for all CAMS & KFintech Mutual Funds."
    ),
    BROKER_OTHER(
        label = "Broker / Extra",
        shortCode = "BROKER",
        institutionName = "Broker Statement",
        helperHint = "Import Zerodha Kite/Coin, Groww, Upstox, Angel One, Dhan, Kuvera or any custom Stock & MF CSV/Excel/PDF."
    )
}

data class ParsedHoldingItem(
    val idKey: String,
    val assetClass: String, // "STOCK" or "MUTUAL_FUND"
    val name: String,
    val isinOrCode: String,
    val units: Double,
    val avgBuyPrice: Double,
    val currentUnitPrice: Double,
    val investedAmount: Double,
    val currentValue: Double,
    val institutionCode: String,
    val institutionName: String,
    val folioOrNotes: String = ""
)

sealed class PortfolioParseResult {
    data class Success(
        val holdings: List<ParsedHoldingItem>,
        val fileName: String,
        val formatDetected: String
    ) : PortfolioParseResult()

    data class PasswordRequired(
        val fileName: String,
        val wrongPasswordAttempted: Boolean
    ) : PortfolioParseResult()

    data class Error(val message: String) : PortfolioParseResult()
}

object PortfolioStatementParser {

    @Volatile
    private var pdfBoxInitialized = false

    private val isinRegex = Regex("""\b(IN[EF][A-Z0-9]{9})\b""")
    private val numberTokenRegex = Regex("""-?\d{1,3}(?:,\d{2,3})*(?:\.\d+)?|-?\d+(?:\.\d+)?""")

    private val mfNameKeywords = listOf(
        "mutual fund", "fund", "growth", "direct", "regular", "idcw", "dividend",
        "elss", "flexi cap", "flexicap", "small cap", "smallcap", "mid cap", "midcap",
        "large cap", "largecap", "multi cap", "multicap", "index plan", "nifty 50 index",
        "liquid", "overnight", "arbitrage", "balanced advantage", "hybrid", "bluechip",
        "contra", "focused", "gilt", "corporate bond", "short duration", "ultra short",
        "parag parikh", "mirae asset", "quant ", "nippon india", "sbi magnum", "hdfc mid",
        "axis bluechip", "icici prudential", "kotak emerging", "uti nifty", "motilal oswal"
    )

    private val skipRowKeywords = listOf(
        "grand total", "sub total", "subtotal", "total value", "total cost",
        "total market", "total portfolio", "portfolio summary", "net total",
        "summary", "disclaimer", "statement period", "generated on", "page "
    )

    fun parseFromUri(
        context: Context,
        uri: Uri,
        source: PortfolioStatementSource,
        password: String = ""
    ): PortfolioParseResult {
        return try {
            val fileName = resolveFileName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return PortfolioParseResult.Error("Unable to open the selected file.")
            if (bytes.isEmpty()) {
                return PortfolioParseResult.Error("The selected file is empty.")
            }

            val lowerName = fileName.lowercase()
            val isPdf = lowerName.endsWith(".pdf") ||
                (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
                    bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte())
            val isXlsxZip = lowerName.endsWith(".xlsx") || lowerName.endsWith(".xlsm") ||
                (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
                    bytes[2] == 3.toByte() && bytes[3] == 4.toByte())

            when {
                isPdf -> parsePdfBytes(context, bytes, fileName, source, password)
                isXlsxZip -> {
                    val sheets = extractXlsxSheets(bytes)
                    val parsed = sheets.flatMap { rows -> parseTabularRows(rows, source) }
                    val deduped = deduplicateHoldings(parsed)
                    if (deduped.isEmpty()) {
                        PortfolioParseResult.Error(
                            "No Stock or Mutual Fund rows found in Excel file \"$fileName\". Ensure it contains Symbol/Scheme Name along with Units/Qty or Value columns."
                        )
                    } else {
                        PortfolioParseResult.Success(deduped, fileName, "Excel (.xlsx)")
                    }
                }
                else -> {
                    val rawText = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                    val trimmed = rawText.trimStart()
                    if (trimmed.startsWith("<html", ignoreCase = true) ||
                        trimmed.startsWith("<!doctype", ignoreCase = true) ||
                        trimmed.contains("<table", ignoreCase = true)
                    ) {
                        val rows = parseHtmlTableRows(rawText)
                        val deduped = deduplicateHoldings(parseTabularRows(rows, source))
                        if (deduped.isEmpty()) {
                            PortfolioParseResult.Error("Could not extract holdings from HTML/XLS table in \"$fileName\".")
                        } else {
                            PortfolioParseResult.Success(deduped, fileName, "Excel / HTML (.xls)")
                        }
                    } else {
                        val rows = parseDelimitedCsv(rawText)
                        val tabular = parseTabularRows(rows, source)
                        val deduped = if (tabular.isNotEmpty()) {
                            deduplicateHoldings(tabular)
                        } else {
                            // Fallback: maybe it's plain text copy-pasted from a CAS PDF
                            deduplicateHoldings(parseCasPlainText(rawText, source))
                        }
                        if (deduped.isEmpty()) {
                            PortfolioParseResult.Error(
                                "No Stock or Mutual Fund holdings detected in \"$fileName\". Try exporting the Holdings CSV/Excel or CAS PDF from CDSL, NSDL, MFCentral, or your broker."
                            )
                        } else {
                            PortfolioParseResult.Success(deduped, fileName, "CSV / Text")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            PortfolioParseResult.Error("Import failed: ${e.message ?: "Unexpected file format"}")
        }
    }

    private fun parsePdfBytes(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        source: PortfolioStatementSource,
        password: String
    ): PortfolioParseResult {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }
        return try {
            val doc = ByteArrayInputStream(bytes).use { stream ->
                if (password.isNotEmpty()) PDDocument.load(stream, password)
                else PDDocument.load(stream)
            }
            val text = doc.use { pd ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                stripper.getText(pd)
            }
            val parsed = deduplicateHoldings(parseCasPlainText(text, source))
            if (parsed.isEmpty()) {
                PortfolioParseResult.Error(
                    "PDF opened successfully, but no Equity (INE...) or Mutual Fund (INF...) holdings were recognized in \"$fileName\". Try CDSL CAS, NSDL e-CAS, MFCentral CAS, or export as Excel/CSV."
                )
            } else {
                PortfolioParseResult.Success(parsed, fileName, "PDF Statement")
            }
        } catch (_: InvalidPasswordException) {
            PortfolioParseResult.PasswordRequired(
                fileName = fileName,
                wrongPasswordAttempted = password.isNotEmpty()
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("password", ignoreCase = true) || msg.contains("decrypt", ignoreCase = true)) {
                PortfolioParseResult.PasswordRequired(
                    fileName = fileName,
                    wrongPasswordAttempted = password.isNotEmpty()
                )
            } else {
                PortfolioParseResult.Error("PDF parsing failed: ${e.message ?: "Unsupported PDF structure"}")
            }
        }
    }

    /**
     * Parses CDSL CAS, NSDL e-CAS, MFCentral CAS, CAMS/KFintech CAS, and Broker holding PDFs.
     * Supports both ISIN-anchored tabular lines (INE.../INF...) and multi-line MFCentral/CAMS folio blocks.
     */
    internal fun parseCasPlainText(
        rawText: String,
        source: PortfolioStatementSource
    ): List<ParsedHoldingItem> {
        val lines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim().replace(Regex("\\s{2,}"), " ") }
            .filter { it.isNotBlank() }

        val detectedSource = detectSourceFromText(rawText, source)
        val results = mutableListOf<ParsedHoldingItem>()

        // Strategy 1: MFCentral / CAMS / KFintech Folio Block Pattern
        // Looks for blocks with "Closing Unit Balance" / "Market Value" / "Total Cost Value" / "NAV"
        results += parseFolioBlocks(lines, detectedSource)

        // Strategy 2: ISIN-Anchored Line Extraction (Works reliably across CDSL CAS, NSDL e-CAS, MFCentral, Broker PDFs)
        results += parseIsinAnchoredLines(lines, detectedSource)

        return results
    }

    private fun detectSourceFromText(
        text: String,
        fallback: PortfolioStatementSource
    ): PortfolioStatementSource {
        val head = text.take(4000).lowercase()
        return when {
            "central depository services" in head || "cdsl" in head -> PortfolioStatementSource.CDSL
            "national securities depository" in head || "nsdl" in head -> PortfolioStatementSource.NSDL
            "mfcentral" in head || "cams" in head && "kfintech" in head -> PortfolioStatementSource.MFCENTRAL
            else -> fallback
        }
    }

    private fun parseFolioBlocks(
        lines: List<String>,
        source: PortfolioStatementSource
    ): List<ParsedHoldingItem> {
        val out = mutableListOf<ParsedHoldingItem>()
        var currentFolio = ""
        var currentScheme = ""
        var currentIsin = ""

        val folioRegex = Regex("""Folio\s*No\.?\s*[:\-]?\s*([A-Za-z0-9/\-]+)""", RegexOption.IGNORE_CASE)
        val closingUnitsRegex = Regex("""Closing\s+(?:Unit\s+)?Balance\s*[:\-]?\s*([\d,]+\.\d+|[\d,]+)""", RegexOption.IGNORE_CASE)
        val navRegex = Regex("""NAV\s+(?:on\s+[^:]+)?[:\-]?\s*(?:INR|Rs\.?|₹)?\s*([\d,]+\.\d+)""", RegexOption.IGNORE_CASE)
        val costRegex = Regex("""(?:Total\s+)?Cost\s+Value\s*[:\-]?\s*(?:INR|Rs\.?|₹)?\s*([\d,]+\.\d+|[\d,]+)""", RegexOption.IGNORE_CASE)
        val marketValRegex = Regex("""(?:Market|Valuation|Current)\s+Value(?:\s+on\s+[^:]+)?\s*[:\-]?\s*(?:INR|Rs\.?|₹)?\s*([\d,]+\.\d+|[\d,]+)""", RegexOption.IGNORE_CASE)

        for (i in lines.indices) {
            val line = lines[i]
            folioRegex.find(line)?.let { m ->
                currentFolio = m.groupValues[1].trim()
            }
            isinRegex.find(line)?.let { m ->
                val isin = m.groupValues[1]
                currentIsin = isin
                val cleanedTitle = cleanHoldingTitle(line, isin)
                if (cleanedTitle.length >= 4) {
                    currentScheme = cleanedTitle
                } else if (i > 0) {
                    val prev = cleanHoldingTitle(lines[i - 1], "")
                    if (prev.length >= 4 && !prev.startsWith("Folio", ignoreCase = true)) {
                        currentScheme = prev
                    }
                }
            }

            val unitsMatch = closingUnitsRegex.find(line)
            if (unitsMatch != null) {
                // Combine this line + next 2 lines for Cost/NAV/Market Value
                val block = lines.subList(i, (i + 3).coerceAtMost(lines.size)).joinToString(" ")
                val units = parseAmount(unitsMatch.groupValues[1])
                val nav = navRegex.find(block)?.groupValues?.get(1)?.let(::parseAmount) ?: 0.0
                val cost = costRegex.find(block)?.groupValues?.get(1)?.let(::parseAmount) ?: 0.0
                val marketVal = marketValRegex.find(block)?.groupValues?.get(1)?.let(::parseAmount) ?: 0.0

                if (units > 0.0 && (marketVal > 0.0 || nav > 0.0 || cost > 0.0)) {
                    val name = currentScheme.ifBlank { currentIsin.ifBlank { "Mutual Fund Holding" } }
                    val resolvedCurrent = when {
                        marketVal > 0.0 -> marketVal
                        nav > 0.0 -> units * nav
                        else -> cost
                    }
                    val resolvedInvested = if (cost > 0.0) cost else resolvedCurrent
                    val resolvedNav = if (nav > 0.0) nav else if (units > 0.0) resolvedCurrent / units else 0.0
                    val avgBuy = if (units > 0.0 && resolvedInvested > 0.0) resolvedInvested / units else resolvedNav
                    val assetClass = classifyAsset(name, currentIsin, source)
                    out += ParsedHoldingItem(
                        idKey = "${currentIsin.ifBlank { name.lowercase() }}|$currentFolio|$assetClass",
                        assetClass = assetClass,
                        name = name,
                        isinOrCode = currentIsin,
                        units = units,
                        avgBuyPrice = avgBuy,
                        currentUnitPrice = resolvedNav,
                        investedAmount = resolvedInvested,
                        currentValue = resolvedCurrent,
                        institutionCode = source.shortCode,
                        institutionName = source.institutionName,
                        folioOrNotes = buildString {
                            append("Imported from ${source.label}")
                            if (currentFolio.isNotBlank()) append(" • Folio $currentFolio")
                            if (currentIsin.isNotBlank()) append(" • ISIN $currentIsin")
                        }
                    )
                }
            }
        }
        return out
    }

    private fun parseIsinAnchoredLines(
        lines: List<String>,
        source: PortfolioStatementSource
    ): List<ParsedHoldingItem> {
        val out = mutableListOf<ParsedHoldingItem>()
        for (i in lines.indices) {
            val line = lines[i]
            val match = isinRegex.find(line) ?: continue
            val isin = match.groupValues[1]

            // Combine current line with immediate continuation line if numeric columns wrapped onto the next line
            val afterIsin = line.substring(match.range.last + 1).trim()
            val nextLine = lines.getOrNull(i + 1).orEmpty()
            val hasNextIsin = isinRegex.containsMatchIn(nextLine)
            val numericSource = if (extractPositiveNumbers(afterIsin).size >= 2 || hasNextIsin) {
                afterIsin
            } else {
                "$afterIsin $nextLine"
            }

            val nums = extractPositiveNumbers(numericSource)
            if (nums.isEmpty()) continue

            // Extract clean security/scheme name from before or after ISIN (stripping numeric tail)
            val beforeIsin = line.substring(0, match.range.first).trim()
            val candidateName = extractNameNearIsin(beforeIsin, afterIsin, lines.getOrNull(i - 1).orEmpty(), isin)
            if (candidateName.isBlank() || shouldSkipTitle(candidateName)) continue

            val (units, avgPrice, ltp, invested, currentVal) = inferFinancialColumnsFromNumbers(nums)
            if (currentVal <= 0.0 && invested <= 0.0 && units <= 0.0) continue

            val assetClass = classifyAsset(candidateName, isin, source)
            out += ParsedHoldingItem(
                idKey = "$isin|$assetClass",
                assetClass = assetClass,
                name = candidateName,
                isinOrCode = isin,
                units = units,
                avgBuyPrice = avgPrice,
                currentUnitPrice = ltp,
                investedAmount = invested,
                currentValue = currentVal,
                institutionCode = source.shortCode,
                institutionName = source.institutionName,
                folioOrNotes = "Imported from ${source.label} • ISIN $isin"
            )
        }
        return out
    }

    private data class FinancialTuple(
        val units: Double,
        val avgPrice: Double,
        val currentPrice: Double,
        val invested: Double,
        val currentValue: Double
    )

    /**
     * Infers (units, avgPrice, currentPrice, invested, currentValue) from trailing numbers on a CDSL/NSDL/MFCentral line.
     * Uses product verification (units * price ≈ value) to handle CDSL/NSDL column variations accurately!
     */
    private fun inferFinancialColumnsFromNumbers(nums: List<Double>): FinancialTuple {
        // Filter out unrealistic giant numbers (e.g., 16-digit folio/BO IDs mistakenly parsed as numbers)
        val clean = nums.filter { it > 0.0 && it < 1e11 }
        if (clean.isEmpty()) return FinancialTuple(0.0, 0.0, 0.0, 0.0, 0.0)
        if (clean.size == 1) {
            return FinancialTuple(0.0, 0.0, 0.0, clean[0], clean[0])
        }
        if (clean.size == 2) {
            // Usually [Units, CurrentValue] or [Invested, CurrentValue]
            val a = clean[0]
            val b = clean[1]
            return if (b > a * 2.0) {
                FinancialTuple(a, b / a, b / a, b, b)
            } else {
                FinancialTuple(0.0, 0.0, 0.0, a, b)
            }
        }

        // Standard CDSL/NSDL/MFCentral 3+ number pattern: look for any triplet (qty, price, value) where qty * price ≈ value
        // Typically Value is the last number (or second-to-last if % share is last)
        val candidates = if (clean.size >= 4 && clean.last() <= 100.0 && clean[clean.lastIndex - 1] > 100.0) {
            // Drop trailing portfolio % weight column if present
            clean.dropLast(1)
        } else clean

        val lastVal = candidates.last()
        for (uIdx in 0 until candidates.size - 1) {
            for (pIdx in 0 until candidates.size - 1) {
                if (uIdx == pIdx) continue
                val qty = candidates[uIdx]
                val price = candidates[pIdx]
                val product = qty * price
                if (lastVal > 0.0 && abs(product - lastVal) / lastVal <= 0.04) {
                    // Matched qty * price ≈ currentVal!
                    // Check if another column looks like Cost/Invested Value (between 10% and 500% of currentVal)
                    val remaining = candidates.indices
                        .filter { it != uIdx && it != pIdx && it != candidates.lastIndex }
                        .map { candidates[it] }
                    val costCandidate = remaining.lastOrNull { it > 0.0 && it in (lastVal * 0.15)..(lastVal * 4.0) }
                    val invested = costCandidate ?: lastVal
                    val avg = if (qty > 0.0) invested / qty else price
                    return FinancialTuple(
                        units = qty,
                        avgPrice = avg,
                        currentPrice = price,
                        invested = invested,
                        currentValue = lastVal
                    )
                }
            }
        }

        // Fallback for 3+ columns without exact product match:
        // Common CDSL/NSDL order: [Qty/Balance, MarketPrice/NAV, MarketValue]
        // Common MFCentral order: [Units, CostValue, NAV, MarketValue]
        return if (candidates.size >= 4) {
            val units = candidates[0]
            val cost = candidates[1]
            val nav = candidates[2]
            val curVal = candidates.last()
            val avg = if (units > 0.0 && cost > 0.0) cost / units else nav
            FinancialTuple(units, avg, nav, if (cost > 0.0) cost else curVal, curVal)
        } else {
            val units = candidates[0]
            val price = candidates[1]
            val curVal = candidates[2]
            val avg = if (units > 0.0) curVal / units else price
            FinancialTuple(units, avg, price, curVal, curVal)
        }
    }

    private fun extractNameNearIsin(
        beforeIsin: String,
        afterIsin: String,
        prevLine: String,
        isin: String
    ): String {
        // In CDSL/NSDL, Security Name is usually right AFTER the ISIN (before the numeric columns)
        val afterText = afterIsin
            .replace(Regex("""\b\d{1,3}(?:,\d{2,3})*(?:\.\d+)?\b.*$"""), "")
            .trim()
            .trim('-', ':', '|', ',', '.')
        val cleanedAfter = cleanHoldingTitle(afterText, isin)
        if (cleanedAfter.length >= 4 && cleanedAfter.any { it.isLetter() }) {
            return cleanedAfter
        }

        // In MFCentral / some NSDL formats, Scheme Name is BEFORE the ISIN
        val cleanedBefore = cleanHoldingTitle(beforeIsin, isin)
        if (cleanedBefore.length >= 4 && cleanedBefore.any { it.isLetter() }) {
            return cleanedBefore
        }

        // Fallback: previous line
        return cleanHoldingTitle(prevLine, isin)
    }

    private fun cleanHoldingTitle(raw: String, isin: String): String {
        var s = raw
        if (isin.isNotBlank()) s = s.replace(isin, " ")
        s = s
            .replace(Regex("""^\d+[\.\)\s]+"""), "") // leading row number
            .replace(Regex("""(?i)\bISIN\b\s*[:\-]?"""), "")
            .replace(Regex("""(?i)\bFolio\s*No\.?\s*[:\-]?\s*[A-Za-z0-9/\-]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '-', ':', '|', ',', '.', '(', ')')
        return s.take(80)
    }

    /**
     * Parses tabular rows from CSV, Excel (.xlsx), or HTML (.xls) statements.
     * Auto-detects header row anywhere in the top 40 rows to handle Zerodha, Groww,
     * MFCentral, CDSL, NSDL, Upstox, Angel One, Kuvera, etc.
     */
    internal fun parseTabularRows(
        rows: List<List<String>>,
        source: PortfolioStatementSource
    ): List<ParsedHoldingItem> {
        if (rows.isEmpty()) return emptyList()

        val headerInfo = detectHeaderRow(rows) ?: return emptyList()
        val results = mutableListOf<ParsedHoldingItem>()

        for (rIdx in (headerInfo.rowIndex + 1) until rows.size) {
            val row = rows[rIdx]
            if (row.all { it.isBlank() }) continue

            val rawName = headerInfo.nameCol?.let { row.getOrNull(it)?.trim() }.orEmpty()
            val rawIsin = headerInfo.isinCol?.let { row.getOrNull(it)?.trim()?.uppercase() }.orEmpty()
                .ifBlank {
                    row.firstNotNullOfOrNull { cell -> isinRegex.find(cell)?.groupValues?.get(1) }.orEmpty()
                }
            val name = rawName.ifBlank { rawIsin }
            if (name.isBlank() || shouldSkipTitle(name)) continue
            // Skip repeated section header lines
            if (name.equals("instrument", true) || name.equals("symbol", true) ||
                name.equals("scheme name", true) || name.equals("security name", true)
            ) continue

            val typeCell = headerInfo.typeCol?.let { row.getOrNull(it)?.trim() }.orEmpty()
            val folioCell = headerInfo.folioCol?.let { row.getOrNull(it)?.trim() }.orEmpty()

            val units = headerInfo.unitsCol?.let { parseAmount(row.getOrNull(it)) } ?: 0.0
            var avgBuy = headerInfo.avgPriceCol?.let { parseAmount(row.getOrNull(it)) } ?: 0.0
            var ltp = headerInfo.ltpCol?.let { parseAmount(row.getOrNull(it)) } ?: 0.0
            var invested = headerInfo.investedCol?.let { parseAmount(row.getOrNull(it)) } ?: 0.0
            var currentVal = headerInfo.currentValCol?.let { parseAmount(row.getOrNull(it)) } ?: 0.0

            // Reconcile derived fields cleanly
            if (invested <= 0.0 && units > 0.0 && avgBuy > 0.0) invested = units * avgBuy
            if (currentVal <= 0.0 && units > 0.0 && ltp > 0.0) currentVal = units * ltp
            if (currentVal <= 0.0 && invested > 0.0) currentVal = invested
            if (invested <= 0.0 && currentVal > 0.0) invested = currentVal
            if (avgBuy <= 0.0 && units > 0.0 && invested > 0.0) avgBuy = invested / units
            if (ltp <= 0.0 && units > 0.0 && currentVal > 0.0) ltp = currentVal / units

            if (units <= 0.0 && invested <= 0.0 && currentVal <= 0.0) continue

            val assetClass = when {
                typeCell.contains("nps", true) && (typeCell.contains("ii", true) || typeCell.contains("2")) -> "NPS_TIER_2"
                typeCell.contains("nps", true) -> "NPS_TIER_1"
                typeCell.contains("mutual", true) || typeCell.equals("mf", true) -> "MUTUAL_FUND"
                typeCell.contains("stock", true) || typeCell.contains("equity", true) || typeCell.equals("eq", true) -> "STOCK"
                else -> classifyAsset(name, rawIsin, source)
            }

            results += ParsedHoldingItem(
                idKey = "${rawIsin.ifBlank { name.lowercase() }}|$folioCell|$assetClass",
                assetClass = assetClass,
                name = name.take(80),
                isinOrCode = rawIsin,
                units = units,
                avgBuyPrice = avgBuy,
                currentUnitPrice = ltp,
                investedAmount = invested,
                currentValue = currentVal,
                institutionCode = source.shortCode,
                institutionName = source.institutionName,
                folioOrNotes = buildString {
                    append("Imported from ${source.label}")
                    if (folioCell.isNotBlank()) append(" • Folio/DP $folioCell")
                    if (rawIsin.isNotBlank()) append(" • ISIN $rawIsin")
                }
            )
        }
        return results
    }

    private data class HeaderMapping(
        val rowIndex: Int,
        val nameCol: Int?,
        val isinCol: Int?,
        val typeCol: Int?,
        val unitsCol: Int?,
        val avgPriceCol: Int?,
        val ltpCol: Int?,
        val investedCol: Int?,
        val currentValCol: Int?,
        val folioCol: Int?
    )

    private fun detectHeaderRow(rows: List<List<String>>): HeaderMapping? {
        var best: HeaderMapping? = null
        var bestScore = 0

        val scanLimit = rows.size.coerceAtMost(40)
        for (i in 0 until scanLimit) {
            val row = rows[i]
            if (row.size < 2) continue

            var nameCol: Int? = null
            var isinCol: Int? = null
            var typeCol: Int? = null
            var unitsCol: Int? = null
            var avgPriceCol: Int? = null
            var ltpCol: Int? = null
            var investedCol: Int? = null
            var currentValCol: Int? = null
            var folioCol: Int? = null
            var score = 0

            row.forEachIndexed { colIdx, raw ->
                val h = raw.lowercase().replace(Regex("[^a-z0-9% ]"), " ").replace(Regex("\\s+"), " ").trim()
                if (h.isBlank()) return@forEachIndexed

                when {
                    isinCol == null && (h == "isin" || h.startsWith("isin ") || h.contains("isin code") || h.contains("isin no")) -> {
                        isinCol = colIdx; score += 3
                    }
                    nameCol == null && (
                        h == "instrument" || h == "symbol" || h == "scrip" || h == "stock" || h == "name" ||
                            h.contains("scheme name") || h.contains("fund name") || h.contains("stock name") ||
                            h.contains("security name") || h.contains("company name") || h.contains("scrip name") ||
                            h.contains("trading symbol") || h == "scheme" || h == "security" || h == "company"
                        ) -> {
                        nameCol = colIdx; score += 4
                    }
                    typeCol == null && (h == "type" || h == "asset class" || h == "asset type" || h == "category" || h == "segment") -> {
                        typeCol = colIdx; score += 1
                    }
                    unitsCol == null && (
                        h == "qty" || h == "quantity" || h == "units" || h == "shares" ||
                            h.contains("closing bal") || h.contains("free bal") || h.contains("total qty") ||
                            h.contains("net qty") || h.contains("available qty") || h.contains("unit bal") ||
                            h == "balance"
                        ) -> {
                        unitsCol = colIdx; score += 3
                    }
                    avgPriceCol == null && (
                        h.contains("avg cost") || h.contains("avg price") || h.contains("average price") ||
                            h.contains("buy avg") || h.contains("avg buy") || h.contains("purchase price") ||
                            h.contains("avg nav") || h.contains("cost price") || h == "avg"
                        ) -> {
                        avgPriceCol = colIdx; score += 2
                    }
                    ltpCol == null && (
                        h == "ltp" || h == "cmp" || h == "nav" || h.contains("current nav") ||
                            h.contains("market price") || h.contains("closing price") || h.contains("last price") ||
                            h.contains("current price") || h.contains("nav rate")
                        ) -> {
                        ltpCol = colIdx; score += 2
                    }
                    investedCol == null && (
                        h.contains("invested") || h.contains("cost val") || h.contains("buy val") ||
                            h.contains("purchase val") || h.contains("total cost") || h == "investment" ||
                            h == "cost"
                        ) -> {
                        investedCol = colIdx; score += 3
                    }
                    currentValCol == null && (
                        h.contains("cur val") || h.contains("current val") || h.contains("market val") ||
                            h.contains("present val") || h.contains("valuation") || h.contains("total val") ||
                            h == "value" || h == "cur. val"
                        ) -> {
                        currentValCol = colIdx; score += 3
                    }
                    folioCol == null && (h.contains("folio") || h.contains("dp id") || h.contains("broker") || h == "amc") -> {
                        folioCol = colIdx; score += 1
                    }
                }
            }

            val hasIdentifier = nameCol != null || isinCol != null
            val hasNumeric = unitsCol != null || investedCol != null || currentValCol != null || ltpCol != null
            if (hasIdentifier && hasNumeric && score > bestScore) {
                bestScore = score
                best = HeaderMapping(
                    rowIndex = i,
                    nameCol = nameCol,
                    isinCol = isinCol,
                    typeCol = typeCol,
                    unitsCol = unitsCol,
                    avgPriceCol = avgPriceCol,
                    ltpCol = ltpCol,
                    investedCol = investedCol,
                    currentValCol = currentValCol,
                    folioCol = folioCol
                )
            }
        }
        return best
    }

    /**
     * Pure-Kotlin XLSX reader using ZipInputStream + XmlPullParser.
     * Reads `xl/sharedStrings.xml` and every `xl/worksheets/sheet*.xml` tab cleanly without heavy external libs.
     */
    private fun extractXlsxSheets(bytes: ByteArray): List<List<List<String>>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val lower = entry.name.lowercase()
                if (lower == "xl/sharedstrings.xml" || (lower.startsWith("xl/worksheets/sheet") && lower.endsWith(".xml"))) {
                    entries[lower] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedstrings.xml"]?.let(::parseSharedStringsXml) ?: emptyList()
        val sheetKeys = entries.keys.filter { it.startsWith("xl/worksheets/sheet") }.sorted()
        return sheetKeys.mapNotNull { key ->
            entries[key]?.let { parseWorksheetXml(it, sharedStrings) }
        }
    }

    private fun parseSharedStringsXml(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xmlBytes.toString(Charsets.UTF_8)))
        var inSi = false
        var inText = false
        val sb = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; sb.setLength(0) }
                    "t" -> if (inSi) inText = true
                }
                XmlPullParser.TEXT -> if (inSi && inText) sb.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inText = false
                    "si" -> { list += sb.toString(); inSi = false }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(
        xmlBytes: ByteArray,
        sharedStrings: List<String>
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xmlBytes.toString(Charsets.UTF_8)))

        var currentRow = mutableListOf<String>()
        var currentCellType = ""
        var currentColIndex = -1
        var inValue = false
        var inInlineText = false
        val valueBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        currentCellType = parser.getAttributeValue(null, "t").orEmpty()
                        val cellRef = parser.getAttributeValue(null, "r").orEmpty()
                        currentColIndex = columnRefToIndex(cellRef, currentRow.size)
                        valueBuf.setLength(0)
                    }
                    "v" -> inValue = true
                    "t" -> if (currentCellType == "inlineStr") inInlineText = true
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineText) valueBuf.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val rawVal = valueBuf.toString()
                        val resolved = when (currentCellType) {
                            "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            else -> rawVal
                        }
                        if (currentColIndex >= 0) {
                            while (currentRow.size < currentColIndex) currentRow.add("")
                            if (currentRow.size == currentColIndex) currentRow.add(resolved)
                            else currentRow[currentColIndex] = resolved
                        }
                    }
                    "row" -> {
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRefToIndex(ref: String, fallback: Int): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return fallback
        var index = 0
        for (ch in letters) {
            index = index * 26 + (ch - 'A' + 1)
        }
        return (index - 1).coerceAtLeast(0)
    }

    private fun parseHtmlTableRows(html: String): List<List<String>> {
        val rowRegex = Regex("""<tr[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("""<t[hd][^>]*>(.*?)</t[hd]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val tagRegex = Regex("""<[^>]+>""")

        return rowRegex.findAll(html).mapNotNull { rowMatch ->
            val cells = cellRegex.findAll(rowMatch.groupValues[1]).map { cellMatch ->
                cellMatch.groupValues[1]
                    .replace(tagRegex, " ")
                    .replace("&amp;", "&")
                    .replace("&nbsp;", " ")
                    .replace("&#39;", "'")
                    .replace("&quot;", "\"")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }.toList()
            cells.takeIf { it.any { c -> c.isNotBlank() } }
        }.toList()
    }

    private fun parseDelimitedCsv(text: String): List<List<String>> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n').filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        // Auto-detect delimiter (comma, tab, or semicolon) across first few lines
        val sample = lines.take(10)
        val commaCount = sample.sumOf { it.count { c -> c == ',' } }
        val tabCount = sample.sumOf { it.count { c -> c == '\t' } }
        val semiCount = sample.sumOf { it.count { c -> c == ';' } }
        val delimiter = when {
            tabCount > commaCount && tabCount > semiCount -> '\t'
            semiCount > commaCount -> ';'
            else -> ','
        }

        return lines.map { line -> splitCsvLine(line, delimiter) }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(cur.toString().trim())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString().trim())
        return result
    }

    private fun classifyAsset(
        name: String,
        isin: String,
        source: PortfolioStatementSource
    ): String {
        val upperIsin = isin.uppercase()
        val lowerName = name.lowercase()
        val isNps = "nps" in lowerName || "pension fund" in lowerName || "pfm" in lowerName ||
            "tier i" in lowerName || "tier ii" in lowerName || "tier-1" in lowerName || "tier-2" in lowerName ||
            "scheme e -" in lowerName || "scheme c -" in lowerName || "scheme g -" in lowerName
        return when {
            isNps && ("tier ii" in lowerName || "tier-ii" in lowerName || "tier 2" in lowerName || "tier-2" in lowerName) -> "NPS_TIER_2"
            isNps -> "NPS_TIER_1"
            upperIsin.startsWith("INF") -> "MUTUAL_FUND"
            upperIsin.startsWith("INE") -> "STOCK"
            source == PortfolioStatementSource.MFCENTRAL -> "MUTUAL_FUND"
            mfNameKeywords.any { it in lowerName } -> "MUTUAL_FUND"
            else -> "STOCK"
        }
    }

    private fun shouldSkipTitle(title: String): Boolean {
        val lower = title.lowercase().trim()
        if (lower.length < 2) return true
        return skipRowKeywords.any { lower == it || lower.startsWith("$it ") || lower.contains("grand total") }
    }

    private fun extractPositiveNumbers(text: String): List<Double> =
        numberTokenRegex.findAll(text)
            .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
            .filter { it > 0.0 }
            .toList()

    private fun parseAmount(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .replace(" ", "")
            .trim()
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
    }

    private fun deduplicateHoldings(items: List<ParsedHoldingItem>): List<ParsedHoldingItem> {
        val map = LinkedHashMap<String, ParsedHoldingItem>()
        for (item in items) {
            val key = if (item.isinOrCode.isNotBlank()) {
                "${item.isinOrCode.uppercase()}|${item.assetClass}"
            } else {
                "${item.name.lowercase().trim()}|${item.assetClass}"
            }
            val existing = map[key]
            if (existing == null || item.currentValue > existing.currentValue) {
                map[key] = item
            }
        }
        return map.values.toList()
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        var name = "statement"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx) ?: name
                }
            }
        }
        return name
    }

    fun buildSampleCsvTemplate(): String = buildString {
        appendLine("Type,Name,ISIN,Units,Avg Buy Price,Current Price,Invested Amount,Current Value,Folio")
        appendLine("STOCK,Reliance Industries Ltd,INE002A01018,10,2450.00,2910.00,24500.00,29100.00,CDSL-120816")
        appendLine("STOCK,Tata Consultancy Services Ltd,INE467B01029,5,3620.00,4050.00,18100.00,20250.00,NSDL-IN300")
        appendLine("MUTUAL_FUND,Parag Parikh Flexi Cap Fund Direct Growth,INF879O01027,250.450,62.50,84.10,15653.13,21062.85,10459821")
        appendLine("MUTUAL_FUND,UTI Nifty 50 Index Fund Direct Growth,INF789F01XA0,120.000,138.00,165.40,16560.00,19848.00,50983412")
        appendLine("NPS_TIER_1,SBI Pension Fund Scheme E Tier I,PRAN110099887766,1420.500,38.20,49.85,54263.10,70811.93,NSDL-CRA")
        appendLine("NPS_TIER_2,HDFC Pension Fund Scheme E Tier II,PRAN110099887766,410.000,41.00,48.50,16810.00,19885.00,NSDL-CRA")
    }
}

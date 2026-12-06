package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.CryptoHoldingEntity
import com.example.data.network.LiveMarketApi
import com.example.domain.FinanceCalculators
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ParsedCryptoAddressItem(
    val idKey: String,
    val coinId: String,
    val symbol: String,
    val coinName: String,
    val network: String = "",
    val publicAddress: String,
    val destinationTag: String = "",
    val walletName: String = "Watch-Only",
    val quantity: Double = 0.0,
    val avgBuyPriceInr: Double = 0.0,
    val notes: String = ""
) {
    fun formatImportLine(): String {
        val coinTag = if (network.isNotBlank()) "$symbol-$network" else symbol
        val base = "$coinTag:$publicAddress:$destinationTag"
        return if (notes.isNotBlank()) "$base NOTES::$notes" else base
    }
}

sealed class CryptoAddressParseResult {
    data class Success(
        val items: List<ParsedCryptoAddressItem>,
        val sourceName: String,
        val formatDetected: String
    ) : CryptoAddressParseResult()

    data class Error(val message: String) : CryptoAddressParseResult()
}

object CryptoAddressExportImport {

    @Volatile
    private var pdfBoxReady = false

    private val noteMarkerRegex = Regex("""(?i)\(?\bNOTES?\s*::\s*(.+?)\)?\s*$""")
    private val standaloneNoteRegex = Regex("""(?i)^\s*\(?\s*NOTES?\s*::?\s*(.+?)\s*\)?\s*$""")

    // Regex for structured colon format like:
    // XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f:
    // XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f:123456
    // USDT-TRC20:TQn9Y2khEsLJW1ChVWFMSMeRDow5KcbLSE:
    // USDT:TRC20:TQn9Y2khEsLJW1ChVWFMSMeRDow5KcbLSE
    // USDC_ERC20:0x742d35Cc6634C0532925a3b844Bc454e4438f44e:
    private val colonLineRegex = Regex(
        """(?i)\b([A-Z]{2,10}(?:[-_/][A-Z0-9]{2,12})?)\s*:\s*([A-Za-z0-9]{20,100})(?:\s*:\s*([0-9]{0,12}))?(?:\s*:\s*)?"""
    )
    private val coinNetAddrRegex = Regex(
        """(?i)\b(USDT|USDC)\s*:\s*(ERC20|ERC-20|TRC20|TRC-20|BEP20|BEP-20|BSC|POLYGON|MATIC|SOLANA|SOL|ARBITRUM|ARB|BASE|OPTIMISM|OP|AVAXC|AVAX)\s*:\s*([A-Za-z0-9]{20,100})(?:\s*:\s*([0-9]{0,12}))?"""
    )

    private val bareAddressRegex = Regex(
        """\b(0x[a-fA-F0-9]{40}|bc1[a-zA-HJ-NP-Z0-9]{25,62}|[13][a-km-zA-HJ-NP-Z1-9]{25,34}|r[1-9A-HJ-NP-Za-km-z]{24,34}|T[1-9A-HJ-NP-Za-km-z]{33}|D[5-9A-HJ-NP-U][1-9A-HJ-NP-Za-km-z]{32}|[LM][a-km-zA-HJ-NP-Z1-9]{26,33}|ltc1[a-zA-HJ-NP-Z0-9]{25,62})\b"""
    )

    fun buildExportLine(holding: CryptoHoldingEntity): String {
        val coinTag = if (holding.network.isNotBlank()) "${holding.symbol}-${holding.network}" else holding.symbol
        val addrPart = holding.publicAddress.trim()
        val tagPart = holding.destinationTag.trim()
        val base = "$coinTag:$addrPart:$tagPart"
        return if (holding.notes.isNotBlank()) "$base NOTES::${holding.notes.trim()}" else base
    }

    fun buildExportText(holdings: List<CryptoHoldingEntity>): String {
        if (holdings.isEmpty()) return ""
        return holdings.joinToString("\n") { h ->
            val coinTag = if (h.network.isNotBlank()) "${h.symbol}-${h.network}" else h.symbol
            val line = "$coinTag:${h.publicAddress.trim()}:${h.destinationTag.trim()}"
            if (h.notes.isNotBlank()) "$line\nNOTES::${h.notes.trim()}" else line
        }
    }

    suspend fun parseFromUri(context: Context, uri: Uri): CryptoAddressParseResult = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveFileName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext CryptoAddressParseResult.Error("Unable to open the selected file.")
            if (bytes.isEmpty()) {
                return@withContext CryptoAddressParseResult.Error("The selected file is empty.")
            }

            val lower = fileName.lowercase(Locale.US)
            val isPdf = lower.endsWith(".pdf") ||
                (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
                    bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte())
            val isXlsx = lower.endsWith(".xlsx") || lower.endsWith(".xlsm") ||
                (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
                    bytes[2] == 3.toByte() && bytes[3] == 4.toByte())

            when {
                isPdf -> {
                    if (!pdfBoxReady) {
                        PDFBoxResourceLoader.init(context.applicationContext)
                        pdfBoxReady = true
                    }
                    val text = PDDocument.load(ByteArrayInputStream(bytes)).use { doc ->
                        PDFTextStripper().apply { sortByPosition = true }.getText(doc)
                    }
                    val items = parseRawText(text)
                    if (items.isEmpty()) {
                        CryptoAddressParseResult.Error(
                            "No crypto addresses found in PDF \"$fileName\". Expected formats like XRP:rAddress: or tabular columns."
                        )
                    } else {
                        CryptoAddressParseResult.Success(items, fileName, "PDF")
                    }
                }
                isXlsx -> {
                    val sheets = extractXlsxSheets(bytes)
                    val fromTable = sheets.flatMap { parseTabularRows(it) }
                    val fromCells = sheets.flatMap { rows ->
                        val joined = rows.joinToString("\n") { row -> row.filter { it.isNotBlank() }.joinToString(" ") }
                        parseRawText(joined)
                    }
                    val merged = deduplicate(if (fromTable.isNotEmpty()) fromTable + fromCells else fromCells)
                    if (merged.isEmpty()) {
                        CryptoAddressParseResult.Error(
                            "No crypto addresses found in Excel file \"$fileName\"."
                        )
                    } else {
                        CryptoAddressParseResult.Success(merged, fileName, "Excel (.xlsx)")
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
                        val parsed = deduplicate(parseTabularRows(rows) + parseRawText(rows.joinToString("\n") { it.joinToString(" ") }))
                        if (parsed.isEmpty()) {
                            CryptoAddressParseResult.Error("No crypto addresses found in HTML/XLS file \"$fileName\".")
                        } else {
                            CryptoAddressParseResult.Success(parsed, fileName, "Excel (.xls)")
                        }
                    } else {
                        val csvRows = parseCsvRows(rawText)
                        val tableItems = parseTabularRows(csvRows)
                        val textItems = parseRawText(rawText)
                        val merged = deduplicate(if (tableItems.isNotEmpty()) tableItems + textItems else textItems)
                        if (merged.isEmpty()) {
                            CryptoAddressParseResult.Error("No crypto addresses recognized in \"$fileName\".")
                        } else {
                            val fmt = if (lower.endsWith(".csv")) "CSV" else "Text"
                            CryptoAddressParseResult.Success(merged, fileName, fmt)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            CryptoAddressParseResult.Error(t.message ?: "Failed to parse crypto addresses file.")
        }
    }

    fun parseFromText(rawText: String): CryptoAddressParseResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return CryptoAddressParseResult.Error("Paste one or more addresses (e.g. XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f:).")
        }
        val csvRows = parseCsvRows(trimmed)
        val tableItems = if (csvRows.size >= 2 && csvRows.first().size >= 2) parseTabularRows(csvRows) else emptyList()
        val lineItems = parseRawText(trimmed)
        val merged = deduplicate(if (tableItems.isNotEmpty()) tableItems + lineItems else lineItems)
        return if (merged.isEmpty()) {
            CryptoAddressParseResult.Error("No valid crypto addresses detected. Example: XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f: NOTES::My Wallet")
        } else {
            CryptoAddressParseResult.Success(merged, "Pasted Text", "Bulk Text")
        }
    }

    private fun parseRawText(rawText: String): List<ParsedCryptoAddressItem> {
        val result = mutableListOf<ParsedCryptoAddressItem>()
        val lines = rawText.replace("\r\n", "\n").replace("\r", "\n").split("\n")

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isBlank()) continue

            // Check if this line is a standalone NOTES:: line applying to the previous parsed item
            val standaloneNote = standaloneNoteRegex.matchEntire(line)
            if (standaloneNote != null) {
                val noteVal = standaloneNote.groupValues[1].trim()
                if (noteVal.isNotBlank() && result.isNotEmpty()) {
                    val last = result.removeAt(result.lastIndex)
                    val combinedNote = if (last.notes.isBlank()) noteVal else "${last.notes} | $noteVal"
                    result.add(last.copy(notes = combinedNote))
                }
                continue
            }

            // Extract inline NOTES::... suffix if present
            var workingLine = line
            var inlineNote = ""
            val inlineMatch = noteMarkerRegex.find(workingLine)
            if (inlineMatch != null) {
                inlineNote = inlineMatch.groupValues[1].trim()
                workingLine = workingLine.removeRange(inlineMatch.range).trim()
            }

            var matchedOnLine = false

            // Pattern 1: USDT:TRC20:TAddress[:tag] or USDC:ERC20:0xAddress
            for (m in coinNetAddrRegex.findAll(workingLine)) {
                val coinSym = m.groupValues[1].uppercase(Locale.US)
                val netRaw = m.groupValues[2]
                val address = m.groupValues[3].trim()
                val tag = m.groupValues[4].trim()
                val coin = resolveCoin(coinSym, address) ?: continue
                val normNet = normalizeNetwork(coin.first, netRaw, address)
                result.add(
                    ParsedCryptoAddressItem(
                        idKey = "${coin.first}|$normNet|${address.lowercase(Locale.US)}|$tag",
                        coinId = coin.first,
                        symbol = coin.second,
                        coinName = coin.third,
                        network = normNet,
                        publicAddress = address,
                        destinationTag = if (coin.first == "ripple") tag else "",
                        walletName = inferWalletFromNote(inlineNote),
                        notes = inlineNote
                    )
                )
                matchedOnLine = true
            }

            // Pattern 2: COIN[-NET]:ADDRESS[:TAG] (e.g. XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f:)
            if (!matchedOnLine) {
                for (m in colonLineRegex.findAll(workingLine)) {
                    val prefix = m.groupValues[1].trim()
                    val address = m.groupValues[2].trim()
                    val tag = m.groupValues[3].trim()
                    if (!looksLikeCryptoAddress(address)) continue

                    val splitParts = prefix.split('-', '_', '/')
                    val coinToken = splitParts.firstOrNull().orEmpty()
                    val netToken = splitParts.getOrNull(1).orEmpty()
                    val coin = resolveCoin(coinToken, address) ?: continue
                    val normNet = normalizeNetwork(coin.first, netToken, address)

                    result.add(
                        ParsedCryptoAddressItem(
                            idKey = "${coin.first}|$normNet|${address.lowercase(Locale.US)}|$tag",
                            coinId = coin.first,
                            symbol = coin.second,
                            coinName = coin.third,
                            network = normNet,
                            publicAddress = address,
                            destinationTag = if (coin.first == "ripple") tag else "",
                            walletName = inferWalletFromNote(inlineNote),
                            notes = inlineNote
                        )
                    )
                    matchedOnLine = true
                }
            }

            // Pattern 3: Bare address on a line (auto-infer coin)
            if (!matchedOnLine) {
                for (m in bareAddressRegex.findAll(workingLine)) {
                    val address = m.groupValues[1].trim()
                    val coin = resolveCoin("", address) ?: continue
                    val normNet = normalizeNetwork(coin.first, "", address)
                    result.add(
                        ParsedCryptoAddressItem(
                            idKey = "${coin.first}|$normNet|${address.lowercase(Locale.US)}|",
                            coinId = coin.first,
                            symbol = coin.second,
                            coinName = coin.third,
                            network = normNet,
                            publicAddress = address,
                            destinationTag = "",
                            walletName = inferWalletFromNote(inlineNote),
                            notes = inlineNote
                        )
                    )
                }
            }
        }
        return deduplicate(result)
    }

    private fun parseTabularRows(rows: List<List<String>>): List<ParsedCryptoAddressItem> {
        if (rows.size < 2) return emptyList()
        var headerIdx = -1
        var addrCol = -1
        var coinCol = -1
        var netCol = -1
        var tagCol = -1
        var walletCol = -1
        var qtyCol = -1
        var avgBuyCol = -1
        var notesCol = -1

        for (i in 0 until minOf(rows.size, 15)) {
            val cols = rows[i].map { it.trim().lowercase(Locale.US) }
            val foundAddr = cols.indexOfFirst {
                it.contains("address") || it.contains("wallet addr") || it == "addr" || it == "publicaddress"
            }
            if (foundAddr >= 0) {
                headerIdx = i
                addrCol = foundAddr
                coinCol = cols.indexOfFirst { it == "symbol" || it == "coin" || it == "asset" || it == "currency" || it == "token" || it == "ticker" }
                netCol = cols.indexOfFirst { it.contains("network") || it.contains("chain") }
                tagCol = cols.indexOfFirst { it.contains("tag") || it.contains("memo") || it.contains("dest") }
                walletCol = cols.indexOfFirst { it == "wallet" || it.contains("exchange") || it.contains("custody") }
                qtyCol = cols.indexOfFirst { it.contains("qty") || it.contains("quantity") || it.contains("balance") || it.contains("units") }
                avgBuyCol = cols.indexOfFirst { it.contains("avg") || it.contains("buy price") || it.contains("cost") }
                notesCol = cols.indexOfFirst { it.contains("note") || it.contains("remark") || it.contains("comment") || it.contains("label") }
                break
            }
        }
        if (headerIdx < 0 || addrCol < 0) return emptyList()

        val items = mutableListOf<ParsedCryptoAddressItem>()
        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            val addr = row.getOrNull(addrCol)?.trim().orEmpty()
            if (addr.length < 20 || !looksLikeCryptoAddress(addr)) continue

            val coinHint = if (coinCol >= 0) row.getOrNull(coinCol)?.trim().orEmpty() else ""
            val netHint = if (netCol >= 0) row.getOrNull(netCol)?.trim().orEmpty() else ""
            val tagHint = if (tagCol >= 0) row.getOrNull(tagCol)?.trim()?.filter(Char::isDigit).orEmpty() else ""
            val walletHint = if (walletCol >= 0) row.getOrNull(walletCol)?.trim().orEmpty() else ""
            val qty = if (qtyCol >= 0) parseNumber(row.getOrNull(qtyCol)) else 0.0
            val avgBuy = if (avgBuyCol >= 0) parseNumber(row.getOrNull(avgBuyCol)) else 0.0
            val notes = if (notesCol >= 0) row.getOrNull(notesCol)?.trim().orEmpty() else ""

            val coin = resolveCoin(coinHint, addr) ?: continue
            val normNet = normalizeNetwork(coin.first, netHint, addr)
            items.add(
                ParsedCryptoAddressItem(
                    idKey = "${coin.first}|$normNet|${addr.lowercase(Locale.US)}|$tagHint",
                    coinId = coin.first,
                    symbol = coin.second,
                    coinName = coin.third,
                    network = normNet,
                    publicAddress = addr,
                    destinationTag = if (coin.first == "ripple") tagHint else "",
                    walletName = walletHint.ifBlank { inferWalletFromNote(notes) },
                    quantity = qty,
                    avgBuyPriceInr = avgBuy,
                    notes = notes
                )
            )
        }
        return deduplicate(items)
    }

    private fun resolveCoin(token: String, address: String): Triple<String, String, String>? {
        val clean = token.trim().uppercase(Locale.US)
        if (clean.isNotEmpty()) {
            val direct = LiveMarketApi.supportedCoins.find {
                it.second.equals(clean, ignoreCase = true) ||
                    it.first.equals(clean, ignoreCase = true) ||
                    it.third.equals(clean, ignoreCase = true)
            }
            if (direct != null) return direct
            when (clean) {
                "RIPPLE" -> return LiveMarketApi.supportedCoins.find { it.first == "ripple" }
                "TETHER" -> return LiveMarketApi.supportedCoins.find { it.first == "tether" }
                "USDCOIN" -> return LiveMarketApi.supportedCoins.find { it.first == "usd-coin" }
                "MATIC", "POL" -> return LiveMarketApi.supportedCoins.find { it.first == "matic-network" }
                "TRON" -> return LiveMarketApi.supportedCoins.find { it.first == "tron" }
                "BINANCE", "BSC" -> return LiveMarketApi.supportedCoins.find { it.first == "binancecoin" }
            }
        }
        val inferredId = LiveMarketApi.inferCoinIdFromAddress(address) ?: return null
        return LiveMarketApi.supportedCoins.find { it.first == inferredId }
    }

    private fun normalizeNetwork(coinId: String, rawNet: String, address: String): String {
        val allowed = LiveMarketApi.networksForCoin(coinId)
        if (allowed.isEmpty()) return ""
        val clean = rawNet.trim().uppercase(Locale.US).replace("-", "").replace("_", "").replace(" ", "")
        val mapped = when (clean) {
            "ERC20", "ETH", "ETHEREUM" -> "ERC20"
            "TRC20", "TRX", "TRON" -> "TRC20"
            "BEP20", "BSC", "BNB", "BNBSMARTCHAIN" -> "BEP20"
            "POLYGON", "MATIC", "POL" -> "POLYGON"
            "SOLANA", "SOL", "SPL" -> "SOLANA"
            "ARBITRUM", "ARB", "ARBITRUMONE" -> "ARBITRUM"
            "BASE" -> "BASE"
            "OPTIMISM", "OP" -> "OPTIMISM"
            "AVAX", "AVAXC", "AVALANCHE" -> "AVAXC"
            else -> ""
        }
        if (mapped.isNotEmpty() && allowed.any { it.code.equals(mapped, ignoreCase = true) }) {
            return mapped
        }
        return LiveMarketApi.inferNetworkForStablecoin(coinId, address)
            ?: LiveMarketApi.defaultNetworkForCoin(coinId)
    }

    private fun looksLikeCryptoAddress(addr: String): Boolean {
        val a = addr.trim()
        if (a.length < 24 || a.length > 96) return false
        if (a.contains(" ")) return false
        return a.startsWith("0x", ignoreCase = true) ||
            a.startsWith("bc1", ignoreCase = true) ||
            a.startsWith("ltc1", ignoreCase = true) ||
            a.startsWith("r") ||
            a.startsWith("T") ||
            a.startsWith("1") ||
            a.startsWith("3") ||
            a.startsWith("D") ||
            a.startsWith("L") ||
            a.startsWith("M") ||
            a.matches(Regex("^[1-9A-HJ-NP-Za-km-z]{32,44}$"))
    }

    private fun inferWalletFromNote(note: String): String {
        val l = note.lowercase(Locale.US)
        return when {
            "metamask" in l -> "MetaMask"
            "trust" in l -> "Trust Wallet"
            "ledger" in l -> "Ledger"
            "binance" in l -> "Binance"
            "coindcx" in l -> "CoinDCX"
            "phantom" in l -> "Phantom"
            else -> "Watch-Only"
        }
    }

    private fun deduplicate(items: List<ParsedCryptoAddressItem>): List<ParsedCryptoAddressItem> {
        val map = LinkedHashMap<String, ParsedCryptoAddressItem>()
        for (item in items) {
            val existing = map[item.idKey]
            if (existing == null) {
                map[item.idKey] = item
            } else {
                map[item.idKey] = existing.copy(
                    notes = existing.notes.ifBlank { item.notes },
                    quantity = if (existing.quantity > 0.0) existing.quantity else item.quantity,
                    avgBuyPriceInr = if (existing.avgBuyPriceInr > 0.0) existing.avgBuyPriceInr else item.avgBuyPriceInr,
                    walletName = if (existing.walletName != "Watch-Only") existing.walletName else item.walletName
                )
            }
        }
        return map.values.toList()
    }

    private fun parseNumber(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw.replace(",", "").replace("₹", "").replace("$", "").trim()
        return cleaned.toDoubleOrNull() ?: 0.0
    }

    // ==================== EXPORT TO EXCEL (.xlsx) ====================

    suspend fun exportToExcelXlsx(
        context: Context,
        uri: Uri,
        holdings: List<CryptoHoldingEntity>
    ): Int = withContext(Dispatchers.IO) {
        val headers = listOf(
            "Coin", "Symbol", "Network", "PublicAddress", "DestinationTag",
            "Wallet", "Quantity", "AvgBuyPriceINR", "LivePriceINR", "LiveValueINR",
            "Notes", "QuickImportLine"
        )
        val rows = mutableListOf<List<String>>()
        rows.add(headers)
        for (h in holdings) {
            val livePrice = if (h.currentPriceInr > 0.0) h.currentPriceInr else h.avgBuyPriceInr
            val liveVal = h.quantity * livePrice
            rows.add(
                listOf(
                    h.coinName,
                    h.symbol,
                    h.network,
                    h.publicAddress,
                    h.destinationTag,
                    h.walletName,
                    "%.8f".format(Locale.US, h.quantity).trimEnd('0').trimEnd('.').ifBlank { "0" },
                    "%.2f".format(Locale.US, h.avgBuyPriceInr),
                    "%.2f".format(Locale.US, livePrice),
                    "%.2f".format(Locale.US, liveVal),
                    h.notes,
                    buildExportLine(h)
                )
            )
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rIdx, cols ->
                val rowNum = rIdx + 1
                append("""<row r="$rowNum">""")
                cols.forEachIndexed { cIdx, cellVal ->
                    val colRef = excelColumnLetters(cIdx) + rowNum
                    val isNumericCol = rIdx > 0 && cIdx in 6..9 && cellVal.toDoubleOrNull() != null
                    if (isNumericCol) {
                        append("""<c r="$colRef"><v>$cellVal</v></c>""")
                    } else {
                        append("""<c r="$colRef" t="inlineStr"><is><t>${escapeXml(cellVal)}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Crypto Addresses" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        context.contentResolver.openOutputStream(uri)?.use { out ->
            ZipOutputStream(out).use { zos ->
                fun putEntry(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                putEntry("[Content_Types].xml", contentTypesXml)
                putEntry("_rels/.rels", rootRelsXml)
                putEntry("xl/workbook.xml", workbookXml)
                putEntry("xl/_rels/workbook.xml.rels", workbookRelsXml)
                putEntry("xl/worksheets/sheet1.xml", sheetXml)
            }
        } ?: throw IllegalStateException("Could not open Excel output stream.")

        holdings.size
    }

    // ==================== EXPORT TO PDF ====================

    suspend fun exportToPdf(
        context: Context,
        uri: Uri,
        holdings: List<CryptoHoldingEntity>
    ): Int = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 32f

        val titlePaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.rgb(71, 85, 105)
            textSize = 9.5f
            isAntiAlias = true
        }
        val boldPaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val monoPaint = Paint().apply {
            color = Color.rgb(30, 64, 175)
            textSize = 8.5f
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
        val notePaint = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }

        val totalVal = holdings.sumOf {
            val p = if (it.currentPriceInr > 0.0) it.currentPriceInr else it.avgBuyPriceInr
            it.quantity * p
        }
        val generatedDate = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas
        var y = 44f

        fun drawHeader() {
            canvas.drawText("Crypto Wallet Addresses & Holdings", marginX, y, titlePaint)
            y += 16f
            canvas.drawText(
                "Generated $generatedDate  •  ${holdings.size} address(es)  •  Total Value: ${FinanceCalculators.formatInr(totalVal)}",
                marginX,
                y,
                subPaint
            )
            y += 10f
            canvas.drawLine(marginX, y, pageWidth - marginX, y, linePaint)
            y += 18f
        }

        drawHeader()

        holdings.forEachIndexed { idx, h ->
            val neededHeight = if (h.notes.isNotBlank()) 66f else 52f
            if (y + neededHeight > pageHeight - 40f) {
                doc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                y = 44f
                drawHeader()
            }

            val livePrice = if (h.currentPriceInr > 0.0) h.currentPriceInr else h.avgBuyPriceInr
            val curVal = h.quantity * livePrice
            val netLabel = if (h.network.isNotBlank()) " [${LiveMarketApi.networkDisplayLabel(h.coinId, h.network)}]" else ""
            val qtyStr = "%.6f".format(Locale.US, h.quantity).trimEnd('0').trimEnd('.').ifBlank { "0" }

            canvas.drawText(
                "${idx + 1}. ${h.coinName} (${h.symbol})$netLabel  •  ${h.walletName}",
                marginX,
                y,
                boldPaint
            )
            val valStr = "$qtyStr ${h.symbol}  (${FinanceCalculators.formatInr(curVal)})"
            canvas.drawText(valStr, pageWidth - marginX - boldPaint.measureText(valStr), y, boldPaint)
            y += 14f

            // Re-importable colon line: COIN[-NET]:ADDRESS:TAG
            val coinTag = if (h.network.isNotBlank()) "${h.symbol}-${h.network}" else h.symbol
            val importLine = "$coinTag:${h.publicAddress.trim()}:${h.destinationTag.trim()}"
            canvas.drawText(importLine.take(92), marginX, y, monoPaint)
            y += 13f

            if (h.notes.isNotBlank()) {
                canvas.drawText("NOTES::${h.notes.trim().take(95)}", marginX, y, notePaint)
                y += 13f
            }

            y += 6f
            canvas.drawLine(marginX, y, pageWidth - marginX, y, linePaint)
            y += 14f
        }

        doc.finishPage(page)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            doc.writeTo(out)
        } ?: throw IllegalStateException("Could not open PDF output stream.")
        doc.close()
        holdings.size
    }

    // ==================== LOW-LEVEL PARSING HELPERS ====================

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getString(0)
                if (!n.isNullOrBlank()) return n
            }
        }
        return uri.lastPathSegment ?: "addresses"
    }

    private fun excelColumnLetters(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (line in text.lines()) {
            if (line.isBlank()) continue
            val cols = mutableListOf<String>()
            val cur = StringBuilder()
            var inQuotes = false
            for (ch in line) {
                when {
                    ch == '"' -> inQuotes = !inQuotes
                    (ch == ',' || ch == '\t' || ch == ';') && !inQuotes -> {
                        cols.add(cur.toString().trim())
                        cur.clear()
                    }
                    else -> cur.append(ch)
                }
            }
            cols.add(cur.toString().trim())
            rows.add(cols)
        }
        return rows
    }

    private fun parseHtmlTableRows(html: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val trRegex = Regex("""(?is)<tr[^>]*>(.*?)</tr>""")
        val tdRegex = Regex("""(?is)<t[dh][^>]*>(.*?)</t[dh]>""")
        val tagStrip = Regex("""<[^>]+>""")
        for (tr in trRegex.findAll(html)) {
            val cells = tdRegex.findAll(tr.groupValues[1]).map { td ->
                tagStrip.replace(td.groupValues[1], " ")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
            }.toList()
            if (cells.isNotEmpty()) rows.add(cells)
        }
        return rows
    }

    private fun extractXlsxSheets(bytes: ByteArray): List<List<List<String>>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetNames = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sorted()
        return sheetNames.mapNotNull { name ->
            entries[name]?.let { parseWorksheetXml(it, sharedStrings) }
        }
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val strings = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlBytes.toString(Charsets.UTF_8)))
        var inSi = false
        var inT = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> { inSi = true; sb.clear() }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> if (inSi && inT) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "si" -> { inSi = false; strings.add(sb.toString()) }
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlBytes.toString(Charsets.UTF_8)))

        var curRow = mutableListOf<Pair<Int, String>>()
        var cellType = ""
        var cellColIdx = -1
        var inVal = false
        var inInlineT = false
        val valBuf = StringBuilder()
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> curRow = mutableListOf()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            val ref = parser.getAttributeValue(null, "r") ?: ""
                            cellColIdx = colLettersToIndex(ref.takeWhile { it.isLetter() })
                            valBuf.clear()
                        }
                        "v" -> inVal = true
                        "t" -> inInlineT = true
                    }
                }
                XmlPullParser.TEXT -> if (inVal || inInlineT) valBuf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inVal = false
                        "t" -> inInlineT = false
                        "c" -> {
                            val raw = valBuf.toString()
                            val resolved = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            } else raw
                            val idx = if (cellColIdx >= 0) cellColIdx else curRow.size
                            curRow.add(idx to resolved.trim())
                        }
                        "row" -> {
                            if (curRow.isNotEmpty()) {
                                val maxIdx = curRow.maxOf { it.first }
                                val dense = MutableList(maxIdx + 1) { "" }
                                curRow.forEach { (i, v) -> if (i in dense.indices) dense[i] = v }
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

    private fun colLettersToIndex(letters: String): Int {
        if (letters.isEmpty()) return -1
        var idx = 0
        for (ch in letters.uppercase(Locale.US)) {
            idx = idx * 26 + (ch.code - 'A'.code + 1)
        }
        return idx - 1
    }
}

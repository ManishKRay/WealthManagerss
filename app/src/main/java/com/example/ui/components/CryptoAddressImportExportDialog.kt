package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.export.CryptoAddressExportImport
import com.example.data.export.CryptoAddressParseResult
import com.example.data.export.ParsedCryptoAddressItem
import com.example.data.local.CryptoHoldingEntity
import com.example.data.network.LiveMarketApi
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CryptoAddressImportExportDialog(
    existingHoldings: List<CryptoHoldingEntity>,
    onParseUri: suspend (Uri) -> CryptoAddressParseResult,
    onImportAddresses: (items: List<ParsedCryptoAddressItem>, autoSync: Boolean) -> Unit,
    onExportExcel: (Uri) -> Unit,
    onExportPdf: (Uri) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Import, 1 = Export

    var pastedText by remember { mutableStateOf("") }
    var isParsing by remember { mutableStateOf(false) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var parsedSourceLabel by remember { mutableStateOf<String?>(null) }
    var parsedItems by remember { mutableStateOf<List<ParsedCryptoAddressItem>>(emptyList()) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var autoSyncAfterImport by remember { mutableStateOf(true) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                isParsing = true
                parseError = null
                when (val res = onParseUri(uri)) {
                    is CryptoAddressParseResult.Success -> {
                        parsedItems = res.items
                        selectedKeys = res.items.map { it.idKey }.toSet()
                        parsedSourceLabel = "${res.sourceName} (${res.formatDetected})"
                    }
                    is CryptoAddressParseResult.Error -> {
                        parseError = res.message
                    }
                }
                isParsing = false
            }
        }
    }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) onExportExcel(uri)
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) onExportPdf(uri)
    }

    val selectedCount = parsedItems.count { it.idKey in selectedKeys }

    FullBoxThemedDialog(
        title = "Bulk Crypto Addresses",
        subtitle = "Import or export multiple wallet addresses at once via PDF, Excel (.xlsx/.xls), CSV, or text with NOTES::",
        onDismiss = onDismiss,
        confirmLabel = if (activeTab == 0 && selectedCount > 0) "Import $selectedCount Address(es)" else "Done",
        confirmTestTag = "crypto_bulk_confirm_btn",
        onConfirm = {
            if (activeTab == 0 && selectedCount > 0) {
                val chosen = parsedItems.filter { it.idKey in selectedKeys }
                onImportAddresses(chosen, autoSyncAfterImport)
                onDismiss()
            } else {
                onDismiss()
            }
        }
    ) {
        CleanTabStrip(
            tabs = listOf("Import Multiple", "Export PDF / Excel"),
            selectedIndex = activeTab,
            onSelect = { activeTab = it },
            scrollable = false
        )

        if (activeTab == 0) {
            // File picker CTA for PDF / Excel / CSV / TXT
            Button(
                onClick = {
                    runCatching {
                        filePicker.launch(
                            arrayOf(
                                "application/pdf",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.ms-excel",
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "*/*"
                            )
                        )
                    }.onFailure { onShowMessage("Document picker unavailable.") }
                },
                enabled = !isParsing,
                modifier = Modifier.fillMaxWidth().testTag("crypto_pick_bulk_file_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isParsing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Pick PDF / Excel (.xlsx, .xls) / CSV", fontWeight = FontWeight.Bold)
            }

            Text(
                text = "Or paste multiple addresses (one per line) with optional Destination Tag & NOTES::",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = pastedText,
                onValueChange = { pastedText = it },
                label = { Text("Paste Addresses + NOTES::") },
                placeholder = {
                    Text(
                        "XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f:\nNOTES::My XRP Ledger\nUSDT-TRC20:TQn9Y2khEsLJW1ChVWFMSMeRDow5KcbLSE: NOTES::Tron Main",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth().testTag("crypto_bulk_paste_input")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        parseError = null
                        when (val res = CryptoAddressExportImport.parseFromText(pastedText)) {
                            is CryptoAddressParseResult.Success -> {
                                parsedItems = res.items
                                selectedKeys = res.items.map { it.idKey }.toSet()
                                parsedSourceLabel = "${res.items.size} address(es) detected from text"
                            }
                            is CryptoAddressParseResult.Error -> {
                                parseError = res.message
                            }
                        }
                    },
                    enabled = pastedText.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("crypto_parse_pasted_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Parse Text")
                }
                OutlinedButton(
                    onClick = {
                        pastedText = "XRP:rBA7oBScBPccjDcmGhkmCY82v2ZeLa2K2f:\nNOTES::XRP Main Wallet\nUSDT-TRC20:TQn9Y2khEsLJW1ChVWFMSMeRDow5KcbLSE:\nNOTES::USDT Tron Vault"
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Example")
                }
            }

            if (!parseError.isNullOrBlank()) {
                Surface(
                    color = LossRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = parseError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = LossRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (parsedItems.isNotEmpty()) {
                Surface(
                    color = GainGreen.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ready to Import ($selectedCount / ${parsedItems.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = GainGreen
                            )
                            if (!parsedSourceLabel.isNullOrBlank()) {
                                Text(
                                    text = parsedSourceLabel!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                selectedKeys = if (selectedCount == parsedItems.size) emptySet()
                                else parsedItems.map { it.idKey }.toSet()
                            }
                        ) {
                            Text(if (selectedCount == parsedItems.size) "None" else "All")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Auto-fetch live on-chain balances & prices", style = MaterialTheme.typography.labelMedium)
                    Switch(checked = autoSyncAfterImport, onCheckedChange = { autoSyncAfterImport = it })
                }

                parsedItems.forEach { item ->
                    val checked = item.idKey in selectedKeys
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedKeys = if (checked) selectedKeys - item.idKey else selectedKeys + item.idKey
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedKeys = if (isChecked) selectedKeys + item.idKey else selectedKeys - item.idKey
                                }
                            )
                            CryptoLogoBadge(coinId = item.coinId, symbol = item.symbol, size = 28.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "${item.symbol} (${item.coinName})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (item.network.isNotBlank()) {
                                        StatusPill(
                                            LiveMarketApi.networkDisplayLabel(item.coinId, item.network),
                                            VioletCrypto
                                        )
                                    }
                                }
                                Text(
                                    text = item.publicAddress,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.destinationTag.isNotBlank()) {
                                    Text(
                                        text = "Destination Tag: ${item.destinationTag}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.notes.isNotBlank()) {
                                    Text(
                                        text = "NOTES:: ${item.notes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = GainGreen,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // EXPORT TAB
            val exportable = existingHoldings
            val exportText = remember(exportable) { CryptoAddressExportImport.buildExportText(exportable) }
            val stamp = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${exportable.size} Saved Crypto Holding(s) Ready",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Exports Coin, Network, Full Address, Destination Tag, Balance, Live Value, Notes (NOTES::), and re-importable lines.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        runCatching { exportExcelLauncher.launch("Crypto_Addresses_$stamp.xlsx") }
                            .onFailure { onShowMessage("Excel save picker unavailable.") }
                    },
                    enabled = exportable.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("crypto_export_excel_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export Excel")
                }
                FilledTonalButton(
                    onClick = {
                        runCatching { exportPdfLauncher.launch("Crypto_Addresses_$stamp.pdf") }
                            .onFailure { onShowMessage("PDF save picker unavailable.") }
                    },
                    enabled = exportable.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("crypto_export_pdf_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export PDF")
                }
            }

            if (exportText.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quick Copy Format (COIN:ADDRESS:TAG)", style = MaterialTheme.typography.labelLarge)
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(exportText))
                            onShowMessage("Copied all ${exportable.size} crypto address(es) & notes.")
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy All")
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = exportText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

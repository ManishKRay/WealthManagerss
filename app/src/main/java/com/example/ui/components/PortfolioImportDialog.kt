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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.export.ParsedHoldingItem
import com.example.data.export.PortfolioParseResult
import com.example.data.export.PortfolioStatementSource
import com.example.domain.FinanceCalculators
import com.example.ui.theme.GainGreen
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.VioletCrypto
import com.example.ui.viewmodel.DhanVaultViewModel
import kotlinx.coroutines.launch

@Composable
fun PortfolioStatementImportDialog(
    viewModel: DhanVaultViewModel,
    masked: Boolean,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val sources = remember { PortfolioStatementSource.entries }
    var selectedSource by remember { mutableStateOf(PortfolioStatementSource.CDSL) }
    var pdfPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var isParsing by remember { mutableStateOf(false) }
    var passwordPromptFile by remember { mutableStateOf<String?>(null) }
    var wrongPasswordAttempted by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var parsedItems by remember { mutableStateOf<List<ParsedHoldingItem>>(emptyList()) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var detectedFileInfo by remember { mutableStateOf<String?>(null) }
    var updateExisting by remember { mutableStateOf(true) }

    fun triggerParse(uri: Uri, password: String) {
        scope.launch {
            isParsing = true
            errorMessage = null
            passwordPromptFile = null
            when (val res = viewModel.parsePortfolioStatement(uri, selectedSource, password.trim())) {
                is PortfolioParseResult.Success -> {
                    parsedItems = res.holdings
                    selectedKeys = res.holdings.map { it.idKey }.toSet()
                    detectedFileInfo = "${res.fileName} • ${res.formatDetected}"
                    wrongPasswordAttempted = false
                }
                is PortfolioParseResult.PasswordRequired -> {
                    passwordPromptFile = res.fileName
                    wrongPasswordAttempted = res.wrongPasswordAttempted
                }
                is PortfolioParseResult.Error -> {
                    errorMessage = res.message
                }
            }
            isParsing = false
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            triggerParse(uri, pdfPassword)
        }
    }

    val saveSampleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) viewModel.exportSamplePortfolioCsv(uri)
    }

    val selectedHoldings = remember(parsedItems, selectedKeys) {
        parsedItems.filter { it.idKey in selectedKeys }
    }

    FullBoxThemedDialog(
        title = "Import Stocks, MF & NPS",
        subtitle = "Auto-import holdings from CDSL CAS, NSDL e-CAS, MFCentral or Broker CSV, Excel & PDF",
        onDismiss = onDismiss,
        confirmLabel = if (selectedHoldings.isNotEmpty()) "Import ${selectedHoldings.size} Holdings" else "Choose Statement File",
        confirmTestTag = "portfolio_import_confirm_btn",
        onConfirm = {
            if (selectedHoldings.isNotEmpty()) {
                viewModel.importParsedInvestments(selectedHoldings, updateExisting = updateExisting)
                onDismiss()
            } else {
                runCatching {
                    openDocLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "text/csv",
                            "text/comma-separated-values",
                            "text/plain",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.ms-excel",
                            "*/*"
                        )
                    )
                }.onFailure {
                    errorMessage = "File picker could not be opened on this device."
                }
            }
        }
    ) {
        // Source selector: CDSL CAS | NSDL CAS | MFCentral | Broker / Extra
        Text("Statement Source", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        CleanTabStrip(
            tabs = sources.map { it.label },
            selectedIndex = sources.indexOf(selectedSource).coerceAtLeast(0),
            onSelect = { idx ->
                selectedSource = sources[idx]
                pickedUri?.let { uri -> triggerParse(uri, pdfPassword) }
            },
            scrollable = true
        )

        // Format capability strip + source guidance
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill("CSV", MaterialTheme.colorScheme.primary)
                    StatusPill("Excel (.xlsx / .xls)", GainGreen)
                    StatusPill("PDF + Password", VioletCrypto)
                }
                Text(
                    text = selectedSource.helperHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Optional PDF Password input (especially useful for encrypted CDSL / NSDL / MFCentral CAS PDFs)
        OutlinedTextField(
            value = pdfPassword,
            onValueChange = { pdfPassword = it },
            label = { Text("PDF Password (Optional — e.g. PAN in UPPERCASE)") },
            placeholder = { Text("ABCDE1234F") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "Toggle password visibility"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("portfolio_pdf_password_input")
        )

        // Action row: Pick File + Sample CSV Template
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    runCatching {
                        openDocLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.ms-excel",
                                "*/*"
                            )
                        )
                    }.onFailure { errorMessage = "Unable to launch document picker." }
                },
                enabled = !isParsing,
                modifier = Modifier.weight(1.35f).testTag("pick_portfolio_file_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (parsedItems.isEmpty()) "Pick CSV / Excel / PDF" else "Pick Another File", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    runCatching { saveSampleLauncher.launch("wealth_manager_portfolio_template.csv") }
                },
                modifier = Modifier.weight(0.95f).testTag("save_sample_portfolio_csv_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sample CSV", maxLines = 1)
            }
        }

        if (isParsing) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                Text("Reading statement & extracting Stock, MF & NPS holdings...", style = MaterialTheme.typography.bodySmall)
            }
        }

        // Encrypted PDF Password Prompt Banner
        if (passwordPromptFile != null) {
            Surface(
                color = GoldAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (wrongPasswordAttempted) "Incorrect PDF Password" else "PDF Password Required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "\"$passwordPromptFile\" is encrypted. Enter your statement password above (for CDSL/NSDL/MFCentral CAS, try your 10-character PAN in UPPERCASE) and tap Unlock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { pickedUri?.let { triggerParse(it, pdfPassword) } },
                        enabled = pdfPassword.isNotBlank() && !isParsing,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("unlock_portfolio_pdf_btn")
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unlock & Parse PDF", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Error Banner
        if (errorMessage != null) {
            Surface(
                color = LossRed.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, LossRed.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = LossRed, modifier = Modifier.size(18.dp))
                    Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        // Parsed Holdings Verification Preview
        if (parsedItems.isNotEmpty()) {
            val stockCount = selectedHoldings.count { it.assetClass == "STOCK" }
            val mfCount = selectedHoldings.count { it.assetClass == "MUTUAL_FUND" }
            val npsCount = selectedHoldings.count { it.assetClass.startsWith("NPS_") }
            val totalCurVal = selectedHoldings.sumOf { it.currentValue }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Detected ${parsedItems.size} Holdings",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (!detectedFileInfo.isNullOrBlank()) {
                        Text(
                            text = detectedFileInfo.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = {
                        selectedKeys = if (selectedKeys.size == parsedItems.size) emptySet()
                        else parsedItems.map { it.idKey }.toSet()
                    }
                ) {
                    Text(if (selectedKeys.size == parsedItems.size) "Clear All" else "Select All")
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append("$stockCount Stocks • $mfCount MFs")
                            if (npsCount > 0) append(" • $npsCount NPS")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = FinanceCalculators.formatInr(totalCurVal, masked),
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = GainGreen
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Update existing matching holdings (by ISIN / Name)",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = updateExisting, onCheckedChange = { updateExisting = it })
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                parsedItems.forEachIndexed { idx, item ->
                    val isChecked = item.idKey in selectedKeys
                    val pnl = item.currentValue - item.investedAmount
                    val badgeLabel = when (item.assetClass) {
                        "MUTUAL_FUND" -> "MF"
                        "NPS_TIER_1" -> "NPS I"
                        "NPS_TIER_2" -> "NPS II"
                        else -> "STOCK"
                    }
                    val badgeColor = when (item.assetClass) {
                        "MUTUAL_FUND" -> MaterialTheme.colorScheme.primary
                        "NPS_TIER_1", "NPS_TIER_2" -> GoldAccent
                        else -> VioletCrypto
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isChecked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selectedKeys = if (checked) selectedKeys + item.idKey else selectedKeys - item.idKey
                                }
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Tap badge to cycle STOCK -> MUTUAL_FUND -> NPS_TIER_1 -> NPS_TIER_2
                                    Surface(
                                        color = badgeColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.clickable {
                                            val nextClass = when (item.assetClass) {
                                                "STOCK" -> "MUTUAL_FUND"
                                                "MUTUAL_FUND" -> "NPS_TIER_1"
                                                "NPS_TIER_1" -> "NPS_TIER_2"
                                                else -> "STOCK"
                                            }
                                            parsedItems = parsedItems.toMutableList().also { list ->
                                                list[idx] = item.copy(assetClass = nextClass)
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = "$badgeLabel ↻",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (item.isinOrCode.isNotBlank()) {
                                        Text(
                                            text = item.isinOrCode,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    if (item.units > 0.0) {
                                        Text(
                                            text = "${"%.3f".format(item.units).trimEnd('0').trimEnd('.')} u",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FinanceCalculators.formatInr(item.currentValue, masked),
                                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.Bold
                                )
                                if (item.investedAmount > 0.0) {
                                    Text(
                                        text = "${if (pnl >= 0) "+" else ""}${FinanceCalculators.compactInr(pnl, masked)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pnl >= 0) GainGreen else LossRed,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

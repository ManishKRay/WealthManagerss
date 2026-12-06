package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.network.CryptoPriceQuote
import com.example.data.network.LiveBullionQuote
import com.example.data.network.LiveMarketApi
import com.example.domain.FinanceCalculators
import com.example.domain.IndianBanks
import com.example.domain.InterestSlab
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CleanTabStrip
import com.example.ui.components.CryptoLogoBadge
import com.example.ui.components.CryptoWalletLogoBadge
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.theme.GainGreen
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LossRed
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch

private data class EditableSlabTier(
    val id: Int,
    val uptoAmountText: String,
    val rateText: String
)

private fun splitSpecToEditable(spec: String): Pair<List<EditableSlabTier>, String> {
    val parsed = FinanceCalculators.parseSlabs(spec)
    val capped = parsed.filter { it.maxAmount != null }.mapIndexed { idx, s ->
        val amtStr = s.maxAmount!!.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
        EditableSlabTier(id = idx + 1, uptoAmountText = amtStr, rateText = FinanceCalculators.trimRate(s.ratePercent))
    }
    val remaining = parsed.lastOrNull { it.maxAmount == null }?.ratePercent
        ?: parsed.lastOrNull()?.ratePercent
        ?: 2.5
    return capped to FinanceCalculators.trimRate(remaining)
}

private fun encodeEditableSlabs(tiers: List<EditableSlabTier>, remainingRateText: String): String {
    val slabs = mutableListOf<InterestSlab>()
    tiers.forEach { t ->
        val amt = t.uptoAmountText.replace(",", "").trim().toDoubleOrNull()
        val rate = t.rateText.trim().toDoubleOrNull()
        if (amt != null && amt > 0.0 && rate != null && rate >= 0.0) {
            slabs.add(InterestSlab(maxAmount = amt, ratePercent = rate))
        }
    }
    val remRate = remainingRateText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 2.5
    slabs.add(InterestSlab(maxAmount = null, ratePercent = remRate))
    return FinanceCalculators.encodeSlabs(slabs)
}

@Composable
fun AddEditBankDialog(
    existing: BankAccountEntity?,
    initialAccountType: String = "SAVINGS",
    defaultProfile: String,
    defaultMember: String,
    onSave: (BankAccountEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val accountTypes = listOf("SAVINGS", "CURRENT", "APP_WALLET", "CREDIT_CARD", "CASH")
    var accountType by remember { mutableStateOf(existing?.accountType ?: initialAccountType) }
    var bankCode by remember {
        mutableStateOf(
            existing?.bankCode ?: if (initialAccountType == "APP_WALLET") "PAYTM" else if (initialAccountType == "CASH") "CASH" else "SBI"
        )
    }
    var bankName by remember {
        mutableStateOf(existing?.bankName ?: IndianBanks.findByCode(bankCode).name)
    }
    var label by remember {
        mutableStateOf(
            existing?.accountLabel ?: if (initialAccountType == "APP_WALLET") "Paytm Wallet" else "Primary Savings"
        )
    }
    var accountNumber by remember { mutableStateOf(existing?.accountNumber ?: "") }
    var ifscCode by remember { mutableStateOf(existing?.ifscCode ?: "") }
    var walletMobile by remember { mutableStateOf(existing?.walletMobileNumber ?: "") }
    var upiId by remember { mutableStateOf(existing?.upiId ?: "") }
    var balanceText by remember { mutableStateOf(existing?.balance?.toString() ?: "") }
    var creditLimitText by remember { mutableStateOf(existing?.creditLimit?.takeIf { it > 0.0 }?.toString() ?: "") }
    var statementDayText by remember { mutableStateOf((existing?.statementDay ?: 1).toString()) }
    var dueDayText by remember { mutableStateOf((existing?.dueDay ?: 15).toString()) }
    var nomineeNameText by remember { mutableStateOf(existing?.nomineeName ?: "") }
    val initialSpec = existing?.interestSlabsSpec ?: IndianBanks.findByCode(bankCode).defaultSlabsSpec
    val initialSplit = remember { splitSpecToEditable(initialSpec) }
    var slabTiers by remember { mutableStateOf(initialSplit.first) }
    var remainingRateText by remember { mutableStateOf(initialSplit.second) }
    var nextSlabId by remember { mutableIntStateOf((initialSplit.first.maxOfOrNull { it.id } ?: 0) + 1) }
    val liveSlabsSpec = remember(slabTiers, remainingRateText) {
        encodeEditableSlabs(slabTiers, remainingRateText)
    }
    fun applySlabsSpec(spec: String) {
        val (tiers, rem) = splitSpecToEditable(spec)
        slabTiers = tiers
        remainingRateText = rem
        nextSlabId = (tiers.maxOfOrNull { it.id } ?: 0) + 1
    }
    var familyMember by remember { mutableStateOf(existing?.familyMember ?: defaultMember) }

    val orderedPresets = remember(accountType) {
        if (accountType == "APP_WALLET") {
            IndianBanks.presets.filter { it.code in IndianBanks.walletCodes } +
                IndianBanks.presets.filterNot { it.code in IndianBanks.walletCodes }
        } else {
            IndianBanks.presets
        }
    }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Bank / App Wallet / Card" else "Edit Account / Wallet",
        subtitle = "Full bank details (A/c No, IFSC), App Wallet mobile number & progressive interest slabs",
        onDismiss = onDismiss,
        confirmLabel = "Save Account",
        confirmTestTag = "save_bank_btn",
        onConfirm = {
            val cleanedAccNo = accountNumber.trim()
            onSave(
                BankAccountEntity(
                    id = existing?.id ?: 0,
                    bankCode = bankCode,
                    bankName = bankName.trim().ifBlank { "Account" },
                    accountLabel = label.trim().ifBlank { bankName.trim().ifBlank { "Account" } },
                    last4Digits = "",
                    accountNumber = cleanedAccNo,
                    ifscCode = ifscCode.trim().uppercase(),
                    walletMobileNumber = walletMobile.trim(),
                    upiId = upiId.trim(),
                    accountType = accountType,
                    balance = balanceText.toDoubleOrNull() ?: 0.0,
                    creditLimit = creditLimitText.toDoubleOrNull() ?: 0.0,
                    statementDay = statementDayText.toIntOrNull()?.coerceIn(1, 31) ?: 1,
                    dueDay = dueDayText.toIntOrNull()?.coerceIn(1, 31) ?: 15,
                    interestSlabsSpec = if (accountType == "SAVINGS") liveSlabsSpec else "MAX:0.0",
                    profileTag = existing?.profileTag ?: defaultProfile,
                    familyMember = familyMember,
                    nomineeName = nomineeNameText.trim(),
                    nomineeRelation = existing?.nomineeRelation ?: ""
                )
            )
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { onDelete(existing.id) } } else null
    ) {
        Text("Account / Wallet Type", style = MaterialTheme.typography.labelLarge)
        CleanTabStrip(
            tabs = listOf("Savings", "Current", "App Wallet", "Card", "Cash"),
            selectedIndex = accountTypes.indexOf(accountType).coerceAtLeast(0),
            onSelect = { idx ->
                val newType = accountTypes[idx]
                accountType = newType
                if (existing == null) {
                    if (newType == "APP_WALLET" && bankCode !in IndianBanks.walletCodes) {
                        val p = IndianBanks.findByCode("PAYTM")
                        bankCode = p.code
                        bankName = p.name
                        label = p.name
                        applySlabsSpec(p.defaultSlabsSpec)
                    } else if (newType == "CASH") {
                        val p = IndianBanks.findByCode("CASH")
                        bankCode = p.code
                        bankName = p.name
                        label = "Cash in Hand"
                    }
                }
            },
            scrollable = true
        )

        Text(
            if (accountType == "APP_WALLET") "Select App Wallet" else "Select Bank / Provider (Logo shown above card)",
            style = MaterialTheme.typography.labelLarge
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(orderedPresets) { preset ->
                FilterChip(
                    selected = bankCode == preset.code,
                    onClick = {
                        bankCode = preset.code
                        bankName = preset.name
                        if (existing == null) {
                            applySlabsSpec(preset.defaultSlabsSpec)
                            if (preset.code in IndianBanks.walletCodes) {
                                accountType = "APP_WALLET"
                                label = preset.name
                            }
                        }
                    },
                    leadingIcon = { BankLogoBadge(preset.code, size = 22.dp) },
                    label = { Text(preset.shortLabel) }
                )
            }
        }

        // Always open & editable bank / wallet name (supports Unity SFB, slice Bank, Sarvodaya, custom banks, etc.)
        OutlinedTextField(
            value = bankName,
            onValueChange = { bankName = it },
            label = { Text(if (accountType == "APP_WALLET") "App Wallet / Provider Name" else "Bank / Institution Name") },
            placeholder = { Text("e.g. Unity Small Finance Bank, slice Bank, Sarvodaya Bank") },
            leadingIcon = {
                BankLogoBadge(
                    bankCode = bankCode,
                    bankName = bankName,
                    size = 26.dp,
                    ifscCode = ifscCode
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_name_input")
        )

        OutlinedTextField(label, { label = it }, label = { Text("Account / Wallet Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        OutlinedTextField(
            value = balanceText,
            onValueChange = { balanceText = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
            label = { Text(if (accountType == "CREDIT_CARD") "Unbilled Due (₹)" else "Balance (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_balance_input")
        )

        if (accountType == "APP_WALLET") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = walletMobile,
                    onValueChange = { walletMobile = it.filter { c -> c.isDigit() || c == '+' }.take(13) },
                    label = { Text("Wallet Mobile No.") },
                    placeholder = { Text("10-digit mobile") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("wallet_mobile_input")
                )
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("UPI ID (Optional)") },
                    placeholder = { Text("name@upi") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        } else if (accountType != "CASH") {
            OutlinedTextField(
                value = accountNumber,
                onValueChange = { raw ->
                    accountNumber = raw.filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(24)
                },
                label = { Text(if (accountType == "CREDIT_CARD") "Card Number (Optional)" else "Account Number (Optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("bank_account_number_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ifscCode,
                    onValueChange = { ifscCode = it.filter(Char::isLetterOrDigit).uppercase().take(11) },
                    label = { Text("IFSC Code") },
                    placeholder = { Text("e.g. UNBA0000001") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bank_ifsc_input")
                )
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("UPI ID (Optional)") },
                    placeholder = { Text("name@bank") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (accountType == "CREDIT_CARD") {
            OutlinedTextField(
                value = creditLimitText,
                onValueChange = { creditLimitText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Credit Limit (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cc_limit_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = statementDayText,
                    onValueChange = { statementDayText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Statement Day (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("cc_stmt_day_input")
                )
                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { dueDayText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Bill Due Day (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("cc_due_day_input")
                )
            }
        } else if (accountType == "SAVINGS") {
            val previewBalance = balanceText.toDoubleOrNull() ?: 0.0
            val previewProg = remember(previewBalance, liveSlabsSpec) {
                FinanceCalculators.calculateProgressiveInterest(previewBalance, liveSlabsSpec)
            }
            val slabPresets = remember {
                listOf(
                    "Flat 2.5%" to "MAX:2.5",
                    "2.5% up to ₹1L • 3.5%" to "100000:2.5;MAX:3.5",
                    "2.5% → 3.5% → 5%" to "100000:2.5;500000:3.5;MAX:5.0",
                    "SFB 3% → 5% → 7%" to "100000:3.0;500000:5.0;MAX:7.0"
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Percent,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                "Progressive Interest Rate Slabs",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "${slabTiers.size + 1} tier${if (slabTiers.isNotEmpty()) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // 1-tap quick slab templates
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(slabPresets) { (presetLabel, presetSpec) ->
                            FilterChip(
                                selected = liveSlabsSpec == presetSpec,
                                onClick = { applySlabsSpec(presetSpec) },
                                label = { Text(presetLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // Editable capped balance tiers ("Up to ₹X @ Y%")
                    var prevCapAmount = 0.0
                    slabTiers.forEachIndexed { idx, tier ->
                        val lowerText = if (prevCapAmount <= 0.0) {
                            "Tier ${idx + 1} • Balance Up to"
                        } else {
                            "Tier ${idx + 1} • Above ${FinanceCalculators.compactInr(prevCapAmount)} up to"
                        }
                        val parsedAmt = tier.uptoAmountText.replace(",", "").toDoubleOrNull() ?: 0.0
                        if (parsedAmt > prevCapAmount) prevCapAmount = parsedAmt

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = lowerText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = { slabTiers = slabTiers.filterNot { it.id == tier.id } },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove interest slab",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = tier.uptoAmountText,
                                        onValueChange = { raw ->
                                            val clean = raw.filter { it.isDigit() || it == '.' }
                                            slabTiers = slabTiers.map {
                                                if (it.id == tier.id) it.copy(uptoAmountText = clean) else it
                                            }
                                        },
                                        label = { Text("Up to Balance (₹)") },
                                        placeholder = { Text("100000") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.35f)
                                    )
                                    OutlinedTextField(
                                        value = tier.rateText,
                                        onValueChange = { raw ->
                                            val clean = raw.filter { it.isDigit() || it == '.' }
                                            slabTiers = slabTiers.map {
                                                if (it.id == tier.id) it.copy(rateText = clean) else it
                                            }
                                        },
                                        label = { Text("Rate %") },
                                        placeholder = { Text("2.5") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.85f)
                                    )
                                }
                                // 1-tap Indian lakh/crore cap chips
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(
                                        listOf(
                                            "₹1L" to "100000",
                                            "₹5L" to "500000",
                                            "₹10L" to "1000000",
                                            "₹25L" to "2500000",
                                            "₹1Cr" to "10000000"
                                        )
                                    ) { (chipLabel, amtVal) ->
                                        AssistChip(
                                            onClick = {
                                                slabTiers = slabTiers.map {
                                                    if (it.id == tier.id) it.copy(uptoAmountText = amtVal) else it
                                                }
                                            },
                                            label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Final remaining / flat balance rate row
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (slabTiers.isEmpty()) {
                                    "Flat Rate • All Balance"
                                } else {
                                    "Above ${FinanceCalculators.compactInr(prevCapAmount)} • Remaining Balance"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = remainingRateText,
                                onValueChange = { raw -> remainingRateText = raw.filter { it.isDigit() || it == '.' } },
                                label = {
                                    Text(if (slabTiers.isEmpty()) "Interest Rate (% p.a.)" else "Rate for Remaining Balance (% p.a.)")
                                },
                                placeholder = { Text("2.5") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("remaining_slab_rate_input")
                            )
                        }
                    }

                    // Easy "+ Add Balance Slab" button
                    FilledTonalButton(
                        onClick = {
                            val lastAmt = slabTiers.mapNotNull { it.uptoAmountText.toDoubleOrNull() }.maxOrNull() ?: 0.0
                            val nextAmt = when {
                                lastAmt <= 0.0 -> "100000"
                                lastAmt < 500_000.0 -> "500000"
                                lastAmt < 1_000_000.0 -> "1000000"
                                lastAmt < 2_500_000.0 -> "2500000"
                                else -> (lastAmt.toLong() + 2_500_000L).toString()
                            }
                            val nextRate = if (slabTiers.isEmpty()) "2.5" else {
                                val prevRate = slabTiers.last().rateText.toDoubleOrNull() ?: 2.5
                                FinanceCalculators.trimRate((prevRate + 1.0).coerceAtMost(9.0))
                            }
                            slabTiers = slabTiers + EditableSlabTier(
                                id = nextSlabId++,
                                uptoAmountText = nextAmt,
                                rateText = nextRate
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("add_interest_slab_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (slabTiers.isEmpty()) "Add Balance Slab (e.g. 2.5% up to ₹1L)" else "Add Another Balance Slab",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Live summary & interest preview
                    Surface(
                        color = GainGreen.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = FinanceCalculators.formatSlabsSummary(liveSlabsSpec),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (previewBalance > 0.0) {
                                Text(
                                    text = "Est. Interest: +${FinanceCalculators.formatInr(previewProg.annualInterest)}/yr " +
                                        "(${FinanceCalculators.formatInr(previewProg.monthlyInterest)}/mo) • " +
                                        "Eff. ${"%.2f".format(previewProg.effectiveRatePercent)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GainGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        if (accountType != "CASH") {
            OutlinedTextField(
                value = nomineeNameText,
                onValueChange = { nomineeNameText = it },
                label = { Text("Nominee Name (For Audit)") },
                placeholder = { Text("e.g. Spouse / Parent Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("bank_nominee_input")
            )
        }

        Text("Family Member Tag", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("Self", "Spouse", "Parents", "Children")) { m ->
                FilterChip(selected = familyMember == m, onClick = { familyMember = m }, label = { Text(m) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditInvestmentDialog(
    initialClass: String,
    existing: InvestmentEntity?,
    bankAccounts: List<BankAccountEntity>,
    defaultProfile: String,
    defaultMember: String,
    savedGold24k10g: Double = 0.0,
    savedGold22k10g: Double = 0.0,
    savedSilverKg: Double = 0.0,
    onLiveBullionFetched: ((LiveBullionQuote) -> Unit)? = null,
    onSave: (InvestmentEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val classes = listOf(
        "FD", "RD", "BOND",
        "EPF", "PPF", "SSY", "NSC", "KVP", "POMIS", "SCSS",
        "SGB", "GOLD_SILVER",
        "MUTUAL_FUND", "STOCK", "NPS_TIER_1", "NPS_TIER_2", "REAL_ESTATE"
    )
    val classLabels = listOf(
        "FD", "RD", "Bond",
        "EPF", "PPF", "SSY", "NSC", "KVP", "PO MIS", "SCSS",
        "SGB (Gold Bond)", "Gold / Silver",
        "Mutual Fund", "Stock", "NPS Tier I", "NPS Tier II", "Real Estate"
    )
    var assetClass by remember { mutableStateOf(existing?.assetClass ?: initialClass) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var bankCode by remember {
        mutableStateOf(
            existing?.bankOrInstitutionCode ?: when {
                initialClass == "GOLD_SILVER" -> "GOLD"
                initialClass == "SGB" -> "SBI"
                FinanceCalculators.isGovtScheme(initialClass) -> "IPPB"
                else -> "SBI"
            }
        )
    }
    var bankName by remember {
        mutableStateOf(
            existing?.bankOrInstitutionName ?: when {
                initialClass == "GOLD_SILVER" -> "Home / Bank Locker"
                initialClass == "SGB" -> "RBI Sovereign Gold Bond"
                initialClass == "EPF" -> "EPFO (Provident Fund)"
                FinanceCalculators.isGovtScheme(initialClass) -> "India Post / Bank"
                else -> "State Bank of India"
            }
        )
    }
    var linkedAccId by remember { mutableLongStateOf(existing?.linkedBankAccountId ?: 0L) }
    var tickerOrScheme by remember { mutableStateOf(existing?.tickerOrSchemeCode ?: "") }
    var investedText by remember { mutableStateOf(existing?.investedAmount?.takeIf { it > 0.0 }?.let { "%.2f".format(it).trimEnd('0').trimEnd('.') } ?: "") }
    var currentValText by remember { mutableStateOf(existing?.currentValue?.takeIf { it > 0.0 }?.let { "%.2f".format(it).trimEnd('0').trimEnd('.') } ?: "") }
    var unitsText by remember { mutableStateOf(existing?.units?.takeIf { it > 0.0 }?.let { "%.3f".format(it).trimEnd('0').trimEnd('.') } ?: "") }
    var currentUnitPrice by remember { mutableDoubleStateOf(existing?.currentUnitPrice ?: 0.0) }
    var liveQuoteStatus by remember { mutableStateOf<String?>(null) }
    var isFetchingQuote by remember { mutableStateOf(false) }
    var rateText by remember {
        mutableStateOf(
            existing?.interestRate?.toString() ?: when {
                initialClass == "SGB" -> "2.5"
                FinanceCalculators.isGovtScheme(initialClass) -> FinanceCalculators.govtSchemePreset(initialClass).defaultRatePercent.toString()
                else -> "7.25"
            }
        )
    }
    var nomineeNameText by remember { mutableStateOf(existing?.nomineeName ?: "") }
    var notesText by remember { mutableStateOf(existing?.notes ?: "") }

    // Dedicated Gold & Silver Bullion state (grams, purity, purchase value, live bullion price)
    var bullionMetal by remember {
        mutableStateOf(
            if (existing?.assetClass == "GOLD_SILVER") FinanceCalculators.resolveBullionMetalType(existing)
            else "GOLD_24K"
        )
    }
    var bullionForm by remember {
        mutableStateOf(
            when {
                existing?.notes?.contains("Coin", ignoreCase = true) == true -> "Coin"
                existing?.notes?.contains("Jewellery", ignoreCase = true) == true -> "Jewellery"
                existing?.notes?.contains("Digital", ignoreCase = true) == true -> "Digital"
                else -> "Bar"
            }
        )
    }
    var buyRatePerGramText by remember {
        val initRate = when {
            existing != null && existing.avgBuyPrice > 0.0 -> existing.avgBuyPrice
            existing != null && existing.units > 0.0 && existing.investedAmount > 0.0 -> existing.investedAmount / existing.units
            else -> 0.0
        }
        mutableStateOf(if (initRate > 0.0) "%.2f".format(initRate).trimEnd('0').trimEnd('.') else "")
    }
    var liveBullionQuote by remember { mutableStateOf<LiveBullionQuote?>(null) }
    var isFetchingBullion by remember { mutableStateOf(false) }
    var bullionFetchStatus by remember { mutableStateOf<String?>(null) }

    fun liveBullionRatePerGram(metal: String, quote: LiveBullionQuote?): Double {
        if (quote != null) {
            return when (metal) {
                "SILVER_999" -> quote.silverPerGram
                "GOLD_22K" -> quote.gold22kPerGram
                "GOLD_18K" -> quote.gold18kPerGram
                else -> quote.gold24kPerGram
            }
        }
        val fromSaved = FinanceCalculators.bullionPerGramFromRates(metal, savedGold24k10g, savedGold22k10g, savedSilverKg)
        if (fromSaved > 0.0) return fromSaved
        return if (existing?.assetClass == "GOLD_SILVER" && existing.currentUnitPrice > 0.0) existing.currentUnitPrice else 0.0
    }

    fun triggerBullionFetch() {
        scope.launch {
            isFetchingBullion = true
            bullionFetchStatus = null
            LiveMarketApi.fetchLiveBullionRates()
                .onSuccess { q ->
                    liveBullionQuote = q
                    onLiveBullionFetched?.invoke(q)
                    val rateG = liveBullionRatePerGram(bullionMetal, q)
                    currentUnitPrice = rateG
                    val g = unitsText.toDoubleOrNull() ?: 0.0
                    if (g > 0.0 && rateG > 0.0) {
                        currentValText = "%.2f".format(g * rateG)
                    }
                    bullionFetchStatus = "Live • ${q.sourceName}"
                }
                .onFailure { err ->
                    bullionFetchStatus = err.message ?: "Could not fetch bullion rates."
                }
            isFetchingBullion = false
        }
    }

    LaunchedEffect(assetClass) {
        if ((assetClass == "GOLD_SILVER" || assetClass == "SGB") && liveBullionQuote == null) {
            triggerBullionFetch()
        }
    }

    LaunchedEffect(assetClass, bullionMetal, liveBullionQuote) {
        if (assetClass == "GOLD_SILVER" || assetClass == "SGB") {
            val metal = if (assetClass == "SGB") "GOLD_24K" else bullionMetal
            val rateG = liveBullionRatePerGram(metal, liveBullionQuote)
            if (rateG > 0.0) {
                currentUnitPrice = rateG
                val g = unitsText.toDoubleOrNull() ?: 0.0
                if (g > 0.0) {
                    currentValText = "%.2f".format(g * rateG)
                }
            }
        }
    }

    val initialStartMillis = existing?.startDateMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
    val defaultTenureMonths = when {
        initialClass == "SGB" -> 8 * 12
        FinanceCalculators.isGovtScheme(initialClass) -> FinanceCalculators.govtSchemePreset(initialClass).defaultTenureYears * 12
        else -> 12
    }
    val initialMaturityMillis = existing?.maturityDateMillis?.takeIf { it > initialStartMillis }
        ?: FinanceCalculators.addCalendarMonths(initialStartMillis, defaultTenureMonths)
    val initialDaysDiff = FinanceCalculators.daysBetween(initialStartMillis, initialMaturityMillis).coerceAtLeast(1L)
    val initialUnit = remember(existing) {
        if (existing != null && existing.maturityDateMillis > existing.startDateMillis) {
            if (initialDaysDiff % 30L != 0L && initialDaysDiff % 365L != 0L) "DAYS" else "MONTHS"
        } else "MONTHS"
    }
    val initialTenureVal = remember(existing) {
        if (initialUnit == "DAYS") initialDaysDiff.toString()
        else ((initialDaysDiff + 15L) / 30L).coerceAtLeast(1L).toString()
    }

    var startDateMillis by remember { mutableLongStateOf(initialStartMillis) }
    var startDateText by remember { mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(initialStartMillis)) }
    var showStartDatePicker by remember { mutableStateOf(false) }

    var maturityDateMillis by remember { mutableLongStateOf(initialMaturityMillis) }
    var maturityDateText by remember { mutableStateOf(FinanceCalculators.formatDateDdMmYyyy(initialMaturityMillis)) }
    var showMaturityDatePicker by remember { mutableStateOf(false) }

    var tenureUnit by remember { mutableStateOf(initialUnit) } // DAYS, MONTHS, YEARS
    var tenureValueText by remember { mutableStateOf(initialTenureVal) }
    var compounding by remember { mutableStateOf(existing?.compoundingFrequency ?: "QUARTERLY") }
    var sipText by remember { mutableStateOf(existing?.monthlySipAmount?.toString() ?: "") }
    var rentalText by remember { mutableStateOf(existing?.monthlyRentalIncome?.toString() ?: "") }
    var familyMember by remember { mutableStateOf(existing?.familyMember ?: defaultMember) }

    fun recomputeMaturityFromTenure(startMs: Long, value: Int, unit: String) {
        val safeVal = value.coerceAtLeast(1)
        val mat = when (unit) {
            "DAYS" -> FinanceCalculators.addCalendarDays(startMs, safeVal)
            "YEARS" -> FinanceCalculators.addCalendarYears(startMs, safeVal)
            else -> FinanceCalculators.addCalendarMonths(startMs, safeVal)
        }
        maturityDateMillis = mat
        maturityDateText = FinanceCalculators.formatDateDdMmYyyy(mat)
    }

    fun recomputeTenureFromMaturity(startMs: Long, matMs: Long) {
        val days = FinanceCalculators.daysBetween(startMs, matMs).coerceAtLeast(1L)
        tenureUnit = "DAYS"
        tenureValueText = days.toString()
    }

    val resolvedStartMillis = FinanceCalculators.parseDateDdMmYyyy(startDateText) ?: startDateMillis
    val resolvedMaturityMillis = (FinanceCalculators.parseDateDdMmYyyy(maturityDateText) ?: maturityDateMillis)
        .coerceAtLeast(FinanceCalculators.addCalendarDays(resolvedStartMillis, 1))

    FullBoxThemedDialog(
        title = when {
            assetClass == "GOLD_SILVER" -> if (existing == null) "Add Gold / Silver (Grams)" else "Edit Gold / Silver Holding"
            assetClass == "SGB" -> if (existing == null) "Add Sovereign Gold Bond (SGB)" else "Edit Sovereign Gold Bond"
            assetClass == "RD" -> if (existing == null) "Add Recurring Deposit (RD)" else "Edit Recurring Deposit (RD)"
            FinanceCalculators.isGovtScheme(assetClass) -> if (existing == null) "Add ${FinanceCalculators.govtSchemePreset(assetClass).shortLabel}" else "Edit ${FinanceCalculators.govtSchemePreset(assetClass).shortLabel}"
            else -> if (existing == null) "Add Investment / NPS" else "Edit Investment / NPS"
        },
        subtitle = when {
            assetClass == "GOLD_SILVER" -> "Enter weight in grams & purchase price — current value auto-fetches from live bullion rates"
            assetClass == "SGB" -> "Tracks grams at live 24K gold price + 2.5% annual RBI interest & 8-year maturity"
            assetClass == "RD" -> "Track monthly RD installments, quarterly compounding, maturity value & notes"
            FinanceCalculators.isGovtScheme(assetClass) -> FinanceCalculators.govtSchemePreset(assetClass).description
            else -> "Track FDs, RDs, Govt PF/PPF/SSY, Bonds, SGB, Stocks, MF, NPS, Gold & Real Estate"
        },
        onDismiss = onDismiss,
        confirmLabel = when {
            assetClass == "GOLD_SILVER" -> "Save Gold / Silver"
            assetClass == "SGB" -> "Save SGB"
            assetClass == "RD" -> "Save RD"
            FinanceCalculators.isGovtScheme(assetClass) -> "Save ${FinanceCalculators.govtSchemePreset(assetClass).shortLabel}"
            else -> "Save Investment"
        },
        confirmTestTag = "save_investment_btn",
        onConfirm = {
            val start = FinanceCalculators.parseDateDdMmYyyy(startDateText) ?: startDateMillis
            val hasMaturity = assetClass == "FD" || assetClass == "RD" || assetClass == "BOND" ||
                assetClass == "SGB" || FinanceCalculators.isGovtScheme(assetClass)
            val maturity = if (hasMaturity) {
                (FinanceCalculators.parseDateDdMmYyyy(maturityDateText) ?: maturityDateMillis)
                    .coerceAtLeast(FinanceCalculators.addCalendarDays(start, 1))
            } else 0L
            val parsedUnits = unitsText.toDoubleOrNull() ?: 0.0
            val buyPerGram = buyRatePerGramText.toDoubleOrNull() ?: 0.0
            val rateVal = rateText.toDoubleOrNull() ?: if (assetClass == "SGB") 2.5 else 7.0
            val monthlyRdAmt = sipText.toDoubleOrNull() ?: 0.0
            val rdCalc = if (assetClass == "RD" && monthlyRdAmt > 0.0) {
                FinanceCalculators.calculateRdMaturityValue(
                    monthlyDeposit = monthlyRdAmt,
                    annualRatePercent = rateVal,
                    compoundingFrequency = compounding,
                    startMillis = start,
                    maturityMillis = maturity
                )
            } else null

            val isGoldLike = assetClass == "GOLD_SILVER" || assetClass == "SGB"
            val invAmt = when {
                assetClass == "RD" && rdCalc != null -> rdCalc.depositedSoFar
                else -> investedText.toDoubleOrNull()
                    ?: if (isGoldLike && parsedUnits > 0.0 && buyPerGram > 0.0) parsedUnits * buyPerGram else 0.0
            }
            val resolvedUnitPrice = if (isGoldLike) {
                val metalKey = if (assetClass == "SGB") "GOLD_24K" else bullionMetal
                liveBullionRatePerGram(metalKey, liveBullionQuote).takeIf { it > 0.0 } ?: currentUnitPrice
            } else {
                currentUnitPrice
            }
            val derivedCurVal = when {
                assetClass == "RD" && rdCalc != null -> rdCalc.currentAccruedValue
                isGoldLike && parsedUnits > 0.0 && resolvedUnitPrice > 0.0 -> parsedUnits * resolvedUnitPrice
                else -> currentValText.toDoubleOrNull()
                    ?: if (parsedUnits > 0.0 && resolvedUnitPrice > 0.0) parsedUnits * resolvedUnitPrice else invAmt
            }
            val gramsCleanStr = if (parsedUnits > 0.0) "%.3f".format(parsedUnits).trimEnd('0').trimEnd('.') else ""
            val defaultName = when {
                assetClass == "GOLD_SILVER" -> {
                    val metalShort = FinanceCalculators.bullionShortBadge(bullionMetal)
                    val wtPart = if (gramsCleanStr.isNotEmpty()) " (${gramsCleanStr}g)" else ""
                    "$metalShort $bullionForm$wtPart"
                }
                assetClass == "SGB" -> "SGB Tranche${if (gramsCleanStr.isNotEmpty()) " (${gramsCleanStr}g)" else ""}"
                assetClass == "RD" -> "$bankName RD"
                FinanceCalculators.isGovtScheme(assetClass) -> FinanceCalculators.govtSchemePreset(assetClass).label
                assetClass == "NPS_TIER_1" -> "$bankName NPS Tier I"
                assetClass == "NPS_TIER_2" -> "$bankName NPS Tier II"
                else -> "$bankName $assetClass"
            }
            val finalNotes = if (assetClass == "GOLD_SILVER") {
                val base = notesText.trim()
                if (base.isBlank()) "$bullionForm • ${FinanceCalculators.bullionDisplayLabel(bullionMetal)}" else base
            } else {
                notesText.trim()
            }
            onSave(
                InvestmentEntity(
                    id = existing?.id ?: 0,
                    assetClass = assetClass,
                    name = name.trim().ifBlank { defaultName },
                    bankOrInstitutionCode = when (assetClass) {
                        "GOLD_SILVER" -> if (bullionMetal == "SILVER_999") "SILVER" else "GOLD"
                        "SGB" -> "GOLD"
                        else -> bankCode
                    },
                    bankOrInstitutionName = bankName.trim().ifBlank {
                        when (assetClass) {
                            "GOLD_SILVER" -> "Physical Vault"
                            "SGB" -> "RBI Sovereign Gold Bond"
                            else -> "Institution"
                        }
                    },
                    linkedBankAccountId = linkedAccId,
                    tickerOrSchemeCode = when (assetClass) {
                        "GOLD_SILVER" -> bullionMetal
                        "SGB" -> tickerOrScheme.trim().ifBlank { "SGB_24K" }
                        else -> tickerOrScheme.trim()
                    },
                    investedAmount = invAmt,
                    currentValue = derivedCurVal,
                    units = parsedUnits,
                    avgBuyPrice = if (parsedUnits > 0.0 && invAmt > 0.0) invAmt / parsedUnits else buyPerGram.takeIf { it > 0.0 } ?: (existing?.avgBuyPrice ?: 0.0),
                    currentUnitPrice = resolvedUnitPrice,
                    interestRate = rateVal,
                    compoundingFrequency = compounding,
                    startDateMillis = start,
                    maturityDateMillis = maturity,
                    monthlySipAmount = monthlyRdAmt,
                    monthlyRentalIncome = rentalText.toDoubleOrNull() ?: 0.0,
                    profileTag = existing?.profileTag ?: defaultProfile,
                    familyMember = familyMember,
                    nomineeName = nomineeNameText.trim(),
                    nomineeRelation = existing?.nomineeRelation ?: "",
                    notes = finalNotes
                )
            )
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { onDelete(existing.id) } } else null
    ) {
        Text("Investment Type", style = MaterialTheme.typography.labelLarge)
        CleanTabStrip(
            tabs = classLabels,
            selectedIndex = classes.indexOf(assetClass).coerceAtLeast(0),
            onSelect = { idx ->
                val chosen = classes[idx]
                assetClass = chosen
                if (existing == null) {
                    when {
                        chosen == "NPS_TIER_1" || chosen == "NPS_TIER_2" -> {
                            bankCode = "NPS"
                            bankName = "SBI Pension Funds"
                        }
                        chosen == "GOLD_SILVER" -> {
                            bankCode = "GOLD"
                            bankName = "Home / Bank Locker"
                        }
                        chosen == "SGB" -> {
                            bankCode = "GOLD"
                            bankName = "RBI Sovereign Gold Bond"
                            rateText = "2.5"
                            tenureUnit = "YEARS"
                            tenureValueText = "8"
                            recomputeMaturityFromTenure(resolvedStartMillis, 8, "YEARS")
                        }
                        FinanceCalculators.isGovtScheme(chosen) -> {
                            val preset = FinanceCalculators.govtSchemePreset(chosen)
                            bankCode = if (chosen == "EPF") "SBI" else "IPPB"
                            bankName = if (chosen == "EPF") "EPFO (Provident Fund)" else "India Post / Bank"
                            rateText = preset.defaultRatePercent.toString()
                            compounding = preset.defaultCompounding
                            tenureUnit = "YEARS"
                            tenureValueText = preset.defaultTenureYears.toString()
                            recomputeMaturityFromTenure(resolvedStartMillis, preset.defaultTenureYears, "YEARS")
                        }
                    }
                }
            },
            scrollable = true
        )

        val isNps = assetClass == "NPS_TIER_1" || assetClass == "NPS_TIER_2"
        val isBullion = assetClass == "GOLD_SILVER"
        val isSgb = assetClass == "SGB"
        val isGovt = FinanceCalculators.isGovtScheme(assetClass)

        if (isBullion) {
            // 1. Metal & Purity Selector (24K Gold Bar, 22K Gold, 18K Gold, Silver 999)
            val metalChoices = listOf(
                "GOLD_24K" to "24K Gold (999)",
                "GOLD_22K" to "22K Gold (916)",
                "GOLD_18K" to "18K Gold (750)",
                "SILVER_999" to "Silver (999)"
            )
            Text("Metal & Purity", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(metalChoices) { (code, label) ->
                    FilterChip(
                        selected = bullionMetal == code,
                        onClick = { bullionMetal = code },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Diamond,
                                contentDescription = null,
                                tint = if (code == "SILVER_999") MaterialTheme.colorScheme.outline else GoldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(label) }
                    )
                }
            }

            // 2. Live Bullion Rate Banner fetched from Bullion Website
            val activeLivePerG = liveBullionRatePerGram(bullionMetal, liveBullionQuote)
            val isSilver = bullionMetal == "SILVER_999"
            Surface(
                color = WarningAmber.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFetchingBullion) "Fetching live bullion website rate..."
                                else if (activeLivePerG > 0.0) {
                                    "Live ${FinanceCalculators.bullionShortBadge(bullionMetal)}: ${FinanceCalculators.formatInr(activeLivePerG, showDecimals = true)} / g"
                                } else "Live bullion rate unavailable",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    if (activeLivePerG > 0.0) {
                                        if (isSilver) {
                                            append("${FinanceCalculators.formatInr(activeLivePerG * 1000.0)} / 1kg")
                                        } else {
                                            append("${FinanceCalculators.formatInr(activeLivePerG * 10.0)} / 10g")
                                        }
                                    }
                                    if (!bullionFetchStatus.isNullOrBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(bullionFetchStatus)
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bullionFetchStatus?.startsWith("Live") == true) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { triggerBullionFetch() },
                            enabled = !isFetchingBullion,
                            modifier = Modifier.testTag("dialog_fetch_bullion_btn")
                        ) {
                            if (isFetchingBullion) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Sync, contentDescription = "Fetch live bullion rate", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (activeLivePerG > 0.0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(
                                onClick = {
                                    buyRatePerGramText = "%.2f".format(activeLivePerG)
                                    val g = unitsText.toDoubleOrNull() ?: 0.0
                                    if (g > 0.0) investedText = "%.2f".format(g * activeLivePerG)
                                },
                                label = { Text("Use Live Rate as Buy Price", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // 3. Form / Item Type (Bar, Coin, Jewellery, Digital)
            val forms = listOf("Bar", "Coin", "Jewellery", "Digital")
            Text("Form (Bar / Coin / Jewellery)", style = MaterialTheme.typography.labelLarge)
            CleanTabStrip(
                tabs = forms,
                selectedIndex = forms.indexOf(bullionForm).coerceAtLeast(0),
                onSelect = { bullionForm = forms[it] },
                scrollable = false
            )

            // 4. Weight in Grams + 1-Tap Gram Presets (great for gold bars & silver bars)
            OutlinedTextField(
                value = unitsText,
                onValueChange = { raw ->
                    val clean = raw.filter { c -> c.isDigit() || c == '.' }
                    unitsText = clean
                    val g = clean.toDoubleOrNull() ?: 0.0
                    val rateBuy = buyRatePerGramText.toDoubleOrNull() ?: 0.0
                    val invExisting = investedText.toDoubleOrNull() ?: 0.0
                    if (g > 0.0) {
                        if (rateBuy > 0.0) {
                            investedText = "%.2f".format(g * rateBuy)
                        } else if (invExisting > 0.0) {
                            buyRatePerGramText = "%.2f".format(invExisting / g)
                        }
                        if (activeLivePerG > 0.0) {
                            currentValText = "%.2f".format(g * activeLivePerG)
                        }
                    }
                },
                label = { Text("Weight in Grams (g)") },
                placeholder = { Text(if (isSilver) "e.g. 50, 100, 500, 1000" else "e.g. 1, 5, 10, 20, 50") },
                suffix = { Text("g", fontWeight = FontWeight.Bold) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("bullion_grams_input")
            )

            val gramPresets = if (isSilver) {
                listOf("10g" to "10", "50g" to "50", "100g" to "100", "250g" to "250", "500g" to "500", "1kg" to "1000")
            } else {
                listOf("1g" to "1", "2g" to "2", "5g" to "5", "10g" to "10", "20g" to "20", "50g" to "50", "100g" to "100")
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(gramPresets) { (lbl, valStr) ->
                    AssistChip(
                        onClick = {
                            unitsText = valStr
                            val g = valStr.toDouble()
                            val rateBuy = buyRatePerGramText.toDoubleOrNull() ?: 0.0
                            val invExisting = investedText.toDoubleOrNull() ?: 0.0
                            if (rateBuy > 0.0) {
                                investedText = "%.2f".format(g * rateBuy)
                            } else if (invExisting > 0.0) {
                                buyRatePerGramText = "%.2f".format(invExisting / g)
                            }
                            if (activeLivePerG > 0.0) {
                                currentValText = "%.2f".format(g * activeLivePerG)
                            }
                        },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // 5. Purchase Value (Two-way: enter Total Purchase Value OR Buy Rate per Gram)
            Text("Purchase Cost (Enter either Total Paid or Rate/g)", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = investedText,
                    onValueChange = { raw ->
                        val clean = raw.filter { c -> c.isDigit() || c == '.' }
                        investedText = clean
                        val totalPaid = clean.toDoubleOrNull() ?: 0.0
                        val g = unitsText.toDoubleOrNull() ?: 0.0
                        if (g > 0.0 && totalPaid > 0.0) {
                            buyRatePerGramText = "%.2f".format(totalPaid / g)
                        }
                    },
                    label = { Text("Purchase Value (${FinanceCalculators.activeCurrencySymbol})") },
                    placeholder = { Text("Total paid") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bullion_purchase_value_input")
                )
                OutlinedTextField(
                    value = buyRatePerGramText,
                    onValueChange = { raw ->
                        val clean = raw.filter { c -> c.isDigit() || c == '.' }
                        buyRatePerGramText = clean
                        val rateG = clean.toDoubleOrNull() ?: 0.0
                        val g = unitsText.toDoubleOrNull() ?: 0.0
                        if (g > 0.0 && rateG > 0.0) {
                            investedText = "%.2f".format(g * rateG)
                        }
                    },
                    label = { Text("Buy Rate / g (${FinanceCalculators.activeCurrencySymbol})") },
                    placeholder = { Text("Per gram") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bullion_buy_rate_gram_input")
                )
            }

            // 6. Live Valuation & P&L Preview Card
            val previewGrams = unitsText.toDoubleOrNull() ?: 0.0
            val previewPaid = investedText.toDoubleOrNull() ?: 0.0
            val previewLiveVal = if (previewGrams > 0.0 && activeLivePerG > 0.0) previewGrams * activeLivePerG else (currentValText.toDoubleOrNull() ?: 0.0)
            if (previewGrams > 0.0 && (previewPaid > 0.0 || previewLiveVal > 0.0)) {
                val pnl = previewLiveVal - previewPaid
                val pnlPct = if (previewPaid > 0.0) (pnl / previewPaid) * 100.0 else 0.0
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Purchased: ${FinanceCalculators.formatInr(previewPaid)} • Current Bullion Value: ${FinanceCalculators.formatInr(previewLiveVal)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (previewPaid > 0.0 && previewLiveVal > 0.0) {
                            Text(
                                text = "Live P&L: ${if (pnl >= 0) "+" else ""}${FinanceCalculators.formatInr(pnl)} (${if (pnl >= 0) "+" else ""}${"%.1f".format(pnlPct)}%)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (pnl >= 0) GainGreen else LossRed
                            )
                        }
                    }
                }
            }

            // 7. Label / Title & Purchase Date
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item Name (Optional)") },
                    placeholder = { Text("e.g. MMTC 10g Gold Bar") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = startDateText,
                    onValueChange = { raw ->
                        startDateText = raw
                        FinanceCalculators.parseDateDdMmYyyy(raw)?.let { startDateMillis = it }
                    },
                    label = { Text("Buy Date") },
                    trailingIcon = {
                        IconButton(onClick = { showStartDatePicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick purchase date")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(0.95f)
                )
            }

            // 8. Seller / Storage Location
            val bullionSellers = listOf("MMTC-PAMP", "Tanishq", "Malabar Gold", "Kalyan", "SafeGold", "Home / Bank Locker", "Local Jeweller")
            Text("Bought From / Stored At", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(bullionSellers) { seller ->
                    FilterChip(
                        selected = bankName.equals(seller, ignoreCase = true),
                        onClick = { bankName = seller },
                        label = { Text(seller) }
                    )
                }
            }
            OutlinedTextField(
                value = bankName,
                onValueChange = { bankName = it },
                label = { Text("Jeweller / Bullion Brand / Locker") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Hallmark / Serial / Notes (Optional)") },
                placeholder = { Text("e.g. 999.9 Certified Bar, HUID, Invoice #") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = {
                    Text(
                        when (assetClass) {
                            "NPS_TIER_1" -> "NPS Tier I Scheme / Plan Name"
                            "NPS_TIER_2" -> "NPS Tier II Scheme / Plan Name"
                            else -> "Investment / Scheme / Bond Name"
                        }
                    )
                },
                placeholder = {
                    if (isNps) Text("e.g. SBI Pension Scheme E / Auto Choice")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (isNps) {
                val pfmOptions = listOf(
                    "SBI Pension Funds",
                    "HDFC Pension",
                    "ICICI Pru Pension",
                    "UTI Retirement",
                    "Kotak Pension",
                    "LIC Pension",
                    "Aditya Birla Pension",
                    "Axis Pension",
                    "Tata Pension"
                )
                Text("Pension Fund Manager (PFM)", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(pfmOptions) { pfm ->
                        FilterChip(
                            selected = bankName.equals(pfm, ignoreCase = true),
                            onClick = { bankCode = "NPS"; bankName = pfm },
                            leadingIcon = { BankLogoBadge(bankCode = "NPS", bankName = pfm, size = 20.dp) },
                            label = { Text(pfm) }
                        )
                    }
                }
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("PFM / CRA Name") },
                    leadingIcon = { BankLogoBadge(bankCode = "NPS", bankName = bankName, size = 24.dp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("Where Held (Bank / Institution)", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(IndianBanks.presets) { preset ->
                        FilterChip(
                            selected = bankCode == preset.code,
                            onClick = { bankCode = preset.code; bankName = preset.name },
                            leadingIcon = { BankLogoBadge(preset.code, preset.name, size = 20.dp) },
                            label = { Text(preset.shortLabel) }
                        )
                    }
                }
            }

            if (bankAccounts.isNotEmpty() && (assetClass == "FD" || assetClass == "RD" || assetClass == "BOND")) {
                Text("Linked Bank Account", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(bankAccounts) { acc ->
                        FilterChip(
                            selected = linkedAccId == acc.id,
                            onClick = { linkedAccId = if (linkedAccId == acc.id) 0L else acc.id },
                            leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 20.dp, ifscCode = acc.ifscCode) },
                            label = { Text("${acc.bankCode} • ${acc.accountLabel}") }
                        )
                    }
                }
            }

            if (assetClass == "RD") {
                OutlinedTextField(
                    value = sipText,
                    onValueChange = { sipText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Monthly RD Installment (${FinanceCalculators.activeCurrencySymbol})") },
                    placeholder = { Text("e.g. 5000, 10000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rd_monthly_deposit_input")
                )
            } else if (isSgb) {
                val active24kPerG = liveBullionRatePerGram("GOLD_24K", liveBullionQuote)
                if (active24kPerG > 0.0) {
                    Text(
                        "Live 24K Gold: ${FinanceCalculators.formatInr(active24kPerG, showDecimals = true)}/g • Auto-values SGB units",
                        style = MaterialTheme.typography.labelSmall,
                        color = GainGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unitsText,
                        onValueChange = { raw ->
                            val clean = raw.filter { c -> c.isDigit() || c == '.' }
                            unitsText = clean
                            val g = clean.toDoubleOrNull() ?: 0.0
                            val issueP = buyRatePerGramText.toDoubleOrNull() ?: 0.0
                            if (g > 0.0 && issueP > 0.0) investedText = "%.2f".format(g * issueP)
                            if (g > 0.0 && active24kPerG > 0.0) currentValText = "%.2f".format(g * active24kPerG)
                        },
                        label = { Text("Units / Grams (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("sgb_grams_input")
                    )
                    OutlinedTextField(
                        value = buyRatePerGramText,
                        onValueChange = { raw ->
                            val clean = raw.filter { c -> c.isDigit() || c == '.' }
                            buyRatePerGramText = clean
                            val g = unitsText.toDoubleOrNull() ?: 0.0
                            val issueP = clean.toDoubleOrNull() ?: 0.0
                            if (g > 0.0 && issueP > 0.0) investedText = "%.2f".format(g * issueP)
                        },
                        label = { Text("Issue Price / g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = investedText,
                        onValueChange = { investedText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Total Issue Cost") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Annual Interest %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = tickerOrScheme,
                    onValueChange = { tickerOrScheme = it },
                    label = { Text("SGB Series / Tranche Code (e.g. SGBFEB32IV)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = investedText,
                        onValueChange = { investedText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(if (assetClass == "FD" || assetClass == "BOND") "Principal (${FinanceCalculators.activeCurrencySymbol})" else "Deposited / Invested") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (assetClass != "FD" && assetClass != "BOND") {
                        OutlinedTextField(
                            value = currentValText,
                            onValueChange = { currentValText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(if (isGovt) "Current Balance (Optional)" else "Current Value") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (isGovt) {
                    OutlinedTextField(
                        value = sipText,
                        onValueChange = { sipText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Monthly Contribution (Optional ${FinanceCalculators.activeCurrencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (assetClass == "FD" || assetClass == "RD" || assetClass == "BOND" || isSgb || isGovt) {
            // Start Date & Maturity Date side-by-side Calendar pickers
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startDateText,
                    onValueChange = { raw ->
                        startDateText = raw
                        FinanceCalculators.parseDateDdMmYyyy(raw)?.let { parsedStart ->
                            startDateMillis = parsedStart
                            tenureValueText.toIntOrNull()?.takeIf { it > 0 }?.let { v ->
                                recomputeMaturityFromTenure(parsedStart, v, tenureUnit)
                            }
                        }
                    },
                    label = { Text("Start Date") },
                    trailingIcon = {
                        IconButton(onClick = { showStartDatePicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick FD start date")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("fd_start_date_input")
                )
                OutlinedTextField(
                    value = maturityDateText,
                    onValueChange = { raw ->
                        maturityDateText = raw
                        FinanceCalculators.parseDateDdMmYyyy(raw)?.let { parsedMat ->
                            if (parsedMat > resolvedStartMillis) {
                                maturityDateMillis = parsedMat
                                recomputeTenureFromMaturity(resolvedStartMillis, parsedMat)
                            }
                        }
                    },
                    label = { Text("Maturity Date") },
                    trailingIcon = {
                        IconButton(onClick = { showMaturityDatePicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick FD maturity date")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("fd_maturity_date_input")
                )
            }

            // Tenure Unit Selector (Days | Months | Years) + Quick Indian FD/RD presets
            Text(
                if (assetClass == "RD") "RD Tenure Unit (Auto-calculates Maturity Date)"
                else "FD Tenure Unit (Auto-calculates Maturity Date)",
                style = MaterialTheme.typography.labelMedium
            )
            val unitsList = listOf("DAYS", "MONTHS", "YEARS")
            CleanTabStrip(
                tabs = listOf("Days", "Months", "Years"),
                selectedIndex = unitsList.indexOf(tenureUnit).coerceAtLeast(0),
                onSelect = { idx ->
                    val newUnit = unitsList[idx]
                    tenureUnit = newUnit
                    val curVal = tenureValueText.toIntOrNull()?.coerceAtLeast(1) ?: when (newUnit) {
                        "DAYS" -> 400
                        "YEARS" -> 1
                        else -> 12
                    }
                    recomputeMaturityFromTenure(resolvedStartMillis, curVal, newUnit)
                },
                scrollable = false
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Interest % p.a.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = tenureValueText,
                    onValueChange = { raw ->
                        val clean = raw.filter(Char::isDigit)
                        tenureValueText = clean
                        clean.toIntOrNull()?.takeIf { it > 0 }?.let { v ->
                            recomputeMaturityFromTenure(resolvedStartMillis, v, tenureUnit)
                        }
                    },
                    label = {
                        Text(
                            when (tenureUnit) {
                                "DAYS" -> "Tenure (Days)"
                                "YEARS" -> "Tenure (Years)"
                                else -> "Tenure (Months)"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("fd_tenure_input")
                )
            }

            // 1-tap special Indian FD / RD presets
            val tenurePresets = if (assetClass == "RD") {
                listOf(
                    Triple("6 Mo", 6, "MONTHS"),
                    Triple("12 Mo", 12, "MONTHS"),
                    Triple("18 Mo", 18, "MONTHS"),
                    Triple("24 Mo", 24, "MONTHS"),
                    Triple("36 Mo", 36, "MONTHS"),
                    Triple("60 Mo", 60, "MONTHS")
                )
            } else {
                listOf(
                    Triple("90 Days", 90, "DAYS"),
                    Triple("180 Days", 180, "DAYS"),
                    Triple("400 Days", 400, "DAYS"),
                    Triple("444 Days", 444, "DAYS"),
                    Triple("1 Yr", 1, "YEARS"),
                    Triple("3 Yr", 3, "YEARS"),
                    Triple("5 Yr", 5, "YEARS")
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tenurePresets) { (chipLbl, v, u) ->
                    AssistChip(
                        onClick = {
                            tenureUnit = u
                            tenureValueText = v.toString()
                            recomputeMaturityFromTenure(resolvedStartMillis, v, u)
                        },
                        label = { Text(chipLbl, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            val freqs = listOf("QUARTERLY", "HALF_YEARLY", "YEARLY", "MONTHLY")
            CleanTabStrip(
                tabs = listOf("Quarterly", "Half-Yr", "Yearly", "Monthly"),
                selectedIndex = freqs.indexOf(compounding).coerceAtLeast(0),
                onSelect = { compounding = freqs[it] },
                scrollable = false
            )

            // Live Accrued Interest, Total Days & Maturity Preview
            val totalDays = FinanceCalculators.daysBetween(resolvedStartMillis, resolvedMaturityMillis)
            val (ymd, _) = FinanceCalculators.dateRangeBreakdown(resolvedStartMillis, resolvedMaturityMillis)
            val principalVal = investedText.toDoubleOrNull() ?: 0.0
            val monthlyRdVal = sipText.toDoubleOrNull() ?: 0.0
            val rateVal = rateText.toDoubleOrNull() ?: 0.0
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "Duration: $totalDays days (${ymd.first}y ${ymd.second}m ${ymd.third}d) • Matures ${FinanceCalculators.formatDateDdMmYyyy(resolvedMaturityMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (assetClass == "RD" && monthlyRdVal > 0.0) {
                        val rd = FinanceCalculators.calculateRdMaturityValue(
                            monthlyDeposit = monthlyRdVal,
                            annualRatePercent = rateVal,
                            compoundingFrequency = compounding,
                            startMillis = resolvedStartMillis,
                            maturityMillis = resolvedMaturityMillis
                        )
                        Text(
                            "Installments: ${rd.completedInstallments}/${rd.totalMonths} mo • Deposited: ${FinanceCalculators.formatInr(rd.depositedSoFar)} / ${FinanceCalculators.formatInr(rd.totalTargetDeposit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Accrued Till Date: ${FinanceCalculators.formatInr(rd.currentAccruedValue)} (Interest +${FinanceCalculators.formatInr(rd.accruedInterestSoFar)})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = GainGreen
                        )
                        Text(
                            "RD Maturity Value: ${FinanceCalculators.formatInr(rd.maturityValue)} (Total Interest: +${FinanceCalculators.formatInr(rd.totalInterestAtMaturity)})",
                            style = MaterialTheme.typography.labelSmall
                        )
                    } else if (assetClass != "RD" && principalVal > 0.0) {
                        val (matVal, curVal) = FinanceCalculators.calculateMaturityValue(
                            principal = principalVal,
                            annualRatePercent = rateVal,
                            compoundingFrequency = compounding,
                            startMillis = resolvedStartMillis,
                            maturityMillis = resolvedMaturityMillis
                        )
                        Text(
                            "Interest Earned Till Date: ${FinanceCalculators.formatInr((curVal - principalVal).coerceAtLeast(0.0), showDecimals = true)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = GainGreen
                        )
                        Text(
                            "Maturity Value: ${FinanceCalculators.formatInr(matVal)} (Total Gain: +${FinanceCalculators.formatInr((matVal - principalVal).coerceAtLeast(0.0))})",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        } else if (assetClass == "MUTUAL_FUND" || assetClass == "STOCK" || assetClass == "NPS_TIER_1" || assetClass == "NPS_TIER_2") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = tickerOrScheme,
                    onValueChange = { tickerOrScheme = it },
                    label = {
                        Text(
                            when (assetClass) {
                                "MUTUAL_FUND" -> "AMFI Code / ISIN"
                                "NPS_TIER_1", "NPS_TIER_2" -> "PRAN Number"
                                else -> "NSE Ticker / ISIN"
                            }
                        )
                    },
                    placeholder = {
                        Text(
                            when (assetClass) {
                                "MUTUAL_FUND" -> "e.g. 122639 or name above"
                                "STOCK" -> "e.g. RELIANCE, TCS, HDFCBANK"
                                else -> "12-digit PRAN"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1.1f)
                )
                OutlinedTextField(
                    value = unitsText,
                    onValueChange = { raw ->
                        val clean = raw.filter { c -> c.isDigit() || c == '.' }
                        unitsText = clean
                        val u = clean.toDoubleOrNull() ?: 0.0
                        if (u > 0.0 && currentUnitPrice > 0.0) {
                            currentValText = "%.2f".format(u * currentUnitPrice)
                        }
                    },
                    label = { Text("Units / Qty") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }

            if (assetClass == "MUTUAL_FUND" || assetClass == "STOCK") {
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            isFetchingQuote = true
                            liveQuoteStatus = null
                            if (assetClass == "MUTUAL_FUND") {
                                LiveMarketApi.resolveAndFetchMutualFundNav(tickerOrScheme, name)
                                    .onSuccess { q ->
                                        currentUnitPrice = q.nav
                                        if (tickerOrScheme.isBlank() || !tickerOrScheme.all(Char::isDigit)) {
                                            tickerOrScheme = q.schemeCode
                                        }
                                        if (name.isBlank()) name = q.schemeName
                                        val u = unitsText.toDoubleOrNull() ?: 0.0
                                        if (u > 0.0) {
                                            currentValText = "%.2f".format(u * q.nav)
                                        }
                                        liveQuoteStatus = "Live AMFI NAV: ${FinanceCalculators.formatInr(q.nav, showDecimals = true)} (${q.navDate})"
                                    }
                                    .onFailure { err ->
                                        liveQuoteStatus = err.message ?: "Could not fetch live NAV."
                                    }
                            } else {
                                LiveMarketApi.fetchStockLivePrice(tickerOrScheme, name)
                                    .onSuccess { q ->
                                        currentUnitPrice = q.priceInr
                                        if (tickerOrScheme.isBlank()) tickerOrScheme = q.symbol
                                        if (name.isBlank()) name = q.displayName
                                        val u = unitsText.toDoubleOrNull() ?: 0.0
                                        if (u > 0.0) {
                                            currentValText = "%.2f".format(u * q.priceInr)
                                        }
                                        val sign = if (q.changePercent >= 0) "+" else ""
                                        liveQuoteStatus = "Live ${q.exchange}: ${FinanceCalculators.formatInr(q.priceInr, showDecimals = true)} ($sign${"%.2f".format(q.changePercent)}%)"
                                    }
                                    .onFailure { err ->
                                        liveQuoteStatus = err.message ?: "Could not fetch live stock price."
                                    }
                            }
                            isFetchingQuote = false
                        }
                    },
                    enabled = !isFetchingQuote,
                    modifier = Modifier.fillMaxWidth().testTag("fetch_live_investment_price_btn")
                ) {
                    if (isFetchingQuote) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (assetClass == "MUTUAL_FUND") "Fetch Live AMFI NAV & Update Wealth"
                        else "Fetch Live NSE/BSE Price & Update Wealth",
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!liveQuoteStatus.isNullOrBlank()) {
                    Text(
                        text = liveQuoteStatus!!,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (liveQuoteStatus!!.startsWith("Live")) GainGreen else LossRed
                    )
                }
            }

            if (assetClass == "MUTUAL_FUND" || assetClass == "NPS_TIER_1" || assetClass == "NPS_TIER_2") {
                OutlinedTextField(
                    value = sipText,
                    onValueChange = { sipText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = {
                        Text(
                            if (assetClass.startsWith("NPS_")) "Monthly NPS Contribution (Optional ₹)"
                            else "Monthly SIP Amount (Optional ₹)"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (assetClass == "NPS_TIER_1" || assetClass == "NPS_TIER_2") {
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Allocation / Choice Notes (Optional)") },
                    placeholder = { Text("e.g. Active E-75% C-15% G-10% • NSDL CRA") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else if (assetClass == "REAL_ESTATE") {
            OutlinedTextField(
                value = rentalText,
                onValueChange = { rentalText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Monthly Rental Income (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OutlinedTextField(
            value = nomineeNameText,
            onValueChange = { nomineeNameText = it },
            label = { Text("Nominee Name (Optional — for Nominee Audit)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("investment_nominee_input")
        )

        if (!isBullion && !isNps) {
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes") },
                placeholder = { Text("Receipt #, UAN / PPF / SGB tranche, auto-renewal memo...") },
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("investment_notes_input")
            )
        }

        Text("Family Member Tag", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("Self", "Spouse", "Parents", "Children")) { m ->
                FilterChip(selected = familyMember == m, onClick = { familyMember = m }, label = { Text(m) })
            }
        }
    }

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = resolvedStartMillis)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            startDateMillis = picked
                            startDateText = FinanceCalculators.formatDateDdMmYyyy(picked)
                            tenureValueText.toIntOrNull()?.takeIf { it > 0 }?.let { v ->
                                recomputeMaturityFromTenure(picked, v, tenureUnit)
                            }
                        }
                        showStartDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showMaturityDatePicker) {
        val matPickerState = rememberDatePickerState(initialSelectedDateMillis = resolvedMaturityMillis)
        DatePickerDialog(
            onDismissRequest = { showMaturityDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        matPickerState.selectedDateMillis?.let { picked ->
                            val validMat = picked.coerceAtLeast(FinanceCalculators.addCalendarDays(resolvedStartMillis, 1))
                            maturityDateMillis = validMat
                            maturityDateText = FinanceCalculators.formatDateDdMmYyyy(validMat)
                            recomputeTenureFromMaturity(resolvedStartMillis, validMat)
                        }
                        showMaturityDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showMaturityDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = matPickerState)
        }
    }
}

@Composable
fun AddEditCryptoDialog(
    existing: CryptoHoldingEntity?,
    defaultProfile: String,
    defaultMember: String,
    onSave: (CryptoHoldingEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedCoin by remember {
        mutableStateOf(
            LiveMarketApi.supportedCoins.find { it.first == existing?.coinId } ?: LiveMarketApi.supportedCoins.first()
        )
    }
    var walletName by remember { mutableStateOf(existing?.walletName ?: "MetaMask") }
    var publicAddress by remember { mutableStateOf(existing?.publicAddress ?: "") }
    var selectedNetwork by remember {
        val initCoinId = existing?.coinId ?: LiveMarketApi.supportedCoins.first().first
        mutableStateOf(
            existing?.network?.takeIf { it.isNotBlank() } ?: LiveMarketApi.defaultNetworkForCoin(initCoinId)
        )
    }
    var destinationTag by remember { mutableStateOf(existing?.destinationTag ?: "") }
    var qtyText by remember { mutableStateOf(existing?.quantity?.toString() ?: "") }
    var avgBuyText by remember { mutableStateOf(existing?.avgBuyPriceInr?.toString() ?: "") }
    var stakingText by remember { mutableStateOf(existing?.stakingApy?.toString() ?: "") }
    var notesText by remember { mutableStateOf(existing?.notes ?: "") }

    var liveQuote by remember {
        mutableStateOf(
            if (existing != null && existing.currentPriceInr > 0.0) {
                CryptoPriceQuote(existing.coinId, existing.currentPriceInr, existing.currentPriceUsd, existing.change24hPercent)
            } else null
        )
    }
    var isLoadingLivePrice by remember { mutableStateOf(false) }
    var isFetchingWalletBalance by remember { mutableStateOf(false) }
    var walletFetchStatus by remember { mutableStateOf<String?>(null) }

    val availableNetworks = remember(selectedCoin.first) { LiveMarketApi.networksForCoin(selectedCoin.first) }
    val isXrp = selectedCoin.first == "ripple"

    // Auto-fetch live INR & USD price & align default network whenever selected coin changes
    LaunchedEffect(selectedCoin.first) {
        val nets = LiveMarketApi.networksForCoin(selectedCoin.first)
        if (nets.isNotEmpty()) {
            if (nets.none { it.code.equals(selectedNetwork, ignoreCase = true) }) {
                selectedNetwork = nets.first().code
            }
        } else {
            selectedNetwork = ""
        }
        if (selectedCoin.first != "ripple") {
            destinationTag = ""
        }
        isLoadingLivePrice = true
        LiveMarketApi.fetchCryptoPrices(listOf(selectedCoin.first)).onSuccess { map ->
            map[selectedCoin.first]?.let { q -> liveQuote = q }
        }
        isLoadingLivePrice = false
    }

    val qtyVal = qtyText.toDoubleOrNull() ?: 0.0
    val buyVal = avgBuyText.toDoubleOrNull() ?: 0.0
    val liveInr = liveQuote?.priceInr ?: 0.0
    val totalBuyCost = qtyVal * buyVal
    val estCurrentValue = qtyVal * (if (liveInr > 0.0) liveInr else buyVal)

    FullBoxThemedDialog(
        title = if (existing == null) "Buy / Add Crypto Holding" else "Edit Crypto Holding",
        subtitle = "Auto-fetch on-chain balance (BTC, ETH, SOL, XRP, multi-network USDT/USDC & more) + live INR/USD prices",
        onDismiss = onDismiss,
        confirmLabel = "Save & Sync",
        onConfirm = {
            onSave(
                CryptoHoldingEntity(
                    id = existing?.id ?: 0,
                    coinId = selectedCoin.first,
                    symbol = selectedCoin.second,
                    coinName = selectedCoin.third,
                    walletName = walletName,
                    publicAddress = publicAddress.trim(),
                    network = if (availableNetworks.isNotEmpty()) selectedNetwork else "",
                    destinationTag = if (isXrp) destinationTag.trim() else "",
                    quantity = qtyText.toDoubleOrNull() ?: 0.0,
                    avgBuyPriceInr = avgBuyText.toDoubleOrNull() ?: 0.0,
                    currentPriceInr = liveQuote?.priceInr ?: (existing?.currentPriceInr ?: 0.0),
                    currentPriceUsd = liveQuote?.priceUsd ?: (existing?.currentPriceUsd ?: 0.0),
                    change24hPercent = liveQuote?.change24hPercent ?: (existing?.change24hPercent ?: 0.0),
                    stakingApy = stakingText.toDoubleOrNull() ?: 0.0,
                    lastSyncedMillis = if (liveQuote != null) System.currentTimeMillis() else (existing?.lastSyncedMillis ?: 0L),
                    profileTag = existing?.profileTag ?: defaultProfile,
                    familyMember = existing?.familyMember ?: defaultMember,
                    notes = notesText.trim()
                )
            )
        },
        deleteLabel = if (existing != null) "Delete" else null,
        onDelete = if (existing != null) { { onDelete(existing.id) } } else null
    ) {
        Text("Select Coin", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LiveMarketApi.supportedCoins) { coin ->
                FilterChip(
                    selected = selectedCoin.first == coin.first,
                    onClick = { selectedCoin = coin },
                    leadingIcon = { CryptoLogoBadge(coinId = coin.first, symbol = coin.second, size = 20.dp) },
                    label = { Text("${coin.second} • ${coin.third}") }
                )
            }
        }

        // Multi-network selector for USDT & USDC (ERC-20, TRC-20, BEP-20, Polygon, Solana, Arbitrum, Base, Optimism, Avax C)
        if (availableNetworks.isNotEmpty()) {
            val activeNetOpt = availableNetworks.find { it.code.equals(selectedNetwork, ignoreCase = true) }
                ?: availableNetworks.first()
            Text("Select ${selectedCoin.second} Network", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(availableNetworks) { net ->
                    FilterChip(
                        selected = selectedNetwork.equals(net.code, ignoreCase = true),
                        onClick = {
                            selectedNetwork = net.code
                            walletFetchStatus = null
                        },
                        label = { Text(net.shortLabel) },
                        modifier = Modifier.testTag("crypto_net_${net.code.lowercase()}")
                    )
                }
            }
            Text(
                text = "${activeNetOpt.fullName} • Address format: ${activeNetOpt.addressHint}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Live Coin Price Banner inside Add/Buy dialog
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CryptoLogoBadge(
                    coinId = selectedCoin.first,
                    symbol = selectedCoin.second,
                    size = 34.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isLoadingLivePrice) "Fetching live ${selectedCoin.second} price..."
                        else if (liveQuote != null) "Live ${selectedCoin.second}: ${FinanceCalculators.formatInr(liveQuote!!.priceInr, showDecimals = true)}"
                        else "Live ${selectedCoin.second} price unavailable",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (liveQuote != null) {
                        val sign = if (liveQuote!!.change24hPercent >= 0) "+" else ""
                        Text(
                            text = "$${"%.2f".format(liveQuote!!.priceUsd)} USD • 24h: $sign${"%.2f".format(liveQuote!!.change24hPercent)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (liveQuote!!.change24hPercent >= 0) GainGreen else LossRed
                        )
                    }
                }
                if (liveQuote != null && liveQuote!!.priceInr > 0.0) {
                    AssistChip(
                        onClick = { avgBuyText = "%.2f".format(liveQuote!!.priceInr) },
                        label = { Text("Use Live Price", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        Text("Wallet / Exchange", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("MetaMask", "Trust Wallet", "Ledger", "Binance", "CoinDCX", "Phantom", "Watch-Only")) { w ->
                FilterChip(
                    selected = walletName == w,
                    onClick = { walletName = w },
                    leadingIcon = { CryptoWalletLogoBadge(walletName = w, size = 18.dp) },
                    label = { Text(w) }
                )
            }
        }

        // Public Address + Auto-Fetch On-Chain Balance
        val addrPlaceholder = when {
            isXrp -> "Paste XRP classic address (starts with r...)"
            availableNetworks.isNotEmpty() -> {
                val activeNet = availableNetworks.find { it.code.equals(selectedNetwork, ignoreCase = true) }
                "Paste ${selectedCoin.second} ${activeNet?.shortLabel ?: ""} address (${activeNet?.addressHint ?: ""})"
            }
            else -> "Paste 0x... / bc1... / r... / Solana / TRON address"
        }
        OutlinedTextField(
            value = publicAddress,
            onValueChange = { raw ->
                publicAddress = raw
                if (availableNetworks.isNotEmpty()) {
                    val inferredNet = LiveMarketApi.inferNetworkForStablecoin(selectedCoin.first, raw)
                    if (inferredNet != null) {
                        val isCurrentlyEvm = selectedNetwork in setOf("ERC20", "BEP20", "POLYGON", "ARBITRUM", "BASE", "OPTIMISM", "AVAXC")
                        // Preserve user's chosen EVM chain if they paste a 0x address; auto-switch for T... or Solana
                        if (inferredNet != "ERC20" || !isCurrentlyEvm) {
                            selectedNetwork = inferredNet
                        }
                    }
                } else {
                    LiveMarketApi.inferCoinIdFromAddress(raw)?.let { inferred ->
                        LiveMarketApi.supportedCoins.find { it.first == inferred }?.let { coin ->
                            selectedCoin = coin
                        }
                    }
                }
            },
            label = { Text("Public Wallet Address (Auto-Fetch Balance)") },
            placeholder = { Text(addrPlaceholder) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("crypto_public_address_input")
        )

        // Optional XRP Destination Tag / Code
        if (isXrp) {
            OutlinedTextField(
                value = destinationTag,
                onValueChange = { destinationTag = it.filter(Char::isDigit).take(10) },
                label = { Text("Destination Tag / Code (Optional)") },
                placeholder = { Text("e.g. 12345678 (leave blank for self-custody)") },
                supportingText = { Text("Optional XRP Ledger tag for exchange deposits; balance fetches from the r... wallet.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("crypto_xrp_destination_tag_input")
            )
        }

        val fetchBtnLabel = when {
            availableNetworks.isNotEmpty() ->
                "Auto-Fetch ${selectedCoin.second} (${LiveMarketApi.networkDisplayLabel(selectedCoin.first, selectedNetwork)}) Balance"
            isXrp -> "Auto-Fetch XRP Ledger Balance"
            else -> "Auto-Fetch Balance from Public Address"
        }
        FilledTonalButton(
            onClick = {
                scope.launch {
                    isFetchingWalletBalance = true
                    walletFetchStatus = null
                    LiveMarketApi.fetchCryptoWalletBalance(
                        coinId = selectedCoin.first,
                        rawAddress = publicAddress,
                        network = selectedNetwork,
                        destinationTag = destinationTag
                    )
                        .onSuccess { res ->
                            qtyText = "%.8f".format(res.balance).trimEnd('0').trimEnd('.').ifBlank { "0" }
                            walletFetchStatus = "Fetched ${qtyText} ${selectedCoin.second} from ${res.sourceNetwork}"
                        }
                        .onFailure { err ->
                            walletFetchStatus = err.message ?: "Could not fetch balance for this address."
                        }
                    isFetchingWalletBalance = false
                }
            },
            enabled = publicAddress.trim().length >= 24 && !isFetchingWalletBalance,
            modifier = Modifier.fillMaxWidth().testTag("crypto_autofetch_balance_btn")
        ) {
            if (isFetchingWalletBalance) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(fetchBtnLabel, fontWeight = FontWeight.SemiBold)
        }
        if (!walletFetchStatus.isNullOrBlank()) {
            Text(
                text = walletFetchStatus!!,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (walletFetchStatus!!.startsWith("Fetched")) GainGreen else LossRed
            )
        }

        // Buy / Quantity & Cost Basis Line
        Text("Buy / Holding Quantity & Cost Basis", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = qtyText,
                onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Buy Qty (${selectedCoin.second})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("crypto_qty_input")
            )
            OutlinedTextField(
                value = avgBuyText,
                onValueChange = { avgBuyText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Avg Buy Price (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("crypto_buy_price_input")
            )
        }

        if (qtyVal > 0.0 && (buyVal > 0.0 || liveInr > 0.0)) {
            val estPnl = estCurrentValue - totalBuyCost
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Buy Cost: ${FinanceCalculators.formatInr(totalBuyCost)} • Live Value: ${FinanceCalculators.formatInr(estCurrentValue)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (totalBuyCost > 0.0 && liveInr > 0.0) {
                        Text(
                            "Est. P&L: ${if (estPnl >= 0) "+" else ""}${FinanceCalculators.formatInr(estPnl)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (estPnl >= 0) GainGreen else LossRed
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = stakingText,
            onValueChange = { stakingText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Staking APY % (Optional)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = notesText,
            onValueChange = { notesText = it },
            label = { Text("Notes") },
            placeholder = { Text("Write wallet purpose, backup location, exchange memo...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("crypto_notes_input")
        )
    }
}

@Composable
fun AddLendingDialog(
    onSave: (LendingEntryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var person by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("LENT") }
    var principalText by remember { mutableStateOf("") }
    var repaidText by remember { mutableStateOf("0") }
    var rateText by remember { mutableStateOf("0") }
    var rupeesMode by remember { mutableStateOf(true) }

    FullBoxThemedDialog(
        title = "Personal Lending / Udhaar",
        subtitle = "Track money lent or borrowed with ₹ or % interest",
        onDismiss = onDismiss,
        confirmLabel = "Save Record",
        onConfirm = {
            onSave(
                LendingEntryEntity(
                    personName = person.ifBlank { "Contact" },
                    type = type,
                    principalAmount = principalText.toDoubleOrNull() ?: 0.0,
                    repaidAmount = repaidText.toDoubleOrNull() ?: 0.0,
                    interestRate = rateText.toDoubleOrNull() ?: 0.0,
                    isRupeesPer100Mode = rupeesMode
                )
            )
        }
    ) {
        CleanTabStrip(
            tabs = listOf("Money Lent", "Money Borrowed"),
            selectedIndex = if (type == "LENT") 0 else 1,
            onSelect = { type = if (it == 0) "LENT" else "BORROWED" },
            scrollable = false
        )
        OutlinedTextField(person, { person = it }, label = { Text("Person Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(principalText, { principalText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Principal (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(repaidText, { repaidText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Repaid (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(rateText, { rateText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (rupeesMode) "₹ / ₹100 / mo" else "% Annual") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            FilterChip(selected = rupeesMode, onClick = { rupeesMode = !rupeesMode }, label = { Text(if (rupeesMode) "₹ Mode" else "% Mode") })
        }
    }
}

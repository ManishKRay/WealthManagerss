package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PropertyEntity
import com.example.domain.FinanceCalculators
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.GainGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

private val propertyTypeOptions = listOf(
    "RESIDENTIAL_FLAT" to "Flat / Apt",
    "INDEPENDENT_HOUSE" to "House / Villa",
    "PLOT_LAND" to "Plot / Land",
    "COMMERCIAL" to "Commercial",
    "AGRICULTURAL" to "Agricultural",
    "ANCESTRAL" to "Ancestral"
)

private val propertyStatusOptions = listOf(
    "SELF_OCCUPIED" to "Self-Occupied",
    "RENTED_OUT" to "Rented Out",
    "VACANT" to "Vacant",
    "UNDER_CONSTRUCTION" to "Under Const."
)

private val propertyAreaUnits = listOf("Sq.Ft", "Sq.Yd", "Sq.M", "Acre", "Bigha", "Guntha")

private fun propertyTypeLabel(code: String): String =
    propertyTypeOptions.firstOrNull { it.first == code }?.second ?: code.replace('_', ' ')

private fun propertyStatusLabel(code: String): String =
    propertyStatusOptions.firstOrNull { it.first == code }?.second ?: code.replace('_', ' ')

private fun propertyTypeIcon(code: String): ImageVector = when (code) {
    "RESIDENTIAL_FLAT" -> Icons.Rounded.Apartment
    "INDEPENDENT_HOUSE" -> Icons.Rounded.Home
    "PLOT_LAND" -> Icons.Rounded.Landscape
    "COMMERCIAL" -> Icons.Rounded.Storefront
    "AGRICULTURAL" -> Icons.Rounded.Grass
    "ANCESTRAL" -> Icons.Rounded.AccountBalance
    else -> Icons.Rounded.HomeWork
}

private fun propertyStatusColor(code: String): Color = when (code) {
    "RENTED_OUT" -> GainGreen
    "SELF_OCCUPIED" -> Color(0xFF0EA5E9)
    "UNDER_CONSTRUCTION" -> WarningAmber
    else -> Color(0xFF64748B)
}

private fun maskRegistryRef(raw: String): String {
    val clean = raw.trim()
    if (clean.length <= 4) return clean.ifBlank { "—" }
    return "•".repeat((clean.length - 4).coerceAtMost(8)) + clean.takeLast(4)
}

@Composable
fun PropertyPortfolioSection(
    properties: List<PropertyEntity>,
    masked: Boolean,
    onSaveProperty: (PropertyEntity) -> Unit,
    onDeleteProperty: (Long) -> Unit,
    onLogRentIncome: (PropertyEntity) -> Unit,
    onLogTaxExpense: (PropertyEntity) -> Unit,
    onCompressAttachment: suspend (Uri, String) -> String?,
    onViewAttachment: (path: String, title: String) -> Unit,
    onConfirmSensitiveAction: (reason: String, onConfirmed: () -> Unit) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingProperty by remember { mutableStateOf<PropertyEntity?>(null) }
    var deletingProperty by remember { mutableStateOf<PropertyEntity?>(null) }
    var revealedIds by remember { mutableStateOf(setOf<Long>()) }
    var typeFilter by remember { mutableStateOf("ALL") }

    val totalMarketValue = remember(properties) {
        properties.sumOf { if (it.currentMarketValue > 0.0) it.currentMarketValue else it.purchasePrice }
    }
    val totalPurchaseCost = remember(properties) { properties.sumOf { it.purchasePrice } }
    val totalAppreciation = totalMarketValue - totalPurchaseCost
    val appreciationPct = if (totalPurchaseCost > 0.0) (totalAppreciation / totalPurchaseCost) * 100.0 else 0.0
    val totalMonthlyRent = remember(properties) { properties.sumOf { it.monthlyRentIncome } }
    val totalAnnualTax = remember(properties) { properties.sumOf { it.annualPropertyTax } }
    val portfolioYieldPct = if (totalMarketValue > 0.0 && totalMonthlyRent > 0.0) {
        ((totalMonthlyRent * 12.0) / totalMarketValue) * 100.0
    } else 0.0

    val displayedProperties = remember(properties, typeFilter) {
        if (typeFilter == "ALL") properties else properties.filter { it.propertyType == typeFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero Portfolio Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Real Estate & Property",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Flats, Houses, Plots, Commercial, Rent Yield & Tax",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_property_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Property", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Total Value + Appreciation Banner
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Portfolio Market Value", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = FinanceCalculators.formatInr(totalMarketValue, masked),
                                style = MaterialTheme.typography.headlineSmall.merge(TabularNumberStyle),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (totalPurchaseCost > 0.0) {
                            StatusPill(
                                text = "${if (totalAppreciation >= 0) "+" else ""}${"%.1f".format(appreciationPct)}%",
                                color = if (totalAppreciation >= 0) GainGreen else LossRed
                            )
                        }
                    }
                }

                // 3-Column Metrics Strip
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PropertySummaryPill(
                        label = "Properties",
                        value = "${properties.size}",
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    PropertySummaryPill(
                        label = "Rent / Mo",
                        value = FinanceCalculators.compactInr(totalMonthlyRent, masked),
                        sub = if (portfolioYieldPct > 0.0) "${"%.1f".format(portfolioYieldPct)}% yield" else null,
                        color = GainGreen,
                        modifier = Modifier.weight(1f)
                    )
                    PropertySummaryPill(
                        label = "Tax / Yr",
                        value = FinanceCalculators.compactInr(totalAnnualTax, masked),
                        color = if (totalAnnualTax > 0.0) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Category Filter Chips when user has multiple properties
        if (properties.size > 1) {
            val presentTypes = remember(properties) { properties.map { it.propertyType }.distinct() }
            if (presentTypes.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = typeFilter == "ALL",
                            onClick = { typeFilter = "ALL" },
                            label = { Text("All (${properties.size})", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(presentTypes) { code ->
                        FilterChip(
                            selected = typeFilter == code,
                            onClick = { typeFilter = code },
                            label = { Text(propertyTypeLabel(code), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        if (displayedProperties.isEmpty()) {
            EmptyVaultState(
                icon = Icons.Rounded.HomeWork,
                title = "No Properties Added Yet",
                subtitle = "Track your flats, houses, plots, agricultural or commercial properties — including valuation, rental income & yield, registry number, tax due reminders, nominee & deed photos. Market value automatically updates your Net Worth.",
                actionLabel = "Add First Property",
                onAction = { showAddDialog = true }
            )
        } else {
            displayedProperties.forEach { prop ->
                val isRevealed = prop.id in revealedIds
                val marketVal = if (prop.currentMarketValue > 0.0) prop.currentMarketValue else prop.purchasePrice
                val gain = marketVal - prop.purchasePrice
                val gainPct = if (prop.purchasePrice > 0.0) (gain / prop.purchasePrice) * 100.0 else 0.0
                val yieldPct = if (marketVal > 0.0 && prop.monthlyRentIncome > 0.0) {
                    ((prop.monthlyRentIncome * 12.0) / marketVal) * 100.0
                } else 0.0
                val ratePerUnit = if (prop.areaValue > 0.0 && marketVal > 0.0) marketVal / prop.areaValue else 0.0
                val daysToTax = if (prop.nextTaxDueMillis > 0L) {
                    TimeUnit.MILLISECONDS.toDays(prop.nextTaxDueMillis - System.currentTimeMillis())
                } else null

                Card(
                    modifier = Modifier.fillMaxWidth().testTag("property_card_${prop.id}"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Top Row: Icon + Name + Address + Status Pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = propertyTypeIcon(prop.propertyType),
                                            contentDescription = propertyTypeLabel(prop.propertyType),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = prop.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(propertyTypeLabel(prop.propertyType))
                                            if (prop.areaValue > 0.0) {
                                                val areaStr = if (prop.areaValue % 1.0 == 0.0) prop.areaValue.toLong().toString() else "%.1f".format(prop.areaValue)
                                                append(" • $areaStr ${prop.areaUnit}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (prop.locationAddress.isNotBlank()) {
                                        Text(
                                            text = prop.locationAddress,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                text = propertyStatusLabel(prop.ownershipStatus),
                                color = propertyStatusColor(prop.ownershipStatus)
                            )
                        }

                        // Valuation & Capital Gain Box
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Current Value", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FinanceCalculators.formatInr(marketVal, masked),
                                        style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (ratePerUnit > 0.0) {
                                        Text(
                                            text = "${FinanceCalculators.compactInr(ratePerUnit, masked)} / ${prop.areaUnit}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (prop.purchasePrice > 0.0) {
                                        Text(
                                            text = "Bought: ${FinanceCalculators.compactInr(prop.purchasePrice, masked)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${if (gain >= 0) "+" else ""}${FinanceCalculators.compactInr(gain, masked)} (${"%.1f".format(gainPct)}%)",
                                            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = if (gain >= 0) GainGreen else LossRed
                                        )
                                    }
                                    if (prop.purchaseDateMillis > 0L) {
                                        Text(
                                            text = "Since ${FinanceCalculators.formatDateDdMmYyyy(prop.purchaseDateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Rental Income & Tenant Details (if rented or rent > 0)
                        if (prop.ownershipStatus == "RENTED_OUT" || prop.monthlyRentIncome > 0.0 || prop.tenantName.isNotBlank()) {
                            Surface(
                                color = GainGreen.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GainGreen.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Rent: ${FinanceCalculators.formatCompactInr(prop.monthlyRentIncome, masked)}/mo" +
                                                if (yieldPct > 0.0) " • ${"%.1f".format(yieldPct)}% yield" else "",
                                            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = GainGreen
                                        )
                                        val tenantDetails = buildString {
                                            if (prop.tenantName.isNotBlank()) append("Tenant: ${prop.tenantName}")
                                            if (prop.securityDepositHeld > 0.0) {
                                                if (isNotEmpty()) append(" • ")
                                                append("Deposit: ${FinanceCalculators.compactInr(prop.securityDepositHeld, masked)}")
                                            }
                                        }
                                        if (tenantDetails.isNotBlank()) {
                                            Text(
                                                text = tenantDetails,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (prop.monthlyRentIncome > 0.0) {
                                        Spacer(Modifier.width(8.dp))
                                        FilledTonalButton(
                                            onClick = { onLogRentIncome(prop) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("log_property_rent_${prop.id}")
                                        ) {
                                            Text("+ Log Rent", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }

                        // Ownership, Registry #, Maintenance & Tax Metadata
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (prop.registryNumber.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Registry / Deed #: ${if (isRevealed) prop.registryNumber else maskRegistryRef(prop.registryNumber)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            if (isRevealed) {
                                                revealedIds = revealedIds - prop.id
                                            } else {
                                                onConfirmSensitiveAction("Verify identity to reveal Registry / Deed number") {
                                                    revealedIds = revealedIds + prop.id
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(if (isRevealed) "Hide" else "Reveal", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            val ongoingLine = buildString {
                                if (prop.monthlyMaintenance > 0.0) {
                                    append("Maint: ${FinanceCalculators.compactInr(prop.monthlyMaintenance, masked)}/mo")
                                }
                                if (prop.annualPropertyTax > 0.0) {
                                    if (isNotEmpty()) append(" • ")
                                    append("Tax: ${FinanceCalculators.compactInr(prop.annualPropertyTax, masked)}/yr")
                                }
                                if (prop.nextTaxDueMillis > 0L) {
                                    if (isNotEmpty()) append(" • ")
                                    append("Due: ${FinanceCalculators.formatDateDdMmYyyy(prop.nextTaxDueMillis)}")
                                }
                            }
                            if (ongoingLine.isNotBlank()) {
                                Text(
                                    text = ongoingLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        daysToTax != null && daysToTax <= 0L -> LossRed
                                        daysToTax != null && daysToTax <= 15L -> WarningAmber
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (daysToTax != null && daysToTax <= 15L) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Owner(s): ${prop.owners.ifBlank { "Self" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (prop.nomineeName.isNotBlank()) {
                                        "Nominee: ${prop.nomineeName}" + if (prop.nomineeRelation.isNotBlank()) " (${prop.nomineeRelation})" else ""
                                    } else {
                                        "Nominee Missing"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (prop.nomineeName.isNotBlank()) MaterialTheme.colorScheme.onSurfaceVariant else WarningAmber,
                                    fontWeight = if (prop.nomineeName.isBlank()) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }

                            if (prop.notes.isNotBlank()) {
                                Text(
                                    text = prop.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Action Footer Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (prop.annualPropertyTax > 0.0) {
                                OutlinedButton(
                                    onClick = { onLogTaxExpense(prop) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("log_property_tax_${prop.id}")
                                ) {
                                    Text("Log Tax Paid", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (!prop.attachmentPath.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = { onViewAttachment(prop.attachmentPath, "${prop.name} Deed") },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Deed", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = { editingProperty = prop },
                                modifier = Modifier.testTag("edit_property_${prop.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit property", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { deletingProperty = prop },
                                modifier = Modifier.testTag("delete_property_${prop.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete property", tint = LossRed, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingProperty != null) {
        AddEditPropertyDialog(
            existing = editingProperty,
            onCompressAttachment = onCompressAttachment,
            onSave = { saved ->
                onSaveProperty(saved)
                showAddDialog = false
                editingProperty = null
            },
            onDismiss = {
                showAddDialog = false
                editingProperty = null
            }
        )
    }

    deletingProperty?.let { target ->
        FullBoxThemedDialog(
            title = "Delete Property?",
            subtitle = "Your past rent and property tax ledger entries will stay intact",
            onDismiss = { deletingProperty = null },
            deleteLabel = "Delete",
            onDelete = {
                onDeleteProperty(target.id)
                deletingProperty = null
            },
            onConfirm = null,
            dismissLabel = "Cancel",
            compactHeight = true
        ) {
            Text(
                text = "Remove \"${target.name}\" from your Property Portfolio?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PropertySummaryPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    sub: String? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!sub.isNullOrBlank()) {
                Text(sub, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
            }
        }
    }
}

@Composable
fun AddEditPropertyDialog(
    existing: PropertyEntity?,
    onCompressAttachment: suspend (Uri, String) -> String?,
    onSave: (PropertyEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }

    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var propertyType by remember(existing) { mutableStateOf(existing?.propertyType ?: "RESIDENTIAL_FLAT") }
    var ownershipStatus by remember(existing) { mutableStateOf(existing?.ownershipStatus ?: "SELF_OCCUPIED") }
    var locationAddress by remember(existing) { mutableStateOf(existing?.locationAddress ?: "") }
    var areaInput by remember(existing) { mutableStateOf(if ((existing?.areaValue ?: 0.0) > 0.0) existing!!.areaValue.toString() else "") }
    var areaUnit by remember(existing) { mutableStateOf(existing?.areaUnit ?: "Sq.Ft") }
    var purchasePriceInput by remember(existing) { mutableStateOf(if ((existing?.purchasePrice ?: 0.0) > 0.0) existing!!.purchasePrice.toLong().toString() else "") }
    var currentValueInput by remember(existing) { mutableStateOf(if ((existing?.currentMarketValue ?: 0.0) > 0.0) existing!!.currentMarketValue.toLong().toString() else "") }
    var purchaseDateText by remember(existing) {
        mutableStateOf(if ((existing?.purchaseDateMillis ?: 0L) > 0L) dateFmt.format(Date(existing!!.purchaseDateMillis)) else "")
    }
    var monthlyRentInput by remember(existing) { mutableStateOf(if ((existing?.monthlyRentIncome ?: 0.0) > 0.0) existing!!.monthlyRentIncome.toLong().toString() else "") }
    var tenantName by remember(existing) { mutableStateOf(existing?.tenantName ?: "") }
    var depositInput by remember(existing) { mutableStateOf(if ((existing?.securityDepositHeld ?: 0.0) > 0.0) existing!!.securityDepositHeld.toLong().toString() else "") }
    var maintenanceInput by remember(existing) { mutableStateOf(if ((existing?.monthlyMaintenance ?: 0.0) > 0.0) existing!!.monthlyMaintenance.toLong().toString() else "") }
    var annualTaxInput by remember(existing) { mutableStateOf(if ((existing?.annualPropertyTax ?: 0.0) > 0.0) existing!!.annualPropertyTax.toLong().toString() else "") }
    var nextTaxDueText by remember(existing) {
        mutableStateOf(if ((existing?.nextTaxDueMillis ?: 0L) > 0L) dateFmt.format(Date(existing!!.nextTaxDueMillis)) else "")
    }
    var registryNumber by remember(existing) { mutableStateOf(existing?.registryNumber ?: "") }
    var owners by remember(existing) { mutableStateOf(existing?.owners ?: "Self") }
    var nomineeName by remember(existing) { mutableStateOf(existing?.nomineeName ?: "") }
    var nomineeRelation by remember(existing) { mutableStateOf(existing?.nomineeRelation ?: "") }
    var attachmentPath by remember(existing) { mutableStateOf(existing?.attachmentPath) }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                attachmentPath = onCompressAttachment(uri, "property_deed")
            }
        }
    }

    FullBoxThemedDialog(
        title = if (existing == null) "Add Property" else "Edit Property",
        subtitle = "Track real estate valuation, rental yield, registry #, property tax reminders & nominee",
        onDismiss = onDismiss,
        confirmLabel = if (existing == null) "Save Property" else "Update Property",
        onConfirm = {
            val cleanName = FinanceCalculators.capitalizeAfterSpaces(name).trim()
            if (cleanName.isBlank()) {
                errorMsg = "Please enter a property name (e.g. 3BHK Flat or Sector 14 Plot)."
                return@FullBoxThemedDialog
            }
            val purchasePrice = purchasePriceInput.toDoubleOrNull() ?: 0.0
            val marketVal = currentValueInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: purchasePrice
            val purchaseMillis = runCatching {
                if (purchaseDateText.isBlank()) 0L else dateFmt.parse(purchaseDateText.trim())?.time ?: 0L
            }.getOrDefault(0L)
            val taxDueMillis = runCatching {
                if (nextTaxDueText.isBlank()) 0L else dateFmt.parse(nextTaxDueText.trim())?.time ?: 0L
            }.getOrDefault(0L)

            onSave(
                PropertyEntity(
                    id = existing?.id ?: 0L,
                    name = cleanName,
                    propertyType = propertyType,
                    ownershipStatus = ownershipStatus,
                    locationAddress = FinanceCalculators.capitalizeAfterSpaces(locationAddress).trim(),
                    areaValue = areaInput.toDoubleOrNull() ?: 0.0,
                    areaUnit = areaUnit,
                    purchasePrice = purchasePrice,
                    currentMarketValue = marketVal,
                    purchaseDateMillis = purchaseMillis,
                    monthlyRentIncome = monthlyRentInput.toDoubleOrNull() ?: 0.0,
                    tenantName = FinanceCalculators.capitalizeAfterSpaces(tenantName).trim(),
                    securityDepositHeld = depositInput.toDoubleOrNull() ?: 0.0,
                    monthlyMaintenance = maintenanceInput.toDoubleOrNull() ?: 0.0,
                    annualPropertyTax = annualTaxInput.toDoubleOrNull() ?: 0.0,
                    nextTaxDueMillis = taxDueMillis,
                    registryNumber = registryNumber.trim(),
                    owners = FinanceCalculators.capitalizeAfterSpaces(owners).trim().ifBlank { "Self" },
                    nomineeName = FinanceCalculators.capitalizeAfterSpaces(nomineeName).trim(),
                    nomineeRelation = FinanceCalculators.capitalizeAfterSpaces(nomineeRelation).trim(),
                    attachmentPath = attachmentPath,
                    notes = notes.trim()
                )
            )
        }
    ) {
        if (errorMsg != null) {
            Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = LossRed)
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = FinanceCalculators.capitalizeAfterSpaces(it); errorMsg = null },
            label = { Text("Property Name *") },
            placeholder = { Text("e.g. 3BHK Flat Green Valley / Plot Sector 12") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("property_name_input")
        )

        Text("Property Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(propertyTypeOptions) { (code, label) ->
                FilterChip(
                    selected = propertyType == code,
                    onClick = { propertyType = code },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Text("Occupancy / Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(propertyStatusOptions) { (code, label) ->
                FilterChip(
                    selected = ownershipStatus == code,
                    onClick = { ownershipStatus = code },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        OutlinedTextField(
            value = locationAddress,
            onValueChange = { locationAddress = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Location / Full Address") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = areaInput,
                onValueChange = { areaInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Area") },
                placeholder = { Text("1450") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            LazyRow(modifier = Modifier.weight(1.4f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(propertyAreaUnits) { unit ->
                    FilterChip(
                        selected = areaUnit == unit,
                        onClick = { areaUnit = unit },
                        label = { Text(unit, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = purchasePriceInput,
                onValueChange = { purchasePriceInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Purchase Cost") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("property_purchase_input")
            )
            OutlinedTextField(
                value = currentValueInput,
                onValueChange = { currentValueInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Current Value") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("property_current_val_input")
            )
        }

        OutlinedTextField(
            value = purchaseDateText,
            onValueChange = { purchaseDateText = it },
            label = { Text("Purchase / Registry Date (dd/MM/yyyy)") },
            placeholder = { Text("15/08/2021") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider()
        Text("Rental & Ongoing Costs (Optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = monthlyRentInput,
                onValueChange = { monthlyRentInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Rent / Month") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = depositInput,
                onValueChange = { depositInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Tenant Deposit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = tenantName,
            onValueChange = { tenantName = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Tenant Name / Contact") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = maintenanceInput,
                onValueChange = { maintenanceInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Society Maint/Mo") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = annualTaxInput,
                onValueChange = { annualTaxInput = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Property Tax/Yr") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = nextTaxDueText,
            onValueChange = { nextTaxDueText = it },
            label = { Text("Next Property Tax Due Date (dd/MM/yyyy)") },
            placeholder = { Text("31/03/2027") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider()
        Text("Ownership, Registry & Deed Photo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        OutlinedTextField(
            value = registryNumber,
            onValueChange = { registryNumber = it },
            label = { Text("Registry / Sale Deed / Khata / Khasra #") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = owners,
            onValueChange = { owners = FinanceCalculators.capitalizeAfterSpaces(it) },
            label = { Text("Owner(s) / Co-Owners") },
            placeholder = { Text("Self & Wife") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = nomineeName,
                onValueChange = { nomineeName = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("Nominee Name") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
                value = nomineeRelation,
                onValueChange = { nomineeRelation = FinanceCalculators.capitalizeAfterSpaces(it) },
                label = { Text("Relation") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier.weight(0.8f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (attachmentPath.isNullOrBlank()) "Attach Sale Deed / Tax Photo" else "Change Attached Photo")
            }
            if (!attachmentPath.isNullOrBlank()) {
                IconButton(onClick = { attachmentPath = null }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = LossRed)
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (Builder, Electricity Meter, Water Conn., etc.)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

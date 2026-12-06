package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class CategoryVisual(
    val name: String,
    val icon: ImageVector,
    val color: Color,
    val isIncome: Boolean = false
)

object CategoryCatalog {
    val expenseItems: List<CategoryVisual> = listOf(
        CategoryVisual("Entertainment", Icons.Rounded.Theaters, Color(0xFFB71C1C)),
        CategoryVisual("Education", Icons.Rounded.School, Color(0xFF1F2937)),
        CategoryVisual("Personal Care", Icons.Rounded.Spa, Color(0xFFE91E63)),
        CategoryVisual("Health", Icons.Rounded.LocalHospital, Color(0xFFE53935)),
        CategoryVisual("Fitness", Icons.Rounded.FitnessCenter, Color(0xFFBC8F8F)),
        CategoryVisual("Kids", Icons.Rounded.ChildCare, Color(0xFFFF00C8)),
        CategoryVisual("Food and Dining", Icons.Rounded.Restaurant, Color(0xFF00838F)),
        CategoryVisual("Gifts And Donations", Icons.Rounded.CardGiftcard, Color(0xFFC0A000)),
        CategoryVisual("Investment", Icons.Rounded.AccountBalance, Color(0xFF7E57C2)),
        CategoryVisual("Bills And Utilities", Icons.Rounded.ReceiptLong, Color(0xFF8D4004)),
        CategoryVisual("Auto And Transport", Icons.Rounded.DirectionsCar, Color(0xFFD97706)),
        CategoryVisual("Taxes", Icons.Rounded.RequestQuote, Color(0xFF5D6D7E)),
        CategoryVisual("Pet Care", Icons.Rounded.Pets, Color(0xFF8D5524)),
        CategoryVisual("Travel", Icons.Rounded.Luggage, Color(0xFF00897B)),
        CategoryVisual("Savings", Icons.Rounded.Savings, Color(0xFF7CB342)),
        CategoryVisual("Clothing", Icons.Rounded.Checkroom, Color(0xFFEC407A)),
        CategoryVisual("Misc", Icons.Rounded.Extension, Color(0xFF455A64)),
        CategoryVisual("Household", Icons.Rounded.Home, Color(0xFF6D4C41)),
        CategoryVisual("Groceries", Icons.Rounded.ShoppingCart, Color(0xFF43A047)),
        CategoryVisual("Air tickets", Icons.Rounded.Flight, Color(0xFF1E88E5)),
        CategoryVisual("Beauty", Icons.Rounded.FaceRetouchingNatural, Color(0xFFAD1457)),
        CategoryVisual("Bike", Icons.Rounded.TwoWheeler, Color(0xFF546E7A)),
        CategoryVisual("Books", Icons.Rounded.MenuBook, Color(0xFF3949AB)),
        CategoryVisual("Bus Fare", Icons.Rounded.DirectionsBus, Color(0xFFF4511E)),
        CategoryVisual("Cable", Icons.Rounded.Tv, Color(0xFF5E35B1)),
        CategoryVisual("Cake", Icons.Rounded.Cake, Color(0xFFD81B60)),
        CategoryVisual("Car", Icons.Rounded.TimeToLeave, Color(0xFF1565C0)),
        CategoryVisual("CC bill payment", Icons.Rounded.CreditCard, Color(0xFF00695C)),
        CategoryVisual("Cigarette", Icons.Rounded.SmokingRooms, Color(0xFF78909C)),
        CategoryVisual("Coffee", Icons.Rounded.LocalCafe, Color(0xFF6D4C41)),
        CategoryVisual("Dining", Icons.Rounded.Flatware, Color(0xFFFB8C00)),
        CategoryVisual("Drinks", Icons.Rounded.LocalBar, Color(0xFF8E24AA)),
        CategoryVisual("Electricity", Icons.Rounded.Bolt, Color(0xFFF9A825)),
        CategoryVisual("Electronics", Icons.Rounded.Devices, Color(0xFF0288D1)),
        CategoryVisual("Finance", Icons.Rounded.TrendingUp, Color(0xFF2E7D32)),
        CategoryVisual("Flowers", Icons.Rounded.LocalFlorist, Color(0xFFE91E63)),
        CategoryVisual("Fruits", Icons.Rounded.Eco, Color(0xFF689F38)),
        CategoryVisual("Vegetables", Icons.Rounded.Grass, Color(0xFF2E7D32)),
        CategoryVisual("Games", Icons.Rounded.SportsEsports, Color(0xFF6A1B9A)),
        CategoryVisual("Gas", Icons.Rounded.LocalFireDepartment, Color(0xFFFF5722)),
        CategoryVisual("Hotel", Icons.Rounded.Hotel, Color(0xFF00838F)),
        CategoryVisual("Ice cream", Icons.Rounded.Icecream, Color(0xFFF06292)),
        CategoryVisual("Internet", Icons.Rounded.Wifi, Color(0xFF039BE5)),
        CategoryVisual("Maid/Driver", Icons.Rounded.SupportAgent, Color(0xFF5C6BC0)),
        CategoryVisual("Maintenance", Icons.Rounded.Build, Color(0xFF795548)),
        CategoryVisual("Medicines", Icons.Rounded.Medication, Color(0xFFD32F2F)),
        CategoryVisual("Milk", Icons.Rounded.LocalDrink, Color(0xFF42A5F5)),
        CategoryVisual("Mobile", Icons.Rounded.Smartphone, Color(0xFF37474F)),
        CategoryVisual("Movie", Icons.Rounded.Movie, Color(0xFFC62828)),
        CategoryVisual("Petrol/Gas", Icons.Rounded.LocalGasStation, Color(0xFFE65100)),
        CategoryVisual("Pizza", Icons.Rounded.LocalPizza, Color(0xFFEF6C00)),
        CategoryVisual("Printing and scanning", Icons.Rounded.Print, Color(0xFF455A64)),
        CategoryVisual("Rent", Icons.Rounded.Key, Color(0xFF6D4C41)),
        CategoryVisual("Salon", Icons.Rounded.ContentCut, Color(0xFFEC407A)),
        CategoryVisual("Shopping", Icons.Rounded.ShoppingBag, Color(0xFFAB47BC)),
        CategoryVisual("Stationery", Icons.Rounded.Edit, Color(0xFF1976D2)),
        CategoryVisual("Taxi", Icons.Rounded.LocalTaxi, Color(0xFFFBC02D)),
        CategoryVisual("Toys", Icons.Rounded.Toys, Color(0xFFFF7043)),
        CategoryVisual("Train", Icons.Rounded.Train, Color(0xFF00897B)),
        CategoryVisual("Vacation", Icons.Rounded.BeachAccess, Color(0xFF00ACC1)),
        CategoryVisual("Water", Icons.Rounded.WaterDrop, Color(0xFF0288D1)),
        CategoryVisual("Work", Icons.Rounded.Work, Color(0xFF4E342E)),
        CategoryVisual("Home Loan", Icons.Rounded.House, Color(0xFF5D4037)),
        CategoryVisual("Personal Loan", Icons.Rounded.Payments, Color(0xFF00796B)),
        CategoryVisual("Education Loan", Icons.Rounded.WorkspacePremium, Color(0xFF303F9F)),
        CategoryVisual("Festivals", Icons.Rounded.Celebration, Color(0xFFE65100)),
        CategoryVisual("Car Loan", Icons.Rounded.CarRental, Color(0xFF1565C0)),
        CategoryVisual("Laundry", Icons.Rounded.LocalLaundryService, Color(0xFF26A69A)),
        CategoryVisual("EMI", Icons.Rounded.EventRepeat, Color(0xFF6A1B9A)),
        CategoryVisual("ATM", Icons.Rounded.LocalAtm, Color(0xFF2E7D32)),
        CategoryVisual("Toll", Icons.Rounded.Toll, Color(0xFF546E7A))
    )

    val incomeItems: List<CategoryVisual> = listOf(
        CategoryVisual("Salary", Icons.Rounded.Payments, Color(0xFF0097A7), isIncome = true),
        CategoryVisual("Investment", Icons.Rounded.Savings, Color(0xFF689F38), isIncome = true),
        CategoryVisual("Returned Purchase", Icons.Rounded.ShoppingCartCheckout, Color(0xFF9C27B0), isIncome = true),
        CategoryVisual("Bonus", Icons.Rounded.NewReleases, Color(0xFFE53935), isIncome = true),
        CategoryVisual("Interest income", Icons.Rounded.Percent, Color(0xFF9CCC65), isIncome = true),
        CategoryVisual("Reimbursement", Icons.Rounded.RequestQuote, Color(0xFFFB8C00), isIncome = true),
        CategoryVisual("Rental income", Icons.Rounded.Home, Color(0xFFC62828), isIncome = true),
        CategoryVisual("DA Arrear", Icons.Rounded.TrendingUp, Color(0xFF0D9488), isIncome = true),
        CategoryVisual("Dividend", Icons.Rounded.ShowChart, Color(0xFF7C3AED), isIncome = true),
        CategoryVisual("Freelance", Icons.Rounded.LaptopMac, Color(0xFF2563EB), isIncome = true),
        CategoryVisual("Gift", Icons.Rounded.CardGiftcard, Color(0xFFDB2777), isIncome = true),
        CategoryVisual("Refund", Icons.Rounded.CurrencyExchange, Color(0xFF059669), isIncome = true),
        CategoryVisual("Other Income", Icons.Rounded.AddCard, Color(0xFF475569), isIncome = true)
    )

    private val customPalette = listOf(
        Color(0xFF0F9D76), Color(0xFF2563EB), Color(0xFFD97706),
        Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFF0891B2), Color(0xFFEA580C)
    )

    fun parseCustomCategories(csv: String): List<String> =
        csv.split("|").map { it.trim() }.filter { it.isNotBlank() }.distinct()

    fun findVisual(categoryName: String, isIncomeHint: Boolean = false): CategoryVisual {
        val query = categoryName.trim()
        val ordered = if (isIncomeHint) incomeItems + expenseItems else expenseItems + incomeItems
        ordered.find { it.name.equals(query, ignoreCase = true) }?.let { return it }

        val lower = query.lowercase()
        return when {
            isIncomeHint && ("invest" in lower || "sip" in lower || "stock" in lower || "mf" in lower) ->
                incomeItems.first { it.name == "Investment" }
            isIncomeHint && ("return" in lower || "refund" in lower || "cashback" in lower) ->
                incomeItems.first { it.name == "Returned Purchase" }
            isIncomeHint && ("reimburs" in lower || "claim" in lower) ->
                incomeItems.first { it.name == "Reimbursement" }
            isIncomeHint && "rent" in lower ->
                incomeItems.first { it.name == "Rental income" }
            "food" in lower || "dining" in lower -> expenseItems.first { it.name == "Food and Dining" }
            "grocery" in lower || "grocer" in lower -> expenseItems.first { it.name == "Groceries" }
            "fuel" in lower || "petrol" in lower || "commute" in lower -> expenseItems.first { it.name == "Petrol/Gas" }
            "bill" in lower || "utilit" in lower -> expenseItems.first { it.name == "Bills And Utilities" }
            "rent" in lower -> if (isIncomeHint) incomeItems.first { it.name == "Rental income" } else expenseItems.first { it.name == "Rent" }
            "health" in lower || "medical" in lower || "hospital" in lower -> expenseItems.first { it.name == "Health" }
            "emi" in lower -> expenseItems.first { it.name == "EMI" }
            "loan" in lower -> expenseItems.first { it.name == "Personal Loan" }
            "salary" in lower -> incomeItems.first { it.name == "Salary" }
            "arrear" in lower -> incomeItems.first { it.name == "DA Arrear" }
            "interest" in lower -> incomeItems.first { it.name == "Interest income" }
            "dividend" in lower -> incomeItems.first { it.name == "Dividend" }
            "reimburs" in lower -> incomeItems.first { it.name == "Reimbursement" }
            "return" in lower -> incomeItems.first { it.name == "Returned Purchase" }
            "refund" in lower -> incomeItems.first { it.name == "Refund" }
            "bonus" in lower -> incomeItems.first { it.name == "Bonus" }
            "invest" in lower || "sip" in lower -> expenseItems.first { it.name == "Investment" }
            "shop" in lower -> expenseItems.first { it.name == "Shopping" }
            "travel" in lower -> expenseItems.first { it.name == "Travel" }
            "movie" in lower || "entertain" in lower -> expenseItems.first { it.name == "Entertainment" }
            "edu" in lower || "school" in lower -> expenseItems.first { it.name == "Education" }
            "transfer" in lower -> CategoryVisual(query.ifBlank { "Transfer" }, Icons.Rounded.SwapHoriz, Color(0xFF6366F1))
            else -> {
                val color = customPalette[kotlin.math.abs(lower.hashCode()) % customPalette.size]
                CategoryVisual(
                    name = query.ifBlank { if (isIncomeHint) "Income" else "Misc" },
                    icon = if (isIncomeHint) Icons.Rounded.AccountBalanceWallet else Icons.Rounded.Category,
                    color = color,
                    isIncome = isIncomeHint
                )
            }
        }
    }
}

@Composable
fun CategoryIconBadge(
    categoryName: String,
    isIncome: Boolean = false,
    size: Dp = 38.dp,
    modifier: Modifier = Modifier
) {
    val visual = remember(categoryName, isIncome) {
        CategoryCatalog.findVisual(categoryName, isIncome)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(visual.color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = visual.icon,
            contentDescription = visual.name,
            tint = visual.color,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerBottomSheet(
    isExpense: Boolean,
    selectedCategory: String,
    customCategories: List<String>,
    onSelectCategory: (String) -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var showAddNewDialog by remember { mutableStateOf(false) }

    val allVisuals = remember(isExpense, customCategories) {
        val base = if (isExpense) CategoryCatalog.expenseItems else CategoryCatalog.incomeItems
        val customVisuals = customCategories
            .filter { custom -> base.none { it.name.equals(custom, ignoreCase = true) } }
            .map { CategoryCatalog.findVisual(it, isIncomeHint = !isExpense) }
        base + customVisuals
    }

    val filtered = remember(allVisuals, searchQuery) {
        if (searchQuery.isBlank()) allVisuals
        else allVisuals.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
        ) {
            // Search bar matching Day-to-Day Expenses category logo picker screenshot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "Search categories",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.foundation.text.BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("category_picker_search"),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                "Search..",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        inner()
                    }
                )
                IconButton(
                    onClick = {
                        if (searchQuery.isNotEmpty()) searchQuery = "" else onDismiss()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = if (searchQuery.isNotEmpty()) "Clear search" else "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 3-Column Colorful Category Grid + Add New Category tile
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(filtered, key = { it.name }) { item ->
                    val isSelected = selectedCategory.equals(item.name, ignoreCase = true)
                    Surface(
                        onClick = {
                            onSelectCategory(item.name)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) item.color.copy(alpha = 0.14f) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.5.dp, item.color) else null,
                        modifier = Modifier.testTag("cat_tile_${item.name.lowercase().replace(" ", "_")}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(item.color.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.name,
                                    tint = item.color,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // "+ Add new category" tile at end of grid (matching screenshot!)
                item(key = "__add_new_category__") {
                    Surface(
                        onClick = { showAddNewDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("cat_tile_add_new")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add new category",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "Add new category",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddNewDialog) {
        var newName by remember { mutableStateOf("") }
        FullBoxThemedDialog(
            title = "Add New Category",
            subtitle = "Create a custom category for your daily expenses or income",
            onDismiss = { showAddNewDialog = false },
            confirmLabel = "Add Category",
            compactHeight = true,
            onConfirm = {
                val cleaned = newName.trim()
                if (cleaned.isNotBlank()) {
                    onAddCustomCategory(cleaned)
                    onSelectCategory(cleaned)
                    showAddNewDialog = false
                    onDismiss()
                }
            }
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Category Name") },
                placeholder = { Text("e.g. Subscriptions, Tuition") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

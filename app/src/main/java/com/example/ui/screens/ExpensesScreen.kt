package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.LocalContext
import com.example.domain.VoiceAndReceiptParser
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BankAccountEntity
import com.example.data.local.TransactionEntity
import com.example.domain.FinanceCalculators
import com.example.ui.components.AttachmentViewerDialog
import com.example.ui.components.BankLogoBadge
import com.example.ui.components.CategoryCatalog
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CategoryPickerBottomSheet
import com.example.ui.components.FullBoxThemedDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.ui.viewmodel.DhanVaultViewModel
import com.example.ui.viewmodel.FamilyLiveSyncViewModel
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.*

private enum class ExpenseViewTab {
    QUICK_ADD,
    DAILY,
    MONTHLY,
    YEARLY,
    BUDGETS,
    BILLS,
    SUBS,
    UTILITIES,
    TRIPS_SPLIT
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpensesScreen(
    viewModel: DhanVaultViewModel,
    onOpenFullAddDialog: () -> Unit,
    isQuickAccessOnly: Boolean = false,
    firebaseUser: FirebaseUser? = null,
    liveSyncViewModel: FamilyLiveSyncViewModel? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val rawTransactions by viewModel.rawTransactions.collectAsStateWithLifecycle()
    val accounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val recurringItems by viewModel.recurringItems.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val utilityServices by viewModel.utilityServices.collectAsStateWithLifecycle()
    val utilityAttendance by viewModel.utilityAttendance.collectAsStateWithLifecycle()
    val memberSpendLimits by viewModel.memberSpendLimits.collectAsStateWithLifecycle()
    val customCategoryConfigs by viewModel.customCategoryConfigs.collectAsStateWithLifecycle()
    val visibleExpenseCategories by viewModel.visibleExpenseCategories.collectAsStateWithLifecycle()
    val investments by viewModel.investments.collectAsStateWithLifecycle()
    val policies by viewModel.insurancePolicies.collectAsStateWithLifecycle()
    val masked = prefs.isPrivacyMasked
    val customCategories = remember(prefs.customCategoriesCsv, visibleExpenseCategories) {
        (CategoryCatalog.parseCustomCategories(prefs.customCategoriesCsv) + visibleExpenseCategories).distinct()
    }
    val allMemberOptions = remember(prefs.customFamilyMembersCsv) {
        FinanceCalculators.parseFamilyMembers(prefs.customFamilyMembersCsv, includeAll = true)
    }
    val entryMemberOptions = remember(prefs.customFamilyMembersCsv) {
        FinanceCalculators.parseFamilyMembers(prefs.customFamilyMembersCsv, includeAll = false)
    }
    var quickMember by remember(prefs.activeFamilyMember, prefs.deviceExpenseMemberLabel) {
        mutableStateOf(
            prefs.activeFamilyMember.takeIf { it != "All" }
                ?: prefs.deviceExpenseMemberLabel.takeIf { it.isNotBlank() && it != "All" }
                ?: "Self"
        )
    }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }
    var showFamilySyncDialog by remember { mutableStateOf(false) }

    var activeTab by remember {
        mutableStateOf(
            runCatching { ExpenseViewTab.valueOf(prefs.lastExpensesTab) }.getOrDefault(ExpenseViewTab.DAILY)
        )
    }
    LaunchedEffect(activeTab) {
        if (prefs.lastExpensesTab != activeTab.name) {
            viewModel.setLastExpensesTab(activeTab.name)
        }
    }
    var showQuickBar by remember { mutableStateOf(true) }
    var showQuickExtras by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showChartsDialog by remember { mutableStateOf(false) }

    // Selected date cursor (defaults to today)
    var selectedYear by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MONTH)) } // 0..11
    var selectedDay by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.DAY_OF_MONTH)) }

    // Inline quick-entry state (matches Day-to-Day Expenses bottom drawer)
    var quickIsExpense by remember { mutableStateOf(true) }
    var quickCategory by remember { mutableStateOf("") }
    var quickCategoryManual by remember { mutableStateOf(false) }
    var quickAutoCategorized by remember { mutableStateOf(false) }
    var quickAmount by remember { mutableStateOf("") }
    var quickDescription by remember { mutableStateOf("") }
    var quickTags by remember { mutableStateOf("") }
    var quickReimbursable by remember { mutableStateOf(false) }
    var quickAccountId by remember(accounts) { mutableLongStateOf(accounts.firstOrNull()?.id ?: 0L) }
    var pendingQuickDuplicate by remember { mutableStateOf<Pair<TransactionEntity, List<TransactionEntity>>?>(null) }

    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var viewingReceipt by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showCsvImport by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var activeTagFilter by remember { mutableStateOf<String?>(null) }
    var pendingClaimsOnly by remember { mutableStateOf(false) }

    fun periodTransactionsForReport(): Pair<String, List<TransactionEntity>> {
        val base = rawTransactions.filter { tx ->
            prefs.activeProfile == "All" || tx.profileTag.equals(prefs.activeProfile, ignoreCase = true)
        }
        return if (activeTab == ExpenseViewTab.YEARLY) {
            val yearTxs = base.filter {
                val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                c.get(Calendar.YEAR) == selectedYear
            }
            "Year $selectedYear" to yearTxs
        } else {
            val monthTxs = base.filter {
                val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                c.get(Calendar.YEAR) == selectedYear && c.get(Calendar.MONTH) == selectedMonth
            }
            FinanceCalculators.formatMonthYear(selectedYear, selectedMonth + 1) to monthTxs
        }
    }

    // Household Expense Report CSV & PDF SAF Launchers (#7)
    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val (_, reportTxs) = periodTransactionsForReport()
            viewModel.exportHouseholdExpenseCsv(uri, reportTxs)
        }
    }
    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val (label, reportTxs) = periodTransactionsForReport()
            viewModel.exportHouseholdExpensePdf(uri, label, reportTxs)
        }
    }

    var isScanningReceipt by remember { mutableStateOf(false) }

    // #4 Zero-permission Voice Quick-Log Launcher (Android RecognizerIntent)
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val parsed = VoiceAndReceiptParser.parseSpokenExpense(spoken, transactions)
                quickIsExpense = parsed.isExpense
                if (parsed.amount > 0.0) {
                    quickAmount = if (parsed.amount % 1.0 == 0.0) parsed.amount.toLong().toString() else "%.2f".format(Locale.US, parsed.amount)
                }
                quickDescription = FinanceCalculators.capitalizeAfterSpaces(parsed.merchantOrNote)
                quickCategory = FinanceCalculators.capitalizeAfterSpaces(parsed.category)
                quickCategoryManual = false
                quickAutoCategorized = true
                activeTab = ExpenseViewTab.DAILY
                showQuickBar = true
                viewModel.showMessage("Voice parsed: \"${quickDescription}\" (${FinanceCalculators.formatInr(parsed.amount, masked)})")
            }
        }
    }

    // #5 Zero-permission On-Device ML Kit Receipt OCR Launcher (PickVisualMedia)
    val receiptOcrLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isScanningReceipt = true
            coroutineScope.launch {
                val res = VoiceAndReceiptParser.scanReceiptUri(context, uri, transactions)
                isScanningReceipt = false
                res.onSuccess { parsed ->
                    quickIsExpense = true
                    if (parsed.amount > 0.0) {
                        quickAmount = if (parsed.amount % 1.0 == 0.0) parsed.amount.toLong().toString() else "%.2f".format(Locale.US, parsed.amount)
                    }
                    quickDescription = FinanceCalculators.capitalizeAfterSpaces(parsed.merchantOrNote)
                    quickCategory = FinanceCalculators.capitalizeAfterSpaces(parsed.category)
                    quickCategoryManual = false
                    quickAutoCategorized = true
                    parsed.dateMillis?.let { ts ->
                        val c = Calendar.getInstance().apply { timeInMillis = ts }
                        selectedYear = c.get(Calendar.YEAR)
                        selectedMonth = c.get(Calendar.MONTH)
                        selectedDay = c.get(Calendar.DAY_OF_MONTH)
                    }
                    activeTab = ExpenseViewTab.DAILY
                    showQuickBar = true
                    viewModel.showMessage(
                        if (parsed.amount > 0.0) "Receipt OCR: ${parsed.merchantOrNote} • ${FinanceCalculators.formatInr(parsed.amount, masked)}"
                        else "Receipt scanned (${parsed.merchantOrNote}). Confirm amount & tap ✓."
                    )
                }.onFailure { err ->
                    viewModel.showMessage("Receipt scan failed: ${err.message}")
                }
            }
        }
    }

    fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say e.g. \"Spent 250 on metro\" or \"Paid 1200 electricity\"")
        }
        runCatching { voiceLauncher.launch(intent) }
            .onFailure { viewModel.showMessage("Voice recognizer is not available on this device.") }
    }

    fun launchReceiptScanner() {
        runCatching {
            receiptOcrLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            viewModel.showMessage("Photo picker unavailable.")
        }
    }

    val filteredTransactions = remember(transactions, searchQuery, activeTagFilter, pendingClaimsOnly) {
        transactions.filter { tx ->
            val matchesQuery = searchQuery.isBlank() ||
                tx.merchantOrNote.contains(searchQuery, ignoreCase = true) ||
                tx.category.contains(searchQuery, ignoreCase = true) ||
                tx.tags.contains(searchQuery, ignoreCase = true)
            val matchesTag = activeTagFilter == null ||
                com.example.domain.HouseholdPlanningEngine.extractHashtags(tx.tags, tx.merchantOrNote)
                    .any { it.equals(activeTagFilter, ignoreCase = true) }
            val matchesClaim = !pendingClaimsOnly || tx.reimbursementStatus == "PENDING"
            matchesQuery && matchesTag && matchesClaim
        }
    }

    val accountLookup = remember(accounts) { accounts.associateBy { it.id } }

    // Helper timestamps for Daily / Monthly / Yearly carry-forward (C/F) calculations
    val selectedDayStart = remember(selectedYear, selectedMonth, selectedDay) {
        Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val selectedDayEnd = remember(selectedDayStart) { selectedDayStart + 24L * 3600L * 1000L }

    val selectedMonthStart = remember(selectedYear, selectedMonth) {
        Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val selectedMonthEnd = remember(selectedYear, selectedMonth) {
        Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, 1)
        }.timeInMillis
    }

    val selectedYearStart = remember(selectedYear) {
        Calendar.getInstance().apply {
            set(selectedYear, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun stepDay(delta: Int) {
        val c = Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, delta)
        }
        selectedYear = c.get(Calendar.YEAR)
        selectedMonth = c.get(Calendar.MONTH)
        selectedDay = c.get(Calendar.DAY_OF_MONTH)
    }

    fun stepMonth(delta: Int) {
        val c = Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, 1, 12, 0, 0)
            add(Calendar.MONTH, delta)
        }
        selectedYear = c.get(Calendar.YEAR)
        selectedMonth = c.get(Calendar.MONTH)
        selectedDay = selectedDay.coerceAtMost(c.getActualMaximum(Calendar.DAY_OF_MONTH))
    }

    fun saveQuickEntry() {
        val amt = quickAmount.toDoubleOrNull() ?: 0.0
        if (amt <= 0.0) {
            viewModel.showMessage("Enter a valid amount.")
            return
        }
        val type = if (quickIsExpense) "EXPENSE" else "INCOME"
        val autoCat = FinanceCalculators.autoCategorizeTransaction(
            description = quickDescription,
            isExpense = quickIsExpense,
            pastTransactions = transactions
        )
        val defaultCat = autoCat ?: if (quickIsExpense) "Food & Dining" else "Salary"
        val cat = FinanceCalculators.capitalizeAfterSpaces(quickCategory.trim().ifBlank { defaultCat })
        val note = FinanceCalculators.capitalizeAfterSpaces(quickDescription.trim().ifBlank { cat })
        val entryCal = Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay, 12, 0, 0)
        }
        val effectiveMember = if (!isQuickAccessOnly || prefs.allowMemberSwitchInQuickExpenses) {
            quickMember.ifBlank { "Self" }
        } else {
            prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self"
        }
        val candidate = TransactionEntity(
            type = type,
            amount = amt,
            category = cat,
            merchantOrNote = note,
            dateMillis = entryCal.timeInMillis,
            accountId = if (isQuickAccessOnly) 0L else quickAccountId,
            profileTag = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            familyMember = effectiveMember,
            tags = com.example.domain.HouseholdPlanningEngine.normalizeTagsInput(quickTags),
            reimbursementStatus = if (quickIsExpense && quickReimbursable) "PENDING" else "NONE"
        )
        if (quickIsExpense) {
            val dups = com.example.domain.HouseholdPlanningEngine.findPotentialDuplicates(
                transactions = rawTransactions,
                amount = amt,
                category = cat,
                dateMillis = entryCal.timeInMillis
            )
            if (dups.isNotEmpty()) {
                pendingQuickDuplicate = candidate to dups
                return
            }
        }
        viewModel.saveTransaction(candidate, isEdit = false)
        quickAmount = ""
        quickDescription = ""
        quickCategory = ""
        quickTags = ""
        quickReimbursable = false
        quickCategoryManual = false
        quickAutoCategorized = false
    }

    // Smart category suggestions + previous Debit/Credit entry autocomplete (triggers on 1st character!)
    val quickSuggestions = remember(quickCategory, quickIsExpense, transactions, visibleExpenseCategories, prefs.enableAutoSuggestions) {
        val baseCats = if (quickIsExpense) visibleExpenseCategories else FinanceCalculators.incomeCategories
        val pastCats = if (prefs.enableAutoSuggestions) {
            transactions.filter { it.type == (if (quickIsExpense) "EXPENSE" else "INCOME") }
                .map { it.category }.distinct()
        } else emptyList()
        val combined = (pastCats + baseCats).distinct()
        if (quickCategory.isBlank()) combined.take(6)
        else combined.filter { it.contains(quickCategory, ignoreCase = true) }.take(6)
    }

    val quickMatchingEntries = remember(
        quickCategory,
        quickDescription,
        quickIsExpense,
        transactions,
        prefs.enableAutoSuggestions,
        prefs.suggestionClearedAtMillis
    ) {
        if (!prefs.enableAutoSuggestions) return@remember emptyList<Pair<TransactionEntity, Int>>()
        val targetType = if (quickIsExpense) "EXPENSE" else "INCOME"
        val query = quickDescription.trim().ifBlank { quickCategory.trim() }
        if (query.isEmpty()) return@remember emptyList<Pair<TransactionEntity, Int>>()

        val validHistory = transactions.filter {
            it.type == targetType &&
                it.dateMillis >= prefs.suggestionClearedAtMillis &&
                (it.merchantOrNote.contains(query, ignoreCase = true) ||
                    it.category.contains(query, ignoreCase = true))
        }
        val grouped = validHistory
            .groupBy { "${it.merchantOrNote.trim().lowercase()}|${it.category.trim().lowercase()}" }
            .values
            .map { group ->
                val latest = group.maxByOrNull { it.dateMillis } ?: group.first()
                latest to group.size
            }
        grouped.sortedWith(
            compareByDescending<Pair<TransactionEntity, Int>> { (tx, _) ->
                tx.merchantOrNote.trim().startsWith(query, ignoreCase = true) ||
                    tx.category.trim().startsWith(query, ignoreCase = true)
            }.thenByDescending { it.first.dateMillis }
        ).take(5)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top 4-Tab Bar matching Day-to-Day Expenses (Pencil | Daily | Monthly | Yearly)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    ScrollableTabRow(
                        selectedTabIndex = when (activeTab) {
                            ExpenseViewTab.QUICK_ADD -> 0
                            ExpenseViewTab.DAILY -> 1
                            ExpenseViewTab.MONTHLY -> 2
                            ExpenseViewTab.YEARLY -> 3
                            ExpenseViewTab.BUDGETS -> 4
                            ExpenseViewTab.BILLS -> 5
                            ExpenseViewTab.SUBS -> 6
                            ExpenseViewTab.UTILITIES -> 7
                            ExpenseViewTab.TRIPS_SPLIT -> 8
                        },
                        edgePadding = 4.dp,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Tab(
                            selected = activeTab == ExpenseViewTab.QUICK_ADD,
                            onClick = {
                                activeTab = ExpenseViewTab.DAILY
                                showQuickBar = true
                            },
                            icon = {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Quick entry",
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            modifier = Modifier.testTag("exp_tab_pencil")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.DAILY,
                            onClick = { activeTab = ExpenseViewTab.DAILY },
                            text = { Text("Daily", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_daily")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.MONTHLY,
                            onClick = { activeTab = ExpenseViewTab.MONTHLY },
                            text = { Text("Monthly", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_monthly")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.YEARLY,
                            onClick = { activeTab = ExpenseViewTab.YEARLY },
                            text = { Text("Yearly", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_yearly")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.BUDGETS,
                            onClick = { activeTab = ExpenseViewTab.BUDGETS },
                            text = { Text("Budgets", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_budgets")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.BILLS,
                            onClick = { activeTab = ExpenseViewTab.BILLS },
                            text = { Text("Bills", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_bills")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.SUBS,
                            onClick = { activeTab = ExpenseViewTab.SUBS },
                            text = { Text("Subs", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_subs")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.UTILITIES,
                            onClick = { activeTab = ExpenseViewTab.UTILITIES },
                            text = { Text("Milk & Maid", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_utilities")
                        )
                        Tab(
                            selected = activeTab == ExpenseViewTab.TRIPS_SPLIT,
                            onClick = { activeTab = ExpenseViewTab.TRIPS_SPLIT },
                            text = { Text("Trips & Split", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                            modifier = Modifier.testTag("exp_tab_trips_split")
                        )
                    }

                    // User-Friendly Member Switcher Bar (Wife / Husband / Self / Any Other Member)
                    if (!isQuickAccessOnly || prefs.allowMemberSwitchInQuickExpenses) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Icon(
                                    Icons.Rounded.Group,
                                    contentDescription = "Select member",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            items(allMemberOptions) { member ->
                                val selected = prefs.activeFamilyMember.equals(member, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        viewModel.setActiveFamilyMember(member)
                                        if (member != "All") quickMember = member
                                    },
                                    label = {
                                        Text(
                                            if (member == "All") "All Members" else member,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag("exp_member_chip_${member.lowercase().replace(" ", "_")}")
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = { showAddMemberDialog = true },
                                    leadingIcon = { Icon(Icons.Rounded.ManageAccounts, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Manage Members", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("exp_add_member_chip")
                                )
                            }
                        }
                    }

                    // Compact utility bar: Voice + OCR + Search + Charts + Import CSV + Export CSV + Export PDF
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            AssistChip(
                                onClick = { launchVoiceInput() },
                                leadingIcon = { Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary) },
                                label = { Text("Voice Log", maxLines = 1) },
                                modifier = Modifier.testTag("voice_expense_btn")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { launchReceiptScanner() },
                                leadingIcon = {
                                    if (isScanningReceipt) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp), tint = GainGreen)
                                    }
                                },
                                label = { Text(if (isScanningReceipt) "Scanning..." else "Scan Bill", maxLines = 1) },
                                modifier = Modifier.testTag("scan_receipt_btn")
                            )
                        }
                        item {
                            FilterChip(
                                selected = showSearchBar,
                                onClick = { showSearchBar = !showSearchBar; if (!showSearchBar) searchQuery = "" },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Search", maxLines = 1) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showChartsDialog = true },
                                leadingIcon = { Icon(Icons.Rounded.PieChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Charts", maxLines = 1) },
                                modifier = Modifier.testTag("exp_charts_chip")
                            )
                        }
                        item {
                            val liveState = liveSyncViewModel?.uiState?.collectAsStateWithLifecycle()?.value
                            val isLiveConnected = liveState?.activeHousehold != null
                            AssistChip(
                                onClick = { showFamilySyncDialog = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isLiveConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isLiveConnected) GainGreen else MaterialTheme.colorScheme.primary
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (isLiveConnected) "Live Sync • ON" else "Live Sync",
                                        maxLines = 1,
                                        color = if (isLiveConnected) GainGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                modifier = Modifier.testTag("exp_family_sync_chip")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showManageCategoriesDialog = true },
                                leadingIcon = { Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Categories", maxLines = 1) },
                                modifier = Modifier.testTag("exp_manage_categories_chip")
                            )
                        }
                        item {
                            val uncatCount = remember(transactions) {
                                transactions.count {
                                    it.type != "TRANSFER" && (
                                        it.category.isBlank() ||
                                            it.category.equals("Other", ignoreCase = true) ||
                                            it.category.equals("Other Income", ignoreCase = true) ||
                                            it.category.equals("General", ignoreCase = true)
                                        )
                                }
                            }
                            AssistChip(
                                onClick = { viewModel.autoCategorizeUncategorizedTransactions() },
                                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = {
                                    Text(
                                        if (uncatCount > 0) "Auto-Cat ($uncatCount)" else "Auto-Cat",
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("exp_autocat_chip")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showCsvImport = true },
                                leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("CSV In", maxLines = 1) },
                                modifier = Modifier.testTag("exp_csv_import_chip")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                    runCatching { exportCsvLauncher.launch("WealthManager_Expenses_$stamp.csv") }
                                        .onFailure { viewModel.showMessage("CSV picker unavailable.") }
                                },
                                leadingIcon = { Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("CSV", maxLines = 1) },
                                modifier = Modifier.testTag("exp_csv_export_chip")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                    runCatching { exportPdfLauncher.launch("WealthManager_Expenses_$stamp.pdf") }
                                        .onFailure { viewModel.showMessage("PDF picker unavailable.") }
                                },
                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("PDF", maxLines = 1) },
                                modifier = Modifier.testTag("exp_pdf_export_chip")
                            )
                        }
                    }

                    AnimatedVisibility(visible = showSearchBar) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search category or merchant...") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            when (activeTab) {
                ExpenseViewTab.DAILY, ExpenseViewTab.QUICK_ADD -> {
                    val cfBeforeDay = remember(filteredTransactions, selectedDayStart, prefs.carryForwardBalanceEnabled) {
                        if (!prefs.carryForwardBalanceEnabled) 0.0
                        else filteredTransactions.filter { it.dateMillis < selectedDayStart }.sumOf {
                            when (it.type) {
                                "INCOME" -> it.amount
                                "EXPENSE" -> -it.amount
                                else -> 0.0
                            }
                        }
                    }
                    val dayTxs = remember(filteredTransactions, selectedDayStart, selectedDayEnd) {
                        filteredTransactions.filter { it.dateMillis in selectedDayStart until selectedDayEnd }
                    }
                    val dayIncomes = remember(dayTxs) { dayTxs.filter { it.type == "INCOME" } }
                    val dayExpenses = remember(dayTxs) { dayTxs.filter { it.type == "EXPENSE" } }
                    val dayIncomeTotal = dayIncomes.sumOf { it.amount }
                    val dayExpenseTotal = dayExpenses.sumOf { it.amount }
                    val dayClosingBalance = cfBeforeDay + dayIncomeTotal - dayExpenseTotal

                    val dateCal = remember(selectedYear, selectedMonth, selectedDay) {
                        Calendar.getInstance().apply { set(selectedYear, selectedMonth, selectedDay, 12, 0, 0) }
                    }
                    val monthYearLabel = SimpleDateFormat("MMMM, yyyy", Locale.US).format(dateCal.time)
                    val weekdayLabel = SimpleDateFormat("EEEE", Locale.US).format(dateCal.time)

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        item {
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                ReimbursementAndTagsCard(
                                    transactions = transactions,
                                    selectedTag = activeTagFilter,
                                    showPendingOnly = pendingClaimsOnly,
                                    masked = masked,
                                    onSelectTag = { activeTagFilter = it },
                                    onTogglePendingOnly = { pendingClaimsOnly = !pendingClaimsOnly },
                                    onCycleReimbursement = { viewModel.cycleTransactionReimbursement(it) }
                                )
                            }
                        }
                        // Date Banner Bar (< [04] December, 2026 / Friday | Balance ₹... >)
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { stepDay(-1) }) {
                                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous day")
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                val today = Calendar.getInstance()
                                                selectedYear = today.get(Calendar.YEAR)
                                                selectedMonth = today.get(Calendar.MONTH)
                                                selectedDay = today.get(Calendar.DAY_OF_MONTH)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "%02d".format(selectedDay),
                                            style = MaterialTheme.typography.titleLarge.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = monthYearLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = weekdayLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = FinanceCalculators.formatInr(dayClosingBalance, masked, showDecimals = true),
                                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = if (dayClosingBalance >= 0) GainGreen else LossRed
                                        )
                                    }
                                    IconButton(onClick = { stepDay(1) }) {
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next day")
                                    }
                                }
                            }
                        }

                        // C/F Carry Forward Row (shown when Carry Forward is enabled in Data Management)
                        if (prefs.carryForwardBalanceEnabled) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("C/F (Opening Balance)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = FinanceCalculators.formatInr(cfBeforeDay, masked, showDecimals = true),
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (cfBeforeDay >= 0) MaterialTheme.colorScheme.onSurface else LossRed
                                    )
                                }
                            }
                        }

                        // Income (Credit) Section Header
                        item {
                            DaySectionHeader(
                                title = "Income (Credit)",
                                total = FinanceCalculators.formatInr(dayIncomeTotal, masked, showDecimals = true),
                                accentColor = GainGreen,
                                onAddClick = {
                                    quickIsExpense = false
                                    showQuickBar = true
                                }
                            )
                        }

                        if (dayIncomes.isEmpty()) {
                            item {
                                Text(
                                    text = "Tap '+' or use the quick entry bar below to add income. Long press any entry to edit.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                                )
                            }
                        } else {
                            items(dayIncomes, key = { "inc_${it.id}" }) { tx ->
                                DayLedgerEntryRow(
                                    tx = tx,
                                    accountName = accountLookup[tx.accountId]?.accountLabel,
                                    masked = masked,
                                    accentColor = GainGreen,
                                    onEdit = { editingTx = tx },
                                    onViewReceipt = { path -> viewingReceipt = path to tx.merchantOrNote }
                                )
                            }
                        }

                        // Expense (Debit) Section Header
                        item {
                            Spacer(Modifier.height(6.dp))
                            DaySectionHeader(
                                title = "Expense (Debit)",
                                total = FinanceCalculators.formatInr(dayExpenseTotal, masked, showDecimals = true),
                                accentColor = LossRed,
                                onAddClick = {
                                    quickIsExpense = true
                                    showQuickBar = true
                                }
                            )
                        }

                        if (dayExpenses.isEmpty()) {
                            item {
                                Text(
                                    text = "Tap '+' or use the quick entry bar below to add an expense. Long press any entry to edit.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                                )
                            }
                        } else {
                            items(dayExpenses, key = { "exp_${it.id}" }) { tx ->
                                DayLedgerEntryRow(
                                    tx = tx,
                                    accountName = accountLookup[tx.accountId]?.accountLabel,
                                    masked = masked,
                                    accentColor = LossRed,
                                    onEdit = { editingTx = tx },
                                    onViewReceipt = { path -> viewingReceipt = path to tx.merchantOrNote }
                                )
                            }
                        }
                    }

                    // Bottom Expandable Quick-Entry Panel (Matches Day-to-Day Expenses screenshot!)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TextButton(
                                        onClick = onOpenFullAddDialog,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Full Form", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                    val hasExtras = quickTags.isNotBlank() || quickReimbursable
                                    FilterChip(
                                        selected = showQuickExtras || hasExtras,
                                        onClick = {
                                            if (!showQuickBar) showQuickBar = true
                                            showQuickExtras = !showQuickExtras
                                        },
                                        label = {
                                            Text(
                                                if (hasExtras) "Extras •" else "Extras",
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier.testTag("quick_exp_extras_toggle")
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = { launchVoiceInput() },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                        modifier = Modifier.size(40.dp).testTag("quick_bar_voice_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Mic,
                                                contentDescription = "Voice quick-log expense",
                                                modifier = Modifier.size(20.dp),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { launchReceiptScanner() },
                                        shape = CircleShape,
                                        color = GainGreen.copy(alpha = 0.16f),
                                        modifier = Modifier.size(40.dp).testTag("quick_bar_scan_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.DocumentScanner,
                                                contentDescription = "Scan bill receipt OCR",
                                                modifier = Modifier.size(20.dp),
                                                tint = GainGreen
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { showQuickBar = !showQuickBar },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.size(40.dp).testTag("quick_bar_collapse_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (showQuickBar) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = "Toggle quick entry",
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showQuickBar) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 300.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Segmented Income (Credit) | Expense (Debit) pill toggle
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CircleShape)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(if (!quickIsExpense) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                                .clickable { quickIsExpense = false }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (!quickIsExpense) "✓ Income (Credit)" else "Income (Credit)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (!quickIsExpense) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(if (quickIsExpense) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                                .clickable { quickIsExpense = true }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (quickIsExpense) "✓ Expense (Debit)" else "Expense (Debit)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (quickIsExpense) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    // Row 1: Category Logo Picker + Category + Amount (spacious, never squeezed)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            onClick = { showCategorySheet = true },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .size(50.dp)
                                                .testTag("quick_exp_cat_picker_btn")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (quickCategory.isBlank()) {
                                                    Icon(
                                                        Icons.Rounded.Category,
                                                        contentDescription = "Pick category icon",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                } else {
                                                    CategoryIconBadge(
                                                        categoryName = quickCategory,
                                                        isIncome = !quickIsExpense,
                                                        size = 38.dp
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = quickCategory,
                                            onValueChange = { raw ->
                                                val formatted = FinanceCalculators.capitalizeAfterSpaces(raw)
                                                quickCategory = formatted
                                                quickCategoryManual = formatted.isNotBlank()
                                                quickAutoCategorized = false
                                            },
                                            placeholder = { Text(if (quickAutoCategorized) "Auto" else "Category", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                            trailingIcon = if (quickAutoCategorized && quickCategory.isNotBlank()) {
                                                {
                                                    Icon(
                                                        Icons.Rounded.AutoFixHigh,
                                                        contentDescription = "Auto-categorized",
                                                        tint = GainGreen,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            } else null,
                                            singleLine = true,
                                            modifier = Modifier.weight(1.15f).testTag("quick_exp_category")
                                        )
                                        OutlinedTextField(
                                            value = quickAmount,
                                            onValueChange = { quickAmount = it.filter { c -> c.isDigit() || c == '.' } },
                                            placeholder = { Text("Amount", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(0.95f).testTag("quick_exp_amount")
                                        )
                                    }

                                    // Previous Debit/Credit entries matching typed letters (e.g., typing "n" shows "NSDL • ₹350")
                                    if (quickMatchingEntries.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = if (quickIsExpense) "Previous Expense (Debit) Entries" else "Previous Income (Credit) Entries",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                                quickMatchingEntries.forEach { (entry, count) ->
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = MaterialTheme.colorScheme.surface,
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable {
                                                                quickDescription = entry.merchantOrNote
                                                                quickCategory = entry.category
                                                                quickAmount = if (entry.amount % 1.0 == 0.0) {
                                                                    entry.amount.toLong().toString()
                                                                } else {
                                                                    entry.amount.toString()
                                                                }
                                                                if (entry.accountId > 0) quickAccountId = entry.accountId
                                                            }
                                                            .testTag("quick_autofill_entry_${entry.id}")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            CategoryIconBadge(
                                                                categoryName = entry.category,
                                                                isIncome = !quickIsExpense,
                                                                size = 28.dp
                                                            )
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = entry.merchantOrNote.ifBlank { entry.category },
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = "${entry.category}${if (count > 1) " • ${count}x" else ""}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            Text(
                                                                text = FinanceCalculators.formatInr(entry.amount, masked),
                                                                style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (quickIsExpense) LossRed else GainGreen
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Auto-suggestion category chips
                                    if (quickSuggestions.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(quickSuggestions) { cat ->
                                                SuggestionChip(
                                                    onClick = {
                                                        quickCategory = cat
                                                        quickCategoryManual = true
                                                        quickAutoCategorized = false
                                                    },
                                                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                    }

                                    // Row 2: Description + Prominent 52dp Circle Save/Add Button (never cramped or overlapping)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = quickDescription,
                                            onValueChange = { raw ->
                                                val formatted = FinanceCalculators.capitalizeAfterSpaces(raw)
                                                quickDescription = formatted
                                                if (!quickCategoryManual) {
                                                    val predicted = FinanceCalculators.autoCategorizeTransaction(
                                                        description = formatted,
                                                        isExpense = quickIsExpense,
                                                        pastTransactions = transactions
                                                    )
                                                    if (predicted != null) {
                                                        quickCategory = predicted
                                                        quickAutoCategorized = true
                                                    } else if (quickAutoCategorized) {
                                                        quickCategory = ""
                                                        quickAutoCategorized = false
                                                    }
                                                }
                                            },
                                            placeholder = { Text("Description / Merchant", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("quick_exp_description")
                                        )
                                        Surface(
                                            onClick = { saveQuickEntry() },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            shadowElevation = 2.dp,
                                            modifier = Modifier.size(52.dp).testTag("quick_exp_save_btn")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Save quick entry",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                        }
                                    }

                                    // Optional Extras (#Tags, Reimbursable Claim, Member, Account) tucked behind 1-tap toggle to prevent overlap
                                    AnimatedVisibility(visible = showQuickExtras) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (quickIsExpense) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    OutlinedTextField(
                                                        value = quickTags,
                                                        onValueChange = { quickTags = it },
                                                        placeholder = { Text("#Tag (e.g. #OfficeClaim)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1f).testTag("quick_exp_tags")
                                                    )
                                                    FilterChip(
                                                        selected = quickReimbursable,
                                                        onClick = {
                                                            quickReimbursable = !quickReimbursable
                                                            if (quickReimbursable && quickTags.isBlank()) {
                                                                quickTags = "#OfficeClaim"
                                                            }
                                                        },
                                                        label = { Text("Claim", style = MaterialTheme.typography.labelSmall) },
                                                        modifier = Modifier.testTag("quick_exp_reimbursable_chip")
                                                    )
                                                }
                                            }

                                            // Quick Entry Member Tag selector (Wife / Husband / Self / Custom) when viewing All
                                            if ((!isQuickAccessOnly || prefs.allowMemberSwitchInQuickExpenses) && prefs.activeFamilyMember == "All") {
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    item {
                                                        Text(
                                                            "By:",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    items(entryMemberOptions) { m ->
                                                        FilterChip(
                                                            selected = quickMember.equals(m, ignoreCase = true),
                                                            onClick = { quickMember = m },
                                                            label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                                                        )
                                                    }
                                                }
                                            }

                                            if (!isQuickAccessOnly && accounts.isNotEmpty()) {
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    items(accounts) { acc ->
                                                        FilterChip(
                                                            selected = quickAccountId == acc.id,
                                                            onClick = { quickAccountId = acc.id },
                                                            leadingIcon = { BankLogoBadge(acc.bankCode, acc.bankName, size = 18.dp, ifscCode = acc.ifscCode) },
                                                            label = { Text("${acc.bankCode} • ${acc.accountLabel}", style = MaterialTheme.typography.labelSmall) }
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
                }

                ExpenseViewTab.MONTHLY -> {
                    val cfBeforeMonth = remember(filteredTransactions, selectedMonthStart, prefs.carryForwardBalanceEnabled) {
                        if (!prefs.carryForwardBalanceEnabled) 0.0
                        else filteredTransactions.filter { it.dateMillis < selectedMonthStart }.sumOf {
                            when (it.type) {
                                "INCOME" -> it.amount
                                "EXPENSE" -> -it.amount
                                else -> 0.0
                            }
                        }
                    }
                    val monthTxs = remember(filteredTransactions, selectedMonthStart, selectedMonthEnd) {
                        filteredTransactions.filter { it.dateMillis in selectedMonthStart until selectedMonthEnd }
                    }
                    val totalInc = monthTxs.filter { it.type == "INCOME" }.sumOf { it.amount }
                    val totalExp = monthTxs.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                    val closingBal = cfBeforeMonth + totalInc - totalExp

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Month stepper (< December 2026 >)
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { stepMonth(-1) }) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                                }
                                Text(
                                    text = FinanceCalculators.formatMonthYear(selectedYear, selectedMonth + 1),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = { stepMonth(1) }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                                }
                            }
                        }

                        // Monthly Summary Card matching screenshot
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (prefs.carryForwardBalanceEnabled) {
                                        SummaryKeyValueRow("C/F (Carry Forward)", FinanceCalculators.formatInr(cfBeforeMonth, masked, true), MaterialTheme.colorScheme.primary)
                                    }
                                    SummaryKeyValueRow("Total Income (Credit)", FinanceCalculators.formatInr(totalInc, masked, true), GainGreen)
                                    SummaryKeyValueRow("Total Expense (Debit)", FinanceCalculators.formatInr(totalExp, masked, true), LossRed)
                                    HorizontalDivider()
                                    SummaryKeyValueRow(
                                        "Balance",
                                        FinanceCalculators.formatInr(closingBal, masked, true),
                                        if (closingBal >= 0) GainGreen else LossRed,
                                        bold = true
                                    )
                                }
                            }
                        }

                        // #7 Cashflow Calendar Heatmap, No-Spend Streak, Top Merchants & Category Spike Alerts
                        item {
                            MonthlyHeatmapAndInsightsCard(
                                year = selectedYear,
                                month = selectedMonth,
                                transactions = filteredTransactions,
                                masked = masked,
                                onSelectDay = { day ->
                                    selectedDay = day
                                    activeTab = ExpenseViewTab.DAILY
                                }
                            )
                        }

                        if (monthTxs.isEmpty()) {
                            item {
                                Text(
                                    "No entries recorded in ${FinanceCalculators.formatMonthYear(selectedYear, selectedMonth + 1)}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            items(monthTxs, key = { "m_${it.id}" }) { tx ->
                                DayLedgerEntryRow(
                                    tx = tx,
                                    accountName = accountLookup[tx.accountId]?.accountLabel,
                                    masked = masked,
                                    accentColor = if (tx.type == "INCOME") GainGreen else LossRed,
                                    onEdit = { editingTx = tx },
                                    onViewReceipt = { path -> viewingReceipt = path to tx.merchantOrNote },
                                    showDate = true
                                )
                            }
                        }
                    }
                }

                ExpenseViewTab.YEARLY -> {
                    val useFiscalAprMar = prefs.useFiscalYearByDefault && prefs.isFiscalYearAprMar
                    val periodStartMillis = remember(selectedYear, selectedYearStart, useFiscalAprMar) {
                        if (useFiscalAprMar) {
                            Calendar.getInstance().apply {
                                set(selectedYear, Calendar.APRIL, 1, 0, 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        } else {
                            selectedYearStart
                        }
                    }
                    val cfBeforeYear = remember(filteredTransactions, periodStartMillis, prefs.carryForwardBalanceEnabled) {
                        if (!prefs.carryForwardBalanceEnabled) 0.0
                        else filteredTransactions.filter { it.dateMillis < periodStartMillis }.sumOf {
                            when (it.type) {
                                "INCOME" -> it.amount
                                "EXPENSE" -> -it.amount
                                else -> 0.0
                            }
                        }
                    }
                    val monthLabels = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                    val orderedYearMonths: List<Pair<Int, Int>> = remember(selectedYear, useFiscalAprMar) {
                        if (useFiscalAprMar) {
                            (3..11).map { selectedYear to it } + (0..2).map { (selectedYear + 1) to it }
                        } else {
                            (0..11).map { selectedYear to it }
                        }
                    }
                    val yearlyRows = remember(filteredTransactions, orderedYearMonths, cfBeforeYear, prefs.carryForwardBalanceEnabled) {
                        var running = cfBeforeYear
                        orderedYearMonths.map { (yr, mIdx) ->
                            val list = filteredTransactions.filter {
                                val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                                c.get(Calendar.YEAR) == yr && c.get(Calendar.MONTH) == mIdx
                            }
                            val inc = list.filter { it.type == "INCOME" }.sumOf { it.amount }
                            val exp = list.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                            running = if (prefs.carryForwardBalanceEnabled) running + (inc - exp) else (inc - exp)
                            val lbl = if (useFiscalAprMar) "${monthLabels[mIdx]} '${yr % 100}" else monthLabels[mIdx]
                            YearlyMonthRow(mIdx, lbl, inc, exp, running, yr)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 92.dp)
                    ) {
                        // Year / Fiscal Year navigator (< FY 2026-27 > or < 2026 >)
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { selectedYear -= 1 }) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous year")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (useFiscalAprMar) "FY $selectedYear–${"%02d".format((selectedYear + 1) % 100)}" else selectedYear.toString(),
                                        style = MaterialTheme.typography.titleLarge.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (useFiscalAprMar) {
                                        Text(
                                            text = "April to March",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(onClick = { selectedYear += 1 }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next year")
                                }
                            }
                        }

                        // Table column header matching screenshot: Month | Income (Credit) | Expense (Debit) | Balance
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Month", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.75f))
                                Text("Income (Cr)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("Expense (Dr)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("Balance", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
                            }
                            HorizontalDivider()
                        }

                        // Highlighted C/F row at top of Yearly table
                        if (prefs.carryForwardBalanceEnabled) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("C/F", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.75f))
                                    Spacer(Modifier.weight(2f))
                                    Text(
                                        text = FinanceCalculators.formatInr(cfBeforeYear, masked, showDecimals = true),
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = if (cfBeforeYear >= 0) MaterialTheme.colorScheme.primary else LossRed,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        // Month rows
                        items(yearlyRows, key = { "${it.year}_${it.monthIndex}" }) { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedYear = row.year
                                        selectedMonth = row.monthIndex
                                        activeTab = ExpenseViewTab.MONTHLY
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(row.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.75f))
                                Text(
                                    text = if (masked) "•••" else "%.2f".format(Locale.US, row.income),
                                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                    color = if (row.income > 0) GainGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (masked) "•••" else "%.2f".format(Locale.US, row.expense),
                                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                    color = if (row.expense > 0) LossRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = FinanceCalculators.formatInr(row.runningBalance, masked, showDecimals = true),
                                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (row.runningBalance >= 0) MaterialTheme.colorScheme.onSurface else LossRed,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1.1f)
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }

                ExpenseViewTab.BUDGETS -> {
                    val memberBreakdown = remember(rawTransactions, memberSpendLimits, entryMemberOptions, selectedYear, selectedMonth, prefs.activeProfile) {
                        val profileFiltered = rawTransactions.filter {
                            prefs.activeProfile == "All" || it.profileTag.equals(prefs.activeProfile, ignoreCase = true)
                        }
                        com.example.domain.HouseholdPlanningEngine.computeMemberSpendBreakdown(
                            transactions = profileFiltered,
                            limits = memberSpendLimits,
                            familyMembers = entryMemberOptions,
                            year = selectedYear,
                            monthZeroBased = selectedMonth
                        )
                    }
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            MemberSpendLimitsCard(
                                breakdown = memberBreakdown,
                                monthLabel = FinanceCalculators.formatMonthYear(selectedYear, selectedMonth + 1),
                                masked = masked,
                                onSetMemberLimit = { member, lim -> viewModel.saveMemberSpendLimit(member, lim) }
                            )
                        }
                        MonthlyBudgetSection(
                            transactions = filteredTransactions,
                            budgets = budgets,
                            customCategories = customCategories,
                            selectedYear = selectedYear,
                            selectedMonth = selectedMonth,
                            onStepMonth = { stepMonth(it) },
                            masked = masked,
                            onSaveBudget = { cat, lim -> viewModel.saveBudget(cat, lim) },
                            onDeleteBudget = { viewModel.deleteBudget(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                ExpenseViewTab.BILLS -> {
                    RecurringBillsSection(
                        items = recurringItems,
                        accounts = accounts,
                        investments = investments,
                        policies = policies,
                        customCategories = customCategories,
                        masked = masked,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f)
                    )
                }

                ExpenseViewTab.SUBS -> {
                    SubscriptionsBurnRadarSection(
                        subscriptions = subscriptions,
                        accounts = accounts,
                        masked = masked,
                        onSaveSubscription = { viewModel.saveSubscription(it) },
                        onDeleteSubscription = { viewModel.deleteSubscription(it) },
                        onLogPayment = { sub, accId -> viewModel.logSubscriptionPayment(sub, accId) },
                        modifier = Modifier.weight(1f)
                    )
                }

                ExpenseViewTab.UTILITIES -> {
                    DailyUtilityTrackerSection(
                        services = utilityServices,
                        attendance = utilityAttendance,
                        selectedYear = selectedYear,
                        selectedMonthZeroBased = selectedMonth,
                        masked = masked,
                        onSaveService = { viewModel.saveUtilityService(it) },
                        onDeleteService = { viewModel.deleteUtilityService(it) },
                        onSetDayQuantity = { svcId, yr, mo, day, qty ->
                            viewModel.setUtilityDayQuantity(svcId, yr, mo, day, qty)
                        },
                        onFillMonthDefault = { svc, yr, mo ->
                            viewModel.fillUtilityMonthDefault(svc, yr, mo)
                        },
                        onLogBillAsExpense = { svc, label, bill ->
                            viewModel.logUtilityMonthBillAsExpense(svc, label, bill)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                ExpenseViewTab.TRIPS_SPLIT -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            TripAndSplitSection(
                                transactions = filteredTransactions,
                                accounts = accounts,
                                masked = masked,
                                defaultProfile = prefs.activeProfile.let { if (it == "All") "Personal" else it },
                                defaultMember = prefs.activeFamilyMember.let { if (it == "All") "Self" else it },
                                onAddTripExpense = { tx -> viewModel.saveTransaction(tx) },
                                onPushSplitToUdhaar = { entry -> viewModel.saveLendingEntry(entry) }
                            )
                        }
                    }
                }
            }
        }

        // Floating PDF button on Monthly & Yearly tabs (just like Day to Day Expenses screenshot!)
        if (activeTab == ExpenseViewTab.MONTHLY || activeTab == ExpenseViewTab.YEARLY) {
            FloatingActionButton(
                onClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    runCatching { exportPdfLauncher.launch("WealthManager_${activeTab.name}_$stamp.pdf") }
                        .onFailure { viewModel.showMessage("PDF picker unavailable.") }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("exp_floating_pdf_btn")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export PDF statement")
            }
        }
    }

    if (showCategorySheet) {
        CategoryPickerBottomSheet(
            isExpense = quickIsExpense,
            selectedCategory = quickCategory,
            customCategories = customCategories,
            onSelectCategory = {
                quickCategory = it
                quickCategoryManual = true
                quickAutoCategorized = false
            },
            onAddCustomCategory = { viewModel.addCustomCategory(it) },
            onDismiss = { showCategorySheet = false }
        )
    }

    if (showChartsDialog) {
        ExpenseChartsDialog(
            transactions = filteredTransactions,
            initialYear = selectedYear,
            initialMonth = selectedMonth,
            masked = masked,
            onDismiss = { showChartsDialog = false }
        )
    }

    if (editingTx != null) {
        AddEditTransactionDialog(
            existing = editingTx,
            accounts = accounts,
            pastTransactions = transactions.filter { it.dateMillis >= prefs.suggestionClearedAtMillis },
            enableSuggestions = prefs.enableAutoSuggestions,
            defaultProfile = prefs.activeProfile.takeIf { it != "All" } ?: "Personal",
            defaultMember = prefs.activeFamilyMember.takeIf { it != "All" } ?: "Self",
            viewModel = viewModel,
            onDismiss = { editingTx = null }
        )
    }

    if (showCsvImport) {
        CsvImportDialog(
            accounts = accounts,
            onImport = { uri, accId, dCol, descCol, debCol, credCol ->
                viewModel.importCsvFromUri(uri, accId, dCol, descCol, debCol, credCol)
                showCsvImport = false
            },
            onDismiss = { showCsvImport = false }
        )
    }

    if (showAddMemberDialog) {
        FamilyMembersManagerDialog(
            members = entryMemberOptions,
            transactions = rawTransactions,
            onAddMember = { cleaned ->
                viewModel.addCustomFamilyMember(cleaned)
                quickMember = cleaned
            },
            onRenameMember = { oldName, newName ->
                viewModel.renameCustomFamilyMember(oldName, newName)
                if (quickMember.equals(oldName, ignoreCase = true)) {
                    quickMember = newName
                }
            },
            onDeleteMember = { memberName ->
                viewModel.deleteCustomFamilyMember(memberName)
                if (quickMember.equals(memberName, ignoreCase = true)) {
                    quickMember = "Self"
                }
            },
            onDismiss = { showAddMemberDialog = false }
        )
    }

    viewingReceipt?.let { (path, title) ->
        AttachmentViewerDialog(imagePath = path, title = title, onDismiss = { viewingReceipt = null })
    }

    if (showManageCategoriesDialog) {
        CustomCategoriesManagerDialog(
            customConfigs = customCategoryConfigs,
            onSaveCategory = { name, color, hidden, isCustom ->
                viewModel.saveCustomCategoryConfig(name, color, hidden, isCustom)
            },
            onDeleteCategory = { viewModel.deleteCustomCategoryConfig(it) },
            onDismiss = { showManageCategoriesDialog = false }
        )
    }

    if (showFamilySyncDialog) {
        val savedPwd = remember(showFamilySyncDialog) { viewModel.getSavedBackupPassword() }
        FamilyExpenseSyncDialog(
            firebaseUser = firebaseUser,
            liveSyncViewModel = liveSyncViewModel,
            memberOptions = entryMemberOptions,
            defaultMember = prefs.deviceExpenseMemberLabel.takeIf { it.isNotBlank() && it != "All" } ?: quickMember,
            designatedFamilyEmail = prefs.familyExpenseEmail,
            savedBackupPassword = savedPwd,
            isFamilyMemberRestricted = prefs.isFamilyMemberRestrictedMode,
            onDesignateFamilyEmail = { email -> viewModel.setFamilyExpenseEmail(email) },
            onExportToUri = { uri, sender, pin ->
                viewModel.exportFamilySyncPackToUri(uri, sender, pin)
            },
            onPrepareAndShare = { sender, pin, onReady ->
                viewModel.prepareAndShareFamilySyncPack(sender, pin, onReady)
            },
            onMergeFromUri = { uri, pin ->
                viewModel.mergeFamilySyncPackFromUri(uri, pin)
            },
            onSelectLocalPhoneMember = { m ->
                quickMember = m
                viewModel.setDeviceExpenseMemberLabel(m)
            },
            onMessage = { viewModel.showMessage(it) },
            onDismiss = { showFamilySyncDialog = false }
        )
    }

    pendingQuickDuplicate?.let { (candidate, dups) ->
        DuplicateExpenseGuardDialog(
            matchingTransactions = dups,
            amount = candidate.amount,
            category = candidate.category,
            masked = masked,
            onLogAnyway = {
                viewModel.saveTransaction(candidate, isEdit = false)
                quickAmount = ""
                quickDescription = ""
                quickCategory = ""
                quickTags = ""
                quickReimbursable = false
                quickCategoryManual = false
                quickAutoCategorized = false
                pendingQuickDuplicate = null
            },
            onDismiss = { pendingQuickDuplicate = null }
        )
    }
}

private data class YearlyMonthRow(
    val monthIndex: Int,
    val label: String,
    val income: Double,
    val expense: Double,
    val runningBalance: Double,
    val year: Int = Calendar.getInstance().get(Calendar.YEAR)
)

@Composable
private fun DaySectionHeader(
    title: String,
    total: String,
    accentColor: Color,
    onAddClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    onClick = onAddClick,
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add $title",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = total,
                style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayLedgerEntryRow(
    tx: TransactionEntity,
    accountName: String?,
    masked: Boolean,
    accentColor: Color,
    onEdit: () -> Unit,
    onViewReceipt: (String) -> Unit,
    showDate: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .combinedClickable(onClick = onEdit, onLongClick = onEdit),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(
                categoryName = tx.category,
                isIncome = tx.type == "INCOME",
                size = 38.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.merchantOrNote.ifBlank { tx.category },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(tx.category)
                        if (tx.familyMember.isNotBlank()) append(" • ${tx.familyMember}")
                        if (!accountName.isNullOrBlank()) append(" • $accountName")
                        if (showDate) append(" • ${FinanceCalculators.formatDateDdMmYyyy(tx.dateMillis)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!tx.receiptPath.isNullOrBlank()) {
                    StatusPill("Receipt", MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = FinanceCalculators.formatInr(tx.amount, masked, showDecimals = true),
                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
        }
    }
}

@Composable
private fun SummaryKeyValueRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            value,
            style = (if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall).merge(TabularNumberStyle),
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

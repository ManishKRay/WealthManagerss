package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bank_accounts")
data class BankAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankCode: String, // SBI, ICICI, HDFC, AXIS, KOTAK, UNITY_SFB, SLICE_SFB, SURYODAY, SARVODAYA, GPAY, PHONEPE, PAYTM, etc.
    val bankName: String,
    val accountLabel: String,
    val last4Digits: String = "",
    val accountNumber: String = "",
    val ifscCode: String = "",
    val walletMobileNumber: String = "",
    val upiId: String = "",
    val accountType: String = "SAVINGS", // SAVINGS, CURRENT, APP_WALLET, CASH, CREDIT_CARD
    val balance: Double = 0.0,
    val creditLimit: Double = 0.0,
    val statementDay: Int = 1,
    val dueDay: Int = 15,
    // Encoded as "upto:rate;upto:rate;MAX:rate" e.g. "100000:2.5;500000:3.5;MAX:5.0"
    val interestSlabsSpec: String = "100000:2.5;500000:3.5;MAX:5.0",
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // EXPENSE, INCOME, TRANSFER
    val amount: Double,
    val category: String,
    val merchantOrNote: String,
    val dateMillis: Long,
    val accountId: Long = 0,
    val toAccountId: Long = 0,
    val receiptPath: String? = null,
    val referenceId: String = "",
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val tripName: String = "",
    val tags: String = "", // Space-separated hashtags e.g. "#OfficeClaim #Medical"
    val reimbursementStatus: String = "NONE" // NONE, PENDING, REIMBURSED
)

@Entity(tableName = "category_budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val monthlyLimit: Double,
    val profileTag: String = "Personal"
)

@Entity(tableName = "investments")
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetClass: String, // FD, RD, BOND, STOCK, MUTUAL_FUND, GOLD_SILVER, REAL_ESTATE
    val name: String,
    val bankOrInstitutionCode: String = "SBI",
    val bankOrInstitutionName: String = "State Bank of India",
    val linkedBankAccountId: Long = 0,
    val tickerOrSchemeCode: String = "",
    val investedAmount: Double = 0.0,
    val currentValue: Double = 0.0,
    val units: Double = 0.0,
    val avgBuyPrice: Double = 0.0,
    val currentUnitPrice: Double = 0.0,
    val interestRate: Double = 7.0,
    val compoundingFrequency: String = "QUARTERLY", // MONTHLY, QUARTERLY, HALF_YEARLY, YEARLY
    val startDateMillis: Long = System.currentTimeMillis(),
    val maturityDateMillis: Long = 0L,
    val monthlySipAmount: Double = 0.0,
    val monthlyRentalIncome: Double = 0.0,
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val notes: String = ""
)

@Entity(tableName = "crypto_holdings")
data class CryptoHoldingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val coinId: String, // CoinGecko ID: bitcoin, ethereum, solana, tether, binancecoin, etc.
    val symbol: String, // BTC, ETH, SOL, USDT
    val coinName: String,
    val walletName: String, // MetaMask, Trust Wallet, Ledger, Binance, CoinDCX, Custom
    val publicAddress: String = "",
    val network: String = "", // ERC20, TRC20, BEP20, POLYGON, SOLANA, ARBITRUM, BASE, OPTIMISM, AVAXC
    val destinationTag: String = "", // Optional XRP Destination Tag / Memo code
    val quantity: Double,
    val avgBuyPriceInr: Double,
    val currentPriceInr: Double = 0.0,
    val currentPriceUsd: Double = 0.0,
    val change24hPercent: Double = 0.0,
    val stakingApy: Double = 0.0,
    val lastSyncedMillis: Long = 0L,
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val nomineeName: String = "",
    val notes: String = ""
)

/**
 * Member profile inside Salary Tracker (Self + Family Members) with manual joining date.
 */
@Entity(tableName = "salary_members")
data class SalaryMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, // e.g., "Self", "Spouse", "Father", or custom name
    val relation: String = "Self", // Self, Spouse, Father, Mother, Brother, Sister, Other
    val designation: String = "",
    val joiningDateMillis: Long = 0L, // 0L means not yet set manually
    val targetEndDateMillis: Long = 0L,
    val isDefaultSelf: Boolean = false
)

@Entity(tableName = "salary_entries")
data class SalaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberName: String = "Self",
    val year: Int,
    val month: Int, // 1..12
    val creditDateMillis: Long = 0L, // Date of credit (0L = not set)
    val basicPay: Double,
    val daPercent: Double,
    val hraPercent: Double,
    val hraAmountOverride: Double = -1.0, // >= 0 overrides basicPay * hraPercent / 100
    val taAmount: Double = 0.0,
    val medicalAllowance: Double = 0.0,
    val employeeNpsPercent: Double = 10.0,
    val employerNpsPercent: Double = 14.0,
    val tdsAmount: Double = 0.0,
    val profTaxAmount: Double = 0.0,
    val gisInsAmount: Double = 0.0,
    val taxAndOtherDeductions: Double = 0.0, // Other miscellaneous deductions
    val slipImagePath: String? = null,
    val notes: String = "",
    val profileTag: String = "Personal"
)

@Entity(tableName = "da_arrears")
data class DaArrearEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberName: String = "Self",
    val eventTitle: String,
    val periodLabel: String = "", // e.g., "May 2025 - Jun 2025 (2 Months)"
    val monthsCovered: Int,
    val basicPayBasis: Double,
    val receivedDaPercent: Double,
    val announcedDaPercent: Double,
    val status: String = "PENDING", // PENDING, CREDITED
    val creditDateMillis: Long = 0L, // 0L when Pending
    val employeeNpsPercent: Double = 10.0,
    val employerNpsPercent: Double = 14.0,
    val grossArrearOverride: Double = -1.0, // >= 0 overrides computed gross (e.g., joining arrear bill)
    val employeeNpsOverride: Double = -1.0,
    val employerNpsOverride: Double = -1.0
)

/**
 * Extra & Miscellaneous Income Ledger (Honorarium, Bank Interest, Reimbursements, Bonus, etc.)
 */
@Entity(tableName = "extra_incomes")
data class ExtraIncomeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberName: String = "Self",
    val creditDateMillis: Long = System.currentTimeMillis(),
    val amount: Double,
    val category: String = "Honorarium", // Honorarium, Bank Interest, Reimbursement, Bonus, Dividend, Other
    val description: String = "", // For What (Description)
    val paymentModeOrBank: String = "", // Payment Mode / Bank Account
    val isTaxable: Boolean = true, // true = Taxable, false = Exempt
    val notes: String = ""
)

@Entity(tableName = "insurance_policies")
data class InsurancePolicyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val policyType: String, // HEALTH, TERM_LIFE, VEHICLE, GENERAL
    val insurerName: String,
    val planName: String,
    val policyNumber: String,
    val sumAssured: Double,
    val premiumAmount: Double,
    val premiumFrequency: String = "ANNUAL", // ANNUAL, HALF_YEARLY, QUARTERLY, MONTHLY
    val nextRenewalMillis: Long,
    val coveredMember: String = "Self",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val nomineeSharePercent: Int = 100,
    val policyImagePath: String? = null,
    val notes: String = "",
    val profileTag: String = "Personal"
)

@Entity(tableName = "lending_entries")
data class LendingEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personName: String,
    val type: String, // LENT, BORROWED
    val principalAmount: Double,
    val repaidAmount: Double = 0.0,
    val interestRate: Double = 0.0,
    val isRupeesPer100Mode: Boolean = false,
    val startDateMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long = 0L,
    val notes: String = ""
)

/**
 * Recurring Bills, EMIs, and SIP Auto-Reminders.
 */
@Entity(tableName = "recurring_items")
data class RecurringItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: String = "EXPENSE", // EXPENSE, EMI, SIP, INCOME
    val amount: Double,
    val category: String = "Bills & Utilities",
    val dayOfMonth: Int = 5, // 1..31
    val accountId: Long = 0L,
    val isActive: Boolean = true,
    val lastLoggedMonthKey: String = "", // "yyyy-MM"
    val profileTag: String = "Personal",
    val notes: String = ""
)

/**
 * Active Loans & Liabilities (Home, Car, Personal, Education, Gold, Business).
 */
@Entity(tableName = "loans")
data class LoanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanType: String = "HOME", // HOME, CAR, PERSONAL, EDUCATION, GOLD, BUSINESS, OTHER
    val lenderName: String,
    val loanTitle: String = "",
    val accountNumber: String = "",
    val originalPrincipal: Double,
    val outstandingPrincipal: Double,
    val interestRate: Double = 8.5,
    val emiAmount: Double = 0.0,
    val tenureMonths: Int = 120,
    val paidInstallments: Int = 0,
    val startDateMillis: Long = System.currentTimeMillis(),
    val emiDueDay: Int = 5,
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val notes: String = ""
)

/**
 * Financial Goals Tracker (Emergency Fund, House, Education, Retirement, Travel, Car, Custom).
 */
@Entity(tableName = "financial_goals")
data class FinancialGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String = "EMERGENCY", // EMERGENCY, HOME, EDUCATION, RETIREMENT, CAR, TRAVEL, WEDDING, CUSTOM
    val targetAmount: Double,
    val savedAmount: Double = 0.0,
    val monthlyContribution: Double = 0.0,
    val targetDateMillis: Long = 0L,
    val linkedAssetBucket: String = "MANUAL", // MANUAL, CASH_BANKS, FD_RD_PF, EQUITY_MF, GOLD_SGB
    val priority: String = "HIGH", // HIGH, MEDIUM, LOW
    val profileTag: String = "Personal",
    val familyMember: String = "Self",
    val notes: String = ""
)

/**
 * Monthly Net Worth History Snapshot for tracking Assets, Liabilities & Net Worth growth over time.
 */
@Entity(tableName = "net_worth_snapshots")
data class NetWorthSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthKey: String, // "yyyy-MM" e.g. "2026-12"
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val netWorth: Double = 0.0,
    val banksTotal: Double = 0.0,
    val investmentsTotal: Double = 0.0,
    val cryptoTotal: Double = 0.0,
    val profileTag: String = "Personal"
)

/**
 * Recurring Subscriptions & Auto-Debit Burn Tracker (OTT, Broadband, Gym, SaaS, etc.).
 */
@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String = "OTT & Streaming",
    val amount: Double,
    val billingCycle: String = "MONTHLY", // MONTHLY, QUARTERLY, YEARLY
    val nextBillingMillis: Long = System.currentTimeMillis(),
    val paymentMethod: String = "",
    val isActive: Boolean = true,
    val notes: String = ""
)

/**
 * Realized Capital Gains (STCG / LTCG) & Dividend Income Log for Indian Tax Planning.
 */
@Entity(tableName = "capital_gains_dividends")
data class CapitalGainDividendEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryType: String = "CAPITAL_GAIN", // CAPITAL_GAIN, DIVIDEND
    val assetName: String,
    val assetClass: String = "EQUITY_MF", // EQUITY_MF, STOCK, DEBT_GOLD, CRYPTO
    val buyDateMillis: Long = 0L,
    val sellOrPayDateMillis: Long = System.currentTimeMillis(),
    val buyValue: Double = 0.0,
    val sellOrDividendValue: Double = 0.0,
    val financialYear: String = "", // e.g. "FY 2026-27"
    val notes: String = ""
)

/**
 * Vehicle & Home Maintenance Log (Fuel mileage, Servicing, PUC, Society Maintenance, Property Tax).
 */
@Entity(tableName = "maintenance_logs")
data class MaintenanceLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetCategory: String = "VEHICLE", // VEHICLE, HOME
    val assetName: String,
    val serviceType: String = "FUEL", // FUEL, SERVICE, PUC_INSURANCE, FASTAG, SOCIETY_MAINT, PROPERTY_TAX, REPAIR
    val dateMillis: Long = System.currentTimeMillis(),
    val amount: Double = 0.0,
    val odometerKm: Double = 0.0,
    val fuelLiters: Double = 0.0,
    val nextDueDateMillis: Long = 0L,
    val notes: String = ""
)

/**
 * Document, Warranty & Masked ID Reference Vault.
 */
@Entity(tableName = "document_vault")
data class DocumentVaultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val docType: String = "WARRANTY", // WARRANTY, INVOICE, ID_REF, PROPERTY, OTHER
    val title: String,
    val issuerOrBrand: String = "",
    val referenceNumber: String = "", // Displayed masked (last 4 visible) unless revealed
    val purchaseDateMillis: Long = System.currentTimeMillis(),
    val expiryDateMillis: Long = 0L,
    val attachmentPath: String? = null,
    val notes: String = ""
)

/**
 * Daily Utility Service (Milk, Maid, Tiffin, Newspaper, Water Can, Car Wash, etc.).
 */
@Entity(tableName = "utility_services")
data class UtilityServiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val serviceType: String = "PER_UNIT", // PER_UNIT (Milk/Tiffin/Paper) or MONTHLY_FIXED (Maid/Driver)
    val unitLabel: String = "L", // L, Day, Tiffin, Can, Paper
    val ratePerUnit: Double = 60.0,
    val monthlyRate: Double = 0.0,
    val defaultDailyQty: Double = 1.0,
    val isActive: Boolean = true,
    val notes: String = ""
)

/**
 * Per-day attendance / delivery quantity entry for a Utility Service.
 */
@Entity(tableName = "utility_attendance")
data class UtilityAttendanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serviceId: Long,
    val dateKey: String, // yyyy-MM-dd
    val monthKey: String, // yyyy-MM
    val quantity: Double = 1.0, // 0.0 = absent/skipped, >0 = delivered/present quantity
    val note: String = ""
)

/**
 * Annual Sinking-Fund Savings Bucket (Diwali, School Fees, Car Insurance, Property Tax, Vacation).
 */
@Entity(tableName = "sinking_funds")
data class SinkingFundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String = "FESTIVAL", // FESTIVAL, EDUCATION, INSURANCE, TRAVEL, TAX, HOME, OTHER
    val targetAmount: Double = 0.0,
    val savedAmount: Double = 0.0,
    val targetMonthYear: String = "", // yyyy-MM
    val notes: String = ""
)

/**
 * Monthly Spend Limit per Family Member (Wife, Husband, Self, Father, Mother, Custom).
 */
@Entity(tableName = "member_spend_limits")
data class MemberSpendLimitEntity(
    @PrimaryKey val memberName: String,
    val monthlyLimit: Double = 0.0
)

/**
 * Custom & Hidden Expense Categories Manager.
 */
@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val name: String,
    val colorArgb: Long = 0xFF0EA5E9L,
    val isHidden: Boolean = false,
    val isCustom: Boolean = true,
    val sortOrder: Int = 100
)

/**
 * Bank Locker Registry in Wealth (Locker #, Size, Annual Rent, Security FD, Holders, Nominee, Contents, Visits).
 */
@Entity(tableName = "bank_lockers")
data class BankLockerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankName: String,
    val branchName: String = "",
    val lockerNumber: String,
    val lockerSize: String = "MEDIUM", // SMALL, MEDIUM, LARGE, EXTRA_LARGE
    val annualRent: Double = 0.0,
    val nextRentDueMillis: Long = 0L,
    val securityDepositFd: Double = 0.0,
    val keyNumber: String = "",
    val holders: String = "Self",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val contentsSummary: String = "",
    val lastVisitedMillis: Long = 0L,
    val attachmentPath: String? = null,
    val notes: String = ""
)

/**
 * Real Estate & Property Registry in Wealth (Flat, House, Plot/Land, Commercial, Agricultural, Ancestral).
 */
@Entity(tableName = "properties")
data class PropertyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val propertyType: String = "RESIDENTIAL_FLAT", // RESIDENTIAL_FLAT, INDEPENDENT_HOUSE, PLOT_LAND, COMMERCIAL, AGRICULTURAL, ANCESTRAL
    val ownershipStatus: String = "SELF_OCCUPIED", // SELF_OCCUPIED, RENTED_OUT, VACANT, UNDER_CONSTRUCTION
    val locationAddress: String = "",
    val areaValue: Double = 0.0,
    val areaUnit: String = "Sq.Ft", // Sq.Ft, Sq.Yd, Sq.M, Acre, Bigha, Guntha
    val purchasePrice: Double = 0.0,
    val currentMarketValue: Double = 0.0,
    val purchaseDateMillis: Long = 0L,
    val monthlyRentIncome: Double = 0.0,
    val tenantName: String = "",
    val securityDepositHeld: Double = 0.0,
    val monthlyMaintenance: Double = 0.0,
    val annualPropertyTax: Double = 0.0,
    val nextTaxDueMillis: Long = 0L,
    val registryNumber: String = "",
    val owners: String = "Self",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val attachmentPath: String? = null,
    val notes: String = ""
)


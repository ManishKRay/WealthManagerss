package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BankAccountEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        InvestmentEntity::class,
        CryptoHoldingEntity::class,
        SalaryMemberEntity::class,
        SalaryEntryEntity::class,
        DaArrearEntity::class,
        ExtraIncomeEntity::class,
        InsurancePolicyEntity::class,
        LendingEntryEntity::class,
        RecurringItemEntity::class,
        LoanEntity::class,
        FinancialGoalEntity::class,
        NetWorthSnapshotEntity::class,
        SubscriptionEntity::class,
        CapitalGainDividendEntity::class,
        MaintenanceLogEntity::class,
        DocumentVaultEntity::class,
        UtilityServiceEntity::class,
        UtilityAttendanceEntity::class,
        SinkingFundEntity::class,
        MemberSpendLimitEntity::class,
        CustomCategoryEntity::class,
        BankLockerEntity::class,
        PropertyEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bankAccountDao(): BankAccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun investmentDao(): InvestmentDao
    abstract fun cryptoDao(): CryptoDao
    abstract fun salaryMemberDao(): SalaryMemberDao
    abstract fun salaryDao(): SalaryDao
    abstract fun daArrearDao(): DaArrearDao
    abstract fun extraIncomeDao(): ExtraIncomeDao
    abstract fun insuranceDao(): InsuranceDao
    abstract fun lendingDao(): LendingDao
    abstract fun recurringItemDao(): RecurringItemDao
    abstract fun loanDao(): LoanDao
    abstract fun financialGoalDao(): FinancialGoalDao
    abstract fun netWorthSnapshotDao(): NetWorthSnapshotDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun capitalGainDividendDao(): CapitalGainDividendDao
    abstract fun maintenanceLogDao(): MaintenanceLogDao
    abstract fun documentVaultDao(): DocumentVaultDao
    abstract fun utilityServiceDao(): UtilityServiceDao
    abstract fun utilityAttendanceDao(): UtilityAttendanceDao
    abstract fun sinkingFundDao(): SinkingFundDao
    abstract fun memberSpendLimitDao(): MemberSpendLimitDao
    abstract fun customCategoryDao(): CustomCategoryDao
    abstract fun bankLockerDao(): BankLockerDao
    abstract fun propertyDao(): PropertyDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS salary_members (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        relation TEXT NOT NULL DEFAULT 'Self',
                        designation TEXT NOT NULL DEFAULT '',
                        joiningDateMillis INTEGER NOT NULL DEFAULT 0,
                        targetEndDateMillis INTEGER NOT NULL DEFAULT 0,
                        isDefaultSelf INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS extra_incomes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        memberName TEXT NOT NULL DEFAULT 'Self',
                        creditDateMillis INTEGER NOT NULL DEFAULT 0,
                        amount REAL NOT NULL DEFAULT 0.0,
                        category TEXT NOT NULL DEFAULT 'Honorarium',
                        description TEXT NOT NULL DEFAULT '',
                        paymentModeOrBank TEXT NOT NULL DEFAULT '',
                        isTaxable INTEGER NOT NULL DEFAULT 1,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recurring_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        type TEXT NOT NULL DEFAULT 'EXPENSE',
                        amount REAL NOT NULL DEFAULT 0.0,
                        category TEXT NOT NULL DEFAULT 'Bills & Utilities',
                        dayOfMonth INTEGER NOT NULL DEFAULT 5,
                        accountId INTEGER NOT NULL DEFAULT 0,
                        isActive INTEGER NOT NULL DEFAULT 1,
                        lastLoggedMonthKey TEXT NOT NULL DEFAULT '',
                        profileTag TEXT NOT NULL DEFAULT 'Personal',
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                // Upgrade salary_entries columns safely
                db.execSQL("ALTER TABLE salary_entries ADD COLUMN memberName TEXT NOT NULL DEFAULT 'Self'")
                db.execSQL("ALTER TABLE salary_entries ADD COLUMN creditDateMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE salary_entries ADD COLUMN hraAmountOverride REAL NOT NULL DEFAULT -1.0")
                db.execSQL("ALTER TABLE salary_entries ADD COLUMN tdsAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE salary_entries ADD COLUMN profTaxAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE salary_entries ADD COLUMN gisInsAmount REAL NOT NULL DEFAULT 0.0")

                // Upgrade da_arrears columns safely
                db.execSQL("ALTER TABLE da_arrears ADD COLUMN memberName TEXT NOT NULL DEFAULT 'Self'")
                db.execSQL("ALTER TABLE da_arrears ADD COLUMN periodLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE da_arrears ADD COLUMN grossArrearOverride REAL NOT NULL DEFAULT -1.0")
                db.execSQL("ALTER TABLE da_arrears ADD COLUMN employeeNpsOverride REAL NOT NULL DEFAULT -1.0")
                db.execSQL("ALTER TABLE da_arrears ADD COLUMN employerNpsOverride REAL NOT NULL DEFAULT -1.0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bank_accounts ADD COLUMN accountNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bank_accounts ADD COLUMN ifscCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bank_accounts ADD COLUMN walletMobileNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bank_accounts ADD COLUMN upiId TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE crypto_holdings ADD COLUMN network TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE crypto_holdings ADD COLUMN destinationTag TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE crypto_holdings ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS loans (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        loanType TEXT NOT NULL DEFAULT 'HOME',
                        lenderName TEXT NOT NULL,
                        loanTitle TEXT NOT NULL DEFAULT '',
                        accountNumber TEXT NOT NULL DEFAULT '',
                        originalPrincipal REAL NOT NULL DEFAULT 0.0,
                        outstandingPrincipal REAL NOT NULL DEFAULT 0.0,
                        interestRate REAL NOT NULL DEFAULT 8.5,
                        emiAmount REAL NOT NULL DEFAULT 0.0,
                        tenureMonths INTEGER NOT NULL DEFAULT 120,
                        paidInstallments INTEGER NOT NULL DEFAULT 0,
                        startDateMillis INTEGER NOT NULL DEFAULT 0,
                        emiDueDay INTEGER NOT NULL DEFAULT 5,
                        profileTag TEXT NOT NULL DEFAULT 'Personal',
                        familyMember TEXT NOT NULL DEFAULT 'Self',
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS financial_goals (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        category TEXT NOT NULL DEFAULT 'EMERGENCY',
                        targetAmount REAL NOT NULL DEFAULT 0.0,
                        savedAmount REAL NOT NULL DEFAULT 0.0,
                        monthlyContribution REAL NOT NULL DEFAULT 0.0,
                        targetDateMillis INTEGER NOT NULL DEFAULT 0,
                        linkedAssetBucket TEXT NOT NULL DEFAULT 'MANUAL',
                        priority TEXT NOT NULL DEFAULT 'HIGH',
                        profileTag TEXT NOT NULL DEFAULT 'Personal',
                        familyMember TEXT NOT NULL DEFAULT 'Self',
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS net_worth_snapshots (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        monthKey TEXT NOT NULL,
                        recordedAtMillis INTEGER NOT NULL DEFAULT 0,
                        totalAssets REAL NOT NULL DEFAULT 0.0,
                        totalLiabilities REAL NOT NULL DEFAULT 0.0,
                        netWorth REAL NOT NULL DEFAULT 0.0,
                        banksTotal REAL NOT NULL DEFAULT 0.0,
                        investmentsTotal REAL NOT NULL DEFAULT 0.0,
                        cryptoTotal REAL NOT NULL DEFAULT 0.0,
                        profileTag TEXT NOT NULL DEFAULT 'Personal'
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS subscriptions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        category TEXT NOT NULL DEFAULT 'OTT & Streaming',
                        amount REAL NOT NULL DEFAULT 0.0,
                        billingCycle TEXT NOT NULL DEFAULT 'MONTHLY',
                        nextBillingMillis INTEGER NOT NULL DEFAULT 0,
                        paymentMethod TEXT NOT NULL DEFAULT '',
                        isActive INTEGER NOT NULL DEFAULT 1,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS capital_gains_dividends (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        entryType TEXT NOT NULL DEFAULT 'CAPITAL_GAIN',
                        assetName TEXT NOT NULL,
                        assetClass TEXT NOT NULL DEFAULT 'EQUITY_MF',
                        buyDateMillis INTEGER NOT NULL DEFAULT 0,
                        sellOrPayDateMillis INTEGER NOT NULL DEFAULT 0,
                        buyValue REAL NOT NULL DEFAULT 0.0,
                        sellOrDividendValue REAL NOT NULL DEFAULT 0.0,
                        financialYear TEXT NOT NULL DEFAULT '',
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS maintenance_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        assetCategory TEXT NOT NULL DEFAULT 'VEHICLE',
                        assetName TEXT NOT NULL,
                        serviceType TEXT NOT NULL DEFAULT 'FUEL',
                        dateMillis INTEGER NOT NULL DEFAULT 0,
                        amount REAL NOT NULL DEFAULT 0.0,
                        odometerKm REAL NOT NULL DEFAULT 0.0,
                        fuelLiters REAL NOT NULL DEFAULT 0.0,
                        nextDueDateMillis INTEGER NOT NULL DEFAULT 0,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS document_vault (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        docType TEXT NOT NULL DEFAULT 'WARRANTY',
                        title TEXT NOT NULL,
                        issuerOrBrand TEXT NOT NULL DEFAULT '',
                        referenceNumber TEXT NOT NULL DEFAULT '',
                        purchaseDateMillis INTEGER NOT NULL DEFAULT 0,
                        expiryDateMillis INTEGER NOT NULL DEFAULT 0,
                        attachmentPath TEXT,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN reimbursementStatus TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS utility_services (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        serviceType TEXT NOT NULL DEFAULT 'PER_UNIT',
                        unitLabel TEXT NOT NULL DEFAULT 'L',
                        ratePerUnit REAL NOT NULL DEFAULT 60.0,
                        monthlyRate REAL NOT NULL DEFAULT 0.0,
                        defaultDailyQty REAL NOT NULL DEFAULT 1.0,
                        isActive INTEGER NOT NULL DEFAULT 1,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS utility_attendance (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        serviceId INTEGER NOT NULL DEFAULT 0,
                        dateKey TEXT NOT NULL,
                        monthKey TEXT NOT NULL,
                        quantity REAL NOT NULL DEFAULT 1.0,
                        note TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sinking_funds (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        category TEXT NOT NULL DEFAULT 'FESTIVAL',
                        targetAmount REAL NOT NULL DEFAULT 0.0,
                        savedAmount REAL NOT NULL DEFAULT 0.0,
                        targetMonthYear TEXT NOT NULL DEFAULT '',
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS member_spend_limits (
                        memberName TEXT PRIMARY KEY NOT NULL,
                        monthlyLimit REAL NOT NULL DEFAULT 0.0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_categories (
                        name TEXT PRIMARY KEY NOT NULL,
                        colorArgb INTEGER NOT NULL DEFAULT 4279149961,
                        isHidden INTEGER NOT NULL DEFAULT 0,
                        isCustom INTEGER NOT NULL DEFAULT 1,
                        sortOrder INTEGER NOT NULL DEFAULT 100
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bank_lockers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        bankName TEXT NOT NULL,
                        branchName TEXT NOT NULL DEFAULT '',
                        lockerNumber TEXT NOT NULL,
                        lockerSize TEXT NOT NULL DEFAULT 'MEDIUM',
                        annualRent REAL NOT NULL DEFAULT 0.0,
                        nextRentDueMillis INTEGER NOT NULL DEFAULT 0,
                        securityDepositFd REAL NOT NULL DEFAULT 0.0,
                        keyNumber TEXT NOT NULL DEFAULT '',
                        holders TEXT NOT NULL DEFAULT 'Self',
                        nomineeName TEXT NOT NULL DEFAULT '',
                        nomineeRelation TEXT NOT NULL DEFAULT '',
                        contentsSummary TEXT NOT NULL DEFAULT '',
                        lastVisitedMillis INTEGER NOT NULL DEFAULT 0,
                        attachmentPath TEXT,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS properties (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        propertyType TEXT NOT NULL DEFAULT 'RESIDENTIAL_FLAT',
                        ownershipStatus TEXT NOT NULL DEFAULT 'SELF_OCCUPIED',
                        locationAddress TEXT NOT NULL DEFAULT '',
                        areaValue REAL NOT NULL DEFAULT 0.0,
                        areaUnit TEXT NOT NULL DEFAULT 'Sq.Ft',
                        purchasePrice REAL NOT NULL DEFAULT 0.0,
                        currentMarketValue REAL NOT NULL DEFAULT 0.0,
                        purchaseDateMillis INTEGER NOT NULL DEFAULT 0,
                        monthlyRentIncome REAL NOT NULL DEFAULT 0.0,
                        tenantName TEXT NOT NULL DEFAULT '',
                        securityDepositHeld REAL NOT NULL DEFAULT 0.0,
                        monthlyMaintenance REAL NOT NULL DEFAULT 0.0,
                        annualPropertyTax REAL NOT NULL DEFAULT 0.0,
                        nextTaxDueMillis INTEGER NOT NULL DEFAULT 0,
                        registryNumber TEXT NOT NULL DEFAULT '',
                        owners TEXT NOT NULL DEFAULT 'Self',
                        nomineeName TEXT NOT NULL DEFAULT '',
                        nomineeRelation TEXT NOT NULL DEFAULT '',
                        attachmentPath TEXT,
                        notes TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dhanvault.db"
                ).addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                    MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

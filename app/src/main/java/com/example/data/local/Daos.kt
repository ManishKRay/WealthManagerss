package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {
    @Query("SELECT * FROM bank_accounts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts")
    suspend fun getAllOnce(): List<BankAccountEntity>

    @Query("SELECT * FROM bank_accounts WHERE id = :id")
    suspend fun getById(id: Long): BankAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: BankAccountEntity): Long

    @Query("UPDATE bank_accounts SET balance = balance + :delta WHERE id = :id")
    suspend fun adjustBalance(id: Long, delta: Double)

    @Query("UPDATE bank_accounts SET familyMember = :newName WHERE LOWER(familyMember) = LOWER(:oldName)")
    suspend fun renameFamilyMember(oldName: String, newName: String)

    @Query("DELETE FROM bank_accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bank_accounts")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<TransactionEntity>)

    @Query("SELECT * FROM transactions WHERE LOWER(familyMember) = LOWER(:memberName)")
    suspend fun getByFamilyMember(memberName: String): List<TransactionEntity>

    @Query("UPDATE transactions SET familyMember = :newName WHERE LOWER(familyMember) = LOWER(:oldName)")
    suspend fun renameFamilyMember(oldName: String, newName: String): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM category_budgets ORDER BY category ASC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM category_budgets")
    suspend fun getAllOnce(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity): Long

    @Query("DELETE FROM category_budgets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM category_budgets")
    suspend fun deleteAll()
}

@Dao
interface InvestmentDao {
    @Query("SELECT * FROM investments ORDER BY id DESC")
    fun observeAll(): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments")
    suspend fun getAllOnce(): List<InvestmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(investment: InvestmentEntity): Long

    @Update
    suspend fun update(investment: InvestmentEntity)

    @Query("UPDATE investments SET familyMember = :newName WHERE LOWER(familyMember) = LOWER(:oldName)")
    suspend fun renameFamilyMember(oldName: String, newName: String)

    @Query("DELETE FROM investments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM investments")
    suspend fun deleteAll()
}

@Dao
interface CryptoDao {
    @Query("SELECT * FROM crypto_holdings ORDER BY id DESC")
    fun observeAll(): Flow<List<CryptoHoldingEntity>>

    @Query("SELECT * FROM crypto_holdings")
    suspend fun getAllOnce(): List<CryptoHoldingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(holding: CryptoHoldingEntity): Long

    @Update
    suspend fun update(holding: CryptoHoldingEntity)

    @Query("UPDATE crypto_holdings SET familyMember = :newName WHERE LOWER(familyMember) = LOWER(:oldName)")
    suspend fun renameFamilyMember(oldName: String, newName: String)

    @Query("DELETE FROM crypto_holdings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM crypto_holdings")
    suspend fun deleteAll()
}

@Dao
interface SalaryMemberDao {
    @Query("SELECT * FROM salary_members ORDER BY isDefaultSelf DESC, id ASC")
    fun observeAll(): Flow<List<SalaryMemberEntity>>

    @Query("SELECT * FROM salary_members ORDER BY isDefaultSelf DESC, id ASC")
    suspend fun getAllOnce(): List<SalaryMemberEntity>

    @Query("SELECT * FROM salary_members WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): SalaryMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: SalaryMemberEntity): Long

    @Query("DELETE FROM salary_members WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM salary_members")
    suspend fun deleteAll()
}

@Dao
interface SalaryDao {
    @Query("SELECT * FROM salary_entries ORDER BY year DESC, month DESC")
    fun observeAll(): Flow<List<SalaryEntryEntity>>

    @Query("SELECT * FROM salary_entries ORDER BY year ASC, month ASC")
    suspend fun getAllOnce(): List<SalaryEntryEntity>

    @Query("SELECT * FROM salary_entries WHERE memberName = :memberName ORDER BY year ASC, month ASC")
    suspend fun getByMemberOnce(memberName: String): List<SalaryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SalaryEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<SalaryEntryEntity>)

    @Query("UPDATE salary_entries SET daPercent = :daPercent WHERE memberName = :memberName AND ((year > :fromYear) OR (year = :fromYear AND month >= :fromMonth))")
    suspend fun bulkUpdateDaFrom(memberName: String, fromYear: Int, fromMonth: Int, daPercent: Double)

    @Query("UPDATE salary_entries SET hraPercent = :hraPercent, hraAmountOverride = -1.0 WHERE memberName = :memberName AND ((year > :fromYear) OR (year = :fromYear AND month >= :fromMonth))")
    suspend fun bulkUpdateHraFrom(memberName: String, fromYear: Int, fromMonth: Int, hraPercent: Double)

    @Query("UPDATE salary_entries SET memberName = :newName WHERE memberName = :oldName")
    suspend fun renameMember(oldName: String, newName: String)

    @Query("DELETE FROM salary_entries WHERE memberName = :memberName")
    suspend fun deleteByMember(memberName: String)

    @Query("DELETE FROM salary_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM salary_entries")
    suspend fun deleteAll()
}

@Dao
interface DaArrearDao {
    @Query("SELECT * FROM da_arrears ORDER BY creditDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<DaArrearEntity>>

    @Query("SELECT * FROM da_arrears ORDER BY id ASC")
    suspend fun getAllOnce(): List<DaArrearEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(arrear: DaArrearEntity): Long

    @Query("UPDATE da_arrears SET memberName = :newName WHERE memberName = :oldName")
    suspend fun renameMember(oldName: String, newName: String)

    @Query("DELETE FROM da_arrears WHERE memberName = :memberName")
    suspend fun deleteByMember(memberName: String)

    @Query("DELETE FROM da_arrears WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM da_arrears")
    suspend fun deleteAll()
}

@Dao
interface ExtraIncomeDao {
    @Query("SELECT * FROM extra_incomes ORDER BY creditDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<ExtraIncomeEntity>>

    @Query("SELECT * FROM extra_incomes ORDER BY creditDateMillis ASC, id ASC")
    suspend fun getAllOnce(): List<ExtraIncomeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ExtraIncomeEntity): Long

    @Query("UPDATE extra_incomes SET memberName = :newName WHERE memberName = :oldName")
    suspend fun renameMember(oldName: String, newName: String)

    @Query("DELETE FROM extra_incomes WHERE memberName = :memberName")
    suspend fun deleteByMember(memberName: String)

    @Query("DELETE FROM extra_incomes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM extra_incomes")
    suspend fun deleteAll()
}

@Dao
interface InsuranceDao {
    @Query("SELECT * FROM insurance_policies ORDER BY nextRenewalMillis ASC")
    fun observeAll(): Flow<List<InsurancePolicyEntity>>

    @Query("SELECT * FROM insurance_policies")
    suspend fun getAllOnce(): List<InsurancePolicyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(policy: InsurancePolicyEntity): Long

    @Query("UPDATE insurance_policies SET coveredMember = :newName WHERE LOWER(coveredMember) = LOWER(:oldName)")
    suspend fun renameCoveredMember(oldName: String, newName: String)

    @Query("DELETE FROM insurance_policies WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM insurance_policies")
    suspend fun deleteAll()
}

@Dao
interface LendingDao {
    @Query("SELECT * FROM lending_entries ORDER BY startDateMillis DESC")
    fun observeAll(): Flow<List<LendingEntryEntity>>

    @Query("SELECT * FROM lending_entries")
    suspend fun getAllOnce(): List<LendingEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LendingEntryEntity): Long

    @Query("DELETE FROM lending_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM lending_entries")
    suspend fun deleteAll()
}

@Dao
interface RecurringItemDao {
    @Query("SELECT * FROM recurring_items ORDER BY dayOfMonth ASC, id ASC")
    fun observeAll(): Flow<List<RecurringItemEntity>>

    @Query("SELECT * FROM recurring_items ORDER BY dayOfMonth ASC, id ASC")
    suspend fun getAllOnce(): List<RecurringItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecurringItemEntity): Long

    @Query("DELETE FROM recurring_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recurring_items")
    suspend fun deleteAll()
}

@Dao
interface LoanDao {
    @Query("SELECT * FROM loans ORDER BY outstandingPrincipal DESC, id DESC")
    fun observeAll(): Flow<List<LoanEntity>>

    @Query("SELECT * FROM loans")
    suspend fun getAllOnce(): List<LoanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(loan: LoanEntity): Long

    @Query("UPDATE loans SET familyMember = :newName WHERE LOWER(familyMember) = LOWER(:oldName)")
    suspend fun renameFamilyMember(oldName: String, newName: String)

    @Query("DELETE FROM loans WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM loans")
    suspend fun deleteAll()
}

@Dao
interface FinancialGoalDao {
    @Query("SELECT * FROM financial_goals ORDER BY targetDateMillis ASC, id DESC")
    fun observeAll(): Flow<List<FinancialGoalEntity>>

    @Query("SELECT * FROM financial_goals")
    suspend fun getAllOnce(): List<FinancialGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: FinancialGoalEntity): Long

    @Query("UPDATE financial_goals SET familyMember = :newName WHERE LOWER(familyMember) = LOWER(:oldName)")
    suspend fun renameFamilyMember(oldName: String, newName: String)

    @Query("DELETE FROM financial_goals WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM financial_goals")
    suspend fun deleteAll()
}

@Dao
interface NetWorthSnapshotDao {
    @Query("SELECT * FROM net_worth_snapshots ORDER BY monthKey ASC")
    fun observeAll(): Flow<List<NetWorthSnapshotEntity>>

    @Query("SELECT * FROM net_worth_snapshots ORDER BY monthKey ASC")
    suspend fun getAllOnce(): List<NetWorthSnapshotEntity>

    @Query("SELECT * FROM net_worth_snapshots WHERE monthKey = :monthKey AND profileTag = :profileTag LIMIT 1")
    suspend fun getByMonthAndProfile(monthKey: String, profileTag: String): NetWorthSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: NetWorthSnapshotEntity): Long

    @Query("DELETE FROM net_worth_snapshots WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM net_worth_snapshots")
    suspend fun deleteAll()
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY isActive DESC, nextBillingMillis ASC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions")
    suspend fun getAllOnce(): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SubscriptionEntity): Long

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM subscriptions")
    suspend fun deleteAll()
}

@Dao
interface CapitalGainDividendDao {
    @Query("SELECT * FROM capital_gains_dividends ORDER BY sellOrPayDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<CapitalGainDividendEntity>>

    @Query("SELECT * FROM capital_gains_dividends")
    suspend fun getAllOnce(): List<CapitalGainDividendEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CapitalGainDividendEntity): Long

    @Query("DELETE FROM capital_gains_dividends WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM capital_gains_dividends")
    suspend fun deleteAll()
}

@Dao
interface MaintenanceLogDao {
    @Query("SELECT * FROM maintenance_logs ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<MaintenanceLogEntity>>

    @Query("SELECT * FROM maintenance_logs")
    suspend fun getAllOnce(): List<MaintenanceLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MaintenanceLogEntity): Long

    @Query("DELETE FROM maintenance_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM maintenance_logs")
    suspend fun deleteAll()
}

@Dao
interface DocumentVaultDao {
    @Query("SELECT * FROM document_vault ORDER BY CASE WHEN expiryDateMillis > 0 THEN expiryDateMillis ELSE 9999999999999 END ASC, id DESC")
    fun observeAll(): Flow<List<DocumentVaultEntity>>

    @Query("SELECT * FROM document_vault")
    suspend fun getAllOnce(): List<DocumentVaultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DocumentVaultEntity): Long

    @Query("DELETE FROM document_vault WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM document_vault")
    suspend fun deleteAll()
}

@Dao
interface UtilityServiceDao {
    @Query("SELECT * FROM utility_services ORDER BY isActive DESC, name ASC")
    fun observeAll(): Flow<List<UtilityServiceEntity>>

    @Query("SELECT * FROM utility_services")
    suspend fun getAllOnce(): List<UtilityServiceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: UtilityServiceEntity): Long

    @Query("DELETE FROM utility_services WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM utility_services")
    suspend fun deleteAll()
}

@Dao
interface UtilityAttendanceDao {
    @Query("SELECT * FROM utility_attendance ORDER BY dateKey DESC")
    fun observeAll(): Flow<List<UtilityAttendanceEntity>>

    @Query("SELECT * FROM utility_attendance")
    suspend fun getAllOnce(): List<UtilityAttendanceEntity>

    @Query("SELECT * FROM utility_attendance WHERE serviceId = :serviceId AND dateKey = :dateKey LIMIT 1")
    suspend fun findEntry(serviceId: Long, dateKey: String): UtilityAttendanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: UtilityAttendanceEntity): Long

    @Query("DELETE FROM utility_attendance WHERE serviceId = :serviceId")
    suspend fun deleteForService(serviceId: Long)

    @Query("DELETE FROM utility_attendance WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM utility_attendance")
    suspend fun deleteAll()
}

@Dao
interface SinkingFundDao {
    @Query("SELECT * FROM sinking_funds ORDER BY targetMonthYear ASC, id DESC")
    fun observeAll(): Flow<List<SinkingFundEntity>>

    @Query("SELECT * FROM sinking_funds")
    suspend fun getAllOnce(): List<SinkingFundEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SinkingFundEntity): Long

    @Query("DELETE FROM sinking_funds WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sinking_funds")
    suspend fun deleteAll()
}

@Dao
interface MemberSpendLimitDao {
    @Query("SELECT * FROM member_spend_limits ORDER BY memberName ASC")
    fun observeAll(): Flow<List<MemberSpendLimitEntity>>

    @Query("SELECT * FROM member_spend_limits")
    suspend fun getAllOnce(): List<MemberSpendLimitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MemberSpendLimitEntity)

    @Query("DELETE FROM member_spend_limits WHERE memberName = :memberName")
    suspend fun deleteByMember(memberName: String)

    @Query("DELETE FROM member_spend_limits")
    suspend fun deleteAll()
}

@Dao
interface CustomCategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CustomCategoryEntity>>

    @Query("SELECT * FROM custom_categories")
    suspend fun getAllOnce(): List<CustomCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CustomCategoryEntity)

    @Query("DELETE FROM custom_categories WHERE name = :name")
    suspend fun deleteByName(name: String)

    @Query("DELETE FROM custom_categories")
    suspend fun deleteAll()
}

@Dao
interface BankLockerDao {
    @Query("SELECT * FROM bank_lockers ORDER BY bankName ASC, id DESC")
    fun observeAll(): Flow<List<BankLockerEntity>>

    @Query("SELECT * FROM bank_lockers")
    suspend fun getAllOnce(): List<BankLockerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BankLockerEntity): Long

    @Query("DELETE FROM bank_lockers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bank_lockers")
    suspend fun deleteAll()
}

@Dao
interface PropertyDao {
    @Query("SELECT * FROM properties ORDER BY currentMarketValue DESC, id DESC")
    fun observeAll(): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties")
    suspend fun getAllOnce(): List<PropertyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PropertyEntity): Long

    @Query("DELETE FROM properties WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM properties")
    suspend fun deleteAll()
}


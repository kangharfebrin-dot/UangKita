package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.ActivityBudgetItemEntity
import com.example.data.entity.ActivityEntity
import com.example.data.entity.AuditLogEntity
import com.example.data.entity.BookPeriodEntity
import com.example.data.entity.CashAccountEntity
import com.example.data.entity.CashCountEntity
import com.example.data.entity.CashTransactionEntity
import com.example.data.entity.CategoryEntity
import com.example.data.entity.DuesBillEntity
import com.example.data.entity.DuesPaymentEntity
import com.example.data.entity.DuesTypeEntity
import com.example.data.entity.LedgerEntryEntity
import com.example.data.entity.LegacyPersonalBookEntity
import com.example.data.entity.LegacyPersonalTransactionEntity
import com.example.data.entity.MemberEntity
import com.example.data.entity.OrganizationEntity
import com.example.data.entity.PeriodEventEntity
import kotlinx.coroutines.flow.Flow

data class PostedLedgerMovementRow(
    val entryId: String,
    val transactionId: String,
    val accountId: String,
    val direction: String,
    val amount: Long,
    val transactionDate: String,
    val transactionType: String,
    val transactionCreatedAt: Long
)

@Dao
interface OrganizationDao {
    @Query("SELECT * FROM organizations LIMIT 1")
    fun observeOrganization(): Flow<OrganizationEntity?>

    @Query("SELECT * FROM organizations LIMIT 1")
    suspend fun getOrganizationSync(): OrganizationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(org: OrganizationEntity)

    @Update
    suspend fun update(org: OrganizationEntity)

    @Query("UPDATE organizations SET last_backup_at = :timestamp, updated_at = :timestamp WHERE id = :orgId")
    suspend fun updateLastBackupAt(orgId: String, timestamp: Long)

    @Query("DELETE FROM organizations")
    suspend fun deleteAll()
}

@Dao
interface CashAccountDao {
    @Query("SELECT * FROM cash_accounts ORDER BY is_active DESC, created_at ASC")
    fun observeAll(): Flow<List<CashAccountEntity>>

    @Query("SELECT * FROM cash_accounts ORDER BY is_active DESC, created_at ASC")
    suspend fun getAllSync(): List<CashAccountEntity>

    @Query("SELECT * FROM cash_accounts WHERE id = :id")
    suspend fun getById(id: String): CashAccountEntity?

    @Query("SELECT * FROM cash_accounts WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByName(name: String): CashAccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: CashAccountEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(accounts: List<CashAccountEntity>)

    @Update
    suspend fun update(account: CashAccountEntity)

    @Query("DELETE FROM cash_accounts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY direction ASC, sort_order ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY direction ASC, sort_order ASC, name ASC")
    suspend fun getAllSync(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE direction = :direction AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByDirectionAndName(direction: String, name: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface CashTransactionDao {
    @Query("SELECT * FROM cash_transactions ORDER BY transaction_date DESC, created_at DESC")
    fun observeAll(): Flow<List<CashTransactionEntity>>

    @Query("SELECT * FROM cash_transactions ORDER BY transaction_date DESC, created_at DESC")
    suspend fun getAllSync(): List<CashTransactionEntity>

    @Query("SELECT * FROM cash_transactions WHERE id = :id")
    suspend fun getById(id: String): CashTransactionEntity?

    @Query("SELECT * FROM cash_transactions WHERE idempotency_key = :key LIMIT 1")
    suspend fun getByIdempotencyKey(key: String): CashTransactionEntity?

    @Query("SELECT * FROM cash_transactions WHERE transaction_date >= :startDate AND transaction_date <= :endDate ORDER BY transaction_date DESC, created_at DESC")
    fun observeBetween(startDate: String, endDate: String): Flow<List<CashTransactionEntity>>

    @Query("SELECT * FROM cash_transactions WHERE transaction_date >= :startDate AND transaction_date <= :endDate ORDER BY transaction_date DESC, created_at DESC")
    suspend fun getBetweenSync(startDate: String, endDate: String): List<CashTransactionEntity>

    @Query("SELECT COUNT(*) FROM cash_transactions WHERE status = 'DRAFT' AND transaction_date >= :startDate AND transaction_date <= :endDate")
    suspend fun countDraftsBetween(startDate: String, endDate: String): Int

    @Query("SELECT * FROM cash_transactions WHERE activity_id = :activityId AND type = 'EXPENSE' AND status = 'POSTED'")
    suspend fun getPostedExpensesForActivity(activityId: String): List<CashTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tx: CashTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(txs: List<CashTransactionEntity>)

    @Update
    suspend fun update(tx: CashTransactionEntity)

    @Delete
    suspend fun delete(tx: CashTransactionEntity)

    @Query("DELETE FROM cash_transactions")
    suspend fun deleteAll()
}

@Dao
interface LedgerEntryDao {
    @Query("SELECT * FROM ledger_entries ORDER BY created_at ASC")
    fun observeAll(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries ORDER BY created_at ASC")
    suspend fun getAllSync(): List<LedgerEntryEntity>

    @Query("SELECT * FROM ledger_entries WHERE transaction_id = :transactionId")
    suspend fun getByTransactionId(transactionId: String): List<LedgerEntryEntity>

    @Query("SELECT COUNT(*) FROM ledger_entries WHERE account_id = :accountId")
    suspend fun countByAccountId(accountId: String): Int

    @Query(
        """
        SELECT 
            l.id AS entryId,
            l.transaction_id AS transactionId,
            l.account_id AS accountId,
            l.direction AS direction,
            l.amount AS amount,
            t.transaction_date AS transactionDate,
            t.type AS transactionType,
            t.created_at AS transactionCreatedAt
        FROM ledger_entries l
        INNER JOIN cash_transactions t ON t.id = l.transaction_id
        WHERE t.status = 'POSTED'
        ORDER BY t.transaction_date ASC, t.created_at ASC, l.id ASC
        """
    )
    suspend fun getAllPostedMovementsSync(): List<PostedLedgerMovementRow>

    @Query(
        """
        SELECT 
            l.id AS entryId,
            l.transaction_id AS transactionId,
            l.account_id AS accountId,
            l.direction AS direction,
            l.amount AS amount,
            t.transaction_date AS transactionDate,
            t.type AS transactionType,
            t.created_at AS transactionCreatedAt
        FROM ledger_entries l
        INNER JOIN cash_transactions t ON t.id = l.transaction_id
        WHERE t.status = 'POSTED'
        ORDER BY t.transaction_date ASC, t.created_at ASC, l.id ASC
        """
    )
    fun observeAllPostedMovements(): Flow<List<PostedLedgerMovementRow>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: LedgerEntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Query("DELETE FROM ledger_entries WHERE transaction_id = :transactionId")
    suspend fun deleteByTransactionId(transactionId: String)

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAll()
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM members ORDER BY status ASC, full_name ASC")
    fun observeAll(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members ORDER BY status ASC, full_name ASC")
    suspend fun getAllSync(): List<MemberEntity>

    @Query("SELECT * FROM members WHERE status = 'ACTIVE' ORDER BY full_name ASC")
    suspend fun getActiveSync(): List<MemberEntity>

    @Query("SELECT * FROM members WHERE id = :id")
    suspend fun getById(id: String): MemberEntity?

    @Query("SELECT * FROM members WHERE member_number = :memberNumber LIMIT 1")
    suspend fun getByMemberNumber(memberNumber: String): MemberEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(member: MemberEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(members: List<MemberEntity>)

    @Update
    suspend fun update(member: MemberEntity)

    @Query("DELETE FROM members")
    suspend fun deleteAll()
}

@Dao
interface DuesTypeDao {
    @Query("SELECT * FROM dues_types ORDER BY is_active DESC, name ASC")
    fun observeAll(): Flow<List<DuesTypeEntity>>

    @Query("SELECT * FROM dues_types ORDER BY is_active DESC, name ASC")
    suspend fun getAllSync(): List<DuesTypeEntity>

    @Query("SELECT * FROM dues_types WHERE id = :id")
    suspend fun getById(id: String): DuesTypeEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(duesType: DuesTypeEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(duesTypes: List<DuesTypeEntity>)

    @Update
    suspend fun update(duesType: DuesTypeEntity)

    @Query("DELETE FROM dues_types")
    suspend fun deleteAll()
}

@Dao
interface DuesBillDao {
    @Query("SELECT * FROM dues_bills ORDER BY period_key DESC, created_at DESC")
    fun observeAll(): Flow<List<DuesBillEntity>>

    @Query("SELECT * FROM dues_bills ORDER BY period_key DESC, created_at DESC")
    suspend fun getAllSync(): List<DuesBillEntity>

    @Query("SELECT * FROM dues_bills WHERE id = :id")
    suspend fun getById(id: String): DuesBillEntity?

    @Query("SELECT * FROM dues_bills WHERE member_id = :memberId AND dues_type_id = :duesTypeId AND period_key = :periodKey LIMIT 1")
    suspend fun getByUniqueKey(memberId: String, duesTypeId: String, periodKey: String): DuesBillEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(bill: DuesBillEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(bills: List<DuesBillEntity>)

    @Update
    suspend fun update(bill: DuesBillEntity)

    @Query("DELETE FROM dues_bills")
    suspend fun deleteAll()
}

@Dao
interface DuesPaymentDao {
    @Query("SELECT * FROM dues_payments ORDER BY paid_at DESC")
    fun observeAll(): Flow<List<DuesPaymentEntity>>

    @Query("SELECT * FROM dues_payments ORDER BY paid_at DESC")
    suspend fun getAllSync(): List<DuesPaymentEntity>

    @Query("SELECT * FROM dues_payments WHERE id = :id")
    suspend fun getById(id: String): DuesPaymentEntity?

    @Query("SELECT * FROM dues_payments WHERE bill_id = :billId ORDER BY paid_at ASC")
    suspend fun getByBillId(billId: String): List<DuesPaymentEntity>

    @Query("SELECT * FROM dues_payments WHERE transaction_id = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: String): DuesPaymentEntity?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM dues_payments WHERE bill_id = :billId AND status = 'POSTED'")
    suspend fun getPostedPaidSumForBill(billId: String): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(payment: DuesPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(payments: List<DuesPaymentEntity>)

    @Update
    suspend fun update(payment: DuesPaymentEntity)

    @Query("DELETE FROM dues_payments")
    suspend fun deleteAll()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities ORDER BY created_at DESC")
    fun observeAll(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities ORDER BY created_at DESC")
    suspend fun getAllSync(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun getById(id: String): ActivityEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(activity: ActivityEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(activities: List<ActivityEntity>)

    @Update
    suspend fun update(activity: ActivityEntity)

    @Query("DELETE FROM activities")
    suspend fun deleteAll()
}

@Dao
interface ActivityBudgetItemDao {
    @Query("SELECT * FROM activity_budget_items")
    fun observeAll(): Flow<List<ActivityBudgetItemEntity>>

    @Query("SELECT * FROM activity_budget_items")
    suspend fun getAllSync(): List<ActivityBudgetItemEntity>

    @Query("SELECT * FROM activity_budget_items WHERE activity_id = :activityId")
    suspend fun getByActivityId(activityId: String): List<ActivityBudgetItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: ActivityBudgetItemEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<ActivityBudgetItemEntity>)

    @Update
    suspend fun update(item: ActivityBudgetItemEntity)

    @Delete
    suspend fun delete(item: ActivityBudgetItemEntity)

    @Query("DELETE FROM activity_budget_items")
    suspend fun deleteAll()
}

@Dao
interface CashCountDao {
    @Query("SELECT * FROM cash_counts ORDER BY count_date DESC, created_at DESC")
    fun observeAll(): Flow<List<CashCountEntity>>

    @Query("SELECT * FROM cash_counts ORDER BY count_date DESC, created_at DESC")
    suspend fun getAllSync(): List<CashCountEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(count: CashCountEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(counts: List<CashCountEntity>)

    @Query("DELETE FROM cash_counts")
    suspend fun deleteAll()
}

@Dao
interface BookPeriodDao {
    @Query("SELECT * FROM book_periods ORDER BY start_date DESC")
    fun observeAll(): Flow<List<BookPeriodEntity>>

    @Query("SELECT * FROM book_periods ORDER BY start_date DESC")
    suspend fun getAllSync(): List<BookPeriodEntity>

    @Query("SELECT * FROM book_periods WHERE id = :id")
    suspend fun getById(id: String): BookPeriodEntity?

    @Query("SELECT * FROM book_periods WHERE period_key = :periodKey LIMIT 1")
    suspend fun getByPeriodKey(periodKey: String): BookPeriodEntity?

    @Query("SELECT * FROM book_periods WHERE status = 'CLOSED' AND start_date <= :isoDate AND end_date >= :isoDate LIMIT 1")
    suspend fun getClosedPeriodCovering(isoDate: String): BookPeriodEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(period: BookPeriodEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(periods: List<BookPeriodEntity>)

    @Update
    suspend fun update(period: BookPeriodEntity)

    @Query("DELETE FROM book_periods")
    suspend fun deleteAll()
}

@Dao
interface PeriodEventDao {
    @Query("SELECT * FROM period_events ORDER BY created_at DESC")
    fun observeAll(): Flow<List<PeriodEventEntity>>

    @Query("SELECT * FROM period_events ORDER BY created_at DESC")
    suspend fun getAllSync(): List<PeriodEventEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: PeriodEventEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(events: List<PeriodEventEntity>)

    @Query("DELETE FROM period_events")
    suspend fun deleteAll()
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY created_at DESC")
    fun observeAll(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY created_at DESC")
    suspend fun getAllSync(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(logs: List<AuditLogEntity>)

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAll()
}

@Dao
interface LegacyPersonalDao {
    @Query("SELECT * FROM legacy_personal_books ORDER BY id ASC")
    fun observeLegacyBooks(): Flow<List<LegacyPersonalBookEntity>>

    @Query("SELECT * FROM legacy_personal_books ORDER BY id ASC")
    suspend fun getLegacyBooksSync(): List<LegacyPersonalBookEntity>

    @Query("SELECT * FROM legacy_personal_transactions ORDER BY dateMillis DESC")
    fun observeLegacyTransactions(): Flow<List<LegacyPersonalTransactionEntity>>

    @Query("SELECT * FROM legacy_personal_transactions WHERE bookId = :bookId ORDER BY dateMillis ASC")
    suspend fun getLegacyTransactionsByBookSync(bookId: Int): List<LegacyPersonalTransactionEntity>

    @Query("SELECT COUNT(*) FROM legacy_personal_transactions")
    suspend fun countLegacyTransactions(): Int
}

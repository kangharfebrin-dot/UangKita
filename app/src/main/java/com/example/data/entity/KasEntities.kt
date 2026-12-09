package com.example.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "organizations")
data class OrganizationEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "treasurer_name") val treasurerName: String,
    val region: String? = null,
    val address: String? = null,
    val contact: String? = null,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "IDR",
    @ColumnInfo(name = "cut_off_date") val cutOffDate: String,
    @ColumnInfo(name = "pin_hash") val pinHash: String? = null,
    @ColumnInfo(name = "pin_salt") val pinSalt: String? = null,
    @ColumnInfo(name = "last_backup_at") val lastBackupAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "cash_accounts",
    foreignKeys = [
        ForeignKey(
            entity = OrganizationEntity::class,
            parentColumns = ["id"],
            childColumns = ["organization_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("organization_id")]
)
data class CashAccountEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "organization_id") val organizationId: String,
    val name: String,
    val type: String, // CASH, BANK, EWALLET, OTHER
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long? = null
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["direction", "name"])]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val direction: String, // INCOME, EXPENSE
    @ColumnInfo(name = "is_system") val isSystem: Boolean = false,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "activities",
    indices = [Index("status")]
)
data class ActivityEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String? = null,
    val location: String? = null,
    @ColumnInfo(name = "start_date") val startDate: String? = null,
    @ColumnInfo(name = "end_date") val endDate: String? = null,
    val status: String = "PLANNED", // PLANNED, ONGOING, COMPLETED, CANCELLED
    @ColumnInfo(name = "person_in_charge") val personInCharge: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "activity_budget_items",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activity_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("activity_id"), Index("category_id")]
)
data class ActivityBudgetItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "activity_id") val activityId: String,
    val name: String,
    @ColumnInfo(name = "planned_amount") val plannedAmount: Long,
    @ColumnInfo(name = "category_id") val categoryId: String? = null,
    val notes: String? = null
)

@Entity(
    tableName = "cash_transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activity_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CashTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["replaces_transaction_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["idempotency_key"], unique = true),
        Index("transaction_date"),
        Index(value = ["status", "transaction_date"]),
        Index(value = ["type", "status"]),
        Index("category_id"),
        Index("activity_id"),
        Index("replaces_transaction_id")
    ]
)
data class CashTransactionEntity(
    @PrimaryKey val id: String,
    val code: String,
    val type: String, // OPENING_BALANCE, INCOME, EXPENSE, TRANSFER
    val purpose: String, // OPERATIONAL, OPENING_BALANCE, DUES_PAYMENT, CASH_ADJUSTMENT
    val status: String, // DRAFT, POSTED, VOIDED
    @ColumnInfo(name = "category_id") val categoryId: String? = null,
    @ColumnInfo(name = "activity_id") val activityId: String? = null,
    @ColumnInfo(name = "transaction_date") val transactionDate: String, // YYYY-MM-DD
    val amount: Long,
    val counterparty: String? = null,
    val description: String,
    val notes: String? = null,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
    @ColumnInfo(name = "replaces_transaction_id") val replacesTransactionId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "posted_at") val postedAt: Long? = null,
    @ColumnInfo(name = "voided_at") val voidedAt: Long? = null,
    @ColumnInfo(name = "void_reason") val voidReason: String? = null
)

@Entity(
    tableName = "ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = CashTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transaction_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CashAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["account_id", "transaction_id"]),
        Index("transaction_id")
    ]
)
data class LedgerEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "transaction_id") val transactionId: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    val direction: String, // IN, OUT
    val amount: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "members",
    indices = [
        Index("full_name"),
        Index(value = ["member_number"], unique = true)
    ]
)
data class MemberEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "member_number") val memberNumber: String? = null,
    @ColumnInfo(name = "full_name") val fullName: String,
    val phone: String? = null,
    val address: String? = null,
    @ColumnInfo(name = "joined_on") val joinedOn: String? = null,
    val status: String = "ACTIVE", // ACTIVE, INACTIVE
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long? = null
)

@Entity(tableName = "dues_types")
data class DuesTypeEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "default_amount") val defaultAmount: Long,
    val frequency: String = "MONTHLY", // WEEKLY, MONTHLY, QUARTERLY, YEARLY, CUSTOM
    @ColumnInfo(name = "due_day") val dueDay: Int? = null,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "dues_bills",
    foreignKeys = [
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["member_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = DuesTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["dues_type_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["member_id", "dues_type_id", "period_key"], unique = true),
        Index("dues_type_id"),
        Index("period_key")
    ]
)
data class DuesBillEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "member_id") val memberId: String,
    @ColumnInfo(name = "dues_type_id") val duesTypeId: String,
    @ColumnInfo(name = "period_key") val periodKey: String,
    @ColumnInfo(name = "amount_snapshot") val amountSnapshot: Long,
    @ColumnInfo(name = "due_date") val dueDate: String? = null,
    @ColumnInfo(name = "waived_at") val waivedAt: Long? = null,
    @ColumnInfo(name = "waive_reason") val waiveReason: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "dues_payments",
    foreignKeys = [
        ForeignKey(
            entity = DuesBillEntity::class,
            parentColumns = ["id"],
            childColumns = ["bill_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CashTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transaction_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CashAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["receipt_code"], unique = true),
        Index("bill_id"),
        Index("transaction_id"),
        Index("account_id")
    ]
)
data class DuesPaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "bill_id") val billId: String,
    @ColumnInfo(name = "transaction_id") val transactionId: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    val amount: Long,
    val status: String = "POSTED", // POSTED, VOIDED
    @ColumnInfo(name = "paid_at") val paidAt: Long,
    @ColumnInfo(name = "receipt_code") val receiptCode: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "cash_counts",
    foreignKeys = [
        ForeignKey(
            entity = CashAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CashTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["adjustment_transaction_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("account_id"), Index("adjustment_transaction_id")]
)
data class CashCountEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    @ColumnInfo(name = "count_date") val countDate: String,
    @ColumnInfo(name = "system_amount") val systemAmount: Long,
    @ColumnInfo(name = "physical_amount") val physicalAmount: Long,
    @ColumnInfo(name = "difference_amount") val differenceAmount: Long,
    val reason: String? = null,
    @ColumnInfo(name = "adjustment_transaction_id") val adjustmentTransactionId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "book_periods",
    indices = [Index(value = ["period_key"], unique = true)]
)
data class BookPeriodEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "period_key") val periodKey: String,
    @ColumnInfo(name = "start_date") val startDate: String,
    @ColumnInfo(name = "end_date") val endDate: String,
    val status: String = "OPEN", // OPEN, CLOSED
    val revision: Int = 0,
    @ColumnInfo(name = "snapshot_json") val snapshotJson: String? = null,
    @ColumnInfo(name = "closed_at") val closedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "period_events",
    foreignKeys = [
        ForeignKey(
            entity = BookPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["period_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("period_id")]
)
data class PeriodEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "period_id") val periodId: String,
    @ColumnInfo(name = "event_type") val eventType: String, // CLOSE, REOPEN
    val reason: String? = null,
    @ColumnInfo(name = "snapshot_revision") val snapshotRevision: Int? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "audit_logs",
    indices = [Index("created_at"), Index(value = ["entity_type", "entity_id"])]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val action: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val summary: String,
    val reason: String? = null,
    @ColumnInfo(name = "metadata_json") val metadataJson: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

/**
 * Arsip tabel personal UangKita lama (v1/v2).
 * Tidak pernah dicampurkan otomatis ke kas Karang Taruna.
 */
@Entity(tableName = "legacy_personal_books")
data class LegacyPersonalBookEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val isDefault: Boolean = false
)

@Entity(tableName = "legacy_personal_transactions")
data class LegacyPersonalTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String, // INCOME, EXPENSE
    val amount: Double,
    val category: String,
    val description: String,
    val dateMillis: Long,
    val bookId: Int = 1
)

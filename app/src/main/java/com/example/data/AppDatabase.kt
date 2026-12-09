package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.dao.ActivityBudgetItemDao
import com.example.data.dao.ActivityDao
import com.example.data.dao.AuditLogDao
import com.example.data.dao.BookPeriodDao
import com.example.data.dao.CashAccountDao
import com.example.data.dao.CashCountDao
import com.example.data.dao.CashTransactionDao
import com.example.data.dao.CategoryDao
import com.example.data.dao.DuesBillDao
import com.example.data.dao.DuesPaymentDao
import com.example.data.dao.DuesTypeDao
import com.example.data.dao.LedgerEntryDao
import com.example.data.dao.LegacyPersonalDao
import com.example.data.dao.MemberDao
import com.example.data.dao.OrganizationDao
import com.example.data.dao.PeriodEventDao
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
import com.example.data.migration.DatabaseMigrations

@Database(
    entities = [
        OrganizationEntity::class,
        CashAccountEntity::class,
        CategoryEntity::class,
        ActivityEntity::class,
        ActivityBudgetItemEntity::class,
        CashTransactionEntity::class,
        LedgerEntryEntity::class,
        MemberEntity::class,
        DuesTypeEntity::class,
        DuesBillEntity::class,
        DuesPaymentEntity::class,
        CashCountEntity::class,
        BookPeriodEntity::class,
        PeriodEventEntity::class,
        AuditLogEntity::class,
        LegacyPersonalBookEntity::class,
        LegacyPersonalTransactionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun organizationDao(): OrganizationDao
    abstract fun cashAccountDao(): CashAccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun cashTransactionDao(): CashTransactionDao
    abstract fun ledgerEntryDao(): LedgerEntryDao
    abstract fun memberDao(): MemberDao
    abstract fun duesTypeDao(): DuesTypeDao
    abstract fun duesBillDao(): DuesBillDao
    abstract fun duesPaymentDao(): DuesPaymentDao
    abstract fun activityDao(): ActivityDao
    abstract fun activityBudgetItemDao(): ActivityBudgetItemDao
    abstract fun cashCountDao(): CashCountDao
    abstract fun bookPeriodDao(): BookPeriodDao
    abstract fun periodEventDao(): PeriodEventDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun legacyPersonalDao(): LegacyPersonalDao

    companion object {
        const val DATABASE_NAME = "money_tracker_database"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        DatabaseMigrations.MIGRATION_1_2,
                        DatabaseMigrations.MIGRATION_2_3
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

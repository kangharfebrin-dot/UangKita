package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.migration.DatabaseMigrations
import com.example.data.repository.KasRepository
import com.example.domain.model.AccountType
import com.example.domain.model.CashTransactionType
import com.example.domain.model.DomainResult
import com.example.domain.model.DuesFrequency
import com.example.domain.model.TransactionStatus
import com.example.utils.BackupUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pengujian integrasi Room Database, Repository atomik, Migrasi v2->v3, dan Backup/Restore Staging.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KasDatabaseAndRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: KasRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = KasRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app_name string is UangKita`() {
        assertEquals("UangKita", context.getString(R.string.app_name))
    }

    @Test
    fun `end to end setup, income, expense, transfer, void, dues partial payment, cash opname, period lock, backup and restore`() = runTest {
        // 1. Setup Organization
        val setup = repo.setupOrganization(
            name = "Karang Taruna Tunas Muda",
            treasurerName = "Budi Bendahara",
            primaryAccountName = "Kas Tunai",
            primaryAccountType = AccountType.CASH,
            openingBalance = 500_000L,
            cutOffDate = "2026-01-01",
            pinOptional = "1234"
        )
        assertTrue(setup.isSuccess)
        assertTrue(repo.verifyPin("1234"))

        val accounts = repo.accounts.first()
        val tunaiId = accounts.first().id

        // Add Bank Account
        val bankAcc = (repo.createAccount("Rekening BRI", AccountType.BANK) as DomainResult.Success).data

        // 2. Cut-off violation rejected
        val badDate = repo.recordIncomeOrExpense(
            type = CashTransactionType.INCOME,
            accountId = tunaiId,
            categoryId = null,
            transactionDate = "2026-01-01",
            amount = 50_000L,
            description = "Tidak boleh di tanggal cut-off"
        )
        assertTrue(badDate.isFailure)

        // 3. Income + Expense + Insufficient Balance rejected
        assertTrue(
            repo.recordIncomeOrExpense(
                type = CashTransactionType.INCOME,
                accountId = tunaiId,
                categoryId = null,
                transactionDate = "2026-01-05",
                amount = 100_000L,
                description = "Donasi Warga",
                idempotencyKey = "idem-inc-1"
            ).isSuccess
        )
        // Idempotent repeat does not duplicate
        assertTrue(
            repo.recordIncomeOrExpense(
                type = CashTransactionType.INCOME,
                accountId = tunaiId,
                categoryId = null,
                transactionDate = "2026-01-05",
                amount = 100_000L,
                description = "Donasi Warga",
                idempotencyKey = "idem-inc-1"
            ).isSuccess
        )
        assertEquals(2, repo.transactions.first().size) // OB + 1 Income

        val overExpense = repo.recordIncomeOrExpense(
            type = CashTransactionType.EXPENSE,
            accountId = tunaiId,
            categoryId = null,
            transactionDate = "2026-01-06",
            amount = 900_000L,
            description = "Melebihi saldo"
        )
        assertTrue(overExpense.isFailure)

        // 4. Transfer 200.000 from Tunai to BRI
        val trf = repo.recordTransfer(
            sourceAccountId = tunaiId,
            destinationAccountId = bankAcc.id,
            transactionDate = "2026-01-07",
            amount = 200_000L,
            description = "Setor tunai ke bank"
        )
        assertTrue(trf.isSuccess)

        // 5. Dues: Member + DuesType + Generate + Partial Payment + Full Payment
        val member = (repo.createMember("Andi Pemuda", "KT-001") as DomainResult.Success).data
        val duesType = (repo.createDuesType("Iuran Bulanan", 100_000L, DuesFrequency.MONTHLY) as DomainResult.Success).data
        val genCount = (repo.generateBillsForPeriod(duesType.id, "2026-01") as DomainResult.Success).data
        assertEquals(1, genCount)

        val bill = repo.duesBills.first().first()
        val pay1 = repo.payDuesBill(bill.id, tunaiId, 40_000L, "2026-01-10", "pay-1")
        assertTrue(pay1.isSuccess)
        val pay2 = repo.payDuesBill(bill.id, tunaiId, null, "2026-01-12", "pay-2")
        assertTrue(pay2.isSuccess)
        assertEquals(60_000L, (pay2 as DomainResult.Success).data.amount)

        // Third payment on already-paid bill fails
        assertTrue(repo.payDuesBill(bill.id, tunaiId, 10_000L, "2026-01-13").isFailure)

        // 6. Cash Opname with +10.000 adjustment
        val countRes = repo.recordCashCount(
            accountId = tunaiId,
            countDate = "2026-01-15",
            physicalAmount = 510_000L, // 500k OB + 100k Inc - 200k Trf + 100k Dues = 500k system -> +10k diff
            reason = "Selisih uang kembalian",
            createAdjustment = true
        )
        assertTrue(countRes.isSuccess)
        assertEquals(10_000L, (countRes as DomainResult.Success).data.differenceAmount)

        // 7. Close Period locks date inside 2026-01
        val closeRes = repo.closePeriod("2026-01", "2026-01-01", "2026-01-31")
        assertTrue(closeRes.isSuccess)
        val lockedTx = repo.recordIncomeOrExpense(
            type = CashTransactionType.INCOME,
            accountId = tunaiId,
            categoryId = null,
            transactionDate = "2026-01-20",
            amount = 25_000L,
            description = "Harus ditolak karena tutup buku"
        )
        assertTrue(lockedTx.isFailure)

        // Reopen Period with reason allows recording again
        val periodId = (closeRes as DomainResult.Success).data.id
        assertTrue(repo.reopenPeriod(periodId, "Koreksi transaksi tertinggal").isSuccess)
        val postReopen = repo.recordIncomeOrExpense(
            type = CashTransactionType.INCOME,
            accountId = tunaiId,
            categoryId = null,
            transactionDate = "2026-01-20",
            amount = 25_000L,
            description = "Masuk setelah reopen"
        )
        assertTrue(postReopen.isSuccess)

        // 8. Void posted transaction
        val txToVoid = (postReopen as DomainResult.Success).data
        assertTrue(repo.voidTransaction(txToVoid.id, "Salah catat").isSuccess)
        assertEquals(TransactionStatus.VOIDED.name, db.cashTransactionDao().getById(txToVoid.id)?.status)

        // 9. Backup v2 & Restore validation (corrupted rejected, valid succeeds)
        val backupJson = (BackupUtils.buildBackupJson(db) as DomainResult.Success).data
        assertTrue(BackupUtils.inspectAndValidateBackup(backupJson).isSuccess)
        assertTrue(BackupUtils.inspectAndValidateBackup(backupJson.replace("Tunas Muda", "Tampered")).isFailure)
        assertTrue(BackupUtils.inspectAndValidateBackup("[{\"amount\":1000}]").isFailure)

        val restoreRes = BackupUtils.restoreFromBackupJson(context, db, backupJson)
        assertTrue(restoreRes.isSuccess)
        assertEquals("Karang Taruna Tunas Muda", repo.getOrganizationSync()?.name)
    }

    @Test
    fun `migration v2 to v3 preserves legacy personal books and transactions without mixing into org kas`() = runTest {
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        // Create v2 SQLite database manually with legacy books and transactions
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE `books` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `isDefault` INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `bookId` INTEGER NOT NULL)")
                    db.execSQL("INSERT INTO `books` (`id`, `name`, `isDefault`) VALUES (1, 'Buku Pribadi Lama', 1)")
                    db.execSQL("INSERT INTO `transactions` (`id`, `type`, `amount`, `category`, `description`, `dateMillis`, `bookId`) VALUES (1, 'INCOME', 250000.0, 'Gaji', 'Gaji Lama', 1735689600000, 1)")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.close()
        helper.close()

        // Open with Room v3 + MIGRATION_2_3
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()

        try {
            val legacyBooks = migratedDb.legacyPersonalDao().getLegacyBooksSync()
            val legacyTxs = migratedDb.legacyPersonalDao().getLegacyTransactionsByBookSync(1)
            val orgTxs = migratedDb.cashTransactionDao().getAllSync()

            assertEquals(1, legacyBooks.size)
            assertEquals("Buku Pribadi Lama", legacyBooks.first().name)
            assertEquals(1, legacyTxs.size)
            assertEquals(250000.0, legacyTxs.first().amount, 0.001)
            // Crucial: legacy personal data is NOT mixed into organization cash transactions!
            assertEquals(0, orgTxs.size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}

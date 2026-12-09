package com.example.data.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {

    /**
     * Migrasi v1 -> v2 (kompatibilitas jalur lama apabila database v1 masih ada).
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `books` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `isDefault` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            // Tambahkan kolom bookId pada transactions jika belum ada
            val cursor = db.query("PRAGMA table_info(`transactions`)")
            var hasBookId = false
            cursor.use {
                val nameIdx = it.getColumnIndex("name")
                while (it.moveToNext()) {
                    if (nameIdx >= 0 && it.getString(nameIdx) == "bookId") {
                        hasBookId = true
                        break
                    }
                }
            }
            if (!hasBookId) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `bookId` INTEGER NOT NULL DEFAULT 1")
            }
        }
    }

    /**
     * Migrasi non-destruktif v2 -> v3:
     * 1. Mengarsipkan tabel personal lama (`books`, `transactions`) menjadi
     *    `legacy_personal_books` dan `legacy_personal_transactions` tanpa menghapus satu baris pun.
     * 2. Membuat seluruh tabel baru untuk sistem Kas Karang Taruna.
     * 3. Data personal lama TIDAK dicampurkan otomatis ke kas organisasi.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Arsipkan tabel personal lama secara aman
            if (tableExists(db, "books")) {
                db.execSQL("ALTER TABLE `books` RENAME TO `legacy_personal_books`")
            } else {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `legacy_personal_books` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }

            if (tableExists(db, "transactions")) {
                db.execSQL("ALTER TABLE `transactions` RENAME TO `legacy_personal_transactions`")
            } else {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `legacy_personal_transactions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `category` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `dateMillis` INTEGER NOT NULL,
                        `bookId` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }

            // 2. Buat tabel baru Karang Taruna
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `organizations` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `treasurer_name` TEXT NOT NULL,
                    `region` TEXT,
                    `address` TEXT,
                    `contact` TEXT,
                    `currency_code` TEXT NOT NULL,
                    `cut_off_date` TEXT NOT NULL,
                    `pin_hash` TEXT,
                    `pin_salt` TEXT,
                    `last_backup_at` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `cash_accounts` (
                    `id` TEXT NOT NULL,
                    `organization_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `is_active` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `archived_at` INTEGER,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`organization_id`) REFERENCES `organizations`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_accounts_organization_id` ON `cash_accounts` (`organization_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `categories` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `direction` TEXT NOT NULL,
                    `is_system` INTEGER NOT NULL,
                    `is_active` INTEGER NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_direction_name` ON `categories` (`direction`, `name`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `activities` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT,
                    `location` TEXT,
                    `start_date` TEXT,
                    `end_date` TEXT,
                    `status` TEXT NOT NULL,
                    `person_in_charge` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activities_status` ON `activities` (`status`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `activity_budget_items` (
                    `id` TEXT NOT NULL,
                    `activity_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `planned_amount` INTEGER NOT NULL,
                    `category_id` TEXT,
                    `notes` TEXT,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`activity_id`) REFERENCES `activities`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_budget_items_activity_id` ON `activity_budget_items` (`activity_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_budget_items_category_id` ON `activity_budget_items` (`category_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `cash_transactions` (
                    `id` TEXT NOT NULL,
                    `code` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `purpose` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `category_id` TEXT,
                    `activity_id` TEXT,
                    `transaction_date` TEXT NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `counterparty` TEXT,
                    `description` TEXT NOT NULL,
                    `notes` TEXT,
                    `idempotency_key` TEXT,
                    `replaces_transaction_id` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `posted_at` INTEGER,
                    `voided_at` INTEGER,
                    `void_reason` TEXT,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`activity_id`) REFERENCES `activities`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`replaces_transaction_id`) REFERENCES `cash_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cash_transactions_code` ON `cash_transactions` (`code`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cash_transactions_idempotency_key` ON `cash_transactions` (`idempotency_key`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_transactions_transaction_date` ON `cash_transactions` (`transaction_date`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_transactions_status_transaction_date` ON `cash_transactions` (`status`, `transaction_date`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_transactions_type_status` ON `cash_transactions` (`type`, `status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_transactions_category_id` ON `cash_transactions` (`category_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_transactions_activity_id` ON `cash_transactions` (`activity_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_transactions_replaces_transaction_id` ON `cash_transactions` (`replaces_transaction_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ledger_entries` (
                    `id` TEXT NOT NULL,
                    `transaction_id` TEXT NOT NULL,
                    `account_id` TEXT NOT NULL,
                    `direction` TEXT NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`transaction_id`) REFERENCES `cash_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`account_id`) REFERENCES `cash_accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_account_id_transaction_id` ON `ledger_entries` (`account_id`, `transaction_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_transaction_id` ON `ledger_entries` (`transaction_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `members` (
                    `id` TEXT NOT NULL,
                    `member_number` TEXT,
                    `full_name` TEXT NOT NULL,
                    `phone` TEXT,
                    `address` TEXT,
                    `joined_on` TEXT,
                    `status` TEXT NOT NULL,
                    `notes` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `archived_at` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_members_full_name` ON `members` (`full_name`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_members_member_number` ON `members` (`member_number`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dues_types` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `default_amount` INTEGER NOT NULL,
                    `frequency` TEXT NOT NULL,
                    `due_day` INTEGER,
                    `is_active` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dues_bills` (
                    `id` TEXT NOT NULL,
                    `member_id` TEXT NOT NULL,
                    `dues_type_id` TEXT NOT NULL,
                    `period_key` TEXT NOT NULL,
                    `amount_snapshot` INTEGER NOT NULL,
                    `due_date` TEXT,
                    `waived_at` INTEGER,
                    `waive_reason` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`member_id`) REFERENCES `members`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`dues_type_id`) REFERENCES `dues_types`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_dues_bills_member_id_dues_type_id_period_key` ON `dues_bills` (`member_id`, `dues_type_id`, `period_key`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_dues_bills_dues_type_id` ON `dues_bills` (`dues_type_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_dues_bills_period_key` ON `dues_bills` (`period_key`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dues_payments` (
                    `id` TEXT NOT NULL,
                    `bill_id` TEXT NOT NULL,
                    `transaction_id` TEXT NOT NULL,
                    `account_id` TEXT NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `paid_at` INTEGER NOT NULL,
                    `receipt_code` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`bill_id`) REFERENCES `dues_bills`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`transaction_id`) REFERENCES `cash_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`account_id`) REFERENCES `cash_accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_dues_payments_receipt_code` ON `dues_payments` (`receipt_code`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_dues_payments_bill_id` ON `dues_payments` (`bill_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_dues_payments_transaction_id` ON `dues_payments` (`transaction_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_dues_payments_account_id` ON `dues_payments` (`account_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `cash_counts` (
                    `id` TEXT NOT NULL,
                    `account_id` TEXT NOT NULL,
                    `count_date` TEXT NOT NULL,
                    `system_amount` INTEGER NOT NULL,
                    `physical_amount` INTEGER NOT NULL,
                    `difference_amount` INTEGER NOT NULL,
                    `reason` TEXT,
                    `adjustment_transaction_id` TEXT,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`account_id`) REFERENCES `cash_accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`adjustment_transaction_id`) REFERENCES `cash_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_counts_account_id` ON `cash_counts` (`account_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_counts_adjustment_transaction_id` ON `cash_counts` (`adjustment_transaction_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `book_periods` (
                    `id` TEXT NOT NULL,
                    `period_key` TEXT NOT NULL,
                    `start_date` TEXT NOT NULL,
                    `end_date` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `revision` INTEGER NOT NULL,
                    `snapshot_json` TEXT,
                    `closed_at` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_book_periods_period_key` ON `book_periods` (`period_key`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `period_events` (
                    `id` TEXT NOT NULL,
                    `period_id` TEXT NOT NULL,
                    `event_type` TEXT NOT NULL,
                    `reason` TEXT,
                    `snapshot_revision` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`period_id`) REFERENCES `book_periods`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_period_events_period_id` ON `period_events` (`period_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `audit_logs` (
                    `id` TEXT NOT NULL,
                    `action` TEXT NOT NULL,
                    `entity_type` TEXT NOT NULL,
                    `entity_id` TEXT NOT NULL,
                    `summary` TEXT NOT NULL,
                    `reason` TEXT,
                    `metadata_json` TEXT,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_created_at` ON `audit_logs` (`created_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_entity_type_entity_id` ON `audit_logs` (`entity_type`, `entity_id`)")
        }

        private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
            val cursor = db.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                arrayOf(tableName)
            )
            return cursor.use { it.moveToFirst() }
        }
    }
}

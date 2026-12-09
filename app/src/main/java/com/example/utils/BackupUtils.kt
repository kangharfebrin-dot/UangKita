package com.example.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.room.withTransaction
import com.example.data.AppDatabase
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
import com.example.data.entity.MemberEntity
import com.example.data.entity.OrganizationEntity
import com.example.data.entity.PeriodEventEntity
import com.example.domain.model.DomainError
import com.example.domain.model.DomainResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupPreview(
    val formatVersion: Int,
    val organizationName: String,
    val treasurerName: String,
    val exportedAt: Long,
    val accountCount: Int,
    val transactionCount: Int,
    val memberCount: Int,
    val billCount: Int,
    val activityCount: Int,
    val rawJson: String
)

/**
 * Backup & Restore penuh organisasi Karang Taruna (v2):
 * - Mencakup seluruh tabel organisasi, akun, kategori, transaksi, ledger, anggota, iuran, kegiatan, opname, periode, audit.
 * - Menyertakan manifest versi dan checksum SHA-256 untuk deteksi kerusakan.
 * - Restore memvalidasi format, versi, ukuran, checksum, lalu memulihkan ke staging database (in-memory Room)
 *   sebelum menyentuh database aktif. Jika gagal, database aktif tetap utuh.
 * - Mendeteksi format backup JSON array UangKita lama dan menolaknya secara informatif (tidak mencampur ke kas organisasi).
 */
object BackupUtils {

    const val BACKUP_FORMAT_VERSION = 2
    private const val MAX_BACKUP_BYTES = 20L * 1024L * 1024L // 20 MB guard

    suspend fun buildBackupJson(db: AppDatabase): DomainResult<String> = withContext(Dispatchers.IO) {
        try {
            val payload = db.withTransaction {
                val org = db.organizationDao().getOrganizationSync()
                    ?: return@withTransaction null

                val data = JSONObject().apply {
                    put("organization", org.toJson())
                    put("cash_accounts", JSONArray(db.cashAccountDao().getAllSync().map { it.toJson() }))
                    put("categories", JSONArray(db.categoryDao().getAllSync().map { it.toJson() }))
                    put("activities", JSONArray(db.activityDao().getAllSync().map { it.toJson() }))
                    put("activity_budget_items", JSONArray(db.activityBudgetItemDao().getAllSync().map { it.toJson() }))
                    put("cash_transactions", JSONArray(db.cashTransactionDao().getAllSync().map { it.toJson() }))
                    put("ledger_entries", JSONArray(db.ledgerEntryDao().getAllSync().map { it.toJson() }))
                    put("members", JSONArray(db.memberDao().getAllSync().map { it.toJson() }))
                    put("dues_types", JSONArray(db.duesTypeDao().getAllSync().map { it.toJson() }))
                    put("dues_bills", JSONArray(db.duesBillDao().getAllSync().map { it.toJson() }))
                    put("dues_payments", JSONArray(db.duesPaymentDao().getAllSync().map { it.toJson() }))
                    put("cash_counts", JSONArray(db.cashCountDao().getAllSync().map { it.toJson() }))
                    put("book_periods", JSONArray(db.bookPeriodDao().getAllSync().map { it.toJson() }))
                    put("period_events", JSONArray(db.periodEventDao().getAllSync().map { it.toJson() }))
                    put("audit_logs", JSONArray(db.auditLogDao().getAllSync().map { it.toJson() }))
                }

                val dataString = data.toString()
                val checksum = sha256Hex(dataString)
                val now = System.currentTimeMillis()

                JSONObject().apply {
                    put("manifest", JSONObject().apply {
                        put("app", "UangKita-KasKarangTaruna")
                        put("formatVersion", BACKUP_FORMAT_VERSION)
                        put("exportedAt", now)
                        put("checksumSha256", checksum)
                    })
                    put("data", data)
                }.toString(2)
            } ?: return@withContext DomainResult.Failure(
                DomainError.EntityNotFound("Organisasi", "active")
            )

            DomainResult.Success(payload)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membuat snapshot backup: ${e.message}"))
        }
    }

    suspend fun exportBackupToShare(context: Context, db: AppDatabase): DomainResult<File> = withContext(Dispatchers.IO) {
        val jsonResult = buildBackupJson(db)
        if (jsonResult is DomainResult.Failure) return@withContext jsonResult
        val json = (jsonResult as DomainResult.Success).data

        try {
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val file = File(context.cacheDir, "uangkita_kas_backup_v2_$timestamp.json")
            FileOutputStream(file).use { it.write(json.toByteArray(Charsets.UTF_8)) }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Simpan / Bagikan Backup Kas UangKita").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            DomainResult.Success(file)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal mengekspor file backup: ${e.message}"))
        }
    }

    fun inspectAndValidateBackup(rawJson: String): DomainResult<BackupPreview> {
        val bytes = rawJson.toByteArray(Charsets.UTF_8).size.toLong()
        if (bytes > MAX_BACKUP_BYTES) {
            return DomainResult.Failure(DomainError.RestoreValidationFailed("Ukuran file backup melebihi batas aman 20 MB."))
        }

        val trimmed = rawJson.trim()
        if (trimmed.startsWith("[")) {
            return DomainResult.Failure(
                DomainError.BackupFormatUnsupported(
                    "File ini adalah backup JSON UangKita versi personal lama (array transaksi). Data pribadi lama tidak dapat langsung di-restore sebagai kas Karang Taruna."
                )
            )
        }

        return try {
            val root = JSONObject(trimmed)
            val manifest = root.optJSONObject("manifest")
                ?: return DomainResult.Failure(DomainError.BackupFormatUnsupported("Manifest backup tidak ditemukan."))
            val version = manifest.optInt("formatVersion", -1)
            if (version != BACKUP_FORMAT_VERSION) {
                return DomainResult.Failure(
                    DomainError.BackupFormatUnsupported("Versi backup ($version) tidak didukung. Versi yang didukung: $BACKUP_FORMAT_VERSION.")
                )
            }

            val expectedChecksum = manifest.optString("checksumSha256", "")
            val data = root.optJSONObject("data")
                ?: return DomainResult.Failure(DomainError.BackupCorrupted("Bagian data backup kosong atau rusak."))

            val actualChecksum = sha256Hex(data.toString())
            if (expectedChecksum.isBlank() || !expectedChecksum.equals(actualChecksum, ignoreCase = true)) {
                return DomainResult.Failure(DomainError.BackupCorrupted("Checksum SHA-256 backup tidak cocok. File mungkin rusak atau dimodifikasi."))
            }

            val org = data.optJSONObject("organization")
                ?: return DomainResult.Failure(DomainError.RestoreValidationFailed("Data identitas organisasi tidak ditemukan dalam backup."))

            DomainResult.Success(
                BackupPreview(
                    formatVersion = version,
                    organizationName = org.getString("name"),
                    treasurerName = org.getString("treasurerName"),
                    exportedAt = manifest.optLong("exportedAt", 0L),
                    accountCount = data.optJSONArray("cash_accounts")?.length() ?: 0,
                    transactionCount = data.optJSONArray("cash_transactions")?.length() ?: 0,
                    memberCount = data.optJSONArray("members")?.length() ?: 0,
                    billCount = data.optJSONArray("dues_bills")?.length() ?: 0,
                    activityCount = data.optJSONArray("activities")?.length() ?: 0,
                    rawJson = trimmed
                )
            )
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.BackupCorrupted("Gagal membaca file backup: ${e.message}"))
        }
    }

    suspend fun inspectBackupUri(context: Context, uri: Uri): DomainResult<BackupPreview> = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size.toLong() > MAX_BACKUP_BYTES) {
                    return@withContext DomainResult.Failure(DomainError.RestoreValidationFailed("Ukuran file melebihi batas 20 MB."))
                }
                String(bytes, Charsets.UTF_8)
            } ?: return@withContext DomainResult.Failure(DomainError.BackupCorrupted("Tidak dapat membaca file backup."))
            inspectAndValidateBackup(raw)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.BackupCorrupted("Gagal membuka file backup: ${e.message}"))
        }
    }

    /**
     * Restore aman dengan staging database in-memory terlebih dahulu.
     * Jika staging gagal (FK constraint, tipe data, nominal tidak valid), database aktif tidak tersentuh.
     */
    suspend fun restoreFromBackupJson(
        context: Context,
        activeDb: AppDatabase,
        rawJson: String
    ): DomainResult<BackupPreview> = withContext(Dispatchers.IO) {
        val previewResult = inspectAndValidateBackup(rawJson)
        if (previewResult is DomainResult.Failure) return@withContext previewResult
        val preview = (previewResult as DomainResult.Success).data

        val parsed = try {
            parseAllEntities(JSONObject(preview.rawJson).getJSONObject("data"))
        } catch (e: Exception) {
            return@withContext DomainResult.Failure(DomainError.RestoreValidationFailed("Data entitas backup tidak valid: ${e.message}"))
        }

        // 1. Validate in staging in-memory Room DB (enforces FK + UNIQUE constraints)
        val stagingDb = Room.inMemoryDatabaseBuilder(context.applicationContext, AppDatabase::class.java).build()
        try {
            insertParsedIntoDb(stagingDb, parsed)
        } catch (e: Exception) {
            stagingDb.close()
            return@withContext DomainResult.Failure(
                DomainError.RestoreValidationFailed("Staging validasi gagal (foreign key / integritas): ${e.message}. Database aktif tetap utuh.")
            )
        } finally {
            if (stagingDb.isOpen) stagingDb.close()
        }

        // 2. Staging passed -> atomically replace active DB tables inside a single transaction
        return@withContext try {
            activeDb.withTransaction {
                clearActiveOrgTables(activeDb)
                insertParsedIntoDb(activeDb, parsed)
                activeDb.auditLogDao().insert(
                    AuditLogEntity(
                        id = java.util.UUID.randomUUID().toString(),
                        action = "BACKUP_RESTORED",
                        entityType = "ORGANIZATION",
                        entityId = parsed.organization.id,
                        summary = "Restore backup berhasil (${parsed.organization.name}, ${parsed.transactions.size} transaksi)",
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
            DomainResult.Success(preview)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.RestoreValidationFailed("Gagal menerapkan restore ke database aktif: ${e.message}"))
        }
    }

    private suspend fun clearActiveOrgTables(db: AppDatabase) {
        // Delete child tables before parent tables to satisfy FK RESTRICT
        db.periodEventDao().deleteAll()
        db.bookPeriodDao().deleteAll()
        db.cashCountDao().deleteAll()
        db.duesPaymentDao().deleteAll()
        db.duesBillDao().deleteAll()
        db.duesTypeDao().deleteAll()
        db.memberDao().deleteAll()
        db.ledgerEntryDao().deleteAll()
        db.cashTransactionDao().deleteAll()
        db.activityBudgetItemDao().deleteAll()
        db.activityDao().deleteAll()
        db.categoryDao().deleteAll()
        db.cashAccountDao().deleteAll()
        db.auditLogDao().deleteAll()
        db.organizationDao().deleteAll()
    }

    private suspend fun insertParsedIntoDb(db: AppDatabase, p: ParsedBackupEntities) {
        db.withTransaction {
            db.organizationDao().insert(p.organization)
            if (p.accounts.isNotEmpty()) db.cashAccountDao().insertAll(p.accounts)
            if (p.categories.isNotEmpty()) db.categoryDao().insertAll(p.categories)
            if (p.activities.isNotEmpty()) db.activityDao().insertAll(p.activities)
            if (p.budgetItems.isNotEmpty()) db.activityBudgetItemDao().insertAll(p.budgetItems)
            if (p.transactions.isNotEmpty()) {
                // Insert transactions without replacesTransactionId first, then replacements, to satisfy self-FK
                val baseTxs = p.transactions.filter { it.replacesTransactionId == null }
                val replTxs = p.transactions.filter { it.replacesTransactionId != null }
                if (baseTxs.isNotEmpty()) db.cashTransactionDao().insertAll(baseTxs)
                if (replTxs.isNotEmpty()) db.cashTransactionDao().insertAll(replTxs)
            }
            if (p.ledgerEntries.isNotEmpty()) db.ledgerEntryDao().insertAll(p.ledgerEntries)
            if (p.members.isNotEmpty()) db.memberDao().insertAll(p.members)
            if (p.duesTypes.isNotEmpty()) db.duesTypeDao().insertAll(p.duesTypes)
            if (p.duesBills.isNotEmpty()) db.duesBillDao().insertAll(p.duesBills)
            if (p.duesPayments.isNotEmpty()) db.duesPaymentDao().insertAll(p.duesPayments)
            if (p.cashCounts.isNotEmpty()) db.cashCountDao().insertAll(p.cashCounts)
            if (p.bookPeriods.isNotEmpty()) db.bookPeriodDao().insertAll(p.bookPeriods)
            if (p.periodEvents.isNotEmpty()) db.periodEventDao().insertAll(p.periodEvents)
            if (p.auditLogs.isNotEmpty()) db.auditLogDao().insertAll(p.auditLogs)
        }
    }

    private data class ParsedBackupEntities(
        val organization: OrganizationEntity,
        val accounts: List<CashAccountEntity>,
        val categories: List<CategoryEntity>,
        val activities: List<ActivityEntity>,
        val budgetItems: List<ActivityBudgetItemEntity>,
        val transactions: List<CashTransactionEntity>,
        val ledgerEntries: List<LedgerEntryEntity>,
        val members: List<MemberEntity>,
        val duesTypes: List<DuesTypeEntity>,
        val duesBills: List<DuesBillEntity>,
        val duesPayments: List<DuesPaymentEntity>,
        val cashCounts: List<CashCountEntity>,
        val bookPeriods: List<BookPeriodEntity>,
        val periodEvents: List<PeriodEventEntity>,
        val auditLogs: List<AuditLogEntity>
    )

    private fun parseAllEntities(data: JSONObject): ParsedBackupEntities {
        val orgObj = data.getJSONObject("organization")
        val org = OrganizationEntity(
            id = orgObj.getString("id"),
            name = orgObj.getString("name"),
            treasurerName = orgObj.getString("treasurerName"),
            region = orgObj.optNullableString("region"),
            address = orgObj.optNullableString("address"),
            contact = orgObj.optNullableString("contact"),
            currencyCode = orgObj.optString("currencyCode", "IDR"),
            cutOffDate = orgObj.getString("cutOffDate"),
            pinHash = orgObj.optNullableString("pinHash"),
            pinSalt = orgObj.optNullableString("pinSalt"),
            lastBackupAt = orgObj.optNullableLong("lastBackupAt"),
            createdAt = orgObj.getLong("createdAt"),
            updatedAt = orgObj.getLong("updatedAt")
        )

        val accounts = data.optJSONArray("cash_accounts").toList { o ->
            CashAccountEntity(
                id = o.getString("id"),
                organizationId = o.getString("organizationId"),
                name = o.getString("name"),
                type = o.getString("type"),
                isActive = o.getBoolean("isActive"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt"),
                archivedAt = o.optNullableLong("archivedAt")
            )
        }

        val categories = data.optJSONArray("categories").toList { o ->
            CategoryEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                direction = o.getString("direction"),
                isSystem = o.getBoolean("isSystem"),
                isActive = o.getBoolean("isActive"),
                sortOrder = o.getInt("sortOrder"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt")
            )
        }

        val activities = data.optJSONArray("activities").toList { o ->
            ActivityEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                description = o.optNullableString("description"),
                location = o.optNullableString("location"),
                startDate = o.optNullableString("startDate"),
                endDate = o.optNullableString("endDate"),
                status = o.getString("status"),
                personInCharge = o.optNullableString("personInCharge"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt")
            )
        }

        val budgetItems = data.optJSONArray("activity_budget_items").toList { o ->
            val amt = o.getLong("plannedAmount")
            require(amt >= 0L) { "Nominal RAB tidak boleh negatif" }
            ActivityBudgetItemEntity(
                id = o.getString("id"),
                activityId = o.getString("activityId"),
                name = o.getString("name"),
                plannedAmount = amt,
                categoryId = o.optNullableString("categoryId"),
                notes = o.optNullableString("notes")
            )
        }

        val transactions = data.optJSONArray("cash_transactions").toList { o ->
            val amt = o.getLong("amount")
            require(amt > 0L) { "Nominal transaksi harus positif" }
            CashTransactionEntity(
                id = o.getString("id"),
                code = o.getString("code"),
                type = o.getString("type"),
                purpose = o.getString("purpose"),
                status = o.getString("status"),
                categoryId = o.optNullableString("categoryId"),
                activityId = o.optNullableString("activityId"),
                transactionDate = o.getString("transactionDate"),
                amount = amt,
                counterparty = o.optNullableString("counterparty"),
                description = o.getString("description"),
                notes = o.optNullableString("notes"),
                idempotencyKey = o.optNullableString("idempotencyKey"),
                replacesTransactionId = o.optNullableString("replacesTransactionId"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt"),
                postedAt = o.optNullableLong("postedAt"),
                voidedAt = o.optNullableLong("voidedAt"),
                voidReason = o.optNullableString("voidReason")
            )
        }

        val ledgerEntries = data.optJSONArray("ledger_entries").toList { o ->
            val amt = o.getLong("amount")
            require(amt > 0L) { "Nominal ledger harus positif" }
            LedgerEntryEntity(
                id = o.getString("id"),
                transactionId = o.getString("transactionId"),
                accountId = o.getString("accountId"),
                direction = o.getString("direction"),
                amount = amt,
                createdAt = o.getLong("createdAt")
            )
        }

        val members = data.optJSONArray("members").toList { o ->
            MemberEntity(
                id = o.getString("id"),
                memberNumber = o.optNullableString("memberNumber"),
                fullName = o.getString("fullName"),
                phone = o.optNullableString("phone"),
                address = o.optNullableString("address"),
                joinedOn = o.optNullableString("joinedOn"),
                status = o.getString("status"),
                notes = o.optNullableString("notes"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt"),
                archivedAt = o.optNullableLong("archivedAt")
            )
        }

        val duesTypes = data.optJSONArray("dues_types").toList { o ->
            DuesTypeEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                defaultAmount = o.getLong("defaultAmount"),
                frequency = o.getString("frequency"),
                dueDay = if (o.isNull("dueDay")) null else o.optInt("dueDay"),
                isActive = o.getBoolean("isActive"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt")
            )
        }

        val duesBills = data.optJSONArray("dues_bills").toList { o ->
            DuesBillEntity(
                id = o.getString("id"),
                memberId = o.getString("memberId"),
                duesTypeId = o.getString("duesTypeId"),
                periodKey = o.getString("periodKey"),
                amountSnapshot = o.getLong("amountSnapshot"),
                dueDate = o.optNullableString("dueDate"),
                waivedAt = o.optNullableLong("waivedAt"),
                waiveReason = o.optNullableString("waiveReason"),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt")
            )
        }

        val duesPayments = data.optJSONArray("dues_payments").toList { o ->
            DuesPaymentEntity(
                id = o.getString("id"),
                billId = o.getString("billId"),
                transactionId = o.getString("transactionId"),
                accountId = o.getString("accountId"),
                amount = o.getLong("amount"),
                status = o.getString("status"),
                paidAt = o.getLong("paidAt"),
                receiptCode = o.getString("receiptCode"),
                createdAt = o.getLong("createdAt")
            )
        }

        val cashCounts = data.optJSONArray("cash_counts").toList { o ->
            CashCountEntity(
                id = o.getString("id"),
                accountId = o.getString("accountId"),
                countDate = o.getString("countDate"),
                systemAmount = o.getLong("systemAmount"),
                physicalAmount = o.getLong("physicalAmount"),
                differenceAmount = o.getLong("differenceAmount"),
                reason = o.optNullableString("reason"),
                adjustmentTransactionId = o.optNullableString("adjustmentTransactionId"),
                createdAt = o.getLong("createdAt")
            )
        }

        val bookPeriods = data.optJSONArray("book_periods").toList { o ->
            BookPeriodEntity(
                id = o.getString("id"),
                periodKey = o.getString("periodKey"),
                startDate = o.getString("startDate"),
                endDate = o.getString("endDate"),
                status = o.getString("status"),
                revision = o.getInt("revision"),
                snapshotJson = o.optNullableString("snapshotJson"),
                closedAt = o.optNullableLong("closedAt"),
                createdAt = o.getLong("createdAt")
            )
        }

        val periodEvents = data.optJSONArray("period_events").toList { o ->
            PeriodEventEntity(
                id = o.getString("id"),
                periodId = o.getString("periodId"),
                eventType = o.getString("eventType"),
                reason = o.optNullableString("reason"),
                snapshotRevision = if (o.isNull("snapshotRevision")) null else o.optInt("snapshotRevision"),
                createdAt = o.getLong("createdAt")
            )
        }

        val auditLogs = data.optJSONArray("audit_logs").toList { o ->
            AuditLogEntity(
                id = o.getString("id"),
                action = o.getString("action"),
                entityType = o.getString("entityType"),
                entityId = o.getString("entityId"),
                summary = o.getString("summary"),
                reason = o.optNullableString("reason"),
                metadataJson = o.optNullableString("metadataJson"),
                createdAt = o.getLong("createdAt")
            )
        }

        return ParsedBackupEntities(
            organization = org,
            accounts = accounts,
            categories = categories,
            activities = activities,
            budgetItems = budgetItems,
            transactions = transactions,
            ledgerEntries = ledgerEntries,
            members = members,
            duesTypes = duesTypes,
            duesBills = duesBills,
            duesPayments = duesPayments,
            cashCounts = cashCounts,
            bookPeriods = bookPeriods,
            periodEvents = periodEvents,
            auditLogs = auditLogs
        )
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key) || !has(key)) null else optLong(key)

    private fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).map { mapper(getJSONObject(it)) }
    }

    // region Entity -> JSON serializers
    private fun OrganizationEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("treasurerName", treasurerName)
        put("region", region); put("address", address); put("contact", contact)
        put("currencyCode", currencyCode); put("cutOffDate", cutOffDate)
        put("pinHash", pinHash); put("pinSalt", pinSalt); put("lastBackupAt", lastBackupAt)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun CashAccountEntity.toJson() = JSONObject().apply {
        put("id", id); put("organizationId", organizationId); put("name", name)
        put("type", type); put("isActive", isActive)
        put("createdAt", createdAt); put("updatedAt", updatedAt); put("archivedAt", archivedAt)
    }

    private fun CategoryEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("direction", direction)
        put("isSystem", isSystem); put("isActive", isActive); put("sortOrder", sortOrder)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun ActivityEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("description", description)
        put("location", location); put("startDate", startDate); put("endDate", endDate)
        put("status", status); put("personInCharge", personInCharge)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun ActivityBudgetItemEntity.toJson() = JSONObject().apply {
        put("id", id); put("activityId", activityId); put("name", name)
        put("plannedAmount", plannedAmount); put("categoryId", categoryId); put("notes", notes)
    }

    private fun CashTransactionEntity.toJson() = JSONObject().apply {
        put("id", id); put("code", code); put("type", type); put("purpose", purpose)
        put("status", status); put("categoryId", categoryId); put("activityId", activityId)
        put("transactionDate", transactionDate); put("amount", amount)
        put("counterparty", counterparty); put("description", description); put("notes", notes)
        put("idempotencyKey", idempotencyKey); put("replacesTransactionId", replacesTransactionId)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
        put("postedAt", postedAt); put("voidedAt", voidedAt); put("voidReason", voidReason)
    }

    private fun LedgerEntryEntity.toJson() = JSONObject().apply {
        put("id", id); put("transactionId", transactionId); put("accountId", accountId)
        put("direction", direction); put("amount", amount); put("createdAt", createdAt)
    }

    private fun MemberEntity.toJson() = JSONObject().apply {
        put("id", id); put("memberNumber", memberNumber); put("fullName", fullName)
        put("phone", phone); put("address", address); put("joinedOn", joinedOn)
        put("status", status); put("notes", notes)
        put("createdAt", createdAt); put("updatedAt", updatedAt); put("archivedAt", archivedAt)
    }

    private fun DuesTypeEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("defaultAmount", defaultAmount)
        put("frequency", frequency); put("dueDay", dueDay); put("isActive", isActive)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun DuesBillEntity.toJson() = JSONObject().apply {
        put("id", id); put("memberId", memberId); put("duesTypeId", duesTypeId)
        put("periodKey", periodKey); put("amountSnapshot", amountSnapshot)
        put("dueDate", dueDate); put("waivedAt", waivedAt); put("waiveReason", waiveReason)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun DuesPaymentEntity.toJson() = JSONObject().apply {
        put("id", id); put("billId", billId); put("transactionId", transactionId)
        put("accountId", accountId); put("amount", amount); put("status", status)
        put("paidAt", paidAt); put("receiptCode", receiptCode); put("createdAt", createdAt)
    }

    private fun CashCountEntity.toJson() = JSONObject().apply {
        put("id", id); put("accountId", accountId); put("countDate", countDate)
        put("systemAmount", systemAmount); put("physicalAmount", physicalAmount)
        put("differenceAmount", differenceAmount); put("reason", reason)
        put("adjustmentTransactionId", adjustmentTransactionId); put("createdAt", createdAt)
    }

    private fun BookPeriodEntity.toJson() = JSONObject().apply {
        put("id", id); put("periodKey", periodKey); put("startDate", startDate)
        put("endDate", endDate); put("status", status); put("revision", revision)
        put("snapshotJson", snapshotJson); put("closedAt", closedAt); put("createdAt", createdAt)
    }

    private fun PeriodEventEntity.toJson() = JSONObject().apply {
        put("id", id); put("periodId", periodId); put("eventType", eventType)
        put("reason", reason); put("snapshotRevision", snapshotRevision); put("createdAt", createdAt)
    }

    private fun AuditLogEntity.toJson() = JSONObject().apply {
        put("id", id); put("action", action); put("entityType", entityType)
        put("entityId", entityId); put("summary", summary); put("reason", reason)
        put("metadataJson", metadataJson); put("createdAt", createdAt)
    }
    // endregion
}

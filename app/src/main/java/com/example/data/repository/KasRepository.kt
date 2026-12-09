package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.AppDatabase
import com.example.data.dao.PostedLedgerMovementRow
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
import com.example.domain.financial.AccountBalanceInput
import com.example.domain.financial.BalanceCalculator
import com.example.domain.financial.FinancialReportCalculator
import com.example.domain.financial.LedgerEntryInput
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.MoneyParser
import com.example.domain.financial.PostedLedgerMovement
import com.example.domain.financial.SafeMoneyMath
import com.example.domain.financial.TransactionBalanceInput
import com.example.domain.model.AccountType
import com.example.domain.model.ActivityStatus
import com.example.domain.model.CashTransactionType
import com.example.domain.model.CategoryDirection
import com.example.domain.model.DomainError
import com.example.domain.model.DomainResult
import com.example.domain.model.DuesFrequency
import com.example.domain.model.LedgerDirection
import com.example.domain.model.MemberStatus
import com.example.domain.model.PeriodEventType
import com.example.domain.model.PeriodStatus
import com.example.domain.model.TransactionPurpose
import com.example.domain.model.TransactionStatus
import com.example.utils.DateUtils
import com.example.utils.PinHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

data class LegacyImportSummary(
    val importedCount: Int,
    val skippedDuplicateCount: Int,
    val skippedInvalidCount: Int
)

class KasRepository(private val db: AppDatabase) {

    private val orgDao = db.organizationDao()
    private val accountDao = db.cashAccountDao()
    private val categoryDao = db.categoryDao()
    private val txDao = db.cashTransactionDao()
    private val ledgerDao = db.ledgerEntryDao()
    private val memberDao = db.memberDao()
    private val duesTypeDao = db.duesTypeDao()
    private val duesBillDao = db.duesBillDao()
    private val duesPaymentDao = db.duesPaymentDao()
    private val activityDao = db.activityDao()
    private val budgetItemDao = db.activityBudgetItemDao()
    private val cashCountDao = db.cashCountDao()
    private val periodDao = db.bookPeriodDao()
    private val periodEventDao = db.periodEventDao()
    private val auditDao = db.auditLogDao()
    private val legacyDao = db.legacyPersonalDao()

    // region Observable Flows
    val organization: Flow<OrganizationEntity?> = orgDao.observeOrganization()
    val accounts: Flow<List<CashAccountEntity>> = accountDao.observeAll()
    val categories: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val transactions: Flow<List<CashTransactionEntity>> = txDao.observeAll()
    val ledgerEntries: Flow<List<LedgerEntryEntity>> = ledgerDao.observeAll()
    val postedMovements: Flow<List<PostedLedgerMovementRow>> = ledgerDao.observeAllPostedMovements()
    val members: Flow<List<MemberEntity>> = memberDao.observeAll()
    val duesTypes: Flow<List<DuesTypeEntity>> = duesTypeDao.observeAll()
    val duesBills: Flow<List<DuesBillEntity>> = duesBillDao.observeAll()
    val duesPayments: Flow<List<DuesPaymentEntity>> = duesPaymentDao.observeAll()
    val activities: Flow<List<ActivityEntity>> = activityDao.observeAll()
    val budgetItems: Flow<List<ActivityBudgetItemEntity>> = budgetItemDao.observeAll()
    val cashCounts: Flow<List<CashCountEntity>> = cashCountDao.observeAll()
    val bookPeriods: Flow<List<BookPeriodEntity>> = periodDao.observeAll()
    val periodEvents: Flow<List<PeriodEventEntity>> = periodEventDao.observeAll()
    val auditLogs: Flow<List<AuditLogEntity>> = auditDao.observeAll()
    val legacyBooks: Flow<List<LegacyPersonalBookEntity>> = legacyDao.observeLegacyBooks()
    val legacyTransactions: Flow<List<LegacyPersonalTransactionEntity>> = legacyDao.observeLegacyTransactions()
    // endregion

    // region Organization Setup & Profile
    suspend fun getOrganizationSync(): OrganizationEntity? = withContext(Dispatchers.IO) {
        orgDao.getOrganizationSync()
    }

    suspend fun setupOrganization(
        name: String,
        treasurerName: String,
        primaryAccountName: String = "Kas Tunai",
        primaryAccountType: AccountType = AccountType.CASH,
        openingBalance: Long = 0L,
        cutOffDate: String = DateUtils.yesterdayIso(),
        pinOptional: String? = null
    ): DomainResult<OrganizationEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val cleanTreasurer = treasurerName.trim()
        val cleanAccName = primaryAccountName.trim().ifEmpty { "Kas Tunai" }

        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(
                DomainError.ValidationError("Nama Karang Taruna wajib diisi.", mapOf("name" to "Wajib diisi"))
            )
        }
        if (cleanTreasurer.isEmpty()) {
            return@withContext DomainResult.Failure(
                DomainError.ValidationError("Nama Bendahara wajib diisi.", mapOf("treasurerName" to "Wajib diisi"))
            )
        }
        if (!DateUtils.isValidIsoDate(cutOffDate)) {
            return@withContext DomainResult.Failure(
                DomainError.ValidationError("Format tanggal cut-off tidak valid (gunakan YYYY-MM-DD).")
            )
        }
        val balCheck = SafeMoneyMath.validateNonNegativeAmount(openingBalance, "openingBalance")
        if (balCheck is DomainResult.Failure) return@withContext balCheck

        val cleanPin = pinOptional?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanPin != null && (cleanPin.length < 4 || !cleanPin.all { it.isDigit() })) {
            return@withContext DomainResult.Failure(
                DomainError.ValidationError("PIN minimal 4 digit angka.")
            )
        }

        try {
            val org = db.withTransaction {
                val existing = orgDao.getOrganizationSync()
                if (existing != null) {
                    throw DomainException(DomainError.DuplicateEntity("Organisasi sudah pernah dibuat."))
                }

                val now = System.currentTimeMillis()
                val orgId = newId()
                val (pinHash, pinSalt) = if (cleanPin != null) PinHasher.hashPin(cleanPin) else (null to null)

                val entity = OrganizationEntity(
                    id = orgId,
                    name = cleanName,
                    treasurerName = cleanTreasurer,
                    currencyCode = "IDR",
                    cutOffDate = cutOffDate,
                    pinHash = pinHash,
                    pinSalt = pinSalt,
                    createdAt = now,
                    updatedAt = now
                )
                orgDao.insert(entity)

                // Seed default Karang Taruna categories
                seedDefaultCategories(now)

                // Primary cash account
                val accountId = newId()
                accountDao.insert(
                    CashAccountEntity(
                        id = accountId,
                        organizationId = orgId,
                        name = cleanAccName,
                        type = primaryAccountType.name,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )

                // Optional Opening Balance (> 0 only)
                if (openingBalance > 0L) {
                    val txId = newId()
                    val code = generateTxCode("OB", cutOffDate)
                    val tx = CashTransactionEntity(
                        id = txId,
                        code = code,
                        type = CashTransactionType.OPENING_BALANCE.name,
                        purpose = TransactionPurpose.OPENING_BALANCE.name,
                        status = TransactionStatus.POSTED.name,
                        categoryId = null,
                        activityId = null,
                        transactionDate = cutOffDate,
                        amount = openingBalance,
                        description = "Saldo Awal Kas ($cleanAccName)",
                        createdAt = now,
                        updatedAt = now,
                        postedAt = now
                    )
                    val ledger = LedgerEntryEntity(
                        id = newId(),
                        transactionId = txId,
                        accountId = accountId,
                        direction = LedgerDirection.IN.name,
                        amount = openingBalance,
                        createdAt = now
                    )
                    val structureCheck = BalanceCalculator.validateLedgerStructure(
                        CashTransactionType.OPENING_BALANCE,
                        openingBalance,
                        listOf(ledger.toInput())
                    )
                    if (structureCheck is DomainResult.Failure) {
                        throw DomainException(structureCheck.error)
                    }
                    txDao.insert(tx)
                    ledgerDao.insert(ledger)
                }

                logAudit(
                    action = "ORG_SETUP",
                    entityType = "ORGANIZATION",
                    entityId = orgId,
                    summary = "Setup organisasi $cleanName (Bendahara: $cleanTreasurer, Saldo awal: ${MoneyFormatter.format(openingBalance)})",
                    now = now
                )
                entity
            }
            DomainResult.Success(org)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal menyimpan setup organisasi."))
        }
    }

    suspend fun updateOrganizationProfile(
        name: String,
        treasurerName: String,
        region: String?,
        address: String?,
        contact: String?
    ): DomainResult<OrganizationEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val cleanTreasurer = treasurerName.trim()
        if (cleanName.isEmpty() || cleanTreasurer.isEmpty()) {
            return@withContext DomainResult.Failure(
                DomainError.ValidationError("Nama Karang Taruna dan Nama Bendahara wajib diisi.")
            )
        }
        try {
            val updated = db.withTransaction {
                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))
                val now = System.currentTimeMillis()
                val next = org.copy(
                    name = cleanName,
                    treasurerName = cleanTreasurer,
                    region = region?.trim()?.takeIf { it.isNotEmpty() },
                    address = address?.trim()?.takeIf { it.isNotEmpty() },
                    contact = contact?.trim()?.takeIf { it.isNotEmpty() },
                    updatedAt = now
                )
                orgDao.update(next)
                logAudit("ORG_UPDATE", "ORGANIZATION", org.id, "Profil organisasi diperbarui ($cleanName)", now = now)
                next
            }
            DomainResult.Success(updated)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal memperbarui profil organisasi."))
        }
    }

    suspend fun updatePin(newPin: String?): DomainResult<Unit> = withContext(Dispatchers.IO) {
        val cleanPin = newPin?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanPin != null && (cleanPin.length < 4 || !cleanPin.all { it.isDigit() })) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("PIN minimal 4 digit angka."))
        }
        try {
            db.withTransaction {
                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))
                val now = System.currentTimeMillis()
                val (hash, salt) = if (cleanPin != null) PinHasher.hashPin(cleanPin) else (null to null)
                orgDao.update(org.copy(pinHash = hash, pinSalt = salt, updatedAt = now))
                logAudit(
                    action = if (cleanPin != null) "PIN_ENABLED" else "PIN_DISABLED",
                    entityType = "ORGANIZATION",
                    entityId = org.id,
                    summary = if (cleanPin != null) "PIN lokal diaktifkan/diperbarui" else "PIN lokal dinonaktifkan",
                    now = now
                )
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal memperbarui PIN."))
        }
    }

    suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.IO) {
        val org = orgDao.getOrganizationSync() ?: return@withContext true
        val hash = org.pinHash ?: return@withContext true
        val salt = org.pinSalt ?: return@withContext true
        PinHasher.verifyPin(pin, hash, salt)
    }

    suspend fun markBackupSuccess(timestamp: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val org = orgDao.getOrganizationSync() ?: return@withContext
        db.withTransaction {
            orgDao.updateLastBackupAt(org.id, timestamp)
            logAudit("BACKUP_EXPORTED", "ORGANIZATION", org.id, "Backup lokal berhasil disimpan", now = timestamp)
        }
    }
    // endregion

    // region Cash Accounts
    suspend fun createAccount(name: String, type: AccountType): DomainResult<CashAccountEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama akun kas wajib diisi."))
        }
        try {
            val acc = db.withTransaction {
                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))
                if (accountDao.getByName(cleanName) != null) {
                    throw DomainException(DomainError.DuplicateEntity("Akun kas '$cleanName' sudah ada."))
                }
                val now = System.currentTimeMillis()
                val entity = CashAccountEntity(
                    id = newId(),
                    organizationId = org.id,
                    name = cleanName,
                    type = type.name,
                    isActive = true,
                    createdAt = now,
                    updatedAt = now
                )
                accountDao.insert(entity)
                logAudit("ACCOUNT_CREATE", "CASH_ACCOUNT", entity.id, "Akun kas dibuat: $cleanName (${type.label})", now = now)
                entity
            }
            DomainResult.Success(acc)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal membuat akun kas."))
        }
    }

    suspend fun updateAccount(accountId: String, name: String, type: AccountType): DomainResult<CashAccountEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama akun kas wajib diisi."))
        }
        try {
            val updated = db.withTransaction {
                val existing = accountDao.getById(accountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun kas", accountId))
                val dup = accountDao.getByName(cleanName)
                if (dup != null && dup.id != accountId) {
                    throw DomainException(DomainError.DuplicateEntity("Nama akun kas '$cleanName' sudah digunakan."))
                }
                val now = System.currentTimeMillis()
                val next = existing.copy(name = cleanName, type = type.name, updatedAt = now)
                accountDao.update(next)
                logAudit("ACCOUNT_UPDATE", "CASH_ACCOUNT", accountId, "Akun kas diubah menjadi $cleanName (${type.label})", now = now)
                next
            }
            DomainResult.Success(updated)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal mengubah akun kas."))
        }
    }

    suspend fun setAccountActive(accountId: String, active: Boolean): DomainResult<Unit> = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val existing = accountDao.getById(accountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun kas", accountId))
                if (!active) {
                    val activeCount = accountDao.getAllSync().count { it.isActive }
                    if (activeCount <= 1 && existing.isActive) {
                        throw DomainException(DomainError.ValidationError("Minimal harus ada 1 akun kas aktif."))
                    }
                }
                val now = System.currentTimeMillis()
                accountDao.update(
                    existing.copy(
                        isActive = active,
                        archivedAt = if (active) null else now,
                        updatedAt = now
                    )
                )
                logAudit(
                    action = if (active) "ACCOUNT_ACTIVATE" else "ACCOUNT_ARCHIVE",
                    entityType = "CASH_ACCOUNT",
                    entityId = accountId,
                    summary = if (active) "Akun kas ${existing.name} diaktifkan kembali" else "Akun kas ${existing.name} diarsipkan",
                    now = now
                )
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal mengubah status akun kas."))
        }
    }
    // endregion

    // region Categories
    suspend fun createCategory(name: String, direction: CategoryDirection): DomainResult<CategoryEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama kategori wajib diisi."))
        }
        try {
            val cat = db.withTransaction {
                if (categoryDao.getByDirectionAndName(direction.name, cleanName) != null) {
                    throw DomainException(DomainError.DuplicateEntity("Kategori '$cleanName' sudah ada pada ${direction.label}."))
                }
                val now = System.currentTimeMillis()
                val sort = categoryDao.getAllSync().count { it.direction == direction.name } + 1
                val entity = CategoryEntity(
                    id = newId(),
                    name = cleanName,
                    direction = direction.name,
                    isSystem = false,
                    isActive = true,
                    sortOrder = sort,
                    createdAt = now,
                    updatedAt = now
                )
                categoryDao.insert(entity)
                logAudit("CATEGORY_CREATE", "CATEGORY", entity.id, "Kategori dibuat: $cleanName (${direction.label})", now = now)
                entity
            }
            DomainResult.Success(cat)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membuat kategori."))
        }
    }

    suspend fun setCategoryActive(categoryId: String, active: Boolean): DomainResult<Unit> = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val existing = categoryDao.getById(categoryId)
                    ?: throw DomainException(DomainError.EntityNotFound("Kategori", categoryId))
                val now = System.currentTimeMillis()
                categoryDao.update(existing.copy(isActive = active, updatedAt = now))
                logAudit(
                    action = if (active) "CATEGORY_ACTIVATE" else "CATEGORY_ARCHIVE",
                    entityType = "CATEGORY",
                    entityId = categoryId,
                    summary = if (active) "Kategori ${existing.name} diaktifkan" else "Kategori ${existing.name} dinonaktifkan",
                    now = now
                )
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal mengubah status kategori."))
        }
    }
    // endregion

    // region Transactions (Income, Expense, Transfer, Draft, Post, Void, Replace)
    suspend fun recordIncomeOrExpense(
        type: CashTransactionType,
        accountId: String,
        categoryId: String?,
        activityId: String? = null,
        transactionDate: String,
        amount: Long,
        counterparty: String? = null,
        description: String,
        notes: String? = null,
        saveAsDraft: Boolean = false,
        idempotencyKey: String? = null,
        replacesTransactionId: String? = null,
        purpose: TransactionPurpose = TransactionPurpose.OPERATIONAL
    ): DomainResult<CashTransactionEntity> = withContext(Dispatchers.IO) {
        if (type != CashTransactionType.INCOME && type != CashTransactionType.EXPENSE) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Jenis transaksi harus Kas Masuk atau Kas Keluar."))
        }
        val amtCheck = SafeMoneyMath.validatePositiveAmount(amount)
        if (amtCheck is DomainResult.Failure) return@withContext amtCheck
        if (!DateUtils.isValidIsoDate(transactionDate)) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Tanggal transaksi tidak valid."))
        }
        val cleanDesc = description.trim().ifEmpty { "-" }

        try {
            val saved = db.withTransaction {
                // Idempotency check
                if (!idempotencyKey.isNullOrBlank()) {
                    val existingByKey = txDao.getByIdempotencyKey(idempotencyKey)
                    if (existingByKey != null) return@withTransaction existingByKey
                }

                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))

                if (purpose == TransactionPurpose.OPERATIONAL && transactionDate <= org.cutOffDate) {
                    throw DomainException(DomainError.CutoffViolation(org.cutOffDate, transactionDate))
                }

                val closedPeriod = periodDao.getClosedPeriodCovering(transactionDate)
                if (closedPeriod != null) {
                    throw DomainException(DomainError.PeriodLocked(closedPeriod.periodKey, transactionDate))
                }

                val account = accountDao.getById(accountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun kas", accountId))
                if (!account.isActive) {
                    throw DomainException(DomainError.ValidationError("Akun kas '${account.name}' sedang diarsipkan dan tidak dapat menerima transaksi baru."))
                }

                if (categoryId != null) {
                    val cat = categoryDao.getById(categoryId)
                        ?: throw DomainException(DomainError.EntityNotFound("Kategori", categoryId))
                    if (!cat.isActive) {
                        throw DomainException(DomainError.ValidationError("Kategori '${cat.name}' sedang nonaktif."))
                    }
                    val expectedDir = if (type == CashTransactionType.INCOME) CategoryDirection.INCOME.name else CategoryDirection.EXPENSE.name
                    if (cat.direction != expectedDir) {
                        throw DomainException(DomainError.ValidationError("Kategori '${cat.name}' tidak sesuai dengan jenis transaksi ${type.label}."))
                    }
                }

                if (replacesTransactionId != null) {
                    val replaced = txDao.getById(replacesTransactionId)
                        ?: throw DomainException(DomainError.EntityNotFound("Transaksi asal", replacesTransactionId))
                    if (replaced.status != TransactionStatus.VOIDED.name) {
                        throw DomainException(DomainError.InvalidStateTransition("Transaksi pengganti hanya boleh merujuk transaksi yang sudah dibatalkan (VOIDED)."))
                    }
                }

                val now = System.currentTimeMillis()
                val txId = newId()
                val ledgerDir = if (type == CashTransactionType.INCOME) LedgerDirection.IN else LedgerDirection.OUT
                val ledgerId = newId()
                val status = if (saveAsDraft) TransactionStatus.DRAFT else TransactionStatus.POSTED

                val ledgerEntry = LedgerEntryEntity(
                    id = ledgerId,
                    transactionId = txId,
                    accountId = accountId,
                    direction = ledgerDir.name,
                    amount = amount,
                    createdAt = now
                )

                val structCheck = BalanceCalculator.validateLedgerStructure(type, amount, listOf(ledgerEntry.toInput()))
                if (structCheck is DomainResult.Failure) {
                    throw DomainException(structCheck.error)
                }

                // Chronological balance check when POSTED & EXPENSE
                if (status == TransactionStatus.POSTED && type == CashTransactionType.EXPENSE) {
                    val existingMovements = ledgerDao.getAllPostedMovementsSync().map { it.toDomain() }
                    val newMovement = PostedLedgerMovement(
                        entryId = ledgerId,
                        transactionId = txId,
                        accountId = accountId,
                        direction = LedgerDirection.OUT,
                        amount = amount,
                        transactionDate = transactionDate,
                        transactionType = type,
                        transactionCreatedAt = now
                    )
                    val chronoCheck = BalanceCalculator.validateChronologicalAccountBalance(
                        accountId = accountId,
                        accountName = account.name,
                        existingPostedMovements = existingMovements,
                        additionalMovements = listOf(newMovement)
                    )
                    if (chronoCheck is DomainResult.Failure) {
                        throw DomainException(chronoCheck.error)
                    }
                }

                val prefix = if (type == CashTransactionType.INCOME) "KM" else "KK"
                val tx = CashTransactionEntity(
                    id = txId,
                    code = generateTxCode(prefix, transactionDate),
                    type = type.name,
                    purpose = purpose.name,
                    status = status.name,
                    categoryId = categoryId,
                    activityId = activityId,
                    transactionDate = transactionDate,
                    amount = amount,
                    counterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() },
                    description = cleanDesc,
                    notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                    idempotencyKey = idempotencyKey?.takeIf { it.isNotBlank() },
                    replacesTransactionId = replacesTransactionId,
                    createdAt = now,
                    updatedAt = now,
                    postedAt = if (status == TransactionStatus.POSTED) now else null
                )
                txDao.insert(tx)
                ledgerDao.insert(ledgerEntry)

                val action = if (saveAsDraft) "TX_DRAFT_CREATE" else "TX_POST"
                logAudit(
                    action = action,
                    entityType = "CASH_TRANSACTION",
                    entityId = txId,
                    summary = "${type.label} ${MoneyFormatter.format(amount)} (${account.name}) - $cleanDesc",
                    now = now
                )
                tx
            }
            DomainResult.Success(saved)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal menyimpan transaksi."))
        }
    }

    suspend fun recordTransfer(
        sourceAccountId: String,
        destinationAccountId: String,
        transactionDate: String,
        amount: Long,
        description: String,
        notes: String? = null,
        idempotencyKey: String? = null,
        replacesTransactionId: String? = null
    ): DomainResult<CashTransactionEntity> = withContext(Dispatchers.IO) {
        val amtCheck = SafeMoneyMath.validatePositiveAmount(amount)
        if (amtCheck is DomainResult.Failure) return@withContext amtCheck
        if (!DateUtils.isValidIsoDate(transactionDate)) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Tanggal transfer tidak valid."))
        }
        if (sourceAccountId == destinationAccountId) {
            return@withContext DomainResult.Failure(
                DomainError.ValidationError("Akun kas asal dan tujuan harus berbeda.")
            )
        }
        val cleanDesc = description.trim().ifEmpty { "Transfer antar-akun kas" }

        try {
            val saved = db.withTransaction {
                if (!idempotencyKey.isNullOrBlank()) {
                    val existingByKey = txDao.getByIdempotencyKey(idempotencyKey)
                    if (existingByKey != null) return@withTransaction existingByKey
                }

                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))
                if (transactionDate <= org.cutOffDate) {
                    throw DomainException(DomainError.CutoffViolation(org.cutOffDate, transactionDate))
                }
                val closedPeriod = periodDao.getClosedPeriodCovering(transactionDate)
                if (closedPeriod != null) {
                    throw DomainException(DomainError.PeriodLocked(closedPeriod.periodKey, transactionDate))
                }

                val sourceAcc = accountDao.getById(sourceAccountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun asal", sourceAccountId))
                val destAcc = accountDao.getById(destinationAccountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun tujuan", destinationAccountId))
                if (!sourceAcc.isActive || !destAcc.isActive) {
                    throw DomainException(DomainError.ValidationError("Kedua akun kas untuk transfer harus aktif."))
                }

                val now = System.currentTimeMillis()
                val txId = newId()
                val outEntryId = newId()
                val inEntryId = newId()

                val outEntry = LedgerEntryEntity(
                    id = outEntryId,
                    transactionId = txId,
                    accountId = sourceAccountId,
                    direction = LedgerDirection.OUT.name,
                    amount = amount,
                    createdAt = now
                )
                val inEntry = LedgerEntryEntity(
                    id = inEntryId,
                    transactionId = txId,
                    accountId = destinationAccountId,
                    direction = LedgerDirection.IN.name,
                    amount = amount,
                    createdAt = now
                )

                val structCheck = BalanceCalculator.validateLedgerStructure(
                    CashTransactionType.TRANSFER,
                    amount,
                    listOf(outEntry.toInput(), inEntry.toInput())
                )
                if (structCheck is DomainResult.Failure) {
                    throw DomainException(structCheck.error)
                }

                val existingMovements = ledgerDao.getAllPostedMovementsSync().map { it.toDomain() }
                val outMovement = PostedLedgerMovement(
                    entryId = outEntryId,
                    transactionId = txId,
                    accountId = sourceAccountId,
                    direction = LedgerDirection.OUT,
                    amount = amount,
                    transactionDate = transactionDate,
                    transactionType = CashTransactionType.TRANSFER,
                    transactionCreatedAt = now
                )
                val chronoCheck = BalanceCalculator.validateChronologicalAccountBalance(
                    accountId = sourceAccountId,
                    accountName = sourceAcc.name,
                    existingPostedMovements = existingMovements,
                    additionalMovements = listOf(outMovement)
                )
                if (chronoCheck is DomainResult.Failure) {
                    throw DomainException(chronoCheck.error)
                }

                val tx = CashTransactionEntity(
                    id = txId,
                    code = generateTxCode("TRF", transactionDate),
                    type = CashTransactionType.TRANSFER.name,
                    purpose = TransactionPurpose.OPERATIONAL.name,
                    status = TransactionStatus.POSTED.name,
                    categoryId = null,
                    activityId = null,
                    transactionDate = transactionDate,
                    amount = amount,
                    counterparty = "${sourceAcc.name} → ${destAcc.name}",
                    description = cleanDesc,
                    notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                    idempotencyKey = idempotencyKey?.takeIf { it.isNotBlank() },
                    replacesTransactionId = replacesTransactionId,
                    createdAt = now,
                    updatedAt = now,
                    postedAt = now
                )
                txDao.insert(tx)
                ledgerDao.insertAll(listOf(outEntry, inEntry))

                logAudit(
                    action = "TX_TRANSFER",
                    entityType = "CASH_TRANSACTION",
                    entityId = txId,
                    summary = "Transfer ${MoneyFormatter.format(amount)} dari ${sourceAcc.name} ke ${destAcc.name}",
                    now = now
                )
                tx
            }
            DomainResult.Success(saved)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal menyimpan transfer."))
        }
    }

    suspend fun postDraftTransaction(transactionId: String): DomainResult<CashTransactionEntity> = withContext(Dispatchers.IO) {
        try {
            val posted = db.withTransaction {
                val tx = txDao.getById(transactionId)
                    ?: throw DomainException(DomainError.EntityNotFound("Transaksi", transactionId))
                if (tx.status != TransactionStatus.DRAFT.name) {
                    throw DomainException(DomainError.InvalidStateTransition("Hanya transaksi berstatus DRAFT yang dapat diposting."))
                }
                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))
                if (tx.transactionDate <= org.cutOffDate) {
                    throw DomainException(DomainError.CutoffViolation(org.cutOffDate, tx.transactionDate))
                }
                val closedPeriod = periodDao.getClosedPeriodCovering(tx.transactionDate)
                if (closedPeriod != null) {
                    throw DomainException(DomainError.PeriodLocked(closedPeriod.periodKey, tx.transactionDate))
                }

                val entries = ledgerDao.getByTransactionId(transactionId)
                val txType = CashTransactionType.valueOf(tx.type)
                val structCheck = BalanceCalculator.validateLedgerStructure(txType, tx.amount, entries.map { it.toInput() })
                if (structCheck is DomainResult.Failure) throw DomainException(structCheck.error)

                val existingMovements = ledgerDao.getAllPostedMovementsSync().map { it.toDomain() }
                for (entry in entries) {
                    val acc = accountDao.getById(entry.accountId)
                        ?: throw DomainException(DomainError.EntityNotFound("Akun kas", entry.accountId))
                    if (!acc.isActive) {
                        throw DomainException(DomainError.ValidationError("Akun kas '${acc.name}' sedang diarsipkan."))
                    }
                    if (entry.direction == LedgerDirection.OUT.name) {
                        val chrono = BalanceCalculator.validateChronologicalAccountBalance(
                            accountId = acc.id,
                            accountName = acc.name,
                            existingPostedMovements = existingMovements,
                            additionalMovements = listOf(
                                PostedLedgerMovement(
                                    entryId = entry.id,
                                    transactionId = tx.id,
                                    accountId = acc.id,
                                    direction = LedgerDirection.OUT,
                                    amount = entry.amount,
                                    transactionDate = tx.transactionDate,
                                    transactionType = txType,
                                    transactionCreatedAt = tx.createdAt
                                )
                            )
                        )
                        if (chrono is DomainResult.Failure) throw DomainException(chrono.error)
                    }
                }

                val now = System.currentTimeMillis()
                val next = tx.copy(status = TransactionStatus.POSTED.name, postedAt = now, updatedAt = now)
                txDao.update(next)
                logAudit("TX_DRAFT_POST", "CASH_TRANSACTION", tx.id, "Draft ${tx.code} diposting (${MoneyFormatter.format(tx.amount)})", now = now)
                next
            }
            DomainResult.Success(posted)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal memposting draft."))
        }
    }

    suspend fun deleteDraftTransaction(transactionId: String): DomainResult<Unit> = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val tx = txDao.getById(transactionId)
                    ?: throw DomainException(DomainError.EntityNotFound("Transaksi", transactionId))
                if (tx.status != TransactionStatus.DRAFT.name) {
                    throw DomainException(DomainError.InvalidStateTransition("Transaksi yang sudah diposting tidak boleh dihapus permanen. Gunakan Batalkan (Void)."))
                }
                ledgerDao.deleteByTransactionId(transactionId)
                txDao.delete(tx)
                logAudit("TX_DRAFT_DELETE", "CASH_TRANSACTION", transactionId, "Draft ${tx.code} dihapus", now = System.currentTimeMillis())
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal menghapus draft."))
        }
    }

    suspend fun voidTransaction(transactionId: String, reason: String): DomainResult<CashTransactionEntity> = withContext(Dispatchers.IO) {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Alasan pembatalan (void) wajib diisi."))
        }
        try {
            val voided = db.withTransaction {
                val tx = txDao.getById(transactionId)
                    ?: throw DomainException(DomainError.EntityNotFound("Transaksi", transactionId))
                if (tx.status != TransactionStatus.POSTED.name) {
                    throw DomainException(DomainError.InvalidStateTransition("Hanya transaksi POSTED yang dapat dibatalkan (void)."))
                }
                val closedPeriod = periodDao.getClosedPeriodCovering(tx.transactionDate)
                if (closedPeriod != null) {
                    throw DomainException(DomainError.PeriodLocked(closedPeriod.periodKey, tx.transactionDate))
                }

                // Ensure removing this transaction's IN entries does not cause negative balance on any account
                val entries = ledgerDao.getByTransactionId(transactionId)
                val existingMovements = ledgerDao.getAllPostedMovementsSync().map { it.toDomain() }
                for (entry in entries) {
                    if (entry.direction == LedgerDirection.IN.name) {
                        val acc = accountDao.getById(entry.accountId)
                        val chrono = BalanceCalculator.validateChronologicalAccountBalance(
                            accountId = entry.accountId,
                            accountName = acc?.name ?: "Akun",
                            existingPostedMovements = existingMovements,
                            excludedTransactionIds = setOf(transactionId)
                        )
                        if (chrono is DomainResult.Failure) throw DomainException(chrono.error)
                    }
                }

                val now = System.currentTimeMillis()
                val next = tx.copy(
                    status = TransactionStatus.VOIDED.name,
                    voidedAt = now,
                    voidReason = cleanReason,
                    updatedAt = now
                )
                txDao.update(next)

                // If linked to a dues payment, void the payment atomically so bill status recalculates
                val linkedPayment = duesPaymentDao.getByTransactionId(transactionId)
                if (linkedPayment != null && linkedPayment.status == TransactionStatus.POSTED.name) {
                    duesPaymentDao.update(linkedPayment.copy(status = TransactionStatus.VOIDED.name))
                }

                logAudit(
                    action = "TX_VOID",
                    entityType = "CASH_TRANSACTION",
                    entityId = transactionId,
                    summary = "Transaksi ${tx.code} (${MoneyFormatter.format(tx.amount)}) dibatalkan",
                    reason = cleanReason,
                    now = now
                )
                next
            }
            DomainResult.Success(voided)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal membatalkan transaksi."))
        }
    }
    // endregion

    // region Members & Dues
    suspend fun createMember(
        fullName: String,
        memberNumber: String? = null,
        phone: String? = null,
        address: String? = null,
        joinedOn: String? = DateUtils.todayIso(),
        notes: String? = null
    ): DomainResult<MemberEntity> = withContext(Dispatchers.IO) {
        val cleanName = fullName.trim()
        val cleanNum = memberNumber?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama lengkap anggota wajib diisi."))
        }
        try {
            val saved = db.withTransaction {
                if (cleanNum != null && memberDao.getByMemberNumber(cleanNum) != null) {
                    throw DomainException(DomainError.DuplicateEntity("Nomor anggota '$cleanNum' sudah digunakan."))
                }
                val now = System.currentTimeMillis()
                val entity = MemberEntity(
                    id = newId(),
                    memberNumber = cleanNum,
                    fullName = cleanName,
                    phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                    address = address?.trim()?.takeIf { it.isNotEmpty() },
                    joinedOn = joinedOn?.takeIf { DateUtils.isValidIsoDate(it) },
                    status = MemberStatus.ACTIVE.name,
                    notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                    createdAt = now,
                    updatedAt = now
                )
                memberDao.insert(entity)
                logAudit("MEMBER_CREATE", "MEMBER", entity.id, "Anggota ditambahkan: $cleanName", now = now)
                entity
            }
            DomainResult.Success(saved)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal menambahkan anggota."))
        }
    }

    suspend fun setMemberStatus(memberId: String, status: MemberStatus): DomainResult<Unit> = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val existing = memberDao.getById(memberId)
                    ?: throw DomainException(DomainError.EntityNotFound("Anggota", memberId))
                val now = System.currentTimeMillis()
                memberDao.update(
                    existing.copy(
                        status = status.name,
                        archivedAt = if (status == MemberStatus.INACTIVE) now else null,
                        updatedAt = now
                    )
                )
                logAudit(
                    action = "MEMBER_STATUS",
                    entityType = "MEMBER",
                    entityId = memberId,
                    summary = "Status anggota ${existing.fullName} diubah menjadi ${status.label}",
                    now = now
                )
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal mengubah status anggota."))
        }
    }

    suspend fun createDuesType(
        name: String,
        defaultAmount: Long,
        frequency: DuesFrequency = DuesFrequency.MONTHLY,
        dueDay: Int? = 10
    ): DomainResult<DuesTypeEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama jenis iuran wajib diisi."))
        }
        val amtCheck = SafeMoneyMath.validatePositiveAmount(defaultAmount)
        if (amtCheck is DomainResult.Failure) return@withContext amtCheck
        try {
            val saved = db.withTransaction {
                val now = System.currentTimeMillis()
                val entity = DuesTypeEntity(
                    id = newId(),
                    name = cleanName,
                    defaultAmount = defaultAmount,
                    frequency = frequency.name,
                    dueDay = dueDay?.coerceIn(1, 28),
                    isActive = true,
                    createdAt = now,
                    updatedAt = now
                )
                duesTypeDao.insert(entity)
                logAudit("DUES_TYPE_CREATE", "DUES_TYPE", entity.id, "Jenis iuran dibuat: $cleanName (${MoneyFormatter.format(defaultAmount)})", now = now)
                entity
            }
            DomainResult.Success(saved)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membuat jenis iuran."))
        }
    }

    suspend fun generateBillsForPeriod(
        duesTypeId: String,
        periodKey: String,
        dueDate: String? = null
    ): DomainResult<Int> = withContext(Dispatchers.IO) {
        val cleanPeriod = periodKey.trim()
        if (cleanPeriod.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Periode tagihan wajib diisi (contoh: 2026-12)."))
        }
        try {
            val createdCount = db.withTransaction {
                val duesType = duesTypeDao.getById(duesTypeId)
                    ?: throw DomainException(DomainError.EntityNotFound("Jenis iuran", duesTypeId))
                if (!duesType.isActive) {
                    throw DomainException(DomainError.ValidationError("Jenis iuran '${duesType.name}' sedang nonaktif."))
                }
                val activeMembers = memberDao.getActiveSync()
                if (activeMembers.isEmpty()) {
                    throw DomainException(DomainError.ValidationError("Belum ada anggota aktif untuk dibuatkan tagihan."))
                }
                val now = System.currentTimeMillis()
                var count = 0
                for (member in activeMembers) {
                    val existing = duesBillDao.getByUniqueKey(member.id, duesTypeId, cleanPeriod)
                    if (existing == null) {
                        duesBillDao.insert(
                            DuesBillEntity(
                                id = newId(),
                                memberId = member.id,
                                duesTypeId = duesTypeId,
                                periodKey = cleanPeriod,
                                amountSnapshot = duesType.defaultAmount,
                                dueDate = dueDate?.takeIf { DateUtils.isValidIsoDate(it) },
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        count++
                    }
                }
                logAudit(
                    action = "DUES_GENERATE",
                    entityType = "DUES_TYPE",
                    entityId = duesTypeId,
                    summary = "Generate $count tagihan ${duesType.name} periode $cleanPeriod",
                    now = now
                )
                count
            }
            DomainResult.Success(createdCount)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membuat tagihan iuran."))
        }
    }

    /**
     * Pembayaran iuran penuh (amountOverride == null) atau parsial secara ATOMIK.
     * Mencegah pembayaran ganda melalui idempotencyKey dan re-check sisa tagihan di dalam withTransaction.
     */
    suspend fun payDuesBill(
        billId: String,
        accountId: String,
        amountOverride: Long? = null,
        transactionDate: String = DateUtils.todayIso(),
        idempotencyKey: String? = null
    ): DomainResult<DuesPaymentEntity> = withContext(Dispatchers.IO) {
        if (!DateUtils.isValidIsoDate(transactionDate)) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Tanggal pembayaran tidak valid."))
        }
        try {
            val payment = db.withTransaction {
                if (!idempotencyKey.isNullOrBlank()) {
                    val existingTx = txDao.getByIdempotencyKey(idempotencyKey)
                    if (existingTx != null) {
                        val existingPay = duesPaymentDao.getByTransactionId(existingTx.id)
                        if (existingPay != null) return@withTransaction existingPay
                    }
                }

                val org = orgDao.getOrganizationSync()
                    ?: throw DomainException(DomainError.EntityNotFound("Organisasi", "active"))
                if (transactionDate <= org.cutOffDate) {
                    throw DomainException(DomainError.CutoffViolation(org.cutOffDate, transactionDate))
                }
                val closedPeriod = periodDao.getClosedPeriodCovering(transactionDate)
                if (closedPeriod != null) {
                    throw DomainException(DomainError.PeriodLocked(closedPeriod.periodKey, transactionDate))
                }

                val bill = duesBillDao.getById(billId)
                    ?: throw DomainException(DomainError.EntityNotFound("Tagihan iuran", billId))
                if (bill.waivedAt != null) {
                    throw DomainException(DomainError.InvalidStateTransition("Tagihan ini sudah dibebaskan (WAIVED)."))
                }

                val account = accountDao.getById(accountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun kas", accountId))
                if (!account.isActive) {
                    throw DomainException(DomainError.ValidationError("Akun kas '${account.name}' sedang diarsipkan."))
                }

                val alreadyPaid = duesPaymentDao.getPostedPaidSumForBill(billId)
                val remaining = SafeMoneyMath.subtractExact(bill.amountSnapshot, alreadyPaid)
                if (remaining <= 0L) {
                    throw DomainException(DomainError.InvalidStateTransition("Tagihan ini sudah lunas."))
                }

                val payAmount = amountOverride ?: remaining
                if (payAmount <= 0L) {
                    throw DomainException(DomainError.ValidationError("Nominal pembayaran harus lebih dari Rp0."))
                }
                if (payAmount > remaining) {
                    throw DomainException(
                        DomainError.ValidationError("Nominal pembayaran (${MoneyFormatter.format(payAmount)}) melebihi sisa tagihan (${MoneyFormatter.format(remaining)}).")
                    )
                }

                val member = memberDao.getById(bill.memberId)
                val duesType = duesTypeDao.getById(bill.duesTypeId)
                val iuranCategory = categoryDao.getByDirectionAndName(CategoryDirection.INCOME.name, "Iuran Anggota")

                val now = System.currentTimeMillis()
                val txId = newId()
                val tx = CashTransactionEntity(
                    id = txId,
                    code = generateTxCode("IUR", transactionDate),
                    type = CashTransactionType.INCOME.name,
                    purpose = TransactionPurpose.DUES_PAYMENT.name,
                    status = TransactionStatus.POSTED.name,
                    categoryId = iuranCategory?.id,
                    activityId = null,
                    transactionDate = transactionDate,
                    amount = payAmount,
                    counterparty = member?.fullName,
                    description = "Iuran ${duesType?.name ?: ""} (${bill.periodKey}) - ${member?.fullName ?: ""}".trim(),
                    idempotencyKey = idempotencyKey?.takeIf { it.isNotBlank() },
                    createdAt = now,
                    updatedAt = now,
                    postedAt = now
                )
                val ledger = LedgerEntryEntity(
                    id = newId(),
                    transactionId = txId,
                    accountId = accountId,
                    direction = LedgerDirection.IN.name,
                    amount = payAmount,
                    createdAt = now
                )
                val receiptCode = generateReceiptCode(transactionDate)
                val payEntity = DuesPaymentEntity(
                    id = newId(),
                    billId = billId,
                    transactionId = txId,
                    accountId = accountId,
                    amount = payAmount,
                    status = TransactionStatus.POSTED.name,
                    paidAt = now,
                    receiptCode = receiptCode,
                    createdAt = now
                )

                txDao.insert(tx)
                ledgerDao.insert(ledger)
                duesPaymentDao.insert(payEntity)

                logAudit(
                    action = "DUES_PAYMENT",
                    entityType = "DUES_BILL",
                    entityId = billId,
                    summary = "Pembayaran iuran ${member?.fullName ?: ""} ${MoneyFormatter.format(payAmount)} ($receiptCode)",
                    now = now
                )
                payEntity
            }
            DomainResult.Success(payment)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal memproses pembayaran iuran."))
        }
    }

    suspend fun waiveDuesBill(billId: String, reason: String): DomainResult<Unit> = withContext(Dispatchers.IO) {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Alasan pembebasan (waive) wajib diisi."))
        }
        try {
            db.withTransaction {
                val bill = duesBillDao.getById(billId)
                    ?: throw DomainException(DomainError.EntityNotFound("Tagihan iuran", billId))
                if (bill.waivedAt != null) {
                    throw DomainException(DomainError.InvalidStateTransition("Tagihan sudah dibebaskan."))
                }
                val paid = duesPaymentDao.getPostedPaidSumForBill(billId)
                if (paid > 0L) {
                    throw DomainException(DomainError.InvalidStateTransition("Tagihan yang sudah memiliki pembayaran tidak dapat di-waive."))
                }
                val now = System.currentTimeMillis()
                duesBillDao.update(bill.copy(waivedAt = now, waiveReason = cleanReason, updatedAt = now))
                logAudit("DUES_WAIVE", "DUES_BILL", billId, "Tagihan periode ${bill.periodKey} dibebaskan", reason = cleanReason, now = now)
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membebaskan tagihan."))
        }
    }

    suspend fun voidDuesPayment(paymentId: String, reason: String): DomainResult<Unit> = withContext(Dispatchers.IO) {
        val pay = duesPaymentDao.getById(paymentId)
            ?: return@withContext DomainResult.Failure(DomainError.EntityNotFound("Pembayaran iuran", paymentId))
        val res = voidTransaction(pay.transactionId, reason)
        return@withContext when (res) {
            is DomainResult.Success -> DomainResult.Success(Unit)
            is DomainResult.Failure -> res
        }
    }
    // endregion

    // region Activities & RAB
    suspend fun createActivity(
        name: String,
        description: String? = null,
        location: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        personInCharge: String? = null
    ): DomainResult<ActivityEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama kegiatan wajib diisi."))
        }
        try {
            val saved = db.withTransaction {
                val now = System.currentTimeMillis()
                val entity = ActivityEntity(
                    id = newId(),
                    name = cleanName,
                    description = description?.trim()?.takeIf { it.isNotEmpty() },
                    location = location?.trim()?.takeIf { it.isNotEmpty() },
                    startDate = startDate?.takeIf { DateUtils.isValidIsoDate(it) },
                    endDate = endDate?.takeIf { DateUtils.isValidIsoDate(it) },
                    status = ActivityStatus.PLANNED.name,
                    personInCharge = personInCharge?.trim()?.takeIf { it.isNotEmpty() },
                    createdAt = now,
                    updatedAt = now
                )
                activityDao.insert(entity)
                logAudit("ACTIVITY_CREATE", "ACTIVITY", entity.id, "Kegiatan dibuat: $cleanName", now = now)
                entity
            }
            DomainResult.Success(saved)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membuat kegiatan."))
        }
    }

    suspend fun updateActivityStatus(activityId: String, status: ActivityStatus): DomainResult<Unit> = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val existing = activityDao.getById(activityId)
                    ?: throw DomainException(DomainError.EntityNotFound("Kegiatan", activityId))
                val now = System.currentTimeMillis()
                activityDao.update(existing.copy(status = status.name, updatedAt = now))
                logAudit("ACTIVITY_STATUS", "ACTIVITY", activityId, "Status kegiatan ${existing.name} -> ${status.label}", now = now)
            }
            DomainResult.Success(Unit)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal mengubah status kegiatan."))
        }
    }

    suspend fun addBudgetItem(
        activityId: String,
        name: String,
        plannedAmount: Long,
        categoryId: String? = null,
        notes: String? = null
    ): DomainResult<ActivityBudgetItemEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Nama item RAB wajib diisi."))
        }
        val amtCheck = SafeMoneyMath.validateNonNegativeAmount(plannedAmount)
        if (amtCheck is DomainResult.Failure) return@withContext amtCheck
        try {
            val saved = db.withTransaction {
                val act = activityDao.getById(activityId)
                    ?: throw DomainException(DomainError.EntityNotFound("Kegiatan", activityId))
                val entity = ActivityBudgetItemEntity(
                    id = newId(),
                    activityId = activityId,
                    name = cleanName,
                    plannedAmount = plannedAmount,
                    categoryId = categoryId,
                    notes = notes?.trim()?.takeIf { it.isNotEmpty() }
                )
                budgetItemDao.insert(entity)
                logAudit("RAB_ITEM_ADD", "ACTIVITY", activityId, "RAB ${act.name}: +$cleanName (${MoneyFormatter.format(plannedAmount)})", now = System.currentTimeMillis())
                entity
            }
            DomainResult.Success(saved)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal menambahkan item RAB."))
        }
    }

    suspend fun deleteBudgetItem(item: ActivityBudgetItemEntity): DomainResult<Unit> = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                budgetItemDao.delete(item)
                logAudit("RAB_ITEM_DELETE", "ACTIVITY", item.activityId, "Item RAB dihapus: ${item.name}", now = System.currentTimeMillis())
            }
            DomainResult.Success(Unit)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal menghapus item RAB."))
        }
    }
    // endregion

    // region Cash Opname
    suspend fun recordCashCount(
        accountId: String,
        countDate: String,
        physicalAmount: Long,
        reason: String? = null,
        createAdjustment: Boolean = false
    ): DomainResult<CashCountEntity> = withContext(Dispatchers.IO) {
        if (!DateUtils.isValidIsoDate(countDate)) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Tanggal kas opname tidak valid."))
        }
        val physCheck = SafeMoneyMath.validateNonNegativeAmount(physicalAmount, "physicalAmount")
        if (physCheck is DomainResult.Failure) return@withContext physCheck

        try {
            val saved = db.withTransaction {
                val account = accountDao.getById(accountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun kas", accountId))
                val movements = ledgerDao.getAllPostedMovementsSync().map { it.toDomain() }
                val systemAmount = BalanceCalculator.calculateAccountBalanceAsOfDate(accountId, countDate, movements)
                val diff = SafeMoneyMath.subtractExact(physicalAmount, systemAmount)

                val cleanReason = reason?.trim()?.takeIf { it.isNotEmpty() }
                if (diff != 0L && cleanReason == null) {
                    throw DomainException(DomainError.ValidationError("Alasan selisih wajib diisi apabila terdapat selisih kas."))
                }

                val now = System.currentTimeMillis()
                var adjustmentTxId: String? = null

                if (createAdjustment && diff != 0L) {
                    val closedPeriod = periodDao.getClosedPeriodCovering(countDate)
                    if (closedPeriod != null) {
                        throw DomainException(DomainError.PeriodLocked(closedPeriod.periodKey, countDate))
                    }
                    val adjAmount = kotlin.math.abs(diff)
                    val txType = if (diff > 0L) CashTransactionType.INCOME else CashTransactionType.EXPENSE
                    val dir = if (diff > 0L) LedgerDirection.IN else LedgerDirection.OUT

                    val txId = newId()
                    val ledgerId = newId()
                    if (dir == LedgerDirection.OUT) {
                        val chrono = BalanceCalculator.validateChronologicalAccountBalance(
                            accountId = accountId,
                            accountName = account.name,
                            existingPostedMovements = movements,
                            additionalMovements = listOf(
                                PostedLedgerMovement(
                                    entryId = ledgerId,
                                    transactionId = txId,
                                    accountId = accountId,
                                    direction = LedgerDirection.OUT,
                                    amount = adjAmount,
                                    transactionDate = countDate,
                                    transactionType = txType,
                                    transactionCreatedAt = now
                                )
                            )
                        )
                        if (chrono is DomainResult.Failure) throw DomainException(chrono.error)
                    }

                    val tx = CashTransactionEntity(
                        id = txId,
                        code = generateTxCode("ADJ", countDate),
                        type = txType.name,
                        purpose = TransactionPurpose.CASH_ADJUSTMENT.name,
                        status = TransactionStatus.POSTED.name,
                        transactionDate = countDate,
                        amount = adjAmount,
                        description = "Penyesuaian Kas Opname (${account.name})",
                        notes = cleanReason,
                        createdAt = now,
                        updatedAt = now,
                        postedAt = now
                    )
                    val ledger = LedgerEntryEntity(
                        id = ledgerId,
                        transactionId = txId,
                        accountId = accountId,
                        direction = dir.name,
                        amount = adjAmount,
                        createdAt = now
                    )
                    txDao.insert(tx)
                    ledgerDao.insert(ledger)
                    adjustmentTxId = txId
                }

                val countEntity = CashCountEntity(
                    id = newId(),
                    accountId = accountId,
                    countDate = countDate,
                    systemAmount = systemAmount,
                    physicalAmount = physicalAmount,
                    differenceAmount = diff,
                    reason = cleanReason,
                    adjustmentTransactionId = adjustmentTxId,
                    createdAt = now
                )
                cashCountDao.insert(countEntity)

                logAudit(
                    action = if (adjustmentTxId != null) "CASH_COUNT_ADJUSTED" else "CASH_COUNT_RECORDED",
                    entityType = "CASH_COUNT",
                    entityId = countEntity.id,
                    summary = "Kas opname ${account.name} ($countDate): Sistem ${MoneyFormatter.format(systemAmount)}, Fisik ${MoneyFormatter.format(physicalAmount)}, Selisih ${MoneyFormatter.formatSigned(diff)}",
                    reason = cleanReason,
                    now = now
                )
                countEntity
            }
            DomainResult.Success(saved)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal menyimpan kas opname."))
        }
    }
    // endregion

    // region Book Periods (Tutup Buku)
    suspend fun closePeriod(
        periodKey: String,
        startDate: String,
        endDate: String
    ): DomainResult<BookPeriodEntity> = withContext(Dispatchers.IO) {
        val cleanKey = periodKey.trim()
        if (cleanKey.isEmpty() || !DateUtils.isValidIsoDate(startDate) || !DateUtils.isValidIsoDate(endDate) || startDate > endDate) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Rentang tanggal atau kode periode tidak valid."))
        }
        try {
            val closed = db.withTransaction {
                val draftCount = txDao.countDraftsBetween(startDate, endDate)
                if (draftCount > 0) {
                    throw DomainException(DomainError.ValidationError("Masih ada $draftCount transaksi DRAFT pada periode ini. Selesaikan atau hapus draft sebelum tutup buku."))
                }

                val allMovements = ledgerDao.getAllPostedMovementsSync().map { it.toDomain() }
                val periodTxs = txDao.getBetweenSync(startDate, endDate).map { it.toBalanceInput() }
                val catMap = categoryDao.getAllSync().associate { it.id to it.name }
                val report = FinancialReportCalculator.buildPeriodReport(
                    startDate = startDate,
                    endDate = endDate,
                    allPostedMovements = allMovements,
                    periodTransactions = periodTxs,
                    categoryNamesById = catMap
                )

                val snapshot = JSONObject().apply {
                    put("openingBalance", report.openingBalance)
                    put("closingBalance", report.closingBalance)
                    put("operationalIncome", report.cashFlow.operationalIncome)
                    put("operationalExpense", report.cashFlow.operationalExpense)
                    put("netOperationalCashFlow", report.cashFlow.netOperationalCashFlow)
                    put("transferVolume", report.cashFlow.transferVolume)
                }.toString()

                val now = System.currentTimeMillis()
                val existing = periodDao.getByPeriodKey(cleanKey)
                val nextPeriod = if (existing == null) {
                    val created = BookPeriodEntity(
                        id = newId(),
                        periodKey = cleanKey,
                        startDate = startDate,
                        endDate = endDate,
                        status = PeriodStatus.CLOSED.name,
                        revision = 1,
                        snapshotJson = snapshot,
                        closedAt = now,
                        createdAt = now
                    )
                    periodDao.insert(created)
                    created
                } else {
                    if (existing.status == PeriodStatus.CLOSED.name) {
                        throw DomainException(DomainError.InvalidStateTransition("Periode $cleanKey sudah berstatus tutup buku."))
                    }
                    val updated = existing.copy(
                        status = PeriodStatus.CLOSED.name,
                        revision = existing.revision + 1,
                        snapshotJson = snapshot,
                        closedAt = now
                    )
                    periodDao.update(updated)
                    updated
                }

                periodEventDao.insert(
                    PeriodEventEntity(
                        id = newId(),
                        periodId = nextPeriod.id,
                        eventType = PeriodEventType.CLOSE.name,
                        snapshotRevision = nextPeriod.revision,
                        createdAt = now
                    )
                )
                logAudit(
                    action = "PERIOD_CLOSE",
                    entityType = "BOOK_PERIOD",
                    entityId = nextPeriod.id,
                    summary = "Tutup buku periode $cleanKey (Revisi ${nextPeriod.revision}, Saldo akhir ${MoneyFormatter.format(report.closingBalance)})",
                    now = now
                )
                nextPeriod
            }
            DomainResult.Success(closed)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal menutup periode."))
        }
    }

    suspend fun reopenPeriod(periodId: String, reason: String): DomainResult<BookPeriodEntity> = withContext(Dispatchers.IO) {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return@withContext DomainResult.Failure(DomainError.ValidationError("Alasan pembukaan kembali periode wajib diisi."))
        }
        try {
            val reopened = db.withTransaction {
                val existing = periodDao.getById(periodId)
                    ?: throw DomainException(DomainError.EntityNotFound("Periode", periodId))
                if (existing.status != PeriodStatus.CLOSED.name) {
                    throw DomainException(DomainError.InvalidStateTransition("Periode ${existing.periodKey} sudah terbuka."))
                }
                val now = System.currentTimeMillis()
                val next = existing.copy(status = PeriodStatus.OPEN.name)
                periodDao.update(next)
                periodEventDao.insert(
                    PeriodEventEntity(
                        id = newId(),
                        periodId = periodId,
                        eventType = PeriodEventType.REOPEN.name,
                        reason = cleanReason,
                        snapshotRevision = existing.revision,
                        createdAt = now
                    )
                )
                logAudit(
                    action = "PERIOD_REOPEN",
                    entityType = "BOOK_PERIOD",
                    entityId = periodId,
                    summary = "Periode ${existing.periodKey} dibuka kembali",
                    reason = cleanReason,
                    now = now
                )
                next
            }
            DomainResult.Success(reopened)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure("Gagal membuka kembali periode."))
        }
    }
    // endregion

    // region Legacy Personal Archive Wizard Import
    suspend fun importLegacyBookToOrganization(
        legacyBookId: Int,
        targetAccountId: String
    ): DomainResult<LegacyImportSummary> = withContext(Dispatchers.IO) {
        try {
            val summary = db.withTransaction {
                val account = accountDao.getById(targetAccountId)
                    ?: throw DomainException(DomainError.EntityNotFound("Akun kas tujuan", targetAccountId))
                if (!account.isActive) {
                    throw DomainException(DomainError.ValidationError("Akun kas tujuan harus aktif."))
                }
                val legacyTxs = legacyDao.getLegacyTransactionsByBookSync(legacyBookId)
                var imported = 0
                var dup = 0
                var invalid = 0
                val now = System.currentTimeMillis()

                for (ltx in legacyTxs) {
                    val idemKey = "legacy_personal_tx_${ltx.id}"
                    if (txDao.getByIdempotencyKey(idemKey) != null) {
                        dup++
                        continue
                    }
                    val parsedAmt = MoneyParser.convertLegacyDoubleStrict(ltx.amount)
                    if (parsedAmt is DomainResult.Failure) {
                        invalid++
                        continue
                    }
                    val amount = (parsedAmt as DomainResult.Success).data
                    val txType = if (ltx.type.equals("INCOME", ignoreCase = true)) CashTransactionType.INCOME else CashTransactionType.EXPENSE
                    val dir = if (txType == CashTransactionType.INCOME) LedgerDirection.IN else LedgerDirection.OUT
                    val isoDate = DateUtils.millisToIsoDate(ltx.dateMillis)
                    val txId = newId()

                    txDao.insert(
                        CashTransactionEntity(
                            id = txId,
                            code = generateTxCode("IMP", isoDate),
                            type = txType.name,
                            purpose = TransactionPurpose.OPERATIONAL.name,
                            status = TransactionStatus.POSTED.name,
                            transactionDate = isoDate,
                            amount = amount,
                            description = "[Impor Legacy: ${ltx.category}] ${ltx.description}",
                            idempotencyKey = idemKey,
                            createdAt = now,
                            updatedAt = now,
                            postedAt = now
                        )
                    )
                    ledgerDao.insert(
                        LedgerEntryEntity(
                            id = newId(),
                            transactionId = txId,
                            accountId = targetAccountId,
                            direction = dir.name,
                            amount = amount,
                            createdAt = now
                        )
                    )
                    imported++
                }
                logAudit(
                    action = "LEGACY_IMPORT",
                    entityType = "LEGACY_BOOK",
                    entityId = legacyBookId.toString(),
                    summary = "Impor arsip buku #$legacyBookId ke ${account.name}: $imported masuk, $dup duplikat, $invalid dilewati",
                    now = now
                )
                LegacyImportSummary(imported, dup, invalid)
            }
            DomainResult.Success(summary)
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.DatabaseFailure(e.message ?: "Gagal mengimpor data legacy."))
        }
    }
    // endregion

    // region Helpers
    private suspend fun seedDefaultCategories(now: Long) {
        val incomeDefaults = listOf(
            "Iuran Anggota",
            "Sumbangan",
            "Donasi",
            "Bantuan",
            "Pendapatan Kegiatan",
            "Pendapatan Lainnya"
        )
        val expenseDefaults = listOf(
            "Kegiatan Sosial",
            "Operasional",
            "Konsumsi",
            "Perlengkapan",
            "Transportasi",
            "Administrasi",
            "Kepemudaan",
            "Bantuan Masyarakat",
            "Pengeluaran Lainnya"
        )
        val entities = buildList {
            incomeDefaults.forEachIndexed { idx, name ->
                add(
                    CategoryEntity(
                        id = newId(),
                        name = name,
                        direction = CategoryDirection.INCOME.name,
                        isSystem = true,
                        isActive = true,
                        sortOrder = idx + 1,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
            expenseDefaults.forEachIndexed { idx, name ->
                add(
                    CategoryEntity(
                        id = newId(),
                        name = name,
                        direction = CategoryDirection.EXPENSE.name,
                        isSystem = true,
                        isActive = true,
                        sortOrder = idx + 1,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }
        categoryDao.insertAll(entities)
    }

    private suspend fun logAudit(
        action: String,
        entityType: String,
        entityId: String,
        summary: String,
        reason: String? = null,
        metadataJson: String? = null,
        now: Long = System.currentTimeMillis()
    ) {
        auditDao.insert(
            AuditLogEntity(
                id = newId(),
                action = action,
                entityType = entityType,
                entityId = entityId,
                summary = summary,
                reason = reason,
                metadataJson = metadataJson,
                createdAt = now
            )
        )
    }

    private fun newId(): String = UUID.randomUUID().toString()

    private fun generateTxCode(prefix: String, isoDate: String): String {
        val dateCompact = isoDate.replace("-", "")
        val suffix = UUID.randomUUID().toString().substring(0, 6).uppercase()
        return "$prefix-$dateCompact-$suffix"
    }

    private fun generateReceiptCode(isoDate: String): String {
        val dateCompact = isoDate.replace("-", "")
        val suffix = UUID.randomUUID().toString().substring(0, 6).uppercase()
        return "KWT-$dateCompact-$suffix"
    }
    // endregion
}

private class DomainException(val error: DomainError) : RuntimeException(error.message)

fun LedgerEntryEntity.toInput() = LedgerEntryInput(
    id = id,
    transactionId = transactionId,
    accountId = accountId,
    direction = LedgerDirection.valueOf(direction),
    amount = amount
)

fun PostedLedgerMovementRow.toDomain() = PostedLedgerMovement(
    entryId = entryId,
    transactionId = transactionId,
    accountId = accountId,
    direction = LedgerDirection.valueOf(direction),
    amount = amount,
    transactionDate = transactionDate,
    transactionType = CashTransactionType.valueOf(transactionType),
    transactionCreatedAt = transactionCreatedAt
)

fun CashTransactionEntity.toBalanceInput() = TransactionBalanceInput(
    id = id,
    type = CashTransactionType.valueOf(type),
    purpose = TransactionPurpose.valueOf(purpose),
    status = TransactionStatus.valueOf(status),
    amount = amount,
    transactionDate = transactionDate,
    categoryId = categoryId,
    activityId = activityId,
    createdAt = createdAt
)

fun CashAccountEntity.toBalanceInput() = AccountBalanceInput(
    id = id,
    name = name,
    isActive = isActive
)

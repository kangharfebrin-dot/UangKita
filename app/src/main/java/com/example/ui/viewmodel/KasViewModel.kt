package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.example.data.entity.LegacyPersonalBookEntity
import com.example.data.entity.LegacyPersonalTransactionEntity
import com.example.data.entity.MemberEntity
import com.example.data.entity.OrganizationEntity
import com.example.data.entity.PeriodEventEntity
import com.example.data.repository.KasRepository
import com.example.data.repository.toBalanceInput
import com.example.data.repository.toDomain
import com.example.data.repository.toInput
import com.example.domain.financial.AccountBalanceResult
import com.example.domain.financial.ActivityBudgetSummary
import com.example.domain.financial.BalanceCalculator
import com.example.domain.financial.CashFlowSummary
import com.example.domain.financial.FinancialReportCalculator
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.PeriodFinancialReport
import com.example.domain.financial.SafeMoneyMath
import com.example.domain.model.AccountType
import com.example.domain.model.ActivityStatus
import com.example.domain.model.CashTransactionType
import com.example.domain.model.CategoryDirection
import com.example.domain.model.DomainResult
import com.example.domain.model.DuesBillStatus
import com.example.domain.model.DuesFrequency
import com.example.domain.model.MemberStatus
import com.example.domain.model.TransactionStatus
import com.example.utils.BackupPreview
import com.example.utils.BackupUtils
import com.example.utils.DateUtils
import com.example.utils.ExportTransactionRow
import com.example.utils.ExportUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class KasReportMode { MONTHLY, YEARLY }

data class DuesBillUiItem(
    val bill: DuesBillEntity,
    val memberName: String,
    val duesTypeName: String,
    val paidAmount: Long,
    val remainingAmount: Long,
    val status: DuesBillStatus,
    val payments: List<DuesPaymentEntity>
)

data class DuesSummaryUi(
    val totalBilled: Long = 0L,
    val totalPaid: Long = 0L,
    val totalRemaining: Long = 0L,
    val unpaidMemberCount: Int = 0
)

data class ActivityWithRabUi(
    val activity: ActivityEntity,
    val budgetItems: List<ActivityBudgetItemEntity>,
    val summary: ActivityBudgetSummary
)

data class ReportFilterState(
    val mode: KasReportMode = KasReportMode.MONTHLY,
    val monthIndex: Int = DateUtils.currentMonthIndex(),
    val year: Int = DateUtils.currentYear(),
    val accountFilterId: String? = null
)

data class KasUiState(
    val isInitialized: Boolean = false,
    val isBusy: Boolean = false,
    val isPinUnlocked: Boolean = false,
    val organization: OrganizationEntity? = null,
    val accounts: List<CashAccountEntity> = emptyList(),
    val accountsWithBalance: List<AccountBalanceResult> = emptyList(),
    val totalOrganizationBalance: Long = 0L,
    val cashFlowSummary: CashFlowSummary = CashFlowSummary(0L, 0L, 0L, 0L, 0L, 0L, 0L),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<CashTransactionEntity> = emptyList(),
    val ledgerByTxId: Map<String, List<LedgerEntryEntity>> = emptyMap(),
    val members: List<MemberEntity> = emptyList(),
    val duesTypes: List<DuesTypeEntity> = emptyList(),
    val duesBills: List<DuesBillUiItem> = emptyList(),
    val duesSummary: DuesSummaryUi = DuesSummaryUi(),
    val activities: List<ActivityWithRabUi> = emptyList(),
    val cashCounts: List<CashCountEntity> = emptyList(),
    val bookPeriods: List<BookPeriodEntity> = emptyList(),
    val periodEvents: List<PeriodEventEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val legacyBooks: List<LegacyPersonalBookEntity> = emptyList(),
    val legacyTransactions: List<LegacyPersonalTransactionEntity> = emptyList(),
    val reportFilter: ReportFilterState = ReportFilterState(),
    val periodReport: PeriodFinancialReport? = null,
    val activeReceiptText: String? = null,
    val pendingBackupPreview: BackupPreview? = null,
    val message: String? = null,
    val isErrorMessage: Boolean = false
)

class KasViewModel(
    private val repository: KasRepository,
    private val db: AppDatabase
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    private val _pinUnlocked = MutableStateFlow(false)
    private val _reportFilter = MutableStateFlow(ReportFilterState())
    private val _activeReceiptText = MutableStateFlow<String?>(null)
    private val _pendingBackupPreview = MutableStateFlow<BackupPreview?>(null)
    private val _feedback = MutableStateFlow<Pair<String, Boolean>?>(null)

    private val coreFlow = combine(
        repository.organization,
        repository.accounts,
        repository.categories,
        repository.transactions,
        repository.ledgerEntries
    ) { org, accounts, categories, transactions, ledgers ->
        CoreData(org, accounts, categories, transactions, ledgers)
    }

    private val duesAndActivityFlow = combine(
        repository.members,
        repository.duesTypes,
        repository.duesBills,
        repository.duesPayments,
        repository.activities
    ) { members, duesTypes, bills, payments, activities ->
        DuesActData(members, duesTypes, bills, payments, activities)
    }

    private val controlFlow = combine(
        repository.budgetItems,
        repository.cashCounts,
        repository.bookPeriods,
        repository.periodEvents,
        repository.auditLogs
    ) { budgetItems, cashCounts, periods, events, audits ->
        ControlData(budgetItems, cashCounts, periods, events, audits)
    }

    private val legacyAndUiFlow = combine(
        repository.legacyBooks,
        repository.legacyTransactions,
        _busy,
        _pinUnlocked,
        _reportFilter
    ) { legacyBooks, legacyTxs, busy, pinUnlocked, reportFilter ->
        LegacyUiData(legacyBooks, legacyTxs, busy, pinUnlocked, reportFilter)
    }

    private val extrasFlow = combine(
        repository.postedMovements,
        _activeReceiptText,
        _pendingBackupPreview,
        _feedback
    ) { postedMovements, receipt, preview, feedback ->
        ExtrasData(postedMovements, receipt, preview, feedback)
    }

    val uiState: StateFlow<KasUiState> = combine(
        coreFlow,
        duesAndActivityFlow,
        controlFlow,
        legacyAndUiFlow,
        extrasFlow
    ) { core, da, ctrl, lui, ext ->
        val txInputs = core.transactions.map { it.toBalanceInput() }
        val accountBalances = BalanceCalculator.calculateBalancesFromTransactions(
            accounts = core.accounts.map { it.toBalanceInput() },
            transactions = txInputs,
            allLedgerEntries = core.ledgers.map { it.toInput() }
        )
        val totalBalance = BalanceCalculator.calculateOrganizationTotalBalance(accountBalances)
        val cashFlow = BalanceCalculator.calculateCashFlowSummary(txInputs)
        val ledgerByTxId = core.ledgers.groupBy { it.transactionId }

        // Dues summary
        val memberMap = da.members.associateBy { it.id }
        val duesTypeMap = da.duesTypes.associateBy { it.id }
        val paymentsByBill = da.payments.groupBy { it.billId }
        var totalBilled = 0L
        var totalPaid = 0L
        var totalRemaining = 0L
        val unpaidMemberIds = mutableSetOf<String>()

        val billUiItems = da.bills.map { bill ->
            val billPays = paymentsByBill[bill.id].orEmpty()
            val postedPaid = billPays
                .filter { it.status == TransactionStatus.POSTED.name }
                .fold(0L) { acc, p -> SafeMoneyMath.addExact(acc, p.amount) }
            val status = BalanceCalculator.calculateDuesBillStatus(bill.amountSnapshot, postedPaid, bill.waivedAt)
            val remaining = if (status == DuesBillStatus.WAIVED) {
                0L
            } else {
                SafeMoneyMath.subtractExact(bill.amountSnapshot, postedPaid).coerceAtLeast(0L)
            }
            if (status != DuesBillStatus.WAIVED) {
                totalBilled = SafeMoneyMath.addExact(totalBilled, bill.amountSnapshot)
                totalPaid = SafeMoneyMath.addExact(totalPaid, postedPaid)
                totalRemaining = SafeMoneyMath.addExact(totalRemaining, remaining)
                if (remaining > 0L) unpaidMemberIds += bill.memberId
            }
            DuesBillUiItem(
                bill = bill,
                memberName = memberMap[bill.memberId]?.fullName ?: "Anggota",
                duesTypeName = duesTypeMap[bill.duesTypeId]?.name ?: "Iuran",
                paidAmount = postedPaid,
                remainingAmount = remaining,
                status = status,
                payments = billPays
            )
        }

        // Activities & RAB
        val itemsByAct = ctrl.budgetItems.groupBy { it.activityId }
        val postedExpensesByAct = core.transactions
            .filter { it.type == CashTransactionType.EXPENSE.name && it.status == TransactionStatus.POSTED.name && it.activityId != null }
            .groupBy { it.activityId!! }

        val activitiesUi = da.activities.map { act ->
            val items = itemsByAct[act.id].orEmpty()
            val expenses = postedExpensesByAct[act.id].orEmpty().map { it.amount }
            val summary = BalanceCalculator.calculateActivityBudgetSummary(
                plannedAmounts = items.map { it.plannedAmount },
                postedExpenseAmounts = expenses
            )
            ActivityWithRabUi(act, items, summary)
        }

        // Report computation using FinancialReportCalculator
        val rf = lui.reportFilter
        val (startIso, endIso) = if (rf.mode == KasReportMode.MONTHLY) {
            DateUtils.monthRangeIso(rf.year, rf.monthIndex)
        } else {
            DateUtils.yearRangeIso(rf.year)
        }
        val catNames = core.categories.associate { it.id to it.name }
        val periodTxs = core.transactions
            .filter { it.transactionDate in startIso..endIso }
            .filter { tx ->
                if (rf.accountFilterId == null) true
                else ledgerByTxId[tx.id].orEmpty().any { it.accountId == rf.accountFilterId }
            }
            .map { it.toBalanceInput() }

        val periodReport = FinancialReportCalculator.buildPeriodReport(
            startDate = startIso,
            endDate = endIso,
            allPostedMovements = ext.postedMovements.map { it.toDomain() },
            periodTransactions = periodTxs,
            categoryNamesById = catNames,
            accountFilterId = rf.accountFilterId
        )

        KasUiState(
            isInitialized = true,
            isBusy = lui.busy,
            isPinUnlocked = lui.pinUnlocked || core.org?.pinHash == null,
            organization = core.org,
            accounts = core.accounts,
            accountsWithBalance = accountBalances,
            totalOrganizationBalance = totalBalance,
            cashFlowSummary = cashFlow,
            categories = core.categories,
            transactions = core.transactions,
            ledgerByTxId = ledgerByTxId,
            members = da.members,
            duesTypes = da.duesTypes,
            duesBills = billUiItems,
            duesSummary = DuesSummaryUi(totalBilled, totalPaid, totalRemaining, unpaidMemberIds.size),
            activities = activitiesUi,
            cashCounts = ctrl.cashCounts,
            bookPeriods = ctrl.periods,
            periodEvents = ctrl.events,
            auditLogs = ctrl.audits,
            legacyBooks = lui.legacyBooks,
            legacyTransactions = lui.legacyTxs,
            reportFilter = rf,
            periodReport = periodReport,
            activeReceiptText = ext.receipt,
            pendingBackupPreview = ext.preview,
            message = ext.feedback?.first,
            isErrorMessage = ext.feedback?.second ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = KasUiState()
    )

    fun clearMessage() {
        _feedback.value = null
    }

    fun clearReceipt() {
        _activeReceiptText.value = null
    }

    fun clearBackupPreview() {
        _pendingBackupPreview.value = null
    }

    fun unlockWithPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = repository.verifyPin(pin)
            if (ok) _pinUnlocked.value = true
            onResult(ok)
        }
    }

    // region Organization
    fun setupOrganization(
        name: String,
        treasurerName: String,
        primaryAccountName: String,
        primaryAccountType: AccountType,
        openingBalance: Long,
        cutOffDate: String,
        pinOptional: String?,
        onSuccess: () -> Unit = {}
    ) {
        runAction("Organisasi Karang Taruna berhasil dibuat.") {
            val res = repository.setupOrganization(
                name, treasurerName, primaryAccountName, primaryAccountType, openingBalance, cutOffDate, pinOptional
            )
            if (res.isSuccess) {
                _pinUnlocked.value = true
                onSuccess()
            }
            res
        }
    }

    fun updateOrganizationProfile(
        name: String,
        treasurerName: String,
        region: String?,
        address: String?,
        contact: String?
    ) {
        runAction("Profil organisasi berhasil diperbarui.") {
            repository.updateOrganizationProfile(name, treasurerName, region, address, contact)
        }
    }

    fun updatePin(newPin: String?) {
        runAction(if (newPin.isNullOrBlank()) "Kunci PIN lokal dinonaktifkan." else "Kunci PIN lokal berhasil disimpan.") {
            repository.updatePin(newPin)
        }
    }
    // endregion

    // region Accounts & Categories
    fun createAccount(name: String, type: AccountType) {
        runAction("Akun kas '$name' berhasil ditambahkan.") {
            repository.createAccount(name, type)
        }
    }

    fun updateAccount(accountId: String, name: String, type: AccountType) {
        runAction("Akun kas berhasil diperbarui.") {
            repository.updateAccount(accountId, name, type)
        }
    }

    fun setAccountActive(accountId: String, active: Boolean) {
        runAction(if (active) "Akun kas diaktifkan kembali." else "Akun kas diarsipkan.") {
            repository.setAccountActive(accountId, active)
        }
    }

    fun createCategory(name: String, direction: CategoryDirection) {
        runAction("Kategori '$name' berhasil ditambahkan.") {
            repository.createCategory(name, direction)
        }
    }

    fun setCategoryActive(categoryId: String, active: Boolean) {
        runAction(if (active) "Kategori diaktifkan." else "Kategori dinonaktifkan.") {
            repository.setCategoryActive(categoryId, active)
        }
    }
    // endregion

    // region Transactions
    fun recordIncomeOrExpense(
        type: CashTransactionType,
        accountId: String,
        categoryId: String?,
        activityId: String?,
        transactionDate: String,
        amount: Long,
        counterparty: String?,
        description: String,
        notes: String?,
        saveAsDraft: Boolean,
        replacesTransactionId: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        val idemKey = UUID.randomUUID().toString()
        val msg = if (saveAsDraft) "Draft transaksi disimpan." else "${type.label} berhasil dicatat."
        runAction(msg) {
            val res = repository.recordIncomeOrExpense(
                type = type,
                accountId = accountId,
                categoryId = categoryId,
                activityId = activityId,
                transactionDate = transactionDate,
                amount = amount,
                counterparty = counterparty,
                description = description,
                notes = notes,
                saveAsDraft = saveAsDraft,
                idempotencyKey = idemKey,
                replacesTransactionId = replacesTransactionId
            )
            if (res.isSuccess) onSuccess()
            res
        }
    }

    fun recordTransfer(
        sourceAccountId: String,
        destinationAccountId: String,
        transactionDate: String,
        amount: Long,
        description: String,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) {
        val idemKey = UUID.randomUUID().toString()
        runAction("Transfer antar-akun berhasil dicatat.") {
            val res = repository.recordTransfer(
                sourceAccountId, destinationAccountId, transactionDate, amount, description, notes, idemKey
            )
            if (res.isSuccess) onSuccess()
            res
        }
    }

    fun postDraftTransaction(txId: String) {
        runAction("Draft berhasil diposting ke buku kas.") {
            repository.postDraftTransaction(txId)
        }
    }

    fun deleteDraftTransaction(txId: String) {
        runAction("Draft transaksi dihapus.") {
            repository.deleteDraftTransaction(txId)
        }
    }

    fun voidTransaction(txId: String, reason: String) {
        runAction("Transaksi dibatalkan (VOIDED) dan saldo dihitung ulang.") {
            repository.voidTransaction(txId, reason)
        }
    }
    // endregion

    // region Members & Dues
    fun createMember(fullName: String, memberNumber: String?, phone: String?, address: String?) {
        runAction("Anggota '$fullName' berhasil ditambahkan.") {
            repository.createMember(fullName, memberNumber, phone, address)
        }
    }

    fun setMemberStatus(memberId: String, status: MemberStatus) {
        runAction("Status anggota diperbarui.") {
            repository.setMemberStatus(memberId, status)
        }
    }

    fun createDuesType(name: String, defaultAmount: Long, frequency: DuesFrequency) {
        runAction("Jenis iuran '$name' berhasil ditambahkan.") {
            repository.createDuesType(name, defaultAmount, frequency)
        }
    }

    fun generateBills(duesTypeId: String, periodKey: String, dueDate: String?) {
        runAction("Tagihan iuran periode $periodKey berhasil dibuat.") {
            repository.generateBillsForPeriod(duesTypeId, periodKey, dueDate)
        }
    }

    fun payDuesBill(billItem: DuesBillUiItem, accountId: String, amountOverride: Long?) {
        val idemKey = UUID.randomUUID().toString()
        runAction("Pembayaran iuran berhasil dicatat.") {
            val res = repository.payDuesBill(
                billId = billItem.bill.id,
                accountId = accountId,
                amountOverride = amountOverride,
                transactionDate = DateUtils.todayIso(),
                idempotencyKey = idemKey
            )
            if (res is DomainResult.Success) {
                val payment = res.data
                val state = uiState.value
                val org = state.organization
                val accName = state.accounts.firstOrNull { it.id == accountId }?.name ?: "Akun Kas"
                val newPaidTotal = SafeMoneyMath.addExact(billItem.paidAmount, payment.amount)
                val newRemaining = SafeMoneyMath.subtractExact(billItem.bill.amountSnapshot, newPaidTotal).coerceAtLeast(0L)
                _activeReceiptText.value = buildString {
                    appendLine("=================================")
                    appendLine("KUITANSI PEMBAYARAN IURAN")
                    appendLine(org?.name ?: "Karang Taruna")
                    appendLine("=================================")
                    appendLine("No. Kuitansi : ${payment.receiptCode}")
                    appendLine("Tanggal      : ${DateUtils.formatTimestamp(payment.paidAt)}")
                    appendLine("Anggota      : ${billItem.memberName}")
                    appendLine("Jenis Iuran  : ${billItem.duesTypeName}")
                    appendLine("Periode      : ${billItem.bill.periodKey}")
                    appendLine("---------------------------------")
                    appendLine("Bayar Kini   : ${MoneyFormatter.format(payment.amount)}")
                    appendLine("Total Dibayar: ${MoneyFormatter.format(newPaidTotal)}")
                    appendLine("Sisa Tagihan : ${MoneyFormatter.format(newRemaining)}")
                    appendLine("Akun Kas     : $accName")
                    appendLine("---------------------------------")
                    appendLine("Bendahara    : ${org?.treasurerName ?: "-"}")
                    appendLine("=================================")
                }
            }
            res
        }
    }

    fun waiveDuesBill(billId: String, reason: String) {
        runAction("Tagihan berhasil dibebaskan (WAIVED).") {
            repository.waiveDuesBill(billId, reason)
        }
    }

    fun voidDuesPayment(paymentId: String, reason: String) {
        runAction("Pembayaran iuran dibatalkan dan status tagihan diperbarui.") {
            repository.voidDuesPayment(paymentId, reason)
        }
    }
    // endregion

    // region Activities, Cash Opname, Book Periods
    fun createActivity(name: String, description: String?, location: String?, pic: String?) {
        runAction("Kegiatan '$name' berhasil dibuat.") {
            repository.createActivity(name, description, location, personInCharge = pic)
        }
    }

    fun updateActivityStatus(activityId: String, status: ActivityStatus) {
        runAction("Status kegiatan diperbarui menjadi ${status.label}.") {
            repository.updateActivityStatus(activityId, status)
        }
    }

    fun addBudgetItem(activityId: String, name: String, plannedAmount: Long) {
        runAction("Item RAB '$name' berhasil ditambahkan.") {
            repository.addBudgetItem(activityId, name, plannedAmount)
        }
    }

    fun deleteBudgetItem(item: ActivityBudgetItemEntity) {
        runAction("Item RAB dihapus.") {
            repository.deleteBudgetItem(item)
        }
    }

    fun recordCashCount(
        accountId: String,
        countDate: String,
        physicalAmount: Long,
        reason: String?,
        createAdjustment: Boolean
    ) {
        val msg = if (createAdjustment) "Kas opname & transaksi penyesuaian berhasil dicatat." else "Hasil kas opname berhasil disimpan."
        runAction(msg) {
            repository.recordCashCount(accountId, countDate, physicalAmount, reason, createAdjustment)
        }
    }

    fun closePeriod(periodKey: String, startDate: String, endDate: String) {
        runAction("Periode $periodKey berhasil ditutup buku.") {
            repository.closePeriod(periodKey, startDate, endDate)
        }
    }

    fun reopenPeriod(periodId: String, reason: String) {
        runAction("Periode berhasil dibuka kembali.") {
            repository.reopenPeriod(periodId, reason)
        }
    }
    // endregion

    // region Reports & Exports
    fun setReportMode(mode: KasReportMode) {
        _reportFilter.update { it.copy(mode = mode) }
    }

    fun setReportAccountFilter(accountId: String?) {
        _reportFilter.update { it.copy(accountFilterId = accountId) }
    }

    fun prevReportPeriod() {
        _reportFilter.update { rf ->
            if (rf.mode == KasReportMode.MONTHLY) {
                var m = rf.monthIndex - 1
                var y = rf.year
                if (m < 0) { m = 11; y-- }
                rf.copy(monthIndex = m, year = y)
            } else {
                rf.copy(year = rf.year - 1)
            }
        }
    }

    fun nextReportPeriod() {
        _reportFilter.update { rf ->
            if (rf.mode == KasReportMode.MONTHLY) {
                var m = rf.monthIndex + 1
                var y = rf.year
                if (m > 11) { m = 0; y++ }
                rf.copy(monthIndex = m, year = y)
            } else {
                rf.copy(year = rf.year + 1)
            }
        }
    }

    fun exportCurrentReport(context: Context, format: String) {
        val state = uiState.value
        val org = state.organization ?: return
        val report = state.periodReport ?: return
        val rf = state.reportFilter
        val periodTitle = if (rf.mode == KasReportMode.MONTHLY) {
            DateUtils.monthDisplayName(rf.year, rf.monthIndex)
        } else {
            "Tahun ${rf.year}"
        }
        val accMap = state.accounts.associate { it.id to it.name }
        val catMap = state.categories.associate { it.id to it.name }
        val (startIso, endIso) = if (rf.mode == KasReportMode.MONTHLY) {
            DateUtils.monthRangeIso(rf.year, rf.monthIndex)
        } else {
            DateUtils.yearRangeIso(rf.year)
        }

        val rows = state.transactions
            .filter { it.transactionDate in startIso..endIso }
            .filter { tx ->
                if (rf.accountFilterId == null) true
                else state.ledgerByTxId[tx.id].orEmpty().any { it.accountId == rf.accountFilterId }
            }
            .map { tx ->
                val ledgers = state.ledgerByTxId[tx.id].orEmpty()
                val accLabel = ledgers.mapNotNull { accMap[it.accountId] }.distinct().joinToString(" → ").ifEmpty { "-" }
                ExportTransactionRow(
                    code = tx.code,
                    date = tx.transactionDate,
                    type = CashTransactionType.valueOf(tx.type),
                    status = TransactionStatus.valueOf(tx.status),
                    accountLabel = accLabel,
                    categoryName = tx.categoryId?.let { catMap[it] } ?: CashTransactionType.valueOf(tx.type).label,
                    description = tx.description,
                    counterparty = tx.counterparty,
                    amount = tx.amount
                )
            }

        when (format) {
            "PDF" -> ExportUtils.exportToPdf(context, org.name, org.treasurerName, periodTitle, report, rows)
            "XLSX" -> ExportUtils.exportToXlsx(context, org.name, org.treasurerName, periodTitle, report, rows)
            "CSV" -> ExportUtils.exportToCsv(context, org.name, org.treasurerName, periodTitle, report, rows)
        }
    }
    // endregion

    // region Backup, Restore & Legacy Archive
    fun exportFullBackup(context: Context) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                when (val res = BackupUtils.exportBackupToShare(context, db)) {
                    is DomainResult.Success -> {
                        repository.markBackupSuccess()
                        _feedback.value = "File backup v2 berhasil dibuat dan siap disimpan." to false
                    }
                    is DomainResult.Failure -> {
                        _feedback.value = res.error.message to true
                    }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun inspectBackupFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            try {
                when (val res = BackupUtils.inspectBackupUri(context, uri)) {
                    is DomainResult.Success -> _pendingBackupPreview.value = res.data
                    is DomainResult.Failure -> _feedback.value = res.error.message to true
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun confirmRestoreBackup(context: Context) {
        val preview = _pendingBackupPreview.value ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                when (val res = BackupUtils.restoreFromBackupJson(context, db, preview.rawJson)) {
                    is DomainResult.Success -> {
                        _pendingBackupPreview.value = null
                        _feedback.value = "Restore backup '${res.data.organizationName}' berhasil diterapkan." to false
                    }
                    is DomainResult.Failure -> {
                        _pendingBackupPreview.value = null
                        _feedback.value = res.error.message to true
                    }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun importLegacyBook(legacyBookId: Int, targetAccountId: String) {
        runAction("Impor arsip data lama selesai.") {
            val res = repository.importLegacyBookToOrganization(legacyBookId, targetAccountId)
            if (res is DomainResult.Success) {
                val s = res.data
                _feedback.value = "Impor selesai: ${s.importedCount} masuk, ${s.skippedDuplicateCount} duplikat, ${s.skippedInvalidCount} tidak valid dilewati." to false
            }
            res
        }
    }
    // endregion

    private fun <T> runAction(successMessage: String, block: suspend () -> DomainResult<T>) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                when (val res = block()) {
                    is DomainResult.Success -> {
                        if (_feedback.value == null) {
                            _feedback.value = successMessage to false
                        }
                    }
                    is DomainResult.Failure -> {
                        _feedback.value = res.error.message to true
                    }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    private data class CoreData(
        val org: OrganizationEntity?,
        val accounts: List<CashAccountEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<CashTransactionEntity>,
        val ledgers: List<LedgerEntryEntity>
    )

    private data class DuesActData(
        val members: List<MemberEntity>,
        val duesTypes: List<DuesTypeEntity>,
        val bills: List<DuesBillEntity>,
        val payments: List<DuesPaymentEntity>,
        val activities: List<ActivityEntity>
    )

    private data class ControlData(
        val budgetItems: List<ActivityBudgetItemEntity>,
        val cashCounts: List<CashCountEntity>,
        val periods: List<BookPeriodEntity>,
        val events: List<PeriodEventEntity>,
        val audits: List<AuditLogEntity>
    )

    private data class LegacyUiData(
        val legacyBooks: List<LegacyPersonalBookEntity>,
        val legacyTxs: List<LegacyPersonalTransactionEntity>,
        val busy: Boolean,
        val pinUnlocked: Boolean,
        val reportFilter: ReportFilterState
    )

    private data class ExtrasData(
        val postedMovements: List<com.example.data.dao.PostedLedgerMovementRow>,
        val receipt: String?,
        val preview: BackupPreview?,
        val feedback: Pair<String, Boolean>?
    )
}

class KasViewModelFactory(
    private val repository: KasRepository,
    private val db: AppDatabase
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(KasViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return KasViewModel(repository, db) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

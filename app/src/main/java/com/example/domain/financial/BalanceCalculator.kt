package com.example.domain.financial

import com.example.domain.model.CashTransactionType
import com.example.domain.model.DomainError
import com.example.domain.model.DomainResult
import com.example.domain.model.DuesBillStatus
import com.example.domain.model.LedgerDirection
import com.example.domain.model.TransactionPurpose
import com.example.domain.model.TransactionStatus

data class PostedLedgerMovement(
    val entryId: String,
    val transactionId: String,
    val accountId: String,
    val direction: LedgerDirection,
    val amount: Long,
    val transactionDate: String, // YYYY-MM-DD
    val transactionType: CashTransactionType,
    val transactionCreatedAt: Long
)

data class AccountBalanceInput(
    val id: String,
    val name: String,
    val isActive: Boolean
)

data class TransactionBalanceInput(
    val id: String,
    val type: CashTransactionType,
    val purpose: TransactionPurpose,
    val status: TransactionStatus,
    val amount: Long,
    val transactionDate: String,
    val categoryId: String?,
    val activityId: String?,
    val createdAt: Long
)

data class LedgerEntryInput(
    val id: String,
    val transactionId: String,
    val accountId: String,
    val direction: LedgerDirection,
    val amount: Long
)

data class AccountBalanceResult(
    val accountId: String,
    val accountName: String,
    val isActive: Boolean,
    val balance: Long,
    val hasLedgerHistory: Boolean
)

data class CashFlowSummary(
    val operationalIncome: Long,
    val operationalExpense: Long,
    val netOperationalCashFlow: Long,
    val openingBalanceTotal: Long,
    val transferVolume: Long,
    val adjustmentIn: Long,
    val adjustmentOut: Long
)

data class ActivityBudgetSummary(
    val totalRab: Long,
    val totalRealization: Long,
    val remainingBudget: Long
)

/**
 * Sumber kebenaran tunggal rumus saldo akun, total kas organisasi, arus kas,
 * struktur ledger, validasi saldo berjalan kronologis, status iuran, dan realisasi RAB.
 */
object BalanceCalculator {

    fun calculateAccountBalance(
        accountId: String,
        postedMovements: List<PostedLedgerMovement>
    ): Long {
        var balance = 0L
        for (entry in postedMovements) {
            if (entry.accountId == accountId) {
                balance = when (entry.direction) {
                    LedgerDirection.IN -> SafeMoneyMath.addExact(balance, entry.amount)
                    LedgerDirection.OUT -> SafeMoneyMath.subtractExact(balance, entry.amount)
                }
            }
        }
        return balance
    }

    fun calculateAccountBalanceAsOfDate(
        accountId: String,
        asOfDateInclusive: String,
        postedMovements: List<PostedLedgerMovement>
    ): Long {
        var balance = 0L
        for (entry in postedMovements) {
            if (entry.accountId == accountId && entry.transactionDate <= asOfDateInclusive) {
                balance = when (entry.direction) {
                    LedgerDirection.IN -> SafeMoneyMath.addExact(balance, entry.amount)
                    LedgerDirection.OUT -> SafeMoneyMath.subtractExact(balance, entry.amount)
                }
            }
        }
        return balance
    }

    fun calculateBalancesFromTransactions(
        accounts: List<AccountBalanceInput>,
        transactions: List<TransactionBalanceInput>,
        allLedgerEntries: List<LedgerEntryInput>
    ): List<AccountBalanceResult> {
        val postedIds = transactions
            .asSequence()
            .filter { it.status == TransactionStatus.POSTED }
            .map { it.id }
            .toSet()

        val totalsByAccount = mutableMapOf<String, Long>()
        val historyAccountIds = mutableSetOf<String>()

        for (entry in allLedgerEntries) {
            historyAccountIds += entry.accountId
            if (entry.transactionId !in postedIds) continue
            val current = totalsByAccount[entry.accountId] ?: 0L
            totalsByAccount[entry.accountId] = when (entry.direction) {
                LedgerDirection.IN -> SafeMoneyMath.addExact(current, entry.amount)
                LedgerDirection.OUT -> SafeMoneyMath.subtractExact(current, entry.amount)
            }
        }

        return accounts.map { account ->
            AccountBalanceResult(
                accountId = account.id,
                accountName = account.name,
                isActive = account.isActive,
                balance = totalsByAccount[account.id] ?: 0L,
                hasLedgerHistory = account.id in historyAccountIds
            )
        }
    }

    /**
     * Master Spec §10.3:
     * Total kas organisasi mencakup semua akun yang aktif maupun akun yang diarsipkan
     * apabila memiliki histori ledger atau saldo nonzero.
     */
    fun calculateOrganizationTotalBalance(accountBalances: List<AccountBalanceResult>): Long {
        var total = 0L
        for (item in accountBalances) {
            if (item.isActive || item.hasLedgerHistory || item.balance != 0L) {
                total = SafeMoneyMath.addExact(total, item.balance)
            }
        }
        return total
    }

    /**
     * Master Spec §10.4:
     * Transfer dan Opening Balance dipisahkan dari pemasukan/pengeluaran operasional.
     * Penyesuaian kas opname (CASH_ADJUSTMENT) dipisahkan agar dapat dibedakan dari arus kas rutin.
     */
    fun calculateCashFlowSummary(transactions: List<TransactionBalanceInput>): CashFlowSummary {
        var operationalIncome = 0L
        var operationalExpense = 0L
        var openingBalanceTotal = 0L
        var transferVolume = 0L
        var adjustmentIn = 0L
        var adjustmentOut = 0L

        for (tx in transactions) {
            if (tx.status != TransactionStatus.POSTED) continue
            when (tx.type) {
                CashTransactionType.OPENING_BALANCE -> {
                    openingBalanceTotal = SafeMoneyMath.addExact(openingBalanceTotal, tx.amount)
                }
                CashTransactionType.TRANSFER -> {
                    transferVolume = SafeMoneyMath.addExact(transferVolume, tx.amount)
                }
                CashTransactionType.INCOME -> {
                    if (tx.purpose == TransactionPurpose.CASH_ADJUSTMENT) {
                        adjustmentIn = SafeMoneyMath.addExact(adjustmentIn, tx.amount)
                    } else {
                        operationalIncome = SafeMoneyMath.addExact(operationalIncome, tx.amount)
                    }
                }
                CashTransactionType.EXPENSE -> {
                    if (tx.purpose == TransactionPurpose.CASH_ADJUSTMENT) {
                        adjustmentOut = SafeMoneyMath.addExact(adjustmentOut, tx.amount)
                    } else {
                        operationalExpense = SafeMoneyMath.addExact(operationalExpense, tx.amount)
                    }
                }
            }
        }

        val netOperational = SafeMoneyMath.subtractExact(operationalIncome, operationalExpense)
        return CashFlowSummary(
            operationalIncome = operationalIncome,
            operationalExpense = operationalExpense,
            netOperationalCashFlow = netOperational,
            openingBalanceTotal = openingBalanceTotal,
            transferVolume = transferVolume,
            adjustmentIn = adjustmentIn,
            adjustmentOut = adjustmentOut
        )
    }

    fun validateLedgerStructure(
        type: CashTransactionType,
        headerAmount: Long,
        entries: List<LedgerEntryInput>
    ): DomainResult<Unit> {
        val amountCheck = SafeMoneyMath.validatePositiveAmount(headerAmount)
        if (amountCheck is DomainResult.Failure) return amountCheck

        if (entries.any { it.amount <= 0L || it.amount > SafeMoneyMath.MAX_SAFE_RUPIAH }) {
            return DomainResult.Failure(
                DomainError.ValidationError("Setiap entri ledger wajib bernilai positif dalam batas aman.")
            )
        }

        return when (type) {
            CashTransactionType.OPENING_BALANCE, CashTransactionType.INCOME -> {
                if (entries.size != 1) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Transaksi ${type.label} wajib memiliki tepat 1 entri ledger.")
                    )
                }
                val entry = entries.first()
                if (entry.direction != LedgerDirection.IN) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Transaksi ${type.label} wajib memiliki arah ledger IN.")
                    )
                }
                if (entry.amount != headerAmount) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Nominal ledger harus sama persis dengan nominal transaksi.")
                    )
                }
                DomainResult.Success(Unit)
            }

            CashTransactionType.EXPENSE -> {
                if (entries.size != 1) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Transaksi Kas Keluar wajib memiliki tepat 1 entri ledger.")
                    )
                }
                val entry = entries.first()
                if (entry.direction != LedgerDirection.OUT) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Transaksi Kas Keluar wajib memiliki arah ledger OUT.")
                    )
                }
                if (entry.amount != headerAmount) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Nominal ledger harus sama persis dengan nominal pengeluaran.")
                    )
                }
                DomainResult.Success(Unit)
            }

            CashTransactionType.TRANSFER -> {
                if (entries.size != 2) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Transfer wajib memiliki tepat 2 entri ledger (OUT dan IN).")
                    )
                }
                val outEntry = entries.firstOrNull { it.direction == LedgerDirection.OUT }
                val inEntry = entries.firstOrNull { it.direction == LedgerDirection.IN }
                if (outEntry == null || inEntry == null) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Transfer wajib memiliki 1 entri OUT dan 1 entri IN.")
                    )
                }
                if (outEntry.accountId == inEntry.accountId) {
                    return DomainResult.Failure(
                        DomainError.ValidationError(
                            message = "Akun kas asal dan tujuan harus berbeda.",
                            fieldErrors = mapOf("destinationAccountId" to "Pilih akun tujuan yang berbeda.")
                        )
                    )
                }
                if (outEntry.amount != headerAmount || inEntry.amount != headerAmount) {
                    return DomainResult.Failure(
                        DomainError.ValidationError("Nominal OUT, IN, dan header transfer harus sama persis.")
                    )
                }
                DomainResult.Success(Unit)
            }
        }
    }

    /**
     * Master Spec §10.7:
     * Validasi saldo berjalan kronologis per akun.
     * Pada tanggal yang sama, OPENING_BALANCE dan IN dihitung sebelum OUT,
     * lalu saldo akhir setiap tanggal tidak boleh turun di bawah Rp0.
     */
    fun validateChronologicalAccountBalance(
        accountId: String,
        accountName: String,
        existingPostedMovements: List<PostedLedgerMovement>,
        additionalMovements: List<PostedLedgerMovement> = emptyList(),
        excludedTransactionIds: Set<String> = emptySet(),
        allowNegativeBalance: Boolean = false
    ): DomainResult<Long> {
        val combined = buildList {
            for (m in existingPostedMovements) {
                if (m.accountId == accountId && m.transactionId !in excludedTransactionIds) {
                    add(m)
                }
            }
            for (m in additionalMovements) {
                if (m.accountId == accountId && m.transactionId !in excludedTransactionIds) {
                    add(m)
                }
            }
        }.sortedWith(
            compareBy<PostedLedgerMovement> { it.transactionDate }
                .thenBy { if (it.transactionType == CashTransactionType.OPENING_BALANCE) 0 else 1 }
                .thenBy { if (it.direction == LedgerDirection.IN) 0 else 1 }
                .thenBy { it.transactionCreatedAt }
                .thenBy { it.entryId }
        )

        var runningBalance = 0L
        val byDate = combined.groupBy { it.transactionDate }

        for ((date, dayMovements) in byDate) {
            var dayIn = 0L
            var dayOut = 0L
            for (m in dayMovements) {
                when (m.direction) {
                    LedgerDirection.IN -> dayIn = SafeMoneyMath.addExact(dayIn, m.amount)
                    LedgerDirection.OUT -> dayOut = SafeMoneyMath.addExact(dayOut, m.amount)
                }
            }
            val availableBeforeOut = SafeMoneyMath.addExact(runningBalance, dayIn)
            if (!allowNegativeBalance && availableBeforeOut < dayOut) {
                return DomainResult.Failure(
                    DomainError.InsufficientBalance(
                        accountName = accountName,
                        availableBalance = availableBeforeOut,
                        requiredAmount = dayOut,
                        asOfDate = date
                    )
                )
            }
            runningBalance = SafeMoneyMath.subtractExact(availableBeforeOut, dayOut)
        }

        return DomainResult.Success(runningBalance)
    }

    /**
     * Master Spec §9.9 & §11.2:
     * Status tagihan iuran dihitung tunggal dari amountSnapshot, total pembayaran POSTED, dan status waive.
     */
    fun calculateDuesBillStatus(
        amountSnapshot: Long,
        postedPaidTotal: Long,
        waivedAt: Long?
    ): DuesBillStatus {
        if (waivedAt != null) return DuesBillStatus.WAIVED
        if (postedPaidTotal <= 0L) return DuesBillStatus.UNPAID
        if (postedPaidTotal >= amountSnapshot) return DuesBillStatus.PAID
        return DuesBillStatus.PARTIAL
    }

    /**
     * Master Spec §9.11:
     * Sisa Anggaran = Total RAB - Total Realisasi Expense POSTED
     */
    fun calculateActivityBudgetSummary(
        plannedAmounts: List<Long>,
        postedExpenseAmounts: List<Long>
    ): ActivityBudgetSummary {
        var totalRab = 0L
        for (p in plannedAmounts) {
            totalRab = SafeMoneyMath.addExact(totalRab, p)
        }
        var totalRealization = 0L
        for (e in postedExpenseAmounts) {
            totalRealization = SafeMoneyMath.addExact(totalRealization, e)
        }
        val remaining = SafeMoneyMath.subtractExact(totalRab, totalRealization)
        return ActivityBudgetSummary(
            totalRab = totalRab,
            totalRealization = totalRealization,
            remainingBudget = remaining
        )
    }
}

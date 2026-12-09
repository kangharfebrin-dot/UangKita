package com.example.domain.financial

import com.example.domain.model.CashTransactionType
import com.example.domain.model.TransactionPurpose
import com.example.domain.model.TransactionStatus

data class CategoryReportRow(
    val categoryName: String,
    val totalAmount: Long,
    val transactionCount: Int,
    val percentagePermille: Int // 0..1000 (integer-based, e.g., 255 = 25.5%)
)

data class MonthlyBarData(
    val monthIndex: Int, // 0..11
    val income: Long,
    val expense: Long
)

data class PeriodFinancialReport(
    val startDate: String,
    val endDate: String,
    val openingBalance: Long,
    val closingBalance: Long,
    val cashFlow: CashFlowSummary,
    val incomeByCategory: List<CategoryReportRow>,
    val expenseByCategory: List<CategoryReportRow>,
    val monthlyBars: List<MonthlyBarData>
)

/**
 * Kalkulator laporan keuangan organisasi (bulanan, tahunan, rentang tanggal).
 * Menggunakan sumber perhitungan yang sama dengan BalanceCalculator.
 */
object FinancialReportCalculator {

    fun buildPeriodReport(
        startDate: String,
        endDate: String,
        allPostedMovements: List<PostedLedgerMovement>,
        periodTransactions: List<TransactionBalanceInput>,
        categoryNamesById: Map<String, String>,
        accountFilterId: String? = null
    ): PeriodFinancialReport {
        val relevantMovements = if (accountFilterId == null) {
            allPostedMovements
        } else {
            allPostedMovements.filter { it.accountId == accountFilterId }
        }

        // Opening balance = sum of all movements strictly BEFORE startDate
        var openingBalance = 0L
        for (m in relevantMovements) {
            if (m.transactionDate < startDate) {
                openingBalance = when (m.direction) {
                    com.example.domain.model.LedgerDirection.IN -> SafeMoneyMath.addExact(openingBalance, m.amount)
                    com.example.domain.model.LedgerDirection.OUT -> SafeMoneyMath.subtractExact(openingBalance, m.amount)
                }
            }
        }

        // Closing balance = sum of all movements up to and including endDate
        var closingBalance = 0L
        for (m in relevantMovements) {
            if (m.transactionDate <= endDate) {
                closingBalance = when (m.direction) {
                    com.example.domain.model.LedgerDirection.IN -> SafeMoneyMath.addExact(closingBalance, m.amount)
                    com.example.domain.model.LedgerDirection.OUT -> SafeMoneyMath.subtractExact(closingBalance, m.amount)
                }
            }
        }

        val cashFlow = BalanceCalculator.calculateCashFlowSummary(periodTransactions)

        val postedOperational = periodTransactions.filter {
            it.status == TransactionStatus.POSTED &&
                it.purpose != TransactionPurpose.CASH_ADJUSTMENT &&
                it.purpose != TransactionPurpose.OPENING_BALANCE &&
                it.type != CashTransactionType.TRANSFER
        }

        val incomeByCategory = buildCategoryBreakdown(
            postedOperational.filter { it.type == CashTransactionType.INCOME },
            cashFlow.operationalIncome,
            categoryNamesById
        )
        val expenseByCategory = buildCategoryBreakdown(
            postedOperational.filter { it.type == CashTransactionType.EXPENSE },
            cashFlow.operationalExpense,
            categoryNamesById
        )

        val monthlyIncome = LongArray(12)
        val monthlyExpense = LongArray(12)
        for (tx in postedOperational) {
            val monthPart = tx.transactionDate.substringOrNull(5, 7)?.toIntOrNull()
            if (monthPart != null && monthPart in 1..12) {
                val idx = monthPart - 1
                when (tx.type) {
                    CashTransactionType.INCOME -> monthlyIncome[idx] = SafeMoneyMath.addExact(monthlyIncome[idx], tx.amount)
                    CashTransactionType.EXPENSE -> monthlyExpense[idx] = SafeMoneyMath.addExact(monthlyExpense[idx], tx.amount)
                    else -> Unit
                }
            }
        }

        val monthlyBars = (0..11).map { idx ->
            MonthlyBarData(
                monthIndex = idx,
                income = monthlyIncome[idx],
                expense = monthlyExpense[idx]
            )
        }

        return PeriodFinancialReport(
            startDate = startDate,
            endDate = endDate,
            openingBalance = openingBalance,
            closingBalance = closingBalance,
            cashFlow = cashFlow,
            incomeByCategory = incomeByCategory,
            expenseByCategory = expenseByCategory,
            monthlyBars = monthlyBars
        )
    }

    private fun buildCategoryBreakdown(
        transactions: List<TransactionBalanceInput>,
        totalAmount: Long,
        categoryNamesById: Map<String, String>
    ): List<CategoryReportRow> {
        if (transactions.isEmpty()) return emptyList()
        val grouped = mutableMapOf<String, Pair<Long, Int>>()
        for (tx in transactions) {
            val name = tx.categoryId?.let { categoryNamesById[it] } ?: "Lainnya"
            val prev = grouped[name] ?: (0L to 0)
            grouped[name] = SafeMoneyMath.addExact(prev.first, tx.amount) to (prev.second + 1)
        }
        return grouped.entries
            .map { (name, pair) ->
                val permille = if (totalAmount > 0L) {
                    ((pair.first * 1000L) / totalAmount).toInt().coerceIn(0, 1000)
                } else {
                    0
                }
                CategoryReportRow(
                    categoryName = name,
                    totalAmount = pair.first,
                    transactionCount = pair.second,
                    percentagePermille = permille
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    private fun String.substringOrNull(start: Int, end: Int): String? {
        return if (length >= end) substring(start, end) else null
    }
}

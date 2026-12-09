package com.example

import com.example.domain.financial.AccountBalanceInput
import com.example.domain.financial.BalanceCalculator
import com.example.domain.financial.FinancialReportCalculator
import com.example.domain.financial.LedgerEntryInput
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.MoneyParser
import com.example.domain.financial.PostedLedgerMovement
import com.example.domain.financial.SafeMoneyMath
import com.example.domain.financial.TransactionBalanceInput
import com.example.domain.model.CashTransactionType
import com.example.domain.model.DomainError
import com.example.domain.model.DomainResult
import com.example.domain.model.DuesBillStatus
import com.example.domain.model.LedgerDirection
import com.example.domain.model.TransactionPurpose
import com.example.domain.model.TransactionStatus
import com.example.utils.ExportUtils
import com.example.utils.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pengujian algoritma keuangan Karang Taruna sesuai Master Spec §19 (Test Vectors).
 */
class FinancialAlgorithmTest {

    @Test
    fun `money parser accepts valid rupiah formats and rejects invalid inputs`() {
        assertEquals(1000L, (MoneyParser.parsePositiveRupiah("1000") as DomainResult.Success).data)
        assertEquals(1000L, (MoneyParser.parsePositiveRupiah("Rp 1.000") as DomainResult.Success).data)
        assertEquals(1250000L, (MoneyParser.parsePositiveRupiah("1.250.000") as DomainResult.Success).data)

        assertTrue(MoneyParser.parsePositiveRupiah("").isFailure)
        assertTrue(MoneyParser.parsePositiveRupiah("0").isFailure)
        assertTrue(MoneyParser.parsePositiveRupiah("-5000").isFailure)
        assertTrue(MoneyParser.parsePositiveRupiah("1,5").isFailure)
        assertTrue(MoneyParser.parsePositiveRupiah("99999999999999999999999").isFailure)

        assertEquals("Rp1.250.000", MoneyFormatter.format(1250000L))
        assertEquals("-Rp50.000", MoneyFormatter.format(-50000L))
        assertEquals("Rp0", MoneyFormatter.format(0L))
    }

    @Test
    fun `legacy double conversion rejects NaN, negative, and fractional values`() {
        assertEquals(150000L, (MoneyParser.convertLegacyDoubleStrict(150000.0) as DomainResult.Success).data)
        assertTrue(MoneyParser.convertLegacyDoubleStrict(Double.NaN).isFailure)
        assertTrue(MoneyParser.convertLegacyDoubleStrict(-100.0).isFailure)
        assertTrue(MoneyParser.convertLegacyDoubleStrict(100.5).isFailure)
    }

    @Test
    fun `TV 19_1 basic balance separates opening balance from operational income`() {
        val accs = listOf(AccountBalanceInput("a1", "Kas Tunai", true))
        val txs = listOf(
            TransactionBalanceInput("t1", CashTransactionType.OPENING_BALANCE, TransactionPurpose.OPENING_BALANCE, TransactionStatus.POSTED, 500_000L, "2026-01-01", null, null, 1L),
            TransactionBalanceInput("t2", CashTransactionType.INCOME, TransactionPurpose.OPERATIONAL, TransactionStatus.POSTED, 100_000L, "2026-01-02", "c1", null, 2L),
            TransactionBalanceInput("t3", CashTransactionType.EXPENSE, TransactionPurpose.OPERATIONAL, TransactionStatus.POSTED, 75_000L, "2026-01-03", "c2", null, 3L)
        )
        val ledgers = listOf(
            LedgerEntryInput("l1", "t1", "a1", LedgerDirection.IN, 500_000L),
            LedgerEntryInput("l2", "t2", "a1", LedgerDirection.IN, 100_000L),
            LedgerEntryInput("l3", "t3", "a1", LedgerDirection.OUT, 75_000L)
        )

        val balances = BalanceCalculator.calculateBalancesFromTransactions(accs, txs, ledgers)
        val total = BalanceCalculator.calculateOrganizationTotalBalance(balances)
        val cashFlow = BalanceCalculator.calculateCashFlowSummary(txs)

        assertEquals(525_000L, total)
        assertEquals(100_000L, cashFlow.operationalIncome)
        assertEquals(75_000L, cashFlow.operationalExpense)
        assertEquals(500_000L, cashFlow.openingBalanceTotal)
    }

    @Test
    fun `TV 19_2 transfer preserves total org balance and does not affect operational income or expense`() {
        val accs = listOf(
            AccountBalanceInput("tunai", "Kas Tunai", true),
            AccountBalanceInput("bank", "Rekening Bank", true)
        )
        val txs = listOf(
            TransactionBalanceInput("ob1", CashTransactionType.OPENING_BALANCE, TransactionPurpose.OPENING_BALANCE, TransactionStatus.POSTED, 500_000L, "2026-01-01", null, null, 1L),
            TransactionBalanceInput("ob2", CashTransactionType.OPENING_BALANCE, TransactionPurpose.OPENING_BALANCE, TransactionStatus.POSTED, 100_000L, "2026-01-01", null, null, 2L),
            TransactionBalanceInput("trf", CashTransactionType.TRANSFER, TransactionPurpose.OPERATIONAL, TransactionStatus.POSTED, 200_000L, "2026-01-02", null, null, 3L)
        )
        val ledgers = listOf(
            LedgerEntryInput("l1", "ob1", "tunai", LedgerDirection.IN, 500_000L),
            LedgerEntryInput("l2", "ob2", "bank", LedgerDirection.IN, 100_000L),
            LedgerEntryInput("l3", "trf", "tunai", LedgerDirection.OUT, 200_000L),
            LedgerEntryInput("l4", "trf", "bank", LedgerDirection.IN, 200_000L)
        )

        val balances = BalanceCalculator.calculateBalancesFromTransactions(accs, txs, ledgers)
        val tunaiBal = balances.first { it.accountId == "tunai" }.balance
        val bankBal = balances.first { it.accountId == "bank" }.balance
        val total = BalanceCalculator.calculateOrganizationTotalBalance(balances)
        val cashFlow = BalanceCalculator.calculateCashFlowSummary(txs)

        assertEquals(300_000L, tunaiBal)
        assertEquals(300_000L, bankBal)
        assertEquals(600_000L, total)
        assertEquals(0L, cashFlow.operationalIncome)
        assertEquals(0L, cashFlow.operationalExpense)
        assertEquals(200_000L, cashFlow.transferVolume)
    }

    @Test
    fun `TV 19_4 and 19_5 chronological validation rejects negative balance including backdated expense`() {
        val existing = listOf(
            PostedLedgerMovement("l1", "t1", "a1", LedgerDirection.IN, 50_000L, "2026-02-01", CashTransactionType.OPENING_BALANCE, 1L),
            PostedLedgerMovement("l2", "t2", "a1", LedgerDirection.IN, 100_000L, "2026-02-10", CashTransactionType.INCOME, 2L)
        )
        // Backdated expense on 2026-02-05 of 75_000 (balance on Feb 5 is only 50_000 even though Feb 10 has 150_000!)
        val backdated = PostedLedgerMovement("l3", "t3", "a1", LedgerDirection.OUT, 75_000L, "2026-02-05", CashTransactionType.EXPENSE, 3L)

        val res = BalanceCalculator.validateChronologicalAccountBalance(
            accountId = "a1",
            accountName = "Kas Tunai",
            existingPostedMovements = existing,
            additionalMovements = listOf(backdated)
        )
        assertTrue(res is DomainResult.Failure && res.error is DomainError.InsufficientBalance)
    }

    @Test
    fun `archived account with balance still counts in total organization balance`() {
        val accs = listOf(
            AccountBalanceInput("a1", "Kas Tunai", true),
            AccountBalanceInput("a2", "Kas Lama", false)
        )
        val txs = listOf(
            TransactionBalanceInput("t1", CashTransactionType.OPENING_BALANCE, TransactionPurpose.OPENING_BALANCE, TransactionStatus.POSTED, 100_000L, "2026-01-01", null, null, 1L),
            TransactionBalanceInput("t2", CashTransactionType.OPENING_BALANCE, TransactionPurpose.OPENING_BALANCE, TransactionStatus.POSTED, 50_000L, "2026-01-01", null, null, 2L)
        )
        val ledgers = listOf(
            LedgerEntryInput("l1", "t1", "a1", LedgerDirection.IN, 100_000L),
            LedgerEntryInput("l2", "t2", "a2", LedgerDirection.IN, 50_000L)
        )
        val balances = BalanceCalculator.calculateBalancesFromTransactions(accs, txs, ledgers)
        assertEquals(150_000L, BalanceCalculator.calculateOrganizationTotalBalance(balances))
    }

    @Test
    fun `dues bill status and activity RAB calculation match master spec`() {
        assertEquals(DuesBillStatus.UNPAID, BalanceCalculator.calculateDuesBillStatus(100_000L, 0L, null))
        assertEquals(DuesBillStatus.PARTIAL, BalanceCalculator.calculateDuesBillStatus(100_000L, 40_000L, null))
        assertEquals(DuesBillStatus.PAID, BalanceCalculator.calculateDuesBillStatus(100_000L, 100_000L, null))
        assertEquals(DuesBillStatus.WAIVED, BalanceCalculator.calculateDuesBillStatus(100_000L, 0L, 12345L))

        val rab = BalanceCalculator.calculateActivityBudgetSummary(
            plannedAmounts = listOf(200_000L, 300_000L),
            postedExpenseAmounts = listOf(150_000L, 100_000L)
        )
        assertEquals(500_000L, rab.totalRab)
        assertEquals(250_000L, rab.totalRealization)
        assertEquals(250_000L, rab.remainingBudget)
    }

    @Test
    fun `CSV cell escaping prevents formula injection and PIN hasher verifies salted hash`() {
        assertEquals("\"'=SUM(A1:A5)\"", ExportUtils.escapeCsvCell("=SUM(A1:A5)"))
        assertEquals("\"'+cmd\"", ExportUtils.escapeCsvCell("+cmd"))
        assertEquals("\"Normal\"", ExportUtils.escapeCsvCell("Normal"))

        val (hash, salt) = PinHasher.hashPin("123456")
        assertTrue(PinHasher.verifyPin("123456", hash, salt))
        assertFalse(PinHasher.verifyPin("000000", hash, salt))
    }

    @Test(expected = ArithmeticException::class)
    fun `SafeMoneyMath throws on overflow`() {
        SafeMoneyMath.addExact(SafeMoneyMath.MAX_SAFE_RUPIAH, 1L)
    }
}

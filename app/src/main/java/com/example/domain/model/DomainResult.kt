package com.example.domain.model

import com.example.domain.financial.MoneyFormatter

sealed class DomainResult<out T> {
    data class Success<T>(val data: T) : DomainResult<T>()
    data class Failure(val error: DomainError) : DomainResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    fun getOrNull(): T? = (this as? Success)?.data
    fun errorOrNull(): DomainError? = (this as? Failure)?.error
}

sealed class DomainError(open val message: String) {
    data class ValidationError(
        override val message: String,
        val fieldErrors: Map<String, String> = emptyMap()
    ) : DomainError(message)

    data class InsufficientBalance(
        val accountName: String,
        val availableBalance: Long,
        val requiredAmount: Long,
        val asOfDate: String
    ) : DomainError(
        "Saldo akun $accountName pada $asOfDate tidak mencukupi. Tersedia ${MoneyFormatter.format(availableBalance)}, dibutuhkan ${MoneyFormatter.format(requiredAmount)}."
    )

    data class CutoffViolation(
        val cutOffDate: String,
        val transactionDate: String
    ) : DomainError(
        "Tanggal transaksi ($transactionDate) harus setelah tanggal cut-off saldo awal ($cutOffDate)."
    )

    data class PeriodLocked(
        val periodKey: String,
        val transactionDate: String
    ) : DomainError(
        "Tanggal $transactionDate berada di periode tutup buku ($periodKey). Buka kembali periode terlebih dahulu jika perlu melakukan koreksi."
    )

    data class EntityNotFound(
        val entityName: String,
        val id: String
    ) : DomainError("$entityName tidak ditemukan.")

    data class DuplicateEntity(
        override val message: String
    ) : DomainError(message)

    data class InvalidStateTransition(
        override val message: String
    ) : DomainError(message)

    data class IdempotencyConflict(
        override val message: String = "Permintaan yang sama sedang atau sudah diproses."
    ) : DomainError(message)

    data class ArithmeticOverflow(
        override val message: String = "Nominal melebihi batas aman perhitungan aplikasi."
    ) : DomainError(message)

    data class DatabaseFailure(
        override val message: String = "Terjadi kegagalan saat menyimpan data ke database."
    ) : DomainError(message)

    data class BackupFormatUnsupported(
        override val message: String = "Format atau versi file backup tidak didukung."
    ) : DomainError(message)

    data class BackupCorrupted(
        override val message: String = "File backup rusak atau checksum tidak cocok."
    ) : DomainError(message)

    data class RestoreValidationFailed(
        override val message: String = "Validasi integritas restore gagal. Database aktif tetap aman."
    ) : DomainError(message)
}

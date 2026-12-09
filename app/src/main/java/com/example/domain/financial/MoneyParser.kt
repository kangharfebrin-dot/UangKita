package com.example.domain.financial

import com.example.domain.model.DomainError
import com.example.domain.model.DomainResult
import kotlin.math.abs

/**
 * Parser nominal Rupiah bulat berbasis Long (menolak kosong, nol, negatif, desimal pecahan, dan overflow).
 */
object MoneyParser {

    fun parsePositiveRupiah(rawInput: String, fieldName: String = "amount"): DomainResult<Long> {
        val parsed = parseRupiahInternal(rawInput, allowZero = false, fieldName = fieldName)
        return parsed
    }

    fun parseNonNegativeRupiah(rawInput: String, fieldName: String = "amount"): DomainResult<Long> {
        return parseRupiahInternal(rawInput, allowZero = true, fieldName = fieldName)
    }

    private fun parseRupiahInternal(
        rawInput: String,
        allowZero: Boolean,
        fieldName: String
    ): DomainResult<Long> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return DomainResult.Failure(
                DomainError.ValidationError(
                    message = "Nominal wajib diisi.",
                    fieldErrors = mapOf(fieldName to "Nominal tidak boleh kosong.")
                )
            )
        }

        // Strip leading "Rp" / "rp" and whitespace
        val withoutPrefix = trimmed
            .replace(Regex("^[Rr][Pp]\\.?\\s*"), "")
            .trim()

        if (withoutPrefix.isEmpty()) {
            return DomainResult.Failure(
                DomainError.ValidationError(
                    message = "Nominal wajib diisi.",
                    fieldErrors = mapOf(fieldName to "Nominal tidak boleh kosong.")
                )
            )
        }

        if (withoutPrefix.startsWith("-")) {
            return DomainResult.Failure(
                DomainError.ValidationError(
                    message = "Nominal tidak boleh bernilai negatif.",
                    fieldErrors = mapOf(fieldName to "Gunakan angka positif.")
                )
            )
        }

        // Reject decimal comma (e.g. "1,5" or "1000,50")
        if (withoutPrefix.contains(",")) {
            return DomainResult.Failure(
                DomainError.ValidationError(
                    message = "Nominal Rupiah harus bilangan bulat tanpa pecahan desimal.",
                    fieldErrors = mapOf(fieldName to "Desimal tidak didukung untuk Rupiah bulat.")
                )
            )
        }

        // Validate dot usage: only valid Indonesian thousand grouping (e.g. 1.000 or 1.250.000) or plain digits
        val normalizedDigits = if (withoutPrefix.contains(".")) {
            val parts = withoutPrefix.split(".")
            val validGrouping = parts.isNotEmpty() &&
                parts.first().matches(Regex("^\\d{1,3}$")) &&
                parts.drop(1).all { it.matches(Regex("^\\d{3}$")) }
            if (!validGrouping) {
                return DomainResult.Failure(
                    DomainError.ValidationError(
                        message = "Format nominal tidak valid. Gunakan angka bulat atau pemisah ribuan titik (contoh: 1.250.000).",
                        fieldErrors = mapOf(fieldName to "Format nominal tidak valid.")
                    )
                )
            }
            parts.joinToString("")
        } else {
            if (!withoutPrefix.matches(Regex("^\\d+$"))) {
                return DomainResult.Failure(
                    DomainError.ValidationError(
                        message = "Nominal hanya boleh berisi angka.",
                        fieldErrors = mapOf(fieldName to "Gunakan angka bulat yang valid.")
                    )
                )
            }
            withoutPrefix
        }

        val value = normalizedDigits.toLongOrNull()
            ?: return DomainResult.Failure(DomainError.ArithmeticOverflow())

        return if (allowZero) {
            SafeMoneyMath.validateNonNegativeAmount(value, fieldName)
        } else {
            SafeMoneyMath.validatePositiveAmount(value, fieldName)
        }
    }

    /**
     * Validasi konversi aman dari Double legacy ke Long Rupiah bulat (Master Spec §12.3).
     * Menolak NaN, Infinite, negatif, overflow, atau pecahan desimal yang tidak bulat.
     */
    fun convertLegacyDoubleStrict(value: Double): DomainResult<Long> {
        if (!value.isFinite()) {
            return DomainResult.Failure(DomainError.ValidationError("Nominal legacy tidak valid (NaN/Infinite)."))
        }
        if (value <= 0.0) {
            return DomainResult.Failure(DomainError.ValidationError("Nominal legacy harus lebih dari 0."))
        }
        if (value > SafeMoneyMath.MAX_SAFE_RUPIAH.toDouble()) {
            return DomainResult.Failure(DomainError.ArithmeticOverflow())
        }
        val rounded = value.toLong()
        if (value - rounded.toDouble() != 0.0) {
            return DomainResult.Failure(
                DomainError.ValidationError("Nominal legacy memiliki pecahan desimal ($value) yang perlu ditinjau manual.")
            )
        }
        return SafeMoneyMath.validatePositiveAmount(rounded)
    }
}

/**
 * Formatter Rupiah berbasis integer murni tanpa Double/Float.
 */
object MoneyFormatter {

    fun format(amount: Long): String {
        val isNegative = amount < 0L
        val digits = if (amount == Long.MIN_VALUE) {
            "9223372036854775808"
        } else {
            abs(amount).toString()
        }
        val grouped = groupThousands(digits)
        return if (isNegative) "-Rp$grouped" else "Rp$grouped"
    }

    fun formatSigned(amount: Long): String {
        return when {
            amount > 0L -> "+${format(amount)}"
            else -> format(amount)
        }
    }

    fun formatPlainDigits(amount: Long): String {
        val isNegative = amount < 0L
        val digits = abs(amount).toString()
        val grouped = groupThousands(digits)
        return if (isNegative) "-$grouped" else grouped
    }

    private fun groupThousands(digits: String): String {
        val sb = StringBuilder(digits.length + digits.length / 3)
        val len = digits.length
        for (i in 0 until len) {
            sb.append(digits[i])
            val remaining = len - i - 1
            if (remaining > 0 && remaining % 3 == 0) {
                sb.append('.')
            }
        }
        return sb.toString()
    }
}

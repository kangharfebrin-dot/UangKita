package com.example.domain.model

enum class AccountType(val label: String) {
    CASH("Kas Tunai"),
    BANK("Rekening Bank"),
    EWALLET("E-Wallet"),
    OTHER("Akun Lainnya")
}

enum class CategoryDirection(val label: String) {
    INCOME("Kas Masuk"),
    EXPENSE("Kas Keluar")
}

enum class CashTransactionType(val label: String) {
    OPENING_BALANCE("Saldo Awal"),
    INCOME("Kas Masuk"),
    EXPENSE("Kas Keluar"),
    TRANSFER("Transfer Antar-Akun")
}

enum class TransactionPurpose(val label: String) {
    OPERATIONAL("Operasional"),
    OPENING_BALANCE("Saldo Awal"),
    DUES_PAYMENT("Pembayaran Iuran"),
    CASH_ADJUSTMENT("Penyesuaian Kas Opname")
}

enum class TransactionStatus(val label: String) {
    DRAFT("Draft"),
    POSTED("Tercatat"),
    VOIDED("Dibatalkan")
}

enum class LedgerDirection {
    IN,
    OUT
}

enum class MemberStatus(val label: String) {
    ACTIVE("Aktif"),
    INACTIVE("Nonaktif")
}

enum class DuesFrequency(val label: String) {
    WEEKLY("Mingguan"),
    MONTHLY("Bulanan"),
    QUARTERLY("Triwulanan"),
    YEARLY("Tahunan"),
    CUSTOM("Khusus")
}

enum class DuesBillStatus(val label: String) {
    UNPAID("Belum Bayar"),
    PARTIAL("Sebagian"),
    PAID("Lunas"),
    WAIVED("Dibebaskan")
}

enum class ActivityStatus(val label: String) {
    PLANNED("Direncanakan"),
    ONGOING("Berlangsung"),
    COMPLETED("Selesai"),
    CANCELLED("Dibatalkan")
}

enum class PeriodStatus(val label: String) {
    OPEN("Terbuka"),
    CLOSED("Tutup Buku")
}

enum class PeriodEventType(val label: String) {
    CLOSE("Tutup Buku"),
    REOPEN("Buka Kembali")
}

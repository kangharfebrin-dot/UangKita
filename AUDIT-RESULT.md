# AUDIT-RESULT — Transformasi UangKita Menjadi Aplikasi Kas Karang Taruna

**Tanggal Audit:** 8 Desember 2026  
**Repository Aktif:** `https://github.com/kangharfebrin-dot/UangKita`  
**Repository Referensi:** `https://github.com/kangharfebrin-dot/bedahara_g`  
**Pedoman Utama:** `MASTER_SPEC_UANGKITA_KAS_KARANGTARUNA.md`

---

## 1. Status Git & Lingkungan Build

- **Branch aktif:** `main` (`da675b4 Initial commit`, bersih dari riwayat author lama).
- **Perubahan lokal:** Belum ada perubahan sebelum audit; file `MASTER_SPEC_UANGKITA_KAS_KARANGTARUNA.md` tersedia di root workspace.
- **Stack Gradle:** AGP `9.1.1`, Kotlin `2.2.10`, KSP `2.3.5`, Room `2.7.0`, Compose BOM `2024.09.00`, Navigation Compose `2.8.9`, FastExcel `0.18.4`, Robolectric `4.16.1`, Roborazzi `1.59.0`.
- **Lingkungan Lokal:** Android SDK tersedia di `%LOCALAPPDATA%\Android\Sdk`, Android Studio JBR (OpenJDK 25.0.3) tersedia, Gradle `9.4.1` tersedia di cache wrapper lokal; `gradlew.bat` dan `local.properties` belum ada di repo sehingga perlu disiapkan untuk eksekusi `.\gradlew.bat test` dan `.\gradlew.bat assembleDebug`.

---

## 2. Audit Struktur & Source Code UangKita Saat Ini

### 2.1 File & Path Aktual
- Entrypoint: `app/src/main/java/com/example/MoneyTrackerApp.kt`, `app/src/main/java/com/example/MainActivity.kt`
- Data (Room v2):
  - `data/AppDatabase.kt` (`@Database(entities = [Transaction::class, Book::class], version = 2, exportSchema = false)`, memakai `.fallbackToDestructiveMigration()`)
  - `data/Transaction.kt` (`id: Int`, `type: TransactionType(INCOME, EXPENSE)`, `amount: Double`, `category: String`, `description: String`, `dateMillis: Long`, `bookId: Int`)
  - `data/Book.kt` (`id: Int`, `name: String`, `isDefault: Boolean`)
  - `data/TransactionDao.kt`, `data/BookDao.kt`, `data/TransactionRepository.kt`
- ViewModel:
  - `ui/viewmodel/MainViewModel.kt` (masih berbasis `Book`, menyertakan `insertSampleBook()` dengan data dummy personal `Double`)
  - `ui/viewmodel/AddEditViewModel.kt` (masih menerima `Double`, memungkinkan edit & hapus langsung)
  - `ui/viewmodel/ReportViewModel.kt` (menghitung total dengan `Double` secara langsung)
- UI & Theme:
  - `ui/theme/Color.kt`, `Theme.kt`, `Type.kt` — Fluent Design / Material 3 Light & Dark, gradient 3-stop (`FluentGradientLight1..3`, `FluentGradientDark1..3`), aksen Emerald (Income) & Rose (Expense). **WAJIB DIPERTAHANKAN.**
  - `ui/screens/HomeScreen.kt` (2.702 baris): TopAppBar + switcher, balance card gradient, search & filter (tipe, kategori, tanggal), swipe gesture, detail dialog, menu titik tiga, backup/restore.
  - `ui/screens/AddEditScreen.kt` (555 baris): Type switcher, input nominal dengan thousand separator, dropdown kategori, date picker, keterangan.
  - `ui/screens/ReportScreen.kt` (1.040 baris): Mode bulanan/tahunan, grafik batang, analisis kategori, ekspor PDF/XLSX/CSV.
- Utils:
  - `utils/ExportUtils.kt` (1.292 baris): PDF (`PdfDocument`), Excel (`FastExcel`), CSV.
  - `utils/BackupUtils.kt` (141 baris): JSON array sederhana tanpa manifest versi, tanpa checksum, tanpa staging restore.
- Tests:
  - `app/src/test/java/com/example/ExampleUnitTest.kt`, `ExampleRobolectricTest.kt`, `GreetingScreenshotTest.kt`.

---

## 3. Gap Analysis: UangKita vs Master Spec & Referensi `bedahara_g`

| Area | UangKita Saat Ini | Target Master Spec (Referensi `bedahara_g`) | Status |
|---|---|---|---|
| Identitas & Setup | Langsung masuk ke `Buku Utama` | Setup Organisasi Karang Taruna, 1 Bendahara, akun utama, saldo awal, cut-off, PIN opsional | Belum ada |
| Wadah Saldo | `Book` (Buku Keuangan pribadi) | `CashAccount` (Akun Kas: Tunai, Bank, E-Wallet, Lainnya) + arsip | Belum ada |
| Tipe Nominal | `Double` | `Long` rupiah bulat + `SafeMoneyMath` anti-overflow + `MoneyParser` | Belum ada |
| Model Transaksi | `Transaction` (INCOME/EXPENSE, bisa edit/hapus) | `CashTransaction` (`OPENING_BALANCE`, `INCOME`, `EXPENSE`, `TRANSFER`; status `DRAFT`, `POSTED`, `VOIDED`; purpose; `idempotencyKey`; `replacesTransactionId`) | Belum ada |
| Sumber Saldo | Sum langsung dari `Transaction.amount` di Composable/VM | `LedgerEntry` (IN/OUT) + `BalanceCalculator` tunggal & validasi saldo kronologis | Belum ada |
| Transfer | Tidak ada (hanya kategori teks "Pindah Kas") | Transfer atomik dengan 2 ledger (OUT asal, IN tujuan), netral terhadap total kas & arus kas operasional | Belum ada |
| Migrasi DB | `.fallbackToDestructiveMigration()`, v2 | Migration eksplisit v2 → v3 tanpa menghapus tabel `books`/`transactions` lama; diarsipkan ke `legacy_personal_books` & `legacy_personal_transactions`, dipisahkan dari kas organisasi | Kritis |
| Kategori | String bebas | Tabel `categories` berarah (`INCOME`/`EXPENSE`), bawaan sistem, arsip | Belum ada |
| Anggota & Iuran | Tidak ada | `members`, `dues_types`, `dues_bills`, `dues_payments` (bayar penuh/parsial atomik, anti double-tap, waive beralasan, void payment, kuitansi) | Belum ada |
| Kegiatan & RAB | Tidak ada | `activities`, `activity_budget_items`, realisasi dari EXPENSE POSTED | Belum ada |
| Kas Opname | Tidak ada | `cash_counts`, selisih fisik vs sistem, adjustment atomik + audit | Belum ada |
| Tutup Buku | Tidak ada | `book_periods`, `period_events` (CLOSE/REOPEN beralasan, lock tanggal periode) | Belum ada |
| Audit Log | Tidak ada | `audit_logs` (immutable via UI) | Belum ada |
| Laporan & Ekspor | Berbasis `Double` per `Book` | Berbasis domain `FinancialReportCalculator` (`Long`), memisahkan transfer & opening balance, nama organisasi & bendahara di PDF/XLSX/CSV, CSV formula-safe | Perlu upgrade |
| Backup & Restore | JSON array transaksi lama | Backup v2 penuh (semua tabel + manifest + SHA-256 checksum), staging validation restore, kompatibilitas baca backup lama | Perlu upgrade |

---

## 4. Risiko Utama & Rencana Mitigasi

1. **Kehilangan Data Lama (Kritis):** `AppDatabase` lama memakai `.fallbackToDestructiveMigration()`. Mitigasi: hapus `.fallbackToDestructiveMigration()`, buat `MIGRATION_2_3` eksplisit yang menyalin `books` → `legacy_personal_books` dan `transactions` → `legacy_personal_transactions` (tidak mencampur ke kas organisasi), lalu membuat seluruh tabel baru Karang Taruna.
2. **Inkonsistensi Perhitungan Saldo:** UI lama menghitung saldo langsung di Composable. Mitigasi: seluruh saldo, ringkasan dashboard, dan laporan wajib melalui `BalanceCalculator` dan `FinancialReportCalculator`.
3. **Korupsi Data Lintas Tabel / Double Tap:** Mitigasi: gunakan `database.withTransaction { ... }` untuk semua posting, transfer, pembayaran iuran, void, adjustment, tutup buku, dan restore; terapkan `idempotencyKey` serta loading lock pada tombol aksi.
4. **Identitas Visual UangKita Berubah:** Mitigasi: pertahankan `MyApplicationTheme`, `Color.kt`, gradient balance card, RoundedCornerShape, pola dialog/form, dan Dark/Light mode UangKita pada seluruh layar lama maupun layar baru.

---

## 5. Peta Layar & Navigasi

Mempertahankan pola navigasi ringkas UangKita dengan BottomNavigation / navigasi terstruktur bergaya Material 3 UangKita:
- **Beranda (`home`):** Dashboard Kas Karang Taruna (gradient saldo total, kartu akun kas, ringkasan arus kas & iuran, aksi cepat Kas Masuk / Kas Keluar / Transfer / Iuran, daftar transaksi terbaru + search/filter/detail/void).
- **Laporan (`report`):** Laporan Bulanan & Tahunan Kas Organisasi, grafik batang, analisis kategori, rekap iuran & kegiatan, ekspor PDF/XLSX/CSV.
- **Iuran (`dues`):** Anggota, Jenis Iuran, Tagihan, Bayar Penuh/Parsial, Waive, Kuitansi.
- **Kelola (`manage`):** Akun Kas, Kategori, Kegiatan & RAB, Kas Opname, Tutup Buku, Audit Log, Backup/Restore, Arsip Data Pribadi Lama, Pengaturan Organisasi & PIN.
- **Setup & Lock:** Layar Setup Organisasi (jika belum ada organisasi) dan Layar Kunci PIN lokal (jika PIN aktif).
- **Form Transaksi (`add_edit` / `transfer`):** Adaptasi `AddEditScreen` UangKita untuk Kas Masuk, Kas Keluar, Transfer, Draft, dan Transaksi Pengganti (`replacesTransactionId`).

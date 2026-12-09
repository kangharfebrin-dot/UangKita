# UangKita — Kas Karang Taruna 💸

Aplikasi pengelolaan **uang kas organisasi Karang Taruna** berbasis Android (offline / local-first) untuk satu Bendahara. Dibangun di atas fondasi dan identitas visual **UangKita** (Material Design 3, Fluent Light/Dark Mode, kartu saldo gradient 3-stop) dengan mesin pencatatan keuangan berbasis **Ledger & `Long` Rupiah** yang tervalidasi.

---

## Fitur Utama

1. **Setup Organisasi & Satu Bendahara**
   - Identitas Karang Taruna, Nama Bendahara, Akun Kas Utama (default `Kas Tunai`), Saldo Awal (`OPENING_BALANCE`), Tanggal Cut-Off (`Asia/Jakarta`), dan PIN kunci lokal opsional (disimpan dengan salted SHA-256).
2. **Multi-Akun Kas & Ledger Atomik**
   - Kelola akun **Kas Tunai**, **Rekening Bank**, **E-Wallet**, dan **Akun Lainnya** (aktif/arsip tanpa menghapus histori).
   - **Kas Masuk**, **Kas Keluar**, **Transfer Antar-Akun** (2 ledger berpasangan OUT+IN, netral terhadap total kas & arus kas operasional), **Draft**, **Posting**, **Void beralasan**, dan **Transaksi Pengganti** (`replacesTransactionId`).
   - Seluruh nominal menggunakan `Long` Rupiah bulat dengan `SafeMoneyMath` anti-overflow dan validasi saldo berjalan kronologis.
3. **Anggota, Iuran, & Kuitansi**
   - Kelola data anggota (aktif/nonaktif), jenis iuran, generate tagihan unik per periode (`(member_id, dues_type_id, period_key)`).
   - Pembayaran **Lunas** dan **Parsial** secara atomik (`withTransaction` + `idempotencyKey`), pembebasan tagihan (**Waive** beralasan), pembatalan (**Void**) pembayaran, serta **Kuitansi Iuran** siap bagikan via Android Share Intent.
4. **Kegiatan & RAB**
   - Rencana Anggaran Biaya (RAB) per kegiatan; realisasi dihitung otomatis dari transaksi `EXPENSE` berstatus `POSTED` yang terhubung ke kegiatan.
5. **Kontrol Kas: Kas Opname, Tutup Buku, & Audit Log**
   - **Kas Opname:** Bandingkan kas fisik vs saldo sistem, opsional buat transaksi penyesuaian `CASH_ADJUSTMENT` atomik + audit.
   - **Tutup Buku / Periode:** Kunci rentang tanggal periode dengan snapshot revisi dan cegah perubahan jika masih ada draft; dukung buka kembali periode dengan alasan wajib.
   - **Audit Log:** Catatan riwayat aktivitas keuangan (read-only).
6. **Laporan Bulanan/Tahunan & Ekspor**
   - Laporan bulanan & tahunan berbasis `FinancialReportCalculator`, grafik batang, analisis persentase kategori, serta ekspor **PDF**, **Excel (.xlsx)**, dan **CSV** (formula-safe).
7. **Backup Penuh v2 & Staging Restore**
   - Backup penuh seluruh tabel organisasi dengan manifest versi dan checksum **SHA-256**.
   - Restore memvalidasi ukuran, versi, checksum, dan menguji foreign key di staging in-memory database sebelum menyentuh database aktif.
8. **Migrasi Non-Destruktif dari UangKita Personal (v2 → v3)**
   - Menghapus `.fallbackToDestructiveMigration()`.
   - Tabel personal lama (`books`, `transactions`) diarsipkan ke `legacy_personal_books` & `legacy_personal_transactions` tanpa dicampurkan ke kas organisasi, dengan wizard impor eksplisit di menu **Kelola → Arsip Data Pribadi Lama**.

---

## Arsitektur & Teknologi

- **Bahasa:** Kotlin 2.2
- **UI:** Jetpack Compose + Material Design 3 (UangKita Fluent Light/Dark Theme)
- **Arsitektur:** MVVM + Domain Financial Calculators + Repository (`StateFlow` / `Flow`)
- **Database:** Room 2.7 (SQLite, 17 entitas, Foreign Key `RESTRICT`, Migration `MIGRATION_1_2` & `MIGRATION_2_3`)
- **Ekspor:** Android Native `PdfDocument`, `FastExcel`, CSV formula-safe

---

## Cara Menjalankan & Menguji

1. Pastikan JDK 17–25 (atau JBR Android Studio) dan Android SDK tersedia.
2. Jalankan unit test, test algoritma keuangan, test Room & migrasi v2→v3:
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```
3. Build APK Debug:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
   Output APK tersedia di `app/build/outputs/apk/debug/app-debug.apk`.

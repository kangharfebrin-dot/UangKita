# MASTER SPECIFICATION — TRANSFORMASI UANGKITA MENJADI APLIKASI KAS KARANG TARUNA

**Dokumen:** Spesifikasi produk, UI/UX, arsitektur, database, algoritma keuangan, alur kerja, flowchart, migrasi, pengujian, dan instruksi implementasi  
**Versi dokumen:** 1.0  
**Tanggal:** 8 Desember 2026  
**Repository utama:** https://github.com/kangharfebrin-dot/UangKita  
**Repository referensi fitur:** https://github.com/kangharfebrin-dot/bedahara_g  
**Nama aplikasi:** UangKita — Kas Karang Taruna (nama final dapat disesuaikan melalui konfigurasi identitas aplikasi)  
**Pengguna operasional:** Satu Bendahara Karang Taruna  
**Platform target tahap awal:** Android  
**Mode operasi tahap awal:** Offline/local-first, satu perangkat pencatatan resmi, tanpa backend dan tanpa sinkronisasi cloud otomatis.

> Dokumen ini adalah sumber acuan utama untuk perubahan besar aplikasi. Implementasi aktual wajib mengikuti hasil audit repository. Jangan menganggap semua fitur yang tertulis di sini sudah tersedia di kode. Jangan membangun ulang proyek dari nol jika fondasi UangKita masih dapat digunakan.

---

# DAFTAR ISI

1. Ringkasan dan tujuan perubahan  
2. Keputusan produk yang tidak boleh dilanggar  
3. Analisis baseline kedua repository  
4. Ruang lingkup produk  
5. Peran pengguna dan batas penggunaan  
6. Prinsip UI/UX: UangKita sebagai sumber desain  
7. Teknologi dan arsitektur target  
8. Struktur domain dan istilah aplikasi  
9. Modul dan kebutuhan fungsional  
10. Aturan dan algoritma keuangan  
11. Rancangan database dan relasi  
12. Strategi migrasi data UangKita lama  
13. Alur operasional Bendahara  
14. Flowchart proses utama  
15. Navigasi dan katalog layar  
16. Laporan, ekspor, impor, backup, dan restore  
17. Keamanan, privasi, dan audit  
18. Validasi, penanganan kesalahan, dan konsistensi data  
19. Pengujian dan test vectors  
20. Tahapan implementasi  
21. Definition of Done  
22. Format laporan kerja Antigravity  
23. Master Prompt Eksekusi untuk Antigravity  

---

# 1. RINGKASAN DAN TUJUAN PERUBAHAN

## 1.1 Kondisi dan arah perubahan

UangKita saat ini merupakan aplikasi pencatatan keuangan pribadi. Aplikasi memiliki fitur pemasukan, pengeluaran, kategori, beberapa buku keuangan, pencarian, filter, ringkasan, grafik, laporan bulanan/tahunan, ekspor PDF/Excel/CSV, backup JSON, tema terang/gelap, serta interaksi daftar transaksi.

Aplikasi akan diubah secara konseptual dan fungsional menjadi aplikasi pengelolaan **uang kas milik organisasi Karang Taruna** yang dikelola oleh satu Bendahara.

Perubahan ini bukan sekadar mengganti teks "Uang Pribadi" menjadi "Uang Kas". Seluruh aturan data dan uang perlu berubah agar aplikasi dapat mengelola:

- Identitas Karang Taruna dan profil Bendahara.
- Saldo awal kas organisasi.
- Satu atau beberapa akun kas organisasi, seperti Kas Tunai, Rekening Bank, dan E-Wallet.
- Kas masuk, kas keluar, serta transfer antar-akun.
- Anggota Karang Taruna.
- Jenis iuran, tagihan, pembayaran penuh, dan pembayaran parsial.
- Kegiatan, RAB, dan realisasi anggaran.
- Kas opname, penyesuaian kas, dan tutup buku.
- Riwayat transaksi dan audit aktivitas.
- Laporan organisasi dan backup/restore seluruh data.

## 1.2 Pembagian sumber acuan

Kedua repository mempunyai tanggung jawab yang berbeda dan tidak boleh tertukar.

| Area | Sumber acuan | Ketentuan |
|---|---|---|
| Identitas visual | UangKita | Wajib dipertahankan dan dikembangkan konsisten |
| Warna, tema, gradient, tipografi | UangKita | Jangan diganti dengan desain KasTar |
| Kartu saldo, list transaksi, dialog, form | UangKita | Pertahankan pola visual dan interaksi yang relevan |
| Dashboard dan laporan | UangKita | Struktur visual dipertahankan, isi data diubah ke kas organisasi |
| Algoritma uang dan saldo | bedahara_g | Adaptasi aturan finansialnya ke Android + Room |
| Ledger dan transfer | bedahara_g | Jadikan acuan integritas transaksi |
| Anggota dan iuran | bedahara_g | Adaptasi ke UI UangKita |
| Void, koreksi, audit, kas opname | bedahara_g | Adaptasi aturan bisnisnya |
| Tutup buku dan periode | bedahara_g | Adaptasi aturan dan validasinya |
| Backup/restore organisasi | Keduanya | Pertahankan pola ekspor UangKita, tingkatkan validasi mengikuti prinsip bedahara_g |

**Prinsip utama: UangKita menentukan bagaimana aplikasi terlihat dan terasa; bedahara_g menjadi referensi bagaimana uang organisasi dicatat dan dihitung.**

## 1.3 Hasil akhir yang diharapkan

Aplikasi akhir harus tetap terasa seperti UangKita, tetapi penggunaannya berfokus pada bendahara organisasi.

Bendahara dapat membuka aplikasi, melihat total kas, mencatat uang masuk atau keluar, memindahkan saldo antar-akun, mengelola iuran anggota, memeriksa laporan, serta melakukan backup tanpa membutuhkan koneksi internet.

Semua nilai saldo, dashboard, laporan, dan ekspor harus berasal dari satu sumber perhitungan yang konsisten.

---

# 2. KEPUTUSAN PRODUK YANG TIDAK BOLEH DILANGGAR

1. **UangKita tetap menjadi repository utama.** Jangan memindahkan pekerjaan utama ke repository `bedahara_g`.
2. **UI/UX wajib mengikuti UangKita.** Jangan menyalin tampilan KasTar dari repository referensi.
3. Jangan membangun ulang aplikasi dari awal apabila struktur sekarang dapat dikembangkan.
4. Pertahankan Kotlin, Jetpack Compose, Material Design 3, MVVM, Room, SQLite, Coroutines, dan Flow selama audit tidak menemukan alasan teknis yang kuat untuk perubahan.
5. Model penggunaan tahap awal adalah satu organisasi, satu Bendahara, dan satu perangkat pencatatan resmi.
6. Tidak ada pemilihan role Ketua/Sekretaris/Anggota/Pembaca dan tidak ada login online.
7. Fitur inti berjalan offline. Jangan menambahkan server, API, cloud database, sinkronisasi otomatis, analytics, telemetry, iklan, atau remote config dalam ruang lingkup ini.
8. Akun kas menggantikan konsep buku keuangan personal sebagai wadah saldo.
9. Jangan mencampur data keuangan pribadi lama dengan data organisasi secara otomatis.
10. Semua nilai uang baru menggunakan `Long` rupiah bulat, bukan `Double` atau `Float`.
11. Saldo tidak boleh diedit manual. Saldo merupakan hasil perhitungan transaksi ledger yang sah.
12. Transaksi `POSTED` tidak boleh diubah atau dihapus permanen. Koreksi dilakukan melalui pembatalan/void yang beralasan dan transaksi pengganti bila diperlukan.
13. Transfer antar-akun tidak boleh dihitung sebagai pemasukan atau pengeluaran organisasi.
14. Operasi yang menyentuh lebih dari satu tabel keuangan wajib atomik.
15. Migrasi database tidak boleh menghapus data lama secara diam-diam.
16. Backup dan restore harus tervalidasi dan tidak boleh merusak database aktif ketika gagal.
17. Jangan membuat tombol palsu, angka statis, data dummy permanen, atau fitur yang hanya tampak aktif.
18. Jangan mengklaim fitur selesai, test lulus, atau build berhasil tanpa menjalankan perintah dan membaca output aktual.
19. Jangan melakukan commit, push, release, atau penghapusan data tanpa instruksi eksplisit pemilik repository.

---

# 3. ANALISIS BASELINE KEDUA REPOSITORY

Bagian ini merupakan ringkasan awal berdasarkan struktur dan file yang telah diperiksa. Antigravity tetap wajib melakukan audit ulang pada checkout lokal karena branch, commit, dan source code dapat berubah.

## 3.1 Baseline UangKita

Struktur yang telah teridentifikasi:

```text
UangKita/
├── app/
│   └── src/main/java/com/example/
│       ├── MainActivity.kt
│       ├── MoneyTrackerApp.kt
│       ├── data/
│       │   ├── AppDatabase.kt
│       │   ├── Book.kt
│       │   ├── BookDao.kt
│       │   ├── Transaction.kt
│       │   ├── TransactionDao.kt
│       │   └── TransactionRepository.kt
│       ├── ui/
│       │   ├── screens/
│       │   │   ├── HomeScreen.kt
│       │   │   ├── AddEditScreen.kt
│       │   │   └── ReportScreen.kt
│       │   ├── theme/
│       │   │   ├── Color.kt
│       │   │   ├── Theme.kt
│       │   │   └── Type.kt
│       │   └── viewmodel/
│       └── utils/
│           ├── BackupUtils.kt
│           └── ExportUtils.kt
├── screenshots/
├── README.md
└── Gradle files
```

Temuan teknis awal:

- Aplikasi menggunakan Kotlin dan Jetpack Compose.
- UI menggunakan Material Design 3.
- Pola aplikasi menggunakan ViewModel, Repository, Room, Coroutines, dan Flow.
- Entity `Transaction` yang diperiksa memakai `TransactionType.INCOME/EXPENSE` dan `amount: Double`.
- Entity transaksi memakai `bookId`.
- Entity `Book` dan `BookDao` mengelola beberapa buku keuangan.
- `AppDatabase` yang diperiksa memakai Room version 2.
- `AppDatabase` saat ini memanggil `.fallbackToDestructiveMigration()`.
- UangKita memiliki laporan PDF, XLSX, CSV dan backup JSON menurut README serta source code yang teridentifikasi.

Implikasi:

- Model `Book` dan `bookId` perlu digantikan atau dipetakan menjadi organisasi dan akun kas.
- `Double` tidak boleh menjadi tipe nilai uang pada model keuangan baru.
- Destructive migration harus dihilangkan untuk database produksi.
- Screen yang ada perlu diadaptasi, bukan dibuang dan diganti desain lain.

## 3.2 Baseline bedahara_g

Repository referensi menggunakan:

- Kotlin Multiplatform.
- Compose Multiplatform.
- SQLDelight + SQLite.
- Lapisan domain, repository, use case, dan financial calculator.
- Model organisasi, akun kas, kategori, transaksi, ledger, anggota, iuran, kegiatan, kas opname, periode, dan audit.
- Algoritma saldo berbasis ledger.
- Pembayaran iuran penuh/parsial.
- Prosedur void/koreksi, backup/restore, dan test finansial.

Path referensi yang berguna untuk audit implementasi:

```text
shared/src/commonMain/kotlin/id/karangtaruna/kastar/domain/financial/BalanceCalculator.kt
shared/src/commonMain/kotlin/id/karangtaruna/kastar/domain/financial/SafeMoneyMath.kt
shared/src/commonMain/kotlin/id/karangtaruna/kastar/domain/usecase/TransactionUseCases.kt
shared/src/commonMain/kotlin/id/karangtaruna/kastar/domain/usecase/MasterAndDuesUseCases.kt
shared/src/commonMain/kotlin/id/karangtaruna/kastar/domain/model/Entities.kt
shared/src/commonMain/kotlin/id/karangtaruna/kastar/domain/model/Enums.kt
shared/src/commonMain/sqldelight/id/karangtaruna/kastar/database/TransactionsAndActivities.sq
shared/src/commonMain/sqldelight/id/karangtaruna/kastar/database/MasterData.sq
```

Dokumen referensi bila tersedia pada branch:

```text
README.md
AGENTS.md
KasTar_INDEX.md
Perancangan_Lengkap_Bendahara_Karang_Taruna.md
KasTar_ANTIGRAVITY_PROMPT.md
AUDIT-RESULT.md
docs/FINANCIAL-ALGORITHM.md
docs/FINANCIAL-TEST-VECTORS.md
docs/DATABASE.md
docs/DATA-DICTIONARY.md
docs/DIAGRAMS.md
docs/STATE-MACHINES.md
docs/UI-UX.md
docs/IMPORT-EXPORT.md
docs/BACKUP-RESTORE.md
docs/SECURITY.md
docs/TESTING.md
```

**Penting:** jangan menyalin seluruh source SQLDelight atau Compose Multiplatform. Adaptasi aturan bisnis yang diperlukan ke implementasi Jetpack Compose + Room milik UangKita.

---

# 4. RUANG LINGKUP PRODUK

## 4.1 Fitur wajib tahap inti

- Setup organisasi dan Bendahara.
- Satu akun kas utama dan kemampuan menambah akun kas lain.
- Kas masuk.
- Kas keluar.
- Transfer antar-akun kas.
- Kategori kas masuk dan kas keluar.
- Dashboard total kas dan arus kas.
- Riwayat, detail, pencarian, filter, dan koreksi transaksi.
- Laporan bulanan dan tahunan.
- Ekspor PDF, Excel/XLSX, CSV.
- Backup dan restore data lokal.
- Migrasi aman dari database UangKita lama.

## 4.2 Fitur organisasi yang wajib direncanakan

- Data anggota.
- Jenis iuran.
- Pembuatan tagihan berdasarkan anggota dan periode.
- Pembayaran penuh dan parsial.
- Riwayat pembayaran dan kuitansi.
- Kegiatan dan RAB.
- Realisasi anggaran kegiatan.
- Kas opname.
- Tutup buku dan buka kembali periode.
- Audit log.

## 4.3 Fitur tambahan setelah fondasi stabil

- Template transaksi.
- Lampiran foto/berkas bukti.
- Ringkasan kas yang siap dibagikan.
- Pengingat backup lokal.
- Pengingat jatuh tempo iuran.
- Grafik tren dan analisis kategori lebih rinci.

## 4.4 Di luar ruang lingkup tahap ini

- Multi-role dan multi-user online.
- Login anggota.
- Backend/server organisasi.
- Cloud database dan sinkronisasi otomatis.
- Integrasi payment gateway.
- Perbankan terbuka atau akses mutasi rekening otomatis.
- Akuntansi perusahaan penuh, pajak, piutang/hutang kompleks, payroll, dan jurnal akrual.
- Penggunaan beberapa organisasi dalam satu profil.

---

# 5. PERAN PENGGUNA DAN BATAS PENGGUNAAN

## 5.1 Pengguna utama

**Bendahara** adalah satu-satunya operator aplikasi. Bendahara bertanggung jawab atas pencatatan kas, iuran, bukti, laporan, dan backup.

## 5.2 Data setup minimal

Setup awal cukup meminta:

1. Nama Karang Taruna.
2. Nama Bendahara.
3. Nama akun kas utama (default: `Kas Tunai`).
4. Saldo riil awal.
5. Tanggal cut-off saldo awal.
6. PIN lokal opsional.

Alamat, wilayah, nomor kontak, logo organisasi, masa bakti, dan informasi tambahan bisa dilengkapi kemudian melalui Pengaturan.

## 5.3 Aturan profil

- Tidak ada layar pemilihan role.
- Tidak ada UI pergantian profil.
- Tidak ada menu login anggota.
- PIN hanya berfungsi mengunci aplikasi secara lokal, bukan autentikasi server.
- Jika struktur referensi memiliki `local_users`, tabel boleh dipertahankan hanya bila dibutuhkan untuk audit/migrasi kompatibilitas; UI tetap satu Bendahara.

---

# 6. PRINSIP UI/UX — UANGKITA ADALAH SUMBER DESAIN UTAMA

## 6.1 Mandat desain

Pertahankan identitas visual UangKita. Jangan mengganti seluruh tampilan dengan UI KasTar.

UangKita harus tetap dikenali dari:

- Warna dasar, warna aksen, dan sistem warna tema.
- Kartu total saldo dengan gradient yang telah digunakan.
- Typography dan hierarki teks.
- Bentuk kartu, radius, elevation, border, dan spacing.
- Iconography dan ukuran ikon.
- Material Design 3.
- Dialog dan popup.
- Form input dan pemformatan nominal.
- Pola daftar transaksi.
- Detail transaksi.
- Pencarian, filter, dan reset filter.
- Swipe gesture yang sudah stabil.
- Grafik dan tampilan laporan.
- Light mode dan dark mode.
- Penanganan safe insets, notch, portrait, dan landscape.

## 6.2 File visual yang harus dipelajari

Audit seluruh implementasi UI aktual, sekurang-kurangnya:

```text
app/src/main/java/com/example/MainActivity.kt
app/src/main/java/com/example/ui/screens/HomeScreen.kt
app/src/main/java/com/example/ui/screens/AddEditScreen.kt
app/src/main/java/com/example/ui/screens/ReportScreen.kt
app/src/main/java/com/example/ui/theme/Color.kt
app/src/main/java/com/example/ui/theme/Theme.kt
app/src/main/java/com/example/ui/theme/Type.kt
app/src/main/java/com/example/ui/viewmodel/
```

Periksa semua screenshot di `screenshots/`. Gunakan screenshot tersebut sebagai baseline visual untuk regression review.

## 6.3 Pemetaan teks UI

| UangKita personal | Makna aplikasi baru |
|---|---|
| Total Saldo | Total Kas Karang Taruna |
| Uang Masuk | Kas Masuk / Pemasukan |
| Uang Keluar | Kas Keluar / Pengeluaran |
| Buku Keuangan | Akun Kas |
| Buku Utama | Tidak dipakai sebagai konsep buku; gunakan akun kas utama |
| Kategori personal | Kategori organisasi |
| Transaksi pribadi | Transaksi kas organisasi |
| Laporan keuangan pribadi | Laporan Kas Karang Taruna |
| Saldo per buku | Saldo per akun kas |
| Pindah Kas (jika sudah tersedia) | Transfer antar-akun kas yang terstruktur |

Gunakan istilah secara konsisten. Jangan mencampur istilah "buku", "rekening", "akun", dan "kas" tanpa definisi yang jelas.

## 6.4 Perubahan visual yang diperbolehkan

- Memindahkan atau menambah titik masuk fitur organisasi selama tetap mengikuti pola navigasi UangKita.
- Menyesuaikan label, ikon, warna semantik, konten kartu, grafik, dan formulir sesuai domain bendahara.
- Menambahkan layar anggota/iuran, akun kas, kegiatan, kas opname, tutup buku, dan audit dengan komponen UangKita.
- Memperbaiki usability, aksesibilitas, dan responsivitas tanpa mengganti identitas visual.

## 6.5 Perubahan visual yang dilarang

- Menyalin theme dan komponen KasTar sebagai theme baru.
- Menghapus gradient saldo utama tanpa alasan kuat.
- Mengganti semua kartu menjadi desain lain.
- Menghilangkan dark mode/light mode.
- Menghilangkan fitur search/filter/detail transaksi yang masih relevan.
- Mengubah navigasi secara besar-besaran sebelum audit pola navigasi UangKita.
- Menggunakan warna tanpa label/ikon sebagai satu-satunya penanda status.

## 6.6 Standar interaksi dan aksesibilitas

- Target sentuh ideal minimal 48dp.
- Nominal Rupiah harus menjadi informasi yang mudah dipindai.
- Input nominal harus menampilkan format lokal `Rp` dengan grouping ribuan.
- Dialog destruktif harus menyebut dampak tindakan.
- Semua aksi berhasil/gagal menampilkan feedback yang jelas.
- Semua layar memiliki loading, empty, error, success, disabled, dan conflict state sesuai kebutuhan.
- Grafik harus memiliki ringkasan angka atau tabel alternatif.
- Dukung font scaling dan TalkBack.
- Pastikan layout tidak terpotong pada layar kecil dan landscape.

---

# 7. TEKNOLOGI DAN ARSITEKTUR TARGET

## 7.1 Stack yang dipertahankan

| Lapisan | Teknologi target |
|---|---|
| Bahasa | Kotlin |
| Platform | Android |
| UI | Jetpack Compose |
| Design system | Material Design 3 UangKita |
| State/UI logic | ViewModel + StateFlow/Flow |
| Arsitektur | MVVM + Repository; domain/use case ditambahkan seperlunya |
| Database | Room di atas SQLite |
| Asynchronous | Kotlin Coroutines + Flow |
| Laporan | Utilitas PDF, XLSX, CSV yang ada, setelah diaudit |
| Backup | Format versi dan validator khusus |
| DI | Pertahankan pola yang sudah digunakan |

## 7.2 Prinsip arsitektur

Pisahkan tanggung jawab:

- **UI:** menampilkan state, menangkap input, dan memicu event.
- **ViewModel:** mengelola state layar dan memanggil repository/use case.
- **Domain/use case:** mengimplementasikan aturan uang, status transaksi, tagihan, dan periode.
- **Repository:** menjadi pintu akses data dan transaksi database.
- **DAO:** berisi query Room.
- **Database:** menyimpan data dengan foreign key, index, dan migration.
- **Utils/Export:** format Rupiah, PDF, XLSX, CSV, backup, dan restore.

Jangan memindahkan perhitungan saldo ke Composable. Jangan membuat rumus saldo yang berbeda di dashboard, detail akun, dan laporan.

## 7.3 Rekomendasi struktur paket

Struktur akhir harus menyesuaikan repository yang ada, tetapi domain secara konseptual sebaiknya dipisah:

```text
com.example/
├── MoneyTrackerApp.kt
├── MainActivity.kt
├── data/
│   ├── AppDatabase.kt
│   ├── migration/
│   ├── entity/
│   ├── dao/
│   └── repository/
├── domain/
│   ├── financial/
│   │   ├── MoneyParser.kt
│   │   ├── MoneyFormatter.kt
│   │   ├── SafeMoneyMath.kt
│   │   ├── BalanceCalculator.kt
│   │   └── FinancialReportCalculator.kt
│   ├── model/
│   └── usecase/
├── ui/
│   ├── screens/
│   ├── components/
│   ├── navigation/
│   ├── theme/
│   └── viewmodel/
└── utils/
    ├── BackupUtils.kt
    ├── ExportUtils.kt
    └── DateUtils.kt
```

Jangan memindahkan atau mengganti nama semua paket sekaligus tanpa alasan. Refactor paket boleh dilakukan bertahap agar risiko compile dan merge tetap terkendali.

---

# 8. STRUKTUR DOMAIN DAN ISTILAH APLIKASI

## 8.1 Organisasi

Satu instalasi aplikasi menyimpan satu organisasi Karang Taruna aktif.

Organisasi memiliki:

- ID.
- Nama organisasi.
- Nama Bendahara.
- Informasi tambahan opsional.
- Mata uang IDR.
- Tanggal cut-off saldo awal.
- Tanggal pembuatan dan pembaruan.

## 8.2 Akun kas

Akun kas adalah lokasi penyimpanan uang organisasi, misalnya:

- Kas Tunai.
- Rekening Bank.
- E-Wallet.
- Akun lain yang sah dan dapat dipertanggungjawabkan.

Akun memiliki nama, tipe, status aktif/arsip, dan histori ledger. Akun yang dinonaktifkan tidak boleh menerima transaksi baru, tetapi saldo historisnya tetap dihitung.

## 8.3 Kategori

Kategori memisahkan pemasukan dan pengeluaran. Kategori harus memiliki arah (`INCOME` atau `EXPENSE`). Kategori yang sudah digunakan di transaksi tidak dihapus permanen; hanya dapat dinonaktifkan/diarsipkan.

## 8.4 Transaksi

Transaksi merupakan dokumen sumber yang mencatat satu kejadian uang organisasi.

Jenis transaksi:

- `OPENING_BALANCE`
- `INCOME`
- `EXPENSE`
- `TRANSFER`

Status transaksi:

- `DRAFT`
- `POSTED`
- `VOIDED`

Tujuan transaksi (`purpose`) dapat berupa:

- `OPERATIONAL`
- `OPENING_BALANCE`
- `DUES_PAYMENT`
- `CASH_ADJUSTMENT`

## 8.5 Ledger

Ledger adalah catatan mutasi akun kas yang menjadi dasar perhitungan saldo. Satu transaksi kas masuk memiliki satu ledger IN. Satu transaksi kas keluar memiliki satu ledger OUT. Satu transfer memiliki dua ledger yang berpasangan.

## 8.6 Tagihan dan pembayaran

Tagihan (`DuesBill`) adalah kewajiban iuran seorang anggota untuk jenis dan periode tertentu. Pembayaran (`DuesPayment`) dapat dilakukan beberapa kali dan setiap pembayaran yang sah harus terhubung ke transaksi pemasukan dan ledger.

## 8.7 Kegiatan dan RAB

Kegiatan adalah program organisasi. RAB merupakan rencana, bukan uang yang benar-benar keluar. Realisasi anggaran dihitung dari transaksi pengeluaran yang terhubung ke kegiatan.

---

# 9. MODUL DAN KEBUTUHAN FUNGSIONAL

## 9.1 Setup organisasi

### Input

- Nama Karang Taruna.
- Nama Bendahara.
- Nama akun kas utama (default `Kas Tunai`).
- Tipe akun kas utama (default `CASH`).
- Saldo awal opsional.
- Tanggal cut-off saldo awal.
- PIN opsional.

### Aturan

- Setup hanya dilakukan jika belum ada organisasi aktif.
- Saldo awal nol tidak perlu membuat ledger pembukaan bernilai nol.
- Jika saldo awal lebih dari nol, buat transaksi `OPENING_BALANCE` dan ledger IN untuk akun utama dalam satu transaksi database.
- Tanggal cut-off harus jelas dan tidak boleh tumpang tindih dengan transaksi operasional.
- Default cut-off dapat ditetapkan ke hari sebelumnya menurut `Asia/Jakarta`, tetapi Bendahara dapat mengubahnya ketika setup.
- Transaksi operasional normal dimulai setelah tanggal cut-off.

## 9.2 Dashboard kas organisasi

Tampilkan:

- Total Kas Karang Taruna.
- Saldo per akun kas.
- Kas masuk pada rentang waktu aktif.
- Kas keluar pada rentang waktu aktif.
- Arus kas bersih.
- Ringkasan iuran: tertagih, dibayar, sisa, dan jumlah anggota menunggak.
- Grafik pemasukan/pengeluaran bulanan.
- Transaksi terbaru.
- Aksi cepat: Kas Masuk, Kas Keluar, Transfer, dan Iuran.
- Indikator backup lokal bila modul backup telah aktif.

Aturan penting:

- Total saldo termasuk akun yang diarsipkan apabila akun tersebut memiliki histori atau saldo.
- Draft dan void tidak memengaruhi saldo.
- Transfer antar-akun tidak mengubah total kas organisasi dan tidak masuk total pemasukan/pengeluaran.
- Opening balance tidak dihitung sebagai pendapatan operasional.
- Dashboard dan laporan harus menggunakan fungsi perhitungan domain yang sama.

## 9.3 Kas masuk

Contoh pemasukan:

- Iuran anggota.
- Sumbangan/donasi.
- Bantuan.
- Pendapatan kegiatan.
- Hasil usaha organisasi.
- Pemasukan lain.

Input minimal:

- Nominal.
- Akun kas penerima.
- Kategori pemasukan.
- Tanggal transaksi.
- Keterangan.

Input opsional:

- Nama sumber/pihak terkait.
- Kegiatan.
- Catatan.
- Lampiran bukti.

Validasi:

- Nominal wajib positif.
- Akun harus aktif.
- Kategori harus aktif dan berarah INCOME.
- Tanggal valid dan tidak melanggar cut-off/periode tertutup.
- Keterangan wajib diisi dengan teks yang jelas; gunakan default `-` hanya bila aturan UI lama dipertahankan dan masih masuk akal.

## 9.4 Kas keluar

Contoh pengeluaran:

- Kegiatan sosial.
- Operasional organisasi.
- Konsumsi.
- Perlengkapan.
- Administrasi.
- Transportasi.
- Bantuan masyarakat.
- Kegiatan kepemudaan.
- Pengeluaran lain.

Input minimal:

- Nominal.
- Akun kas sumber.
- Kategori pengeluaran.
- Tanggal transaksi.
- Keterangan.

Input opsional:

- Penerima/vendor.
- Kegiatan/RAB.
- Catatan/alasan.
- Lampiran bukti.

Validasi:

- Nominal wajib positif.
- Akun aktif.
- Kategori aktif dengan arah EXPENSE.
- Saldo berjalan tidak boleh negatif secara default.
- Pengeluaran melebihi RAB dapat diberi peringatan dan meminta alasan.
- Tanggal tidak boleh masuk periode tutup buku kecuali periode telah dibuka kembali.

## 9.5 Transfer antar-akun

Contoh: Kas Tunai dipindahkan ke Rekening Bank.

Input:

- Akun asal.
- Akun tujuan.
- Nominal.
- Tanggal.
- Keterangan.

Aturan:

- Akun asal dan tujuan wajib berbeda.
- Keduanya harus aktif.
- Nominal positif.
- Saldo akun asal harus mencukupi pada tanggal transaksi.
- Tepat dua ledger dibuat: OUT pada asal dan IN pada tujuan.
- Kedua ledger mempunyai nominal yang sama dengan header transfer.
- Penyimpanan header dan dua ledger harus atomik.
- Transfer tidak dihitung sebagai income atau expense organisasi.
- Biaya transfer bank tidak dimasukkan ke nominal transfer; catat sebagai expense terpisah.

## 9.6 Pengelolaan akun kas

Bendahara dapat:

- Menambah akun.
- Mengubah nama dan tipe akun.
- Melihat saldo dan histori akun.
- Mengarsipkan/mengaktifkan akun.

Tidak boleh:

- Menghapus akun yang sudah memiliki histori ledger.
- Memindahkan histori saldo tanpa transaksi transfer/koreksi yang sah.
- Mengubah saldo akun secara manual.

## 9.7 Pengelolaan kategori

Contoh kategori pemasukan:

- Iuran Anggota.
- Sumbangan.
- Donasi.
- Bantuan.
- Pendapatan Kegiatan.
- Pendapatan Lainnya.

Contoh kategori pengeluaran:

- Kegiatan Sosial.
- Operasional.
- Konsumsi.
- Perlengkapan.
- Transportasi.
- Administrasi.
- Kepemudaan.
- Bantuan Masyarakat.
- Pengeluaran Lainnya.

Aturan:

- Kategori memiliki arah INCOME/EXPENSE.
- Nama duplikat pada arah yang sama dicegah secara case-insensitive.
- Kategori yang sudah digunakan tidak dihapus; arsipkan/nonaktifkan.
- Kategori bawaan sistem dilindungi dari penghapusan tidak sengaja.
- Kategori personal lama tidak otomatis dipetakan menjadi kategori organisasi.

## 9.8 Anggota

Data anggota:

- ID.
- Nomor anggota opsional.
- Nama lengkap.
- Nomor telepon opsional.
- Alamat opsional.
- Tanggal bergabung opsional.
- Status AKTIF/NONAKTIF.
- Catatan opsional.
- Tanggal dibuat/diubah/diarsipkan.

Aturan:

- Nomor anggota unik jika diisi.
- Anggota nonaktif tetap tampil pada histori iuran dan pembayaran lama.
- Anggota yang memiliki tagihan/pembayaran tidak dihapus permanen.
- Anggota bukan akun login aplikasi.
- Data pribadi anggota diminimalkan dan tidak diekspor bila tidak diperlukan.

## 9.9 Jenis iuran dan tagihan

Jenis iuran memiliki:

- Nama.
- Nominal default.
- Frekuensi: mingguan, bulanan, triwulanan, tahunan, khusus.
- Tanggal jatuh tempo opsional.
- Status aktif/nonaktif.

Tagihan memiliki:

- Anggota.
- Jenis iuran.
- Periode.
- Nominal snapshot.
- Tanggal dibuat.
- Tanggal jatuh tempo.
- Status yang dihitung dari pembayaran sah.

Status tagihan:

- `UNPAID` — belum dibayar.
- `PARTIAL` — dibayar sebagian.
- `PAID` — lunas.
- `WAIVED` — dibebaskan secara sah.

Aturan:

- Kombinasi anggota + jenis iuran + periode harus unik.
- Nominal tagihan adalah snapshot dan tidak berubah jika nominal jenis iuran diubah kemudian.
- Tagihan hanya digenerate untuk anggota aktif saat proses generate.
- Tagihan historis anggota nonaktif tetap disimpan.
- Pembayaran parsial boleh dilakukan berkali-kali.
- Setiap payment harus punya referensi ke tagihan dan transaksi pemasukan.
- Pembayaran penuh membayar sisa tagihan terkini, dihitung ulang di dalam transaksi database.
- Pembayaran parsial wajib lebih besar dari nol dan tidak melebihi sisa, kecuali kebijakan lebih bayar benar-benar dirancang dan diuji.
- Tombol `Lunas` dan `Bayar Sebagian` tidak boleh menghasilkan pembayaran ganda karena double tap.
- Waive hanya untuk pembebasan penuh dan hanya jika belum ada histori pembayaran; wajib alasan dan audit.
- Pembatalan pembayaran harus men-void transaksi pemasukan terkait dan mengoreksi status tagihan dalam satu transaksi database.

## 9.10 Kuitansi iuran

Kuitansi menampilkan:

- Nama Karang Taruna.
- Nomor kuitansi unik.
- Nama anggota.
- Jenis iuran dan periode.
- Nominal pembayaran saat ini.
- Total telah dibayar.
- Sisa tagihan.
- Tanggal pembayaran.
- Akun kas penerima.
- Nama Bendahara.

Kuitansi dapat diekspor/dibagikan melalui Android Share Intent. Aplikasi hanya menyiapkan file/teks untuk dibagikan; tidak boleh mengklaim pesan sudah terkirim.

## 9.11 Kegiatan dan RAB

Data kegiatan:

- Nama.
- Deskripsi.
- Lokasi opsional.
- Tanggal mulai/selesai.
- Status PLANNED/ONGOING/COMPLETED/CANCELLED.
- Penanggung jawab opsional.

Item RAB:

- Nama item.
- Nominal rencana.
- Kategori pengeluaran opsional.
- Catatan.

Rumus:

`Sisa Anggaran = Total RAB - Total Realisasi Expense POSTED`

Aturan:

- RAB tidak mengubah saldo kas.
- Realisasi hanya berasal dari transaksi expense posted yang terhubung ke kegiatan.
- Draft dan void tidak masuk realisasi.
- Pengeluaran di atas RAB menampilkan peringatan; bila dikonfirmasi, minta alasan.

## 9.12 Kas opname

Input:

- Akun kas.
- Tanggal opname.
- Saldo menurut sistem.
- Nominal fisik aktual.
- Alasan selisih.

Rumus:

`Selisih = Saldo Fisik - Saldo Sistem`

Aturan:

- Selisih positif berarti kas fisik lebih besar dari sistem.
- Selisih negatif berarti kas fisik lebih kecil dari sistem.
- Tidak ada perubahan saldo ketika opname hanya disimpan sebagai hasil pemeriksaan.
- Penyesuaian hanya dibuat setelah konfirmasi Bendahara.
- Selisih positif membuat adjustment income dengan purpose CASH_ADJUSTMENT.
- Selisih negatif membuat adjustment expense dengan purpose CASH_ADJUSTMENT.
- Adjustment harus dibuat bersama audit secara atomik.
- Saldo tidak pernah diedit langsung.

## 9.13 Tutup buku/periode

Kemampuan:

- Membuat periode.
- Memeriksa transaksi dan draft.
- Melihat ringkasan saldo dan laporan.
- Menutup periode.
- Membuka kembali periode dengan alasan.

Aturan:

- Periode tertutup mengunci transaksi baru atau koreksi yang tanggalnya berada di rentang periode.
- Pembukaan kembali wajib alasan dan audit.
- Setiap close menghasilkan snapshot/revisi yang tidak ditimpa secara diam-diam.
- Tutup buku tidak membuat transaksi opening balance baru.
- Saldo awal periode berikutnya berasal dari ledger sebelumnya.

## 9.14 Audit log

Catat sekurang-kurangnya:

- Setup dan perubahan profil organisasi.
- Pembuatan/pengubahan/arsip akun dan kategori.
- Pembuatan draft, posting, dan void transaksi.
- Transaksi pengganti.
- Generate tagihan.
- Pembayaran dan void pembayaran.
- Waive tagihan.
- Kas opname dan adjustment.
- Kegiatan/RAB yang mengubah informasi keuangan.
- Tutup dan buka kembali periode.
- Impor data.
- Restore backup.
- Perubahan pengaturan keamanan/backup yang relevan.

Audit menyimpan waktu, jenis aksi, jenis entitas, ID entitas, ringkasan, alasan, dan data tambahan seperlunya. Audit log tidak menyediakan edit/delete melalui UI normal. Audit lokal membantu penelusuran; jangan mengiklankannya sebagai bukti kriptografis anti-tamper jika belum memiliki mekanisme tersebut.

---

# 10. ATURAN DAN ALGORITMA KEUANGAN

Bagian ini merupakan sumber kebenaran perhitungan uang untuk implementasi.

## 10.1 Representasi nominal Rupiah

- Gunakan `Long` untuk semua nominal rupiah yang disimpan dan dihitung.
- Semua nominal transaksi harus positif.
- Arah uang ditentukan oleh jenis transaksi dan ledger, bukan tanda minus pada nominal.
- Dilarang menggunakan `Double`/`Float` untuk penjumlahan, pengurangan, saldo, persentase keuangan inti, atau validasi batas nominal.
- Formatting boleh memakai formatter desimal, tetapi konversi ke nilai domain harus menghasilkan `Long` yang tervalidasi.
- Tolak nilai di luar batas aman aplikasi dan tangani overflow menggunakan `Math.addExact`/`subtractExact` atau fungsi setara.

Contoh parser:

| Input pengguna | Nilai tersimpan |
|---|---:|
| `1000` | `1000L` |
| `Rp 1.000` | `1000L` |
| `1.250.000` | `1250000L` |
| Kosong | Invalid |
| `0` | Invalid |
| `-5000` | Invalid |
| `1,5` | Invalid untuk rupiah bulat |

## 10.2 Rumus saldo akun

Untuk satu akun kas:

`Saldo Akun = Σ Ledger IN dari transaksi POSTED - Σ Ledger OUT dari transaksi POSTED`

Hanya ledger dari transaksi dengan status `POSTED` yang dihitung.

- `DRAFT` tidak memengaruhi saldo.
- `VOIDED` tidak memengaruhi saldo.
- `OPENING_BALANCE` memengaruhi saldo akun tetapi bukan pemasukan operasional.
- `TRANSFER` mengurangi saldo akun asal dan menambah akun tujuan.

## 10.3 Total kas organisasi

`Total Kas Organisasi = Σ Saldo Seluruh Akun Kas dalam Cakupan Organisasi`

Akun yang diarsipkan tetap termasuk jika mempunyai histori ledger atau saldo nonzero. Akun nonaktif hanya tidak dapat dipilih untuk transaksi baru.

## 10.4 Ringkasan arus kas

`Total Pemasukan Operasional = Σ INCOME POSTED yang bukan OPENING_BALANCE/TRANSFER`

`Total Pengeluaran Operasional = Σ EXPENSE POSTED yang bukan CASH_ADJUSTMENT transfer-side`

`Arus Kas Bersih Operasional = Total Pemasukan Operasional - Total Pengeluaran Operasional`

Transfer tidak masuk total pemasukan maupun total pengeluaran organisasi. Opening balance juga tidak dihitung sebagai pemasukan operasional.

Penyesuaian kas opname ditampilkan pada kategori/laporan khusus agar dapat dibedakan dari pemasukan/pengeluaran rutin.

## 10.5 Aturan ledger per jenis transaksi

| Jenis | Jumlah ledger | Ledger wajib |
|---|---:|---|
| OPENING_BALANCE | 1 | IN ke akun utama |
| INCOME | 1 | IN ke akun penerima |
| EXPENSE | 1 | OUT dari akun sumber |
| TRANSFER | 2 | OUT dari akun asal dan IN ke akun tujuan |

Validasi tambahan:

- Semua nominal ledger positif.
- Nominal ledger sama dengan nominal header.
- Transfer harus punya tepat satu OUT dan satu IN.
- Akun asal dan tujuan transfer tidak boleh sama.
- Dua ledger transfer mempunyai nominal yang sama.
- Semua ledger terhubung ke transaksi yang valid.

## 10.6 State transaksi

```mermaid
stateDiagram-v2
    [*] --> DRAFT: Simpan sebagai draft
    [*] --> POSTED: Simpan dan posting
    DRAFT --> DRAFT: Ubah draft
    DRAFT --> POSTED: Posting setelah validasi
    DRAFT --> [*]: Hapus draft
    POSTED --> VOIDED: Void dengan alasan
    VOIDED --> [*]
```

Aturan:

- Draft boleh diubah dan dihapus.
- Posted tidak dapat diedit/hapus langsung.
- Posted dapat di-void dengan alasan.
- Void mempertahankan histori header dan ledger, tetapi saldo menghitung hanya transaksi posted.
- Transaksi pengganti memiliki `replacesTransactionId` yang merujuk transaksi voided.
- Tidak boleh melakukan void atas transaksi yang sudah void.
- Koreksi transaksi khusus iuran harus memperbarui status payment/tagihan secara atomik.

## 10.7 Validasi saldo kronologis

Aplikasi harus memvalidasi saldo berdasarkan kronologi, termasuk jika transaksi dimasukkan dengan tanggal mundur.

Kebijakan tahap awal:

- Saldo akun tidak boleh negatif.
- Tanggal transaksi menggunakan format tanggal lokal ISO `YYYY-MM-DD`.
- Urutan mutasi ditentukan secara konsisten oleh tanggal transaksi dan urutan pencatatan yang stabil.
- Karena tanggal transaksi tidak harus memuat jam operasional, untuk transaksi di tanggal yang sama gunakan aturan urutan yang eksplisit dan sama pada kalkulator serta laporan. Rekomendasi kompatibel dengan referensi: hitung IN sebelum OUT dalam tanggal yang sama untuk uji saldo akhir harian, kemudian gunakan `createdAt`/ID untuk urutan tampilan histori.
- Jika transaksi bertanggal mundur membuat saldo akhir harian di bawah nol, tolak transaksi dan tampilkan alasan.
- Untuk transfer, validasi saldo akun asal dan tujuan secara terpisah.
- Jangan hanya memeriksa saldo hari ini; hitung dampak pada seluruh tanggal sesudah tanggal transaksi jika transaksi mengubah histori.

## 10.8 Cut-off dan saldo awal

- Opening balance adalah catatan saldo riil pada batas cut-off, bukan pendapatan operasional.
- Tanggal cut-off adalah akhir hari yang telah dipilih.
- Transaksi operasional normal harus memiliki `transactionDate > cutOffDate`.
- Histori sebelum/sampai cut-off, bila perlu dimasukkan, harus melalui wizard impor histori khusus.
- Jangan mencatat saldo awal dan pemasukan histori yang sama sehingga saldo terhitung ganda.
- Tutup buku tidak membuat opening balance baru.

## 10.9 Idempotensi

Operasi sensitif menerima `idempotencyKey` unik:

- Posting transaksi.
- Pembayaran iuran.
- Transfer.
- Import batch bila diperlukan.

Jika request yang sama diproses ulang, aplikasi harus menemukan hasil yang sudah ada dan tidak membuat transaksi/ledger/payment duplikat.

## 10.10 Transaksi database atomik

Gunakan `RoomDatabase.withTransaction { ... }` atau pendekatan Room yang setara untuk:

- Membuat transaksi posted + ledger + audit.
- Posting draft + ledger + audit.
- Transfer + dua ledger + audit.
- Void transaksi + status terkait + audit.
- Pembayaran iuran + dues payment + income transaction + ledger + audit.
- Void pembayaran + void income transaction + pembaruan invoice + audit.
- Kas opname + adjustment + audit.
- Tutup/buka periode + event/snapshot + audit.
- Impor data keuangan.

Jika satu langkah gagal, seluruh operasi harus rollback.

---

# 11. RANCANGAN DATABASE DAN RELASI

## 11.1 Prinsip skema

1. Gunakan foreign key dengan kebijakan `RESTRICT` untuk entitas yang sudah menjadi referensi histori finansial.
2. Gunakan archive/inactive daripada hard delete untuk data master yang telah dipakai.
3. Gunakan `Long` untuk nilai uang.
4. Gunakan tanggal ISO (`YYYY-MM-DD`) untuk tanggal operasional yang tidak memerlukan waktu.
5. Simpan timestamp ISO/epoch untuk metadata pembuatan dan audit.
6. Gunakan ID stabil (UUID string atau Long sesuai keputusan audit, tetapi konsisten).
7. Index kolom yang sering dicari/filter.
8. Hindari menjadikan cache saldo sebagai sumber kebenaran.

## 11.2 Tabel konseptual

### `organizations`

| Kolom | Tipe konseptual | Keterangan |
|---|---|---|
| id | String/UUID | Primary key |
| name | String | Nama Karang Taruna |
| treasurer_name | String | Nama Bendahara |
| region | String? | Opsional |
| address | String? | Opsional |
| contact | String? | Opsional |
| currency_code | String | Default IDR |
| cut_off_date | String | Tanggal cut-off ISO |
| created_at | Long/String | Metadata |
| updated_at | Long/String | Metadata |

### `cash_accounts`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| organization_id | String | FK organizations |
| name | String | Nama akun |
| type | String | CASH/BANK/EWALLET/OTHER |
| is_active | Boolean/Int | Aktif atau arsip |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |
| archived_at | Timestamp? | Waktu arsip |

### `categories`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| name | String | Nama kategori |
| direction | String | INCOME/EXPENSE |
| is_system | Boolean/Int | Kategori bawaan |
| is_active | Boolean/Int | Aktif/nonaktif |
| sort_order | Int | Urutan UI |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |

### `cash_transactions`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| code | String | Nomor transaksi unik |
| type | String | OPENING_BALANCE/INCOME/EXPENSE/TRANSFER |
| purpose | String | OPERATIONAL/OPENING_BALANCE/DUES_PAYMENT/CASH_ADJUSTMENT |
| status | String | DRAFT/POSTED/VOIDED |
| category_id | String? | FK categories |
| activity_id | String? | FK activities |
| transaction_date | String | Tanggal ISO |
| amount | Long | Nominal positif |
| counterparty | String? | Sumber/penerima |
| description | String | Keterangan |
| notes | String? | Catatan |
| idempotency_key | String? | Unique jika diisi |
| replaces_transaction_id | String? | FK cash_transactions |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |
| posted_at | Timestamp? | Waktu posting |
| voided_at | Timestamp? | Waktu void |
| void_reason | String? | Alasan void |

### `ledger_entries`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| transaction_id | String | FK cash_transactions |
| account_id | String | FK cash_accounts |
| direction | String | IN/OUT |
| amount | Long | Nominal positif |
| created_at | Timestamp | Metadata |

### `members`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| member_number | String? | Nomor unik opsional |
| full_name | String | Nama lengkap |
| phone | String? | Kontak opsional |
| address | String? | Alamat opsional |
| joined_on | String? | Tanggal bergabung |
| status | String | ACTIVE/INACTIVE |
| notes | String? | Catatan |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |
| archived_at | Timestamp? | Waktu arsip |

### `dues_types`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| name | String | Nama jenis iuran |
| default_amount | Long | Nominal default positif |
| frequency | String | WEEKLY/MONTHLY/QUARTERLY/YEARLY/CUSTOM |
| due_day | Int? | Hari jatuh tempo |
| is_active | Boolean/Int | Aktif/nonaktif |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |

### `dues_bills`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| member_id | String | FK members |
| dues_type_id | String | FK dues_types |
| period_key | String | Kunci periode |
| amount_snapshot | Long | Nominal saat tagihan dibuat |
| due_date | String? | Jatuh tempo |
| waived_at | Timestamp? | Waktu pembebasan |
| waive_reason | String? | Alasan pembebasan |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |

Unique constraint: `(member_id, dues_type_id, period_key)`.

Status bill sebaiknya dihitung dari nominal snapshot, jumlah payment POSTED, dan status waive; jangan membuat beberapa sumber status yang bisa bertentangan.

### `dues_payments`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| bill_id | String | FK dues_bills |
| transaction_id | String | FK cash_transactions |
| account_id | String | FK cash_accounts |
| amount | Long | Nominal pembayaran positif |
| status | String | POSTED/VOIDED |
| paid_at | Timestamp | Waktu pembayaran |
| receipt_code | String | Nomor kuitansi unik |
| created_at | Timestamp | Metadata |

### `activities`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| name | String | Nama kegiatan |
| description | String? | Deskripsi |
| location | String? | Lokasi |
| start_date | String? | Tanggal mulai |
| end_date | String? | Tanggal selesai |
| status | String | PLANNED/ONGOING/COMPLETED/CANCELLED |
| person_in_charge | String? | Penanggung jawab |
| created_at | Timestamp | Metadata |
| updated_at | Timestamp | Metadata |

### `activity_budget_items`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| activity_id | String | FK activities |
| name | String | Nama item |
| planned_amount | Long | Anggaran positif atau nol |
| category_id | String? | FK categories |
| notes | String? | Catatan |

### `cash_counts`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| account_id | String | FK cash_accounts |
| count_date | String | Tanggal opname |
| system_amount | Long | Saldo menurut sistem |
| physical_amount | Long | Nominal fisik nonnegatif |
| difference_amount | Long | Fisik - sistem |
| reason | String? | Alasan |
| adjustment_transaction_id | String? | FK cash_transactions |
| created_at | Timestamp | Metadata |

### `book_periods`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| period_key | String | Identitas periode |
| start_date | String | Mulai |
| end_date | String | Selesai |
| status | String | OPEN/CLOSED |
| revision | Int | Nomor revisi snapshot |
| snapshot_json | String? | Snapshot ringkasan |
| closed_at | Timestamp? | Waktu tutup |
| created_at | Timestamp | Metadata |

### `period_events`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| period_id | String | FK book_periods |
| event_type | String | CLOSE/REOPEN |
| reason | String? | Alasan |
| snapshot_revision | Int? | Revisi terkait |
| created_at | Timestamp | Metadata |

### `audit_logs`

| Kolom | Tipe | Keterangan |
|---|---|---|
| id | String/UUID | PK |
| action | String | Jenis aksi |
| entity_type | String | Jenis entitas |
| entity_id | String | ID entitas |
| summary | String | Ringkasan |
| reason | String? | Alasan |
| metadata_json | String? | Metadata aman |
| created_at | Timestamp | Waktu aksi |

### `transaction_templates` (opsional setelah fondasi)

Template hanya mengisi form. Template tidak boleh otomatis membuat transaksi posted.

### `attachments` (opsional bila modul bukti diterapkan)

Simpan metadata dan lokasi file privat aplikasi. File harus divalidasi ukuran, MIME type, dan keberadaannya ketika backup/restore.

## 11.3 Indeks dan constraint yang disarankan

- `cash_transactions(transaction_date)`.
- `cash_transactions(status, transaction_date)`.
- `cash_transactions(type, status)`.
- `ledger_entries(account_id, transaction_id)`.
- `ledger_entries(transaction_id)`.
- `members(full_name)`.
- Unique index `members(member_number)` ketika tidak null.
- Unique index `dues_bills(member_id, dues_type_id, period_key)`.
- Unique index `cash_transactions(code)`.
- Unique index `cash_transactions(idempotency_key)` ketika tidak null.
- Unique index `dues_payments(receipt_code)`.

Buat constraint `CHECK` untuk nominal positif dan nilai enum yang sah jika didukung desain Room/SQLite.

## 11.4 Catatan implementasi Room

- Gunakan `@Entity`, `@PrimaryKey`, `@ForeignKey`, `@Index`, dan type converter yang jelas.
- Pastikan enum disimpan dalam nilai string stabil, bukan ordinal.
- Gunakan `RoomDatabase.withTransaction` untuk operasi atomik.
- Sediakan migration eksplisit dan schema export.
- Jangan mengandalkan `.fallbackToDestructiveMigration()` untuk jalur database pengguna.
- Sediakan DAO query saldo/ledger yang hanya menghitung transaksi POSTED.
- Hindari query N+1 pada dashboard dan laporan.

---

# 12. STRATEGI MIGRASI DATA UANGKITA LAMA

## 12.1 Prinsip penyelamatan data

Migrasi besar ini berpotensi mengubah makna setiap transaksi personal. Karena itu:

**Data uang pribadi lama tidak otomatis menjadi uang organisasi.**

Data lama harus dipertahankan, diarsipkan, atau diekspor terlebih dahulu. Hanya data yang dipilih secara sadar oleh pengguna boleh dikonversi melalui wizard dengan preview dan konfirmasi.

## 12.2 Strategi teknis

1. Audit versi Room yang benar-benar pernah dirilis dan schema aktual di repository.
2. Catat seluruh migration chain yang sudah ada.
3. Backup database lama sebelum perubahan struktural.
4. Pertahankan salinan tabel personal lama dengan nama legacy yang eksplisit, misalnya `legacy_personal_transactions` dan `legacy_personal_books`, atau gunakan format arsip yang telah diuji.
5. Buat tabel baru untuk organisasi, akun kas, transaksi kas, dan ledger.
6. Jangan memakai tabel transaksi personal lama sebagai transaksi organisasi tanpa pemetaan eksplisit.
7. Pertahankan data kategori lama sebagai arsip jika masih diperlukan.
8. Data legacy dapat dibuka untuk dibaca/diekspor, tetapi tidak menambah total kas organisasi.
9. Sediakan wizard opsional untuk mengimpor transaksi tertentu ke buku kas organisasi setelah pengguna memilih sumber data dan mengonfirmasi maknanya.
10. Ketika data legacy diimpor, tampilkan sumber buku, rentang tanggal, jumlah transaksi, total masuk/keluar, serta konfirmasi bahwa data tersebut memang milik organisasi.

## 12.3 Konversi `Double` ke `Long`

Transaksi UangKita lama memakai `Double`. Jangan melakukan casting membabi buta.

Untuk setiap nominal legacy:

- Validasi `isFinite()`.
- Validasi tidak negatif dan dalam rentang yang dapat direpresentasikan.
- Periksa presisi desimal dan aturan pembulatan.
- Catat nominal yang tidak valid atau memiliki pecahan yang tidak wajar.
- Jangan diam-diam membulatkan transaksi yang gagal validasi.
- Simpan nilai sumber asli pada arsip legacy.
- Konversi hanya ketika pengguna memilih mengimpor data tersebut ke sistem kas baru.

## 12.4 Penghapusan destructive migration

- Hilangkan `.fallbackToDestructiveMigration()` dari konfigurasi database produksi.
- Buat `Migration` eksplisit dari setiap versi yang didukung.
- Jangan menaikkan versi schema tanpa menambah migration path.
- Buat test database lama ke database baru.
- Buat test bahwa kegagalan migrasi tidak membuat data lama hilang.
- Jika versi tertentu tidak dapat dimigrasikan dengan aman, hentikan proses dan tawarkan ekspor/backup atau penanganan manual; jangan menghapus database.

## 12.5 Checklist migrasi

- [ ] Database lama dibackup.
- [ ] Jumlah buku lama tercatat.
- [ ] Jumlah transaksi lama tercatat.
- [ ] Total data lama dapat dibaca.
- [ ] Tabel legacy tetap tersedia/terarsip.
- [ ] Setup organisasi dapat berjalan tanpa mengubah legacy.
- [ ] Total kas awal hanya berasal dari setup baru yang dikonfirmasi.
- [ ] Import historis tidak membuat duplikasi.
- [ ] Migration tests lulus.

---

# 13. ALUR OPERASIONAL BENDAHARA

## 13.1 Setup pertama

1. Buka aplikasi.
2. Aplikasi memeriksa apakah organisasi sudah dibuat.
3. Jika belum, tampilkan Setup Organisasi.
4. Bendahara mengisi nama organisasi, nama Bendahara, akun utama, saldo awal, tanggal cut-off, dan PIN opsional.
5. Aplikasi memvalidasi input.
6. Aplikasi menyimpan organisasi dan akun utama.
7. Jika saldo awal lebih dari nol, aplikasi membuat opening balance dan ledger IN secara atomik.
8. Aplikasi menampilkan dashboard kas organisasi.

## 13.2 Mencatat kas masuk

1. Bendahara memilih Kas Masuk.
2. Mengisi nominal, akun kas, kategori, tanggal, dan keterangan.
3. Menekan Simpan & Catat.
4. Sistem memvalidasi akun, kategori, nominal, cut-off, dan periode.
5. Sistem memvalidasi transaksi kronologis.
6. Sistem membuat transaksi POSTED, ledger IN, dan audit secara atomik.
7. Dashboard dan daftar transaksi diperbarui.

## 13.3 Mencatat kas keluar

Alur sama dengan kas masuk, tetapi sistem membuat ledger OUT dan memvalidasi saldo yang cukup.

## 13.4 Transfer

1. Bendahara memilih Transfer.
2. Memilih akun asal dan akun tujuan yang berbeda.
3. Mengisi nominal, tanggal, dan keterangan.
4. Sistem memvalidasi saldo asal pada tanggal transaksi.
5. Sistem membuat header transfer dan dua ledger berpasangan secara atomik.
6. Total kas organisasi tetap sama.

## 13.5 Generate dan bayar iuran

1. Bendahara memilih menu Iuran.
2. Memilih jenis iuran dan periode.
3. Sistem menampilkan anggota aktif dan tagihan yang sudah ada.
4. Bendahara meninjau lalu membuat tagihan yang belum ada.
5. Untuk pembayaran, Bendahara memilih anggota/tagihan.
6. Bendahara memilih akun kas penerima.
7. Bendahara memilih Lunas atau Bayar Sebagian.
8. Sistem menghitung sisa terbaru di dalam transaksi database.
9. Sistem membuat dues payment, income transaction, ledger IN, dan audit secara atomik.
10. Sistem menampilkan kuitansi setelah transaksi berhasil commit.

## 13.6 Kas opname

1. Bendahara memilih akun kas dan tanggal.
2. Sistem menampilkan saldo menurut sistem.
3. Bendahara menghitung kas fisik dan memasukkan jumlah aktual.
4. Sistem menghitung selisih.
5. Jika tidak ada selisih, simpan hasil opname.
6. Jika ada selisih, minta alasan.
7. Bendahara dapat memilih membuat penyesuaian.
8. Sistem membuat adjustment transaction dan audit secara atomik.

## 13.7 Tutup buku

1. Bendahara memilih periode.
2. Sistem menampilkan daftar draft, transaksi void, tagihan, kas opname, dan ringkasan keuangan.
3. Bendahara menyelesaikan isu yang belum beres.
4. Bendahara mengonfirmasi tutup periode.
5. Sistem menyimpan snapshot dan event CLOSE.
6. Periode terkunci.
7. Pembukaan kembali hanya dengan alasan dan audit.

## 13.8 Backup dan pindah perangkat

1. Bendahara memilih Backup.
2. Sistem membuat snapshot database konsisten.
3. Sistem mengekspor seluruh data dan manifest versi.
4. Sistem memvalidasi hasil berkas.
5. Sistem meminta lokasi penyimpanan melalui Storage Access Framework.
6. Setelah file tersimpan, sistem memperbarui waktu backup sukses.
7. Pada perangkat baru, Bendahara memilih Restore.
8. Sistem memvalidasi file dan preview isinya.
9. Restore dilakukan ke staging database.
10. Setelah seluruh validasi lulus, database aktif diganti secara aman.

---

# 14. FLOWCHART PROSES UTAMA

## 14.1 Flowchart setup organisasi

```mermaid
flowchart TD
    A([Mulai aplikasi]) --> B{Organisasi sudah ada?}
    B -- Ya --> C[Periksa PIN jika diaktifkan]
    C --> D[Dashboard Kas Organisasi]
    B -- Tidak --> E[Form Setup Organisasi]
    E --> F[Validasi nama, Bendahara, akun, saldo, cut-off]
    F --> G{Input valid?}
    G -- Tidak --> E
    G -- Ya --> H[Simpan organisasi + profil + akun kas]
    H --> I{Saldo awal > 0?}
    I -- Ya --> J[Buat OPENING_BALANCE + Ledger IN]
    I -- Tidak --> K[Setup selesai]
    J --> K
    K --> D
```

## 14.2 Flowchart transaksi kas masuk/keluar

```mermaid
flowchart TD
    A([Mulai]) --> B[Pilih Kas Masuk atau Kas Keluar]
    B --> C[Isi nominal, akun, kategori, tanggal, keterangan]
    C --> D[Validasi input]
    D --> E{Valid?}
    E -- Tidak --> F[Tampilkan pesan dan field error]
    F --> C
    E -- Ya --> G[Validasi akun dan kategori aktif]
    G --> H[Validasi cut-off dan periode]
    H --> I[Validasi saldo kronologis]
    I --> J{Lolos?}
    J -- Tidak --> K[Tolak dan jelaskan penyebab]
    J -- Ya --> L[Database transaction]
    L --> M[Simpan cash transaction POSTED]
    M --> N[Buat satu ledger IN/OUT]
    N --> O[Simpan audit log]
    O --> P{Semua sukses?}
    P -- Tidak --> Q[Rollback seluruh operasi]
    P -- Ya --> R[Commit]
    R --> S[Perbarui dashboard dan riwayat]
    S --> T([Selesai])
```

## 14.3 Flowchart transfer

```mermaid
flowchart TD
    A([Mulai transfer]) --> B[Pilih akun asal dan tujuan]
    B --> C[Isi nominal, tanggal, keterangan]
    C --> D{Akun berbeda dan aktif?}
    D -- Tidak --> E[Tampilkan validasi]
    E --> B
    D -- Ya --> F[Validasi saldo asal kronologis]
    F --> G{Saldo cukup?}
    G -- Tidak --> H[Tolak transfer]
    G -- Ya --> I[Mulai transaksi database]
    I --> J[Simpan header TRANSFER]
    J --> K[Buat Ledger OUT akun asal]
    K --> L[Buat Ledger IN akun tujuan]
    L --> M[Simpan audit]
    M --> N{Semua sukses?}
    N -- Tidak --> O[Rollback]
    N -- Ya --> P[Commit]
    P --> Q[Refresh saldo kedua akun]
    Q --> R[Total kas organisasi tetap]
    R --> S([Selesai])
```

## 14.4 Flowchart pembayaran iuran

```mermaid
flowchart TD
    A([Pilih tagihan]) --> B[Tampilkan nominal, dibayar, dan sisa]
    B --> C[Pilih akun kas]
    C --> D{Lunas atau parsial?}
    D -- Lunas --> E[Hitung sisa terbaru]
    D -- Parsial --> F[Input nominal pembayaran]
    E --> G[Validasi sisa > 0]
    F --> H[Validasi nominal > 0 dan <= sisa]
    G --> I{Valid?}
    H --> I
    I -- Tidak --> J[Tampilkan error]
    J --> B
    I -- Ya --> K[Mulai transaksi database]
    K --> L[Recheck sisa tagihan di dalam transaksi]
    L --> M[Simpan dues payment]
    M --> N[Buat income transaction]
    N --> O[Buat ledger IN]
    O --> P[Simpan audit]
    P --> Q{Semua sukses?}
    Q -- Tidak --> R[Rollback]
    Q -- Ya --> S[Commit]
    S --> T[Hitung ulang status tagihan]
    T --> U[Tampilkan kuitansi]
    U --> V([Selesai])
```

## 14.5 Flowchart void dan koreksi

```mermaid
flowchart TD
    A([Pilih transaksi POSTED]) --> B[Tampilkan detail transaksi]
    B --> C[Pilih Batalkan/Void]
    C --> D[Masukkan alasan]
    D --> E{Alasan valid?}
    E -- Tidak --> D
    E -- Ya --> F[Periksa periode dan relasi khusus]
    F --> G{Boleh di-void?}
    G -- Tidak --> H[Minta buka periode atau selesaikan relasi]
    G -- Ya --> I[Database transaction]
    I --> J[Ubah status menjadi VOIDED]
    J --> K[Perbarui payment terkait jika ada]
    K --> L[Simpan audit]
    L --> M{Semua sukses?}
    M -- Tidak --> N[Rollback]
    M -- Ya --> O[Commit]
    O --> P[Saldo dihitung ulang dari transaksi POSTED]
    P --> Q{Perlu transaksi pengganti?}
    Q -- Ya --> R[Buat transaksi baru dengan replacesTransactionId]
    Q -- Tidak --> S[Refresh laporan]
    R --> S
    S --> T([Selesai])
```

## 14.6 Flowchart backup dan restore

```mermaid
flowchart TD
    A([Mulai backup/restore]) --> B{Aksi?}
    B -- Backup --> C[Buat snapshot konsisten]
    C --> D[Serialisasi data + manifest + checksum]
    D --> E[Validasi file hasil]
    E --> F[Simpan file melalui Storage Access Framework]
    F --> G{File tersimpan?}
    G -- Tidak --> H[Tampilkan gagal; backup timestamp tidak berubah]
    G -- Ya --> I[Catat waktu backup sukses]
    B -- Restore --> J[Pilih file backup]
    J --> K[Validasi format, versi, ukuran, checksum]
    K --> L{Valid?}
    L -- Tidak --> M[Tolak tanpa menyentuh database aktif]
    L -- Ya --> N[Preview identitas dan jumlah data]
    N --> O[Konfirmasi restore]
    O --> P[Restore ke staging database]
    P --> Q[Periksa foreign key dan integrity]
    Q --> R{Semua lolos?}
    R -- Tidak --> S[Buang staging; database aktif tetap]
    R -- Ya --> T[Swap database secara aman]
    T --> U([Selesai])
```

## 14.7 Flowchart tutup buku

```mermaid
flowchart TD
    A([Pilih periode]) --> B[Periksa draft dan transaksi]
    B --> C[Periksa tagihan dan kas opname]
    C --> D[Tampilkan ringkasan akhir]
    D --> E{Bendahara konfirmasi?}
    E -- Tidak --> F[Kembali ke periode]
    E -- Ya --> G[Simpan snapshot revision]
    G --> H[Simpan event CLOSE + audit]
    H --> I[Kunci periode]
    I --> J([Selesai])
    J --> K{Perlu buka kembali?}
    K -- Ya --> L[Masukkan alasan]
    L --> M[Simpan event REOPEN + audit]
    M --> N[Buka kunci periode]
```

---

# 15. NAVIGASI DAN KATALOG LAYAR

## 15.1 Prinsip navigasi

Jangan langsung mengganti navigasi UangKita. Audit alur navigasi dan tentukan cara menampung fitur baru tanpa membuat dashboard terlalu penuh.

Struktur konseptual yang disarankan:

- **Beranda:** dashboard dan ringkasan kas.
- **Transaksi:** daftar kas masuk, kas keluar, transfer, pencarian, filter, detail.
- **Laporan:** laporan bulanan/tahunan dan ekspor.
- **Kelola/Lainnya:** akun kas, kategori, anggota, iuran, kegiatan, kas opname, tutup buku, audit, backup, pengaturan.

Jika UangKita memiliki pola navigasi yang berbeda, pertahankan pola yang sudah ada dan petakan tujuan layar di atas ke struktur paling sederhana.

## 15.2 Katalog layar

| Layar | Fungsi utama | Acuan desain |
|---|---|---|
| Setup Organisasi | Identitas organisasi, Bendahara, akun dan saldo awal | Dialog/form UangKita |
| Beranda Kas | Total kas, ringkasan, grafik, transaksi terbaru | HomeScreen UangKita |
| Daftar Transaksi | Riwayat, search, filter, reset | List HomeScreen UangKita |
| Tambah Kas Masuk | Form pemasukan organisasi | AddEditScreen UangKita |
| Tambah Kas Keluar | Form pengeluaran organisasi | AddEditScreen UangKita |
| Tambah Transfer | Form dua akun kas | Adaptasi form UangKita |
| Detail Transaksi | Rincian transaksi dan aksi sah | Dialog/detail UangKita |
| Akun Kas | Tambah, ubah, arsip, saldo akun | Dialog/pola kelola buku UangKita |
| Kategori | Kelola kategori masuk/keluar | Pola dialog kategori UangKita |
| Anggota | Daftar, cari, detail, arsip | Komponen UangKita |
| Jenis Iuran | Atur jenis, nominal, frekuensi | Komponen UangKita |
| Tagihan | Daftar tagihan dan filter periode | Komponen UangKita |
| Detail Tagihan | Riwayat pembayaran, bayar, kuitansi | Komponen UangKita |
| Kegiatan | Daftar dan detail kegiatan | Komponen UangKita |
| RAB | Anggaran dan realisasi | Komponen UangKita |
| Kas Opname | Input fisik, selisih, adjustment | Dialog/form UangKita |
| Laporan | Ringkasan dan grafik | ReportScreen UangKita |
| Ekspor | PDF/XLSX/CSV | ExportUtils UangKita |
| Backup & Restore | Ekspor/impor penuh | BackupUtils UangKita yang ditingkatkan |
| Tutup Buku | Pemeriksaan dan lock periode | Dialog/form UangKita |
| Audit Log | Histori perubahan | List/detail UangKita |
| Pengaturan | Profil, PIN, tema, informasi organisasi | Pola pengaturan UangKita |

## 15.3 Form transaksi

Urutan prioritas form:

1. Jenis transaksi.
2. Nominal.
3. Akun kas.
4. Kategori (tidak untuk transfer).
5. Tanggal.
6. Keterangan.
7. Counterparty/kegiatan/catatan/lampiran sesuai kebutuhan.
8. Tombol Simpan & Catat.
9. Opsi Simpan Draft bila draft sudah diimplementasikan.

Form harus cepat digunakan, tidak meminta data yang tidak relevan, dan mempertahankan pola input UangKita.

---

# 16. LAPORAN, EKSPOR, IMPOR, BACKUP, DAN RESTORE

## 16.1 Laporan wajib

- Laporan kas bulanan.
- Laporan kas tahunan.
- Rekap pemasukan dan pengeluaran.
- Saldo masing-masing akun kas.
- Rincian transaksi.
- Analisis kategori pemasukan/pengeluaran.
- Rekap iuran per anggota.
- Tagihan belum bayar, parsial, lunas, dan dibebaskan.
- Riwayat pembayaran.
- Laporan kegiatan: RAB, realisasi, dan sisa anggaran.
- Laporan kas opname.
- Laporan tutup buku.

## 16.2 Konsistensi laporan

Dashboard, laporan, PDF, XLSX, dan CSV harus menggunakan fungsi/hasil kalkulasi domain yang sama.

Filter yang perlu didukung:

- Rentang tanggal.
- Bulan/tahun.
- Jenis transaksi.
- Akun kas.
- Kategori.
- Kegiatan.
- Status transaksi.

Transfer dipisahkan dari laporan pemasukan/pengeluaran operasional. Opening balance juga dipisahkan dari pemasukan operasional.

## 16.3 PDF

PDF minimal memuat:

- Nama Karang Taruna.
- Judul dan periode laporan.
- Nama Bendahara sebagai penyusun.
- Total pemasukan.
- Total pengeluaran.
- Saldo awal dan saldo akhir bila periode memerlukannya.
- Ringkasan per kategori.
- Tabel transaksi.
- Tanggal pembuatan dokumen.

Pastikan tidak ada teks terpotong dan halaman lebih dari satu dapat berjalan dengan benar.

## 16.4 Excel/XLSX

Workbook dapat memiliki sheet:

- Ringkasan.
- Transaksi.
- Rekap Bulanan.
- Rekap Kategori.
- Iuran.
- Kegiatan (bila relevan).

Format nominal sebagai Rupiah/angka, bukan string yang tidak dapat dihitung, kecuali kolom tampilan tambahan.

## 16.5 CSV

- UTF-8, tangani BOM jika parser mendukung import.
- Header jelas dan konsisten.
- Escape quote, koma, dan newline dengan benar.
- Cegah formula injection ketika mengekspor teks yang dimulai `=`, `+`, `-`, atau `@` sesuai aturan keamanan CSV.
- Import harus menyediakan preview, valid row, invalid row, duplikat, dan ringkasan.
- Import finansial wajib all-or-nothing.
- CSV bukan backup penuh.
- Jangan menerima saldo akhir sebagai sumber kebenaran.

## 16.6 Backup penuh

Backup harus mencakup seluruh data yang dibutuhkan untuk memulihkan organisasi:

- Manifest versi.
- Identitas organisasi.
- Profil Bendahara dan preferensi relevan.
- Akun kas.
- Kategori.
- Transaksi.
- Ledger.
- Anggota.
- Jenis iuran.
- Tagihan.
- Pembayaran.
- Kegiatan dan RAB.
- Kas opname.
- Periode dan event.
- Audit log.
- Template dan lampiran bila modul tersebut digunakan.

Format backup memiliki nomor versi. Sertakan checksum untuk mendeteksi kerusakan. Jangan mengklaim backup terenkripsi sebelum enkripsi nyata diterapkan dan direview. Jangan menulis algoritma kriptografi sendiri.

## 16.7 Restore

- File backup dianggap input tidak tepercaya.
- Validasi ukuran dan versi.
- Validasi checksum.
- Validasi ID dan relasi.
- Validasi enum dan nominal.
- Validasi foreign key.
- Validasi integrity database.
- Tampilkan preview organisasi dan jumlah data.
- Restore ke staging database.
- Jangan sentuh database aktif sebelum staging lulus.
- Bila gagal, hapus staging dan biarkan database aktif tetap utuh.
- Konfirmasi restore harus menjelaskan jika data aktif akan digantikan.

## 16.8 Kompatibilitas backup lama UangKita

- Audit versi format backup JSON lama.
- Pertahankan reader untuk format yang masih didukung.
- Jika format lama tidak cocok menjadi data kas organisasi, tampilkan pilihan ekspor atau konversi eksplisit.
- Jangan otomatis memetakan semua buku personal ke akun kas organisasi.
- Jangan menganggap backup JSON lama sebagai backup organisasi baru.

---

# 17. KEAMANAN, PRIVASI, DAN AUDIT

- PIN opsional disimpan sebagai hash dengan salt; jangan simpan PIN teks biasa.
- Data lokal dan lampiran ditempatkan di direktori privat aplikasi bila memungkinkan.
- Hindari menulis nominal sensitif, PIN, atau data pribadi lengkap ke log debug.
- Tidak ada koneksi jaringan yang dibutuhkan untuk operasi inti.
- Jangan menambah permission `INTERNET` kecuali ada kebutuhan terpisah yang disetujui.
- Validasi seluruh file impor/backup.
- Hindari path traversal saat ekstraksi arsip.
- Batasi ukuran file dan jumlah entitas untuk menghindari file berbahaya/terlalu besar.
- Gunakan transaksi database untuk menjaga konsistensi.
- Audit log tidak dapat diubah lewat UI reguler.
- Ekspor anggota hanya berisi data minimum yang diperlukan.
- Jangan menyertakan nomor telepon/alamat anggota dalam laporan publik kecuali diminta dan benar-benar perlu.
- Tambahkan konfirmasi untuk restore, void, adjustment, tutup buku, dan buka kembali periode.

---

# 18. VALIDASI, PENANGANAN KESALAHAN, DAN KONSISTENSI DATA

## 18.1 Kategori error domain

Gunakan hasil operasi yang dapat dibedakan, misalnya:

- ValidationError.
- InsufficientBalance.
- CutoffViolation.
- PeriodLocked.
- EntityNotFound.
- DuplicateEntity.
- InvalidStateTransition.
- IdempotencyConflict.
- DatabaseFailure.
- BackupFormatUnsupported.
- BackupCorrupted.
- RestoreValidationFailed.

Pesan UI harus menggunakan Bahasa Indonesia dan menjelaskan tindakan yang dapat dilakukan Bendahara.

## 18.2 Aturan loading dan error UI

- Jangan membiarkan tombol posting aktif berkali-kali selama proses berjalan.
- Gunakan state loading pada aksi yang memerlukan operasi database.
- Tampilkan success hanya setelah transaksi database commit.
- Jika gagal, jangan menampilkan saldo baru.
- Bila data tidak ditemukan, tampilkan empty state.
- Bila terjadi konflik, jelaskan bahwa data perlu dimuat ulang atau proses perlu diperiksa.

## 18.3 Konsistensi sumber kebenaran

- Ledger menjadi sumber kebenaran saldo.
- Status transaksi menentukan apakah ledger dihitung.
- Payment menjadi sumber histori pembayaran tagihan.
- Status tagihan dihitung dari amount snapshot, pembayaran posted, dan waiver.
- Realisasi RAB berasal dari expense posted yang terkait kegiatan.
- Laporan menggunakan fungsi kalkulasi domain yang sama.
- Cache boleh digunakan untuk performa jika dapat dibangun ulang dan tidak menjadi sumber kebenaran.

---

# 19. PENGUJIAN DAN TEST VECTORS

## 19.1 Saldo dasar

Kondisi:

- Opening balance: Rp500.000.
- Kas masuk: Rp100.000.
- Kas keluar: Rp75.000.

Hasil:

`Saldo akhir = 500.000 + 100.000 - 75.000 = Rp525.000`

Opening balance tetap dipisahkan dari total pemasukan operasional.

## 19.2 Transfer

Kondisi awal:

- Kas Tunai: Rp500.000.
- Bank: Rp100.000.
- Total organisasi: Rp600.000.

Transfer Rp200.000 dari Kas Tunai ke Bank.

Hasil:

- Kas Tunai: Rp300.000.
- Bank: Rp300.000.
- Total organisasi: Rp600.000.
- Pemasukan operasional tidak bertambah.
- Pengeluaran operasional tidak bertambah.
- Terdapat tepat dua ledger transfer.

## 19.3 Iuran parsial

Tagihan: Rp100.000.

- Pembayaran pertama Rp40.000.
- Sisa Rp60.000.
- Pembayaran kedua Rp60.000.
- Total terbayar Rp100.000.
- Status akhir PAID.
- Pemasukan kas dari tagihan tersebut Rp100.000.
- Terdapat dua record payment sah dan dua transaksi income yang terhubung.

## 19.4 Pengeluaran tidak boleh membuat saldo negatif

Saldo awal akun Rp50.000. Pengeluaran Rp75.000.

Hasil: ditolak. Tidak boleh ada transaction, ledger, atau audit sukses parsial yang tertinggal.

## 19.5 Transaksi tanggal mundur

Saldo akun dan seluruh mutasi dihitung ulang secara kronologis. Transaksi yang menyebabkan saldo akhir salah satu tanggal menjadi negatif harus ditolak.

## 19.6 Void

- Transaksi posted tidak dapat diubah langsung.
- Void wajib alasan.
- Status berubah menjadi VOIDED.
- Ledger tetap menjadi histori tetapi tidak dihitung untuk saldo.
- Saldo dihitung ulang hanya dari transaksi POSTED.
- Transaksi pengganti memiliki relasi ke transaksi voided.

## 19.7 Kas opname

Saldo sistem Rp350.000.

- Fisik Rp360.000: selisih +Rp10.000; setelah konfirmasi, buat adjustment IN.
- Fisik Rp340.000: selisih -Rp10.000; setelah konfirmasi, buat adjustment OUT.
- Tanpa konfirmasi adjustment, saldo sistem tidak berubah.

## 19.8 Migrasi

- Upgrade database UangKita lama tidak menghilangkan buku/transaksi lama.
- Data personal lama tidak menambah saldo organisasi.
- Nilai Double tidak valid tidak dikonversi diam-diam.
- Backup lama tetap dapat diproses atau diberi pesan unsupported yang jelas.

## 19.9 Backup/restore

- Backup berhasil dapat dipulihkan ke data ekuivalen.
- Backup korup ditolak.
- Checksum salah ditolak.
- Versi tidak didukung ditolak dengan pesan jelas.
- Restore gagal tidak mengubah database aktif.
- Foreign key tidak valid menyebabkan restore gagal.
- Import duplikat tidak membuat transaksi kedua.

## 19.10 Test matrix wajib

| Area | Test minimum |
|---|---|
| Parser Rupiah | Format lokal, kosong, nol, negatif, desimal, overflow |
| Saldo | Opening, income, expense, void, archived account |
| Transfer | Dua ledger, akun sama, saldo kurang, rollback |
| Draft | Edit, hapus, posting |
| Posting | Double tap, idempotency, transaksi atomik |
| Chronology | Backdate, tanggal sama, saldo harian negatif |
| Iuran | Generate unik, bayar penuh, parsial berkali-kali, double tap |
| Waive | Tanpa payment, dengan payment, alasan wajib |
| Payment void | Status bill dihitung ulang, ledger tidak dihitung |
| Kegiatan | RAB tidak mengubah saldo, realisasi dari expense posted |
| Kas opname | Selisih plus/minus, adjustment confirm, rollback |
| Periode | Close, lock, reopen beralasan |
| Backup | Versi, checksum, ukuran, relasi, lampiran |
| Restore | Staging, corrupt file, failure leaves active DB untouched |
| Migration | Seluruh versi schema yang didukung dan legacy preservation |
| UI | Dark/light, font besar, empty/loading/error, portrait/landscape |
| Export | PDF tidak terpotong, XLSX angka valid, CSV formula-safe |

## 19.11 Perintah build dan test

Periksa task Gradle aktual terlebih dahulu. Jalankan perintah yang benar-benar tersedia. Target minimum bila modul proyek sesuai:

```powershell
.\gradlew.bat test
.\gradlew.bat assembleDebug
```

Bila ada test Room migration, unit test financial calculator, atau instrumentation test, jalankan juga. Jangan menyatakan iOS siap karena proyek utama tahap ini Android. Jangan menyatakan build lulus tanpa output aktual.

---

# 20. TAHAPAN IMPLEMENTASI

## Tahap 0 — Audit tanpa perubahan

Tujuan: memahami keadaan aktual sebelum memodifikasi apa pun.

Tugas:

1. Periksa branch, commit, status Git, dan perubahan lokal.
2. Audit struktur proyek dan semua modul Gradle.
3. Audit Room entities, DAO, repository, database version, migration, dan backup.
4. Audit semua penggunaan `Double` dan `Float` yang berkaitan dengan uang.
5. Audit semua referensi `Book` dan `bookId`.
6. Audit navigation, screen, ViewModel, theme, dan screenshot UangKita.
7. Audit fitur referensi bedahara_g yang dibutuhkan.
8. Buat `docs/TRANSFORMATION-AUDIT.md` berisi gap, risiko, dan urutan implementasi.
9. Jangan mengubah source code.

Output wajib:

- File/path aktual.
- Fitur yang sudah ada/belum ada/sebagian.
- Risiko database dan data legacy.
- Rencana migrasi.
- Peta layar lama ke layar baru.
- Daftar test yang tersedia.

## Tahap 1 — Dokumen dan desain teknis

Buat/update dokumen di repo utama:

```text
docs/
├── PRODUCT-SCOPE.md
├── FINANCIAL-RULES.md
├── DATABASE-DESIGN.md
├── DB-MIGRATION-PLAN.md
├── UI-MAPPING.md
├── SCREEN-FLOW.md
├── TEST-PLAN.md
└── IMPLEMENTATION-PLAN.md
```

Dokumen ini dapat disusun dari master specification ini, tetapi jangan membuat kontradiksi. Jika instruksi kerja hanya menghendaki satu file `.md`, seluruh isi dokumen ini menjadi sumber acuan utama.

## Tahap 2 — Fondasi organisasi dan migrasi aman

- Implementasikan tabel organisasi dan akun kas.
- Buat setup awal.
- Rancang dan implementasikan migration Room.
- Arsipkan data personal lama.
- Pisahkan data legacy dari kas organisasi.
- Migrasikan nominal baru ke Long.
- Hapus destructive migration.
- Buat test setup dan migration.

Jangan lanjut sebelum migration test dan pemeriksaan data lama selesai.

## Tahap 3 — Mesin keuangan

- Implementasikan transaction model.
- Implementasikan ledger.
- Implementasikan money parser/formatter dan safe math.
- Implementasikan kalkulator saldo.
- Implementasikan income, expense, transfer.
- Implementasikan draft, post, void, replacement, idempotency.
- Implementasikan cut-off dan validasi saldo kronologis.
- Buat financial unit tests.

## Tahap 4 — UI inti berdasarkan UangKita

- Adaptasi HomeScreen menjadi dashboard kas organisasi.
- Adaptasi AddEditScreen menjadi form kas masuk/keluar.
- Buat form transfer dengan style konsisten.
- Adaptasi detail transaksi.
- Pertahankan search, filter, reset, swipe, dan dialog jika masih sesuai.
- Cocokkan hasil dengan screenshot baseline UangKita.

## Tahap 5 — Akun, kategori, anggota, dan iuran

- Kelola akun kas.
- Kelola kategori.
- Kelola anggota.
- Kelola jenis iuran.
- Generate tagihan.
- Bayar penuh/parsial.
- Kuitansi.
- Void pembayaran dan perhitungan ulang status tagihan.
- Audit log.

## Tahap 6 — Kegiatan dan kontrol kas

- Kegiatan.
- RAB.
- Realisasi anggaran.
- Kas opname.
- Adjustment.
- Tutup/buka periode.

## Tahap 7 — Laporan dan pertukaran data

- Adaptasi PDF.
- Adaptasi XLSX.
- Adaptasi CSV.
- Backup penuh.
- Restore staging.
- Validasi format dan kompatibilitas backup lama.

## Tahap 8 — UI polish dan regression

- Cek konsistensi desain UangKita.
- Cek dark/light mode.
- Cek portrait/landscape.
- Cek font scaling dan aksesibilitas.
- Cek format nominal Rupiah.
- Cek loading/empty/error/success/disabled state.
- Bandingkan screenshot penting sebelum dan sesudah perubahan.

## Tahap 9 — Validasi akhir

- Jalankan seluruh unit test.
- Jalankan migration test.
- Jalankan financial test.
- Jalankan test export/backup/restore.
- Build APK debug.
- Periksa log error dan warning.
- Buat laporan file yang diubah dan fitur yang belum selesai.
- Jangan commit/push tanpa instruksi.

---

# 21. DEFINITION OF DONE

Aplikasi dianggap selesai hanya jika seluruh kriteria berikut dipenuhi:

## Produk

- [ ] Aplikasi berfungsi untuk kas Karang Taruna, bukan uang pribadi.
- [ ] Setup satu organisasi dan Bendahara berjalan.
- [ ] Konsep akun kas menggantikan konsep buku personal pada alur utama.
- [ ] Tidak ada multi-role atau login anggota yang tidak diperlukan.

## UI/UX

- [ ] UI masih jelas merupakan desain UangKita.
- [ ] Gradient saldo, warna, typography, tema, dan komponen inti dipertahankan.
- [ ] Layar baru konsisten dengan UangKita.
- [ ] Semua aksi mempunyai feedback.
- [ ] Search/filter/detail dan interaksi relevan tetap berfungsi.

## Keuangan

- [ ] Nominal keuangan baru memakai Long.
- [ ] Saldo dihitung dari ledger POSTED.
- [ ] Kas masuk berfungsi.
- [ ] Kas keluar berfungsi.
- [ ] Transfer tidak menambah/mengurangi total kas organisasi.
- [ ] Saldo kronologis tervalidasi.
- [ ] Void dan replacement berfungsi.
- [ ] Posting dan operasi lintas tabel atomik.

## Organisasi

- [ ] Akun dan kategori dapat dikelola.
- [ ] Anggota dapat dikelola dan diarsipkan.
- [ ] Iuran mendukung tagihan, pembayaran penuh, parsial, kuitansi.
- [ ] Kegiatan dan RAB dapat digunakan.
- [ ] Kas opname dan adjustment bekerja.
- [ ] Tutup/buka periode dan audit berjalan.

## Data

- [ ] Migrasi database tidak destruktif.
- [ ] Data pribadi lama tetap aman dan terpisah.
- [ ] Backup/restore diuji.
- [ ] Laporan dan dashboard konsisten.

## Kualitas

- [ ] Test finansial lulus.
- [ ] Test migrasi lulus.
- [ ] Test backup/restore lulus.
- [ ] APK debug berhasil dibuat.
- [ ] Tidak ada klaim fitur/test/build tanpa verifikasi.
- [ ] Tidak ada commit/push tanpa instruksi.

---

# 22. FORMAT LAPORAN KERJA ANTIGRAVITY

Setelah setiap tahap, tulis laporan dengan format:

```text
TAHAP:
STATUS: Selesai / Sebagian / Terhambat

1. Audit atau pekerjaan yang dilakukan
2. File yang diperiksa
3. File yang dibuat
4. File yang diubah
5. Perubahan database dan migration
6. Perubahan UI/UX
7. Aturan finansial yang diterapkan
8. Test yang dijalankan
9. Output test aktual
10. Status build aktual
11. Risiko/bug yang belum diselesaikan
12. Langkah berikutnya
13. Status Git: tidak commit/push
```

Jangan hanya melaporkan bahwa pekerjaan sudah selesai. Sebutkan path file dan test yang benar-benar dijalankan.

---

# 23. MASTER PROMPT EKSEKUSI UNTUK ANTIGRAVITY

Gunakan bagian ini sebagai perintah kerja ketika membuka repository UangKita di Antigravity.

```text
Anda bertindak sebagai Senior Android Engineer, Software Architect, Database Engineer, dan Financial Domain Engineer.

Repository utama yang harus diubah:
https://github.com/kangharfebrin-dot/UangKita

Repository referensi aturan bisnis dan fitur bendahara:
https://github.com/kangharfebrin-dot/bedahara_g

Baca seluruh file MASTER_SPEC_UANGKITA_KAS_KARANGTARUNA.md ini sebelum bekerja. Dokumen ini adalah sumber keputusan produk, UI/UX, aturan finansial, database, flowchart, migrasi, pengujian, dan tahapan implementasi.

MANDAT UTAMA:
Ubah UangKita dari aplikasi pencatatan keuangan pribadi menjadi aplikasi pengelolaan uang kas Karang Taruna yang dioperasikan oleh satu Bendahara.

PEMBAGIAN ACUAN:
1. UangKita adalah satu-satunya sumber acuan desain UI/UX. Pertahankan warna, gradient saldo, typography, Material Design 3, dark/light mode, dialog, form, daftar transaksi, search/filter, detail, swipe gesture, grafik, dan gaya laporan.
2. bedahara_g adalah referensi aturan bisnis: ledger, saldo, transfer, iuran, anggota, RAB, kas opname, tutup buku, void, audit, backup, dan validasi keuangan.
3. Jangan menyalin tampilan KasTar.
4. Jangan mengganti Jetpack Compose/Room dengan Compose Multiplatform/SQLDelight hanya karena repository referensi menggunakan teknologi tersebut.
5. Jangan membangun ulang aplikasi dari nol.

ATURAN MUTLAK:
- Satu organisasi dan satu Bendahara.
- Offline/local-only untuk tahap ini.
- Tidak ada backend, API, cloud sync, analytics, ads, telemetry, atau login online.
- Jangan otomatis menggabungkan transaksi pribadi lama menjadi saldo organisasi.
- Selamatkan database dan backup lama.
- Nominal baru wajib Long, bukan Double/Float.
- Saldo berasal dari ledger posted.
- Posted transaction tidak boleh diedit/hapus langsung; gunakan void beralasan dan transaksi pengganti.
- Transfer harus membuat dua ledger atomik dan tidak memengaruhi total kas organisasi.
- Pembayaran iuran harus menyimpan payment + income + ledger + audit secara atomik.
- Jangan gunakan destructive migration.
- Jangan membuat tombol/fitur palsu.
- Jangan mengklaim test/build lulus tanpa output aktual.
- Jangan commit, push, atau release tanpa instruksi eksplisit.

TAHAP KERJA:
Tahap 0: Audit tanpa perubahan. Periksa branch/status Git, seluruh source, database Room, migrasi, backup, UI, ViewModel, DAO, repository, theme, screenshot, serta referensi bedahara_g. Buat laporan audit dan peta risiko. Jangan ubah source code.

Setelah audit, kerjakan tahapan secara berurutan:
1. Spesifikasi dan desain teknis.
2. Setup organisasi dan migrasi aman.
3. Domain keuangan, ledger, saldo, transaksi, transfer, void, dan test.
4. Adaptasi UI inti dengan desain UangKita.
5. Akun, kategori, anggota, iuran, dan kuitansi.
6. Kegiatan/RAB, kas opname, tutup buku, audit.
7. Laporan, ekspor, backup, dan restore.
8. UI polish dan regression test.
9. Validasi build final.

CHECKPOINT:
Selesaikan audit terlebih dahulu. Laporkan path file, fitur yang ada/belum ada, schema saat ini, dampak migrasi, risiko kehilangan data, peta perubahan UI, test yang tersedia, serta urutan implementasi. Jangan langsung melakukan refactor sebelum hasil audit disampaikan.

Seluruh aturan detail dan flowchart wajib mengikuti isi dokumen ini. Bila source code berbeda dari dokumen, jangan menebak. Laporkan perbedaannya, jelaskan risiko, lalu pilih solusi yang mempertahankan data dan konsistensi finansial.
```

---

# CATATAN PENUTUP

Dokumen ini menetapkan tiga hal yang tidak boleh tertukar:

1. **UangKita adalah fondasi aplikasi dan acuan seluruh desain UI/UX.**
2. **bedahara_g adalah referensi aturan bisnis dan fitur pengelolaan kas Bendahara.**
3. **Data keuangan pribadi lama wajib dipisahkan dari kas organisasi dan tidak boleh dikonversi otomatis.**

Prioritas paling awal adalah keselamatan data, migrasi Room, representasi nominal `Long`, dan mesin saldo berbasis ledger. Setelah fondasi tersebut benar, fitur iuran, kegiatan, RAB, kas opname, laporan, dan UI dapat dikembangkan dengan risiko yang jauh lebih rendah.

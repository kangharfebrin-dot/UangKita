package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.ActivityBudgetItemEntity
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.MoneyParser
import com.example.domain.model.AccountType
import com.example.domain.model.ActivityStatus
import com.example.domain.model.CategoryDirection
import com.example.domain.model.DomainResult
import com.example.domain.model.PeriodStatus
import com.example.ui.viewmodel.KasUiState
import com.example.utils.DateUtils

enum class ManageSection(val title: String, val subtitle: String, val icon: ImageVector) {
    ACCOUNTS("Akun Kas", "Kelola Kas Tunai, Bank, E-Wallet & arsip", Icons.Default.AccountBalanceWallet),
    CATEGORIES("Kategori Organisasi", "Kategori kas masuk & kas keluar", Icons.Default.Category),
    ACTIVITIES("Kegiatan & RAB", "Rencana anggaran biaya & realisasi", Icons.Default.Event),
    CASH_OPNAME("Kas Opname", "Cek kas fisik vs sistem & penyesuaian", Icons.Default.FactCheck),
    BOOK_PERIODS("Tutup Buku / Periode", "Kunci periode laporan & buka kembali", Icons.Default.LockClock),
    AUDIT_LOGS("Audit Log", "Riwayat aktivitas keuangan (read-only)", Icons.Default.History),
    BACKUP("Backup & Restore", "Backup penuh v2 (SHA-256) & staging restore", Icons.Default.Backup),
    LEGACY("Arsip Data Pribadi Lama", "Lihat & impor opsional data UangKita lama", Icons.Default.Inventory2),
    SETTINGS("Pengaturan Organisasi & PIN", "Profil Karang Taruna, Bendahara, kunci PIN", Icons.Default.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageScreen(
    state: KasUiState,
    initialSection: ManageSection? = null,
    onCreateAccount: (String, AccountType) -> Unit,
    onSetAccountActive: (String, Boolean) -> Unit,
    onCreateCategory: (String, CategoryDirection) -> Unit,
    onSetCategoryActive: (String, Boolean) -> Unit,
    onCreateActivity: (String, String?, String?, String?) -> Unit,
    onUpdateActivityStatus: (String, ActivityStatus) -> Unit,
    onAddBudgetItem: (String, String, Long) -> Unit,
    onDeleteBudgetItem: (ActivityBudgetItemEntity) -> Unit,
    onRecordCashCount: (accountId: String, date: String, physical: Long, reason: String?, adjust: Boolean) -> Unit,
    onClosePeriod: (periodKey: String, startDate: String, endDate: String) -> Unit,
    onReopenPeriod: (periodId: String, reason: String) -> Unit,
    onExportBackup: () -> Unit,
    onPickRestoreFile: () -> Unit,
    onImportLegacyBook: (legacyBookId: Int, targetAccountId: String) -> Unit,
    onUpdateProfile: (name: String, treasurer: String, region: String?, address: String?, contact: String?) -> Unit,
    onUpdatePin: (String?) -> Unit
) {
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(activeSection?.title ?: "Kelola Organisasi", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    if (activeSection != null) {
                        IconButton(onClick = { activeSection = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        if (activeSection == null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(ManageSection.entries) { sec ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().clickable { activeSection = sec }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(sec.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sec.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(sec.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                when (activeSection!!) {
                    ManageSection.ACCOUNTS -> AccountsSectionView(state, onCreateAccount, onSetAccountActive)
                    ManageSection.CATEGORIES -> CategoriesSectionView(state, onCreateCategory, onSetCategoryActive)
                    ManageSection.ACTIVITIES -> ActivitiesSectionView(state, onCreateActivity, onUpdateActivityStatus, onAddBudgetItem, onDeleteBudgetItem)
                    ManageSection.CASH_OPNAME -> CashOpnameSectionView(state, onRecordCashCount)
                    ManageSection.BOOK_PERIODS -> BookPeriodsSectionView(state, onClosePeriod, onReopenPeriod)
                    ManageSection.AUDIT_LOGS -> AuditLogSectionView(state)
                    ManageSection.BACKUP -> BackupSectionView(state, onExportBackup, onPickRestoreFile)
                    ManageSection.LEGACY -> LegacyArchiveSectionView(state, onImportLegacyBook)
                    ManageSection.SETTINGS -> OrgSettingsSectionView(state, onUpdateProfile, onUpdatePin)
                }
            }
        }
    }
}

@Composable
private fun AccountsSectionView(
    state: KasUiState,
    onCreate: (String, AccountType) -> Unit,
    onSetActive: (String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.BANK) }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tambah Akun Kas Baru", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Akun (mis: BRI Karang Taruna)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label, fontSize = 11.sp) })
                        }
                    }
                    Button(
                        onClick = { if (name.isNotBlank()) { onCreate(name.trim(), type); name = "" } },
                        enabled = name.isNotBlank() && !state.isBusy
                    ) { Text("Tambah Akun") }
                }
            }
        }
        items(state.accountsWithBalance, key = { it.accountId }) { acc ->
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(acc.accountName, fontWeight = FontWeight.Bold)
                        Text(MoneyFormatter.format(acc.balance), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        Text(if (acc.isActive) "Aktif" else "Diarsipkan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { onSetActive(acc.accountId, !acc.isActive) }) {
                        Text(if (acc.isActive) "Arsipkan" else "Aktifkan", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesSectionView(
    state: KasUiState,
    onCreate: (String, CategoryDirection) -> Unit,
    onSetActive: (String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var dir by remember { mutableStateOf(CategoryDirection.EXPENSE) }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tambah Kategori", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Kategori") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryDirection.entries.forEach { d ->
                            FilterChip(selected = dir == d, onClick = { dir = d }, label = { Text(d.label) })
                        }
                    }
                    Button(onClick = { if (name.isNotBlank()) { onCreate(name.trim(), dir); name = "" } }, enabled = name.isNotBlank()) {
                        Text("Simpan Kategori")
                    }
                }
            }
        }
        items(state.categories, key = { it.id }) { cat ->
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(cat.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${CategoryDirection.valueOf(cat.direction).label}${if (cat.isSystem) " • Bawaan" else ""}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { onSetActive(cat.id, !cat.isActive) }) {
                        Text(if (cat.isActive) "Nonaktifkan" else "Aktifkan", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivitiesSectionView(
    state: KasUiState,
    onCreateActivity: (String, String?, String?, String?) -> Unit,
    onUpdateStatus: (String, ActivityStatus) -> Unit,
    onAddBudgetItem: (String, String, Long) -> Unit,
    onDeleteBudgetItem: (ActivityBudgetItemEntity) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pic by remember { mutableStateOf("") }
    var addRabForActId by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Buat Kegiatan Karang Taruna", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Kegiatan *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = pic, onValueChange = { pic = it }, label = { Text("Penanggung Jawab (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { if (name.isNotBlank()) { onCreateActivity(name.trim(), null, null, pic.takeIf { it.isNotBlank() }); name = ""; pic = "" } }, enabled = name.isNotBlank()) {
                        Text("Tambah Kegiatan")
                    }
                }
            }
        }
        items(state.activities, key = { it.activity.id }) { item ->
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.activity.name, fontWeight = FontWeight.Bold)
                        Text(ActivityStatus.valueOf(item.activity.status).label, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Total RAB: ${MoneyFormatter.format(item.summary.totalRab)}", fontSize = 12.sp)
                    Text("Realisasi (Kas Keluar POSTED): ${MoneyFormatter.format(item.summary.totalRealization)}", fontSize = 12.sp)
                    Text("Sisa Anggaran: ${MoneyFormatter.format(item.summary.remainingBudget)}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (item.budgetItems.isNotEmpty()) {
                        HorizontalDivider()
                        item.budgetItems.forEach { b ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("• ${b.name}: ${MoneyFormatter.format(b.plannedAmount)}", fontSize = 12.sp)
                                IconButton(onClick = { onDeleteBudgetItem(b) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus RAB", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { addRabForActId = item.activity.id }) { Text("+ Item RAB", fontSize = 12.sp) }
                        if (item.activity.status != ActivityStatus.COMPLETED.name) {
                            TextButton(onClick = { onUpdateStatus(item.activity.id, ActivityStatus.COMPLETED) }) { Text("Tandai Selesai", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }

    addRabForActId?.let { actId ->
        var rabName by remember { mutableStateOf("") }
        var rabAmt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addRabForActId = null },
            title = { Text("Tambah Item RAB", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = rabName, onValueChange = { rabName = it }, label = { Text("Nama Item *") }, singleLine = true)
                    OutlinedTextField(
                        value = rabAmt,
                        onValueChange = { rabAmt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Anggaran Rencana (Rp) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            dismissButton = { TextButton(onClick = { addRabForActId = null }) { Text("Batal") } },
            confirmButton = {
                Button(onClick = {
                    val parsed = MoneyParser.parseNonNegativeRupiah(rabAmt)
                    if (rabName.isNotBlank() && parsed is DomainResult.Success) {
                        onAddBudgetItem(actId, rabName.trim(), parsed.data)
                        addRabForActId = null
                    }
                }) { Text("Simpan") }
            }
        )
    }
}

@Composable
private fun CashOpnameSectionView(
    state: KasUiState,
    onRecord: (accountId: String, date: String, physical: Long, reason: String?, adjust: Boolean) -> Unit
) {
    val activeAccounts = remember(state.accounts) { state.accounts.filter { it.isActive } }
    var selectedAccId by remember(activeAccounts) { mutableStateOf(activeAccounts.firstOrNull()?.id.orEmpty()) }
    var physicalStr by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var createAdj by remember { mutableStateOf(false) }

    val systemBal = state.accountsWithBalance.firstOrNull { it.accountId == selectedAccId }?.balance ?: 0L
    val accMap = remember(state.accounts) { state.accounts.associate { it.id to it.name } }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Input Kas Opname (${DateUtils.todayIso()})", fontWeight = FontWeight.Bold)
                    activeAccounts.forEach { acc ->
                        val b = state.accountsWithBalance.firstOrNull { it.accountId == acc.id }?.balance ?: 0L
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { selectedAccId = acc.id }) {
                            RadioButton(selected = selectedAccId == acc.id, onClick = { selectedAccId = acc.id })
                            Text("${acc.name} (Sistem: ${MoneyFormatter.format(b)})", fontSize = 13.sp)
                        }
                    }
                    OutlinedTextField(
                        value = physicalStr,
                        onValueChange = { physicalStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Nominal Kas Fisik Aktual (Rp) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val parsedPhys = MoneyParser.parseNonNegativeRupiah(physicalStr).getOrNull()
                    if (parsedPhys != null) {
                        val diff = parsedPhys - systemBal
                        Text("Selisih (Fisik - Sistem): ${MoneyFormatter.formatSigned(diff)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Alasan / Catatan Selisih") }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = createAdj, onCheckedChange = { createAdj = it })
                        Text("Buat transaksi penyesuaian otomatis (CASH_ADJUSTMENT)", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val phys = MoneyParser.parseNonNegativeRupiah(physicalStr).getOrNull() ?: return@Button
                            onRecord(selectedAccId, DateUtils.todayIso(), phys, reason.takeIf { it.isNotBlank() }, createAdj)
                            physicalStr = ""; reason = ""; createAdj = false
                        },
                        enabled = selectedAccId.isNotBlank() && MoneyParser.parseNonNegativeRupiah(physicalStr).isSuccess && !state.isBusy
                    ) { Text("Simpan Kas Opname") }
                }
            }
        }
        items(state.cashCounts, key = { it.id }) { cc ->
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${accMap[cc.accountId] ?: "Akun"} • ${cc.countDate}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Sistem: ${MoneyFormatter.format(cc.systemAmount)} | Fisik: ${MoneyFormatter.format(cc.physicalAmount)}", fontSize = 12.sp)
                    Text("Selisih: ${MoneyFormatter.formatSigned(cc.differenceAmount)}${if (cc.adjustmentTransactionId != null) " (Disesuaikan)" else ""}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BookPeriodsSectionView(
    state: KasUiState,
    onClosePeriod: (String, String, String) -> Unit,
    onReopenPeriod: (String, String) -> Unit
) {
    val currentMonthKey = DateUtils.currentPeriodMonthKey()
    val (defaultStart, defaultEnd) = DateUtils.monthRangeIso(DateUtils.currentYear(), DateUtils.currentMonthIndex())
    var periodKey by remember { mutableStateOf(currentMonthKey) }
    var startDate by remember { mutableStateOf(defaultStart) }
    var endDate by remember { mutableStateOf(defaultEnd) }
    var reopenPeriodId by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tutup Buku Periode", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = periodKey, onValueChange = { periodKey = it }, label = { Text("Kode Periode (YYYY-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Mulai") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("Selesai") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(onClick = { onClosePeriod(periodKey, startDate, endDate) }, enabled = !state.isBusy) {
                        Text("Tutup & Kunci Periode")
                    }
                }
            }
        }
        items(state.bookPeriods, key = { it.id }) { p ->
            val isClosed = p.status == PeriodStatus.CLOSED.name
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("${p.periodKey} (Rev ${p.revision})", fontWeight = FontWeight.Bold)
                        Text("${p.startDate} s/d ${p.endDate}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (isClosed) "TERKUNCI (CLOSED)" else "TERBUKA (OPEN)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isClosed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    if (isClosed) {
                        OutlinedButton(onClick = { reopenPeriodId = p.id }) { Text("Buka Kembali", fontSize = 12.sp) }
                    }
                }
            }
        }
    }

    reopenPeriodId?.let { pid ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reopenPeriodId = null },
            title = { Text("Buka Kembali Periode", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Alasan Pembukaan *") }) },
            dismissButton = { TextButton(onClick = { reopenPeriodId = null }) { Text("Batal") } },
            confirmButton = {
                Button(onClick = { onReopenPeriod(pid, reason.trim()); reopenPeriodId = null }, enabled = reason.isNotBlank()) { Text("Konfirmasi") }
            }
        )
    }
}

@Composable
private fun AuditLogSectionView(state: KasUiState) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.auditLogs, key = { it.id }) { log ->
            Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.action, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        Text(DateUtils.formatTimestamp(log.createdAt), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(log.summary, fontSize = 13.sp)
                    if (!log.reason.isNullOrBlank()) {
                        Text("Alasan: ${log.reason}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupSectionView(state: KasUiState, onExport: () -> Unit, onPickRestore: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Backup Lokal Penuh (Format v2 + SHA-256)", fontWeight = FontWeight.Bold)
                val lastBackup = state.organization?.lastBackupAt?.let { DateUtils.formatTimestamp(it) } ?: "Belum pernah backup"
                Text("Backup terakhir: $lastBackup", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onExport, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.CloudUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ekspor Backup Lengkap")
                }
                OutlinedButton(onClick = onPickRestore, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Restore, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Restore dari File Backup")
                }
            }
        }
    }
}

@Composable
private fun LegacyArchiveSectionView(state: KasUiState, onImport: (Int, String) -> Unit) {
    val activeAccounts = remember(state.accounts) { state.accounts.filter { it.isActive } }
    var targetAccId by remember(activeAccounts) { mutableStateOf(activeAccounts.firstOrNull()?.id.orEmpty()) }

    if (state.legacyBooks.isEmpty() && state.legacyTransactions.isEmpty()) {
        Text("Tidak ada arsip data pribadi lama dari UangKita versi sebelumnya.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(
                    "Data di bawah ini adalah arsip UangKita personal lama. Data ini TIDAK dihitung dalam kas organisasi kecuali Anda memilih impor secara sadar.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        items(state.legacyBooks, key = { it.id }) { book ->
            val count = state.legacyTransactions.count { it.bookId == book.id }
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(book.name, fontWeight = FontWeight.Bold)
                        Text("$count transaksi lama", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { if (targetAccId.isNotBlank()) onImport(book.id, targetAccId) }, enabled = targetAccId.isNotBlank() && count > 0) {
                        Text("Impor ke Kas", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrgSettingsSectionView(
    state: KasUiState,
    onUpdateProfile: (String, String, String?, String?, String?) -> Unit,
    onUpdatePin: (String?) -> Unit
) {
    val org = state.organization ?: return
    var name by remember(org) { mutableStateOf(org.name) }
    var treasurer by remember(org) { mutableStateOf(org.treasurerName) }
    var region by remember(org) { mutableStateOf(org.region.orEmpty()) }
    var address by remember(org) { mutableStateOf(org.address.orEmpty()) }
    var contact by remember(org) { mutableStateOf(org.contact.orEmpty()) }
    var newPin by remember { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Profil Karang Taruna", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Karang Taruna") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = treasurer, onValueChange = { treasurer = it }, label = { Text("Nama Bendahara") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = region, onValueChange = { region = it }, label = { Text("Wilayah / RW / Kelurahan") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat Sekretariat") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Kontak") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { onUpdateProfile(name, treasurer, region, address, contact) }, enabled = !state.isBusy) {
                        Text("Simpan Profil")
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Keamanan PIN Lokal", fontWeight = FontWeight.Bold)
                    Text(
                        if (org.pinHash != null) "Status: PIN Aktif (disimpan ter-hash dengan salt)" else "Status: PIN Tidak Aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN Baru (4-6 digit)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onUpdatePin(newPin); newPin = "" }, enabled = newPin.length >= 4) {
                            Text("Simpan PIN")
                        }
                        if (org.pinHash != null) {
                            OutlinedButton(onClick = { onUpdatePin(null) }) {
                                Text("Nonaktifkan PIN")
                            }
                        }
                    }
                }
            }
        }
    }
}

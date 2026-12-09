package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.MoneyParser
import com.example.domain.model.DomainResult
import com.example.domain.model.DuesBillStatus
import com.example.domain.model.DuesFrequency
import com.example.domain.model.MemberStatus
import com.example.domain.model.TransactionStatus
import com.example.ui.theme.*
import com.example.ui.viewmodel.DuesBillUiItem
import com.example.ui.viewmodel.KasUiState
import com.example.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuesScreen(
    state: KasUiState,
    isDark: Boolean,
    onCreateMember: (fullName: String, memberNum: String?, phone: String?, address: String?) -> Unit,
    onSetMemberStatus: (memberId: String, status: MemberStatus) -> Unit,
    onCreateDuesType: (name: String, amount: Long, freq: DuesFrequency) -> Unit,
    onGenerateBills: (duesTypeId: String, periodKey: String, dueDate: String?) -> Unit,
    onPayBill: (billItem: DuesBillUiItem, accountId: String, amountOverride: Long?) -> Unit,
    onWaiveBill: (billId: String, reason: String) -> Unit,
    onVoidPayment: (paymentId: String, reason: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Tagihan, 1: Anggota, 2: Jenis Iuran
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showAddDuesTypeDialog by remember { mutableStateOf(false) }
    var showGenerateDialog by remember { mutableStateOf(false) }
    var selectedBillForPay by remember { mutableStateOf<DuesBillUiItem?>(null) }
    var selectedBillForWaive by remember { mutableStateOf<DuesBillUiItem?>(null) }
    var paymentIdToVoid by remember { mutableStateOf<String?>(null) }

    val activeAccounts = remember(state.accounts) { state.accounts.filter { it.isActive } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Anggota & Iuran", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                actions = {
                    when (selectedTab) {
                        0 -> TextButton(onClick = { showGenerateDialog = true }) {
                            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Generate")
                        }
                        1 -> IconButton(onClick = { showAddMemberDialog = true }) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "Tambah Anggota")
                        }
                        2 -> IconButton(onClick = { showAddDuesTypeDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Tambah Jenis Iuran")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary Strip
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Terkumpul", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(MoneyFormatter.format(state.duesSummary.totalPaid), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Sisa Tagihan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(MoneyFormatter.format(state.duesSummary.totalRemaining), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Menunggak", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${state.duesSummary.unpaidMemberCount} org", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            // Tab Switcher
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Tagihan (${state.duesBills.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Anggota (${state.members.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Jenis (${state.duesTypes.size})") })
            }

            when (selectedTab) {
                0 -> {
                    if (state.duesBills.isEmpty()) {
                        EmptyHintCard("Belum ada tagihan iuran.", "Tambahkan Anggota & Jenis Iuran, lalu tekan Generate.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.duesBills, key = { it.bill.id }) { item ->
                                val statusColor = when (item.status) {
                                    DuesBillStatus.PAID -> if (isDark) IncomeColorDark else IncomeColorLight
                                    DuesBillStatus.PARTIAL -> MaterialTheme.colorScheme.primary
                                    DuesBillStatus.UNPAID -> if (isDark) ExpenseColorDark else ExpenseColorLight
                                    DuesBillStatus.WAIVED -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.memberName, fontWeight = FontWeight.Bold)
                                                Text("${item.duesTypeName} • Periode ${item.bill.periodKey}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(item.status.label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = statusColor)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Tagihan: ${MoneyFormatter.format(item.bill.amountSnapshot)}", fontSize = 12.sp)
                                            Text("Dibayar: ${MoneyFormatter.format(item.paidAmount)}", fontSize = 12.sp)
                                            Text("Sisa: ${MoneyFormatter.format(item.remainingAmount)}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (item.status == DuesBillStatus.UNPAID || item.status == DuesBillStatus.PARTIAL) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { selectedBillForPay = item },
                                                    enabled = !state.isBusy && activeAccounts.isNotEmpty(),
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Bayar", fontSize = 12.sp)
                                                }
                                                if (item.paidAmount == 0L) {
                                                    OutlinedButton(
                                                        onClick = { selectedBillForWaive = item },
                                                        enabled = !state.isBusy,
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Text("Bebaskan (Waive)", fontSize = 12.sp)
                                                    }
                                                }
                                            }
                                        }
                                        val postedPays = item.payments.filter { it.status == TransactionStatus.POSTED.name }
                                        if (postedPays.isNotEmpty()) {
                                            HorizontalDivider()
                                            postedPays.forEach { p ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("${p.receiptCode} • ${MoneyFormatter.format(p.amount)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    TextButton(
                                                        onClick = { paymentIdToVoid = p.id },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                    ) {
                                                        Text("Void", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (state.members.isEmpty()) {
                        EmptyHintCard("Belum ada anggota Karang Taruna.", "Tekan ikon + di pojok kanan atas untuk menambahkan anggota.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.members, key = { it.id }) { m ->
                                val isActive = m.status == MemberStatus.ACTIVE.name
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(m.fullName, fontWeight = FontWeight.Bold)
                                            Text(
                                                listOfNotNull(m.memberNumber?.let { "No. $it" }, m.phone).joinToString(" • ").ifEmpty { "Anggota Karang Taruna" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onSetMemberStatus(m.id, if (isActive) MemberStatus.INACTIVE else MemberStatus.ACTIVE)
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(if (isActive) "Nonaktifkan" else "Aktifkan", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (state.duesTypes.isEmpty()) {
                        EmptyHintCard("Belum ada jenis iuran.", "Tekan ikon + di kanan atas (contoh: Iuran Wajib Bulanan Rp10.000).")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.duesTypes, key = { it.id }) { dt ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(dt.name, fontWeight = FontWeight.Bold)
                                            Text(DuesFrequency.valueOf(dt.frequency).label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(MoneyFormatter.format(dt.defaultAmount), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Member Dialog
    if (showAddMemberDialog) {
        var name by remember { mutableStateOf("") }
        var num by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Tambah Anggota", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Lengkap *") }, singleLine = true)
                    OutlinedTextField(value = num, onValueChange = { num = it }, label = { Text("Nomor Anggota (Opsional)") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("No. HP (Opsional)") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showAddMemberDialog = false }) { Text("Batal") } },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateMember(name, num.takeIf { it.isNotBlank() }, phone.takeIf { it.isNotBlank() }, null)
                            showAddMemberDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Simpan") }
            }
        )
    }

    // Add Dues Type Dialog
    if (showAddDuesTypeDialog) {
        var name by remember { mutableStateOf("") }
        var amtStr by remember { mutableStateOf("10000") }
        var freq by remember { mutableStateOf(DuesFrequency.MONTHLY) }
        AlertDialog(
            onDismissRequest = { showAddDuesTypeDialog = false },
            title = { Text("Tambah Jenis Iuran", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Iuran *") }, placeholder = { Text("Iuran Kas Bulanan") }, singleLine = true)
                    OutlinedTextField(
                        value = amtStr,
                        onValueChange = { amtStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Nominal Default (Rp) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(DuesFrequency.WEEKLY, DuesFrequency.MONTHLY, DuesFrequency.YEARLY).forEach { f ->
                            FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.label, fontSize = 11.sp) })
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddDuesTypeDialog = false }) { Text("Batal") } },
            confirmButton = {
                Button(onClick = {
                    val parsed = MoneyParser.parsePositiveRupiah(amtStr)
                    if (name.isNotBlank() && parsed is DomainResult.Success) {
                        onCreateDuesType(name, parsed.data, freq)
                        showAddDuesTypeDialog = false
                    }
                }) { Text("Simpan") }
            }
        )
    }

    // Generate Bills Dialog
    if (showGenerateDialog) {
        var selectedTypeId by remember { mutableStateOf(state.duesTypes.firstOrNull()?.id.orEmpty()) }
        var periodKey by remember { mutableStateOf(DateUtils.currentPeriodMonthKey()) }
        AlertDialog(
            onDismissRequest = { showGenerateDialog = false },
            title = { Text("Generate Tagihan Iuran", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.duesTypes.isEmpty()) {
                        Text("Buat jenis iuran terlebih dahulu di tab Jenis.")
                    } else {
                        Text("Pilih Jenis Iuran:", style = MaterialTheme.typography.labelMedium)
                        state.duesTypes.filter { it.isActive }.forEach { dt ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable { selectedTypeId = dt.id }
                            ) {
                                RadioButton(selected = selectedTypeId == dt.id, onClick = { selectedTypeId = dt.id })
                                Text("${dt.name} (${MoneyFormatter.format(dt.defaultAmount)})", fontSize = 13.sp)
                            }
                        }
                        OutlinedTextField(
                            value = periodKey,
                            onValueChange = { periodKey = it },
                            label = { Text("Kode Periode (contoh: 2026-12)") },
                            singleLine = true
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showGenerateDialog = false }) { Text("Batal") } },
            confirmButton = {
                Button(
                    onClick = {
                        if (selectedTypeId.isNotBlank() && periodKey.isNotBlank()) {
                            onGenerateBills(selectedTypeId, periodKey.trim(), null)
                            showGenerateDialog = false
                        }
                    },
                    enabled = selectedTypeId.isNotBlank() && periodKey.isNotBlank() && !state.isBusy
                ) { Text("Generate Tagihan") }
            }
        )
    }

    // Pay Bill Dialog (Lunas / Parsial)
    selectedBillForPay?.let { billItem ->
        var accId by remember { mutableStateOf(activeAccounts.firstOrNull()?.id.orEmpty()) }
        var partialAmtStr by remember { mutableStateOf(billItem.remainingAmount.toString()) }
        var payError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { selectedBillForPay = null },
            title = { Text("Bayar Iuran — ${billItem.memberName}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sisa tagihan: ${MoneyFormatter.format(billItem.remainingAmount)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Akun Kas Penerima:", style = MaterialTheme.typography.labelMedium)
                    activeAccounts.forEach { acc ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { accId = acc.id }
                        ) {
                            RadioButton(selected = accId == acc.id, onClick = { accId = acc.id })
                            Text(acc.name, fontSize = 13.sp)
                        }
                    }
                    OutlinedTextField(
                        value = partialAmtStr,
                        onValueChange = { partialAmtStr = it.filter { c -> c.isDigit() || c == '.' }; payError = null },
                        label = { Text("Nominal Pembayaran (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    if (payError != null) {
                        Text(payError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { selectedBillForPay = null }) { Text("Batal") } },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            when (val parsed = MoneyParser.parsePositiveRupiah(partialAmtStr)) {
                                is DomainResult.Success -> {
                                    if (parsed.data > billItem.remainingAmount) {
                                        payError = "Melebihi sisa tagihan."
                                    } else {
                                        onPayBill(billItem, accId, parsed.data)
                                        selectedBillForPay = null
                                    }
                                }
                                is DomainResult.Failure -> payError = parsed.error.message
                            }
                        },
                        enabled = !state.isBusy && accId.isNotBlank()
                    ) { Text("Bayar Sebagian") }
                    Button(
                        onClick = {
                            onPayBill(billItem, accId, null)
                            selectedBillForPay = null
                        },
                        enabled = !state.isBusy && accId.isNotBlank()
                    ) { Text("Lunas") }
                }
            }
        )
    }

    // Waive Bill Dialog
    selectedBillForWaive?.let { billItem ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { selectedBillForWaive = null },
            title = { Text("Bebaskan Tagihan (Waive)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tagihan ${billItem.memberName} periode ${billItem.bill.periodKey} akan dibebaskan dan dicatat di audit log.")
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Alasan Pembebasan *") })
                }
            },
            dismissButton = { TextButton(onClick = { selectedBillForWaive = null }) { Text("Batal") } },
            confirmButton = {
                Button(
                    onClick = {
                        onWaiveBill(billItem.bill.id, reason.trim())
                        selectedBillForWaive = null
                    },
                    enabled = reason.isNotBlank() && !state.isBusy
                ) { Text("Bebaskan") }
            }
        )
    }

    // Void Payment Dialog
    paymentIdToVoid?.let { pid ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { paymentIdToVoid = null },
            title = { Text("Batalkan Pembayaran Iuran", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transaksi kas masuk terkait akan di-void dan status tagihan akan dihitung ulang.")
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Alasan Pembatalan *") })
                }
            },
            dismissButton = { TextButton(onClick = { paymentIdToVoid = null }) { Text("Batal") } },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidPayment(pid, reason.trim())
                        paymentIdToVoid = null
                    },
                    enabled = reason.isNotBlank() && !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Konfirmasi Void") }
            }
        )
    }
}

@Composable
private fun EmptyHintCard(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

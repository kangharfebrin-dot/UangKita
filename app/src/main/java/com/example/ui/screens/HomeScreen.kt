package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.CashTransactionEntity
import com.example.domain.financial.MoneyFormatter
import com.example.domain.model.CashTransactionType
import com.example.domain.model.TransactionStatus
import com.example.ui.theme.*
import com.example.ui.viewmodel.KasUiState
import com.example.utils.DateUtils

enum class HomeDateFilter(val label: String) {
    ALL("Semua Tanggal"),
    TODAY("Hari Ini"),
    LAST_7_DAYS("7 Hari"),
    THIS_MONTH("Bulan Ini")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: KasUiState,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onNavigateToAddTransaction: (initialType: String, replacesTxId: String?) -> Unit,
    onNavigateToDues: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    onPostDraft: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onVoidTransaction: (txId: String, reason: String) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var statusFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var dateFilter by rememberSaveable { mutableStateOf(HomeDateFilter.ALL) }
    var selectedTxForDetail by remember { mutableStateOf<CashTransactionEntity?>(null) }
    var txToVoid by remember { mutableStateOf<CashTransactionEntity?>(null) }
    var voidReasonInput by remember { mutableStateOf("") }

    val accMap = remember(state.accounts) { state.accounts.associate { it.id to it.name } }
    val catMap = remember(state.categories) { state.categories.associate { it.id to it.name } }

    val filteredTransactions = remember(
        state.transactions, searchQuery, typeFilter, statusFilter, dateFilter, accMap, catMap
    ) {
        val today = DateUtils.todayIso()
        val sevenDaysAgo = DateUtils.daysAgoIso(7)
        val monthPrefix = today.substring(0, 7)
        val q = searchQuery.trim()

        state.transactions.filter { tx ->
            val matchesType = typeFilter == null || tx.type == typeFilter
            val matchesStatus = statusFilter == null || tx.status == statusFilter
            val matchesDate = when (dateFilter) {
                HomeDateFilter.ALL -> true
                HomeDateFilter.TODAY -> tx.transactionDate == today
                HomeDateFilter.LAST_7_DAYS -> tx.transactionDate >= sevenDaysAgo
                HomeDateFilter.THIS_MONTH -> tx.transactionDate.startsWith(monthPrefix)
            }
            val matchesSearch = if (q.isEmpty()) true else {
                val catName = tx.categoryId?.let { catMap[it] }.orEmpty()
                val accNames = state.ledgerByTxId[tx.id].orEmpty().mapNotNull { accMap[it.accountId] }.joinToString(" ")
                tx.description.contains(q, ignoreCase = true) ||
                    tx.code.contains(q, ignoreCase = true) ||
                    catName.contains(q, ignoreCase = true) ||
                    accNames.contains(q, ignoreCase = true) ||
                    (tx.counterparty?.contains(q, ignoreCase = true) == true) ||
                    tx.amount.toString().contains(q)
            }
            matchesType && matchesStatus && matchesDate && matchesSearch
        }
    }

    val gradientColors = if (isDark) {
        listOf(FluentGradientDark1, FluentGradientDark2, FluentGradientDark3)
    } else {
        listOf(FluentGradientLight1, FluentGradientLight2, FluentGradientLight3)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.organization?.name ?: "UangKita",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Bendahara: ${state.organization?.treasurerName ?: "-"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Ganti Tema",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigateToAddTransaction(CashTransactionType.INCOME.name, null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                modifier = Modifier.displayCutoutPadding()
            ) {
                Icon(Icons.Default.Add, contentDescription = "Catat Transaksi")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. UangKita 3-stop Gradient Balance Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(gradientColors))
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Kas Karang Taruna",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${state.accountsWithBalance.count { it.isActive }} Akun Aktif",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable { onNavigateToAccounts() }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        Text(
                            text = MoneyFormatter.format(state.totalOrganizationBalance),
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.ArrowDownward, null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(14.dp))
                                    Text("Kas Masuk", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                                }
                                Text(
                                    MoneyFormatter.format(state.cashFlowSummary.operationalIncome),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.ArrowUpward, null, tint = Color(0xFFFDA4AF), modifier = Modifier.size(14.dp))
                                    Text("Kas Keluar", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                                }
                                Text(
                                    MoneyFormatter.format(state.cashFlowSummary.operationalExpense),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            // 2. Quick Actions (Kas Masuk, Kas Keluar, Transfer, Iuran)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        label = "Kas Masuk",
                        icon = Icons.Default.ArrowDownward,
                        tint = if (isDark) IncomeColorDark else IncomeColorLight,
                        bg = if (isDark) IncomeBgDark else IncomeBgLight,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToAddTransaction(CashTransactionType.INCOME.name, null) }
                    )
                    QuickActionTile(
                        label = "Kas Keluar",
                        icon = Icons.Default.ArrowUpward,
                        tint = if (isDark) ExpenseColorDark else ExpenseColorLight,
                        bg = if (isDark) ExpenseBgDark else ExpenseBgLight,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToAddTransaction(CashTransactionType.EXPENSE.name, null) }
                    )
                    QuickActionTile(
                        label = "Transfer",
                        icon = Icons.Default.SwapHoriz,
                        tint = MaterialTheme.colorScheme.primary,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToAddTransaction(CashTransactionType.TRANSFER.name, null) }
                    )
                    QuickActionTile(
                        label = "Iuran",
                        icon = Icons.Default.Groups,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        bg = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToDues
                    )
                }
            }

            // 3. Saldo Per Akun Kas
            if (state.accountsWithBalance.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.accountsWithBalance.forEach { acc ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.widthIn(min = 150.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = acc.accountName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = MoneyFormatter.format(acc.balance),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!acc.isActive) {
                                        Text("Arsip", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Ringkasan Iuran Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToDues() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Ringkasan Iuran Anggota", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "Terkumpul ${MoneyFormatter.format(state.duesSummary.totalPaid)} dari ${MoneyFormatter.format(state.duesSummary.totalBilled)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${state.duesSummary.unpaidMemberCount} Menunggak",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (state.duesSummary.unpaidMemberCount > 0) {
                                    if (isDark) ExpenseColorDark else ExpenseColorLight
                                } else {
                                    if (isDark) IncomeColorDark else IncomeColorLight
                                }
                            )
                            Text(
                                "Sisa ${MoneyFormatter.format(state.duesSummary.totalRemaining)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 5. Search & Filter Bar (UangKita style)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari kode, keterangan, kategori, nominal...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Hapus Pencarian")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = typeFilter == null,
                            onClick = { typeFilter = null },
                            label = { Text("Semua") }
                        )
                        FilterChip(
                            selected = typeFilter == CashTransactionType.INCOME.name,
                            onClick = { typeFilter = CashTransactionType.INCOME.name },
                            label = { Text("Masuk") }
                        )
                        FilterChip(
                            selected = typeFilter == CashTransactionType.EXPENSE.name,
                            onClick = { typeFilter = CashTransactionType.EXPENSE.name },
                            label = { Text("Keluar") }
                        )
                        FilterChip(
                            selected = typeFilter == CashTransactionType.TRANSFER.name,
                            onClick = { typeFilter = CashTransactionType.TRANSFER.name },
                            label = { Text("Transfer") }
                        )
                        FilterChip(
                            selected = statusFilter == TransactionStatus.DRAFT.name,
                            onClick = {
                                statusFilter = if (statusFilter == TransactionStatus.DRAFT.name) null else TransactionStatus.DRAFT.name
                            },
                            label = { Text("Draft") }
                        )
                        FilterChip(
                            selected = dateFilter != HomeDateFilter.ALL,
                            onClick = {
                                val nextOrd = (dateFilter.ordinal + 1) % HomeDateFilter.entries.size
                                dateFilter = HomeDateFilter.entries[nextOrd]
                            },
                            label = { Text(dateFilter.label) }
                        )
                        if (typeFilter != null || statusFilter != null || dateFilter != HomeDateFilter.ALL || searchQuery.isNotEmpty()) {
                            AssistChip(
                                onClick = {
                                    typeFilter = null
                                    statusFilter = null
                                    dateFilter = HomeDateFilter.ALL
                                    searchQuery = ""
                                },
                                label = { Text("Reset") },
                                leadingIcon = { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }

            // 6. Transaction List
            if (filteredTransactions.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Receipt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text("Belum ada transaksi yang cocok", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Tekan tombol + atau aksi cepat di atas untuk mencatat kas masuk, kas keluar, atau transfer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredTransactions, key = { it.id }) { tx ->
                    val ledgers = state.ledgerByTxId[tx.id].orEmpty()
                    val accLabel = ledgers.mapNotNull { accMap[it.accountId] }.distinct().joinToString(" → ")
                    val catLabel = tx.categoryId?.let { catMap[it] } ?: CashTransactionType.valueOf(tx.type).label
                    TransactionRowCard(
                        tx = tx,
                        accountLabel = accLabel,
                        categoryLabel = catLabel,
                        isDark = isDark,
                        onClick = { selectedTxForDetail = tx }
                    )
                }
            }
        }
    }

    // Detail Transaction Dialog (Read-only + Valid Actions: Post/Delete Draft, Void/Replace Posted)
    selectedTxForDetail?.let { tx ->
        val txType = CashTransactionType.valueOf(tx.type)
        val txStatus = TransactionStatus.valueOf(tx.status)
        val ledgers = state.ledgerByTxId[tx.id].orEmpty()
        val accLabel = ledgers.mapNotNull { accMap[it.accountId] }.distinct().joinToString(" → ")
        val catLabel = tx.categoryId?.let { catMap[it] } ?: txType.label

        AlertDialog(
            onDismissRequest = { selectedTxForDetail = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Detail Transaksi", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { selectedTxForDetail = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailInfoRow("Kode", tx.code)
                    DetailInfoRow("Jenis", txType.label)
                    DetailInfoRow("Status", txStatus.label)
                    DetailInfoRow("Tanggal", DateUtils.formatFullDisplayDate(tx.transactionDate))
                    DetailInfoRow("Nominal", MoneyFormatter.format(tx.amount))
                    DetailInfoRow("Akun Kas", accLabel.ifEmpty { "-" })
                    DetailInfoRow("Kategori", catLabel)
                    if (!tx.counterparty.isNullOrBlank()) {
                        DetailInfoRow("Pihak Terkait", tx.counterparty)
                    }
                    DetailInfoRow("Keterangan", tx.description)
                    if (!tx.notes.isNullOrBlank()) {
                        DetailInfoRow("Catatan", tx.notes)
                    }
                    if (txStatus == TransactionStatus.VOIDED && !tx.voidReason.isNullOrBlank()) {
                        DetailInfoRow("Alasan Void", tx.voidReason)
                    }
                }
            },
            confirmButton = {
                when (txStatus) {
                    TransactionStatus.DRAFT -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onDeleteDraft(tx.id)
                                    selectedTxForDetail = null
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Hapus Draft")
                            }
                            Button(onClick = {
                                onPostDraft(tx.id)
                                selectedTxForDetail = null
                            }) {
                                Text("Posting")
                            }
                        }
                    }
                    TransactionStatus.POSTED -> {
                        if (txType != CashTransactionType.OPENING_BALANCE) {
                            OutlinedButton(
                                onClick = {
                                    txToVoid = tx
                                    voidReasonInput = ""
                                    selectedTxForDetail = null
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Batalkan (Void)")
                            }
                        }
                    }
                    TransactionStatus.VOIDED -> {
                        if (txType == CashTransactionType.INCOME || txType == CashTransactionType.EXPENSE) {
                            Button(onClick = {
                                val typeName = tx.type
                                val id = tx.id
                                selectedTxForDetail = null
                                onNavigateToAddTransaction(typeName, id)
                            }) {
                                Text("Buat Transaksi Pengganti")
                            }
                        }
                    }
                }
            }
        )
    }

    // Void Confirmation Dialog (Wajib Alasan)
    txToVoid?.let { tx ->
        AlertDialog(
            onDismissRequest = { txToVoid = null },
            title = { Text("Batalkan Transaksi (Void)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Transaksi ${tx.code} (${MoneyFormatter.format(tx.amount)}) akan ditandai VOIDED. Histori tetap tersimpan dan saldo kas akan dihitung ulang.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = voidReasonInput,
                        onValueChange = { voidReasonInput = it },
                        label = { Text("Alasan pembatalan *") },
                        placeholder = { Text("Contoh: Salah input nominal / duplikat") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { txToVoid = null }) { Text("Batal") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (voidReasonInput.isNotBlank()) {
                            onVoidTransaction(tx.id, voidReasonInput.trim())
                            txToVoid = null
                        }
                    },
                    enabled = voidReasonInput.isNotBlank() && !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Konfirmasi Void")
                }
            }
        )
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TransactionRowCard(
    tx: CashTransactionEntity,
    accountLabel: String,
    categoryLabel: String,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val txType = CashTransactionType.valueOf(tx.type)
    val txStatus = TransactionStatus.valueOf(tx.status)
    val (accent, bg, icon) = when (txType) {
        CashTransactionType.INCOME, CashTransactionType.OPENING_BALANCE -> Triple(
            if (isDark) IncomeColorDark else IncomeColorLight,
            if (isDark) IncomeBgDark else IncomeBgLight,
            Icons.Default.ArrowDownward
        )
        CashTransactionType.EXPENSE -> Triple(
            if (isDark) ExpenseColorDark else ExpenseColorLight,
            if (isDark) ExpenseBgDark else ExpenseBgLight,
            Icons.Default.ArrowUpward
        )
        CashTransactionType.TRANSFER -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            Icons.Default.SwapHoriz
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = txType.label, tint = accent, modifier = Modifier.size(20.dp))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.description,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$categoryLabel • $accountLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = DateUtils.formatDisplayDate(tx.transactionDate),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (txStatus != TransactionStatus.POSTED) {
                        Text(
                            text = txStatus.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (txStatus == TransactionStatus.VOIDED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            val prefix = when (txType) {
                CashTransactionType.INCOME, CashTransactionType.OPENING_BALANCE -> "+"
                CashTransactionType.EXPENSE -> "-"
                CashTransactionType.TRANSFER -> ""
            }
            Text(
                text = "$prefix${MoneyFormatter.format(tx.amount)}",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (txStatus == TransactionStatus.VOIDED) MaterialTheme.colorScheme.onSurfaceVariant else accent
            )
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

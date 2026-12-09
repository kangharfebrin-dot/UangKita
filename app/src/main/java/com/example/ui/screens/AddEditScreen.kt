package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.MoneyParser
import com.example.domain.model.CashTransactionType
import com.example.domain.model.CategoryDirection
import com.example.domain.model.DomainResult
import com.example.ui.theme.*
import com.example.ui.viewmodel.KasUiState
import com.example.utils.DateUtils
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditScreen(
    state: KasUiState,
    initialType: CashTransactionType = CashTransactionType.INCOME,
    replacesTransactionId: String? = null,
    isDark: Boolean,
    onNavigateBack: () -> Unit,
    onSaveIncomeOrExpense: (
        type: CashTransactionType,
        accountId: String,
        categoryId: String?,
        activityId: String?,
        dateIso: String,
        amount: Long,
        counterparty: String?,
        description: String,
        notes: String?,
        saveAsDraft: Boolean,
        replacesTxId: String?
    ) -> Unit,
    onSaveTransfer: (
        sourceAccountId: String,
        destinationAccountId: String,
        dateIso: String,
        amount: Long,
        description: String,
        notes: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val activeAccounts = remember(state.accounts) { state.accounts.filter { it.isActive } }

    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var amountStr by remember { mutableStateOf("") }
    var selectedAccountId by remember(activeAccounts) { mutableStateOf(activeAccounts.firstOrNull()?.id.orEmpty()) }
    var destinationAccountId by remember(activeAccounts) {
        mutableStateOf(activeAccounts.getOrNull(1)?.id ?: activeAccounts.firstOrNull()?.id.orEmpty())
    }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedActivityId by remember { mutableStateOf<String?>(null) }
    var dateIso by remember { mutableStateOf(DateUtils.todayIso()) }
    var description by remember { mutableStateOf("") }
    var counterparty by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val availableCategories = remember(state.categories, selectedType) {
        val dir = if (selectedType == CashTransactionType.INCOME) CategoryDirection.INCOME.name else CategoryDirection.EXPENSE.name
        state.categories.filter { it.isActive && it.direction == dir }
    }

    LaunchedEffect(availableCategories) {
        if (selectedCategoryId == null || availableCategories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = availableCategories.firstOrNull()?.id
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (replacesTransactionId != null) "Transaksi Pengganti" else "Catat Transaksi Kas",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Fluent 3-Way Type Switcher (UangKita style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TypeSwitchTab(
                    label = "Kas Masuk",
                    icon = Icons.Default.ArrowDownward,
                    selected = selectedType == CashTransactionType.INCOME,
                    activeBg = if (isDark) IncomeBgDark else IncomeBgLight,
                    activeTint = if (isDark) IncomeColorDark else IncomeColorLight,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = CashTransactionType.INCOME; validationError = null }
                )
                TypeSwitchTab(
                    label = "Kas Keluar",
                    icon = Icons.Default.ArrowUpward,
                    selected = selectedType == CashTransactionType.EXPENSE,
                    activeBg = if (isDark) ExpenseBgDark else ExpenseBgLight,
                    activeTint = if (isDark) ExpenseColorDark else ExpenseColorLight,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = CashTransactionType.EXPENSE; validationError = null }
                )
                if (replacesTransactionId == null) {
                    TypeSwitchTab(
                        label = "Transfer",
                        icon = Icons.Default.SwapHoriz,
                        selected = selectedType == CashTransactionType.TRANSFER,
                        activeBg = MaterialTheme.colorScheme.primaryContainer,
                        activeTint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedType = CashTransactionType.TRANSFER; validationError = null }
                    )
                }
            }

            // Nominal Input
            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' }; validationError = null },
                label = { Text("Nominal (Rp) *") },
                prefix = { Text("Rp ", fontWeight = FontWeight.Bold) },
                trailingIcon = {
                    if (amountStr.isNotEmpty()) {
                        IconButton(onClick = { amountStr = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Hapus")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            // Account Selector(s)
            var showSourceMenu by remember { mutableStateOf(false) }
            val sourceAccName = activeAccounts.firstOrNull { it.id == selectedAccountId }?.name ?: "Pilih Akun Kas"
            val sourceBal = state.accountsWithBalance.firstOrNull { it.accountId == selectedAccountId }?.balance ?: 0L

            ExposedDropdownMenuBox(
                expanded = showSourceMenu,
                onExpandedChange = { showSourceMenu = it }
            ) {
                OutlinedTextField(
                    value = "$sourceAccName (${MoneyFormatter.format(sourceBal)})",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(if (selectedType == CashTransactionType.TRANSFER) "Akun Asal *" else "Akun Kas *") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showSourceMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(14.dp)
                )
                ExposedDropdownMenu(expanded = showSourceMenu, onDismissRequest = { showSourceMenu = false }) {
                    activeAccounts.forEach { acc ->
                        val b = state.accountsWithBalance.firstOrNull { it.accountId == acc.id }?.balance ?: 0L
                        DropdownMenuItem(
                            text = { Text("${acc.name} — ${MoneyFormatter.format(b)}") },
                            onClick = { selectedAccountId = acc.id; showSourceMenu = false }
                        )
                    }
                }
            }

            if (selectedType == CashTransactionType.TRANSFER) {
                var showDestMenu by remember { mutableStateOf(false) }
                val destAccName = activeAccounts.firstOrNull { it.id == destinationAccountId }?.name ?: "Pilih Akun Tujuan"
                ExposedDropdownMenuBox(
                    expanded = showDestMenu,
                    onExpandedChange = { showDestMenu = it }
                ) {
                    OutlinedTextField(
                        value = destAccName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Akun Tujuan *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showDestMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    ExposedDropdownMenu(expanded = showDestMenu, onDismissRequest = { showDestMenu = false }) {
                        activeAccounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.name) },
                                onClick = { destinationAccountId = acc.id; showDestMenu = false }
                            )
                        }
                    }
                }
            } else {
                // Category Selector
                var showCatMenu by remember { mutableStateOf(false) }
                val catName = availableCategories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Pilih Kategori"
                ExposedDropdownMenuBox(
                    expanded = showCatMenu,
                    onExpandedChange = { showCatMenu = it }
                ) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Kategori *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showCatMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    ExposedDropdownMenu(expanded = showCatMenu, onDismissRequest = { showCatMenu = false }) {
                        availableCategories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = { selectedCategoryId = cat.id; showCatMenu = false }
                            )
                        }
                    }
                }

                // Optional Activity (RAB) Selector
                if (state.activities.isNotEmpty()) {
                    var showActMenu by remember { mutableStateOf(false) }
                    val actName = state.activities.firstOrNull { it.activity.id == selectedActivityId }?.activity?.name ?: "Tidak terkait kegiatan"
                    ExposedDropdownMenuBox(
                        expanded = showActMenu,
                        onExpandedChange = { showActMenu = it }
                    ) {
                        OutlinedTextField(
                            value = actName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Kegiatan / RAB (Opsional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showActMenu) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(),
                            shape = RoundedCornerShape(14.dp)
                        )
                        ExposedDropdownMenu(expanded = showActMenu, onDismissRequest = { showActMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Tidak terkait kegiatan") },
                                onClick = { selectedActivityId = null; showActMenu = false }
                            )
                            state.activities.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text("${item.activity.name} (Sisa RAB: ${MoneyFormatter.format(item.summary.remainingBudget)})") },
                                    onClick = { selectedActivityId = item.activity.id; showActMenu = false }
                                )
                            }
                        }
                    }
                }
            }

            // Date Picker
            OutlinedTextField(
                value = "${DateUtils.formatFullDisplayDate(dateIso)} ($dateIso)",
                onValueChange = {},
                readOnly = true,
                label = { Text("Tanggal Transaksi *") },
                trailingIcon = {
                    IconButton(onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = DateUtils.isoDateToMillis(dateIso) }
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> dateIso = String.format("%04d-%02d-%02d", y, m + 1, d) },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    }) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Pilih Tanggal")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Keterangan") },
                placeholder = { Text("Contoh: Pembelian konsumsi kerja bakti") },
                trailingIcon = {
                    if (description.isNotEmpty()) {
                        IconButton(onClick = { description = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Hapus")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            if (selectedType != CashTransactionType.TRANSFER) {
                OutlinedTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it },
                    label = { Text(if (selectedType == CashTransactionType.INCOME) "Sumber / Donatur (Opsional)" else "Penerima / Toko (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Catatan Tambahan (Opsional)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            if (validationError != null) {
                Text(validationError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            fun validateAndSubmit(asDraft: Boolean) {
                val parsed = MoneyParser.parsePositiveRupiah(amountStr)
                if (parsed is DomainResult.Failure) {
                    validationError = parsed.error.message
                    return
                }
                val amount = (parsed as DomainResult.Success).data
                if (selectedAccountId.isBlank()) {
                    validationError = "Pilih akun kas terlebih dahulu."
                    return
                }
                if (selectedType == CashTransactionType.TRANSFER) {
                    if (destinationAccountId.isBlank() || destinationAccountId == selectedAccountId) {
                        validationError = "Pilih akun tujuan yang berbeda dari akun asal."
                        return
                    }
                    onSaveTransfer(
                        selectedAccountId,
                        destinationAccountId,
                        dateIso,
                        amount,
                        description.ifBlank { "Transfer antar-akun kas" },
                        notes.takeIf { it.isNotBlank() }
                    )
                } else {
                    onSaveIncomeOrExpense(
                        selectedType,
                        selectedAccountId,
                        selectedCategoryId,
                        selectedActivityId,
                        dateIso,
                        amount,
                        counterparty.takeIf { it.isNotBlank() },
                        description.ifBlank { "-" },
                        notes.takeIf { it.isNotBlank() },
                        asDraft,
                        replacesTransactionId
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedType != CashTransactionType.TRANSFER) {
                    OutlinedButton(
                        onClick = { validateAndSubmit(asDraft = true) },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Simpan Draft")
                    }
                }
                Button(
                    onClick = { validateAndSubmit(asDraft = false) },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text("Simpan & Catat", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeSwitchTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeBg: Color,
    activeTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) activeBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeTint else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) activeTint else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

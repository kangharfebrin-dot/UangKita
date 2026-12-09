package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.domain.model.CashTransactionType
import com.example.ui.screens.AddEditScreen
import com.example.ui.screens.DuesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ManageScreen
import com.example.ui.screens.ManageSection
import com.example.ui.screens.OrganizationSetupScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.KasViewModel
import com.example.ui.viewmodel.KasViewModelFactory
import com.example.utils.DateUtils
import com.example.utils.ExportUtils

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedPreferences = getSharedPreferences("theme_prefs", MODE_PRIVATE)

        val currentNightMode = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        val systemDark = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val initialDarkTheme = sharedPreferences.getBoolean("is_dark_theme", systemDark)

        val initialBgColor = if (initialDarkTheme) android.graphics.Color.parseColor("#090D16") else android.graphics.Color.parseColor("#F8FAFC")
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(initialBgColor))

        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ) { initialDarkTheme },
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ) { initialDarkTheme }
        )

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            window.attributes.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        setContent {
            var isDarkTheme by remember {
                mutableStateOf(sharedPreferences.getBoolean("is_dark_theme", systemDark))
            }

            DisposableEffect(isDarkTheme) {
                val windowBgColor = if (isDarkTheme) android.graphics.Color.parseColor("#090D16") else android.graphics.Color.parseColor("#F8FAFC")
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowBgColor))
                enableEdgeToEdge(
                    statusBarStyle = androidx.activity.SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDarkTheme },
                    navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDarkTheme }
                )
                onDispose {}
            }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    UangKitaKasApp(
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = {
                            val newValue = !isDarkTheme
                            isDarkTheme = newValue
                            sharedPreferences.edit().putBoolean("is_dark_theme", newValue).apply()
                        }
                    )
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        window.decorView.requestApplyInsets()
    }
}

@Composable
fun UangKitaKasApp(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as MoneyTrackerApp
    val vm: KasViewModel = viewModel(factory = KasViewModelFactory(app.kasRepository, app.database))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val restoreFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            vm.inspectBackupFile(context, uri)
        }
    }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            vm.clearMessage()
        }
    }

    if (!state.isInitialized) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // 1. Setup Gate
    if (state.organization == null) {
        Box(modifier = Modifier.fillMaxSize()) {
            OrganizationSetupScreen(
                isDark = isDarkTheme,
                isBusy = state.isBusy,
                legacyTxCount = state.legacyTransactions.size,
                onSubmitSetup = { orgName, treasurer, accName, accType, openBal, cutOff, pin ->
                    vm.setupOrganization(orgName, treasurer, accName, accType, openBal, cutOff, pin)
                }
            )
            SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
        return
    }

    // 2. PIN Lock Gate
    if (!state.isPinUnlocked) {
        PinLockScreen(
            orgName = state.organization!!.name,
            isDark = isDarkTheme,
            onUnlock = { pin, cb -> vm.unlockWithPin(pin, cb) }
        )
        return
    }

    // 3. Main Navigation Shell (UangKita style + 4 clear tabs)
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf("home", "dues", "report", "manage", "manage_accounts")

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = currentRoute == "home",
                        onClick = { navController.navigate("home") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Beranda") },
                        label = { Text("Beranda") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "dues",
                        onClick = { navController.navigate("dues") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.Groups, contentDescription = "Iuran") },
                        label = { Text("Iuran") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "report",
                        onClick = { navController.navigate("report") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.Assessment, contentDescription = "Laporan") },
                        label = { Text("Laporan") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "manage" || currentRoute == "manage_accounts",
                        onClick = { navController.navigate("manage") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Kelola") },
                        label = { Text("Kelola") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable("home") {
                HomeScreen(
                    state = state,
                    isDark = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    onNavigateToAddTransaction = { initialType, replacesTxId ->
                        val rep = replacesTxId ?: "none"
                        navController.navigate("add_tx/$initialType/$rep")
                    },
                    onNavigateToDues = { navController.navigate("dues") { launchSingleTop = true } },
                    onNavigateToAccounts = { navController.navigate("manage_accounts") { launchSingleTop = true } },
                    onPostDraft = { vm.postDraftTransaction(it) },
                    onDeleteDraft = { vm.deleteDraftTransaction(it) },
                    onVoidTransaction = { id, reason -> vm.voidTransaction(id, reason) }
                )
            }

            composable(
                route = "add_tx/{type}/{replacesTxId}",
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType },
                    navArgument("replacesTxId") { type = NavType.StringType }
                )
            ) { entry ->
                val typeStr = entry.arguments?.getString("type") ?: CashTransactionType.INCOME.name
                val repStr = entry.arguments?.getString("replacesTxId")
                val initialType = runCatching { CashTransactionType.valueOf(typeStr) }.getOrDefault(CashTransactionType.INCOME)
                val replacesId = repStr?.takeIf { it != "none" && it.isNotBlank() }

                AddEditScreen(
                    state = state,
                    initialType = initialType,
                    replacesTransactionId = replacesId,
                    isDark = isDarkTheme,
                    onNavigateBack = { navController.popBackStack() },
                    onSaveIncomeOrExpense = { type, accId, catId, actId, dateIso, amount, cp, desc, notes, draft, repId ->
                        vm.recordIncomeOrExpense(
                            type, accId, catId, actId, dateIso, amount, cp, desc, notes, draft, repId
                        ) {
                            navController.popBackStack()
                        }
                    },
                    onSaveTransfer = { src, dst, dateIso, amount, desc, notes ->
                        vm.recordTransfer(src, dst, dateIso, amount, desc, notes) {
                            navController.popBackStack()
                        }
                    }
                )
            }

            composable("dues") {
                DuesScreen(
                    state = state,
                    isDark = isDarkTheme,
                    onCreateMember = { n, num, ph, addr -> vm.createMember(n, num, ph, addr) },
                    onSetMemberStatus = { id, st -> vm.setMemberStatus(id, st) },
                    onCreateDuesType = { n, amt, freq -> vm.createDuesType(n, amt, freq) },
                    onGenerateBills = { dtId, pKey, due -> vm.generateBills(dtId, pKey, due) },
                    onPayBill = { item, accId, amt -> vm.payDuesBill(item, accId, amt) },
                    onWaiveBill = { id, reason -> vm.waiveDuesBill(id, reason) },
                    onVoidPayment = { id, reason -> vm.voidDuesPayment(id, reason) }
                )
            }

            composable("report") {
                ReportScreen(
                    state = state,
                    isDark = isDarkTheme,
                    onSetMode = { vm.setReportMode(it) },
                    onPrevPeriod = { vm.prevReportPeriod() },
                    onNextPeriod = { vm.nextReportPeriod() },
                    onSelectAccountFilter = { vm.setReportAccountFilter(it) },
                    onExport = { fmt -> vm.exportCurrentReport(context, fmt) }
                )
            }

            composable("manage") {
                ManageScreen(
                    state = state,
                    initialSection = null,
                    onCreateAccount = { n, t -> vm.createAccount(n, t) },
                    onSetAccountActive = { id, act -> vm.setAccountActive(id, act) },
                    onCreateCategory = { n, d -> vm.createCategory(n, d) },
                    onSetCategoryActive = { id, act -> vm.setCategoryActive(id, act) },
                    onCreateActivity = { n, desc, loc, pic -> vm.createActivity(n, desc, loc, pic) },
                    onUpdateActivityStatus = { id, st -> vm.updateActivityStatus(id, st) },
                    onAddBudgetItem = { actId, n, amt -> vm.addBudgetItem(actId, n, amt) },
                    onDeleteBudgetItem = { vm.deleteBudgetItem(it) },
                    onRecordCashCount = { accId, dt, phys, rsn, adj -> vm.recordCashCount(accId, dt, phys, rsn, adj) },
                    onClosePeriod = { pk, s, e -> vm.closePeriod(pk, s, e) },
                    onReopenPeriod = { pid, rsn -> vm.reopenPeriod(pid, rsn) },
                    onExportBackup = { vm.exportFullBackup(context) },
                    onPickRestoreFile = { restoreFilePicker.launch("application/json") },
                    onImportLegacyBook = { bid, accId -> vm.importLegacyBook(bid, accId) },
                    onUpdateProfile = { n, tr, rg, ad, ct -> vm.updateOrganizationProfile(n, tr, rg, ad, ct) },
                    onUpdatePin = { vm.updatePin(it) }
                )
            }

            composable("manage_accounts") {
                ManageScreen(
                    state = state,
                    initialSection = ManageSection.ACCOUNTS,
                    onCreateAccount = { n, t -> vm.createAccount(n, t) },
                    onSetAccountActive = { id, act -> vm.setAccountActive(id, act) },
                    onCreateCategory = { n, d -> vm.createCategory(n, d) },
                    onSetCategoryActive = { id, act -> vm.setCategoryActive(id, act) },
                    onCreateActivity = { n, desc, loc, pic -> vm.createActivity(n, desc, loc, pic) },
                    onUpdateActivityStatus = { id, st -> vm.updateActivityStatus(id, st) },
                    onAddBudgetItem = { actId, n, amt -> vm.addBudgetItem(actId, n, amt) },
                    onDeleteBudgetItem = { vm.deleteBudgetItem(it) },
                    onRecordCashCount = { accId, dt, phys, rsn, adj -> vm.recordCashCount(accId, dt, phys, rsn, adj) },
                    onClosePeriod = { pk, s, e -> vm.closePeriod(pk, s, e) },
                    onReopenPeriod = { pid, rsn -> vm.reopenPeriod(pid, rsn) },
                    onExportBackup = { vm.exportFullBackup(context) },
                    onPickRestoreFile = { restoreFilePicker.launch("application/json") },
                    onImportLegacyBook = { bid, accId -> vm.importLegacyBook(bid, accId) },
                    onUpdateProfile = { n, tr, rg, ad, ct -> vm.updateOrganizationProfile(n, tr, rg, ad, ct) },
                    onUpdatePin = { vm.updatePin(it) }
                )
            }
        }
    }

    // Kuitansi Iuran Dialog
    state.activeReceiptText?.let { receipt ->
        AlertDialog(
            onDismissRequest = { vm.clearReceipt() },
            title = { Text("Kuitansi Pembayaran Iuran", fontWeight = FontWeight.Bold) },
            text = {
                Text(receipt, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            },
            dismissButton = {
                TextButton(onClick = { vm.clearReceipt() }) { Text("Tutup") }
            },
            confirmButton = {
                Button(onClick = { ExportUtils.shareReceiptText(context, receipt) }) {
                    Text("Bagikan Kuitansi")
                }
            }
        )
    }

    // Restore Backup Preview & Confirmation Dialog
    state.pendingBackupPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { vm.clearBackupPreview() },
            title = { Text("Konfirmasi Restore Backup", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("File backup valid (v${preview.formatVersion}, SHA-256 cocok).", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("Organisasi: ${preview.organizationName}")
                    Text("Bendahara: ${preview.treasurerName}")
                    Text("Tanggal Export: ${DateUtils.formatTimestamp(preview.exportedAt)}")
                    Text("Isi: ${preview.accountCount} akun, ${preview.transactionCount} transaksi, ${preview.memberCount} anggota, ${preview.billCount} tagihan, ${preview.activityCount} kegiatan.")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "PERINGATAN: Data kas organisasi saat ini akan digantikan setelah staging validasi lolos.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.clearBackupPreview() }) { Text("Batal") }
            },
            confirmButton = {
                Button(
                    onClick = { vm.confirmRestoreBackup(context) },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Ya, Restore Sekarang")
                }
            }
        )
    }
}

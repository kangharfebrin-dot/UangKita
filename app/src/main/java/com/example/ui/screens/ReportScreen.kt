package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.financial.CategoryReportRow
import com.example.domain.financial.MoneyFormatter
import com.example.ui.theme.*
import com.example.ui.viewmodel.KasReportMode
import com.example.ui.viewmodel.KasUiState
import com.example.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    state: KasUiState,
    isDark: Boolean,
    onSetMode: (KasReportMode) -> Unit,
    onPrevPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectAccountFilter: (String?) -> Unit,
    onExport: (format: String) -> Unit
) {
    val rf = state.reportFilter
    val report = state.periodReport
    val periodTitle = if (rf.mode == KasReportMode.MONTHLY) {
        DateUtils.monthDisplayName(rf.year, rf.monthIndex)
    } else {
        "Tahun ${rf.year}"
    }

    val incomeColor = if (isDark) IncomeColorDark else IncomeColorLight
    val expenseColor = if (isDark) ExpenseColorDark else ExpenseColorLight

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (rf.mode == KasReportMode.MONTHLY) "Laporan Kas Bulanan" else "Laporan Kas Tahunan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                actions = {
                    IconButton(onClick = { onExport("XLSX") }) {
                        Icon(Icons.Default.GridOn, contentDescription = "Ekspor Excel (.xlsx)")
                    }
                    IconButton(onClick = { onExport("CSV") }) {
                        Icon(Icons.Default.TableChart, contentDescription = "Ekspor CSV")
                    }
                    IconButton(onClick = { onExport("PDF") }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Ekspor PDF")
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
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode Switcher (Bulanan vs Tahunan)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReportModeChip("Bulanan", rf.mode == KasReportMode.MONTHLY, Modifier.weight(1f)) {
                    onSetMode(KasReportMode.MONTHLY)
                }
                ReportModeChip("Tahunan", rf.mode == KasReportMode.YEARLY, Modifier.weight(1f)) {
                    onSetMode(KasReportMode.YEARLY)
                }
            }

            // Period Navigator
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrevPeriod) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Sebelumnya")
                    }
                    Text(periodTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    IconButton(onClick = onNextPeriod) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Berikutnya")
                    }
                }
            }

            // Account Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = rf.accountFilterId == null,
                    onClick = { onSelectAccountFilter(null) },
                    label = { Text("Semua Akun") }
                )
                state.accounts.forEach { acc ->
                    FilterChip(
                        selected = rf.accountFilterId == acc.id,
                        onClick = { onSelectAccountFilter(acc.id) },
                        label = { Text(acc.name) }
                    )
                }
            }

            if (report != null) {
                // Summary Financial Card
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ringkasan Periode", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        SummaryLine("Saldo Awal Periode", MoneyFormatter.format(report.openingBalance), MaterialTheme.colorScheme.onSurface)
                        SummaryLine("Kas Masuk Operasional", MoneyFormatter.format(report.cashFlow.operationalIncome), incomeColor)
                        SummaryLine("Kas Keluar Operasional", MoneyFormatter.format(report.cashFlow.operationalExpense), expenseColor)
                        SummaryLine(
                            "Arus Kas Bersih",
                            MoneyFormatter.formatSigned(report.cashFlow.netOperationalCashFlow),
                            if (report.cashFlow.netOperationalCashFlow >= 0L) incomeColor else expenseColor
                        )
                        if (report.cashFlow.transferVolume > 0L) {
                            SummaryLine("Transfer Antar-Akun (Netral)", MoneyFormatter.format(report.cashFlow.transferVolume), MaterialTheme.colorScheme.primary)
                        }
                        if (report.cashFlow.adjustmentIn > 0L || report.cashFlow.adjustmentOut > 0L) {
                            SummaryLine(
                                "Penyesuaian Opname",
                                "+${MoneyFormatter.format(report.cashFlow.adjustmentIn)} / -${MoneyFormatter.format(report.cashFlow.adjustmentOut)}",
                                MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider()
                        SummaryLine("Saldo Akhir Periode", MoneyFormatter.format(report.closingBalance), MaterialTheme.colorScheme.primary, bold = true)
                    }
                }

                // Visual Bar Chart (UangKita Canvas style)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            if (rf.mode == KasReportMode.MONTHLY) "Grafik Pemasukan vs Pengeluaran" else "Grafik 12 Bulan (${rf.year})",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (rf.mode == KasReportMode.MONTHLY) {
                            val maxVal = maxOf(report.cashFlow.operationalIncome, report.cashFlow.operationalExpense, 1L)
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                            ) {
                                val barW = size.width * 0.24f
                                val incH = (report.cashFlow.operationalIncome.toFloat() / maxVal.toFloat()) * (size.height - 16f)
                                val expH = (report.cashFlow.operationalExpense.toFloat() / maxVal.toFloat()) * (size.height - 16f)
                                drawRect(
                                    color = incomeColor,
                                    topLeft = Offset(size.width * 0.18f, size.height - incH),
                                    size = Size(barW, incH)
                                )
                                drawRect(
                                    color = expenseColor,
                                    topLeft = Offset(size.width * 0.58f, size.height - expH),
                                    size = Size(barW, expH)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                Text("Masuk: ${MoneyFormatter.format(report.cashFlow.operationalIncome)}", fontSize = 12.sp, color = incomeColor, fontWeight = FontWeight.SemiBold)
                                Text("Keluar: ${MoneyFormatter.format(report.cashFlow.operationalExpense)}", fontSize = 12.sp, color = expenseColor, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            val maxVal = report.monthlyBars.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                            ) {
                                val groupW = size.width / 12f
                                val barW = (groupW * 0.36f).coerceAtLeast(4f)
                                report.monthlyBars.forEachIndexed { idx, b ->
                                    val x = idx * groupW
                                    val incH = (b.income.toFloat() / maxVal.toFloat()) * (size.height - 12f)
                                    val expH = (b.expense.toFloat() / maxVal.toFloat()) * (size.height - 12f)
                                    drawRect(incomeColor, Offset(x + 2f, size.height - incH), Size(barW, incH))
                                    drawRect(expenseColor, Offset(x + barW + 4f, size.height - expH), Size(barW, expH))
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des").forEach {
                                    Text(it, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // Category Breakdowns
                CategoryBreakdownCard("Analisis Kategori Kas Masuk", report.incomeByCategory, incomeColor)
                CategoryBreakdownCard("Analisis Kategori Kas Keluar", report.expenseByCategory, expenseColor)
            }
        }
    }
}

@Composable
private fun ReportModeChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun CategoryBreakdownCard(title: String, rows: List<CategoryReportRow>, barColor: Color) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            if (rows.isEmpty()) {
                Text("Belum ada data pada periode ini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                rows.forEach { r ->
                    val pctText = "${r.percentagePermille / 10}.${r.percentagePermille % 10}%"
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${r.categoryName} (${r.transactionCount}x)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("${MoneyFormatter.format(r.totalAmount)} ($pctText)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(
                            progress = { (r.percentagePermille / 1000f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = barColor
                        )
                    }
                }
            }
        }
    }
}

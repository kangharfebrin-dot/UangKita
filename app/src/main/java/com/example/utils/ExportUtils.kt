package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.entity.CashTransactionEntity
import com.example.domain.financial.MoneyFormatter
import com.example.domain.financial.PeriodFinancialReport
import com.example.domain.model.CashTransactionType
import com.example.domain.model.TransactionStatus
import org.dhatim.fastexcel.Workbook
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportTransactionRow(
    val code: String,
    val date: String,
    val type: CashTransactionType,
    val status: TransactionStatus,
    val accountLabel: String,
    val categoryName: String,
    val description: String,
    val counterparty: String?,
    val amount: Long
)

/**
 * Ekspor Laporan Kas Karang Taruna (PDF, Excel XLSX, dan CSV formula-safe).
 * Seluruh angka menggunakan PeriodFinancialReport dari domain FinancialReportCalculator (Long).
 */
object ExportUtils {

    /**
     * Mencegah CSV formula injection (Master Spec §16.5).
     */
    fun escapeCsvCell(raw: String): String {
        val safe = if (raw.isNotEmpty() && (raw.startsWith("=") || raw.startsWith("+") || raw.startsWith("-") || raw.startsWith("@"))) {
            "'$raw"
        } else {
            raw
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildCsvContent(
        orgName: String,
        treasurerName: String,
        periodTitle: String,
        report: PeriodFinancialReport,
        rows: List<ExportTransactionRow>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Organisasi,${escapeCsvCell(orgName)}")
        sb.appendLine("Bendahara,${escapeCsvCell(treasurerName)}")
        sb.appendLine("Periode,${escapeCsvCell(periodTitle)}")
        sb.appendLine("Saldo Awal,${report.openingBalance}")
        sb.appendLine("Kas Masuk Operasional,${report.cashFlow.operationalIncome}")
        sb.appendLine("Kas Keluar Operasional,${report.cashFlow.operationalExpense}")
        sb.appendLine("Arus Kas Bersih,${report.cashFlow.netOperationalCashFlow}")
        sb.appendLine("Transfer Antar-Akun (Netral),${report.cashFlow.transferVolume}")
        sb.appendLine("Saldo Akhir,${report.closingBalance}")
        sb.appendLine()
        sb.appendLine("Kode,Tanggal,Jenis,Status,Akun Kas,Kategori,Keterangan,Pihak Terkait,Nominal")
        for (r in rows) {
            sb.append(escapeCsvCell(r.code)).append(',')
            sb.append(escapeCsvCell(r.date)).append(',')
            sb.append(escapeCsvCell(r.type.label)).append(',')
            sb.append(escapeCsvCell(r.status.label)).append(',')
            sb.append(escapeCsvCell(r.accountLabel)).append(',')
            sb.append(escapeCsvCell(r.categoryName)).append(',')
            sb.append(escapeCsvCell(r.description)).append(',')
            sb.append(escapeCsvCell(r.counterparty ?: "-")).append(',')
            sb.appendLine(r.amount)
        }
        return sb.toString()
    }

    fun exportToCsv(
        context: Context,
        orgName: String,
        treasurerName: String,
        periodTitle: String,
        report: PeriodFinancialReport,
        rows: List<ExportTransactionRow>
    ) {
        try {
            val fileName = buildFileName("laporan_kas", periodTitle, "csv")
            val file = File(context.cacheDir, fileName)
            val csv = buildCsvContent(orgName, treasurerName, periodTitle, report, rows)
            FileOutputStream(file).use { fos ->
                // UTF-8 BOM for clean Excel opening
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                fos.write(csv.toByteArray(Charsets.UTF_8))
            }
            shareFile(context, file, "text/csv", "Bagikan Laporan CSV")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun exportToXlsx(
        context: Context,
        orgName: String,
        treasurerName: String,
        periodTitle: String,
        report: PeriodFinancialReport,
        rows: List<ExportTransactionRow>
    ) {
        try {
            val fileName = buildFileName("laporan_kas", periodTitle, "xlsx")
            val file = File(context.cacheDir, fileName)
            FileOutputStream(file).use { fos ->
                val workbook = Workbook(fos, "UangKita", "2.0")

                // Sheet 1: Ringkasan
                val summarySheet = workbook.newWorksheet("Ringkasan")
                summarySheet.width(0, 28.0)
                summarySheet.width(1, 26.0)
                summarySheet.value(0, 0, "LAPORAN KAS KARANG TARUNA")
                summarySheet.style(0, 0).bold().set()
                summarySheet.value(1, 0, "Organisasi"); summarySheet.value(1, 1, orgName)
                summarySheet.value(2, 0, "Bendahara"); summarySheet.value(2, 1, treasurerName)
                summarySheet.value(3, 0, "Periode"); summarySheet.value(3, 1, periodTitle)
                summarySheet.value(5, 0, "Saldo Awal Periode"); summarySheet.value(5, 1, report.openingBalance)
                summarySheet.value(6, 0, "Total Kas Masuk Operasional"); summarySheet.value(6, 1, report.cashFlow.operationalIncome)
                summarySheet.value(7, 0, "Total Kas Keluar Operasional"); summarySheet.value(7, 1, report.cashFlow.operationalExpense)
                summarySheet.value(8, 0, "Arus Kas Bersih"); summarySheet.value(8, 1, report.cashFlow.netOperationalCashFlow)
                summarySheet.value(9, 0, "Transfer Antar-Akun (Netral)"); summarySheet.value(9, 1, report.cashFlow.transferVolume)
                summarySheet.value(10, 0, "Saldo Akhir Periode"); summarySheet.value(10, 1, report.closingBalance)
                for (r in 5..10) {
                    summarySheet.style(r, 1).format("#,##0").set()
                }

                // Sheet 2: Transaksi
                val txSheet = workbook.newWorksheet("Transaksi")
                val headers = listOf("Kode", "Tanggal", "Jenis", "Status", "Akun Kas", "Kategori", "Keterangan", "Pihak Terkait", "Nominal (Rp)")
                headers.forEachIndexed { idx, h ->
                    txSheet.value(0, idx, h)
                    txSheet.style(0, idx).bold().fillColor("4F46E5").fontColor("FFFFFF").set()
                    txSheet.width(idx, if (idx == 6) 32.0 else 18.0)
                }
                rows.forEachIndexed { i, row ->
                    val r = i + 1
                    txSheet.value(r, 0, row.code)
                    txSheet.value(r, 1, row.date)
                    txSheet.value(r, 2, row.type.label)
                    txSheet.value(r, 3, row.status.label)
                    txSheet.value(r, 4, row.accountLabel)
                    txSheet.value(r, 5, row.categoryName)
                    txSheet.value(r, 6, row.description)
                    txSheet.value(r, 7, row.counterparty ?: "-")
                    txSheet.value(r, 8, row.amount)
                    txSheet.style(r, 8).format("#,##0").set()
                }

                // Sheet 3: Rekap Kategori
                val catSheet = workbook.newWorksheet("Rekap Kategori")
                catSheet.value(0, 0, "Arah"); catSheet.value(0, 1, "Kategori"); catSheet.value(0, 2, "Jumlah Tx"); catSheet.value(0, 3, "Total (Rp)")
                for (c in 0..3) catSheet.style(0, c).bold().set()
                var rowIdx = 1
                for (inc in report.incomeByCategory) {
                    catSheet.value(rowIdx, 0, "Kas Masuk")
                    catSheet.value(rowIdx, 1, inc.categoryName)
                    catSheet.value(rowIdx, 2, inc.transactionCount)
                    catSheet.value(rowIdx, 3, inc.totalAmount)
                    catSheet.style(rowIdx, 3).format("#,##0").set()
                    rowIdx++
                }
                for (exp in report.expenseByCategory) {
                    catSheet.value(rowIdx, 0, "Kas Keluar")
                    catSheet.value(rowIdx, 1, exp.categoryName)
                    catSheet.value(rowIdx, 2, exp.transactionCount)
                    catSheet.value(rowIdx, 3, exp.totalAmount)
                    catSheet.style(rowIdx, 3).format("#,##0").set()
                    rowIdx++
                }

                workbook.finish()
            }
            shareFile(context, file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Bagikan Laporan Excel (.xlsx)")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun exportToPdf(
        context: Context,
        orgName: String,
        treasurerName: String,
        periodTitle: String,
        report: PeriodFinancialReport,
        rows: List<ExportTransactionRow>
    ) {
        try {
            val pdf = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            var pageNum = 1

            fun startPage(): Pair<PdfDocument.Page, Canvas> {
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = pdf.startPage(info)
                return page to page.canvas
            }

            var (page, canvas) = startPage()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            // Header Banner (UangKita Indigo Accent)
            paint.color = Color.parseColor("#4F46E5")
            canvas.drawRoundRect(RectF(36f, 30f, 559f, 118f), 12f, 12f, paint)

            paint.color = Color.WHITE
            paint.isFakeBoldText = true
            paint.textSize = 15f
            canvas.drawText("LAPORAN KAS — $orgName", 52f, 58f, paint)

            paint.isFakeBoldText = false
            paint.textSize = 10f
            paint.color = Color.parseColor("#E0E7FF")
            canvas.drawText("Periode: $periodTitle  |  Bendahara: $treasurerName", 52f, 78f, paint)
            val printedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID")).format(Date())
            canvas.drawText("Aplikasi UangKita — Kas Karang Taruna  |  Dicetak: $printedAt", 52f, 98f, paint)

            var y = 142f

            // Summary Box
            paint.color = Color.parseColor("#F1F5F9")
            canvas.drawRoundRect(RectF(36f, y, 559f, y + 92f), 8f, 8f, paint)
            paint.color = Color.parseColor("#0F172A")
            paint.textSize = 10f
            paint.isFakeBoldText = true
            canvas.drawText("Ringkasan Keuangan", 48f, y + 20f, paint)
            paint.isFakeBoldText = false
            canvas.drawText("Saldo Awal: ${MoneyFormatter.format(report.openingBalance)}", 48f, y + 40f, paint)
            canvas.drawText("Kas Masuk Operasional: ${MoneyFormatter.format(report.cashFlow.operationalIncome)}", 48f, y + 58f, paint)
            canvas.drawText("Kas Keluar Operasional: ${MoneyFormatter.format(report.cashFlow.operationalExpense)}", 48f, y + 76f, paint)
            canvas.drawText("Arus Kas Bersih: ${MoneyFormatter.formatSigned(report.cashFlow.netOperationalCashFlow)}", 310f, y + 40f, paint)
            canvas.drawText("Transfer (Netral): ${MoneyFormatter.format(report.cashFlow.transferVolume)}", 310f, y + 58f, paint)
            paint.isFakeBoldText = true
            canvas.drawText("Saldo Akhir: ${MoneyFormatter.format(report.closingBalance)}", 310f, y + 76f, paint)

            y += 116f

            // Table Header
            fun drawTableHeader(c: Canvas, topY: Float): Float {
                paint.color = Color.parseColor("#1E293B")
                c.drawRect(36f, topY, 559f, topY + 22f, paint)
                paint.color = Color.WHITE
                paint.textSize = 9f
                paint.isFakeBoldText = true
                c.drawText("Tanggal", 42f, topY + 14f, paint)
                c.drawText("Jenis", 108f, topY + 14f, paint)
                c.drawText("Kategori / Akun", 185f, topY + 14f, paint)
                c.drawText("Keterangan", 300f, topY + 14f, paint)
                c.drawText("Nominal", 482f, topY + 14f, paint)
                return topY + 26f
            }

            fun drawFooter(c: Canvas, pNum: Int) {
                paint.color = Color.parseColor("#64748B")
                paint.textSize = 8f
                paint.isFakeBoldText = false
                c.drawText("Laporan dibuat oleh Aplikasi UangKita — $orgName", 36f, 816f, paint)
                c.drawText("Halaman $pNum", 510f, 816f, paint)
            }

            y = drawTableHeader(canvas, y)
            paint.isFakeBoldText = false
            paint.textSize = 8.5f

            for (row in rows) {
                if (y > 780f) {
                    drawFooter(canvas, pageNum)
                    pdf.finishPage(page)
                    pageNum++
                    val next = startPage()
                    page = next.first
                    canvas = next.second
                    y = drawTableHeader(canvas, 40f)
                    paint.isFakeBoldText = false
                    paint.textSize = 8.5f
                }

                paint.color = Color.parseColor("#0F172A")
                canvas.drawText(row.date, 42f, y + 12f, paint)
                canvas.drawText(row.type.label.take(12), 108f, y + 12f, paint)
                canvas.drawText("${row.categoryName} (${row.accountLabel})".take(22), 185f, y + 12f, paint)
                canvas.drawText(row.description.take(30), 300f, y + 12f, paint)
                paint.color = when (row.type) {
                    CashTransactionType.INCOME, CashTransactionType.OPENING_BALANCE -> Color.parseColor("#059669")
                    CashTransactionType.EXPENSE -> Color.parseColor("#E11D48")
                    CashTransactionType.TRANSFER -> Color.parseColor("#4F46E5")
                }
                canvas.drawText(MoneyFormatter.format(row.amount), 475f, y + 12f, paint)

                paint.color = Color.parseColor("#E2E8F0")
                canvas.drawLine(36f, y + 18f, 559f, y + 18f, paint)
                y += 20f
            }

            drawFooter(canvas, pageNum)
            pdf.finishPage(page)

            val fileName = buildFileName("laporan_kas", periodTitle, "pdf")
            val file = File(context.cacheDir, fileName)
            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()

            shareFile(context, file, "application/pdf", "Bagikan Laporan PDF")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun shareReceiptText(context: Context, receiptText: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, receiptText)
        }
        val chooser = Intent.createChooser(intent, "Bagikan Kuitansi Iuran").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun buildFileName(prefix: String, periodTitle: String, ext: String): String {
        val safePeriod = periodTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${prefix}_${safePeriod}_$ts.$ext"
    }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}

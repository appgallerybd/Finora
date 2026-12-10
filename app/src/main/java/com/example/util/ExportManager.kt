package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReportSummary(
    val title: String,
    val periodLabel: String,
    val currencyCode: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val netBalance: Double,
    val transactions: List<TransactionEntity>,
    val categoryTotals: List<Pair<String, Double>>
)

object ExportManager {
    private fun exportDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun generateCsv(
        context: Context,
        report: ReportSummary,
        accounts: Map<String, AccountEntity>,
        categories: Map<String, CategoryEntity>
    ): File {
        val file = File(exportDir(context), "Finora_Report_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.appendLine("Finora - Personal Finance Manager")
        sb.appendLine("Report,${escapeCsv(report.title)}")
        sb.appendLine("Period,${escapeCsv(report.periodLabel)}")
        sb.appendLine("Primary Currency,${report.currencyCode}")
        sb.appendLine("Total Income,${String.format(java.util.Locale.US, "%.2f", report.totalIncome)}")
        sb.appendLine("Total Expense,${String.format(java.util.Locale.US, "%.2f", report.totalExpense)}")
        sb.appendLine("Net Balance,${String.format(java.util.Locale.US, "%.2f", report.netBalance)}")
        sb.appendLine()
        sb.appendLine("Date,Type,Category,Account,Description,Amount,Currency,Primary Amount (${report.currencyCode}),Payment Method,Notes")
        report.transactions.forEach { tx ->
            val catName = categories[tx.categoryId]?.name ?: if (tx.type == TransactionType.TRANSFER.name) "Transfer" else "Uncategorized"
            val accName = accounts[tx.accountId]?.name ?: "Account"
            sb.appendLine(
                listOf(
                    DateUtils.formatDate(tx.transactionDateEpoch),
                    tx.type,
                    escapeCsv(catName),
                    escapeCsv(accName),
                    escapeCsv(tx.description),
                    String.format(java.util.Locale.US, "%.2f", tx.amount),
                    tx.currency,
                    String.format(java.util.Locale.US, "%.2f", tx.primaryAmount),
                    escapeCsv(tx.paymentMethod),
                    escapeCsv(tx.notes ?: "")
                ).joinToString(",")
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun generatePdf(
        context: Context,
        report: ReportSummary,
        accounts: Map<String, AccountEntity>,
        categories: Map<String, CategoryEntity>
    ): File {
        val file = File(exportDir(context), "Finora_Statement_${System.currentTimeMillis()}.pdf")
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val titlePaint = Paint().apply {
            color = Color.rgb(20, 36, 58)
            textSize = 20f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 11f
        }
        val sectionPaint = Paint().apply {
            color = Color.rgb(20, 36, 58)
            textSize = 13f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10f
        }
        val incomePaint = Paint().apply {
            color = Color.rgb(22, 168, 121)
            textSize = 10f
            isFakeBoldText = true
        }
        val expensePaint = Paint().apply {
            color = Color.rgb(229, 72, 77)
            textSize = 10f
            isFakeBoldText = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 48f

        canvas.drawText("Finora — Personal Finance Manager", 36f, y, titlePaint)
        y += 20f
        canvas.drawText("${report.title}  |  ${report.periodLabel}  |  Currency: ${report.currencyCode}", 36f, y, subtitlePaint)
        y += 16f
        canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
        y += 22f

        canvas.drawText("Summary", 36f, y, sectionPaint)
        y += 18f
        canvas.drawText("Total Income: ${CurrencyFormatter.format(report.totalIncome, report.currencyCode)}", 36f, y, incomePaint)
        canvas.drawText("Total Expenses: ${CurrencyFormatter.format(report.totalExpense, report.currencyCode)}", 220f, y, expensePaint)
        canvas.drawText("Net: ${CurrencyFormatter.format(report.netBalance, report.currencyCode)}", 415f, y, bodyPaint)
        y += 24f

        if (report.categoryTotals.isNotEmpty()) {
            canvas.drawText("Top Categories", 36f, y, sectionPaint)
            y += 16f
            report.categoryTotals.take(6).forEach { (cat, total) ->
                canvas.drawText("• $cat", 42f, y, bodyPaint)
                canvas.drawText(CurrencyFormatter.format(total, report.currencyCode), 380f, y, bodyPaint)
                y += 15f
            }
            y += 12f
        }

        canvas.drawText("Transactions (${report.transactions.size})", 36f, y, sectionPaint)
        y += 14f
        canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
        y += 14f

        report.transactions.forEach { tx ->
            if (y > pageHeight - 48f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 48f
            }
            val date = DateUtils.formatShortDate(tx.transactionDateEpoch)
            val catName = categories[tx.categoryId]?.name ?: tx.type
            val accName = accounts[tx.accountId]?.name ?: ""
            val desc = tx.description.ifBlank { catName }.take(28)
            canvas.drawText(date, 36f, y, bodyPaint)
            canvas.drawText(desc, 96f, y, bodyPaint)
            canvas.drawText(catName.take(16), 270f, y, subtitlePaint)
            canvas.drawText(accName.take(14), 375f, y, subtitlePaint)
            val amtPaint = when (tx.type) {
                TransactionType.INCOME.name -> incomePaint
                TransactionType.EXPENSE.name -> expensePaint
                else -> bodyPaint
            }
            val formattedAmt = CurrencyFormatter.format(tx.amount, tx.currency, showPlusSign = tx.type == TransactionType.INCOME.name)
            canvas.drawText(formattedAmt, 475f, y, amtPaint)
            y += 16f
        }

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun generateXlsx(
        context: Context,
        report: ReportSummary,
        accounts: Map<String, AccountEntity>,
        categories: Map<String, CategoryEntity>
    ): File {
        val file = File(exportDir(context), "Finora_Report_${System.currentTimeMillis()}.xlsx")
        val rows = mutableListOf<List<String>>()
        rows.add(listOf("Finora - Personal Finance Manager", report.title, report.periodLabel, report.currencyCode))
        rows.add(listOf("Total Income", String.format(java.util.Locale.US, "%.2f", report.totalIncome), "Total Expense", String.format(java.util.Locale.US, "%.2f", report.totalExpense), "Net Balance", String.format(java.util.Locale.US, "%.2f", report.netBalance)))
        rows.add(emptyList())
        rows.add(listOf("Date", "Type", "Category", "Account", "Description", "Amount", "Currency", "Primary Amount", "Payment Method", "Notes"))
        report.transactions.forEach { tx ->
            val catName = categories[tx.categoryId]?.name ?: if (tx.type == TransactionType.TRANSFER.name) "Transfer" else "Uncategorized"
            val accName = accounts[tx.accountId]?.name ?: "Account"
            rows.add(
                listOf(
                    DateUtils.formatDate(tx.transactionDateEpoch),
                    tx.type,
                    catName,
                    accName,
                    tx.description,
                    String.format(java.util.Locale.US, "%.2f", tx.amount),
                    tx.currency,
                    String.format(java.util.Locale.US, "%.2f", tx.primaryAmount),
                    tx.paymentMethod,
                    tx.notes ?: ""
                )
            )
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rIdx, cols ->
                val rowNum = rIdx + 1
                append("""<row r="$rowNum">""")
                cols.forEachIndexed { cIdx, value ->
                    val colLetter = ('A' + cIdx)
                    val cellRef = "$colLetter$rowNum"
                    append("""<c r="$cellRef" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Finora Report" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rels)
            addEntry("xl/workbook.xml", workbook)
            addEntry("xl/_rels/workbook.xml.rels", workbookRels)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\"", "\"\"")
        return if (cleaned.contains(",") || cleaned.contains("\n") || cleaned.contains("\"")) "\"$cleaned\"" else cleaned
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}

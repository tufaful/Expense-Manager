package com.example.data.repository

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.domain.service.CategoryBreakdownItem
import com.example.domain.service.GroupedReportRow
import com.example.domain.service.PeriodSummary
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReportExportHelper(private val context: Context) {

  fun generatePdfReport(
    title: String,
    periodLabel: String,
    baseCurrency: CurrencyEntity,
    summary: PeriodSummary,
    breakdown: List<CategoryBreakdownItem>,
    transactions: List<TransactionEntity>,
    accounts: Map<String, AccountEntity>,
    categories: Map<String, CategoryEntity>,
    currencies: Map<String, CurrencyEntity>,
    groupedRows: List<GroupedReportRow> = emptyList(),
    groupByLabel: String = "Category",
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
  ): File {
    val doc = PdfDocument()
    val pageW = 595
    val pageH = 842
    val margin = 34f
    val maxY = pageH - 42f
    var pageNum = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
    var canvas = page.canvas
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var y = 44f

    fun drawFooter() {
      val prevColor = paint.color
      val prevSize = paint.textSize
      val prevBold = paint.isFakeBoldText
      paint.color = Color.rgb(142, 142, 147)
      paint.textSize = 8.5f
      paint.isFakeBoldText = false
      canvas.drawText("Page $pageNum  •  $title", margin, pageH - 18f, paint)
      paint.color = prevColor
      paint.textSize = prevSize
      paint.isFakeBoldText = prevBold
    }

    fun newPage() {
      drawFooter()
      doc.finishPage(page)
      pageNum++
      page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
      canvas = page.canvas
      y = 44f
    }

    fun ensureSpace(needed: Float) {
      if (y + needed > maxY) newPage()
    }

    fun drawTxHeader() {
      paint.color = Color.rgb(242, 242, 247)
      canvas.drawRect(margin, y - 11f, pageW - margin, y + 6f, paint)
      paint.color = Color.rgb(28, 28, 30)
      paint.textSize = 8.8f
      paint.isFakeBoldText = true
      canvas.drawText("Date & Time", margin + 4f, y, paint)
      canvas.drawText("Type / Status", 118f, y, paint)
      canvas.drawText("Category & Description", 204f, y, paint)
      canvas.drawText("Account", 376f, y, paint)
      canvas.drawText("Amount", 472f, y, paint)
      y += 16f
      paint.isFakeBoldText = false
      paint.textSize = 8.8f
    }

    // Header Title & Period
    paint.color = Color.rgb(0, 122, 255)
    paint.textSize = 19f
    paint.isFakeBoldText = true
    canvas.drawText(title, margin, y, paint)
    y += 18f

    paint.color = Color.rgb(99, 99, 102)
    paint.textSize = 10f
    paint.isFakeBoldText = false
    canvas.drawText("Period / Filters: ${periodLabel.take(86)}", margin, y, paint)
    y += 13f
    canvas.drawText(
      "Currency: ${baseCurrency.code} (${baseCurrency.symbol})   |   Transactions: ${transactions.size}   |   Generated: ${DateUtils.formatIso(System.currentTimeMillis())}",
      margin,
      y,
      paint,
    )
    y += 22f

    // 1. Summary KPI Card
    paint.color = Color.rgb(242, 242, 247)
    canvas.drawRoundRect(margin, y - 12f, pageW - margin, y + 50f, 10f, 10f, paint)
    paint.color = Color.rgb(28, 28, 30)
    paint.textSize = 11f
    paint.isFakeBoldText = true
    val incStr = MoneyMath.format(summary.incomeBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces)
    val expStr = MoneyMath.format(summary.netExpenseBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces)
    val netStr = MoneyMath.format(summary.netCashFlowBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces, showSign = true)
    canvas.drawText("Income: $incStr", margin + 12f, y + 6f, paint)
    canvas.drawText("Expense: $expStr", 214f, y + 6f, paint)
    canvas.drawText("Net Flow: $netStr", 386f, y + 6f, paint)
    paint.isFakeBoldText = false
    paint.textSize = 10f
    paint.color = Color.rgb(72, 72, 74)
    val avgStr = MoneyMath.format(summary.avgDailyExpenseBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces)
    val refStr = MoneyMath.format(summary.refundBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces)
    canvas.drawText("Savings Rate: ${summary.savingsRatePercent}%   |   Avg Daily Spend: $avgStr   |   Refunds: $refStr", margin + 12f, y + 30f, paint)
    y += 68f

    // 2. Grouped Breakdown Section (uses active groupBy rows when supplied, falls back to category breakdown)
    val effectiveGroups: List<GroupedReportRow> = groupedRows.ifEmpty {
      breakdown.map { b ->
        GroupedReportRow(
          key = b.categoryId,
          label = "${b.name} (${(b.percent * 100).toInt()}%)",
          incomeBaseMinor = 0L,
          expenseBaseMinor = b.amountMinor,
          netBaseMinor = -b.amountMinor,
          count = 0,
        )
      }
    }

    if (effectiveGroups.isNotEmpty()) {
      ensureSpace(44f)
      paint.color = Color.rgb(28, 28, 30)
      paint.textSize = 12.5f
      paint.isFakeBoldText = true
      canvas.drawText("Grouped Breakdown ($groupByLabel • ${effectiveGroups.size})", margin, y, paint)
      y += 16f

      paint.color = Color.rgb(242, 242, 247)
      canvas.drawRect(margin, y - 10f, pageW - margin, y + 5f, paint)
      paint.color = Color.rgb(58, 58, 60)
      paint.textSize = 9f
      canvas.drawText("Group", margin + 4f, y, paint)
      canvas.drawText("Count", 232f, y, paint)
      canvas.drawText("Income", 290f, y, paint)
      canvas.drawText("Expense", 384f, y, paint)
      canvas.drawText("Net", 476f, y, paint)
      y += 15f
      paint.isFakeBoldText = false

      for (row in effectiveGroups) {
        ensureSpace(16f)
        paint.color = Color.rgb(28, 28, 30)
        paint.textSize = 9.5f
        val incTxt = if (row.incomeBaseMinor != 0L) MoneyMath.format(row.incomeBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces) else "—"
        val expTxt = if (row.expenseBaseMinor != 0L) MoneyMath.format(row.expenseBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces) else "—"
        val netTxt = MoneyMath.format(row.netBaseMinor, baseCurrency.symbol, baseCurrency.decimalPlaces, showSign = true)
        canvas.drawText(row.label.take(30), margin + 4f, y, paint)
        canvas.drawText(if (row.count > 0) "${row.count}" else "—", 236f, y, paint)
        canvas.drawText(incTxt.take(15), 290f, y, paint)
        canvas.drawText(expTxt.take(15), 384f, y, paint)
        canvas.drawText(netTxt.take(16), 476f, y, paint)
        y += 14f
      }
      y += 14f
    }

    // 3. Complete Filtered Transactions Section (NO 200-row cap)
    ensureSpace(56f)
    paint.color = Color.rgb(28, 28, 30)
    paint.textSize = 12.5f
    paint.isFakeBoldText = true
    canvas.drawText("Transactions (${transactions.size})", margin, y, paint)
    y += 16f

    if (transactions.isEmpty()) {
      paint.textSize = 10f
      paint.isFakeBoldText = false
      paint.color = Color.rgb(142, 142, 147)
      canvas.drawText("No transactions matched the active filter criteria.", margin + 4f, y, paint)
    } else {
      drawTxHeader()
      val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
      transactions.forEachIndexed { idx, tx ->
        val cur = currencies[tx.currencyId] ?: baseCurrency
        val amt = MoneyMath.format(tx.amountMinor, cur.symbol, cur.decimalPlaces)
        val cat = tx.categoryId?.let { categories[it]?.name } ?: ""
        val sub = tx.subcategoryId?.let { categories[it]?.name }
        val catCombined = when {
          cat.isNotBlank() && sub != null -> "$cat › $sub"
          cat.isNotBlank() -> cat
          else -> tx.transactionType
        }
        val acc = accounts[tx.accountId]?.name ?: ""
        val dest = tx.destinationAccountId?.let { accounts[it]?.name }
        val accDisplay = if (dest != null) "$acc → $dest" else acc
        val dateStr = dateTimeFmt.format(Date(tx.transactionDate))
        val typeStatus = "${tx.transactionType} • ${tx.status}"
        val primarySummary = listOfNotNull(
          catCombined.takeIf { it.isNotBlank() },
          tx.description.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" — ")

        // Build complete secondary detail parts so NO transaction field is hidden
        val detailParts = mutableListOf<String>()
        if (tx.counterparty.isNotBlank()) detailParts.add("Party: ${tx.counterparty}")
        if (tx.paymentMethod.isNotBlank()) detailParts.add("Method: ${tx.paymentMethod}")
        if (tx.reference.isNotBlank()) detailParts.add("Ref: ${tx.reference}")
        if (tx.taxMinor > 0L) detailParts.add("Tax: ${MoneyMath.format(tx.taxMinor, cur.symbol, cur.decimalPlaces)}")
        if (tx.feeMinor > 0L) detailParts.add("Fee: ${MoneyMath.format(tx.feeMinor, cur.symbol, cur.decimalPlaces)}")
        if (tx.currencyId != baseCurrency.id) {
          val baseFmt = MoneyMath.format(tx.baseAmountMinor, baseCurrency.symbol, baseCurrency.decimalPlaces)
          detailParts.add("Rate ${tx.exchangeRate} = $baseFmt")
        }
        if (tx.destinationAmountMinor != null && tx.destinationAccountId != null) {
          val destCur = accounts[tx.destinationAccountId]?.let { currencies[it.currencyId] } ?: baseCurrency
          detailParts.add("Recv: ${MoneyMath.format(tx.destinationAmountMinor, destCur.symbol, destCur.decimalPlaces)}")
        }
        if (tx.quantity.isNotBlank() && (tx.quantity != "1" || tx.unit != "PCS")) {
          detailParts.add("Qty: ${tx.quantity} ${tx.unit}".trim())
        }
        if (tx.tags.isNotBlank()) detailParts.add("Tags: ${tx.tags}")
        if (tx.notes.isNotBlank()) detailParts.add("Note: ${tx.notes}")
        val txSplits = splitsByTxId[tx.id].orEmpty()
        if (txSplits.isNotEmpty()) {
          detailParts.add("Splits: ${formatSplitsSummary(txSplits, categories, cur)}")
        }
        if (tx.isReversed) detailParts.add("[REVERSED]")

        val detailWrapped = if (detailParts.isNotEmpty()) {
          wrapText(detailParts.joinToString("  |  "), 98)
        } else {
          emptyList()
        }
        val blockHeight = 15f + (detailWrapped.size * 11f) + 3f

        if (y + blockHeight > maxY) {
          newPage()
          paint.color = Color.rgb(28, 28, 30)
          paint.textSize = 11f
          paint.isFakeBoldText = true
          canvas.drawText("Transactions (continued)", margin, y, paint)
          y += 16f
          drawTxHeader()
        }
        if (idx % 2 == 1) {
          paint.color = Color.rgb(249, 249, 252)
          canvas.drawRect(margin, y - 10f, pageW - margin, y + blockHeight - 10f, paint)
        }

        paint.color = if (tx.isReversed) Color.rgb(142, 142, 147) else Color.rgb(28, 28, 30)
        paint.textSize = 8.4f
        paint.isFakeBoldText = false
        canvas.drawText(dateStr, margin + 4f, y, paint)
        canvas.drawText(typeStatus.take(16), 118f, y, paint)
        canvas.drawText(primarySummary.take(32), 204f, y, paint)
        canvas.drawText(accDisplay.take(18), 376f, y, paint)
        paint.isFakeBoldText = true
        canvas.drawText(amt.take(16), 472f, y, paint)
        paint.isFakeBoldText = false
        y += 12f

        if (detailWrapped.isNotEmpty()) {
          paint.color = Color.rgb(99, 99, 102)
          paint.textSize = 7.6f
          detailWrapped.forEach { line ->
            canvas.drawText(line, margin + 10f, y, paint)
            y += 11f
          }
        }
        y += 4f
      }
    }

    drawFooter()
    doc.finishPage(page)
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(dir, "expense_report_$stamp.pdf")
    FileOutputStream(file).use { doc.writeTo(it) }
    doc.close()
    return file
  }

  fun printPdf(activityContext: Context, pdfFile: File, jobName: String) {
    val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val adapter = object : PrintDocumentAdapter() {
      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback.onLayoutCancelled()
          return
        }
        val info = PrintDocumentInfo.Builder(pdfFile.name)
          .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
          .build()
        callback.onLayoutFinished(info, true)
      }

      override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
      ) {
        try {
          FileInputStream(pdfFile).use { input ->
            FileOutputStream(destination.fileDescriptor).use { output ->
              input.copyTo(output)
            }
          }
          callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
          callback.onWriteFailed(e.message)
        }
      }
    }
    printManager.print(jobName, adapter, null)
  }

  /**
   * Generates a multi-sheet OpenXML .xlsx workbook with Summary, Grouped Breakdown, and Transactions sheets.
   */
  fun generateXlsxWorkbook(
    transactions: List<TransactionEntity>,
    accounts: Map<String, AccountEntity>,
    categories: Map<String, CategoryEntity>,
    currencies: Map<String, CurrencyEntity>,
    summary: PeriodSummary? = null,
    groupedRows: List<GroupedReportRow> = emptyList(),
    groupByLabel: String = "Category",
    periodLabel: String = "",
    baseCurrency: CurrencyEntity? = null,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
  ): File {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(dir, "expense_report_$stamp.xlsx")

    val resolvedBase = baseCurrency ?: currencies.values.firstOrNull { it.isBase } ?: currencies.values.firstOrNull()
    val baseDec = resolvedBase?.decimalPlaces ?: 2
    val baseCode = resolvedBase?.code ?: ""

    fun buildSheetXml(builder: ((Int, List<String>, Set<Int>) -> Unit) -> Unit): String {
      val rowsXml = StringBuilder()
      builder { rowIdx, cells, numericCols ->
        rowsXml.append("<row r=\"$rowIdx\">")
        cells.forEachIndexed { colIdx, text ->
          val ref = "${excelColRef(colIdx)}$rowIdx"
          val safeText = if (colIdx in numericCols) text else sanitizeSpreadsheetCell(text)
          val escaped = escapeXmlText(safeText)
          rowsXml.append("<c r=\"$ref\" t=\"inlineStr\"><is><t>$escaped</t></is></c>")
        }
        rowsXml.append("</row>")
      }
      return """<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rowsXml</sheetData></worksheet>"""
    }

    // Sheet 1: Summary
    val summarySheetXml = buildSheetXml { addRow ->
      addRow(1, listOf("Metric", "Value", "Currency"), emptySet())
      var r = 2
      if (periodLabel.isNotBlank()) {
        addRow(r++, listOf("Period / Filter", periodLabel, ""), emptySet())
      }
      addRow(r++, listOf("Matching Transactions", transactions.size.toString(), ""), setOf(1))
      addRow(r++, listOf("Group By", groupByLabel, ""), emptySet())
      if (summary != null) {
        addRow(r++, listOf("Total Income", minorSignedString(summary.incomeBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf("Net Expense", minorSignedString(summary.netExpenseBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf("Refunds", minorSignedString(summary.refundBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf("Net Cash Flow", minorSignedString(summary.netCashFlowBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf("Avg Daily Spend", minorSignedString(summary.avgDailyExpenseBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf("Savings Rate (%)", "${summary.savingsRatePercent}%", ""), emptySet())
      }
      addRow(r, listOf("Generated At", DateUtils.formatIso(System.currentTimeMillis()), ""), emptySet())
    }

    // Sheet 2: Grouped Breakdown
    val groupedSheetXml = buildSheetXml { addRow ->
      addRow(1, listOf("Group ($groupByLabel)", "Count", "Income ($baseCode)", "Expense ($baseCode)", "Net ($baseCode)"), emptySet())
      groupedRows.forEachIndexed { idx, row ->
        addRow(
          idx + 2,
          listOf(
            row.label,
            row.count.toString(),
            minorSignedString(row.incomeBaseMinor, baseDec),
            minorSignedString(row.expenseBaseMinor, baseDec),
            minorSignedString(row.netBaseMinor, baseDec),
          ),
          setOf(1, 2, 3, 4),
        )
      }
    }

    // Sheet 3: Complete Transactions (all TransactionEntity fields + split breakdown)
    val txSheetXml = buildSheetXml { addRow ->
      addRow(
        1,
        listOf(
          "Transaction ID", "Date & Time", "Type", "Amount", "Tax", "Fee", "Exchange Rate",
          "Base Amount ($baseCode)", "Currency", "Account", "Destination Account", "Destination Amount",
          "Category", "Subcategory", "Payee/Payer", "Payment Method", "Status", "Ref/Cheque",
          "Qty", "Unit", "Tags", "Description", "Notes", "Splits", "Related Tx ID", "Reversed",
        ),
        emptySet(),
      )
      val numCols = setOf(3, 4, 5, 6, 7, 11)
      transactions.forEachIndexed { i, tx ->
        val cur = currencies[tx.currencyId]
        val dec = cur?.decimalPlaces ?: 2
        val destCur = tx.destinationAccountId?.let { accounts[it] }?.let { currencies[it.currencyId] }
        val destDec = destCur?.decimalPlaces ?: baseDec
        val destAmtStr = tx.destinationAmountMinor?.let { minorSignedString(it, destDec) } ?: ""
        val splitsStr = formatSplitsSummary(splitsByTxId[tx.id].orEmpty(), categories, cur)
        addRow(
          i + 2,
          listOf(
            tx.id,
            DateUtils.formatIso(tx.transactionDate),
            tx.transactionType,
            minorSignedString(tx.amountMinor, dec),
            minorSignedString(tx.taxMinor, dec),
            minorSignedString(tx.feeMinor, dec),
            tx.exchangeRate.ifBlank { "1" },
            minorSignedString(tx.baseAmountMinor, baseDec),
            cur?.code ?: "",
            accounts[tx.accountId]?.name ?: "",
            tx.destinationAccountId?.let { accounts[it]?.name } ?: "",
            destAmtStr,
            tx.categoryId?.let { categories[it]?.name } ?: "",
            tx.subcategoryId?.let { categories[it]?.name } ?: "",
            tx.counterparty,
            tx.paymentMethod,
            tx.status,
            tx.reference,
            tx.quantity,
            tx.unit,
            tx.tags,
            tx.description,
            tx.notes,
            splitsStr,
            tx.relatedTransactionId ?: "",
            tx.isReversed.toString(),
          ),
          numCols,
        )
      }
    }

    val contentTypes = """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""
    val rootRels = """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
    val wbXml = """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Summary" sheetId="1" r:id="rId1"/><sheet name="Grouped Breakdown" sheetId="2" r:id="rId2"/><sheet name="Transactions" sheetId="3" r:id="rId3"/></sheets></workbook>"""
    val wbRels = """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/></Relationships>"""

    ZipOutputStream(FileOutputStream(file)).use { zip ->
      fun put(path: String, data: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(data.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
      put("[Content_Types].xml", contentTypes)
      put("_rels/.rels", rootRels)
      put("xl/workbook.xml", wbXml)
      put("xl/_rels/workbook.xml.rels", wbRels)
      put("xl/worksheets/sheet1.xml", summarySheetXml)
      put("xl/worksheets/sheet2.xml", groupedSheetXml)
      put("xl/worksheets/sheet3.xml", txSheetXml)
    }
    return file
  }

  fun generateCsvFile(
    transactions: List<TransactionEntity>,
    accounts: Map<String, AccountEntity>,
    categories: Map<String, CategoryEntity>,
    currencies: Map<String, CurrencyEntity>,
    summary: PeriodSummary? = null,
    groupedRows: List<GroupedReportRow> = emptyList(),
    groupByLabel: String = "Category",
    periodLabel: String = "",
    baseCurrency: CurrencyEntity? = null,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
  ): File {
    fun esc(value: String, allowNumericFormulaStart: Boolean = false): String {
      val neutralized = if (allowNumericFormulaStart) value else sanitizeSpreadsheetCell(value)
      val needsQuote = neutralized.contains(',') || neutralized.contains('"') || neutralized.contains('\n') || neutralized.contains('\r')
      val safe = neutralized.replace("\"", "\"\"")
      return if (needsQuote) "\"$safe\"" else safe
    }

    val resolvedBase = baseCurrency ?: currencies.values.firstOrNull { it.isBase } ?: currencies.values.firstOrNull()
    val baseDec = resolvedBase?.decimalPlaces ?: 2
    val baseCode = resolvedBase?.code ?: ""

    val sb = StringBuilder()

    // Section 1: Summary (included when available)
    if (summary != null) {
      sb.appendLine("SUMMARY,Value,Currency")
      if (periodLabel.isNotBlank()) sb.appendLine("Period / Filter,${esc(periodLabel)},")
      sb.appendLine("Matching Transactions,${transactions.size},")
      sb.appendLine("Income,${minorSignedString(summary.incomeBaseMinor, baseDec)},$baseCode")
      sb.appendLine("Net Expense,${minorSignedString(summary.netExpenseBaseMinor, baseDec)},$baseCode")
      sb.appendLine("Refunds,${minorSignedString(summary.refundBaseMinor, baseDec)},$baseCode")
      sb.appendLine("Net Cash Flow,${minorSignedString(summary.netCashFlowBaseMinor, baseDec)},$baseCode")
      sb.appendLine("Avg Daily Spend,${minorSignedString(summary.avgDailyExpenseBaseMinor, baseDec)},$baseCode")
      sb.appendLine("Savings Rate,${summary.savingsRatePercent}%,")
      sb.appendLine()
    }

    // Section 2: Grouped Breakdown
    if (groupedRows.isNotEmpty()) {
      sb.appendLine("GROUPED BREAKDOWN (${esc(groupByLabel)}),Count,Income ($baseCode),Expense ($baseCode),Net ($baseCode)")
      for (row in groupedRows) {
        sb.appendLine(
          listOf(
            esc(row.label),
            row.count.toString(),
            minorSignedString(row.incomeBaseMinor, baseDec),
            minorSignedString(row.expenseBaseMinor, baseDec),
            minorSignedString(row.netBaseMinor, baseDec),
          ).joinToString(",")
        )
      }
      sb.appendLine()
    }

    // Section 3: Complete Transactions (all TransactionEntity fields + split breakdown)
    sb.appendLine("Date,Type,Amount,Tax,Currency,Account,Fee,ExchangeRate,BaseAmount,DestinationAccount,DestinationAmount,Category,Subcategory,Payee/Payer,PaymentMethod,Status,Reference,Quantity,Unit,Tags,Description,Notes,Splits,RelatedTransactionId,Reversed,TransactionId")
    for (tx in transactions) {
      val cur = currencies[tx.currencyId]
      val dec = cur?.decimalPlaces ?: 2
      val destCur = tx.destinationAccountId?.let { accounts[it] }?.let { currencies[it.currencyId] }
      val destDec = destCur?.decimalPlaces ?: baseDec
      val destAmtStr = tx.destinationAmountMinor?.let { minorSignedString(it, destDec) } ?: ""
      val splitsStr = formatSplitsSummary(splitsByTxId[tx.id].orEmpty(), categories, cur)
      sb.appendLine(
        listOf(
          DateUtils.formatIso(tx.transactionDate) to false,
          tx.transactionType to false,
          minorSignedString(tx.amountMinor, dec) to true,
          minorSignedString(tx.taxMinor, dec) to true,
          (cur?.code ?: "") to false,
          (accounts[tx.accountId]?.name ?: "") to false,
          minorSignedString(tx.feeMinor, dec) to true,
          tx.exchangeRate.ifBlank { "1" } to true,
          minorSignedString(tx.baseAmountMinor, baseDec) to true,
          (tx.destinationAccountId?.let { accounts[it]?.name } ?: "") to false,
          destAmtStr to destAmtStr.isNotEmpty(),
          (tx.categoryId?.let { categories[it]?.name } ?: "") to false,
          (tx.subcategoryId?.let { categories[it]?.name } ?: "") to false,
          tx.counterparty to false,
          tx.paymentMethod to false,
          tx.status to false,
          tx.reference to false,
          tx.quantity to false,
          tx.unit to false,
          tx.tags to false,
          tx.description to false,
          tx.notes to false,
          splitsStr to false,
          (tx.relatedTransactionId ?: "") to false,
          tx.isReversed.toString() to false,
          tx.id to false,
        ).joinToString(",") { (v, isNum) -> esc(v, isNum) }
      )
    }

    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(dir, "expense_report_$stamp.csv")
    file.writeText(sb.toString(), Charsets.UTF_8)
    return file
  }

  private fun formatSplitsSummary(
    splits: List<TransactionSplitEntity>,
    categories: Map<String, CategoryEntity>,
    currency: CurrencyEntity?,
  ): String {
    if (splits.isEmpty()) return ""
    val dec = currency?.decimalPlaces ?: 2
    val sym = currency?.symbol ?: ""
    return splits.joinToString(" | ") { sp ->
      val pName = sp.categoryId?.let { categories[it]?.name }.orEmpty()
      val sName = sp.subcategoryId?.let { categories[it]?.name }.orEmpty()
      val label = listOfNotNull(pName.takeIf { it.isNotBlank() }, sName.takeIf { it.isNotBlank() }).joinToString(" › ")
        .ifBlank { "Split" }
      val amt = MoneyMath.format(sp.amountMinor, sym, dec)
      val noteSuffix = sp.note.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
      "$label: $amt$noteSuffix"
    }
  }

  private fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
    if (text.length <= maxCharsPerLine) return listOf(text)
    val words = text.split(" ")
    val lines = mutableListOf<String>()
    val current = StringBuilder()
    for (w in words) {
      if (current.isEmpty()) {
        if (w.length > maxCharsPerLine) {
          lines.add(w.take(maxCharsPerLine))
          var rem = w.drop(maxCharsPerLine)
          while (rem.length > maxCharsPerLine) {
            lines.add(rem.take(maxCharsPerLine))
            rem = rem.drop(maxCharsPerLine)
          }
          current.append(rem)
        } else {
          current.append(w)
        }
      } else if (current.length + 1 + w.length <= maxCharsPerLine) {
        current.append(' ').append(w)
      } else {
        lines.add(current.toString())
        current.clear()
        current.append(w.take(maxCharsPerLine))
      }
    }
    if (current.isNotEmpty()) lines.add(current.toString())
    return lines
  }

  private fun minorSignedString(amountMinor: Long, decimalPlaces: Int): String {
    if (amountMinor == 0L) return "0"
    val mag = MoneyMath.minorToEditableString(amountMinor, decimalPlaces).ifEmpty { "0" }
    return if (amountMinor < 0L) "-$mag" else mag
  }

  private fun excelColRef(colIndex: Int): String {
    var n = colIndex
    val sb = StringBuilder()
    while (n >= 0) {
      sb.append(('A' + (n % 26)))
      n = (n / 26) - 1
    }
    return sb.reverse().toString()
  }

  private fun sanitizeSpreadsheetCell(value: String): String {
    if (value.isEmpty()) return value
    val first = value[0]
    return if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
      "'$value"
    } else {
      value
    }
  }

  private fun escapeXmlText(value: String): String {
    val sb = StringBuilder(value.length)
    for (ch in value) {
      when (ch) {
        '&' -> sb.append("&amp;")
        '<' -> sb.append("&lt;")
        '>' -> sb.append("&gt;")
        '"' -> sb.append("&quot;")
        '\'' -> sb.append("&apos;")
        '\t', '\n', '\r' -> sb.append(ch)
        else -> if (ch.code >= 0x20) sb.append(ch)
      }
    }
    return sb.toString()
  }
}

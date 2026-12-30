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
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.domain.model.TransactionType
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

  private fun localizedCategoryName(cat: CategoryEntity?, isBn: Boolean): String {
    if (cat == null) return ""
    return if (isBn) cat.nameBn.ifBlank { cat.name } else cat.name
  }

  private fun localizedTxType(typeName: String, isBn: Boolean): String {
    if (!isBn) return typeName
    return runCatching { TransactionType.valueOf(typeName).label(true) }.getOrDefault(typeName)
  }

  private fun localizedStatus(status: String, isBn: Boolean): String {
    if (!isBn) return status
    return when {
      status.equals("Cleared", ignoreCase = true) -> "সম্পন্ন"
      status.equals("Reconciled", ignoreCase = true) -> "মিলানো"
      status.equals("Pending", ignoreCase = true) -> "মুলতুবি"
      else -> status
    }
  }

  private fun formatDigits(text: String, useBnDigits: Boolean): String {
    return if (useBnDigits) MoneyMath.toBengaliDigits(text) else text
  }

  private fun formatMoney(
    amountMinor: Long,
    currency: CurrencyEntity,
    showSign: Boolean = false,
    useBnDigits: Boolean = false,
  ): String {
    return MoneyMath.format(
      amountMinor = amountMinor,
      symbol = currency.symbol,
      decimalPlaces = currency.decimalPlaces,
      symbolBefore = currency.symbolBefore,
      thousandSeparator = currency.thousandSeparator,
      decimalSeparator = currency.decimalSeparator,
      showSign = showSign,
      useBengaliDigits = useBnDigits,
    )
  }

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
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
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
    val customTypeface = runCatching {
      ResourcesCompat.getFont(context, if (isBn) R.font.noto_sans_bengali else R.font.plus_jakarta_sans)
    }.getOrNull()
    if (customTypeface != null) {
      paint.typeface = customTypeface
    }
    var y = 44f

    fun fitText(text: String, maxWidthPx: Float, fallbackMaxChars: Int): String {
      if (text.isEmpty()) return ""
      val probeWidth = runCatching { paint.measureText("M") }.getOrDefault(0f)
      if (probeWidth <= 0f) {
        return if (text.length <= fallbackMaxChars) text else text.take((fallbackMaxChars - 1).coerceAtLeast(1)) + "…"
      }
      val measured = paint.breakText(text, true, maxWidthPx, null)
      return if (measured >= text.length) {
        text
      } else {
        val cut = (measured - 1).coerceAtLeast(1)
        text.take(cut) + "…"
      }
    }

    fun wrapTextByWidth(text: String, maxWidthPx: Float, fallbackCharsPerLine: Int): List<String> {
      val probeWidth = runCatching { paint.measureText("M") }.getOrDefault(0f)
      if (probeWidth <= 0f) return wrapText(text, fallbackCharsPerLine)
      if (paint.breakText(text, true, maxWidthPx, null) >= text.length) return listOf(text)
      val lines = mutableListOf<String>()
      var remaining = text
      while (remaining.isNotEmpty()) {
        val fitCount = paint.breakText(remaining, true, maxWidthPx, null).coerceAtLeast(1)
        if (fitCount >= remaining.length) {
          lines.add(remaining)
          break
        }
        val slice = remaining.substring(0, fitCount)
        val lastSpace = slice.lastIndexOf(' ')
        val breakAt = if (lastSpace > 0) lastSpace else fitCount
        lines.add(remaining.substring(0, breakAt).trimEnd())
        remaining = remaining.substring(breakAt).trimStart()
      }
      return lines
    }

    fun drawFooter() {
      val prevColor = paint.color
      val prevSize = paint.textSize
      val prevBold = paint.isFakeBoldText
      paint.color = Color.rgb(142, 142, 147)
      paint.textSize = 8.5f
      paint.isFakeBoldText = false
      val footerText = if (isBn) {
        "পৃষ্ঠা ${formatDigits(pageNum.toString(), useBnDigits)}  •  $title"
      } else {
        "Page ${formatDigits(pageNum.toString(), useBnDigits)}  •  $title"
      }
      canvas.drawText(footerText, margin, pageH - 18f, paint)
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
      canvas.drawText(if (isBn) "তারিখ ও সময়" else "Date & Time", margin + 4f, y, paint)
      canvas.drawText(if (isBn) "ধরন / অবস্থা" else "Type / Status", 118f, y, paint)
      canvas.drawText(if (isBn) "ক্যাটাগরি ও বিবরণ" else "Category & Description", 204f, y, paint)
      canvas.drawText(if (isBn) "অ্যাকাউন্ট" else "Account", 376f, y, paint)
      canvas.drawText(if (isBn) "পরিমাণ" else "Amount", 472f, y, paint)
      y += 16f
      paint.isFakeBoldText = false
      paint.textSize = 8.8f
    }

    // Header Title & Period
    paint.color = Color.rgb(0, 122, 255)
    paint.textSize = 18.5f
    paint.isFakeBoldText = true
    canvas.drawText(fitText(title, pageW - 2 * margin, 60), margin, y, paint)
    y += 18f

    paint.color = Color.rgb(99, 99, 102)
    paint.textSize = 9.8f
    paint.isFakeBoldText = false
    val periodLine = if (isBn) "সময়কাল / ফিল্টার: $periodLabel" else "Period / Filters: $periodLabel"
    canvas.drawText(fitText(periodLine, pageW - 2 * margin, 90), margin, y, paint)
    y += 13f
    val nowMs = System.currentTimeMillis()
    val genStamp = if (isBn) {
      "${DateUtils.formatShortDate(nowMs, true)} ${DateUtils.formatTime(nowMs, true)}"
    } else {
      DateUtils.formatIso(nowMs)
    }
    val metaLine = if (isBn) {
      "মুদ্রা: ${baseCurrency.code} (${baseCurrency.symbol})   |   লেনদেন: ${formatDigits(transactions.size.toString(), useBnDigits)}   |   তৈরি: $genStamp"
    } else {
      "Currency: ${baseCurrency.code} (${baseCurrency.symbol})   |   Transactions: ${formatDigits(transactions.size.toString(), useBnDigits)}   |   Generated: $genStamp"
    }
    canvas.drawText(fitText(metaLine, pageW - 2 * margin, 110), margin, y, paint)
    y += 22f

    // 1. Summary KPI Card
    paint.color = Color.rgb(242, 242, 247)
    canvas.drawRoundRect(margin, y - 12f, pageW - margin, y + 50f, 10f, 10f, paint)
    paint.color = Color.rgb(28, 28, 30)
    paint.textSize = 10.6f
    paint.isFakeBoldText = true
    val incStr = formatMoney(summary.incomeBaseMinor, baseCurrency, useBnDigits = useBnDigits)
    val expStr = formatMoney(summary.netExpenseBaseMinor, baseCurrency, useBnDigits = useBnDigits)
    val netStr = formatMoney(summary.netCashFlowBaseMinor, baseCurrency, showSign = true, useBnDigits = useBnDigits)
    canvas.drawText(fitText(if (isBn) "আয়: $incStr" else "Income: $incStr", 164f, 28), margin + 12f, y + 6f, paint)
    canvas.drawText(fitText(if (isBn) "ব্যয়: $expStr" else "Expense: $expStr", 164f, 28), 214f, y + 6f, paint)
    canvas.drawText(fitText(if (isBn) "নিট প্রবাহ: $netStr" else "Net Flow: $netStr", 164f, 28), 386f, y + 6f, paint)
    paint.isFakeBoldText = false
    paint.textSize = 9.5f
    paint.color = Color.rgb(72, 72, 74)
    val avgStr = formatMoney(summary.avgDailyExpenseBaseMinor, baseCurrency, useBnDigits = useBnDigits)
    val refStr = formatMoney(summary.refundBaseMinor, baseCurrency, useBnDigits = useBnDigits)
    val savRate = formatDigits("${summary.savingsRatePercent}%", useBnDigits)
    val kpiSub = if (isBn) {
      "সঞ্চয়ের হার: $savRate   |   দৈনিক গড় ব্যয়: $avgStr   |   ফেরত: $refStr"
    } else {
      "Savings Rate: $savRate   |   Avg Daily Spend: $avgStr   |   Refunds: $refStr"
    }
    canvas.drawText(fitText(kpiSub, pageW - 2 * margin - 24f, 100), margin + 12f, y + 30f, paint)
    y += 68f

    // 2. Grouped Breakdown Section (uses active groupBy rows when supplied, falls back to category breakdown)
    val effectiveGroups: List<GroupedReportRow> = groupedRows.ifEmpty {
      breakdown.map { b ->
        GroupedReportRow(
          key = b.categoryId,
          label = "${b.name} (${formatDigits("${(b.percent * 100).toInt()}%", useBnDigits)})",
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
      paint.textSize = 12f
      paint.isFakeBoldText = true
      val grpHeader = if (isBn) {
        "শ্রেণিবদ্ধ বিবরণ ($groupByLabel • ${formatDigits(effectiveGroups.size.toString(), useBnDigits)})"
      } else {
        "Grouped Breakdown ($groupByLabel • ${formatDigits(effectiveGroups.size.toString(), useBnDigits)})"
      }
      canvas.drawText(fitText(grpHeader, pageW - 2 * margin, 80), margin, y, paint)
      y += 16f

      paint.color = Color.rgb(242, 242, 247)
      canvas.drawRect(margin, y - 10f, pageW - margin, y + 5f, paint)
      paint.color = Color.rgb(58, 58, 60)
      paint.textSize = 9f
      canvas.drawText(if (isBn) "গ্রুপ" else "Group", margin + 4f, y, paint)
      canvas.drawText(if (isBn) "সংখ্যা" else "Count", 232f, y, paint)
      canvas.drawText(if (isBn) "আয়" else "Income", 290f, y, paint)
      canvas.drawText(if (isBn) "ব্যয়" else "Expense", 384f, y, paint)
      canvas.drawText(if (isBn) "নিট" else "Net", 476f, y, paint)
      y += 15f
      paint.isFakeBoldText = false

      for (row in effectiveGroups) {
        ensureSpace(16f)
        paint.color = Color.rgb(28, 28, 30)
        paint.textSize = 9.2f
        val incTxt = if (row.incomeBaseMinor != 0L) formatMoney(row.incomeBaseMinor, baseCurrency, useBnDigits = useBnDigits) else "—"
        val expTxt = if (row.expenseBaseMinor != 0L) formatMoney(row.expenseBaseMinor, baseCurrency, useBnDigits = useBnDigits) else "—"
        val netTxt = formatMoney(row.netBaseMinor, baseCurrency, showSign = true, useBnDigits = useBnDigits)
        canvas.drawText(fitText(row.label, 190f, 30), margin + 4f, y, paint)
        canvas.drawText(if (row.count > 0) formatDigits("${row.count}", useBnDigits) else "—", 236f, y, paint)
        canvas.drawText(fitText(incTxt, 90f, 15), 290f, y, paint)
        canvas.drawText(fitText(expTxt, 88f, 15), 384f, y, paint)
        canvas.drawText(fitText(netTxt, 84f, 16), 476f, y, paint)
        y += 14f
      }
      y += 14f
    }

    // 3. Complete Filtered Transactions Section (NO 200-row cap)
    ensureSpace(56f)
    paint.color = Color.rgb(28, 28, 30)
    paint.textSize = 12f
    paint.isFakeBoldText = true
    val txSectionTitle = if (isBn) {
      "লেনদেনসমূহ (${formatDigits(transactions.size.toString(), useBnDigits)})"
    } else {
      "Transactions (${formatDigits(transactions.size.toString(), useBnDigits)})"
    }
    canvas.drawText(txSectionTitle, margin, y, paint)
    y += 16f

    if (transactions.isEmpty()) {
      paint.textSize = 10f
      paint.isFakeBoldText = false
      paint.color = Color.rgb(142, 142, 147)
      canvas.drawText(
        if (isBn) "ফিল্টারের সাথে কোনো লেনদেন মেলেনি।" else "No transactions matched the active filter criteria.",
        margin + 4f,
        y,
        paint,
      )
    } else {
      drawTxHeader()
      val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
      transactions.forEachIndexed { idx, tx ->
        val cur = currencies[tx.currencyId] ?: baseCurrency
        val amt = formatMoney(tx.amountMinor, cur, useBnDigits = useBnDigits)
        val cat = localizedCategoryName(tx.categoryId?.let { categories[it] }, isBn)
        val sub = tx.subcategoryId?.let { localizedCategoryName(categories[it], isBn) }?.takeIf { it.isNotBlank() }
        val localizedType = localizedTxType(tx.transactionType, isBn)
        val catCombined = when {
          cat.isNotBlank() && sub != null -> "$cat › $sub"
          cat.isNotBlank() -> cat
          else -> localizedType
        }
        val acc = accounts[tx.accountId]?.name ?: ""
        val dest = tx.destinationAccountId?.let { accounts[it]?.name }
        val accDisplay = if (dest != null) "$acc → $dest" else acc
        val dateStr = if (isBn) {
          "${DateUtils.formatShortDate(tx.transactionDate, true)} ${DateUtils.formatTime(tx.transactionDate, true)}"
        } else {
          dateTimeFmt.format(Date(tx.transactionDate))
        }
        val typeStatus = "$localizedType • ${localizedStatus(tx.status, isBn)}"
        val primarySummary = listOfNotNull(
          catCombined.takeIf { it.isNotBlank() },
          tx.description.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" — ")

        // Build complete secondary detail parts so NO transaction field is hidden
        val detailParts = mutableListOf<String>()
        if (tx.counterparty.isNotBlank()) detailParts.add((if (isBn) "পক্ষ: " else "Party: ") + tx.counterparty)
        if (tx.paymentMethod.isNotBlank()) detailParts.add((if (isBn) "মাধ্যম: " else "Method: ") + tx.paymentMethod)
        if (tx.reference.isNotBlank()) detailParts.add((if (isBn) "রেফ: " else "Ref: ") + tx.reference)
        if (tx.taxMinor > 0L) detailParts.add((if (isBn) "কর: " else "Tax: ") + formatMoney(tx.taxMinor, cur, useBnDigits = useBnDigits))
        if (tx.feeMinor > 0L) detailParts.add((if (isBn) "ফি: " else "Fee: ") + formatMoney(tx.feeMinor, cur, useBnDigits = useBnDigits))
        if (tx.currencyId != baseCurrency.id) {
          val baseFmt = formatMoney(tx.baseAmountMinor, baseCurrency, useBnDigits = useBnDigits)
          val rateTxt = formatDigits(tx.exchangeRate, useBnDigits)
          detailParts.add(if (isBn) "হার $rateTxt = $baseFmt" else "Rate $rateTxt = $baseFmt")
        }
        if (tx.destinationAmountMinor != null && tx.destinationAccountId != null) {
          val destCur = accounts[tx.destinationAccountId]?.let { currencies[it.currencyId] } ?: baseCurrency
          detailParts.add((if (isBn) "প্রাপ্ত: " else "Recv: ") + formatMoney(tx.destinationAmountMinor, destCur, useBnDigits = useBnDigits))
        }
        if (tx.quantity.isNotBlank() && (tx.quantity != "1" || tx.unit != "PCS")) {
          detailParts.add(((if (isBn) "পরিমাণ: " else "Qty: ") + "${formatDigits(tx.quantity, useBnDigits)} ${tx.unit}").trim())
        }
        if (tx.tags.isNotBlank()) detailParts.add((if (isBn) "ট্যাগ: " else "Tags: ") + tx.tags)
        if (tx.notes.isNotBlank()) detailParts.add((if (isBn) "নোট: " else "Note: ") + tx.notes)
        val txSplits = splitsByTxId[tx.id].orEmpty()
        if (txSplits.isNotEmpty()) {
          detailParts.add((if (isBn) "বিভাজন: " else "Splits: ") + formatSplitsSummary(txSplits, categories, cur, isBn, useBnDigits))
        }
        if (tx.isReversed) detailParts.add(if (isBn) "[বাতিলকৃত]" else "[REVERSED]")

        paint.textSize = 7.6f
        val detailWrapped = if (detailParts.isNotEmpty()) {
          wrapTextByWidth(detailParts.joinToString("  |  "), pageW - (2 * margin) - 14f, 98)
        } else {
          emptyList()
        }
        val blockHeight = 15f + (detailWrapped.size * 11f) + 3f

        if (y + blockHeight > maxY) {
          newPage()
          paint.color = Color.rgb(28, 28, 30)
          paint.textSize = 11f
          paint.isFakeBoldText = true
          canvas.drawText(if (isBn) "লেনদেনসমূহ (চলমান)" else "Transactions (continued)", margin, y, paint)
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
        canvas.drawText(fitText(dateStr, 78f, 18), margin + 4f, y, paint)
        canvas.drawText(fitText(typeStatus, 82f, 16), 118f, y, paint)
        canvas.drawText(fitText(primarySummary, 166f, 32), 204f, y, paint)
        canvas.drawText(fitText(accDisplay, 92f, 18), 376f, y, paint)
        paint.isFakeBoldText = true
        canvas.drawText(fitText(amt, 86f, 16), 472f, y, paint)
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
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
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
      addRow(
        1,
        if (isBn) listOf("মেট্রিক", "মান", "মুদ্রা") else listOf("Metric", "Value", "Currency"),
        emptySet(),
      )
      var r = 2
      if (periodLabel.isNotBlank()) {
        addRow(r++, listOf(if (isBn) "সময়কাল / ফিল্টার" else "Period / Filter", periodLabel, ""), emptySet())
      }
      addRow(r++, listOf(if (isBn) "মিলিত লেনদেন" else "Matching Transactions", transactions.size.toString(), ""), setOf(1))
      addRow(r++, listOf(if (isBn) "গ্রুপিং" else "Group By", groupByLabel, ""), emptySet())
      if (summary != null) {
        addRow(r++, listOf(if (isBn) "মোট আয়" else "Total Income", minorSignedString(summary.incomeBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf(if (isBn) "নিট ব্যয়" else "Net Expense", minorSignedString(summary.netExpenseBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf(if (isBn) "ফেরত" else "Refunds", minorSignedString(summary.refundBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf(if (isBn) "নিট নগদ প্রবাহ" else "Net Cash Flow", minorSignedString(summary.netCashFlowBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf(if (isBn) "দৈনিক গড় ব্যয়" else "Avg Daily Spend", minorSignedString(summary.avgDailyExpenseBaseMinor, baseDec), baseCode), setOf(1))
        addRow(r++, listOf(if (isBn) "সঞ্চয়ের হার (%)" else "Savings Rate (%)", "${summary.savingsRatePercent}%", ""), emptySet())
      }
      addRow(r, listOf(if (isBn) "তৈরির সময়" else "Generated At", DateUtils.formatIso(System.currentTimeMillis()), ""), emptySet())
    }

    // Sheet 2: Grouped Breakdown
    val groupedSheetXml = buildSheetXml { addRow ->
      addRow(
        1,
        if (isBn) {
          listOf("গ্রুপ ($groupByLabel)", "সংখ্যা", "আয় ($baseCode)", "ব্যয় ($baseCode)", "নিট ($baseCode)")
        } else {
          listOf("Group ($groupByLabel)", "Count", "Income ($baseCode)", "Expense ($baseCode)", "Net ($baseCode)")
        },
        emptySet(),
      )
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
        if (isBn) {
          listOf(
            "লেনদেন আইডি", "তারিখ ও সময়", "ধরন", "পরিমাণ", "কর", "ফি", "বিনিময় হার",
            "মূল মুদ্রার পরিমাণ ($baseCode)", "মুদ্রা", "অ্যাকাউন্ট", "গন্তব্য অ্যাকাউন্ট", "প্রাপ্ত পরিমাণ",
            "ক্যাটাগরি", "সাবক্যাটাগরি", "প্রাপক/দাতা", "পেমেন্ট মাধ্যম", "অবস্থা", "রেফারেন্স/চেক",
            "সংখ্যা", "একক", "ট্যাগ", "বিবরণ", "নোট", "বিভাজন", "সম্পর্কিত লেনদেন", "বাতিলকৃত",
          )
        } else {
          listOf(
            "Transaction ID", "Date & Time", "Type", "Amount", "Tax", "Fee", "Exchange Rate",
            "Base Amount ($baseCode)", "Currency", "Account", "Destination Account", "Destination Amount",
            "Category", "Subcategory", "Payee/Payer", "Payment Method", "Status", "Ref/Cheque",
            "Qty", "Unit", "Tags", "Description", "Notes", "Splits", "Related Tx ID", "Reversed",
          )
        },
        emptySet(),
      )
      val numCols = setOf(3, 4, 5, 6, 7, 11)
      transactions.forEachIndexed { i, tx ->
        val cur = currencies[tx.currencyId]
        val dec = cur?.decimalPlaces ?: 2
        val destCur = tx.destinationAccountId?.let { accounts[it] }?.let { currencies[it.currencyId] }
        val destDec = destCur?.decimalPlaces ?: baseDec
        val destAmtStr = tx.destinationAmountMinor?.let { minorSignedString(it, destDec) } ?: ""
        val splitsStr = formatSplitsSummary(splitsByTxId[tx.id].orEmpty(), categories, cur, isBn, useBnDigits)
        addRow(
          i + 2,
          listOf(
            tx.id,
            DateUtils.formatIso(tx.transactionDate),
            localizedTxType(tx.transactionType, isBn),
            minorSignedString(tx.amountMinor, dec),
            minorSignedString(tx.taxMinor, dec),
            minorSignedString(tx.feeMinor, dec),
            tx.exchangeRate.ifBlank { "1" },
            minorSignedString(tx.baseAmountMinor, baseDec),
            cur?.code ?: "",
            accounts[tx.accountId]?.name ?: "",
            tx.destinationAccountId?.let { accounts[it]?.name } ?: "",
            destAmtStr,
            localizedCategoryName(tx.categoryId?.let { categories[it] }, isBn),
            localizedCategoryName(tx.subcategoryId?.let { categories[it] }, isBn),
            tx.counterparty,
            tx.paymentMethod,
            localizedStatus(tx.status, isBn),
            tx.reference,
            tx.quantity,
            tx.unit,
            tx.tags,
            tx.description,
            tx.notes,
            splitsStr,
            tx.relatedTransactionId ?: "",
            if (isBn) (if (tx.isReversed) "হ্যাঁ" else "না") else tx.isReversed.toString(),
          ),
          numCols,
        )
      }
    }

    val s1Name = if (isBn) "সারাংশ" else "Summary"
    val s2Name = if (isBn) "শ্রেণিবদ্ধ বিবরণ" else "Grouped Breakdown"
    val s3Name = if (isBn) "লেনদেনসমূহ" else "Transactions"
    val contentTypes = """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""
    val rootRels = """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
    val wbXml = """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="$s1Name" sheetId="1" r:id="rId1"/><sheet name="$s2Name" sheetId="2" r:id="rId2"/><sheet name="$s3Name" sheetId="3" r:id="rId3"/></sheets></workbook>"""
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
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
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

    val sb = StringBuilder("\uFEFF")

    // Section 1: Summary (included when available)
    if (summary != null) {
      sb.appendLine(if (isBn) "সারাংশ,মান,মুদ্রা" else "SUMMARY,Value,Currency")
      if (periodLabel.isNotBlank()) {
        sb.appendLine("${if (isBn) "সময়কাল / ফিল্টার" else "Period / Filter"},${esc(periodLabel)},")
      }
      sb.appendLine("${if (isBn) "মিলিত লেনদেন" else "Matching Transactions"},${transactions.size},")
      sb.appendLine("${if (isBn) "আয়" else "Income"},${minorSignedString(summary.incomeBaseMinor, baseDec)},$baseCode")
      sb.appendLine("${if (isBn) "নিট ব্যয়" else "Net Expense"},${minorSignedString(summary.netExpenseBaseMinor, baseDec)},$baseCode")
      sb.appendLine("${if (isBn) "ফেরত" else "Refunds"},${minorSignedString(summary.refundBaseMinor, baseDec)},$baseCode")
      sb.appendLine("${if (isBn) "নিট নগদ প্রবাহ" else "Net Cash Flow"},${minorSignedString(summary.netCashFlowBaseMinor, baseDec)},$baseCode")
      sb.appendLine("${if (isBn) "দৈনিক গড় ব্যয়" else "Avg Daily Spend"},${minorSignedString(summary.avgDailyExpenseBaseMinor, baseDec)},$baseCode")
      sb.appendLine("${if (isBn) "সঞ্চয়ের হার" else "Savings Rate"},${summary.savingsRatePercent}%,")
      sb.appendLine()
    }

    // Section 2: Grouped Breakdown
    if (groupedRows.isNotEmpty()) {
      sb.appendLine(
        if (isBn) {
          "শ্রেণিবদ্ধ বিবরণ (${esc(groupByLabel)}),সংখ্যা,আয় ($baseCode),ব্যয় ($baseCode),নিট ($baseCode)"
        } else {
          "GROUPED BREAKDOWN (${esc(groupByLabel)}),Count,Income ($baseCode),Expense ($baseCode),Net ($baseCode)"
        }
      )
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
    sb.appendLine(
      if (isBn) {
        "তারিখ,ধরন,পরিমাণ,কর,মুদ্রা,অ্যাকাউন্ট,ফি,বিনিময় হার,মূল মুদ্রার পরিমাণ,গন্তব্য অ্যাকাউন্ট,প্রাপ্ত পরিমাণ,ক্যাটাগরি,সাবক্যাটাগরি,প্রাপক/দাতা,পেমেন্ট মাধ্যম,অবস্থা,রেফারেন্স,সংখ্যা,একক,ট্যাগ,বিবরণ,নোট,বিভাজন,সম্পর্কিত লেনদেন আইডি,বাতিলকৃত,লেনদেন আইডি"
      } else {
        "Date,Type,Amount,Tax,Currency,Account,Fee,ExchangeRate,BaseAmount,DestinationAccount,DestinationAmount,Category,Subcategory,Payee/Payer,PaymentMethod,Status,Reference,Quantity,Unit,Tags,Description,Notes,Splits,RelatedTransactionId,Reversed,TransactionId"
      }
    )
    for (tx in transactions) {
      val cur = currencies[tx.currencyId]
      val dec = cur?.decimalPlaces ?: 2
      val destCur = tx.destinationAccountId?.let { accounts[it] }?.let { currencies[it.currencyId] }
      val destDec = destCur?.decimalPlaces ?: baseDec
      val destAmtStr = tx.destinationAmountMinor?.let { minorSignedString(it, destDec) } ?: ""
      val splitsStr = formatSplitsSummary(splitsByTxId[tx.id].orEmpty(), categories, cur, isBn, useBnDigits)
      sb.appendLine(
        listOf(
          DateUtils.formatIso(tx.transactionDate) to false,
          localizedTxType(tx.transactionType, isBn) to false,
          minorSignedString(tx.amountMinor, dec) to true,
          minorSignedString(tx.taxMinor, dec) to true,
          (cur?.code ?: "") to false,
          (accounts[tx.accountId]?.name ?: "") to false,
          minorSignedString(tx.feeMinor, dec) to true,
          tx.exchangeRate.ifBlank { "1" } to true,
          minorSignedString(tx.baseAmountMinor, baseDec) to true,
          (tx.destinationAccountId?.let { accounts[it]?.name } ?: "") to false,
          destAmtStr to destAmtStr.isNotEmpty(),
          localizedCategoryName(tx.categoryId?.let { categories[it] }, isBn) to false,
          localizedCategoryName(tx.subcategoryId?.let { categories[it] }, isBn) to false,
          tx.counterparty to false,
          tx.paymentMethod to false,
          localizedStatus(tx.status, isBn) to false,
          tx.reference to false,
          tx.quantity to false,
          tx.unit to false,
          tx.tags to false,
          tx.description to false,
          tx.notes to false,
          splitsStr to false,
          (tx.relatedTransactionId ?: "") to false,
          (if (isBn) (if (tx.isReversed) "হ্যাঁ" else "না") else tx.isReversed.toString()) to false,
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
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
  ): String {
    if (splits.isEmpty()) return ""
    val dec = currency?.decimalPlaces ?: 2
    val sym = currency?.symbol ?: ""
    val symBefore = currency?.symbolBefore ?: true
    val thouSep = currency?.thousandSeparator ?: ","
    val decSep = currency?.decimalSeparator ?: "."
    return splits.joinToString(" | ") { sp ->
      val pName = localizedCategoryName(sp.categoryId?.let { categories[it] }, isBn)
      val sName = localizedCategoryName(sp.subcategoryId?.let { categories[it] }, isBn)
      val label = listOfNotNull(pName.takeIf { it.isNotBlank() }, sName.takeIf { it.isNotBlank() }).joinToString(" › ")
        .ifBlank { if (isBn) "বিভাজন" else "Split" }
      val amt = MoneyMath.format(
        amountMinor = sp.amountMinor,
        symbol = sym,
        decimalPlaces = dec,
        symbolBefore = symBefore,
        thousandSeparator = thouSep,
        decimalSeparator = decSep,
        useBengaliDigits = useBnDigits,
      )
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

package com.example

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.ReportExportHelper
import com.example.domain.model.TransactionType
import com.example.domain.service.GroupedReportRow
import com.example.domain.service.PeriodSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.OutputStream
import java.util.zip.ZipFile

@Implements(PdfDocument::class)
class FakePdfDocumentShadow {
  private val drawnTexts = mutableListOf<String>()
  private var pagesStarted = 0

  @Implementation
  protected fun __constructor__() {
    drawnTexts.clear()
    pagesStarted = 0
  }

  @Implementation
  protected fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
    pagesStarted++
    val pageCtor = PdfDocument.Page::class.java.getDeclaredConstructor(Canvas::class.java, PdfDocument.PageInfo::class.java)
    pageCtor.isAccessible = true
    val recordingCanvas = object : Canvas() {
      override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
        drawnTexts.add(text)
      }
    }
    return pageCtor.newInstance(recordingCanvas, pageInfo)
  }

  @Implementation
  protected fun finishPage(page: PdfDocument.Page) {
    // No-op for JVM test
  }

  @Implementation
  protected fun writeTo(out: OutputStream) {
    val payload = buildString {
      appendLine("%PDF-1.4")
      appendLine("%pages=$pagesStarted")
      drawnTexts.forEach { appendLine(it) }
    }
    out.write(payload.toByteArray(Charsets.UTF_8))
  }

  @Implementation
  protected fun close() {
    // No-op for JVM test
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReportExportRobolectricTest {

  private fun sampleCurrency() = CurrencyEntity(
    id = "c1",
    code = "BDT",
    name = "Taka",
    symbol = "৳",
    decimalPlaces = 2,
    isBase = true,
  )

  private fun sampleAccount() = AccountEntity(
    id = "a1",
    name = "Main Cash",
    accountType = "CASH",
    currencyId = "c1",
  )

  private fun sampleCategory() = CategoryEntity(
    id = "cat1",
    name = "Food",
    nameBn = "খাবার",
    type = "EXPENSE",
  )

  @Test
  fun csvExport_includesSummaryGroupedBreakdownAndTransactionsTogether() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val helper = ReportExportHelper(ctx)
    val bdt = sampleCurrency()
    val acc = sampleAccount()
    val cat = sampleCategory()
    val summary = PeriodSummary(
      incomeBaseMinor = 100000L,
      expenseBaseMinor = 45000L,
      refundBaseMinor = 5000L,
      netExpenseBaseMinor = 40000L,
      netCashFlowBaseMinor = 60000L,
      avgDailyExpenseBaseMinor = 2000L,
      savingsRatePercent = 60,
    )
    val groups = listOf(
      GroupedReportRow(
        key = "cat1",
        label = "Food",
        incomeBaseMinor = 0L,
        expenseBaseMinor = 40000L,
        netBaseMinor = -40000L,
        count = 2,
      )
    )
    val txs = listOf(
      TransactionEntity(
        id = "tx1",
        transactionType = TransactionType.EXPENSE.name,
        amountMinor = 25000L,
        baseAmountMinor = 25000L,
        currencyId = "c1",
        accountId = "a1",
        categoryId = "cat1",
        transactionDate = 1_700_000_000_000L,
        description = "Lunch Order",
      ),
      TransactionEntity(
        id = "tx2",
        transactionType = TransactionType.EXPENSE.name,
        amountMinor = 15000L,
        baseAmountMinor = 15000L,
        currencyId = "c1",
        accountId = "a1",
        categoryId = "cat1",
        transactionDate = 1_700_010_000_000L,
        description = "Dinner Snacks",
      ),
    )

    val csv = helper.generateCsvFile(
      transactions = txs,
      accounts = mapOf("a1" to acc),
      categories = mapOf("cat1" to cat),
      currencies = mapOf("c1" to bdt),
      summary = summary,
      groupedRows = groups,
      groupByLabel = "Category",
      periodLabel = "This Month",
      baseCurrency = bdt,
    )
    val text = csv.readText(Charsets.UTF_8)
    assertTrue(text.contains("SUMMARY,Value,Currency"))
    assertTrue(text.contains("Net Cash Flow,600,BDT"))
    assertTrue(text.contains("GROUPED BREAKDOWN (Category)"))
    assertTrue(text.contains("Food,2,0,400,-400"))
    assertTrue(text.contains("Date,Type,Amount,Tax,Currency,Account"))
    assertTrue(text.contains("Lunch Order"))
    assertTrue(text.contains("Dinner Snacks"))
    csv.delete()
  }

  @Test
  fun xlsxExport_buildsThreeSheetsSummaryGroupedBreakdownAndTransactions() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val helper = ReportExportHelper(ctx)
    val bdt = sampleCurrency()
    val acc = sampleAccount()
    val cat = sampleCategory()
    val summary = PeriodSummary(
      incomeBaseMinor = 50000L,
      expenseBaseMinor = 20000L,
      refundBaseMinor = 0L,
      netExpenseBaseMinor = 20000L,
      netCashFlowBaseMinor = 30000L,
      avgDailyExpenseBaseMinor = 1000L,
      savingsRatePercent = 60,
    )
    val groups = listOf(
      GroupedReportRow(
        key = "cat1",
        label = "Food",
        incomeBaseMinor = 0L,
        expenseBaseMinor = 20000L,
        netBaseMinor = -20000L,
        count = 1,
      )
    )
    val tx = TransactionEntity(
      id = "tx1",
      transactionType = TransactionType.EXPENSE.name,
      amountMinor = 20000L,
      baseAmountMinor = 20000L,
      currencyId = "c1",
      accountId = "a1",
      categoryId = "cat1",
      transactionDate = 1_700_000_000_000L,
      description = "Grocery Run",
    )

    val xlsx = helper.generateXlsxWorkbook(
      transactions = listOf(tx),
      accounts = mapOf("a1" to acc),
      categories = mapOf("cat1" to cat),
      currencies = mapOf("c1" to bdt),
      summary = summary,
      groupedRows = groups,
      groupByLabel = "Category",
      periodLabel = "This Month",
      baseCurrency = bdt,
    )

    ZipFile(xlsx).use { zip ->
      val wbXml = zip.getInputStream(zip.getEntry("xl/workbook.xml")).bufferedReader().readText()
      assertTrue(wbXml.contains("Summary"))
      assertTrue(wbXml.contains("Grouped Breakdown"))
      assertTrue(wbXml.contains("Transactions"))

      val sheet1 = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().readText()
      val sheet2 = zip.getInputStream(zip.getEntry("xl/worksheets/sheet2.xml")).bufferedReader().readText()
      val sheet3 = zip.getInputStream(zip.getEntry("xl/worksheets/sheet3.xml")).bufferedReader().readText()
      assertTrue(sheet1.contains("Total Income"))
      assertTrue(sheet1.contains("500"))
      assertTrue(sheet2.contains("Food"))
      assertTrue(sheet2.contains("-200"))
      assertTrue(sheet3.contains("Grocery Run"))
    }
    xlsx.delete()
  }

  @Test
  @Config(shadows = [FakePdfDocumentShadow::class])
  fun pdfExport_rendersOverTwoHundredTransactionsWithoutTruncationCrash() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val helper = ReportExportHelper(ctx)
    val bdt = sampleCurrency()
    val acc = sampleAccount()
    val cat = sampleCategory()
    val txs = (1..210).map { idx ->
      TransactionEntity(
        id = "tx_$idx",
        transactionType = TransactionType.EXPENSE.name,
        amountMinor = 1000L * idx,
        baseAmountMinor = 1000L * idx,
        currencyId = "c1",
        accountId = "a1",
        categoryId = "cat1",
        transactionDate = 1_700_000_000_000L + idx * 60_000L,
        description = "Item $idx",
      )
    }
    val total = txs.sumOf { it.baseAmountMinor }
    val summary = PeriodSummary(
      incomeBaseMinor = 0L,
      expenseBaseMinor = total,
      refundBaseMinor = 0L,
      netExpenseBaseMinor = total,
      netCashFlowBaseMinor = -total,
      avgDailyExpenseBaseMinor = total / 30,
      savingsRatePercent = 0,
    )
    val groups = listOf(
      GroupedReportRow("cat1", "Food", 0L, total, -total, 210)
    )

    val pdf = helper.generatePdfReport(
      title = "Expense Report",
      periodLabel = "All Time",
      baseCurrency = bdt,
      summary = summary,
      breakdown = emptyList(),
      transactions = txs,
      accounts = mapOf("a1" to acc),
      categories = mapOf("cat1" to cat),
      currencies = mapOf("c1" to bdt),
      groupedRows = groups,
      groupByLabel = "Category",
    )

    assertTrue(pdf.exists())
    val content = pdf.readText(Charsets.UTF_8)
    assertTrue(content.startsWith("%PDF-"))
    assertTrue(content.contains("Grouped Breakdown (Category"))
    assertTrue(content.contains("Transactions (210)"))
    assertTrue(content.contains("Item 1"))
    assertTrue(content.contains("Item 205"))
    assertTrue(content.contains("Item 210"))
    assertEquals(true, content.contains("Page 5"))
    pdf.delete()
  }

  @Test
  @Config(shadows = [FakePdfDocumentShadow::class])
  fun allExports_includeCompleteTransactionFieldsAndSplits() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val helper = ReportExportHelper(ctx)
    val bdt = sampleCurrency()
    val usd = CurrencyEntity(id = "c_usd", code = "USD", name = "US Dollar", symbol = "$", decimalPlaces = 2)
    val acc1 = sampleAccount()
    val acc2 = AccountEntity(id = "a2", name = "USD Card", accountType = "BANK", currencyId = "c_usd")
    val cat = sampleCategory()
    val sub = CategoryEntity(id = "sub1", parentId = "cat1", name = "Dining", nameBn = "ডাইনিং", type = "EXPENSE")

    val tx = TransactionEntity(
      id = "tx_full_01",
      transactionType = TransactionType.TRANSFER.name,
      amountMinor = 12000L,
      currencyId = "c1",
      exchangeRate = "1.25",
      baseAmountMinor = 15000L,
      accountId = "a1",
      destinationAccountId = "a2",
      destinationAmountMinor = 10000L,
      feeMinor = 250L,
      categoryId = "cat1",
      subcategoryId = "sub1",
      transactionDate = 1_700_000_000_000L,
      description = "Full Details Transfer",
      notes = "Audit note inside export",
      paymentMethod = "Bank Wire",
      reference = "REF-9876",
      tags = "urgent,travel",
      counterparty = "Acme Corp",
      status = "Reconciled",
      taxMinor = 500L,
      quantity = "3",
      unit = "BOX",
      relatedTransactionId = "tx_rel_99",
      isReversed = true,
    )
    val splits = mapOf(
      "tx_full_01" to listOf(
        com.example.data.local.TransactionSplitEntity(
          id = "sp1",
          transactionId = "tx_full_01",
          categoryId = "cat1",
          subcategoryId = "sub1",
          amountMinor = 12000L,
          note = "Split portion",
        )
      )
    )
    val summary = PeriodSummary(
      incomeBaseMinor = 0L,
      expenseBaseMinor = 15000L,
      refundBaseMinor = 0L,
      netExpenseBaseMinor = 15000L,
      netCashFlowBaseMinor = -15000L,
      savingsRatePercent = 0,
      avgDailyExpenseBaseMinor = 500L,
    )
    val accounts = mapOf("a1" to acc1, "a2" to acc2)
    val categories = mapOf("cat1" to cat, "sub1" to sub)
    val currencies = mapOf("c1" to bdt, "c_usd" to usd)

    val csvFile = helper.generateCsvFile(
      transactions = listOf(tx),
      accounts = accounts,
      categories = categories,
      currencies = currencies,
      summary = summary,
      baseCurrency = bdt,
      splitsByTxId = splits,
    )
    val csv = csvFile.readText(Charsets.UTF_8)
    listOf(
      "tx_full_01", "TRANSFER", "120", "5", "2.5", "1.25", "150", "Main Cash", "USD Card", "100",
      "Food", "Dining", "Acme Corp", "Bank Wire", "Reconciled", "REF-9876", "3", "BOX",
      "urgent,travel", "Full Details Transfer", "Audit note inside export", "Split portion",
      "tx_rel_99", "true",
    ).forEach { expected ->
      assertTrue("CSV missing '$expected'", csv.contains(expected))
    }
    csvFile.delete()

    val xlsxFile = helper.generateXlsxWorkbook(
      transactions = listOf(tx),
      accounts = accounts,
      categories = categories,
      currencies = currencies,
      summary = summary,
      baseCurrency = bdt,
      splitsByTxId = splits,
    )
    ZipFile(xlsxFile).use { zip ->
      val sheet3 = zip.getInputStream(zip.getEntry("xl/worksheets/sheet3.xml")).bufferedReader().readText()
      listOf(
        "tx_full_01", "TRANSFER", "120", "5", "2.5", "1.25", "150", "Main Cash", "USD Card", "100",
        "Food", "Dining", "Acme Corp", "Bank Wire", "Reconciled", "REF-9876", "3", "BOX",
        "urgent,travel", "Full Details Transfer", "Audit note inside export", "Split portion",
        "tx_rel_99", "true",
      ).forEach { expected ->
        assertTrue("XLSX sheet3 missing '$expected'", sheet3.contains(expected))
      }
    }
    xlsxFile.delete()

    val pdfFile = helper.generatePdfReport(
      title = "Full Audit Report",
      periodLabel = "All",
      baseCurrency = bdt,
      summary = summary,
      breakdown = emptyList(),
      transactions = listOf(tx),
      accounts = accounts,
      categories = categories,
      currencies = currencies,
      splitsByTxId = splits,
    )
    val pdfText = pdfFile.readText(Charsets.UTF_8)
    listOf(
      "Acme Corp", "Bank Wire", "REF-9876", "Tax:", "Fee:", "Recv:", "Qty: 3 BOX",
      "urgent,travel", "Audit note inside export", "Split portion", "[REVERSED]",
    ).forEach { expected ->
      assertTrue("PDF missing '$expected'", pdfText.contains(expected))
    }
    pdfFile.delete()
  }

  @Test
  @Config(shadows = [FakePdfDocumentShadow::class])
  fun bengaliLocalizedExports_translateLabelsCategoriesAndDigitsAcrossPdfCsvXlsx() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val helper = ReportExportHelper(ctx)
    val bdt = sampleCurrency()
    val acc = sampleAccount()
    val cat = sampleCategory()
    val sub = CategoryEntity(id = "sub1", parentId = "cat1", name = "Dining", nameBn = "ডাইনিং", type = "EXPENSE")
    val tx = TransactionEntity(
      id = "tx_bn_1",
      transactionType = TransactionType.EXPENSE.name,
      amountMinor = 25000L,
      baseAmountMinor = 25000L,
      currencyId = "c1",
      accountId = "a1",
      categoryId = "cat1",
      subcategoryId = "sub1",
      status = "Cleared",
      transactionDate = 1_700_000_000_000L,
      description = "দুপুরের খাবার",
    )
    val summary = PeriodSummary(
      incomeBaseMinor = 100000L,
      expenseBaseMinor = 25000L,
      refundBaseMinor = 0L,
      netExpenseBaseMinor = 25000L,
      netCashFlowBaseMinor = 75000L,
      avgDailyExpenseBaseMinor = 2500L,
      savingsRatePercent = 75,
    )
    val groups = listOf(GroupedReportRow("cat1", "খাবার", 0L, 25000L, -25000L, 1))

    val csv = helper.generateCsvFile(
      transactions = listOf(tx),
      accounts = mapOf("a1" to acc),
      categories = mapOf("cat1" to cat, "sub1" to sub),
      currencies = mapOf("c1" to bdt),
      summary = summary,
      groupedRows = groups,
      groupByLabel = "ক্যাটাগরি",
      periodLabel = "এই মাস",
      baseCurrency = bdt,
      isBn = true,
      useBnDigits = true,
    )
    val csvText = csv.readText(Charsets.UTF_8)
    assertTrue(csvText.contains("সারাংশ,মান,মুদ্রা"))
    assertTrue(csvText.contains("খাবার"))
    assertTrue(csvText.contains("ডাইনিং"))
    assertTrue(csvText.contains("সম্পন্ন"))
    csv.delete()

    val xlsx = helper.generateXlsxWorkbook(
      transactions = listOf(tx),
      accounts = mapOf("a1" to acc),
      categories = mapOf("cat1" to cat, "sub1" to sub),
      currencies = mapOf("c1" to bdt),
      summary = summary,
      groupedRows = groups,
      groupByLabel = "ক্যাটাগরি",
      periodLabel = "এই মাস",
      baseCurrency = bdt,
      isBn = true,
      useBnDigits = true,
    )
    ZipFile(xlsx).use { zip ->
      val wbXml = zip.getInputStream(zip.getEntry("xl/workbook.xml")).bufferedReader().readText()
      val sheet3 = zip.getInputStream(zip.getEntry("xl/worksheets/sheet3.xml")).bufferedReader().readText()
      assertTrue(wbXml.contains("সারাংশ"))
      assertTrue(sheet3.contains("ব্যয়"))
      assertTrue(sheet3.contains("খাবার"))
      assertTrue(sheet3.contains("সম্পন্ন"))
    }
    xlsx.delete()

    val pdf = helper.generatePdfReport(
      title = "খরচ ব্যবস্থাপক রিপোর্ট",
      periodLabel = "এই মাস",
      baseCurrency = bdt,
      summary = summary,
      breakdown = emptyList(),
      transactions = listOf(tx),
      accounts = mapOf("a1" to acc),
      categories = mapOf("cat1" to cat, "sub1" to sub),
      currencies = mapOf("c1" to bdt),
      groupedRows = groups,
      groupByLabel = "ক্যাটাগরি",
      isBn = true,
      useBnDigits = true,
    )
    val pdfText = pdf.readText(Charsets.UTF_8)
    assertTrue(pdfText.contains("খরচ ব্যবস্থাপক রিপোর্ট"))
    assertTrue(pdfText.contains("লেনদেনসমূহ (১)"))
    assertTrue(pdfText.contains("খাবার › ডাইনিং"))
    assertTrue(pdfText.contains("পৃষ্ঠা ১"))
    pdf.delete()
  }
}

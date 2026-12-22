package com.example

import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TransactionType
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.service.DashboardDrillDownCalculator
import com.example.domain.service.DashboardMetricType
import com.example.domain.service.MetricDrillDownSpec
import com.example.domain.service.ReportFilterEngine
import com.example.domain.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DashboardDrillDownCalculatorTest {

  private val bdt = CurrencyEntity(id = "curr_bdt", code = "BDT", name = "Taka", symbol = "৳", decimalPlaces = 2, isBase = true)
  private val usd = CurrencyEntity(id = "curr_usd", code = "USD", name = "Dollar", symbol = "$", decimalPlaces = 2)
  private val curMap = mapOf(bdt.id to bdt, usd.id to usd)

  private val catFood = CategoryEntity(id = "cat_food", name = "Food", nameBn = "খাবার", type = "EXPENSE", colorHex = 0xFFFF3B30L, iconKey = "restaurant")
  private val catTrans = CategoryEntity(id = "cat_trans", name = "Transport", nameBn = "যাতায়াত", type = "EXPENSE", colorHex = 0xFFFF9500L, iconKey = "directions_car")
  private val catSalary = CategoryEntity(id = "cat_sal", name = "Salary", nameBn = "বেতন", type = "INCOME", colorHex = 0xFF34C759L, iconKey = "payments")
  private val catMap = listOf(catFood, catTrans, catSalary).associateBy { it.id }

  private val accCash = AccountEntity(id = "a_cash", name = "Cash", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 50000L)
  private val accBank = AccountEntity(id = "a_bank", name = "Bank", accountType = "BANK", currencyId = bdt.id, openingBalanceMinor = 200000L)
  private val accUsd = AccountEntity(id = "a_usd", name = "USD Card", accountType = "CARD", currencyId = usd.id, openingBalanceMinor = 1000L)
  private val accounts = listOf(accCash, accBank, accUsd)

  private val rateLookup: (String, String) -> String? = { from, to ->
    if (from == usd.id && to == bdt.id) "120" else null
  }

  private fun midDay(): Long {
    return Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  @Test
  fun allNineDashboardRows_reconcileForAllAccountsAndSingleAccount() {
    val today = midDay()
    val txs = listOf(
      TransactionEntity(
        id = "tx_inc",
        transactionType = TransactionType.INCOME.name,
        amountMinor = 150000L,
        currencyId = bdt.id,
        baseAmountMinor = 150000L,
        accountId = accBank.id,
        categoryId = catSalary.id,
        transactionDate = today,
      ),
      TransactionEntity(
        id = "tx_exp_split",
        transactionType = TransactionType.EXPENSE.name,
        amountMinor = 40000L,
        currencyId = bdt.id,
        baseAmountMinor = 40000L,
        accountId = accCash.id,
        categoryId = catFood.id,
        transactionDate = today,
      ),
      TransactionEntity(
        id = "tx_refund",
        transactionType = TransactionType.REFUND.name,
        amountMinor = 5000L,
        currencyId = bdt.id,
        baseAmountMinor = 5000L,
        accountId = accCash.id,
        categoryId = catFood.id,
        transactionDate = today,
      ),
      TransactionEntity(
        id = "tx_transfer",
        transactionType = TransactionType.TRANSFER.name,
        amountMinor = 25000L,
        feeMinor = 500L,
        currencyId = bdt.id,
        baseAmountMinor = 25000L,
        accountId = accBank.id,
        destinationAccountId = accCash.id,
        destinationAmountMinor = 25000L,
        transactionDate = today,
      ),
      TransactionEntity(
        id = "tx_usd_exp",
        transactionType = TransactionType.EXPENSE.name,
        amountMinor = 1000L,
        currencyId = usd.id,
        exchangeRate = "120",
        baseAmountMinor = 120000L,
        accountId = accUsd.id,
        categoryId = catTrans.id,
        transactionDate = today,
      ),
      // Reversed transaction must be ignored everywhere
      TransactionEntity(
        id = "tx_reversed",
        transactionType = TransactionType.EXPENSE.name,
        amountMinor = 99999L,
        currencyId = bdt.id,
        baseAmountMinor = 99999L,
        accountId = accCash.id,
        categoryId = catFood.id,
        isReversed = true,
        transactionDate = today,
      ),
    )

    val splitsByTxId = mapOf(
      "tx_exp_split" to listOf(
        TransactionSplitEntity(transactionId = "tx_exp_split", categoryId = catFood.id, amountMinor = 25000L),
        TransactionSplitEntity(transactionId = "tx_exp_split", categoryId = catTrans.id, amountMinor = 15000L),
      ),
    )

    val ledger = listOf(
      LedgerEntryEntity(transactionId = "tx_inc", accountId = accBank.id, signedAmountMinor = 150000L, currencyId = bdt.id, entryType = "CREDIT"),
      LedgerEntryEntity(transactionId = "tx_exp_split", accountId = accCash.id, signedAmountMinor = -40000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(transactionId = "tx_refund", accountId = accCash.id, signedAmountMinor = 5000L, currencyId = bdt.id, entryType = "CREDIT"),
      LedgerEntryEntity(transactionId = "tx_transfer", accountId = accBank.id, signedAmountMinor = -25500L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(transactionId = "tx_transfer", accountId = accCash.id, signedAmountMinor = 25000L, currencyId = bdt.id, entryType = "CREDIT"),
      LedgerEntryEntity(transactionId = "tx_usd_exp", accountId = accUsd.id, signedAmountMinor = -1000L, currencyId = usd.id, entryType = "DEBIT"),
    )

    val accountBalances = AnalyticsCalculator.computeAllAccountBalances(accounts, ledger)
    // Net worth in BDT: Cash(50000 - 40000 + 5000 + 25000 = 40000) + Bank(200000 + 150000 - 25500 = 324500) + USD((1000 - 1000)*120 = 0)
    val netWorth = 40000L + 324500L

    // 1. All-accounts scope
    val dashAll = ReportFilterEngine.computeDashboardSummary(
      selectedAccountId = null,
      accounts = accounts,
      accountBalances = accountBalances,
      ledgerEntries = ledger,
      transactions = txs,
      totalNetWorthBaseMinor = netWorth,
      currencies = curMap,
      baseCurrency = bdt,
    )

    fun drillAll(metric: DashboardMetricType, period: ReportPeriod, includeOpen: Boolean = false) =
      DashboardDrillDownCalculator.compute(
        spec = MetricDrillDownSpec(metric = metric, period = period, anchorMillis = today, accountId = null, includeOpeningBalance = includeOpen),
        accounts = accounts,
        transactions = txs,
        categories = catMap,
        splitsByTxId = splitsByTxId,
        currencies = curMap,
        baseCurrency = bdt,
        latestRateLookup = rateLookup,
        isBn = false,
        useBnDigits = false,
      )

    assertEquals(dashAll.currentBalanceMinor, drillAll(DashboardMetricType.BALANCE, ReportPeriod.ALL, true).headlineMinor)
    assertEquals(dashAll.thisMonthBalanceMinor, drillAll(DashboardMetricType.BALANCE, ReportPeriod.MONTH, false).headlineMinor)
    assertEquals(dashAll.thisWeekIncomeMinor, drillAll(DashboardMetricType.INCOME, ReportPeriod.WEEK).totalMinor)
    assertEquals(dashAll.thisMonthIncomeMinor, drillAll(DashboardMetricType.INCOME, ReportPeriod.MONTH).totalMinor)
    assertEquals(dashAll.ytdIncomeMinor, drillAll(DashboardMetricType.INCOME, ReportPeriod.YEAR).totalMinor)
    assertEquals(dashAll.todayExpenseMinor, drillAll(DashboardMetricType.EXPENSE, ReportPeriod.DAY).totalMinor)
    assertEquals(dashAll.thisWeekExpenseMinor, drillAll(DashboardMetricType.EXPENSE, ReportPeriod.WEEK).totalMinor)
    val monthExpAll = drillAll(DashboardMetricType.EXPENSE, ReportPeriod.MONTH)
    assertEquals(dashAll.thisMonthExpenseMinor, monthExpAll.totalMinor)
    assertEquals(dashAll.ytdExpenseMinor, drillAll(DashboardMetricType.EXPENSE, ReportPeriod.YEAR).totalMinor)

    // Verify split attribution: Food = 25000 - 5000 refund = 20000; Transport = 15000 + 120000 USD = 135000; Fee = 500
    val byCat = monthExpAll.categoryBuckets.associateBy { it.categoryId }
    assertEquals(20000L, byCat[catFood.id]?.amountMinor)
    assertEquals(135000L, byCat[catTrans.id]?.amountMinor)
    assertEquals(500L, byCat[DashboardDrillDownCalculator.KEY_TRANSFER_FEE]?.amountMinor)
    assertEquals(monthExpAll.totalMinor, monthExpAll.categoryBuckets.sumOf { it.amountMinor })

    // Verify transactionsForBucket finds split transaction in both Food and Transport
    val transTxs = DashboardDrillDownCalculator.transactionsForBucket(byCat[catTrans.id]!!, monthExpAll, splitsByTxId)
    assertTrue(transTxs.any { it.id == "tx_exp_split" })
    assertTrue(transTxs.any { it.id == "tx_usd_exp" })

    // 2. Single-account scope (Bank: sent transfer 25000 + fee 500)
    val dashBank = ReportFilterEngine.computeDashboardSummary(
      selectedAccountId = accBank.id,
      accounts = accounts,
      accountBalances = accountBalances,
      ledgerEntries = ledger,
      transactions = txs,
      totalNetWorthBaseMinor = netWorth,
      currencies = curMap,
      baseCurrency = bdt,
    )
    val bankCurrent = DashboardDrillDownCalculator.compute(
      spec = MetricDrillDownSpec(metric = DashboardMetricType.BALANCE, period = ReportPeriod.ALL, anchorMillis = today, accountId = accBank.id, includeOpeningBalance = true),
      accounts = accounts,
      transactions = txs,
      categories = catMap,
      splitsByTxId = splitsByTxId,
      currencies = curMap,
      baseCurrency = bdt,
      latestRateLookup = rateLookup,
      isBn = false,
      useBnDigits = false,
    )
    assertEquals(dashBank.currentBalanceMinor, bankCurrent.headlineMinor)
    assertEquals(accBank.openingBalanceMinor, bankCurrent.openingBalanceMinor)
    assertEquals(bankCurrent.totalMinor, bankCurrent.categoryBuckets.sumOf { it.amountMinor })
  }

  @Test
  fun dateBuckets_includeZeroDaysAndShiftAnchorMovesMonth() {
    val cal = Calendar.getInstance().apply {
      set(2026, Calendar.DECEMBER, 15, 10, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val anchor = cal.timeInMillis
    val tx = TransactionEntity(
      id = "t1",
      transactionType = TransactionType.EXPENSE.name,
      amountMinor = 1000L,
      currencyId = bdt.id,
      baseAmountMinor = 1000L,
      accountId = accCash.id,
      categoryId = catFood.id,
      transactionDate = anchor,
    )
    val result = DashboardDrillDownCalculator.compute(
      spec = MetricDrillDownSpec(metric = DashboardMetricType.EXPENSE, period = ReportPeriod.MONTH, anchorMillis = anchor),
      accounts = accounts,
      transactions = listOf(tx),
      categories = catMap,
      splitsByTxId = emptyMap(),
      currencies = curMap,
      baseCurrency = bdt,
      latestRateLookup = rateLookup,
      isBn = false,
      useBnDigits = false,
    )
    assertEquals(31, result.dateBuckets.size)
    assertEquals(1, result.dateBuckets.count { !it.isZero })
    assertEquals(30, result.dateBuckets.count { it.isZero })
    assertFalse(result.dateBuckets.first { it.startMillis!! <= anchor && it.endMillis!! >= anchor }.isZero)

    val prevAnchor = DashboardDrillDownCalculator.shiftAnchor(ReportPeriod.MONTH, anchor, -1)
    val (prevStart, prevEnd) = DashboardDrillDownCalculator.periodBoundsForAnchor(ReportPeriod.MONTH, prevAnchor, emptyList())
    assertTrue(DateUtils.startOfDay(prevStart) < prevEnd)
    val prevCal = Calendar.getInstance().apply { timeInMillis = prevStart }
    assertEquals(Calendar.NOVEMBER, prevCal.get(Calendar.MONTH))
  }
}

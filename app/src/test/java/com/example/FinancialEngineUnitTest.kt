package com.example

import com.example.data.local.*
import com.example.domain.model.TransactionType
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.domain.util.VoiceParser
import org.junit.Assert.*
import org.junit.Test

class FinancialEngineUnitTest {

  private val bdt = CurrencyEntity(id = "curr_bdt", code = "BDT", name = "Taka", symbol = "৳", decimalPlaces = 2, isBase = true)
  private val usd = CurrencyEntity(id = "curr_usd", code = "USD", name = "Dollar", symbol = "$", decimalPlaces = 2)
  private val curMap = mapOf(bdt.id to bdt, usd.id to usd)

  @Test
  fun moneyMath_parsesEnglishAndBengaliDigitsExactly() {
    assertEquals(125050L, MoneyMath.parseToMinorUnits("1,250.50", 2))
    assertEquals(50000L, MoneyMath.parseToMinorUnits("৫০০", 2))
    assertEquals(12345L, MoneyMath.parseToMinorUnits("৳ ১২৩.৪৫", 2))
    assertNull(MoneyMath.parseToMinorUnits("-10.00", 2))
    assertNull(MoneyMath.parseToMinorUnits("abc", 2))
  }

  @Test
  fun moneyMath_convertsMultiCurrencyWithoutFloatingPointDrift() {
    // $10.00 at 120.50 BDT/USD = 1205.00 BDT (120500 minor units)
    assertEquals(120500L, MoneyMath.convertMinorUnits(1000L, 2, 2, "120.50"))
    // Formatting checks
    assertEquals("৳1,205.00", MoneyMath.format(120500L, "৳", 2))
    assertEquals("৳ •••••", MoneyMath.format(120500L, "৳", 2, masked = true))
    assertEquals("৳১,২০৫.০০", MoneyMath.format(120500L, "৳", 2, useBengaliDigits = true))
  }

  @Test
  fun analytics_excludesTransfersAndDebtPrincipalFromIncomeExpense() {
    val now = System.currentTimeMillis()
    val txs = listOf(
      TransactionEntity(id = "1", transactionType = TransactionType.INCOME.name, amountMinor = 100000L, currencyId = bdt.id, baseAmountMinor = 100000L, accountId = "a1", transactionDate = now),
      TransactionEntity(id = "2", transactionType = TransactionType.EXPENSE.name, amountMinor = 30000L, currencyId = bdt.id, baseAmountMinor = 30000L, accountId = "a1", categoryId = "cat_food", subcategoryId = "sub_groceries", transactionDate = now),
      TransactionEntity(id = "3", transactionType = TransactionType.TRANSFER.name, amountMinor = 20000L, feeMinor = 500L, currencyId = bdt.id, baseAmountMinor = 20000L, accountId = "a1", destinationAccountId = "a2", destinationAmountMinor = 20000L, transactionDate = now),
      TransactionEntity(id = "4", transactionType = TransactionType.REFUND.name, amountMinor = 5000L, currencyId = bdt.id, baseAmountMinor = 5000L, accountId = "a1", categoryId = "cat_food", transactionDate = now),
      TransactionEntity(id = "5", transactionType = TransactionType.DEBT_PRINCIPAL.name, amountMinor = 40000L, currencyId = bdt.id, baseAmountMinor = 40000L, accountId = "a1", transactionDate = now),
    )
    val summary = AnalyticsCalculator.computePeriodSummary(txs, now - 1000L, now + 1000L, curMap, bdt)
    assertEquals(100000L, summary.incomeBaseMinor)
    // Expense = 30000 + 500 transfer fee = 30500
    assertEquals(30500L, summary.expenseBaseMinor)
    // Net expense = 30500 - 5000 refund = 25500
    assertEquals(25500L, summary.netExpenseBaseMinor)
    assertEquals(74500L, summary.netCashFlowBaseMinor)
  }

  @Test
  fun analytics_computesAuthoritativeLedgerBalances() {
    val acc1 = AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 10000L)
    val acc2 = AccountEntity(id = "a2", name = "Bank", accountType = "BANK", currencyId = bdt.id, openingBalanceMinor = 50000L)
    val ledger = listOf(
      LedgerEntryEntity(transactionId = "t1", accountId = "a1", signedAmountMinor = -3000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(transactionId = "t2", accountId = "a1", signedAmountMinor = -2000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(transactionId = "t2", accountId = "a2", signedAmountMinor = 2000L, currencyId = bdt.id, entryType = "CREDIT"),
    )
    val balances = AnalyticsCalculator.computeAllAccountBalances(listOf(acc1, acc2), ledger)
    assertEquals(5000L, balances["a1"])
    assertEquals(52000L, balances["a2"])
  }

  @Test
  fun analytics_supportsBudgetRolloverAndMultiCategory() {
    val now = System.currentTimeMillis()
    val budget = BudgetEntity(
      id = "b1",
      name = "Living",
      limitMinor = 10000L,
      currencyId = bdt.id,
      rolloverEnabled = true,
      rolloverCarryMinor = 2500L,
    )
    val txs = listOf(
      TransactionEntity(id = "1", transactionType = TransactionType.EXPENSE.name, amountMinor = 4000L, currencyId = bdt.id, baseAmountMinor = 4000L, accountId = "a1", categoryId = "cat_food", transactionDate = now),
      TransactionEntity(id = "2", transactionType = TransactionType.EXPENSE.name, amountMinor = 1500L, currencyId = bdt.id, baseAmountMinor = 1500L, accountId = "a1", categoryId = "cat_trans", transactionDate = now),
      TransactionEntity(id = "3", transactionType = TransactionType.EXPENSE.name, amountMinor = 9999L, currencyId = bdt.id, baseAmountMinor = 9999L, accountId = "a1", categoryId = "cat_other", transactionDate = now),
    )
    val statuses = AnalyticsCalculator.computeBudgetStatuses(
      budgets = listOf(budget),
      transactions = txs,
      now = now,
      budgetCategories = mapOf("b1" to setOf("cat_food", "cat_trans")),
    )
    assertEquals(12500L, statuses.first().limitMinor)
    assertEquals(5500L, statuses.first().spentMinor)
    assertFalse(statuses.first().isExceeded)
  }

  @Test
  fun analytics_computesTodayHighestDayAndBalanceHistory() {
    val now = System.currentTimeMillis()
    val yesterday = now - 86_400_000L
    val acc = AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 50000L, createdAt = yesterday - 1000L)
    val txs = listOf(
      TransactionEntity(id = "t1", transactionType = TransactionType.EXPENSE.name, amountMinor = 8000L, currencyId = bdt.id, baseAmountMinor = 8000L, accountId = "a1", transactionDate = yesterday),
      TransactionEntity(id = "t2", transactionType = TransactionType.EXPENSE.name, amountMinor = 3000L, currencyId = bdt.id, baseAmountMinor = 3000L, accountId = "a1", transactionDate = now),
    )
    val ledger = listOf(
      LedgerEntryEntity(transactionId = "t1", accountId = "a1", signedAmountMinor = -8000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(transactionId = "t2", accountId = "a1", signedAmountMinor = -3000L, currencyId = bdt.id, entryType = "DEBIT"),
    )
    assertEquals(3000L, AnalyticsCalculator.computeTodayExpenseBaseMinor(txs, now))
    val highest = AnalyticsCalculator.computeHighestExpenseDay(txs, yesterday - 1000L, now + 1000L)
    assertNotNull(highest)
    assertEquals(8000L, highest!!.amountBaseMinor)
    val hist = AnalyticsCalculator.computeAccountBalanceHistory(acc, txs, ledger)
    assertEquals(3, hist.size)
    assertEquals(50000L, hist.first().balanceMinor)
    assertEquals(39000L, hist.last().balanceMinor)
  }

  @Test
  fun categoryHierarchy_enforcesTwoLevelLimitAndTypeMatch() {
    val rootExp = CategoryEntity(id = "c1", parentId = null, name = "Food", type = "EXPENSE")
    val subExp = CategoryEntity(id = "c2", parentId = "c1", name = "Groceries", type = "EXPENSE")
    val map = mapOf(rootExp.id to rootExp, subExp.id to subExp)

    assertNull(AnalyticsCalculator.validateCategoryHierarchy("c3", "c1", "EXPENSE", map))
    assertNotNull(AnalyticsCalculator.validateCategoryHierarchy("c1", "c1", "EXPENSE", map)) // self parent
    assertNotNull(AnalyticsCalculator.validateCategoryHierarchy("c3", "c2", "EXPENSE", map)) // depth > 2
    assertNotNull(AnalyticsCalculator.validateCategoryHierarchy("c3", "c1", "INCOME", map))  // type mismatch
  }

  @Test
  fun voiceParser_extractsBengaliWordMultipliersAndRelativeDates() {
    val en = VoiceParser.parse("Food 250 lunch yesterday bkash")
    assertEquals(TransactionType.EXPENSE, en.type)
    assertEquals("250", en.amountInput)
    assertEquals("Food", en.categoryHint)
    assertEquals("bkash", en.accountHint)
    assertEquals("Yesterday", en.dateLabel)

    val bn = VoiceParser.parse("বেতন ৩৫০০০")
    assertEquals(TransactionType.INCOME, bn.type)
    assertEquals("35000", bn.amountInput)
    assertEquals("Salary", bn.categoryHint)

    val bnMul = VoiceParser.parse("বাজার দুই হাজার")
    assertEquals("2000", bnMul.amountInput)
    assertEquals("Food", bnMul.categoryHint)
  }

  @Test
  fun recurringKey_isDeterministicPerRuleAndDay() {
    val day = DateUtils.dayMillis(2026, 11, 21)
    assertEquals("rule1_20261221", DateUtils.occurrenceKey("rule1", day))
  }

  @Test
  fun calculatorEvaluator_handlesArithmeticPercentAndBengaliDigits() {
    assertEquals("150", com.example.domain.util.CalculatorEvaluator.formatResult("100+50"))
    assertEquals("70", com.example.domain.util.CalculatorEvaluator.formatResult("200-130"))
    assertEquals("250", com.example.domain.util.CalculatorEvaluator.formatResult("১২৫×২"))
    assertEquals("50", com.example.domain.util.CalculatorEvaluator.formatResult("(100+50)÷3"))
    assertEquals("0.15", com.example.domain.util.CalculatorEvaluator.formatResult("15%"))
    assertEquals(null, com.example.domain.util.CalculatorEvaluator.formatResult("10/0"))
  }

  @Test
  fun reportFilterEngine_filtersAndGroupsByCategoryAccountAndStatus() {
    val acc1 = AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = "curr_bdt")
    val acc2 = AccountEntity(id = "a2", name = "Bank", accountType = "BANK", currencyId = "curr_bdt")
    val catFood = CategoryEntity(id = "c_food", parentId = null, name = "Food", nameBn = "খাবার", type = "EXPENSE")
    val catSal = CategoryEntity(id = "c_sal", parentId = null, name = "Salary", nameBn = "বেতন", type = "INCOME")
    val now = System.currentTimeMillis()
    val txs = listOf(
      TransactionEntity(
        id = "t1", transactionType = "EXPENSE", amountMinor = 50000, currencyId = "curr_bdt",
        baseAmountMinor = 50000, accountId = "a1", categoryId = "c_food", transactionDate = now,
        counterparty = "Shwapno", paymentMethod = "Cash", status = "Cleared", tags = "home,groceries",
      ),
      TransactionEntity(
        id = "t2", transactionType = "EXPENSE", amountMinor = 20000, currencyId = "curr_bdt",
        baseAmountMinor = 20000, accountId = "a2", categoryId = "c_food", transactionDate = now,
        counterparty = "Cafe", paymentMethod = "Card", status = "Pending", tags = "lunch",
      ),
      TransactionEntity(
        id = "t3", transactionType = "INCOME", amountMinor = 300000, currencyId = "curr_bdt",
        baseAmountMinor = 300000, accountId = "a2", categoryId = "c_sal", transactionDate = now,
        counterparty = "Employer", paymentMethod = "Bank Transfer", status = "Cleared", tags = "work",
      ),
    )

    val filtered = com.example.domain.service.ReportFilterEngine.filterTransactions(
      txs,
      com.example.domain.service.ReportFilterState(
        period = com.example.domain.model.ReportPeriod.ALL,
        statuses = setOf("Cleared"),
        counterparties = setOf("Shwapno"),
        tags = setOf("groceries"),
      ),
    )
    assertEquals(1, filtered.size)
    assertEquals("t1", filtered.first().id)

    val groupedByAcc = com.example.domain.service.ReportFilterEngine.groupTransactions(
      txs,
      com.example.domain.service.ReportGroupBy.ACCOUNT,
      mapOf("a1" to acc1, "a2" to acc2),
      mapOf("c_food" to catFood, "c_sal" to catSal),
      isBn = false,
    )
    assertEquals(2, groupedByAcc.size)
    val bankRow = groupedByAcc.first { it.key == "a2" }
    assertEquals(300000L, bankRow.incomeBaseMinor)
    assertEquals(20000L, bankRow.expenseBaseMinor)
    assertEquals(280000L, bankRow.netBaseMinor)
  }

  @Test
  fun reportFilterEngine_sortsAndAppliesAllTenCriteria() {
    val base = DateUtils.dayMillis(2026, 11, 10)
    val day1 = base
    val day2 = base + 86_400_000L
    val day3 = base + 2 * 86_400_000L
    val txs = listOf(
      TransactionEntity(
        id = "t1", transactionType = "EXPENSE", amountMinor = 15000, currencyId = "curr_bdt",
        baseAmountMinor = 15000, accountId = "a1", categoryId = "c_food", subcategoryId = "sub_gro",
        transactionDate = day1, createdAt = 1L, counterparty = "Shwapno", paymentMethod = "bKash",
        status = "Cleared", tags = "home,monthly",
      ),
      TransactionEntity(
        id = "t2", transactionType = "EXPENSE", amountMinor = 85000, currencyId = "curr_bdt",
        baseAmountMinor = 85000, accountId = "a1", categoryId = "c_food", subcategoryId = "sub_gro",
        transactionDate = day3, createdAt = 2L, counterparty = "Shwapno", paymentMethod = "bKash",
        status = "Cleared", tags = "home,bulk",
      ),
      TransactionEntity(
        id = "t3", transactionType = "EXPENSE", amountMinor = 40000, currencyId = "curr_bdt",
        baseAmountMinor = 40000, accountId = "a2", categoryId = "c_food", subcategoryId = "sub_din",
        transactionDate = day2, createdAt = 3L, counterparty = "Cafe", paymentMethod = "Card",
        status = "Pending", tags = "friends",
      ),
      TransactionEntity(
        id = "t4", transactionType = "INCOME", amountMinor = 120000, currencyId = "curr_bdt",
        baseAmountMinor = 120000, accountId = "a1", categoryId = "c_sal", subcategoryId = null,
        transactionDate = day2, createdAt = 4L, counterparty = "Employer", paymentMethod = "Bank Transfer",
        status = "Cleared", tags = "work",
      ),
    )

    val allState = com.example.domain.service.ReportFilterState(period = com.example.domain.model.ReportPeriod.ALL)
    assertEquals(
      listOf("t2", "t4", "t3", "t1"),
      com.example.domain.service.ReportFilterEngine.filterTransactions(
        txs,
        allState.copy(sortOrder = com.example.domain.service.ReportSortOrder.DATE_DESC),
      ).map { it.id },
    )
    assertEquals(
      listOf("t1", "t3", "t4", "t2"),
      com.example.domain.service.ReportFilterEngine.filterTransactions(
        txs,
        allState.copy(sortOrder = com.example.domain.service.ReportSortOrder.DATE_ASC),
      ).map { it.id },
    )
    assertEquals(
      listOf("t4", "t2", "t3", "t1"),
      com.example.domain.service.ReportFilterEngine.filterTransactions(
        txs,
        allState.copy(sortOrder = com.example.domain.service.ReportSortOrder.AMOUNT_DESC),
      ).map { it.id },
    )
    assertEquals(
      listOf("t1", "t3", "t2", "t4"),
      com.example.domain.service.ReportFilterEngine.filterTransactions(
        txs,
        allState.copy(sortOrder = com.example.domain.service.ReportSortOrder.AMOUNT_ASC),
      ).map { it.id },
    )

    val fullFilter = com.example.domain.service.ReportFilterState(
      customStart = day1,
      customEnd = day3,
      accountIds = setOf("a1"),
      categoryIds = setOf("c_food"),
      subcategoryIds = setOf("sub_gro"),
      transactionTypes = setOf("EXPENSE"),
      counterparties = setOf("Shwapno"),
      paymentMethods = setOf("bKash"),
      statuses = setOf("Cleared"),
      tags = setOf("bulk"),
      minAmountMinor = 20000L,
      maxAmountMinor = 100000L,
    )
    assertEquals(10, fullFilter.activeFilterCount)
    val matched = com.example.domain.service.ReportFilterEngine.filterTransactions(txs, fullFilter)
    assertEquals(listOf("t2"), matched.map { it.id })
  }

  @Test
  fun categorySelectionHelper_cascadesSubcategoriesAndResetsOnTypeChange() {
    val helper = com.example.domain.util.CategorySelectionHelper
    val cats = listOf(
      CategoryEntity(id = "c_food", parentId = null, name = "Food", nameBn = "খাবার", type = "EXPENSE", sortOrder = 1),
      CategoryEntity(id = "c_trans", parentId = null, name = "Transport", nameBn = "যাতায়াত", type = "EXPENSE", sortOrder = 2),
      CategoryEntity(id = "c_sal", parentId = null, name = "Salary", nameBn = "বেতন", type = "INCOME", sortOrder = 1),
      CategoryEntity(id = "s_gro", parentId = "c_food", name = "Groceries", nameBn = "বাজার", type = "EXPENSE", sortOrder = 1),
      CategoryEntity(id = "s_rest", parentId = "c_food", name = "Restaurant", nameBn = "রেস্টুরেন্ট", type = "EXPENSE", sortOrder = 2),
      CategoryEntity(id = "s_bus", parentId = "c_trans", name = "Bus", nameBn = "বাস", type = "EXPENSE", sortOrder = 1),
      CategoryEntity(id = "s_old", parentId = "c_food", name = "Archived", nameBn = "পুরাতন", type = "EXPENSE", isActive = false),
      CategoryEntity(id = "s_bonus", parentId = "c_sal", name = "Bonus", nameBn = "বোনাস", type = "INCOME", sortOrder = 1),
    )

    assertEquals(listOf("c_food", "c_trans"), helper.parentCategoriesForType(cats, TransactionType.EXPENSE).map { it.id })
    assertEquals(listOf("c_sal"), helper.parentCategoriesForType(cats, TransactionType.INCOME).map { it.id })

    assertEquals(listOf("s_gro", "s_rest"), helper.subcategoriesForParent(cats, "c_food").map { it.id })
    assertTrue(helper.subcategoriesForParent(cats, null).isEmpty())

    // Keeps valid child, clears mismatched or archived child
    assertEquals("s_gro", helper.resolveSubcategoryForParent(cats, "c_food", "s_gro"))
    assertNull(helper.resolveSubcategoryForParent(cats, "c_trans", "s_gro"))
    assertNull(helper.resolveSubcategoryForParent(cats, "c_food", "s_old"))
    assertNull(helper.resolveSubcategoryForParent(cats, null, "s_gro"))

    // Type change resets mismatched parent & child, preserves matching pair
    assertEquals(null to null, helper.resolveSelectionForTypeChange(cats, TransactionType.INCOME, "c_food", "s_gro"))
    assertEquals("c_food" to "s_gro", helper.resolveSelectionForTypeChange(cats, TransactionType.EXPENSE, "c_food", "s_gro"))
    assertEquals(null to null, helper.resolveSelectionForTypeChange(cats, TransactionType.TRANSFER, "c_food", "s_gro"))
  }

  @Test
  fun splitTransactions_allocateAmountsInBreakdownBudgetsAndReports() {
    val now = System.currentTimeMillis()
    val food = CategoryEntity(id = "c_food", parentId = null, name = "Food", nameBn = "খাবার", type = "EXPENSE")
    val gro = CategoryEntity(id = "s_gro", parentId = "c_food", name = "Groceries", nameBn = "বাজার", type = "EXPENSE")
    val trans = CategoryEntity(id = "c_trans", parentId = null, name = "Transport", nameBn = "যাতায়াত", type = "EXPENSE")
    val cats = listOf(food, gro, trans)
    val catMap = cats.associateBy { it.id }

    // ৳1,000 receipt split into ৳600 Food:Groceries + ৳400 Transport
    val tx = TransactionEntity(
      id = "tx_split",
      transactionType = TransactionType.EXPENSE.name,
      amountMinor = 100000L,
      currencyId = bdt.id,
      baseAmountMinor = 100000L,
      accountId = "a1",
      categoryId = "c_food",
      subcategoryId = "s_gro",
      transactionDate = now,
    )
    val splits = listOf(
      TransactionSplitEntity(id = "sp1", transactionId = tx.id, categoryId = "c_food", subcategoryId = "s_gro", amountMinor = 60000L, note = "Milk"),
      TransactionSplitEntity(id = "sp2", transactionId = tx.id, categoryId = "c_trans", subcategoryId = null, amountMinor = 40000L, note = "Rickshaw"),
    )
    val splitsMap = mapOf(tx.id to splits)

    val breakdown = AnalyticsCalculator.computeCategoryBreakdown(
      transactions = listOf(tx),
      categories = cats,
      type = TransactionType.EXPENSE,
      startMillis = now - 1000L,
      endMillis = now + 1000L,
      splitsByTxId = splitsMap,
      currencies = curMap,
      baseCurrency = bdt,
    )
    assertEquals(2, breakdown.size)
    assertEquals(60000L, breakdown.first { it.categoryId == "c_food" }.amountMinor)
    assertEquals(40000L, breakdown.first { it.categoryId == "c_trans" }.amountMinor)

    val transBudget = BudgetEntity(id = "b_trans", name = "Transport", limitMinor = 50000L, currencyId = bdt.id, categoryId = "c_trans")
    val budgetStatuses = AnalyticsCalculator.computeBudgetStatuses(
      budgets = listOf(transBudget),
      transactions = listOf(tx),
      now = now,
      splitsByTxId = splitsMap,
      currencies = curMap,
      baseCurrency = bdt,
    )
    assertEquals(40000L, budgetStatuses.first().spentMinor)

    val filteredTrans = com.example.domain.service.ReportFilterEngine.filterTransactions(
      transactions = listOf(tx),
      filter = com.example.domain.service.ReportFilterState(
        period = com.example.domain.model.ReportPeriod.ALL,
        categoryIds = setOf("c_trans"),
      ),
      splitsByTxId = splitsMap,
    )
    assertEquals(listOf("tx_split"), filteredTrans.map { it.id })

    val grouped = com.example.domain.service.ReportFilterEngine.groupTransactions(
      transactions = listOf(tx),
      groupBy = com.example.domain.service.ReportGroupBy.CATEGORY,
      accounts = emptyMap(),
      categories = catMap,
      isBn = false,
      splitsByTxId = splitsMap,
      currencies = curMap,
      baseCurrency = bdt,
    )
    assertEquals(60000L, grouped.first { it.key == "c_food" }.expenseBaseMinor)
    assertEquals(40000L, grouped.first { it.key == "c_trans" }.expenseBaseMinor)
  }

  @Test
  fun dashboardSummary_convertsForeignCurrencyTransferFeeToBase() {
    val now = System.currentTimeMillis()
    val usdAcc = AccountEntity(id = "a_usd", name = "USD Card", accountType = "CARD", currencyId = usd.id)
    val bdtAcc = AccountEntity(id = "a_bdt", name = "Bank", accountType = "BANK", currencyId = bdt.id)
    // Transfer $100 with $2.00 fee at 120.00 BDT/USD -> fee in base currency = 240.00 BDT (24000 minor)
    val tx = TransactionEntity(
      id = "t_fx",
      transactionType = TransactionType.TRANSFER.name,
      amountMinor = 10000L,
      feeMinor = 200L,
      currencyId = usd.id,
      exchangeRate = "120",
      baseAmountMinor = 1200000L,
      accountId = usdAcc.id,
      destinationAccountId = bdtAcc.id,
      destinationAmountMinor = 1200000L,
      transactionDate = now,
    )
    val summaryAll = com.example.domain.service.ReportFilterEngine.computeDashboardSummary(
      selectedAccountId = null,
      accounts = listOf(usdAcc, bdtAcc),
      accountBalances = emptyMap(),
      ledgerEntries = emptyList(),
      transactions = listOf(tx),
      totalNetWorthBaseMinor = 0L,
      currencies = curMap,
      baseCurrency = bdt,
    )
    assertEquals(24000L, summaryAll.thisMonthExpenseMinor)

    // Scoped to USD account keeps fee in native USD minor units (200)
    val summaryUsd = com.example.domain.service.ReportFilterEngine.computeDashboardSummary(
      selectedAccountId = usdAcc.id,
      accounts = listOf(usdAcc, bdtAcc),
      accountBalances = emptyMap(),
      ledgerEntries = emptyList(),
      transactions = listOf(tx),
      totalNetWorthBaseMinor = 0L,
      currencies = curMap,
      baseCurrency = bdt,
    )
    assertEquals(200L, summaryUsd.thisMonthExpenseMinor)
  }

  @Test
  fun editorSeed_prefillsTransferFieldsAndPreservesSplitsOnDuplicate() {
    val tx = TransactionEntity(
      id = "tx_1",
      transactionType = TransactionType.TRANSFER.name,
      amountMinor = 10000L,
      feeMinor = 250L,
      currencyId = usd.id,
      exchangeRate = "120.5",
      baseAmountMinor = 1205000L,
      accountId = "a_usd",
      destinationAccountId = "a_bdt",
      destinationAmountMinor = 1205000L,
      transactionDate = 1000L,
    )
    val splits = listOf(TransactionSplitEntity(id = "s1", transactionId = tx.id, categoryId = "c_food", amountMinor = 10000L))
    val editSeed = com.example.ui.screens.TransactionEditorSeed.fromTransaction(
      tx = tx,
      decimals = 2,
      duplicate = false,
      splits = splits,
      destDecimals = 2,
    )
    assertEquals("tx_1", editSeed.editingId)
    assertEquals("2.5", editSeed.feeInput)
    assertEquals("12050", editSeed.destAmountInput)
    assertEquals("120.5", editSeed.exchangeRateInput)
    assertEquals(1, editSeed.initialSplits.size)

    val dupSeed = com.example.ui.screens.TransactionEditorSeed.fromTransaction(
      tx = tx,
      decimals = 2,
      duplicate = true,
      splits = splits,
      destDecimals = 2,
    )
    assertNull(dupSeed.editingId)
    assertEquals(1, dupSeed.initialSplits.size)
  }

  @Test
  fun reportDrillDown_filtersAllSummaryMetricsAndGroupBucketsAccurately() {
    val day1 = DateUtils.dayMillis(2026, 11, 10)
    val day2 = DateUtils.dayMillis(2026, 11, 15)
    val acc1 = AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = bdt.id)
    val acc2 = AccountEntity(id = "a2", name = "Bank", accountType = "BANK", currencyId = bdt.id)
    val catFood = CategoryEntity(id = "c_food", parentId = null, name = "Food", nameBn = "খাবার", type = "EXPENSE")
    val subGro = CategoryEntity(id = "s_gro", parentId = "c_food", name = "Groceries", nameBn = "বাজার", type = "EXPENSE")
    val catTrans = CategoryEntity(id = "c_trans", parentId = null, name = "Transport", nameBn = "যাতায়াত", type = "EXPENSE")
    val catSal = CategoryEntity(id = "c_sal", parentId = null, name = "Salary", nameBn = "বেতন", type = "INCOME")
    val accMap = mapOf(acc1.id to acc1, acc2.id to acc2)
    val catMap = mapOf(catFood.id to catFood, subGro.id to subGro, catTrans.id to catTrans, catSal.id to catSal)

    val txs = listOf(
      TransactionEntity(
        id = "tx_inc", transactionType = TransactionType.INCOME.name, amountMinor = 100000L, currencyId = bdt.id,
        baseAmountMinor = 100000L, accountId = "a2", categoryId = "c_sal", transactionDate = day1,
        counterparty = "Employer", paymentMethod = "Wire", status = "Cleared",
      ),
      TransactionEntity(
        id = "tx_exp_split", transactionType = TransactionType.EXPENSE.name, amountMinor = 60000L, currencyId = bdt.id,
        baseAmountMinor = 60000L, accountId = "a1", categoryId = "c_food", subcategoryId = "s_gro", transactionDate = day2,
        counterparty = "Mart", paymentMethod = "Cash", status = "Cleared",
      ),
      TransactionEntity(
        id = "tx_exp_uncat", transactionType = TransactionType.EXPENSE.name, amountMinor = 15000L, currencyId = bdt.id,
        baseAmountMinor = 15000L, accountId = "a1", categoryId = null, transactionDate = day1,
        counterparty = "", paymentMethod = "", status = "Pending",
      ),
      TransactionEntity(
        id = "tx_refund", transactionType = TransactionType.REFUND.name, amountMinor = 5000L, currencyId = bdt.id,
        baseAmountMinor = 5000L, accountId = "a1", categoryId = "c_food", transactionDate = day2,
        counterparty = "Mart", paymentMethod = "Cash", status = "Cleared",
      ),
      TransactionEntity(
        id = "tx_xfer_fee", transactionType = TransactionType.TRANSFER.name, amountMinor = 20000L, feeMinor = 200L,
        currencyId = bdt.id, baseAmountMinor = 20000L, accountId = "a1", destinationAccountId = "a2",
        destinationAmountMinor = 20000L, transactionDate = day2, status = "Cleared",
      ),
      TransactionEntity(
        id = "tx_xfer_nofee", transactionType = TransactionType.TRANSFER.name, amountMinor = 10000L, feeMinor = 0L,
        currencyId = bdt.id, baseAmountMinor = 10000L, accountId = "a1", destinationAccountId = "a2",
        destinationAmountMinor = 10000L, transactionDate = day2, status = "Cleared",
      ),
      TransactionEntity(
        id = "tx_rev", transactionType = TransactionType.EXPENSE.name, amountMinor = 99999L, currencyId = bdt.id,
        baseAmountMinor = 99999L, accountId = "a1", categoryId = "c_food", transactionDate = day2, isReversed = true,
      ),
    )
    val splitsByTx = mapOf(
      "tx_exp_split" to listOf(
        TransactionSplitEntity(id = "sp1", transactionId = "tx_exp_split", categoryId = "c_food", subcategoryId = "s_gro", amountMinor = 40000L),
        TransactionSplitEntity(id = "sp2", transactionId = "tx_exp_split", categoryId = "c_trans", subcategoryId = null, amountMinor = 20000L),
      )
    )

    // Summary KPI drill-downs
    val inc = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.SummaryMetric(com.example.domain.service.ReportSummaryMetric.INCOME),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(listOf("tx_inc"), inc.map { it.id })

    val exp = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.SummaryMetric(com.example.domain.service.ReportSummaryMetric.EXPENSE),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(listOf("tx_exp_split", "tx_exp_uncat", "tx_refund", "tx_xfer_fee"), exp.map { it.id })

    val avg = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.SummaryMetric(com.example.domain.service.ReportSummaryMetric.AVG_DAILY_SPEND),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(exp.map { it.id }, avg.map { it.id })

    val net = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.SummaryMetric(com.example.domain.service.ReportSummaryMetric.NET_CASH_FLOW),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(listOf("tx_inc", "tx_exp_split", "tx_exp_uncat", "tx_refund", "tx_xfer_fee"), net.map { it.id })

    val highest = AnalyticsCalculator.computeHighestExpenseDay(txs, day1 - 1000L, day2 + 1000L)!!
    assertEquals(DateUtils.startOfDay(day2), highest.dayStartMillis)
    val highestDrilled = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.SummaryMetric(
        com.example.domain.service.ReportSummaryMetric.HIGHEST_EXPENSE_DAY,
        dayStartMillis = highest.dayStartMillis,
      ),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(listOf("tx_exp_split"), highestDrilled.map { it.id })

    // Group drill-downs across every ReportGroupBy dimension
    val groupModes = com.example.domain.service.ReportGroupBy.entries
    for (mode in groupModes) {
      val rows = com.example.domain.service.ReportFilterEngine.groupTransactions(
        txs, mode, accMap, catMap, isBn = false, splitsByTxId = splitsByTx, currencies = curMap, baseCurrency = bdt,
      )
      assertTrue("Expected rows for $mode", rows.isNotEmpty())
      for (row in rows) {
        val drilled = com.example.domain.service.ReportFilterEngine.applyDrillDown(
          txs,
          com.example.domain.service.ReportDrillDown.GroupBucket(mode, row.key, row.label),
          accMap, catMap, isBn = false, splitsByTxId = splitsByTx,
        )
        assertTrue("Expected non-empty drill-down for $mode / ${row.key}", drilled.isNotEmpty())
        assertEquals("Exact count parity for $mode / ${row.key}", row.count, drilled.size)
        assertTrue("Reversed tx must stay excluded", drilled.none { it.isReversed })
      }
    }

    // Specifically verify split transaction appears when clicking Transport category group, and Uncategorized works
    val transGroup = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.GroupBucket(com.example.domain.service.ReportGroupBy.CATEGORY, "c_trans", "Transport"),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(listOf("tx_exp_split"), transGroup.map { it.id })

    val uncatGroup = com.example.domain.service.ReportFilterEngine.applyDrillDown(
      txs,
      com.example.domain.service.ReportDrillDown.GroupBucket(com.example.domain.service.ReportGroupBy.CATEGORY, "_none", "Uncategorized"),
      accMap, catMap, false, splitsByTx,
    )
    assertEquals(listOf("tx_exp_uncat", "tx_xfer_fee", "tx_xfer_nofee"), uncatGroup.map { it.id })
  }

  @Test
  fun runningBalance_computesAccountPortfolioAndFilteredBalancesChronologically() {
    val cash = AccountEntity(id = "a_cash", name = "Cash", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 100000L)
    val bank = AccountEntity(id = "a_bank", name = "Bank", accountType = "BANK", currencyId = bdt.id, openingBalanceMinor = 500000L)
    val accounts = listOf(cash, bank)
    val t1 = 1_700_000_000_000L
    val t2 = t1 + 60_000L
    val t3 = t2 + 60_000L
    val t4 = t3 + 60_000L

    val tx1 = TransactionEntity(
      id = "r_exp", transactionType = TransactionType.EXPENSE.name, amountMinor = 20000L, currencyId = bdt.id,
      baseAmountMinor = 20000L, accountId = cash.id, categoryId = "c_food", transactionDate = t1,
    )
    val tx2 = TransactionEntity(
      id = "r_inc", transactionType = TransactionType.INCOME.name, amountMinor = 100000L, currencyId = bdt.id,
      baseAmountMinor = 100000L, accountId = bank.id, categoryId = "c_sal", transactionDate = t2,
    )
    val tx3 = TransactionEntity(
      id = "r_xfer", transactionType = TransactionType.TRANSFER.name, amountMinor = 50000L, feeMinor = 2000L,
      currencyId = bdt.id, baseAmountMinor = 50000L, accountId = bank.id, destinationAccountId = cash.id,
      destinationAmountMinor = 50000L, transactionDate = t3,
    )
    val tx4Rev = TransactionEntity(
      id = "r_exp_rev", transactionType = TransactionType.EXPENSE.name, amountMinor = 10000L, currencyId = bdt.id,
      baseAmountMinor = 10000L, accountId = cash.id, categoryId = "c_food", transactionDate = t4, isReversed = true,
    )
    val ledger = listOf(
      LedgerEntryEntity(id = "l1", transactionId = tx1.id, accountId = cash.id, signedAmountMinor = -20000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(id = "l2", transactionId = tx2.id, accountId = bank.id, signedAmountMinor = 100000L, currencyId = bdt.id, entryType = "CREDIT"),
      LedgerEntryEntity(id = "l3", transactionId = tx3.id, accountId = bank.id, signedAmountMinor = -50000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(id = "l4", transactionId = tx3.id, accountId = bank.id, signedAmountMinor = -2000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(id = "l5", transactionId = tx3.id, accountId = cash.id, signedAmountMinor = 50000L, currencyId = bdt.id, entryType = "CREDIT"),
      // Compensating entries for reversed tx4Rev at same timestamp or via reversal
      LedgerEntryEntity(id = "l6", transactionId = tx4Rev.id, accountId = cash.id, signedAmountMinor = -10000L, currencyId = bdt.id, entryType = "DEBIT"),
      LedgerEntryEntity(id = "l7", transactionId = tx4Rev.id, accountId = cash.id, signedAmountMinor = 10000L, currencyId = bdt.id, entryType = "CREDIT"),
    )

    // Pass unsorted (DATE_DESC) to verify chronological calculation
    val snapshots = AnalyticsCalculator.computeLedgerRunningBalances(
      accounts = accounts,
      transactions = listOf(tx4Rev, tx3, tx2, tx1),
      ledgerEntries = ledger,
      currencies = curMap,
      baseCurrency = bdt,
      latestRateLookup = { _, _ -> null },
    )

    // After tx1: Cash = 80,000, Total = 580,000
    assertEquals(80000L, snapshots[tx1.id]!!.sourceAccountBalanceMinor)
    assertEquals(580000L, snapshots[tx1.id]!!.totalNetWorthBaseMinor)

    // After tx2: Bank = 600,000, Total = 680,000
    assertEquals(600000L, snapshots[tx2.id]!!.sourceAccountBalanceMinor)
    assertEquals(680000L, snapshots[tx2.id]!!.totalNetWorthBaseMinor)

    // After tx3 transfer (Bank -> Cash + fee): Bank = 548,000, Cash = 130,000, Total = 678,000
    assertEquals(548000L, snapshots[tx3.id]!!.sourceAccountBalanceMinor)
    assertEquals(130000L, snapshots[tx3.id]!!.destinationAccountBalanceMinor)
    assertEquals(678000L, snapshots[tx3.id]!!.totalNetWorthBaseMinor)

    // After tx4Rev (neutralized): Cash remains 130,000, Total remains 678,000
    assertEquals(130000L, snapshots[tx4Rev.id]!!.sourceAccountBalanceMinor)
    assertEquals(678000L, snapshots[tx4Rev.id]!!.totalNetWorthBaseMinor)

    // Filtered running balance (DATE_DESC input still accumulates chronologically and skips reversed tx)
    val filteredRun = AnalyticsCalculator.computeFilteredRunningBalance(
      filteredTransactions = listOf(tx4Rev, tx2, tx1),
      typeFilter = null,
      ledgerEntries = ledger,
      currencies = curMap,
      baseCurrency = bdt,
    )
    assertEquals(-20000L, filteredRun[tx1.id])
    assertEquals(80000L, filteredRun[tx2.id])
    assertEquals(80000L, filteredRun[tx4Rev.id])
  }

  @Test
  fun dateUtils_utcPickerConversionsPreserveCalendarDayInNegativeTimezone() {
    val prevTz = java.util.TimeZone.getDefault()
    try {
      java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
      val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        set(2026, java.util.Calendar.MARCH, 15, 0, 0, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }
      val utcPickerMillis = utcCal.timeInMillis

      val localStart = DateUtils.utcDateMillisToLocalStartOfDay(utcPickerMillis)
      val localEnd = DateUtils.utcDateMillisToLocalEndOfDay(utcPickerMillis)
      val startCal = java.util.Calendar.getInstance().apply { timeInMillis = localStart }
      assertEquals(2026, startCal.get(java.util.Calendar.YEAR))
      assertEquals(java.util.Calendar.MARCH, startCal.get(java.util.Calendar.MONTH))
      assertEquals(15, startCal.get(java.util.Calendar.DAY_OF_MONTH))
      assertEquals(0, startCal.get(java.util.Calendar.HOUR_OF_DAY))
      assertEquals(0, startCal.get(java.util.Calendar.MINUTE))

      val endCal = java.util.Calendar.getInstance().apply { timeInMillis = localEnd }
      assertEquals(15, endCal.get(java.util.Calendar.DAY_OF_MONTH))
      assertEquals(23, endCal.get(java.util.Calendar.HOUR_OF_DAY))
      assertEquals(59, endCal.get(java.util.Calendar.MINUTE))

      val existingAt1435 = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.JANUARY, 1, 14, 35, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }.timeInMillis
      val preserved = DateUtils.utcDateMillisPreservingTime(utcPickerMillis, existingAt1435)
      val presCal = java.util.Calendar.getInstance().apply { timeInMillis = preserved }
      assertEquals(15, presCal.get(java.util.Calendar.DAY_OF_MONTH))
      assertEquals(14, presCal.get(java.util.Calendar.HOUR_OF_DAY))
      assertEquals(35, presCal.get(java.util.Calendar.MINUTE))

      assertEquals(utcPickerMillis, DateUtils.localMillisToUtcDatePickerMillis(preserved))
    } finally {
      java.util.TimeZone.setDefault(prevTz)
    }
  }

  @Test
  fun moneyMath_respectsCustomDecimalAndThousandSeparators() {
    assertEquals(
      123456L,
      MoneyMath.parseToMinorUnits("1.234,56", decimalPlaces = 2, decimalSeparator = ",", thousandSeparator = "."),
    )
    assertEquals(
      12345L,
      MoneyMath.parseToMinorUnits("১২৩,৪৫", decimalPlaces = 2, decimalSeparator = ",", thousandSeparator = "."),
    )
    assertEquals(
      123450L,
      MoneyMath.parseToMinorUnits("1,234.50", decimalPlaces = 2, decimalSeparator = ".", thousandSeparator = ","),
    )
  }

  @Test
  fun analytics_resolveRateHandlesDirectInverseAndTriangulatedRates() {
    val eur = CurrencyEntity(id = "curr_eur", code = "EUR", name = "Euro", symbol = "€", decimalPlaces = 2)
    val rates = listOf(
      CurrencyRateEntity(id = "r1", fromCurrencyId = usd.id, toCurrencyId = bdt.id, rate = "120"),
      CurrencyRateEntity(id = "r2", fromCurrencyId = eur.id, toCurrencyId = bdt.id, rate = "132"),
    )
    assertEquals("1", AnalyticsCalculator.resolveRate(bdt.id, bdt.id, rates, bdt.id))
    assertEquals("120", AnalyticsCalculator.resolveRate(usd.id, bdt.id, rates, bdt.id))
    // Inverse: BDT -> USD = 1 / 120 = 0.008333...
    val inv = AnalyticsCalculator.resolveRate(bdt.id, usd.id, rates, bdt.id)!!.toBigDecimal()
    assertTrue(inv > java.math.BigDecimal("0.0083") && inv < java.math.BigDecimal("0.0084"))
    // Triangulated via base BDT: EUR -> USD = 132 / 120 = 1.1
    val tri = AnalyticsCalculator.resolveRate(eur.id, usd.id, rates, bdt.id)!!.toBigDecimal()
    assertEquals(0, tri.compareTo(java.math.BigDecimal("1.1")))
  }
}

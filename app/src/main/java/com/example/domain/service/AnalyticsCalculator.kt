package com.example.domain.service

import com.example.data.local.AccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.domain.model.BudgetPeriod
import com.example.domain.model.TransactionType
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath

data class CategoryBreakdownItem(
  val categoryId: String,
  val name: String,
  val nameBn: String,
  val colorHex: Long,
  val iconKey: String,
  val amountMinor: Long,
  val percent: Float,
  val subcategories: List<SubcategoryBreakdownItem> = emptyList(),
)

data class SubcategoryBreakdownItem(
  val subcategoryId: String,
  val name: String,
  val nameBn: String,
  val amountMinor: Long,
  val percentOfParent: Float,
)

data class BudgetStatus(
  val budget: BudgetEntity,
  val spentMinor: Long,
  val limitMinor: Long,
  val ratio: Float,
  val isOverThreshold: Boolean,
  val isExceeded: Boolean,
)

data class PeriodSummary(
  val incomeBaseMinor: Long,
  val expenseBaseMinor: Long,
  val refundBaseMinor: Long,
  val netExpenseBaseMinor: Long,
  val netCashFlowBaseMinor: Long,
  val savingsRatePercent: Int,
  val avgDailyExpenseBaseMinor: Long,
)

data class CashFlowBucket(
  val label: String,
  val incomeMinor: Long,
  val expenseMinor: Long,
)

/**
 * Pure domain calculation engine. Zero Android/Compose dependencies.
 * Balances are ALWAYS derived from authoritative opening balance + signed ledger entries.
 */
object AnalyticsCalculator {

  fun computeAccountBalance(account: AccountEntity, ledgerEntries: List<LedgerEntryEntity>): Long {
    var sum = account.openingBalanceMinor
    for (entry in ledgerEntries) {
      if (entry.accountId == account.id) {
        sum += entry.signedAmountMinor
      }
    }
    return sum
  }

  fun computeAllAccountBalances(
    accounts: List<AccountEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
  ): Map<String, Long> {
    val sums = mutableMapOf<String, Long>()
    for (acc in accounts) {
      sums[acc.id] = acc.openingBalanceMinor
    }
    for (entry in ledgerEntries) {
      sums[entry.accountId] = (sums[entry.accountId] ?: 0L) + entry.signedAmountMinor
    }
    return sums
  }

  private fun resolveDirectOrInverse(
    fromId: String,
    toId: String,
    latestRateLookup: (fromId: String, toId: String) -> String?,
  ): java.math.BigDecimal? {
    if (fromId == toId) return java.math.BigDecimal.ONE
    latestRateLookup(fromId, toId)?.let { raw ->
      MoneyMath.parsePositiveRate(raw)?.let { return it }
    }
    latestRateLookup(toId, fromId)?.let { revRaw ->
      MoneyMath.parsePositiveRate(revRaw)?.let { bd ->
        if (bd > java.math.BigDecimal.ZERO) {
          return java.math.BigDecimal.ONE.divide(bd, 16, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros()
        }
      }
    }
    return null
  }

  /**
   * Resolves an FX rate from [fromId] to [toId], checking direct rate, inverse rate,
   * and triangulation through [baseCurrencyId] (or any available bridge currency).
   */
  fun resolveRate(
    fromId: String,
    toId: String,
    baseCurrencyId: String? = null,
    latestRateLookup: (fromId: String, toId: String) -> String?,
  ): String? {
    if (fromId == toId) return "1"
    resolveDirectOrInverse(fromId, toId, latestRateLookup)?.let {
      return it.setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
    }
    if (!baseCurrencyId.isNullOrBlank() && baseCurrencyId != fromId && baseCurrencyId != toId) {
      val leg1 = resolveDirectOrInverse(fromId, baseCurrencyId, latestRateLookup)
      val leg2 = resolveDirectOrInverse(baseCurrencyId, toId, latestRateLookup)
      if (leg1 != null && leg2 != null) {
        return leg1.multiply(leg2).setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
      }
    }
    return null
  }

  fun resolveRate(
    fromId: String,
    toId: String,
    rates: List<CurrencyRateEntity>,
    baseCurrencyId: String? = null,
  ): String? {
    if (fromId == toId) return "1"
    val ordered = rates.sortedByDescending { it.effectiveDate }
    val lookup: (String, String) -> String? = { f, t ->
      ordered.firstOrNull { it.fromCurrencyId == f && it.toCurrencyId == t }?.rate
    }
    resolveRate(fromId, toId, baseCurrencyId, lookup)?.let { return it }
    val bridges = ordered.flatMap { listOf(it.fromCurrencyId, it.toCurrencyId) }.distinct()
    for (bridge in bridges) {
      if (bridge == fromId || bridge == toId) continue
      val leg1 = resolveDirectOrInverse(fromId, bridge, lookup)
      val leg2 = resolveDirectOrInverse(bridge, toId, lookup)
      if (leg1 != null && leg2 != null) {
        return leg1.multiply(leg2).setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
      }
    }
    return null
  }

  fun computeTotalNetWorthBase(
    accounts: List<AccountEntity>,
    balances: Map<String, Long>,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
    latestRateLookup: (fromId: String, toId: String) -> String?,
  ): Long {
    var total = 0L
    for (acc in accounts) {
      if (!acc.isActive) continue
      val bal = balances[acc.id] ?: 0L
      if (acc.currencyId == baseCurrency.id) {
        total += bal
      } else {
        val fromCur = currencies[acc.currencyId] ?: continue
        val rate = resolveRate(acc.currencyId, baseCurrency.id, baseCurrency.id, latestRateLookup) ?: "1"
        total += MoneyMath.convertMinorUnits(bal, fromCur.decimalPlaces, baseCurrency.decimalPlaces, rate)
      }
    }
    return total
  }

  /**
   * Computes income, expense, refund, net cash flow, savings rate, and avg daily spend.
   * Rules:
   * - TRANSFER and DEBT_PRINCIPAL are excluded from income and expense.
   * - Reversed transactions are excluded (their reversal entry neutralizes the ledger).
   * - Fee on a transfer is tracked as expense (base currency approximation via transaction rate).
   * - REFUND offsets expense to show accurate net expense.
   */
  fun computePeriodSummary(
    transactions: List<TransactionEntity>,
    startMillis: Long,
    endMillis: Long,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
  ): PeriodSummary {
    var income = 0L
    var expense = 0L
    var refunds = 0L
    for (tx in transactions) {
      if (tx.deletedAt != null || tx.isReversed) continue
      if (tx.transactionDate < startMillis || tx.transactionDate > endMillis) continue
      when (tx.transactionType) {
        TransactionType.INCOME.name -> income += tx.baseAmountMinor
        TransactionType.EXPENSE.name -> expense += tx.baseAmountMinor
        TransactionType.REFUND.name -> refunds += tx.baseAmountMinor
        TransactionType.TRANSFER.name -> {
          if (tx.feeMinor > 0L) {
            val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
            expense += MoneyMath.convertMinorUnits(tx.feeMinor, fromDec, baseCurrency.decimalPlaces, tx.exchangeRate)
          }
        }
        else -> Unit // ADJUSTMENT, DEBT_PRINCIPAL excluded from operating income/expense
      }
    }
    val netExpense = (expense - refunds).coerceAtLeast(0L)
    val netCashFlow = income + refunds - expense
    val savingsRate = if (income > 0L) {
      (((income - netExpense) * 100L) / income).toInt().coerceIn(-100, 100)
    } else 0
    val days = DateUtils.daysElapsedInPeriod(startMillis, endMillis)
    val avgDaily = if (days > 0) netExpense / days else 0L
    return PeriodSummary(
      incomeBaseMinor = income,
      expenseBaseMinor = expense,
      refundBaseMinor = refunds,
      netExpenseBaseMinor = netExpense,
      netCashFlowBaseMinor = netCashFlow,
      savingsRatePercent = savingsRate,
      avgDailyExpenseBaseMinor = avgDaily,
    )
  }

  fun splitBaseAmountMinor(
    tx: TransactionEntity,
    splitAmountMinor: Long,
    currencies: Map<String, CurrencyEntity> = emptyMap(),
    baseCurrency: CurrencyEntity? = null,
  ): Long {
    if (baseCurrency != null && tx.currencyId == baseCurrency.id) return splitAmountMinor
    val fromCur = currencies[tx.currencyId]
    if (baseCurrency != null && fromCur != null) {
      return MoneyMath.convertMinorUnits(splitAmountMinor, fromCur.decimalPlaces, baseCurrency.decimalPlaces, tx.exchangeRate)
    }
    return if (tx.amountMinor > 0L && tx.baseAmountMinor != tx.amountMinor) {
      MoneyMath.convertMinorUnits(splitAmountMinor, 2, 2, tx.exchangeRate)
    } else {
      splitAmountMinor
    }
  }

  fun computeCategoryBreakdown(
    transactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    type: TransactionType,
    startMillis: Long,
    endMillis: Long,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
    currencies: Map<String, CurrencyEntity> = emptyMap(),
    baseCurrency: CurrencyEntity? = null,
  ): List<CategoryBreakdownItem> {
    val catMap = categories.associateBy { it.id }
    val parentTotals = mutableMapOf<String, Long>()
    val subTotals = mutableMapOf<String, MutableMap<String, Long>>()

    for (tx in transactions) {
      if (tx.deletedAt != null || tx.isReversed) continue
      if (tx.transactionType != type.name) continue
      if (tx.transactionDate < startMillis || tx.transactionDate > endMillis) continue
      val splits = splitsByTxId[tx.id].orEmpty()
      if (splits.isNotEmpty()) {
        for (sp in splits) {
          val amt = splitBaseAmountMinor(tx, sp.amountMinor, currencies, baseCurrency)
          val parentId = sp.categoryId ?: "uncategorized"
          parentTotals[parentId] = (parentTotals[parentId] ?: 0L) + amt
          val subId = sp.subcategoryId
          if (subId != null) {
            val m = subTotals.getOrPut(parentId) { mutableMapOf() }
            m[subId] = (m[subId] ?: 0L) + amt
          }
        }
      } else {
        val parentId = tx.categoryId ?: "uncategorized"
        parentTotals[parentId] = (parentTotals[parentId] ?: 0L) + tx.baseAmountMinor
        val subId = tx.subcategoryId
        if (subId != null) {
          val m = subTotals.getOrPut(parentId) { mutableMapOf() }
          m[subId] = (m[subId] ?: 0L) + tx.baseAmountMinor
        }
      }
    }
    val grandTotal = parentTotals.values.sum().coerceAtLeast(1L)
    return parentTotals.entries
      .sortedByDescending { it.value }
      .map { (parentId, amount) ->
        val parent = catMap[parentId]
        val subs = subTotals[parentId].orEmpty().entries
          .sortedByDescending { it.value }
          .map { (sId, sAmt) ->
            val sub = catMap[sId]
            SubcategoryBreakdownItem(
              subcategoryId = sId,
              name = sub?.name ?: "Other",
              nameBn = sub?.nameBn ?: "অন্যান্য",
              amountMinor = sAmt,
              percentOfParent = if (amount > 0L) sAmt.toFloat() / amount.toFloat() else 0f,
            )
          }
        CategoryBreakdownItem(
          categoryId = parentId,
          name = parent?.name ?: "Uncategorized",
          nameBn = parent?.nameBn ?: "অশ্রেণিকৃত",
          colorHex = parent?.colorHex ?: 0xFF64748B,
          iconKey = parent?.iconKey ?: "category",
          amountMinor = amount,
          percent = amount.toFloat() / grandTotal.toFloat(),
          subcategories = subs,
        )
      }
  }

  fun computeBudgetStatuses(
    budgets: List<BudgetEntity>,
    transactions: List<TransactionEntity>,
    now: Long = System.currentTimeMillis(),
    budgetCategories: Map<String, Set<String>> = emptyMap(),
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
    currencies: Map<String, CurrencyEntity> = emptyMap(),
    baseCurrency: CurrencyEntity? = null,
    latestRateLookup: (fromId: String, toId: String) -> String? = { _, _ -> null },
  ): List<BudgetStatus> {
    fun amountInBudgetCurrency(tx: TransactionEntity, rawMinor: Long, budgetCurrencyId: String): Long {
      if (tx.currencyId == budgetCurrencyId) return rawMinor
      val baseId = baseCurrency?.id
      val baseAmt = if (rawMinor == tx.amountMinor) tx.baseAmountMinor else splitBaseAmountMinor(tx, rawMinor, currencies, baseCurrency)
      if (baseId == null || budgetCurrencyId == baseId) return baseAmt
      val bCur = currencies[budgetCurrencyId] ?: return baseAmt
      val fromDec = baseCurrency.decimalPlaces
      val directOrInverse = resolveRate(baseId, budgetCurrencyId, baseId, latestRateLookup)
      if (directOrInverse != null) {
        return MoneyMath.convertMinorUnits(baseAmt, fromDec, bCur.decimalPlaces, directOrInverse)
      }
      return baseAmt
    }

    return budgets.filter { it.isActive }.map { b ->
      val period = runCatching { BudgetPeriod.valueOf(b.period) }.getOrDefault(BudgetPeriod.MONTHLY)
      val (start, end) = DateUtils.budgetPeriodBounds(period, b.startDate, b.endDate, now)
      val multiCats = budgetCategories[b.id].orEmpty()
      var spent = 0L
      for (tx in transactions) {
        if (tx.deletedAt != null || tx.isReversed) continue
        if (tx.transactionType != TransactionType.EXPENSE.name && tx.transactionType != TransactionType.REFUND.name) continue
        if (tx.transactionDate < start || tx.transactionDate > end) continue
        val sign = if (tx.transactionType == TransactionType.REFUND.name) -1L else 1L
        val splits = splitsByTxId[tx.id].orEmpty()
        if (splits.isNotEmpty()) {
          for (sp in splits) {
            val matchesCat = when {
              multiCats.isNotEmpty() -> sp.categoryId != null && multiCats.contains(sp.categoryId)
              b.categoryId != null -> sp.categoryId == b.categoryId
              else -> true
            }
            val matchesSub = multiCats.isNotEmpty() || b.subcategoryId == null || sp.subcategoryId == b.subcategoryId
            if (matchesCat && matchesSub) {
              spent += sign * amountInBudgetCurrency(tx, sp.amountMinor, b.currencyId)
            }
          }
        } else {
          val matchesCat = when {
            multiCats.isNotEmpty() -> tx.categoryId != null && multiCats.contains(tx.categoryId)
            b.categoryId != null -> tx.categoryId == b.categoryId
            else -> true
          }
          val matchesSub = multiCats.isNotEmpty() || b.subcategoryId == null || tx.subcategoryId == b.subcategoryId
          if (matchesCat && matchesSub) {
            spent += sign * amountInBudgetCurrency(tx, tx.amountMinor, b.currencyId)
          }
        }
      }
      spent = spent.coerceAtLeast(0L)
      val effectiveLimit = (b.limitMinor + if (b.rolloverEnabled) b.rolloverCarryMinor else 0L).coerceAtLeast(0L)
      val ratio = if (effectiveLimit > 0L) spent.toFloat() / effectiveLimit.toFloat() else 0f
      val pct = (ratio * 100f).toInt()
      BudgetStatus(
        budget = b,
        spentMinor = spent,
        limitMinor = effectiveLimit,
        ratio = ratio.coerceAtLeast(0f),
        isOverThreshold = pct >= b.warningThreshold,
        isExceeded = spent > effectiveLimit,
      )
    }
  }

  fun computeTodayExpenseBaseMinor(
    transactions: List<TransactionEntity>,
    now: Long = System.currentTimeMillis(),
    currencies: Map<String, CurrencyEntity> = emptyMap(),
    baseCurrency: CurrencyEntity? = null,
  ): Long {
    val start = DateUtils.startOfDay(now)
    val end = DateUtils.endOfDay(now)
    var total = 0L
    for (tx in transactions) {
      if (tx.deletedAt != null || tx.isReversed) continue
      if (tx.transactionDate < start || tx.transactionDate > end) continue
      when (tx.transactionType) {
        TransactionType.EXPENSE.name -> total += tx.baseAmountMinor
        TransactionType.REFUND.name -> total -= tx.baseAmountMinor
        TransactionType.TRANSFER.name -> if (tx.feeMinor > 0L) {
          val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency?.decimalPlaces ?: 2
          val toDec = baseCurrency?.decimalPlaces ?: fromDec
          total += MoneyMath.convertMinorUnits(tx.feeMinor, fromDec, toDec, tx.exchangeRate)
        }
      }
    }
    return total.coerceAtLeast(0L)
  }

  data class HighestExpenseDay(val dayStartMillis: Long, val amountBaseMinor: Long)

  fun computeHighestExpenseDay(
    transactions: List<TransactionEntity>,
    startMillis: Long,
    endMillis: Long,
  ): HighestExpenseDay? {
    val totals = mutableMapOf<Long, Long>()
    for (tx in transactions) {
      if (tx.deletedAt != null || tx.isReversed) continue
      if (tx.transactionType != TransactionType.EXPENSE.name) continue
      if (tx.transactionDate < startMillis || tx.transactionDate > endMillis) continue
      val day = DateUtils.startOfDay(tx.transactionDate)
      totals[day] = (totals[day] ?: 0L) + tx.baseAmountMinor
    }
    val best = totals.maxByOrNull { it.value } ?: return null
    return HighestExpenseDay(best.key, best.value)
  }

  data class BalanceHistoryPoint(val dateMillis: Long, val balanceMinor: Long)

  fun computeAccountBalanceHistory(
    account: AccountEntity,
    transactions: List<TransactionEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
    points: Int = 8,
  ): List<BalanceHistoryPoint> {
    val txDates = transactions.associate { it.id to it.transactionDate }
    val accEntries = ledgerEntries
      .filter { it.accountId == account.id }
      .sortedBy { txDates[it.transactionId] ?: it.createdAt }
    if (accEntries.isEmpty()) {
      return listOf(BalanceHistoryPoint(account.createdAt, account.openingBalanceMinor))
    }
    var running = account.openingBalanceMinor
    val all = mutableListOf(BalanceHistoryPoint(account.createdAt, running))
    for (e in accEntries) {
      running += e.signedAmountMinor
      all.add(BalanceHistoryPoint(txDates[e.transactionId] ?: e.createdAt, running))
    }
    return if (all.size <= points) all else all.takeLast(points)
  }

  data class TxRunningBalanceSnapshot(
    val sourceAccountBalanceMinor: Long,
    val destinationAccountBalanceMinor: Long?,
    val totalNetWorthBaseMinor: Long,
  )

  /**
   * Computes chronological post-transaction running balances per account and total portfolio net worth.
   * Always runs in true chronological ledger order (transactionDate -> createdAt -> id) regardless of UI sort order.
   */
  fun computeLedgerRunningBalances(
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
    latestRateLookup: (fromId: String, toId: String) -> String?,
  ): Map<String, TxRunningBalanceSnapshot> {
    if (transactions.isEmpty()) return emptyMap()
    val running = mutableMapOf<String, Long>()
    for (acc in accounts) {
      running[acc.id] = acc.openingBalanceMinor
    }
    val entriesByTx = ledgerEntries.groupBy { it.transactionId }
    val ordered = transactions
      .filter { it.deletedAt == null }
      .sortedWith(compareBy<TransactionEntity> { it.transactionDate }.thenBy { it.createdAt }.thenBy { it.id })

    val result = HashMap<String, TxRunningBalanceSnapshot>(ordered.size)
    for (tx in ordered) {
      val txEntries = entriesByTx[tx.id].orEmpty()
      for (entry in txEntries) {
        running[entry.accountId] = (running[entry.accountId] ?: 0L) + entry.signedAmountMinor
      }
      val srcBal = running[tx.accountId] ?: 0L
      val destBal = tx.destinationAccountId?.let { running[it] ?: 0L }
      val totalBase = computeTotalNetWorthBase(
        accounts = accounts,
        balances = running,
        currencies = currencies,
        baseCurrency = baseCurrency,
        latestRateLookup = latestRateLookup,
      )
      result[tx.id] = TxRunningBalanceSnapshot(
        sourceAccountBalanceMinor = srcBal,
        destinationAccountBalanceMinor = destBal,
        totalNetWorthBaseMinor = totalBase,
      )
    }
    return result
  }

  /**
   * Computes chronological cumulative net balance across a non-account-filtered transaction subset.
   * Reversed transactions do not change the cumulative total.
   */
  fun computeFilteredRunningBalance(
    filteredTransactions: List<TransactionEntity>,
    typeFilter: TransactionType?,
    ledgerEntries: List<LedgerEntryEntity>,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
    latestRateLookup: (fromId: String, toId: String) -> String? = { _, _ -> null },
  ): Map<String, Long> {
    if (filteredTransactions.isEmpty()) return emptyMap()
    val entriesByTx = ledgerEntries.groupBy { it.transactionId }
    val ordered = filteredTransactions
      .filter { it.deletedAt == null }
      .sortedWith(compareBy<TransactionEntity> { it.transactionDate }.thenBy { it.createdAt }.thenBy { it.id })
    var cumulative = 0L
    val out = HashMap<String, Long>(ordered.size)
    for (tx in ordered) {
      if (!tx.isReversed) {
        val type = runCatching { TransactionType.valueOf(tx.transactionType) }.getOrNull()
        val delta = when (type) {
          TransactionType.INCOME, TransactionType.REFUND -> tx.baseAmountMinor
          TransactionType.EXPENSE -> -tx.baseAmountMinor
          TransactionType.TRANSFER -> {
            if (typeFilter == TransactionType.TRANSFER) {
              tx.baseAmountMinor
            } else if (tx.feeMinor > 0L) {
              val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
              -MoneyMath.convertMinorUnits(tx.feeMinor, fromDec, baseCurrency.decimalPlaces, tx.exchangeRate)
            } else {
              0L
            }
          }
          TransactionType.ADJUSTMENT, TransactionType.DEBT_PRINCIPAL -> {
            entriesByTx[tx.id].orEmpty().sumOf { e ->
              when {
                e.currencyId == baseCurrency.id -> e.signedAmountMinor
                e.currencyId == tx.currencyId -> {
                  val fromDec = currencies[e.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
                  MoneyMath.convertMinorUnits(e.signedAmountMinor, fromDec, baseCurrency.decimalPlaces, tx.exchangeRate)
                }
                else -> {
                  val fromDec = currencies[e.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
                  val rate = resolveRate(e.currencyId, baseCurrency.id, baseCurrency.id, latestRateLookup) ?: "1"
                  MoneyMath.convertMinorUnits(e.signedAmountMinor, fromDec, baseCurrency.decimalPlaces, rate)
                }
              }
            }
          }
          null -> 0L
        }
        cumulative += delta
      }
      out[tx.id] = cumulative
    }
    return out
  }

  fun computeMonthlyTrend(
    transactions: List<TransactionEntity>,
    monthsBack: Int = 6,
    isBn: Boolean = false,
  ): List<CashFlowBucket> {
    val nowCal = java.util.Calendar.getInstance()
    val buckets = mutableListOf<CashFlowBucket>()
    for (offset in monthsBack - 1 downTo 0) {
      val cal = (nowCal.clone() as java.util.Calendar).apply {
        add(java.util.Calendar.MONTH, -offset)
        set(java.util.Calendar.DAY_OF_MONTH, 1)
      }
      val start = DateUtils.startOfDay(cal.timeInMillis)
      cal.set(java.util.Calendar.DAY_OF_MONTH, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
      val end = DateUtils.endOfDay(cal.timeInMillis)
      var inc = 0L
      var exp = 0L
      for (tx in transactions) {
        if (tx.deletedAt != null || tx.isReversed) continue
        if (tx.transactionDate < start || tx.transactionDate > end) continue
        when (tx.transactionType) {
          TransactionType.INCOME.name -> inc += tx.baseAmountMinor
          TransactionType.EXPENSE.name -> exp += tx.baseAmountMinor
        }
      }
      val locale = if (isBn) java.util.Locale("bn", "BD") else java.util.Locale.ENGLISH
      val label = java.text.SimpleDateFormat("MMM", locale).format(cal.time)
      buckets.add(CashFlowBucket(label = label, incomeMinor = inc, expenseMinor = exp))
    }
    return buckets
  }

  /**
   * Validates 2-level category hierarchy rule:
   * - Cannot parent to itself
   * - Parent must exist and must be a root category (parentId == null)
   * - Parent must have matching transaction type (INCOME/EXPENSE)
   */
  fun validateCategoryHierarchy(
    categoryId: String?,
    parentId: String?,
    type: String,
    existingCategories: Map<String, CategoryEntity>,
  ): String? {
    if (parentId == null) return null
    if (categoryId != null && categoryId == parentId) {
      return "A category cannot be its own parent."
    }
    val parent = existingCategories[parentId] ?: return "Selected parent category does not exist."
    if (parent.parentId != null) {
      return "Maximum hierarchy depth is 2 levels (parent → subcategory)."
    }
    if (parent.type != type) {
      return "Subcategory type must match its parent category type."
    }
    return null
  }
}

package com.example.domain.service

import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TransactionType
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportGroupBy(val labelEn: String, val labelBn: String) {
  CATEGORY("Category", "ক্যাটাগরি"),
  SUBCATEGORY("Subcategory", "সাবক্যাটাগরি"),
  ACCOUNT("Account", "অ্যাকাউন্ট"),
  DAY("Day", "দিন"),
  WEEK("Week", "সপ্তাহ"),
  MONTH("Month", "মাস"),
  PAYEE("Payee/Payer", "প্রাপক/দাতা"),
  PAYMENT_METHOD("Payment", "মাধ্যম"),
  STATUS("Status", "অবস্থা");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class ReportSortOrder(val labelEn: String, val labelBn: String) {
  DATE_DESC("Newest", "নতুন→পুরাতন"),
  DATE_ASC("Oldest", "পুরাতন→নতুন"),
  AMOUNT_DESC("Highest", "বেশি→কম"),
  AMOUNT_ASC("Lowest", "কম→বেশি");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class ReportSummaryMetric {
  INCOME,
  EXPENSE,
  AVG_DAILY_SPEND,
  NET_CASH_FLOW,
  HIGHEST_EXPENSE_DAY;

  fun label(isBn: Boolean): String = when (this) {
    INCOME -> if (isBn) "আয়" else "Income"
    EXPENSE -> if (isBn) "নিট খরচ" else "Expense"
    AVG_DAILY_SPEND -> if (isBn) "দৈনিক গড় খরচ" else "Avg Daily Spend"
    NET_CASH_FLOW -> if (isBn) "নিট প্রবাহ" else "Net Cash Flow"
    HIGHEST_EXPENSE_DAY -> if (isBn) "সর্বোচ্চ খরচের দিন" else "Highest Expense Day"
  }
}

sealed interface ReportDrillDown {
  val key: String
  val displayLabel: String

  data class SummaryMetric(
    val metric: ReportSummaryMetric,
    val dayStartMillis: Long? = null,
    val formattedDate: String? = null,
  ) : ReportDrillDown {
    override val key: String = "summary_${metric.name}_${dayStartMillis ?: 0L}"
    override val displayLabel: String
      get() = ""
    fun label(isBn: Boolean): String = if (metric == ReportSummaryMetric.HIGHEST_EXPENSE_DAY && !formattedDate.isNullOrBlank()) {
      "${metric.label(isBn)}: $formattedDate"
    } else {
      metric.label(isBn)
    }
  }

  data class GroupBucket(
    val groupBy: ReportGroupBy,
    val bucketKey: String,
    val bucketLabel: String,
  ) : ReportDrillDown {
    override val key: String = "group_${groupBy.name}_$bucketKey"
    override val displayLabel: String = bucketLabel
    fun label(isBn: Boolean): String = "${groupBy.label(isBn)}: $bucketLabel"
  }
}

data class ReportFilterState(
  val period: ReportPeriod = ReportPeriod.MONTH,
  val customStart: Long? = null,
  val customEnd: Long? = null,
  val accountIds: Set<String> = emptySet(),
  val categoryIds: Set<String> = emptySet(),
  val subcategoryIds: Set<String> = emptySet(),
  val transactionTypes: Set<String> = emptySet(),
  val counterparties: Set<String> = emptySet(),
  val paymentMethods: Set<String> = emptySet(),
  val statuses: Set<String> = emptySet(),
  val tags: Set<String> = emptySet(),
  val minAmountMinor: Long? = null,
  val maxAmountMinor: Long? = null,
  val groupBy: ReportGroupBy = ReportGroupBy.CATEGORY,
  val sortOrder: ReportSortOrder = ReportSortOrder.DATE_DESC,
  val activeDrillDown: ReportDrillDown? = null,
) {
  val activeFilterCount: Int
    get() {
      var count = 0
      if (customStart != null && customEnd != null) count++
      if (accountIds.isNotEmpty()) count++
      if (categoryIds.isNotEmpty()) count++
      if (subcategoryIds.isNotEmpty()) count++
      if (transactionTypes.isNotEmpty()) count++
      if (counterparties.isNotEmpty()) count++
      if (paymentMethods.isNotEmpty()) count++
      if (statuses.isNotEmpty()) count++
      if (tags.isNotEmpty()) count++
      if (minAmountMinor != null || maxAmountMinor != null) count++
      return count
    }

  fun effectiveBounds(): Pair<Long, Long> {
    return if (customStart != null && customEnd != null) {
      val s = minOf(customStart, customEnd)
      val e = maxOf(customStart, customEnd)
      DateUtils.startOfDay(s) to DateUtils.endOfDay(e)
    } else {
      DateUtils.periodBounds(period)
    }
  }

  fun summaryLabel(isBn: Boolean): String {
    val parts = mutableListOf<String>()
    if (customStart != null && customEnd != null) {
      parts.add("${DateUtils.formatShortDate(customStart, isBn)} - ${DateUtils.formatShortDate(customEnd, isBn)}")
    } else {
      parts.add(period.label(isBn))
    }
    if (accountIds.isNotEmpty()) parts.add("${if (isBn) "অ্যাকাউন্ট" else "Accounts"}:${accountIds.size}")
    if (categoryIds.isNotEmpty()) parts.add("${if (isBn) "ক্যাটাগরি" else "Cat"}:${categoryIds.size}")
    if (subcategoryIds.isNotEmpty()) parts.add("${if (isBn) "সাবক্যাটাগরি" else "Sub"}:${subcategoryIds.size}")
    if (transactionTypes.isNotEmpty()) {
      val typeText = transactionTypes.joinToString("/") { tName ->
        runCatching { TransactionType.valueOf(tName).label(isBn) }.getOrDefault(tName)
      }
      parts.add("${if (isBn) "ধরন" else "Type"}:$typeText")
    }
    if (counterparties.isNotEmpty()) parts.add("${if (isBn) "প্রাপক/দাতা" else "Party"}:${counterparties.size}")
    if (paymentMethods.isNotEmpty()) parts.add("${if (isBn) "মাধ্যম" else "Method"}:${paymentMethods.size}")
    if (statuses.isNotEmpty()) parts.add("${if (isBn) "অবস্থা" else "Status"}:${statuses.size}")
    if (tags.isNotEmpty()) parts.add("${if (isBn) "ট্যাগ" else "Tag"}:${tags.size}")
    return parts.joinToString(" | ")
  }
}

data class GroupedReportRow(
  val key: String,
  val label: String,
  val incomeBaseMinor: Long,
  val expenseBaseMinor: Long,
  val netBaseMinor: Long,
  val count: Int,
)

data class ReportComparisonResult(
  val currentIncomeMinor: Long,
  val previousIncomeMinor: Long,
  val incomeDeltaPercent: Int?,
  val currentExpenseMinor: Long,
  val previousExpenseMinor: Long,
  val expenseDeltaPercent: Int?,
)

data class DashboardCompactSummary(
  val currentBalanceMinor: Long,
  val thisMonthBalanceMinor: Long,
  val thisWeekIncomeMinor: Long,
  val thisMonthIncomeMinor: Long,
  val ytdIncomeMinor: Long,
  val todayExpenseMinor: Long,
  val thisWeekExpenseMinor: Long,
  val thisMonthExpenseMinor: Long,
  val ytdExpenseMinor: Long,
)

object ReportFilterEngine {

  private fun resolveSplitBucketKeyLabel(
    sp: TransactionSplitEntity,
    groupBy: ReportGroupBy,
    categories: Map<String, CategoryEntity>,
    isBn: Boolean,
  ): Pair<String, String> = when (groupBy) {
    ReportGroupBy.CATEGORY -> {
      val cat = sp.categoryId?.let { categories[it] }
      val lbl = if (cat != null) (if (isBn) cat.nameBn else cat.name) else (if (isBn) "অশ্রেণীবদ্ধ" else "Uncategorized")
      (cat?.id ?: "_none") to lbl
    }
    else -> {
      val sub = sp.subcategoryId?.let { categories[it] }
      val parent = sp.categoryId?.let { categories[it] }
      val lbl = when {
        sub != null && parent != null -> "${if (isBn) parent.nameBn else parent.name}:${if (isBn) sub.nameBn else sub.name}"
        parent != null -> if (isBn) parent.nameBn else parent.name
        else -> if (isBn) "অশ্রেণীবদ্ধ" else "Uncategorized"
      }
      (sub?.id ?: parent?.id ?: "_none") to lbl
    }
  }

  private fun resolveTxBucketKeyLabel(
    tx: TransactionEntity,
    groupBy: ReportGroupBy,
    accounts: Map<String, AccountEntity>,
    categories: Map<String, CategoryEntity>,
    isBn: Boolean,
    dayFmt: SimpleDateFormat,
    monthFmt: SimpleDateFormat,
    cal: Calendar,
  ): Pair<String, String> = when (groupBy) {
    ReportGroupBy.CATEGORY -> {
      val cat = tx.categoryId?.let { categories[it] }
      val lbl = if (cat != null) (if (isBn) cat.nameBn else cat.name) else (if (isBn) "অশ্রেণীবদ্ধ" else "Uncategorized")
      (cat?.id ?: "_none") to lbl
    }
    ReportGroupBy.SUBCATEGORY -> {
      val sub = tx.subcategoryId?.let { categories[it] }
      val parent = tx.categoryId?.let { categories[it] }
      val lbl = when {
        sub != null && parent != null -> "${if (isBn) parent.nameBn else parent.name}:${if (isBn) sub.nameBn else sub.name}"
        parent != null -> if (isBn) parent.nameBn else parent.name
        else -> if (isBn) "অশ্রেণীবদ্ধ" else "Uncategorized"
      }
      (sub?.id ?: parent?.id ?: "_none") to lbl
    }
    ReportGroupBy.ACCOUNT -> {
      val acc = accounts[tx.accountId]
      (acc?.id ?: "_none") to (acc?.name ?: if (isBn) "অজানা" else "Unknown")
    }
    ReportGroupBy.DAY -> {
      val d = dayFmt.format(Date(tx.transactionDate))
      d to d
    }
    ReportGroupBy.WEEK -> {
      cal.timeInMillis = tx.transactionDate
      val yr = cal.get(Calendar.YEAR)
      val wk = cal.get(Calendar.WEEK_OF_YEAR)
      val k = String.format(Locale.US, "%d-W%02d", yr, wk)
      k to k
    }
    ReportGroupBy.MONTH -> {
      val m = monthFmt.format(Date(tx.transactionDate))
      m to m
    }
    ReportGroupBy.PAYEE -> {
      val p = tx.counterparty.trim().ifEmpty { if (isBn) "উল্লেখ নেই" else "Unspecified" }
      p to p
    }
    ReportGroupBy.PAYMENT_METHOD -> {
      val pm = tx.paymentMethod.trim().ifEmpty { if (isBn) "উল্লেখ নেই" else "Unspecified" }
      pm to pm
    }
    ReportGroupBy.STATUS -> {
      val st = tx.status.trim().ifEmpty { "Cleared" }
      val lbl = if (isBn && st.equals("Cleared", ignoreCase = true)) "সম্পন্ন" else st
      st to lbl
    }
  }

  fun filterTransactions(
    transactions: List<TransactionEntity>,
    filter: ReportFilterState,
    includeDateBounds: Boolean = true,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
  ): List<TransactionEntity> {
    val (start, end) = filter.effectiveBounds()
    return transactions.filter { tx ->
      if (tx.deletedAt != null) return@filter false
      if (includeDateBounds && tx.transactionDate !in start..end) return@filter false
      if (filter.accountIds.isNotEmpty()) {
        val matchesSrc = tx.accountId in filter.accountIds
        val matchesDest = tx.destinationAccountId != null && tx.destinationAccountId in filter.accountIds
        if (!matchesSrc && !matchesDest) return@filter false
      }
      if (filter.transactionTypes.isNotEmpty() && tx.transactionType !in filter.transactionTypes) return@filter false
      val splits = splitsByTxId[tx.id].orEmpty()
      if (filter.categoryIds.isNotEmpty()) {
        val matchHeader = tx.categoryId in filter.categoryIds
        val matchSplit = splits.any { it.categoryId in filter.categoryIds }
        if (!matchHeader && !matchSplit) return@filter false
      }
      if (filter.subcategoryIds.isNotEmpty()) {
        val matchHeader = tx.subcategoryId in filter.subcategoryIds
        val matchSplit = splits.any { it.subcategoryId in filter.subcategoryIds }
        if (!matchHeader && !matchSplit) return@filter false
      }
      if (filter.counterparties.isNotEmpty() && tx.counterparty.trim() !in filter.counterparties) return@filter false
      if (filter.paymentMethods.isNotEmpty() && tx.paymentMethod.trim() !in filter.paymentMethods) return@filter false
      if (filter.statuses.isNotEmpty() && tx.status.trim() !in filter.statuses) return@filter false
      if (filter.tags.isNotEmpty()) {
        val txTags = tx.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (filter.tags.none { it in txTags }) return@filter false
      }
      if (filter.minAmountMinor != null && tx.baseAmountMinor < filter.minAmountMinor) return@filter false
      if (filter.maxAmountMinor != null && tx.baseAmountMinor > filter.maxAmountMinor) return@filter false
      true
    }.let { list ->
      when (filter.sortOrder) {
        ReportSortOrder.DATE_DESC -> list.sortedWith(compareByDescending<TransactionEntity> { it.transactionDate }.thenByDescending { it.createdAt })
        ReportSortOrder.DATE_ASC -> list.sortedWith(compareBy<TransactionEntity> { it.transactionDate }.thenBy { it.createdAt })
        ReportSortOrder.AMOUNT_DESC -> list.sortedByDescending { it.baseAmountMinor }
        ReportSortOrder.AMOUNT_ASC -> list.sortedBy { it.baseAmountMinor }
      }
    }
  }

  fun applyDrillDown(
    transactions: List<TransactionEntity>,
    drillDown: ReportDrillDown?,
    accounts: Map<String, AccountEntity>,
    categories: Map<String, CategoryEntity>,
    isBn: Boolean,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
  ): List<TransactionEntity> {
    if (drillDown == null) return transactions
    return when (drillDown) {
      is ReportDrillDown.SummaryMetric -> when (drillDown.metric) {
        ReportSummaryMetric.INCOME -> transactions.filter {
          !it.isReversed && it.transactionType == TransactionType.INCOME.name
        }
        ReportSummaryMetric.EXPENSE, ReportSummaryMetric.AVG_DAILY_SPEND -> transactions.filter {
          !it.isReversed && (
            it.transactionType == TransactionType.EXPENSE.name ||
              it.transactionType == TransactionType.REFUND.name ||
              (it.transactionType == TransactionType.TRANSFER.name && it.feeMinor > 0L)
            )
        }
        ReportSummaryMetric.NET_CASH_FLOW -> transactions.filter {
          !it.isReversed && (
            it.transactionType == TransactionType.INCOME.name ||
              it.transactionType == TransactionType.EXPENSE.name ||
              it.transactionType == TransactionType.REFUND.name ||
              (it.transactionType == TransactionType.TRANSFER.name && it.feeMinor > 0L)
            )
        }
        ReportSummaryMetric.HIGHEST_EXPENSE_DAY -> {
          val dayStart = drillDown.dayStartMillis ?: return emptyList()
          transactions.filter {
            !it.isReversed &&
              it.transactionType == TransactionType.EXPENSE.name &&
              DateUtils.startOfDay(it.transactionDate) == dayStart
          }
        }
      }
      is ReportDrillDown.GroupBucket -> {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()
        transactions.filter { tx ->
          if (tx.isReversed) return@filter false
          val splits = splitsByTxId[tx.id].orEmpty()
          if (splits.isNotEmpty() && (drillDown.groupBy == ReportGroupBy.CATEGORY || drillDown.groupBy == ReportGroupBy.SUBCATEGORY)) {
            splits.any { sp ->
              resolveSplitBucketKeyLabel(sp, drillDown.groupBy, categories, isBn).first == drillDown.bucketKey
            }
          } else {
            resolveTxBucketKeyLabel(tx, drillDown.groupBy, accounts, categories, isBn, dayFmt, monthFmt, cal).first == drillDown.bucketKey
          }
        }
      }
    }
  }

  fun groupTransactions(
    transactions: List<TransactionEntity>,
    groupBy: ReportGroupBy,
    accounts: Map<String, AccountEntity>,
    categories: Map<String, CategoryEntity>,
    isBn: Boolean,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
    currencies: Map<String, CurrencyEntity> = emptyMap(),
    baseCurrency: CurrencyEntity? = null,
  ): List<GroupedReportRow> {
    data class Acc(var inc: Long = 0L, var exp: Long = 0L, var count: Int = 0, val label: String)
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    val cal = Calendar.getInstance()
    val buckets = linkedMapOf<String, Acc>()

    fun addAmount(key: String, label: String, tx: TransactionEntity, amountMinor: Long) {
      val acc = buckets.getOrPut(key) { Acc(label = label) }
      acc.count++
      when (tx.transactionType) {
        TransactionType.INCOME.name -> acc.inc += amountMinor
        TransactionType.EXPENSE.name -> acc.exp += amountMinor
        TransactionType.REFUND.name -> acc.exp = (acc.exp - amountMinor)
        TransactionType.TRANSFER.name -> if (tx.feeMinor > 0L) {
          val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency?.decimalPlaces ?: 2
          val toDec = baseCurrency?.decimalPlaces ?: fromDec
          acc.exp += MoneyMath.convertMinorUnits(tx.feeMinor, fromDec, toDec, tx.exchangeRate)
        }
        else -> {}
      }
    }

    for (tx in transactions) {
      if (tx.isReversed) continue
      val splits = splitsByTxId[tx.id].orEmpty()
      if (splits.isNotEmpty() && (groupBy == ReportGroupBy.CATEGORY || groupBy == ReportGroupBy.SUBCATEGORY)) {
        for (sp in splits) {
          val amt = AnalyticsCalculator.splitBaseAmountMinor(tx, sp.amountMinor, currencies, baseCurrency)
          val keyLabel = resolveSplitBucketKeyLabel(sp, groupBy, categories, isBn)
          addAmount(keyLabel.first, keyLabel.second, tx, amt)
        }
        continue
      }

      val keyLabel = resolveTxBucketKeyLabel(tx, groupBy, accounts, categories, isBn, dayFmt, monthFmt, cal)
      addAmount(keyLabel.first, keyLabel.second, tx, tx.baseAmountMinor)
    }

    val rows = buckets.map { (k, v) ->
      GroupedReportRow(
        key = k,
        label = v.label,
        incomeBaseMinor = v.inc,
        expenseBaseMinor = v.exp.coerceAtLeast(0L),
        netBaseMinor = v.inc - v.exp,
        count = v.count,
      )
    }

    return when (groupBy) {
      ReportGroupBy.DAY, ReportGroupBy.WEEK, ReportGroupBy.MONTH -> rows.sortedByDescending { it.key }
      else -> rows.sortedByDescending { it.expenseBaseMinor + it.incomeBaseMinor }
    }
  }

  fun computePreviousPeriodComparison(
    allTransactions: List<TransactionEntity>,
    filter: ReportFilterState,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
    splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
  ): ReportComparisonResult {
    val (curStart, curEnd) = filter.effectiveBounds()
    val duration = (curEnd - curStart).coerceAtLeast(86_400_000L)
    val prevEnd = curStart - 1L
    val prevStart = prevEnd - duration

    val nonDateFiltered = filterTransactions(allTransactions, filter, includeDateBounds = false, splitsByTxId = splitsByTxId)
    val curSummary = AnalyticsCalculator.computePeriodSummary(nonDateFiltered, curStart, curEnd, currencies, baseCurrency)
    val prevSummary = AnalyticsCalculator.computePeriodSummary(nonDateFiltered, prevStart, prevEnd, currencies, baseCurrency)

    fun pctDelta(cur: Long, prev: Long): Int? {
      if (prev <= 0L) return null
      return (((cur - prev) * 100L) / prev).toInt()
    }

    return ReportComparisonResult(
      currentIncomeMinor = curSummary.incomeBaseMinor,
      previousIncomeMinor = prevSummary.incomeBaseMinor,
      incomeDeltaPercent = pctDelta(curSummary.incomeBaseMinor, prevSummary.incomeBaseMinor),
      currentExpenseMinor = curSummary.netExpenseBaseMinor,
      previousExpenseMinor = prevSummary.netExpenseBaseMinor,
      expenseDeltaPercent = pctDelta(curSummary.netExpenseBaseMinor, prevSummary.netExpenseBaseMinor),
    )
  }

  fun computeDashboardSummary(
    selectedAccountId: String?,
    accounts: List<AccountEntity>,
    accountBalances: Map<String, Long>,
    ledgerEntries: List<LedgerEntryEntity>,
    transactions: List<TransactionEntity>,
    totalNetWorthBaseMinor: Long,
    currencies: Map<String, CurrencyEntity> = emptyMap(),
    baseCurrency: CurrencyEntity? = null,
  ): DashboardCompactSummary {
    val scopedTxs = if (selectedAccountId == null) {
      transactions
    } else {
      transactions.filter { it.accountId == selectedAccountId || it.destinationAccountId == selectedAccountId }
    }
    val currentBal = if (selectedAccountId == null) {
      totalNetWorthBaseMinor
    } else {
      accountBalances[selectedAccountId] ?: accounts.firstOrNull { it.id == selectedAccountId }?.openingBalanceMinor ?: 0L
    }

    val now = Calendar.getInstance()
    val startToday = DateUtils.startOfDay(now.timeInMillis)
    val endToday = DateUtils.endOfDay(now.timeInMillis)

    val calWeek = Calendar.getInstance().apply {
      firstDayOfWeek = Calendar.MONDAY
      set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
    }
    val startWeek = DateUtils.startOfDay(calWeek.timeInMillis)

    val calMonth = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    val startMonth = DateUtils.startOfDay(calMonth.timeInMillis)

    val calYear = Calendar.getInstance().apply {
      set(Calendar.MONTH, Calendar.JANUARY)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    val startYear = DateUtils.startOfDay(calYear.timeInMillis)

    fun sumRange(start: Long, end: Long, type: TransactionType): Long {
      var total = 0L
      for (tx in scopedTxs) {
        if (tx.isReversed || tx.deletedAt != null) continue
        if (tx.transactionDate !in start..end) continue
        val amt = if (selectedAccountId == null) tx.baseAmountMinor else tx.amountMinor
        if (type == TransactionType.INCOME && tx.transactionType == TransactionType.INCOME.name) {
          total += amt
        } else if (type == TransactionType.EXPENSE) {
          when (tx.transactionType) {
            TransactionType.EXPENSE.name -> total += amt
            TransactionType.REFUND.name -> total -= amt
            TransactionType.TRANSFER.name -> {
              if (tx.feeMinor > 0L && (selectedAccountId == null || tx.accountId == selectedAccountId)) {
                val feeVal = if (selectedAccountId == null && baseCurrency != null && tx.currencyId != baseCurrency.id) {
                  val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
                  MoneyMath.convertMinorUnits(tx.feeMinor, fromDec, baseCurrency.decimalPlaces, tx.exchangeRate)
                } else {
                  tx.feeMinor
                }
                total += feeVal
              }
            }
          }
        }
      }
      return if (type == TransactionType.EXPENSE) total.coerceAtLeast(0L) else total
    }

    val weekInc = sumRange(startWeek, endToday, TransactionType.INCOME)
    val monthInc = sumRange(startMonth, endToday, TransactionType.INCOME)
    val ytdInc = sumRange(startYear, endToday, TransactionType.INCOME)

    val todayExp = sumRange(startToday, endToday, TransactionType.EXPENSE)
    val weekExp = sumRange(startWeek, endToday, TransactionType.EXPENSE)
    val monthExp = sumRange(startMonth, endToday, TransactionType.EXPENSE)
    val ytdExp = sumRange(startYear, endToday, TransactionType.EXPENSE)

    return DashboardCompactSummary(
      currentBalanceMinor = currentBal,
      thisMonthBalanceMinor = monthInc - monthExp,
      thisWeekIncomeMinor = weekInc,
      thisMonthIncomeMinor = monthInc,
      ytdIncomeMinor = ytdInc,
      todayExpenseMinor = todayExp,
      thisWeekExpenseMinor = weekExp,
      thisMonthExpenseMinor = monthExp,
      ytdExpenseMinor = ytdExp,
    )
  }
}

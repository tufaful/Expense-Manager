package com.example.domain.service

import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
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
import kotlin.math.abs

enum class DashboardMetricType(val labelEn: String, val labelBn: String) {
  BALANCE("Balance", "ব্যালেন্স"),
  INCOME("Income", "আয়"),
  EXPENSE("Expense", "ব্যয়");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class DrillDownViewMode(val labelEn: String, val labelBn: String) {
  DATE("Date View", "তারিখ ভিত্তিক"),
  CATEGORY("Category View", "ক্যাটাগরি ভিত্তিক");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

data class MetricDrillDownSpec(
  val metric: DashboardMetricType,
  val period: ReportPeriod,
  val anchorMillis: Long = System.currentTimeMillis(),
  val accountId: String? = null,
  val includeOpeningBalance: Boolean = false,
)

data class MetricBucketRow(
  val key: String,
  val label: String,
  val shortLabel: String,
  val startMillis: Long? = null,
  val endMillis: Long? = null,
  val categoryId: String? = null,
  val colorHex: Long = 0xFF007AFF,
  val iconKey: String = "category",
  val amountMinor: Long,
  val transactionCount: Int,
  val isZero: Boolean,
  val shareFraction: Float = 0f,
)

data class MetricDrillDownResult(
  val periodStart: Long,
  val periodEnd: Long,
  val rangeLabel: String,
  val totalMinor: Long,
  val openingBalanceMinor: Long = 0L,
  val hasOpeningBalance: Boolean = false,
  val accountId: String? = null,
  val dateBuckets: List<MetricBucketRow>,
  val categoryBuckets: List<MetricBucketRow>,
  val matchingTransactions: List<TransactionEntity>,
) {
  val headlineMinor: Long
    get() = if (hasOpeningBalance) openingBalanceMinor + totalMinor else totalMinor
}

object DashboardDrillDownCalculator {

  const val KEY_UNCATEGORIZED = "__uncategorized__"
  const val KEY_TRANSFER_FEE = "__transfer_fee__"
  const val KEY_TRANSFER_PRINCIPAL = "__transfer__"

  fun shiftAnchor(period: ReportPeriod, anchorMillis: Long, delta: Int): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
    when (period) {
      ReportPeriod.DAY -> cal.add(Calendar.DAY_OF_YEAR, delta)
      ReportPeriod.WEEK -> cal.add(Calendar.WEEK_OF_YEAR, delta)
      ReportPeriod.MONTH -> cal.add(Calendar.MONTH, delta)
      ReportPeriod.YEAR -> cal.add(Calendar.YEAR, delta)
      ReportPeriod.ALL -> Unit
    }
    return cal.timeInMillis
  }

  fun periodBoundsForAnchor(
    period: ReportPeriod,
    anchorMillis: Long,
    transactions: List<TransactionEntity>,
  ): Pair<Long, Long> {
    val cal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
    return when (period) {
      ReportPeriod.DAY -> DateUtils.startOfDay(anchorMillis) to DateUtils.endOfDay(anchorMillis)
      ReportPeriod.WEEK -> {
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        val start = DateUtils.startOfDay(cal.timeInMillis)
        cal.add(Calendar.DAY_OF_YEAR, 6)
        start to DateUtils.endOfDay(cal.timeInMillis)
      }
      ReportPeriod.MONTH -> {
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val start = DateUtils.startOfDay(cal.timeInMillis)
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        start to DateUtils.endOfDay(cal.timeInMillis)
      }
      ReportPeriod.YEAR -> {
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val start = DateUtils.startOfDay(cal.timeInMillis)
        cal.set(Calendar.MONTH, Calendar.DECEMBER)
        cal.set(Calendar.DAY_OF_MONTH, 31)
        start to DateUtils.endOfDay(cal.timeInMillis)
      }
      ReportPeriod.ALL -> {
        val active = transactions.filter { !it.isReversed && it.deletedAt == null }
        if (active.isEmpty()) {
          periodBoundsForAnchor(ReportPeriod.MONTH, anchorMillis, emptyList())
        } else {
          val minTs = active.minOf { it.transactionDate }
          val maxTs = active.maxOf { it.transactionDate }
          DateUtils.startOfDay(minTs) to DateUtils.endOfDay(maxTs)
        }
      }
    }
  }

  fun formatRangeLabel(
    period: ReportPeriod,
    startMillis: Long,
    endMillis: Long,
    isBn: Boolean,
    useBnDigits: Boolean,
  ): String {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val raw = when (period) {
      ReportPeriod.DAY -> isoFmt.format(Date(startMillis))
      ReportPeriod.ALL -> {
        val startYear = isoFmt.format(Date(startMillis))
        val endYear = isoFmt.format(Date(endMillis))
        if (startYear == endYear) startYear else "$startYear – $endYear"
      }
      else -> "${isoFmt.format(Date(startMillis))} – ${isoFmt.format(Date(endMillis))}"
    }
    return if (useBnDigits && isBn) MoneyMath.toBengaliDigits(raw) else raw
  }

  fun compute(
    spec: MetricDrillDownSpec,
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    categories: Map<String, CategoryEntity>,
    splitsByTxId: Map<String, List<TransactionSplitEntity>>,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
    latestRateLookup: (fromId: String, toId: String) -> String?,
    isBn: Boolean,
    useBnDigits: Boolean,
  ): MetricDrillDownResult {
    val scopedAll = if (spec.accountId == null) {
      transactions.filter { !it.isReversed && it.deletedAt == null }
    } else {
      transactions.filter {
        !it.isReversed && it.deletedAt == null &&
          (it.accountId == spec.accountId || it.destinationAccountId == spec.accountId)
      }
    }

    val (periodStart, periodEnd) = periodBoundsForAnchor(spec.period, spec.anchorMillis, scopedAll)
    val rangeLabel = formatRangeLabel(spec.period, periodStart, periodEnd, isBn, useBnDigits)

    val openingBalance = if (spec.includeOpeningBalance && spec.metric == DashboardMetricType.BALANCE) {
      computeOpeningBalance(spec.accountId, accounts, currencies, baseCurrency, latestRateLookup)
    } else {
      0L
    }

    val inPeriod = scopedAll.filter { it.transactionDate in periodStart..periodEnd }
      .sortedByDescending { it.transactionDate }

    fun convertFee(tx: TransactionEntity): Long {
      if (tx.feeMinor <= 0L) return 0L
      if (spec.accountId != null) return if (tx.accountId == spec.accountId) tx.feeMinor else 0L
      return if (tx.currencyId == baseCurrency.id) {
        tx.feeMinor
      } else {
        val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
        MoneyMath.convertMinorUnits(tx.feeMinor, fromDec, baseCurrency.decimalPlaces, tx.exchangeRate)
      }
    }

    fun convertSplitAmount(tx: TransactionEntity, splitMinor: Long): Long {
      if (spec.accountId != null || tx.currencyId == baseCurrency.id) return splitMinor
      val fromDec = currencies[tx.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
      return MoneyMath.convertMinorUnits(splitMinor, fromDec, baseCurrency.decimalPlaces, tx.exchangeRate)
    }

    // Signed contribution for a single transaction under the selected metric & account scope
    fun txContribution(tx: TransactionEntity): Long? {
      val amt = if (spec.accountId == null) tx.baseAmountMinor else tx.amountMinor
      return when (spec.metric) {
        DashboardMetricType.INCOME -> {
          if (tx.transactionType == TransactionType.INCOME.name) amt else null
        }
        DashboardMetricType.EXPENSE -> {
          when (tx.transactionType) {
            TransactionType.EXPENSE.name -> amt
            TransactionType.REFUND.name -> -amt
            TransactionType.TRANSFER.name -> {
              val fee = convertFee(tx)
              if (fee > 0L) fee else null
            }
            else -> null
          }
        }
        DashboardMetricType.BALANCE -> {
          when (tx.transactionType) {
            TransactionType.INCOME.name, TransactionType.REFUND.name -> amt
            TransactionType.EXPENSE.name -> -amt
            TransactionType.TRANSFER.name -> {
              val fee = convertFee(tx)
              if (spec.accountId == null) {
                if (fee > 0L) -fee else null
              } else if (spec.includeOpeningBalance) {
                var net = 0L
                if (tx.accountId == spec.accountId) {
                  net -= (tx.amountMinor + fee)
                }
                if (tx.destinationAccountId == spec.accountId) {
                  net += (tx.destinationAmountMinor ?: tx.amountMinor)
                }
                if (net != 0L) net else null
              } else {
                if (fee > 0L) -fee else null
              }
            }
            else -> null
          }
        }
      }
    }

    val matchingTxs = mutableListOf<TransactionEntity>()
    var rawTotal = 0L
    for (tx in inPeriod) {
      val c = txContribution(tx)
      if (c != null) {
        matchingTxs.add(tx)
        rawTotal += c
      }
    }
    val totalMinor = if (spec.metric == DashboardMetricType.EXPENSE) rawTotal.coerceAtLeast(0L) else rawTotal

    // 1. Build Date Buckets
    val dateBuckets = buildDateBuckets(
      period = spec.period,
      periodStart = periodStart,
      periodEnd = periodEnd,
      matchingTxs = matchingTxs,
      metric = spec.metric,
      contributionOf = { txContribution(it) ?: 0L },
      isBn = isBn,
      useBnDigits = useBnDigits,
    )

    // 2. Build Category Buckets (split-aware!)
    val catTotals = mutableMapOf<String, Long>()
    val catTxSets = mutableMapOf<String, MutableSet<String>>()
    fun addCat(key: String, delta: Long, txId: String) {
      catTotals[key] = (catTotals[key] ?: 0L) + delta
      catTxSets.getOrPut(key) { mutableSetOf() }.add(txId)
    }

    for (tx in matchingTxs) {
      val fee = convertFee(tx)
      when (tx.transactionType) {
        TransactionType.TRANSFER.name -> {
          if (spec.metric == DashboardMetricType.EXPENSE) {
            if (fee > 0L) addCat(KEY_TRANSFER_FEE, fee, tx.id)
          } else if (spec.metric == DashboardMetricType.BALANCE) {
            if (spec.accountId == null || !spec.includeOpeningBalance) {
              if (fee > 0L) addCat(KEY_TRANSFER_FEE, -fee, tx.id)
            } else {
              var principalDelta = 0L
              if (tx.accountId == spec.accountId) principalDelta -= tx.amountMinor
              if (tx.destinationAccountId == spec.accountId) principalDelta += (tx.destinationAmountMinor ?: tx.amountMinor)
              if (principalDelta != 0L) addCat(KEY_TRANSFER_PRINCIPAL, principalDelta, tx.id)
              if (fee > 0L) addCat(KEY_TRANSFER_FEE, -fee, tx.id)
            }
          }
        }
        else -> {
          val sign = when (spec.metric) {
            DashboardMetricType.INCOME -> 1L
            DashboardMetricType.EXPENSE -> if (tx.transactionType == TransactionType.REFUND.name) -1L else 1L
            DashboardMetricType.BALANCE -> if (tx.transactionType == TransactionType.EXPENSE.name) -1L else 1L
          }
          val splits = splitsByTxId[tx.id].orEmpty()
          if (splits.isNotEmpty()) {
            for (sp in splits) {
              val key = sp.categoryId ?: tx.categoryId ?: KEY_UNCATEGORIZED
              addCat(key, sign * convertSplitAmount(tx, sp.amountMinor), tx.id)
            }
          } else {
            val key = tx.categoryId ?: KEY_UNCATEGORIZED
            val amt = if (spec.accountId == null) tx.baseAmountMinor else tx.amountMinor
            addCat(key, sign * amt, tx.id)
          }
        }
      }
    }

    val absSum = catTotals.values.sumOf { abs(it) }.coerceAtLeast(1L)
    val paletteFallback = listOf(0xFF007AFFL, 0xFF34C759L, 0xFFFF9500L, 0xFFAF52DEL, 0xFFFF3B30L, 0xFF5AC8FAL, 0xFF5856D6L)
    val categoryBuckets = catTotals.entries
      .sortedByDescending { abs(it.value) }
      .mapIndexed { idx, (key, value) ->
        val cat = categories[key]
        val label = when (key) {
          KEY_UNCATEGORIZED -> if (isBn) "অনির্ধারিত" else "Uncategorized"
          KEY_TRANSFER_FEE -> if (isBn) "ট্রান্সফার ফি" else "Transfer Fee"
          KEY_TRANSFER_PRINCIPAL -> if (isBn) "স্থানান্তর" else "Transfers"
          else -> cat?.let { if (isBn) it.nameBn else it.name } ?: key
        }
        val colorHex = when (key) {
          KEY_UNCATEGORIZED -> 0xFF8E8E93L
          KEY_TRANSFER_FEE -> 0xFFFF9500L
          KEY_TRANSFER_PRINCIPAL -> 0xFF007AFFL
          else -> cat?.colorHex ?: paletteFallback[idx % paletteFallback.size]
        }
        val iconKey = when (key) {
          KEY_UNCATEGORIZED -> "more_horiz"
          KEY_TRANSFER_FEE -> "percent"
          KEY_TRANSFER_PRINCIPAL -> "payments"
          else -> cat?.iconKey ?: "category"
        }
        MetricBucketRow(
          key = key,
          label = label,
          shortLabel = label.take(10),
          categoryId = key,
          colorHex = colorHex,
          iconKey = iconKey,
          amountMinor = value,
          transactionCount = catTxSets[key]?.size ?: 0,
          isZero = value == 0L && (catTxSets[key]?.isEmpty() ?: true),
          shareFraction = abs(value).toFloat() / absSum.toFloat(),
        )
      }

    return MetricDrillDownResult(
      periodStart = periodStart,
      periodEnd = periodEnd,
      rangeLabel = rangeLabel,
      totalMinor = totalMinor,
      openingBalanceMinor = openingBalance,
      hasOpeningBalance = spec.includeOpeningBalance && spec.metric == DashboardMetricType.BALANCE,
      accountId = spec.accountId,
      dateBuckets = dateBuckets,
      categoryBuckets = categoryBuckets,
      matchingTransactions = matchingTxs,
    )
  }

  fun transactionsForBucket(
    bucket: MetricBucketRow,
    result: MetricDrillDownResult,
    splitsByTxId: Map<String, List<TransactionSplitEntity>>,
  ): List<TransactionEntity> {
    if (bucket.startMillis != null && bucket.endMillis != null) {
      val s = bucket.startMillis
      val e = bucket.endMillis
      return result.matchingTransactions.filter { it.transactionDate in s..e }
    }
    val catKey = bucket.categoryId ?: return emptyList()
    return result.matchingTransactions.filter { tx ->
      when (catKey) {
        KEY_TRANSFER_FEE -> tx.transactionType == TransactionType.TRANSFER.name && tx.feeMinor > 0L && (result.accountId == null || tx.accountId == result.accountId)
        KEY_TRANSFER_PRINCIPAL -> tx.transactionType == TransactionType.TRANSFER.name
        else -> {
          val splits = splitsByTxId[tx.id].orEmpty()
          if (splits.isNotEmpty()) {
            splits.any { (it.categoryId ?: tx.categoryId ?: KEY_UNCATEGORIZED) == catKey }
          } else {
            (tx.categoryId ?: KEY_UNCATEGORIZED) == catKey
          }
        }
      }
    }
  }

  private fun computeOpeningBalance(
    accountId: String?,
    accounts: List<AccountEntity>,
    currencies: Map<String, CurrencyEntity>,
    baseCurrency: CurrencyEntity,
    latestRateLookup: (fromId: String, toId: String) -> String?,
  ): Long {
    if (accountId != null) {
      return accounts.firstOrNull { it.id == accountId }?.openingBalanceMinor ?: 0L
    }
    var total = 0L
    for (acc in accounts) {
      if (!acc.isActive) continue
      val open = acc.openingBalanceMinor
      if (acc.currencyId == baseCurrency.id) {
        total += open
      } else {
        val fromDec = currencies[acc.currencyId]?.decimalPlaces ?: baseCurrency.decimalPlaces
        val rate = AnalyticsCalculator.resolveRate(acc.currencyId, baseCurrency.id, baseCurrency.id, latestRateLookup) ?: "1"
        total += MoneyMath.convertMinorUnits(open, fromDec, baseCurrency.decimalPlaces, rate)
      }
    }
    return total
  }

  private fun buildDateBuckets(
    period: ReportPeriod,
    periodStart: Long,
    periodEnd: Long,
    matchingTxs: List<TransactionEntity>,
    metric: DashboardMetricType,
    contributionOf: (TransactionEntity) -> Long,
    isBn: Boolean,
    useBnDigits: Boolean,
  ): List<MetricBucketRow> {
    val locale = if (isBn) Locale("bn", "BD") else Locale.ENGLISH
    val dayFmt = SimpleDateFormat("EEE, yyyy-MM-dd", locale)
    val shortDayFmt = SimpleDateFormat("d", Locale.US)
    val shortWeekdayFmt = SimpleDateFormat("EEE", locale)
    val monthFmt = SimpleDateFormat("MMM yyyy", locale)
    val shortMonthFmt = SimpleDateFormat("MMM", locale)

    val buckets = mutableListOf<MetricBucketRow>()
    val cal = Calendar.getInstance().apply { timeInMillis = periodStart }
    val endDay = DateUtils.endOfDay(periodEnd)

    fun maybeBn(s: String): String = if (useBnDigits && isBn) MoneyMath.toBengaliDigits(s) else s

    when (period) {
      ReportPeriod.DAY, ReportPeriod.WEEK, ReportPeriod.MONTH -> {
        while (cal.timeInMillis <= endDay) {
          val s = DateUtils.startOfDay(cal.timeInMillis)
          val e = DateUtils.endOfDay(cal.timeInMillis)
          val txsInDay = matchingTxs.filter { it.transactionDate in s..e }
          val rawSum = txsInDay.sumOf(contributionOf)
          val sum = if (metric == DashboardMetricType.EXPENSE) rawSum.coerceAtLeast(0L) else rawSum
          val shortLbl = if (period == ReportPeriod.WEEK) shortWeekdayFmt.format(Date(s)) else maybeBn(shortDayFmt.format(Date(s)))
          buckets.add(
            MetricBucketRow(
              key = DateUtils.dayKey(s),
              label = maybeBn(dayFmt.format(Date(s))),
              shortLabel = shortLbl,
              startMillis = s,
              endMillis = e,
              amountMinor = sum,
              transactionCount = txsInDay.size,
              isZero = txsInDay.isEmpty(),
            )
          )
          cal.add(Calendar.DAY_OF_YEAR, 1)
        }
      }
      ReportPeriod.YEAR, ReportPeriod.ALL -> {
        cal.set(Calendar.DAY_OF_MONTH, 1)
        var guard = 0
        while (cal.timeInMillis <= endDay && guard < 240) {
          val s = DateUtils.startOfDay(cal.timeInMillis)
          val monthEndCal = Calendar.getInstance().apply {
            timeInMillis = s
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
          }
          val e = DateUtils.endOfDay(monthEndCal.timeInMillis)
          val txsInMonth = matchingTxs.filter { it.transactionDate in s..e }
          val rawSum = txsInMonth.sumOf(contributionOf)
          val sum = if (metric == DashboardMetricType.EXPENSE) rawSum.coerceAtLeast(0L) else rawSum
          val key = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH) + 1}"
          buckets.add(
            MetricBucketRow(
              key = key,
              label = maybeBn(monthFmt.format(Date(s))),
              shortLabel = maybeBn(shortMonthFmt.format(Date(s))),
              startMillis = s,
              endMillis = e,
              amountMinor = sum,
              transactionCount = txsInMonth.size,
              isZero = txsInMonth.isEmpty(),
            )
          )
          cal.add(Calendar.MONTH, 1)
          guard++
        }
      }
    }

    val maxAbs = buckets.maxOfOrNull { abs(it.amountMinor) }?.coerceAtLeast(1L) ?: 1L
    return buckets.map { it.copy(shareFraction = abs(it.amountMinor).toFloat() / maxAbs.toFloat()) }
  }
}

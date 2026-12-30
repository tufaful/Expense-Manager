package com.example.domain.util

import com.example.domain.model.BudgetPeriod
import com.example.domain.model.RecurrenceType
import com.example.domain.model.ReportPeriod
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {

  fun startOfDay(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
      timeInMillis = millis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
  }

  fun endOfDay(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
      timeInMillis = millis
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
  }

  /**
   * Material 3 DatePicker / DateRangePicker returns epoch millis at UTC midnight for the chosen calendar date.
   * Extract YEAR/MONTH/DAY in UTC and map them onto the device's local timezone so negative UTC offsets never shift -1 day.
   */
  fun utcDateMillisToLocalStartOfDay(utcMillis: Long): Long {
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
      set(Calendar.YEAR, utc.get(Calendar.YEAR))
      set(Calendar.MONTH, utc.get(Calendar.MONTH))
      set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  fun utcDateMillisToLocalEndOfDay(utcMillis: Long): Long = endOfDay(utcDateMillisToLocalStartOfDay(utcMillis))

  fun utcDateMillisPreservingTime(utcMillis: Long, existingLocalMillis: Long): Long {
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    val oldLocal = Calendar.getInstance().apply { timeInMillis = existingLocalMillis }
    return Calendar.getInstance().apply {
      set(Calendar.YEAR, utc.get(Calendar.YEAR))
      set(Calendar.MONTH, utc.get(Calendar.MONTH))
      set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
      set(Calendar.HOUR_OF_DAY, oldLocal.get(Calendar.HOUR_OF_DAY))
      set(Calendar.MINUTE, oldLocal.get(Calendar.MINUTE))
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  fun localMillisToUtcDatePickerMillis(localMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(Calendar.YEAR, local.get(Calendar.YEAR))
      set(Calendar.MONTH, local.get(Calendar.MONTH))
      set(Calendar.DAY_OF_MONTH, local.get(Calendar.DAY_OF_MONTH))
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  fun periodBounds(period: ReportPeriod, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    return when (period) {
      ReportPeriod.DAY -> startOfDay(now) to endOfDay(now)
      ReportPeriod.WEEK -> {
        cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
        val start = startOfDay(cal.timeInMillis)
        cal.add(Calendar.DAY_OF_YEAR, 6)
        start to endOfDay(cal.timeInMillis)
      }
      ReportPeriod.MONTH -> {
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val start = startOfDay(cal.timeInMillis)
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        start to endOfDay(cal.timeInMillis)
      }
      ReportPeriod.YEAR -> {
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val start = startOfDay(cal.timeInMillis)
        cal.set(Calendar.MONTH, Calendar.DECEMBER)
        cal.set(Calendar.DAY_OF_MONTH, 31)
        start to endOfDay(cal.timeInMillis)
      }
      ReportPeriod.ALL -> 0L to Long.MAX_VALUE / 2
    }
  }

  fun budgetPeriodBounds(period: BudgetPeriod, customStart: Long?, customEnd: Long?, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
    return when (period) {
      BudgetPeriod.DAILY -> periodBounds(ReportPeriod.DAY, now)
      BudgetPeriod.WEEKLY -> periodBounds(ReportPeriod.WEEK, now)
      BudgetPeriod.MONTHLY -> periodBounds(ReportPeriod.MONTH, now)
      BudgetPeriod.YEARLY -> periodBounds(ReportPeriod.YEAR, now)
      BudgetPeriod.CUSTOM -> (customStart ?: periodBounds(ReportPeriod.MONTH, now).first) to
        (customEnd ?: periodBounds(ReportPeriod.MONTH, now).second)
    }
  }

  fun nextOccurrence(fromMillis: Long, type: RecurrenceType, intervalDays: Int = 1): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = fromMillis }
    when (type) {
      RecurrenceType.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
      RecurrenceType.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
      RecurrenceType.MONTHLY -> cal.add(Calendar.MONTH, 1)
      RecurrenceType.YEARLY -> cal.add(Calendar.YEAR, 1)
      RecurrenceType.CUSTOM_DAYS -> cal.add(Calendar.DAY_OF_YEAR, intervalDays.coerceAtLeast(1))
    }
    return cal.timeInMillis
  }

  fun occurrenceKey(ruleId: String, dateMillis: Long): String {
    val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    return "${ruleId}_${fmt.format(Date(dateMillis))}"
  }

  fun dayKey(millis: Long): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
  }

  fun formatShortDate(millis: Long, isBn: Boolean): String {
    val pattern = "dd MMM yyyy"
    val locale = if (isBn) Locale("bn", "BD") else Locale.ENGLISH
    val s = SimpleDateFormat(pattern, locale).format(Date(millis))
    return if (isBn) MoneyMath.toBengaliDigits(s) else s
  }

  fun formatDayHeader(millis: Long, isBn: Boolean): String {
    val today = dayKey(System.currentTimeMillis())
    val yesterday = dayKey(System.currentTimeMillis() - 86_400_000L)
    val key = dayKey(millis)
    return when (key) {
      today -> if (isBn) "আজ" else "Today"
      yesterday -> if (isBn) "গতকাল" else "Yesterday"
      else -> formatShortDate(millis, isBn)
    }
  }

  fun formatTime(millis: Long, isBn: Boolean): String {
    val s = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(millis))
    return if (isBn) MoneyMath.toBengaliDigits(s) else s
  }

  fun formatMonthYear(year: Int, monthZeroBased: Int, isBn: Boolean): String {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    val locale = if (isBn) Locale("bn", "BD") else Locale.ENGLISH
    val s = SimpleDateFormat("MMMM yyyy", locale).format(cal.time)
    return if (isBn) MoneyMath.toBengaliDigits(s) else s
  }

  fun daysInMonth(year: Int, monthZeroBased: Int): Int {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
  }

  fun firstWeekdayOffset(year: Int, monthZeroBased: Int): Int {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY)
  }

  fun dayMillis(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
    return Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, dayOfMonth)
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  fun daysElapsedInPeriod(startMillis: Long, endMillis: Long, now: Long = System.currentTimeMillis()): Int {
    val cappedEnd = minOf(endMillis, now)
    if (cappedEnd <= startMillis) return 1
    return (((cappedEnd - startMillis) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
  }

  fun formatIso(millis: Long): String {
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date(millis))
  }
}

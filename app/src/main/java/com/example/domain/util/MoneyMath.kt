package com.example.domain.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Exact monetary arithmetic using integer minor units (Long) and BigDecimal only for FX conversion.
 * Binary floating-point types (Float/Double) are strictly avoided for financial values.
 */
object MoneyMath {

  private val BENGALI_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

  fun scaleFactor(decimalPlaces: Int): Long {
    var factor = 1L
    repeat(decimalPlaces.coerceIn(0, 6)) { factor *= 10L }
    return factor
  }

  /**
   * Parses a user-entered monetary string (supports English and Bengali digits, respects custom separators)
   * into exact integer minor units. Returns null if invalid or exceeds precision bounds.
   */
  fun parseToMinorUnits(
    rawInput: String,
    decimalPlaces: Int = 2,
    decimalSeparator: String = ".",
    thousandSeparator: String = ",",
  ): Long? {
    var normalized = normalizeDigits(rawInput.trim())
      .replace(" ", "")
      .replace("৳", "")
      .replace("$", "")
      .replace("€", "")
      .replace("£", "")
      .replace("₹", "")
    if (thousandSeparator.isNotEmpty() && thousandSeparator != decimalSeparator) {
      normalized = normalized.replace(thousandSeparator, "")
    }
    if (decimalSeparator == ",") {
      // Allow dot only if used as decimal fallback when comma isn't present, otherwise convert decimal comma to dot
      normalized = if (normalized.contains(",")) normalized.replace(",", ".") else normalized
    } else {
      if (decimalSeparator.isNotEmpty() && decimalSeparator != ".") {
        normalized = normalized.replace(decimalSeparator, ".")
      }
      normalized = normalized.replace(",", "")
    }
    if (normalized.isEmpty()) return null
    val bd = try {
      BigDecimal(normalized)
    } catch (_: NumberFormatException) {
      return null
    }
    if (bd.compareTo(BigDecimal.ZERO) < 0) return null
    return try {
      bd.movePointRight(decimalPlaces.coerceIn(0, 6))
        .setScale(0, RoundingMode.HALF_EVEN)
        .longValueExact()
    } catch (_: ArithmeticException) {
      null
    }
  }

  fun parsePositiveRate(rawInput: String): BigDecimal? {
    val trimmed = normalizeDigits(rawInput.trim()).replace(" ", "")
    val normalized = if (trimmed.contains(',') && !trimmed.contains('.') && trimmed.count { it == ',' } == 1) {
      trimmed.replace(',', '.')
    } else {
      trimmed.replace(",", "")
    }
    val bd = try {
      BigDecimal(normalized)
    } catch (_: NumberFormatException) {
      return null
    }
    return if (bd > BigDecimal.ZERO) bd.setScale(6, RoundingMode.HALF_EVEN).stripTrailingZeros() else null
  }

  /**
   * Converts minor units from a source currency to destination currency using an exact decimal rate.
   */
  fun convertMinorUnits(
    amountMinor: Long,
    fromDecimals: Int,
    toDecimals: Int,
    rateString: String,
  ): Long {
    val rate = try {
      BigDecimal(rateString)
    } catch (_: Exception) {
      BigDecimal.ONE
    }
    if (rate.compareTo(BigDecimal.ZERO) <= 0) return amountMinor
    val fromMajor = BigDecimal.valueOf(amountMinor).movePointLeft(fromDecimals.coerceIn(0, 6))
    val toMajor = fromMajor.multiply(rate)
    return try {
      toMajor.movePointRight(toDecimals.coerceIn(0, 6))
        .setScale(0, RoundingMode.HALF_EVEN)
        .longValueExact()
    } catch (_: ArithmeticException) {
      0L
    }
  }

  fun format(
    amountMinor: Long,
    symbol: String,
    decimalPlaces: Int = 2,
    symbolBefore: Boolean = true,
    thousandSeparator: String = ",",
    decimalSeparator: String = ".",
    showSign: Boolean = false,
    masked: Boolean = false,
    useBengaliDigits: Boolean = false,
  ): String {
    if (masked) {
      return if (symbolBefore) "$symbol •••••" else "••••• $symbol"
    }
    val decimals = decimalPlaces.coerceIn(0, 6)
    val isNegative = amountMinor < 0L
    val absMinor = if (amountMinor == Long.MIN_VALUE) Long.MAX_VALUE else abs(amountMinor)
    val factor = scaleFactor(decimals)
    val wholePart = absMinor / factor
    val fracPart = absMinor % factor

    val wholeGrouped = groupThousands(wholePart.toString(), thousandSeparator)
    val numberStr = if (decimals > 0) {
      val fracStr = fracPart.toString().padStart(decimals, '0')
      "$wholeGrouped$decimalSeparator$fracStr"
    } else {
      wholeGrouped
    }
    val localizedNumber = if (useBengaliDigits) toBengaliDigits(numberStr) else numberStr
    val sign = when {
      isNegative -> "-"
      showSign && amountMinor > 0L -> "+"
      else -> ""
    }
    return if (symbolBefore) {
      "$sign$symbol$localizedNumber"
    } else {
      "$sign$localizedNumber $symbol"
    }
  }

  fun minorToEditableString(amountMinor: Long, decimalPlaces: Int = 2): String {
    if (amountMinor == 0L) return ""
    val decimals = decimalPlaces.coerceIn(0, 6)
    return BigDecimal.valueOf(abs(amountMinor))
      .movePointLeft(decimals)
      .stripTrailingZeros()
      .toPlainString()
  }

  fun normalizeDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      val bnIdx = BENGALI_DIGITS.indexOf(ch)
      sb.append(if (bnIdx >= 0) ('0' + bnIdx) else ch)
    }
    return sb.toString()
  }

  fun toBengaliDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      if (ch in '0'..'9') {
        sb.append(BENGALI_DIGITS[ch - '0'])
      } else {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  private fun groupThousands(digits: String, separator: String): String {
    if (separator.isEmpty() || digits.length <= 3) return digits
    val sb = StringBuilder()
    var count = 0
    for (i in digits.length - 1 downTo 0) {
      if (count == 3) {
        sb.append(separator)
        count = 0
      }
      sb.append(digits[i])
      count++
    }
    return sb.reverse().toString()
  }
}

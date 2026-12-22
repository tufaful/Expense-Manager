package com.example.domain.util

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Pure-Kotlin safe recursive-descent arithmetic evaluator for the built-in entry form calculator.
 * Supports +, -, *, /, %, parentheses, decimal numbers, and Bengali digits.
 */
object CalculatorEvaluator {

  private val MC = MathContext(12, RoundingMode.HALF_EVEN)

  fun evaluate(rawExpression: String): BigDecimal? {
    val expr = MoneyMath.normalizeDigits(rawExpression)
      .replace("×", "*")
      .replace("÷", "/")
      .replace("−", "-")
      .replace(",", "")
      .replace(" ", "")
    if (expr.isEmpty()) return null
    return runCatching {
      val parser = Parser(expr)
      val value = parser.parseExpression()
      if (parser.pos < parser.input.length) return null
      value.stripTrailingZeros()
    }.getOrNull()
  }

  fun formatResult(rawExpression: String, maxDecimals: Int = 2): String? {
    val result = evaluate(rawExpression) ?: return null
    return result
      .setScale(maxDecimals.coerceIn(0, 6), RoundingMode.HALF_EVEN)
      .stripTrailingZeros()
      .toPlainString()
  }

  private class Parser(val input: String) {
    var pos: Int = 0

    private fun peek(): Char? = if (pos < input.length) input[pos] else null

    fun parseExpression(): BigDecimal {
      var left = parseTerm()
      while (true) {
        when (peek()) {
          '+' -> {
            pos++
            val right = parseTerm()
            left = left.add(right, MC)
          }
          '-' -> {
            pos++
            val right = parseTerm()
            left = left.subtract(right, MC)
          }
          else -> return left
        }
      }
    }

    private fun parseTerm(): BigDecimal {
      var left = parseFactor()
      while (true) {
        when (peek()) {
          '*' -> {
            pos++
            val right = parseFactor()
            left = left.multiply(right, MC)
          }
          '/' -> {
            pos++
            val right = parseFactor()
            require(right.compareTo(BigDecimal.ZERO) != 0) { "Division by zero" }
            left = left.divide(right, MC)
          }
          else -> return left
        }
      }
    }

    private fun parseFactor(): BigDecimal {
      var value = when (peek()) {
        '+' -> {
          pos++
          parseFactor()
        }
        '-' -> {
          pos++
          parseFactor().negate()
        }
        '(' -> {
          pos++
          val inner = parseExpression()
          require(peek() == ')') { "Unclosed parenthesis" }
          pos++
          inner
        }
        else -> parseNumber()
      }
      if (peek() == '%') {
        pos++
        value = value.divide(BigDecimal(100), MC)
      }
      return value
    }

    private fun parseNumber(): BigDecimal {
      val start = pos
      var seenDot = false
      while (pos < input.length) {
        val ch = input[pos]
        if (ch in '0'..'9') {
          pos++
        } else if (ch == '.' && !seenDot) {
          seenDot = true
          pos++
        } else {
          break
        }
      }
      require(pos > start) { "Expected number at $start" }
      return BigDecimal(input.substring(start, pos))
    }
  }
}

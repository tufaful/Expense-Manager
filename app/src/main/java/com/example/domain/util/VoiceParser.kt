package com.example.domain.util

import com.example.domain.model.TransactionType
import java.util.Calendar
import java.util.Locale

data class ParsedVoiceEntry(
  val rawText: String,
  val type: TransactionType,
  val amountInput: String,
  val categoryHint: String?,
  val accountHint: String?,
  val dateMillis: Long,
  val dateLabel: String?,
  val description: String,
)

object VoiceParser {

  private val incomeWords = listOf(
    "income", "salary", "earned", "received", "bonus", "freelance", "profit",
    "আয়", "বেতন", "পেয়েছি", "পেয়েছি", "বোনাস", "লাভ", "জমা",
  )

  private val transferWords = listOf(
    "transfer", "moved", "স্থানান্তর", "পাঠিয়েছি", "ট্রান্সফার",
  )

  private val categoryHints = mapOf(
    "Food" to listOf("food", "lunch", "dinner", "breakfast", "grocery", "groceries", "restaurant", "tea", "খাবার", "খাবারে", "বাজার", "নাস্তা", "চা"),
    "Transportation" to listOf("bus", "train", "uber", "rickshaw", "fuel", "taxi", "transport", "বাস", "ট্রেন", "রিকশা", "তেল", "যাতায়াত", "যাতায়াতে"),
    "Housing" to listOf("rent", "electricity", "water", "bill", "internet", "ভাড়া", "ভাড়া", "বিদ্যুৎ", "বিল", "পানি", "ইন্টারনেট"),
    "Shopping" to listOf("shop", "shopping", "clothes", "electronics", "phone", "কেনাকাটা", "পোশাক", "ফোন"),
    "Health" to listOf("doctor", "medicine", "hospital", "pharmacy", "ডাক্তার", "ওষুধ", "হাসপাতাল"),
    "Education" to listOf("book", "tuition", "course", "school", "বই", "টিউশন", "কোর্স"),
    "Salary" to listOf("salary", "wage", "বেতন"),
    "Freelance" to listOf("freelance", "client", "project", "ফ্রিল্যান্স"),
  )

  private val accountHints = listOf(
    "bkash" to listOf("bkash", "বিকাশ"),
    "nagad" to listOf("nagad", "নগদে"),
    "bank" to listOf("bank", "ব্যাংক", "ব্যাংকে"),
    "card" to listOf("card", "credit", "কার্ড"),
    "cash" to listOf("cash", "হাতে"),
  )

  private val bnWords = mapOf(
    "একশো" to 100L, "একশ" to 100L, "দেড়শ" to 150L, "দেড়শ" to 150L,
    "আড়াইশ" to 250L, "দুইশ" to 200L, "পাঁচশ" to 500L,
    "এক" to 1L, "দুই" to 2L, "তিন" to 3L, "চার" to 4L, "পাঁচ" to 5L,
    "ছয়" to 6L, "ছয়" to 6L, "সাত" to 7L, "আট" to 8L, "নয়" to 9L,
    "দশ" to 10L, "বিশ" to 20L, "পঁচিশ" to 25L, "ত্রিশ" to 30L,
    "চল্লিশ" to 40L, "পঞ্চাশ" to 50L,
  )

  private val numPattern = Regex("""\d+(?:[.,]\d{1,2})?""")

  fun parse(transcript: String, nowMillis: Long = System.currentTimeMillis()): ParsedVoiceEntry {
    val cleanText = MoneyMath.normalizeDigits(transcript.trim()).lowercase()
    val txType = when {
      transferWords.any { cleanText.contains(it) } -> TransactionType.TRANSFER
      incomeWords.any { cleanText.contains(it) } -> TransactionType.INCOME
      else -> TransactionType.EXPENSE
    }
    val amount = extractAmount(cleanText)
    val cat = categoryHints.entries.firstOrNull { (_, keys) -> keys.any { cleanText.contains(it) } }?.key
    val acc = accountHints.firstOrNull { (_, keys) -> keys.any { cleanText.contains(it) } }?.first
    val (dateMs, dateTag) = extractDate(cleanText, nowMillis)

    return ParsedVoiceEntry(
      rawText = transcript,
      type = txType,
      amountInput = amount,
      categoryHint = cat,
      accountHint = acc,
      dateMillis = dateMs,
      dateLabel = dateTag,
      description = transcript.trim().take(80),
    )
  }

  private fun extractAmount(text: String): String {
    val stripped = text.replace(",", "")
    val match = numPattern.find(stripped)
    if (match != null) {
      val value = match.value.toDoubleOrNull()
      val suffix = stripped.substring(match.range.last + 1).trimStart()
      if (value != null) {
        return when {
          suffix.startsWith("হাজার") || suffix.startsWith("thousand") -> formatValue(value * 1000.0)
          suffix.startsWith("লাখ") || suffix.startsWith("lakh") -> formatValue(value * 100_000.0)
          suffix.startsWith("শ") || suffix.startsWith("hundred") -> formatValue(value * 100.0)
          else -> match.value
        }
      }
    }
    for ((word, base) in bnWords) {
      if (stripped.contains(word)) {
        val scaled = when {
          stripped.contains("$word হাজার") -> base * 1000L
          stripped.contains("$word লাখ") -> base * 100_000L
          else -> base
        }
        if (scaled >= 10L) return scaled.toString()
      }
    }
    return ""
  }

  private fun formatValue(n: Double): String =
    if (n == n.toLong().toDouble()) n.toLong().toString() else String.format(Locale.US, "%.2f", n)

  private fun extractDate(text: String, nowMillis: Long): Pair<Long, String?> {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return when {
      text.contains("গতকাল") || text.contains("yesterday") -> {
        cal.add(Calendar.DAY_OF_YEAR, -1)
        cal.timeInMillis to "Yesterday"
      }
      text.contains("পরশু") -> {
        cal.add(Calendar.DAY_OF_YEAR, -2)
        cal.timeInMillis to "2 days ago"
      }
      text.contains("আগামী মাস") || text.contains("next month") -> {
        cal.add(Calendar.MONTH, 1)
        cal.timeInMillis to "Next Month"
      }
      text.contains("আগামীকাল") || text.contains("tomorrow") -> {
        cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.timeInMillis to "Tomorrow"
      }
      text.contains("আজ") || text.contains("today") -> nowMillis to "Today"
      else -> nowMillis to null
    }
  }
}

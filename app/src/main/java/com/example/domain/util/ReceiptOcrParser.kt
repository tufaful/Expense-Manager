package com.example.domain.util

data class ParsedReceiptData(
  val rawText: String,
  val merchantName: String,
  val totalAmountInput: String,
  val subtotalInput: String,
  val taxInput: String,
  val detectedDateText: String,
  val detectedTimeText: String,
  val lineItems: List<String>,
)

/**
 * Extracts structured candidate fields from on-device ML Kit OCR text.
 * Output MUST always be reviewed and confirmed by the user before saving a transaction.
 */
object ReceiptOcrParser {

  private val MONEY_REGEX = Regex("""(?<!\d)(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+\.\d{1,2})(?!\d)""")
  private val DATE_REGEX = Regex("""\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2})\b""")
  private val TIME_REGEX = Regex("""\b(\d{1,2}:\d{2}(?::\d{2})?(?:[ \t]*(?:AM|PM|am|pm))?)\b""")

  private val TOTAL_KEYWORDS = listOf("grand total", "net total", "amount due", "total payable", "total", "মোট", "সর্বমোট")
  private val SUBTOTAL_KEYWORDS = listOf("subtotal", "sub total", "sub-total")
  private val TAX_KEYWORDS = listOf("vat", "tax", "gst", "sd", "ভ্যাট")

  fun parse(rawText: String): ParsedReceiptData {
    val normalized = MoneyMath.normalizeDigits(rawText)
    val lines = normalized.lines().map { it.trim() }.filter { it.isNotEmpty() }

    // Merchant is typically the first meaningful non-numeric header line
    val merchant = lines.firstOrNull { line ->
      line.length >= 3 && line.any { it.isLetter() } &&
        !line.lowercase().startsWith("receipt") &&
        !line.lowercase().startsWith("invoice") &&
        !line.lowercase().startsWith("date") &&
        !line.lowercase().startsWith("cash memo")
    }.orEmpty().take(60)

    var totalAmount = ""
    var subtotal = ""
    var tax = ""
    val allNumbers = mutableListOf<Double>()
    val items = mutableListOf<String>()

    for (line in lines) {
      val lower = line.lowercase()
      val nums = MONEY_REGEX.findAll(line).map { it.value.replace(",", "") }.toList()
      val lastNum = nums.lastOrNull()
      nums.mapNotNull { it.toDoubleOrNull() }.forEach { if (it in 0.01..10_000_000.0) allNumbers.add(it) }

      when {
        SUBTOTAL_KEYWORDS.any { lower.contains(it) } && lastNum != null && subtotal.isEmpty() -> subtotal = lastNum
        TAX_KEYWORDS.any { lower.contains(it) } && lastNum != null && tax.isEmpty() -> tax = lastNum
        TOTAL_KEYWORDS.any { lower.contains(it) } && lastNum != null -> totalAmount = lastNum
        line.length in 5..60 && lastNum != null && !lower.contains("change") && !lower.contains("cash") && !lower.contains("card") -> {
          if (items.size < 8) items.add(line)
        }
      }
    }

    if (totalAmount.isEmpty() && allNumbers.isNotEmpty()) {
      totalAmount = allNumbers.maxOrNull()?.let { String.format(java.util.Locale.US, "%.2f", it).trimEnd('0').trimEnd('.') }.orEmpty()
    }

    val detectedDate = DATE_REGEX.find(normalized)?.value.orEmpty()
    val detectedTime = TIME_REGEX.find(normalized)?.value.orEmpty()

    return ParsedReceiptData(
      rawText = rawText,
      merchantName = merchant,
      totalAmountInput = totalAmount,
      subtotalInput = subtotal,
      taxInput = tax,
      detectedDateText = detectedDate,
      detectedTimeText = detectedTime,
      lineItems = items,
    )
  }
}

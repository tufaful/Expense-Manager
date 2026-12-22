package com.example.domain.model

enum class TransactionType(val labelEn: String, val labelBn: String) {
  INCOME("Income", "আয়"),
  EXPENSE("Expense", "ব্যয়"),
  TRANSFER("Transfer", "স্থানান্তর"),
  REFUND("Refund", "ফেরত"),
  ADJUSTMENT("Adjustment", "সমন্বয়"),
  DEBT_PRINCIPAL("Debt", "ঋণ মূলধন");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class EntryType {
  CREDIT,
  DEBIT,
}

enum class AccountType(val labelEn: String, val labelBn: String) {
  CASH("Cash", "নগদ"),
  BANK("Bank", "ব্যাংক"),
  MFS("Mobile Wallet", "মোবাইল ওয়ালেট"),
  SAVINGS("Savings", "সঞ্চয়"),
  CREDIT_CARD("Credit Card", "ক্রেডিট কার্ড"),
  CUSTOM("Custom", "অন্যান্য");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class BudgetPeriod(val labelEn: String, val labelBn: String) {
  DAILY("Daily", "দৈনিক"),
  WEEKLY("Weekly", "সাপ্তাহিক"),
  MONTHLY("Monthly", "মাসিক"),
  YEARLY("Yearly", "বার্ষিক"),
  CUSTOM("Custom", "কাস্টম");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class DebtType(val labelEn: String, val labelBn: String) {
  PAYABLE("I Owe", "দেনা"),
  RECEIVABLE("Owed to Me", "পাওনা");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class RecurrenceType(val labelEn: String, val labelBn: String) {
  DAILY("Daily", "দৈনিক"),
  WEEKLY("Weekly", "সাপ্তাহিক"),
  MONTHLY("Monthly", "মাসিক"),
  YEARLY("Yearly", "বার্ষিক"),
  CUSTOM_DAYS("Every N Days", "প্রতি N দিন");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class ThemeMode(val labelEn: String, val labelBn: String) {
  SYSTEM("System", "সিস্টেম"),
  LIGHT("Light", "লাইট"),
  DARK("Dark", "ডার্ক");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class AppLanguage(val code: String, val displayName: String) {
  EN("en", "English"),
  BN("bn", "বাংলা"),
}

enum class ReportPeriod(val labelEn: String, val labelBn: String) {
  DAY("Today", "আজ"),
  WEEK("This Week", "এই সপ্তাহ"),
  MONTH("This Month", "এই মাস"),
  YEAR("This Year", "এই বছর"),
  ALL("All Time", "সর্বমোট");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

enum class SortOrder(val labelEn: String, val labelBn: String) {
  DATE_DESC("Newest First", "নতুন আগে"),
  DATE_ASC("Oldest First", "পুরাতন আগে"),
  AMOUNT_DESC("Highest Amount", "বেশি পরিমাণ"),
  AMOUNT_ASC("Lowest Amount", "কম পরিমাণ");

  fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

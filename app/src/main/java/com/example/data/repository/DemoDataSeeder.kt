package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.*
import com.example.domain.model.EntryType
import com.example.domain.model.TransactionType
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import java.util.Calendar

/**
 * Deterministic, idempotent demo dataset covering EVERY feature in Expense Manager:
 * multi-currency (BDT + USD), active + archived accounts, parent:subcategory hierarchy,
 * payees/payers/payment methods/statuses/tags, splits, tax, quantity/unit, ref/cheque,
 * transfer + fee, refund, reversed tx, soft-deleted trash item, multi-category + rollover budgets,
 * savings goals + contributions, debts (payable/receivable/overdue/settled) + payments,
 * recurring rules (active/overdue/paused) + occurrences, and financial calendar events.
 */
object DemoDataSeeder {

  private const val DEMO_PREFIX = "demo_"

  private fun daysAgo(days: Int, hour: Int = 11, minute: Int = 15): Long {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -days)
    cal.set(Calendar.HOUR_OF_DAY, hour)
    cal.set(Calendar.MINUTE, minute)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  private fun daysAhead(days: Int): Long = daysAgo(-days, hour = 10, minute = 0)

  suspend fun seedIfEmpty(db: ExpenseDatabase) {
    val hasAccounts = db.accountDao().getAll().isNotEmpty()
    val hasTxs = db.transactionDao().getAll().isNotEmpty()
    if (!hasAccounts && !hasTxs) {
      seedDemoData(db)
    }
  }

  suspend fun seedDemoData(db: ExpenseDatabase) {
    db.withTransaction {
      // Ensure core currencies, categories, settings, and default lookups exist first
      if (db.currencyDao().getAll().isEmpty()) {
        db.currencyDao().upsertAll(DefaultSeeder.defaultCurrencies)
      }
      if (db.categoryDao().getAll().isEmpty()) {
        db.categoryDao().upsertAll(DefaultSeeder.defaultCategories)
      }
      if (db.transactionDao().getAllLookupItems().isEmpty()) {
        db.transactionDao().insertLookupItems(DefaultSeeder.defaultLookupItems)
      }
      val existingSettings = db.settingsDao().getSettings() ?: AppSettingsEntity()
      db.settingsDao().upsert(existingSettings.copy(onboardingDone = true, updatedAt = System.currentTimeMillis()))

      // 1. Exchange rate: 1 USD = 120 BDT
      db.currencyDao().upsertRate(
        CurrencyRateEntity(
          id = "${DEMO_PREFIX}rate_usd_bdt",
          fromCurrencyId = "curr_usd",
          toCurrencyId = "curr_bdt",
          rate = "120",
          effectiveDate = daysAgo(30),
          note = "Demo rate",
        )
      )

      // 2. Accounts (4 active + 1 archived)
      val accounts = listOf(
        AccountEntity(id = "${DEMO_PREFIX}acc_cash", name = "Personal Cash", accountType = "CASH", currencyId = "curr_bdt", openingBalanceMinor = 15000_00L, colorHex = 0xFF059669, description = "Daily wallet"),
        AccountEntity(id = "${DEMO_PREFIX}acc_bank", name = "City Bank", accountType = "BANK", currencyId = "curr_bdt", openingBalanceMinor = 120000_00L, colorHex = 0xFF2563EB, description = "Main salary bank"),
        AccountEntity(id = "${DEMO_PREFIX}acc_bkash", name = "bKash Wallet", accountType = "MOBILE_BANKING", currencyId = "curr_bdt", openingBalanceMinor = 8500_00L, colorHex = 0xFFE2136E, description = "Mobile payments"),
        AccountEntity(id = "${DEMO_PREFIX}acc_usd", name = "USD Card", accountType = "CARD", currencyId = "curr_usd", openingBalanceMinor = 500_00L, colorHex = 0xFF7C3AED, description = "Freelance USD card"),
        AccountEntity(id = "${DEMO_PREFIX}acc_old", name = "Old Rocket", accountType = "MOBILE_BANKING", currencyId = "curr_bdt", openingBalanceMinor = 0L, colorHex = 0xFF64748B, isActive = false, description = "Archived demo account"),
      )
      db.accountDao().upsertAll(accounts)

      // 3. Payees & Payers lookup items
      val lookups = listOf(
        LookupItemEntity(id = "${DEMO_PREFIX}payee_shwapno", type = "PAYEE", name = "Shwapno Super Shop", sortOrder = 1),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_pathao", type = "PAYEE", name = "Pathao", sortOrder = 2),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_desco", type = "PAYEE", name = "DESCO Electricity", sortOrder = 3),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_amber", type = "PAYEE", name = "Amber IT", sortOrder = 4),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_lazz", type = "PAYEE", name = "Lazz Pharma", sortOrder = 5),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_kabab", type = "PAYEE", name = "Star Kabab", sortOrder = 6),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_aarong", type = "PAYEE", name = "Aarong", sortOrder = 7),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_landlord", type = "PAYEE", name = "Landlord Karim", sortOrder = 8),
        LookupItemEntity(id = "${DEMO_PREFIX}payee_daraz", type = "PAYEE", name = "Daraz", sortOrder = 9),
        LookupItemEntity(id = "${DEMO_PREFIX}payer_techcorp", type = "PAYER", name = "TechCorp BD", sortOrder = 1),
        LookupItemEntity(id = "${DEMO_PREFIX}payer_upwork", type = "PAYER", name = "Upwork Client", sortOrder = 2),
        LookupItemEntity(id = "${DEMO_PREFIX}payer_family", type = "PAYER", name = "Family Gift", sortOrder = 3),
        LookupItemEntity(id = "${DEMO_PREFIX}payer_bank", type = "PAYER", name = "City Bank Dividend", sortOrder = 4),
      )
      db.transactionDao().insertLookupItems(lookups)

      // 4. Tags
      val tagNames = listOf("essential", "work", "family", "travel", "health", "bill", "dining", "online")
      val tagIdMap = mutableMapOf<String, String>()
      tagNames.forEach { tName ->
        val existing = db.transactionDao().getTagByName(tName)
        if (existing != null) {
          tagIdMap[tName] = existing.id
        } else {
          val id = "${DEMO_PREFIX}tag_$tName"
          db.transactionDao().insertTag(TagEntity(id = id, name = tName))
          tagIdMap[tName] = db.transactionDao().getTagByName(tName)?.id ?: id
        }
      }

      // Helper to insert tx + authoritative ledger + tag links
      val ledgerToInsert = mutableListOf<LedgerEntryEntity>()
      suspend fun addTx(tx: TransactionEntity, destAccCurId: String? = null) {
        db.transactionDao().upsert(tx)
        db.transactionDao().deleteLedgerForTransaction(tx.id)
        db.transactionDao().clearTagsForTransaction(tx.id)
        if (tx.deletedAt == null) {
          when (tx.transactionType) {
            TransactionType.INCOME.name, TransactionType.REFUND.name -> {
              ledgerToInsert.add(LedgerEntryEntity(id = "${tx.id}_le1", transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.CREDIT.name, memo = tx.description))
            }
            TransactionType.EXPENSE.name -> {
              ledgerToInsert.add(LedgerEntryEntity(id = "${tx.id}_le1", transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = -tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.DEBIT.name, memo = tx.description))
            }
            TransactionType.TRANSFER.name -> {
              ledgerToInsert.add(LedgerEntryEntity(id = "${tx.id}_le1", transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = -tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.DEBIT.name, memo = "Transfer out"))
              if (tx.feeMinor > 0L) {
                ledgerToInsert.add(LedgerEntryEntity(id = "${tx.id}_le_fee", transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = -tx.feeMinor, currencyId = tx.currencyId, entryType = EntryType.DEBIT.name, memo = "Transfer fee"))
              }
              tx.destinationAccountId?.let { destId ->
                ledgerToInsert.add(LedgerEntryEntity(id = "${tx.id}_le2", transactionId = tx.id, accountId = destId, signedAmountMinor = tx.destinationAmountMinor ?: tx.amountMinor, currencyId = destAccCurId ?: tx.currencyId, entryType = EntryType.CREDIT.name, memo = "Transfer in"))
              }
            }
          }
        }
        tx.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tn ->
          tagIdMap[tn]?.let { tid -> db.transactionDao().insertTransactionTag(TransactionTagEntity(tx.id, tid)) }
        }
      }

      // 5. Realistic Transactions across 6 months (Today, This Week, This Month, Last Month, 2-5 Months Ago)
      val txs = listOf(
        // Today
        TransactionEntity(id = "${DEMO_PREFIX}tx_01", transactionType = "EXPENSE", amountMinor = 180_00L, currencyId = "curr_bdt", baseAmountMinor = 180_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_food", subcategoryId = "sub_snacks", transactionDate = daysAgo(0, 9, 30), description = "Morning tea & snacks", counterparty = "Star Kabab", paymentMethod = "Cash", status = "Cleared", tags = "dining", quantity = "2", unit = "PCS"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_02", transactionType = "EXPENSE", amountMinor = 250_00L, currencyId = "curr_bdt", baseAmountMinor = 250_00L, accountId = "${DEMO_PREFIX}acc_bkash", categoryId = "cat_transport", subcategoryId = "sub_train", transactionDate = daysAgo(0, 12, 10), description = "Office ride", counterparty = "Pathao", paymentMethod = "bKash", status = "Cleared", reference = "BK-88412", tags = "work,travel", quantity = "1", unit = "PCS"),
        // This week — SPLIT transaction!
        TransactionEntity(id = "${DEMO_PREFIX}tx_split", transactionType = "EXPENSE", amountMinor = 4500_00L, currencyId = "curr_bdt", baseAmountMinor = 4500_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_food", subcategoryId = "sub_groceries", transactionDate = daysAgo(1, 18, 45), description = "Weekly super shop (split)", counterparty = "Shwapno Super Shop", paymentMethod = "Card", status = "Reconciled", reference = "POS-90321", taxMinor = 215_00L, tags = "essential,family", quantity = "1", unit = "SET"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_04", transactionType = "EXPENSE", amountMinor = 650_00L, currencyId = "curr_bdt", baseAmountMinor = 650_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_health", subcategoryId = "sub_medicine", transactionDate = daysAgo(2, 16, 0), description = "Vitamins & cold meds", counterparty = "Lazz Pharma", paymentMethod = "Cash", status = "Cleared", tags = "health,essential", quantity = "3", unit = "BOX"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_05", transactionType = "EXPENSE", amountMinor = 1000_00L, currencyId = "curr_bdt", baseAmountMinor = 1000_00L, accountId = "${DEMO_PREFIX}acc_bkash", categoryId = "cat_utilities", subcategoryId = "sub_internet", transactionDate = daysAgo(3, 10, 20), description = "Broadband internet bill", counterparty = "Amber IT", paymentMethod = "bKash", status = "Cleared", reference = "NET-202612", tags = "bill,essential", quantity = "1", unit = "MONTH"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_06", transactionType = "TRANSFER", amountMinor = 10000_00L, currencyId = "curr_bdt", baseAmountMinor = 10000_00L, accountId = "${DEMO_PREFIX}acc_bank", destinationAccountId = "${DEMO_PREFIX}acc_bkash", destinationAmountMinor = 10000_00L, feeMinor = 18_50L, transactionDate = daysAgo(4, 14, 0), description = "Top-up bKash wallet", paymentMethod = "Bank Transfer", status = "Reconciled", reference = "TRF-7712", tags = "bill"),
        // This month
        TransactionEntity(id = "${DEMO_PREFIX}tx_07", transactionType = "INCOME", amountMinor = 45000_00L, currencyId = "curr_bdt", baseAmountMinor = 45000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_salary", subcategoryId = "sub_monthly_sal", transactionDate = daysAgo(6, 11, 0), description = "December salary", counterparty = "TechCorp BD", paymentMethod = "Bank Transfer", status = "Reconciled", reference = "SAL-202612", tags = "work"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_08", transactionType = "INCOME", amountMinor = 250_00L, currencyId = "curr_usd", exchangeRate = "120", baseAmountMinor = 30000_00L, accountId = "${DEMO_PREFIX}acc_usd", categoryId = "cat_freelance", subcategoryId = "sub_client", transactionDate = daysAgo(8, 20, 0), description = "UI audit project (USD)", counterparty = "Upwork Client", paymentMethod = "Card", status = "Cleared", reference = "UPW-442", tags = "work,online"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_09", transactionType = "EXPENSE", amountMinor = 12000_00L, currencyId = "curr_bdt", baseAmountMinor = 12000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_housing", subcategoryId = "sub_rent", transactionDate = daysAgo(10, 9, 0), description = "December house rent", counterparty = "Landlord Karim", paymentMethod = "Cheque", status = "Cleared", reference = "CHQ-10045", tags = "essential,bill", quantity = "1", unit = "MONTH"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_10", transactionType = "EXPENSE", amountMinor = 2850_00L, currencyId = "curr_bdt", baseAmountMinor = 2850_00L, accountId = "${DEMO_PREFIX}acc_bkash", categoryId = "cat_housing", subcategoryId = "sub_electric", transactionDate = daysAgo(11, 15, 30), description = "Electricity bill", counterparty = "DESCO Electricity", paymentMethod = "bKash", status = "Cleared", reference = "DESCO-5582", taxMinor = 140_00L, tags = "bill,essential"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_11", transactionType = "EXPENSE", amountMinor = 4200_00L, currencyId = "curr_bdt", baseAmountMinor = 4200_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_shopping", subcategoryId = "sub_clothes", transactionDate = daysAgo(12, 17, 15), description = "Winter jacket", counterparty = "Aarong", paymentMethod = "Card", status = "Pending", reference = "INV-3391", taxMinor = 210_00L, tags = "family", quantity = "1", unit = "PCS"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_12", transactionType = "EXPENSE", amountMinor = 1650_00L, currencyId = "curr_bdt", baseAmountMinor = 1650_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_food", subcategoryId = "sub_restaurant", transactionDate = daysAgo(13, 20, 30), description = "Family dinner", counterparty = "Star Kabab", paymentMethod = "Cash", status = "Cleared", tags = "dining,family"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_13", transactionType = "EXPENSE", amountMinor = 3400_00L, currencyId = "curr_bdt", baseAmountMinor = 3400_00L, accountId = "${DEMO_PREFIX}acc_bkash", categoryId = "cat_shopping", subcategoryId = "sub_electronics", transactionDate = daysAgo(14, 13, 45), description = "Wireless mouse & hub", counterparty = "Daraz", paymentMethod = "bKash", status = "Unverified", reference = "DRZ-77231", tags = "online,work", quantity = "2", unit = "PCS"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_14", transactionType = "REFUND", amountMinor = 1250_00L, currencyId = "curr_bdt", baseAmountMinor = 1250_00L, accountId = "${DEMO_PREFIX}acc_bkash", categoryId = "cat_shopping", subcategoryId = "sub_electronics", transactionDate = daysAgo(12, 11, 0), description = "Refund: damaged cable", counterparty = "Daraz", paymentMethod = "bKash", status = "Cleared", relatedTransactionId = "${DEMO_PREFIX}tx_13", tags = "online"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_15", transactionType = "EXPENSE", amountMinor = 1200_00L, currencyId = "curr_bdt", baseAmountMinor = 1200_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_transport", subcategoryId = "sub_fuel", transactionDate = daysAgo(15, 8, 20), description = "Petrol refill", counterparty = "Pathao", paymentMethod = "Cash", status = "Cleared", tags = "travel", quantity = "10", unit = "L"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_16", transactionType = "EXPENSE", amountMinor = 950_00L, currencyId = "curr_bdt", baseAmountMinor = 950_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_education", subcategoryId = "sub_books", transactionDate = daysAgo(16, 15, 0), description = "Technical books", counterparty = "Daraz", paymentMethod = "Cash", status = "Cleared", tags = "work,online", quantity = "2", unit = "PCS"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_17", transactionType = "EXPENSE", amountMinor = 800_00L, currencyId = "curr_bdt", baseAmountMinor = 800_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_entertainment", subcategoryId = "sub_outing", transactionDate = daysAgo(17, 19, 0), description = "Movie tickets", paymentMethod = "Cash", status = "Cleared", tags = "family", quantity = "2", unit = "PCS"),
        // Soft-deleted Trash sample
        TransactionEntity(id = "${DEMO_PREFIX}tx_trash", transactionType = "EXPENSE", amountMinor = 490_00L, currencyId = "curr_bdt", baseAmountMinor = 490_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_food", subcategoryId = "sub_snacks", transactionDate = daysAgo(5, 17, 0), description = "Duplicate coffee entry", counterparty = "Star Kabab", paymentMethod = "Cash", status = "Unverified", deletedAt = daysAgo(1)),
        // Previous months (for 6-month trend & period delta comparison!)
        TransactionEntity(id = "${DEMO_PREFIX}tx_m1_inc", transactionType = "INCOME", amountMinor = 45000_00L, currencyId = "curr_bdt", baseAmountMinor = 45000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_salary", subcategoryId = "sub_monthly_sal", transactionDate = daysAgo(35), description = "November salary", counterparty = "TechCorp BD", paymentMethod = "Bank Transfer", status = "Reconciled", tags = "work"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m1_exp1", transactionType = "EXPENSE", amountMinor = 12000_00L, currencyId = "curr_bdt", baseAmountMinor = 12000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_housing", subcategoryId = "sub_rent", transactionDate = daysAgo(38), description = "November rent", counterparty = "Landlord Karim", paymentMethod = "Bank Transfer", status = "Reconciled", tags = "bill,essential"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m1_exp2", transactionType = "EXPENSE", amountMinor = 9800_00L, currencyId = "curr_bdt", baseAmountMinor = 9800_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_food", subcategoryId = "sub_groceries", transactionDate = daysAgo(33), description = "Monthly groceries", counterparty = "Shwapno Super Shop", paymentMethod = "Card", status = "Cleared", tags = "essential,family"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m1_gift", transactionType = "INCOME", amountMinor = 5000_00L, currencyId = "curr_bdt", baseAmountMinor = 5000_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_gift", transactionDate = daysAgo(40), description = "Family gift", counterparty = "Family Gift", paymentMethod = "Cash", status = "Cleared", tags = "family"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m2_inc", transactionType = "INCOME", amountMinor = 52000_00L, currencyId = "curr_bdt", baseAmountMinor = 52000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_salary", transactionDate = daysAgo(65), description = "October salary + bonus", counterparty = "TechCorp BD", paymentMethod = "Bank Transfer", status = "Reconciled", tags = "work"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m2_exp", transactionType = "EXPENSE", amountMinor = 28500_00L, currencyId = "curr_bdt", baseAmountMinor = 28500_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_housing", transactionDate = daysAgo(64), description = "Oct rent & bills", counterparty = "Landlord Karim", paymentMethod = "Bank Transfer", status = "Cleared", tags = "bill,essential"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m3_inc", transactionType = "INCOME", amountMinor = 45000_00L, currencyId = "curr_bdt", baseAmountMinor = 45000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_salary", transactionDate = daysAgo(95), description = "September salary", counterparty = "TechCorp BD", paymentMethod = "Bank Transfer", status = "Reconciled", tags = "work"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m3_exp", transactionType = "EXPENSE", amountMinor = 24200_00L, currencyId = "curr_bdt", baseAmountMinor = 24200_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_food", transactionDate = daysAgo(93), description = "Sept household expenses", counterparty = "Shwapno Super Shop", paymentMethod = "Cash", status = "Cleared", tags = "essential"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m4_inc", transactionType = "INCOME", amountMinor = 48000_00L, currencyId = "curr_bdt", baseAmountMinor = 48000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_invest", subcategoryId = "sub_interest", transactionDate = daysAgo(125), description = "Salary & dividend", counterparty = "City Bank Dividend", paymentMethod = "Bank Transfer", status = "Cleared", tags = "work"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m4_exp", transactionType = "EXPENSE", amountMinor = 26900_00L, currencyId = "curr_bdt", baseAmountMinor = 26900_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_shopping", transactionDate = daysAgo(122), description = "August shopping & bills", counterparty = "Aarong", paymentMethod = "Card", status = "Cleared", tags = "family"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m5_inc", transactionType = "INCOME", amountMinor = 45000_00L, currencyId = "curr_bdt", baseAmountMinor = 45000_00L, accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_salary", transactionDate = daysAgo(155), description = "July salary", counterparty = "TechCorp BD", paymentMethod = "Bank Transfer", status = "Reconciled", tags = "work"),
        TransactionEntity(id = "${DEMO_PREFIX}tx_m5_exp", transactionType = "EXPENSE", amountMinor = 21400_00L, currencyId = "curr_bdt", baseAmountMinor = 21400_00L, accountId = "${DEMO_PREFIX}acc_cash", categoryId = "cat_transport", transactionDate = daysAgo(153), description = "July travel & bills", counterparty = "Pathao", paymentMethod = "Cash", status = "Cleared", tags = "travel"),
      )

      for (tx in txs) {
        addTx(tx, destAccCurId = if (tx.destinationAccountId == "${DEMO_PREFIX}acc_bkash") "curr_bdt" else null)
      }
      db.transactionDao().insertLedgerEntries(ledgerToInsert)

      // Split lines for demo_tx_split (3200 + 800 + 500 = 4500)
      db.transactionDao().deleteSplitsForTransaction("${DEMO_PREFIX}tx_split")
      db.transactionDao().insertSplits(
        listOf(
          TransactionSplitEntity(id = "${DEMO_PREFIX}sp_1", transactionId = "${DEMO_PREFIX}tx_split", categoryId = "cat_food", subcategoryId = "sub_groceries", amountMinor = 3200_00L, note = "Rice, oil, veggies"),
          TransactionSplitEntity(id = "${DEMO_PREFIX}sp_2", transactionId = "${DEMO_PREFIX}tx_split", categoryId = "cat_health", subcategoryId = "sub_medicine", amountMinor = 800_00L, note = "First-aid supplies"),
          TransactionSplitEntity(id = "${DEMO_PREFIX}sp_3", transactionId = "${DEMO_PREFIX}tx_split", categoryId = "cat_shopping", subcategoryId = "sub_clothes", amountMinor = 500_00L, note = "Socks & towel"),
        )
      )

      // 6. Budgets (single, multi-category, rollover, over-threshold)
      val bFood = BudgetEntity(id = "${DEMO_PREFIX}bud_food", name = "Food & Dining", limitMinor = 15000_00L, currencyId = "curr_bdt", period = "MONTHLY", categoryId = "cat_food", warningThreshold = 75, rolloverEnabled = true, rolloverCarryMinor = 1500_00L)
      val bBills = BudgetEntity(id = "${DEMO_PREFIX}bud_bills", name = "Bills & Utilities", limitMinor = 20000_00L, currencyId = "curr_bdt", period = "MONTHLY", warningThreshold = 80)
      val bShop = BudgetEntity(id = "${DEMO_PREFIX}bud_shop", name = "Shopping & Gadgets", limitMinor = 6000_00L, currencyId = "curr_bdt", period = "MONTHLY", categoryId = "cat_shopping", warningThreshold = 80)
      db.planningDao().upsertBudgets(listOf(bFood, bBills, bShop))
      db.planningDao().clearCategoriesForBudget(bBills.id)
      db.planningDao().insertBudgetCategory(BudgetCategoryEntity(bBills.id, "cat_housing"))
      db.planningDao().insertBudgetCategory(BudgetCategoryEntity(bBills.id, "cat_utilities"))

      // 7. Savings Goals + Contributions
      val gEmergency = SavingsGoalEntity(id = "${DEMO_PREFIX}goal_emg", name = "Emergency Fund", targetMinor = 200000_00L, currentMinor = 65000_00L, currencyId = "curr_bdt", targetDate = daysAhead(180), description = "6 months reserve", colorHex = 0xFF0D9488)
      val gLaptop = SavingsGoalEntity(id = "${DEMO_PREFIX}goal_lap", name = "New Laptop", targetMinor = 95000_00L, currentMinor = 32000_00L, currencyId = "curr_bdt", targetDate = daysAhead(90), description = "Work upgrade", colorHex = 0xFF2563EB)
      val gVacation = SavingsGoalEntity(id = "${DEMO_PREFIX}goal_vac", name = "Eid Vacation", targetMinor = 30000_00L, currentMinor = 30000_00L, currencyId = "curr_bdt", isCompleted = true, isArchived = true, colorHex = 0xFF16A34A)
      db.planningDao().upsertGoals(listOf(gEmergency, gLaptop, gVacation))
      db.planningDao().upsertContributions(
        listOf(
          SavingsContributionEntity(id = "${DEMO_PREFIX}sc_1", goalId = gEmergency.id, signedAmountMinor = 40000_00L, note = "Initial deposit", contributedAt = daysAgo(45)),
          SavingsContributionEntity(id = "${DEMO_PREFIX}sc_2", goalId = gEmergency.id, signedAmountMinor = 25000_00L, note = "Bonus allocation", contributedAt = daysAgo(12)),
          SavingsContributionEntity(id = "${DEMO_PREFIX}sc_3", goalId = gLaptop.id, signedAmountMinor = 32000_00L, note = "Freelance project", contributedAt = daysAgo(7)),
        )
      )

      // 8. Debts & Receivables (active, overdue, settled)
      val dRafiq = DebtEntity(id = "${DEMO_PREFIX}debt_rafiq", debtType = "PAYABLE", counterpartyName = "Rafiq Ahmed", principalMinor = 20000_00L, paidMinor = 5000_00L, currencyId = "curr_bdt", interestRateText = "0%", dueDate = daysAhead(10), installmentCount = 4, installmentIntervalDays = 30, notes = "Personal loan", reminderEnabled = true)
      val dTanvir = DebtEntity(id = "${DEMO_PREFIX}debt_tanvir", debtType = "RECEIVABLE", counterpartyName = "Tanvir Hasan", principalMinor = 8000_00L, paidMinor = 2000_00L, currencyId = "curr_bdt", dueDate = daysAgo(3), notes = "Shared trip expense", reminderEnabled = true)
      val dOld = DebtEntity(id = "${DEMO_PREFIX}debt_emi", debtType = "PAYABLE", counterpartyName = "Gadget Store EMI", principalMinor = 15000_00L, paidMinor = 15000_00L, currencyId = "curr_bdt", isSettled = true, notes = "Completed EMI")
      db.planningDao().upsertDebts(listOf(dRafiq, dTanvir, dOld))
      db.planningDao().upsertDebtPayments(
        listOf(
          DebtPaymentEntity(id = "${DEMO_PREFIX}dp_1", debtId = dRafiq.id, principalAmountMinor = 5000_00L, accountId = "${DEMO_PREFIX}acc_bank", note = "1st installment", paidAt = daysAgo(18)),
          DebtPaymentEntity(id = "${DEMO_PREFIX}dp_2", debtId = dTanvir.id, principalAmountMinor = 2000_00L, accountId = "${DEMO_PREFIX}acc_bkash", note = "Partial repayment", paidAt = daysAgo(9)),
        )
      )

      // 9. Recurring Rules (active, overdue, paused) + Occurrence
      val rRent = RecurringRuleEntity(id = "${DEMO_PREFIX}rec_rent", title = "House Rent", transactionType = "EXPENSE", amountMinor = 12000_00L, currencyId = "curr_bdt", accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_housing", subcategoryId = "sub_rent", recurrenceType = "MONTHLY", startDate = daysAgo(90), nextDueDate = daysAhead(5), isActive = true)
      val rNet = RecurringRuleEntity(id = "${DEMO_PREFIX}rec_net", title = "Internet Bill", transactionType = "EXPENSE", amountMinor = 1000_00L, currencyId = "curr_bdt", accountId = "${DEMO_PREFIX}acc_bkash", categoryId = "cat_utilities", subcategoryId = "sub_internet", recurrenceType = "MONTHLY", startDate = daysAgo(60), nextDueDate = daysAgo(2), isActive = true, notes = "Amber IT broadband")
      val rSal = RecurringRuleEntity(id = "${DEMO_PREFIX}rec_sal", title = "Monthly Salary", transactionType = "INCOME", amountMinor = 45000_00L, currencyId = "curr_bdt", accountId = "${DEMO_PREFIX}acc_bank", categoryId = "cat_salary", subcategoryId = "sub_monthly_sal", recurrenceType = "MONTHLY", startDate = daysAgo(120), nextDueDate = daysAhead(24), isActive = false, notes = "Paused example")
      db.planningDao().upsertRecurringRules(listOf(rRent, rNet, rSal))
      db.planningDao().insertOccurrence(
        RecurringOccurrenceEntity(
          id = "${DEMO_PREFIX}ro_1",
          ruleId = rRent.id,
          occurrenceKey = DateUtils.occurrenceKey(rRent.id, daysAgo(10)),
          scheduledDate = daysAgo(10),
          status = "POSTED",
          transactionId = "${DEMO_PREFIX}tx_09",
        )
      )

      // 10. Financial Calendar Events
      db.planningDao().upsertFinancialEvents(
        listOf(
          FinancialEventEntity(id = "${DEMO_PREFIX}ev_1", title = "Tax Return Deadline", eventType = "TAX", eventDate = daysAhead(14), notes = "Prepare yearly statements"),
          FinancialEventEntity(id = "${DEMO_PREFIX}ev_2", title = "Bike Insurance Renewal", eventType = "BILL", eventDate = daysAhead(7), amountMinor = 3500_00L, notes = "Annual renewal"),
          FinancialEventEntity(id = "${DEMO_PREFIX}ev_3", title = "Expected Project Bonus", eventType = "MILESTONE", eventDate = daysAhead(20), amountMinor = 15000_00L),
        )
      )

      db.auditDao().insertLog(
        AuditLogEntity(
          id = "${DEMO_PREFIX}audit_seed",
          action = "DEMO_SEED",
          entityType = "SYSTEM",
          entityId = "demo",
          summary = "Loaded comprehensive demo dataset (${accounts.size} accounts, ${txs.size} transactions)",
        )
      )
    }
  }

  suspend fun clearDemoData(db: ExpenseDatabase) {
    db.withTransaction {
      val demoTxIds = db.transactionDao().getAll().filter { it.id.startsWith(DEMO_PREFIX) }.map { it.id }
      demoTxIds.forEach { db.transactionDao().hardDelete(it) }
      db.accountDao().getAll().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { acc ->
        if (db.accountDao().countTransactionsForAccount(acc.id) == 0) {
          db.accountDao().deleteById(acc.id)
        } else {
          db.accountDao().setActive(acc.id, false)
        }
      }
      db.transactionDao().getAllLookupItems().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.transactionDao().deleteLookupItemById(it.id) }
      db.transactionDao().getAllTags().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.transactionDao().deleteTagById(it.id) }
      db.planningDao().getAllBudgets().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.planningDao().deleteBudget(it.id) }
      db.planningDao().getAllGoals().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.planningDao().deleteGoal(it.id) }
      db.planningDao().getAllDebts().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.planningDao().deleteDebt(it.id) }
      db.planningDao().getAllRecurringRules().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.planningDao().deleteRecurringRule(it.id) }
      db.planningDao().getAllFinancialEvents().filter { it.id.startsWith(DEMO_PREFIX) }.forEach { db.planningDao().deleteFinancialEvent(it.id) }
      db.auditDao().insertLog(AuditLogEntity(action = "DEMO_CLEAR", entityType = "SYSTEM", entityId = "demo", summary = "Removed demo dataset records"))
    }
  }
}

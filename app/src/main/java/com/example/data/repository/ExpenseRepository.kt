package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.*
import com.example.domain.model.EntryType
import com.example.domain.model.RecurrenceType
import com.example.domain.model.TransactionType
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import kotlinx.coroutines.flow.Flow

class ExpenseRepository(val db: ExpenseDatabase) {

  val settingsFlow: Flow<AppSettingsEntity?> = db.settingsDao().observeSettings()
  val currenciesFlow: Flow<List<CurrencyEntity>> = db.currencyDao().observeAll()
  val ratesFlow: Flow<List<CurrencyRateEntity>> = db.currencyDao().observeRates()
  val accountsFlow: Flow<List<AccountEntity>> = db.accountDao().observeAll()
  val categoriesFlow: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
  val transactionsFlow: Flow<List<TransactionEntity>> = db.transactionDao().observeActive()
  val deletedTransactionsFlow: Flow<List<TransactionEntity>> = db.transactionDao().observeDeleted()
  val ledgerFlow: Flow<List<LedgerEntryEntity>> = db.transactionDao().observeAllLedger()
  val attachmentsFlow: Flow<List<TransactionAttachmentEntity>> = db.transactionDao().observeAttachments()
  val tagsFlow: Flow<List<TagEntity>> = db.transactionDao().observeTags()
  val splitsFlow: Flow<List<TransactionSplitEntity>> = db.transactionDao().observeAllSplits()
  val lookupItemsFlow: Flow<List<LookupItemEntity>> = db.transactionDao().observeLookupItems()
  val budgetsFlow: Flow<List<BudgetEntity>> = db.planningDao().observeBudgets()
  val budgetCategoriesFlow: Flow<List<BudgetCategoryEntity>> = db.planningDao().observeBudgetCategories()
  val goalsFlow: Flow<List<SavingsGoalEntity>> = db.planningDao().observeGoals()
  val contributionsFlow: Flow<List<SavingsContributionEntity>> = db.planningDao().observeContributions()
  val debtsFlow: Flow<List<DebtEntity>> = db.planningDao().observeDebts()
  val debtPaymentsFlow: Flow<List<DebtPaymentEntity>> = db.planningDao().observeDebtPayments()
  val recurringRulesFlow: Flow<List<RecurringRuleEntity>> = db.planningDao().observeRecurringRules()
  val recurringOccurrencesFlow: Flow<List<RecurringOccurrenceEntity>> = db.planningDao().observeOccurrences()
  val financialEventsFlow: Flow<List<FinancialEventEntity>> = db.planningDao().observeFinancialEvents()
  val remindersFlow: Flow<List<ReminderEntity>> = db.planningDao().observeReminders()
  val auditLogsFlow: Flow<List<AuditLogEntity>> = db.auditDao().observeAuditLogs()
  val backupHistoryFlow: Flow<List<BackupHistoryEntity>> = db.auditDao().observeBackupHistory()

  suspend fun ensureSeeded() {
    db.withTransaction {
      if (db.currencyDao().getAll().isEmpty()) {
        db.currencyDao().upsertAll(DefaultSeeder.defaultCurrencies)
      }
      if (db.categoryDao().getAll().isEmpty()) {
        db.categoryDao().upsertAll(DefaultSeeder.defaultCategories)
      }
      if (db.settingsDao().getSettings() == null) {
        db.settingsDao().upsert(AppSettingsEntity())
      }
      if (db.transactionDao().getAllLookupItems().isEmpty()) {
        db.transactionDao().insertLookupItems(DefaultSeeder.defaultLookupItems)
      }
    }
    pruneAuditLogs()
  }

  suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
    db.withTransaction {
      val current = db.settingsDao().getSettings() ?: AppSettingsEntity()
      db.settingsDao().upsert(transform(current).copy(updatedAt = System.currentTimeMillis()))
    }
  }

  suspend fun completeOnboarding(
    language: String,
    useBengaliDigits: Boolean,
    themeMode: String,
    baseCurrencyId: String,
    initialAccountName: String?,
    initialAccountType: String,
    initialBalanceMinor: Long,
  ) {
    db.withTransaction {
      db.currencyDao().setBaseCurrency(baseCurrencyId)
      val settings = db.settingsDao().getSettings() ?: AppSettingsEntity()
      db.settingsDao().upsert(
        settings.copy(
          onboardingDone = true,
          language = language,
          useBengaliDigits = useBengaliDigits,
          themeMode = themeMode,
          baseCurrencyId = baseCurrencyId,
          updatedAt = System.currentTimeMillis(),
        )
      )
      if (!initialAccountName.isNullOrBlank() && db.accountDao().getAll().isEmpty()) {
        val acc = AccountEntity(
          name = initialAccountName.trim(),
          accountType = initialAccountType,
          currencyId = baseCurrencyId,
          openingBalanceMinor = initialBalanceMinor,
          colorHex = 0xFF2563EB,
        )
        db.accountDao().upsert(acc)
        logAudit("CREATE", "ACCOUNT", acc.id, "Created initial account: ${acc.name}")
      }
    }
  }

  // ---- Currency ----
  suspend fun saveCurrency(currency: CurrencyEntity, makeBase: Boolean = false) {
    db.withTransaction {
      val prevSettings = db.settingsDao().getSettings() ?: AppSettingsEntity()
      val oldBaseId = prevSettings.baseCurrencyId
      db.currencyDao().upsert(currency)
      if (makeBase) {
        db.currencyDao().setBaseCurrency(currency.id)
        db.settingsDao().upsert(prevSettings.copy(baseCurrencyId = currency.id, updatedAt = System.currentTimeMillis()))
        if (oldBaseId != currency.id) {
          val allCurrencies = db.currencyDao().getAll().associateBy { it.id } + (currency.id to currency)
          val allRates = db.currencyDao().getAllRates()
          val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
          val updatedTxs = txs.mapNotNull { tx ->
            val srcCur = allCurrencies[tx.currencyId]
            val resolvedRate = when {
              tx.currencyId == currency.id -> "1"
              else -> AnalyticsCalculator.resolveRate(tx.currencyId, currency.id, allRates, oldBaseId)
                ?: run {
                  val txRateToOld = MoneyMath.parsePositiveRate(tx.exchangeRate)
                  val oldToNew = AnalyticsCalculator.resolveRate(oldBaseId, currency.id, allRates, currency.id)
                    ?.let { MoneyMath.parsePositiveRate(it) }
                  if (tx.currencyId != oldBaseId && txRateToOld != null && oldToNew != null) {
                    txRateToOld.multiply(oldToNew).setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
                  } else null
                }
            }
            val newBaseAmt = when {
              tx.currencyId == currency.id -> tx.amountMinor
              resolvedRate != null && srcCur != null -> MoneyMath.convertMinorUnits(tx.amountMinor, srcCur.decimalPlaces, currency.decimalPlaces, resolvedRate)
              else -> {
                val oldToNew = AnalyticsCalculator.resolveRate(oldBaseId, currency.id, allRates, currency.id)
                val oldBaseCur = allCurrencies[oldBaseId]
                if (oldToNew != null && oldBaseCur != null) {
                  MoneyMath.convertMinorUnits(tx.baseAmountMinor, oldBaseCur.decimalPlaces, currency.decimalPlaces, oldToNew)
                } else tx.baseAmountMinor
              }
            }
            val finalRate = resolvedRate ?: tx.exchangeRate
            if (newBaseAmt != tx.baseAmountMinor || finalRate != tx.exchangeRate) {
              tx.copy(exchangeRate = finalRate, baseAmountMinor = newBaseAmt)
            } else null
          }
          if (updatedTxs.isNotEmpty()) {
            db.transactionDao().upsertAll(updatedTxs)
          }
        }
      }
      logAudit("UPSERT", "CURRENCY", currency.id, "Saved currency ${currency.code} (${currency.symbol})")
    }
  }

  suspend fun addExchangeRate(fromId: String, toId: String, rate: String, note: String? = null) {
    db.withTransaction {
      val entry = CurrencyRateEntity(fromCurrencyId = fromId, toCurrencyId = toId, rate = rate, note = note)
      db.currencyDao().upsertRate(entry)
      logAudit("RATE_UPDATE", "CURRENCY", fromId, "Rate $fromId → $toId = $rate")
    }
  }

  suspend fun getRateToBase(fromCurrencyId: String, baseCurrencyId: String): String {
    if (fromCurrencyId == baseCurrencyId) return "1"
    val rates = db.currencyDao().getAllRates()
    return AnalyticsCalculator.resolveRate(fromCurrencyId, baseCurrencyId, rates, baseCurrencyId) ?: "1"
  }

  // ---- Accounts ----
  suspend fun saveAccount(account: AccountEntity): Result<Unit> {
    return db.withTransaction {
      val existing = db.accountDao().getById(account.id)
      if (existing != null && existing.currencyId != account.currencyId) {
        val txCount = db.accountDao().countTransactionsForAccount(account.id)
        if (txCount > 0) {
          return@withTransaction Result.failure(
            IllegalStateException("Cannot change currency on an account that already has transactions.")
          )
        }
      }
      val toSave = if (existing == null) {
        val nextFrontOrder = (db.accountDao().getMinActiveSortOrder() ?: 1) - 1
        account.copy(sortOrder = nextFrontOrder, updatedAt = System.currentTimeMillis())
      } else {
        account.copy(sortOrder = existing.sortOrder, updatedAt = System.currentTimeMillis())
      }
      db.accountDao().upsert(toSave)
      logAudit("UPSERT", "ACCOUNT", account.id, "Saved account ${account.name}")
      Result.success(Unit)
    }
  }

  suspend fun setDefaultAccount(accountId: String?): Result<Unit> {
    return db.withTransaction {
      if (accountId != null) {
        val acc = db.accountDao().getById(accountId)
        if (acc == null || !acc.isActive) {
          return@withTransaction Result.failure(IllegalArgumentException("Active account not found"))
        }
      }
      val cur = db.settingsDao().getSettings() ?: AppSettingsEntity()
      db.settingsDao().upsert(cur.copy(defaultAccountId = accountId, updatedAt = System.currentTimeMillis()))
      logAudit("DEFAULT", "ACCOUNT", accountId ?: "NONE", "Updated default account")
      Result.success(Unit)
    }
  }

  suspend fun reorderAccounts(orderedActiveIds: List<String>) {
    db.withTransaction {
      val now = System.currentTimeMillis()
      orderedActiveIds.forEachIndexed { idx, id ->
        db.accountDao().updateSortOrder(id, idx, now)
      }
      logAudit("REORDER", "ACCOUNT", "LIST", "Reordered ${orderedActiveIds.size} accounts")
    }
  }

  suspend fun archiveOrDeleteAccount(accountId: String): Result<String> {
    return db.withTransaction {
      val count = db.accountDao().countTransactionsForAccount(accountId)
      val acc = db.accountDao().getById(accountId) ?: return@withTransaction Result.failure(IllegalArgumentException("Account not found"))
      val curSettings = db.settingsDao().getSettings()
      if (curSettings?.defaultAccountId == accountId) {
        db.settingsDao().upsert(curSettings.copy(defaultAccountId = null, updatedAt = System.currentTimeMillis()))
      }
      if (count > 0) {
        db.accountDao().setActive(accountId, false)
        logAudit("ARCHIVE", "ACCOUNT", accountId, "Archived account with $count transactions")
        Result.success("ARCHIVED")
      } else {
        db.accountDao().deleteById(accountId)
        logAudit("DELETE", "ACCOUNT", accountId, "Deleted empty account ${acc.name}")
        Result.success("DELETED")
      }
    }
  }

  suspend fun restoreAccount(accountId: String) {
    db.withTransaction {
      db.accountDao().setActive(accountId, true)
      logAudit("RESTORE", "ACCOUNT", accountId, "Restored archived account")
    }
  }

  suspend fun reconcileAccountBalance(accountId: String, targetBalanceMinor: Long, note: String): Result<Unit> {
    return db.withTransaction {
      val acc = db.accountDao().getById(accountId) ?: return@withTransaction Result.failure(IllegalArgumentException("Account not found"))
      val ledger = db.transactionDao().getAllLedger()
      val currentBalance = AnalyticsCalculator.computeAccountBalance(acc, ledger)
      val delta = targetBalanceMinor - currentBalance
      if (delta == 0L) return@withTransaction Result.success(Unit)
      val settings = db.settingsDao().getSettings() ?: AppSettingsEntity()
      val cur = db.currencyDao().getById(acc.currencyId)
      val baseCur = db.currencyDao().getById(settings.baseCurrencyId)
      val rate = getRateToBase(acc.currencyId, settings.baseCurrencyId)
      val absDelta = kotlin.math.abs(delta)
      val baseDelta = if (cur != null && baseCur != null) {
        MoneyMath.convertMinorUnits(absDelta, cur.decimalPlaces, baseCur.decimalPlaces, rate)
      } else absDelta

      val tx = TransactionEntity(
        transactionType = TransactionType.ADJUSTMENT.name,
        amountMinor = absDelta,
        currencyId = acc.currencyId,
        exchangeRate = rate,
        baseAmountMinor = baseDelta,
        accountId = accountId,
        transactionDate = System.currentTimeMillis(),
        description = if (note.isBlank()) "Balance Reconciliation" else note.trim(),
        notes = "Adjusted from $currentBalance to $targetBalanceMinor minor units",
      )
      db.transactionDao().upsert(tx)
      db.transactionDao().insertLedgerEntries(
        listOf(
          LedgerEntryEntity(
            transactionId = tx.id,
            accountId = accountId,
            signedAmountMinor = delta,
            currencyId = acc.currencyId,
            entryType = if (delta >= 0) EntryType.CREDIT.name else EntryType.DEBIT.name,
            memo = tx.description,
          )
        )
      )
      logAudit("RECONCILE", "ACCOUNT", accountId, "Adjusted ${acc.name} by delta=$delta")
      Result.success(Unit)
    }
  }

  // ---- Categories (2-Level Hierarchy) ----
  suspend fun saveCategory(category: CategoryEntity): Result<Unit> {
    return db.withTransaction {
      val all = db.categoryDao().getAll().associateBy { it.id }
      val err = AnalyticsCalculator.validateCategoryHierarchy(category.id, category.parentId, category.type, all)
      if (err != null) return@withTransaction Result.failure(IllegalArgumentException(err))
      db.categoryDao().upsert(category.copy(updatedAt = System.currentTimeMillis()))
      logAudit("UPSERT", "CATEGORY", category.id, "Saved category ${category.name} (${category.type})")
      Result.success(Unit)
    }
  }

  suspend fun archiveCategory(categoryId: String, active: Boolean) {
    db.withTransaction {
      db.categoryDao().setActive(categoryId, active)
      logAudit(if (active) "RESTORE" else "ARCHIVE", "CATEGORY", categoryId, "Category active=$active")
    }
  }

  suspend fun deleteOrReassignCategory(categoryId: String, reassignToId: String?): Result<String> {
    return db.withTransaction {
      val cat = db.categoryDao().getById(categoryId) ?: return@withTransaction Result.failure(IllegalArgumentException("Category not found"))
      if (db.categoryDao().countChildren(categoryId) > 0) {
        db.categoryDao().setActive(categoryId, false)
        return@withTransaction Result.success("ARCHIVED_HAS_CHILDREN")
      }
      val usage = db.categoryDao().countTransactionsUsingCategory(categoryId)
      if (usage > 0) {
        if (reassignToId != null && reassignToId != categoryId) {
          if (cat.parentId == null) {
            db.categoryDao().reassignParentCategory(categoryId, reassignToId)
          } else {
            db.categoryDao().reassignSubcategory(categoryId, reassignToId)
          }
          db.categoryDao().deleteById(categoryId)
          logAudit("REASSIGN_DELETE", "CATEGORY", categoryId, "Reassigned $usage txs to $reassignToId and deleted")
          return@withTransaction Result.success("REASSIGNED_AND_DELETED")
        } else {
          db.categoryDao().setActive(categoryId, false)
          logAudit("ARCHIVE", "CATEGORY", categoryId, "Archived category used by $usage transactions")
          return@withTransaction Result.success("ARCHIVED")
        }
      }
      db.categoryDao().deleteById(categoryId)
      logAudit("DELETE", "CATEGORY", categoryId, "Deleted unused category ${cat.name}")
      Result.success("DELETED")
    }
  }

  // ---- Atomic Financial Posting Engine ----
  suspend fun saveTransaction(
    id: String? = null,
    type: TransactionType,
    amountMinor: Long,
    accountId: String,
    destinationAccountId: String? = null,
    destinationAmountMinor: Long? = null,
    feeMinor: Long = 0L,
    categoryId: String? = null,
    subcategoryId: String? = null,
    dateMillis: Long,
    description: String,
    notes: String = "",
    paymentMethod: String = "",
    reference: String = "",
    tags: String = "",
    counterparty: String = "",
    status: String = "Cleared",
    taxMinor: Long = 0L,
    quantity: String = "1",
    unit: String = "PCS",
    splits: List<TransactionSplitEntity> = emptyList(),
    relatedTransactionId: String? = null,
    attachmentPath: String? = null,
    attachmentMerchant: String = "",
    overrideRate: String? = null,
    attachmentPaths: List<String> = emptyList(),
    syncAttachments: Boolean = false,
  ): Result<TransactionEntity> {
    if (amountMinor <= 0L) return Result.failure(IllegalArgumentException("Amount must be greater than zero."))
    if (type == TransactionType.TRANSFER && (destinationAccountId.isNullOrBlank() || destinationAccountId == accountId)) {
      return Result.failure(IllegalArgumentException("Select a different destination account for transfers."))
    }

    val removedAttachmentPaths = mutableListOf<String>()
    val result = db.withTransaction {
      val sourceAccount = db.accountDao().getById(accountId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Account not found."))
      val settings = db.settingsDao().getSettings() ?: AppSettingsEntity()
      val baseCur = db.currencyDao().getById(settings.baseCurrencyId)
      val srcCur = db.currencyDao().getById(sourceAccount.currencyId)

      // Validate category type compatibility if provided
      if (categoryId != null && (type == TransactionType.INCOME || type == TransactionType.EXPENSE)) {
        val cat = db.categoryDao().getById(categoryId)
        if (cat == null || cat.type != type.name) {
          return@withTransaction Result.failure(IllegalArgumentException("Category does not match transaction type."))
        }
        if (subcategoryId != null) {
          val sub = db.categoryDao().getById(subcategoryId)
          if (sub == null || sub.parentId != categoryId) {
            return@withTransaction Result.failure(IllegalArgumentException("Subcategory does not belong to selected parent."))
          }
        }
      }

      val rate = overrideRate?.takeIf { it.isNotBlank() } ?: getRateToBase(sourceAccount.currencyId, settings.baseCurrencyId)
      val baseAmountMinor = if (srcCur != null && baseCur != null && srcCur.id != baseCur.id) {
        MoneyMath.convertMinorUnits(amountMinor, srcCur.decimalPlaces, baseCur.decimalPlaces, rate)
      } else {
        amountMinor
      }

      val txId = id ?: newId()
      val transferDestId = if (type == TransactionType.TRANSFER) {
        destinationAccountId?.takeIf { it.isNotBlank() }
          ?: return@withTransaction Result.failure(IllegalArgumentException("Select a different destination account for transfers."))
      } else null
      val destAccForRate = transferDestId?.let { db.accountDao().getById(it) }
      val destAmt = if (type == TransactionType.TRANSFER) {
        destinationAmountMinor ?: if (destAccForRate != null && destAccForRate.currencyId != sourceAccount.currencyId) {
          val destCur = db.currencyDao().getById(destAccForRate.currencyId)
          val xferRate = getRateToBase(sourceAccount.currencyId, destAccForRate.currencyId)
          if (srcCur != null && destCur != null) {
            MoneyMath.convertMinorUnits(amountMinor, srcCur.decimalPlaces, destCur.decimalPlaces, xferRate)
          } else amountMinor
        } else {
          amountMinor
        }
      } else null

      val tx = TransactionEntity(
        id = txId,
        transactionType = type.name,
        amountMinor = amountMinor,
        currencyId = sourceAccount.currencyId,
        exchangeRate = rate,
        baseAmountMinor = baseAmountMinor,
        accountId = accountId,
        destinationAccountId = if (type == TransactionType.TRANSFER) destinationAccountId else null,
        destinationAmountMinor = destAmt,
        feeMinor = if (type == TransactionType.TRANSFER) feeMinor.coerceAtLeast(0L) else 0L,
        categoryId = categoryId,
        subcategoryId = subcategoryId,
        transactionDate = dateMillis,
        description = description.trim(),
        notes = notes.trim(),
        paymentMethod = paymentMethod.trim(),
        reference = reference.trim(),
        tags = tags.trim(),
        counterparty = counterparty.trim(),
        status = status.trim().ifEmpty { "Cleared" },
        taxMinor = taxMinor.coerceAtLeast(0L),
        quantity = quantity.trim().ifEmpty { "1" },
        unit = unit.trim().ifEmpty { "PCS" },
        relatedTransactionId = relatedTransactionId,
        updatedAt = System.currentTimeMillis(),
      )

      db.transactionDao().upsert(tx)
      db.transactionDao().deleteSplitsForTransaction(txId)
      if (splits.isNotEmpty()) {
        db.transactionDao().insertSplits(splits.map { it.copy(transactionId = txId) })
      }
      db.transactionDao().deleteLedgerForTransaction(txId)

      val entries = mutableListOf<LedgerEntryEntity>()
      when (type) {
        TransactionType.INCOME, TransactionType.REFUND -> {
          entries.add(LedgerEntryEntity(transactionId = txId, accountId = accountId, signedAmountMinor = amountMinor, currencyId = sourceAccount.currencyId, entryType = EntryType.CREDIT.name, memo = tx.description))
        }
        TransactionType.EXPENSE -> {
          entries.add(LedgerEntryEntity(transactionId = txId, accountId = accountId, signedAmountMinor = -amountMinor, currencyId = sourceAccount.currencyId, entryType = EntryType.DEBIT.name, memo = tx.description))
        }
        TransactionType.TRANSFER -> {
          val destAcc = transferDestId?.let { db.accountDao().getById(it) }
            ?: return@withTransaction Result.failure(IllegalArgumentException("Destination account not found."))
          val resolvedDestAmt = destAmt ?: amountMinor
          entries.add(LedgerEntryEntity(transactionId = txId, accountId = accountId, signedAmountMinor = -amountMinor, currencyId = sourceAccount.currencyId, entryType = EntryType.DEBIT.name, memo = "Transfer out"))
          if (feeMinor > 0L) {
            entries.add(LedgerEntryEntity(transactionId = txId, accountId = accountId, signedAmountMinor = -feeMinor, currencyId = sourceAccount.currencyId, entryType = EntryType.DEBIT.name, memo = "Transfer fee"))
          }
          entries.add(LedgerEntryEntity(transactionId = txId, accountId = destAcc.id, signedAmountMinor = resolvedDestAmt, currencyId = destAcc.currencyId, entryType = EntryType.CREDIT.name, memo = "Transfer in"))
        }
        TransactionType.ADJUSTMENT, TransactionType.DEBT_PRINCIPAL -> {
          // Caller should use reconcileAccountBalance or debt methods; default credits account
          entries.add(LedgerEntryEntity(transactionId = txId, accountId = accountId, signedAmountMinor = amountMinor, currencyId = sourceAccount.currencyId, entryType = EntryType.CREDIT.name, memo = tx.description))
        }
      }
      db.transactionDao().insertLedgerEntries(entries)

      val desiredPaths = (attachmentPaths + listOfNotNull(attachmentPath))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
      if (syncAttachments) {
        val existingAtts = db.transactionDao().getAttachmentsForTransaction(txId)
        val existingPaths = existingAtts.map { it.filePath }.toSet()
        existingAtts
          .filter { it.filePath !in desiredPaths }
          .forEach { removedAttachmentPaths.add(it.filePath) }
        if (desiredPaths.isEmpty()) {
          db.transactionDao().deleteAllAttachmentsForTransaction(txId)
        } else {
          db.transactionDao().deleteAttachmentsNotIn(txId, desiredPaths)
        }
        desiredPaths
          .filter { it !in existingPaths }
          .forEach { path ->
            db.transactionDao().upsertAttachment(
              TransactionAttachmentEntity(
                transactionId = txId,
                filePath = path,
                merchantName = attachmentMerchant.ifBlank { description.trim() },
                receiptTotalMinor = amountMinor,
              )
            )
          }
      } else if (desiredPaths.isNotEmpty()) {
        val existingPaths = db.transactionDao().getAttachmentsForTransaction(txId).map { it.filePath }.toSet()
        desiredPaths
          .filter { it !in existingPaths }
          .forEach { path ->
            db.transactionDao().upsertAttachment(
              TransactionAttachmentEntity(
                transactionId = txId,
                filePath = path,
                merchantName = attachmentMerchant.ifBlank { description.trim() },
                receiptTotalMinor = amountMinor,
              )
            )
          }
      }

      // Sync normalized tag junction table
      db.transactionDao().clearTagsForTransaction(txId)
      tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { tagName ->
        val existing = db.transactionDao().getTagByName(tagName)
        val tagId = if (existing != null) {
          existing.id
        } else {
          val newTag = TagEntity(name = tagName)
          db.transactionDao().insertTag(newTag)
          db.transactionDao().getTagByName(tagName)?.id ?: newTag.id
        }
        db.transactionDao().insertTransactionTag(TransactionTagEntity(txId, tagId))
      }

      // Auto-remember newly typed Payee/Payer or Payment Method
      val cleanParty = counterparty.trim()
      if (cleanParty.isNotEmpty() && (type == TransactionType.EXPENSE || type == TransactionType.INCOME)) {
        val partyType = if (type == TransactionType.INCOME) "PAYER" else "PAYEE"
        db.transactionDao().insertLookupItems(listOf(LookupItemEntity(type = partyType, name = cleanParty)))
      }
      val cleanPm = paymentMethod.trim()
      if (cleanPm.isNotEmpty()) {
        db.transactionDao().insertLookupItems(listOf(LookupItemEntity(type = "PAYMENT_METHOD", name = cleanPm)))
      }

      logAudit(if (id == null) "CREATE" else "UPDATE", "TRANSACTION", txId, "${type.name} $amountMinor on ${sourceAccount.name}")
      Result.success(tx)
    }
    if (result.isSuccess && removedAttachmentPaths.isNotEmpty()) {
      removedAttachmentPaths.distinct().forEach { path ->
        cleanupOrphanedReceiptFile(path)
      }
    }
    return result
  }

  suspend fun deleteAttachment(attachmentId: String, receiptsDir: java.io.File? = null): Result<Unit> {
    var removedPath: String? = null
    db.withTransaction {
      val att = db.transactionDao().getAttachmentById(attachmentId) ?: return@withTransaction
      removedPath = att.filePath
      db.transactionDao().deleteAttachmentById(attachmentId)
      logAudit("DELETE", "ATTACHMENT", attachmentId, "Removed receipt attachment from tx ${att.transactionId}")
    }
    val path = removedPath
    if (path != null) {
      cleanupOrphanedReceiptFile(path, receiptsDir)
    }
    return Result.success(Unit)
  }

  private suspend fun cleanupOrphanedReceiptFile(filePath: String, receiptsDir: java.io.File? = null) {
    runCatching {
      val stillReferenced = db.transactionDao().countAttachmentsByFilePath(filePath) > 0
      if (stillReferenced) return
      val file = java.io.File(filePath)
      if (!file.exists()) return
      if (receiptsDir != null) {
        val rootCanonical = receiptsDir.canonicalPath + java.io.File.separator
        if (!file.canonicalPath.startsWith(rootCanonical)) return
      } else if (file.parentFile?.name != "receipts") {
        return
      }
      file.delete()
    }
  }

  /**
   * Reverses a posted transaction using compensating opposite ledger entries while preserving original history.
   */
  suspend fun reverseTransaction(transactionId: String): Result<Unit> {
    return db.withTransaction {
      val orig = db.transactionDao().getById(transactionId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Transaction not found."))
      if (orig.isReversed) return@withTransaction Result.failure(IllegalStateException("Transaction is already reversed."))
      val origEntries = db.transactionDao().getLedgerForTransaction(transactionId)
      val revTxId = newId()
      val revTx = orig.copy(
        id = revTxId,
        transactionType = TransactionType.ADJUSTMENT.name,
        description = "Reversal: ${orig.description.ifBlank { orig.transactionType }}",
        relatedTransactionId = orig.id,
        isReversed = false,
        transactionDate = System.currentTimeMillis(),
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
      )
      db.transactionDao().upsert(revTx)
      val compensating = origEntries.map { e ->
        LedgerEntryEntity(
          transactionId = revTxId,
          accountId = e.accountId,
          signedAmountMinor = -e.signedAmountMinor,
          currencyId = e.currencyId,
          entryType = if (e.signedAmountMinor >= 0) EntryType.DEBIT.name else EntryType.CREDIT.name,
          memo = "Reversal of ${orig.id.take(8)}",
        )
      }
      db.transactionDao().insertLedgerEntries(compensating)
      db.transactionDao().markReversed(orig.id)
      logAudit("REVERSE", "TRANSACTION", orig.id, "Reversed via compensating tx $revTxId")
      Result.success(Unit)
    }
  }

  suspend fun softDeleteTransaction(transactionId: String) {
    db.withTransaction {
      db.transactionDao().deleteLedgerForTransaction(transactionId)
      db.transactionDao().softDelete(transactionId)
      logAudit("DELETE", "TRANSACTION", transactionId, "Soft-deleted transaction and removed ledger postings")
    }
  }

  suspend fun restoreTransaction(transactionId: String): Result<Unit> {
    return db.withTransaction {
      val tx = db.transactionDao().getById(transactionId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Transaction not found."))
      db.transactionDao().restoreDeleted(transactionId)
      // Rebuild authoritative ledger postings for the restored transaction
      db.transactionDao().deleteLedgerForTransaction(transactionId)
      val type = runCatching { TransactionType.valueOf(tx.transactionType) }.getOrDefault(TransactionType.EXPENSE)
      val entries = mutableListOf<LedgerEntryEntity>()
      when (type) {
        TransactionType.INCOME, TransactionType.REFUND -> entries.add(
          LedgerEntryEntity(transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.CREDIT.name, memo = tx.description)
        )
        TransactionType.EXPENSE -> entries.add(
          LedgerEntryEntity(transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = -tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.DEBIT.name, memo = tx.description)
        )
        TransactionType.TRANSFER -> {
          val destId = tx.destinationAccountId
          entries.add(LedgerEntryEntity(transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = -tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.DEBIT.name, memo = "Transfer out"))
          if (tx.feeMinor > 0L) entries.add(LedgerEntryEntity(transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = -tx.feeMinor, currencyId = tx.currencyId, entryType = EntryType.DEBIT.name, memo = "Transfer fee"))
          if (destId != null) {
            val destCur = db.accountDao().getById(destId)?.currencyId ?: tx.currencyId
            entries.add(LedgerEntryEntity(transactionId = tx.id, accountId = destId, signedAmountMinor = tx.destinationAmountMinor ?: tx.amountMinor, currencyId = destCur, entryType = EntryType.CREDIT.name, memo = "Transfer in"))
          }
        }
        TransactionType.DEBT_PRINCIPAL -> {
          val linkedPayment = db.planningDao().getAllDebtPayments().firstOrNull { it.linkedTransactionId == tx.id }
          val linkedDebt = linkedPayment?.let { db.planningDao().getDebtById(it.debtId) }
          val isPayable = linkedDebt?.debtType == "PAYABLE" || tx.description.startsWith("Debt repayment")
          val signed = if (isPayable) -tx.amountMinor else tx.amountMinor
          entries.add(
            LedgerEntryEntity(
              transactionId = tx.id,
              accountId = tx.accountId,
              signedAmountMinor = signed,
              currencyId = tx.currencyId,
              entryType = if (signed >= 0L) EntryType.CREDIT.name else EntryType.DEBIT.name,
              memo = tx.description.ifBlank { "Debt principal" },
            )
          )
        }
        TransactionType.ADJUSTMENT -> {
          val relId = tx.relatedTransactionId
          val orig = relId?.let { db.transactionDao().getById(it) }
          if (orig != null) {
            val origType = runCatching { TransactionType.valueOf(orig.transactionType) }.getOrDefault(TransactionType.EXPENSE)
            when (origType) {
              TransactionType.INCOME, TransactionType.REFUND -> entries.add(
                LedgerEntryEntity(transactionId = tx.id, accountId = orig.accountId, signedAmountMinor = -orig.amountMinor, currencyId = orig.currencyId, entryType = EntryType.DEBIT.name, memo = "Reversal of ${orig.id.take(8)}")
              )
              TransactionType.EXPENSE -> entries.add(
                LedgerEntryEntity(transactionId = tx.id, accountId = orig.accountId, signedAmountMinor = orig.amountMinor, currencyId = orig.currencyId, entryType = EntryType.CREDIT.name, memo = "Reversal of ${orig.id.take(8)}")
              )
              TransactionType.TRANSFER -> {
                entries.add(LedgerEntryEntity(transactionId = tx.id, accountId = orig.accountId, signedAmountMinor = orig.amountMinor + orig.feeMinor, currencyId = orig.currencyId, entryType = EntryType.CREDIT.name, memo = "Reversal of ${orig.id.take(8)}"))
                orig.destinationAccountId?.let { dId ->
                  val destCur = db.accountDao().getById(dId)?.currencyId ?: orig.currencyId
                  entries.add(LedgerEntryEntity(transactionId = tx.id, accountId = dId, signedAmountMinor = -(orig.destinationAmountMinor ?: orig.amountMinor), currencyId = destCur, entryType = EntryType.DEBIT.name, memo = "Reversal of ${orig.id.take(8)}"))
                }
              }
              else -> entries.add(
                LedgerEntryEntity(transactionId = tx.id, accountId = tx.accountId, signedAmountMinor = tx.amountMinor, currencyId = tx.currencyId, entryType = EntryType.CREDIT.name, memo = tx.description)
              )
            }
          } else {
            val match = Regex("""Adjusted from (-?\d+) to (-?\d+)""").find(tx.notes)
            val isNegative = match?.let {
              val fromBal = it.groupValues[1].toLongOrNull() ?: 0L
              val toBal = it.groupValues[2].toLongOrNull() ?: 0L
              toBal < fromBal
            } ?: false
            val signed = if (isNegative) -tx.amountMinor else tx.amountMinor
            entries.add(
              LedgerEntryEntity(
                transactionId = tx.id,
                accountId = tx.accountId,
                signedAmountMinor = signed,
                currencyId = tx.currencyId,
                entryType = if (signed >= 0L) EntryType.CREDIT.name else EntryType.DEBIT.name,
                memo = tx.description,
              )
            )
          }
        }
      }
      db.transactionDao().insertLedgerEntries(entries)
      logAudit("RESTORE", "TRANSACTION", transactionId, "Restored transaction from trash")
      Result.success(Unit)
    }
  }

  suspend fun permanentlyDeleteTransaction(transactionId: String, receiptsDir: java.io.File? = null) {
    val attachmentPaths = mutableListOf<String>()
    db.withTransaction {
      attachmentPaths.addAll(db.transactionDao().getAttachmentsForTransaction(transactionId).map { it.filePath })
      db.transactionDao().hardDelete(transactionId)
      logAudit("HARD_DELETE", "TRANSACTION", transactionId, "Permanently deleted transaction")
    }
    attachmentPaths.distinct().forEach { path ->
      cleanupOrphanedReceiptFile(path, receiptsDir)
    }
  }

  suspend fun emptyTrash(receiptsDir: java.io.File? = null): Int {
    val attachmentPaths = mutableListOf<String>()
    val deletedIds = db.transactionDao().getAll().filter { it.deletedAt != null }.map { it.id }
    if (deletedIds.isEmpty()) return 0
    db.withTransaction {
      deletedIds.forEach { txId ->
        attachmentPaths.addAll(db.transactionDao().getAttachmentsForTransaction(txId).map { it.filePath })
        db.transactionDao().hardDelete(txId)
      }
      logAudit("EMPTY_TRASH", "TRANSACTION", "TRASH", "Permanently deleted ${deletedIds.size} trashed transactions")
    }
    attachmentPaths.distinct().forEach { path ->
      cleanupOrphanedReceiptFile(path, receiptsDir)
    }
    return deletedIds.size
  }

  // ---- Budgets ----
  suspend fun saveBudget(budget: BudgetEntity, categoryIds: List<String> = emptyList()) {
    db.withTransaction {
      db.planningDao().upsertBudget(budget.copy(updatedAt = System.currentTimeMillis()))
      db.planningDao().clearCategoriesForBudget(budget.id)
      categoryIds.distinct().forEach { catId ->
        db.planningDao().insertBudgetCategory(BudgetCategoryEntity(budget.id, catId))
      }
      logAudit("UPSERT", "BUDGET", budget.id, "Saved budget ${budget.name}")
    }
  }

  suspend fun deleteBudget(budgetId: String) {
    db.withTransaction {
      db.planningDao().deleteBudget(budgetId)
      logAudit("DELETE", "BUDGET", budgetId, "Deleted budget")
    }
  }

  // ---- Financial Events ----
  suspend fun saveFinancialEvent(event: FinancialEventEntity) {
    db.withTransaction {
      db.planningDao().upsertFinancialEvent(event)
      logAudit("UPSERT", "EVENT", event.id, "Saved financial event ${event.title}")
    }
  }

  suspend fun deleteFinancialEvent(eventId: String) {
    db.withTransaction {
      db.planningDao().deleteFinancialEvent(eventId)
      logAudit("DELETE", "EVENT", eventId, "Deleted financial event")
    }
  }

  suspend fun getOutboxCount(): Int = db.auditDao().countOutbox()

  // ---- Lookup Items & Tags ----
  suspend fun saveLookupItem(item: LookupItemEntity) {
    db.withTransaction {
      db.transactionDao().upsertLookupItem(item.copy(name = item.name.trim()))
      logAudit("UPSERT", "LOOKUP", item.id, "${item.type}: ${item.name}")
    }
  }

  suspend fun deleteLookupItem(id: String) {
    db.withTransaction {
      db.transactionDao().deleteLookupItemById(id)
      logAudit("DELETE", "LOOKUP", id, "Deleted lookup item")
    }
  }

  suspend fun saveTag(name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    db.withTransaction {
      db.transactionDao().insertTag(TagEntity(name = clean))
      logAudit("UPSERT", "TAG", clean, "Saved tag $clean")
    }
  }

  suspend fun deleteTag(id: String) {
    db.withTransaction {
      db.transactionDao().deleteTagById(id)
      logAudit("DELETE", "TAG", id, "Deleted tag")
    }
  }

  // ---- Savings Goals ----
  suspend fun saveGoal(goal: SavingsGoalEntity) {
    db.withTransaction {
      db.planningDao().upsertGoal(goal.copy(updatedAt = System.currentTimeMillis()))
      logAudit("UPSERT", "SAVINGS_GOAL", goal.id, "Saved goal ${goal.name}")
    }
  }

  suspend fun deleteGoal(goalId: String) {
    db.withTransaction {
      db.planningDao().deleteGoal(goalId)
      logAudit("DELETE", "SAVINGS_GOAL", goalId, "Deleted savings goal")
    }
  }

  /**
   * Savings contribution/withdrawal is an allocation, NOT new income.
   * Optionally records an account transfer if source/destination accounts are specified.
   */
  suspend fun recordSavingsContribution(
    goalId: String,
    amountMinor: Long,
    isWithdrawal: Boolean,
    note: String,
  ): Result<Unit> {
    if (amountMinor <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
    return db.withTransaction {
      val goal = db.planningDao().getGoalById(goalId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Goal not found."))
      if (isWithdrawal && amountMinor > goal.currentMinor) {
        return@withTransaction Result.failure(IllegalArgumentException("Withdrawal exceeds current saved balance."))
      }
      val signed = if (isWithdrawal) -amountMinor else amountMinor
      val newTotal = (goal.currentMinor + signed).coerceAtLeast(0L)
      db.planningDao().upsertContribution(
        SavingsContributionEntity(goalId = goalId, signedAmountMinor = signed, note = note.trim())
      )
      db.planningDao().upsertGoal(
        goal.copy(
          currentMinor = newTotal,
          isCompleted = newTotal >= goal.targetMinor,
          updatedAt = System.currentTimeMillis(),
        )
      )
      logAudit(if (isWithdrawal) "WITHDRAW" else "CONTRIBUTE", "SAVINGS_GOAL", goalId, "Allocation $signed to ${goal.name}")
      Result.success(Unit)
    }
  }

  // ---- Debts & Receivables ----
  suspend fun saveDebt(debt: DebtEntity) {
    db.withTransaction {
      db.planningDao().upsertDebt(debt.copy(updatedAt = System.currentTimeMillis()))
      logAudit("UPSERT", "DEBT", debt.id, "Saved ${debt.debtType} with ${debt.counterpartyName}")
    }
  }

  suspend fun deleteDebt(debtId: String) {
    db.withTransaction {
      db.planningDao().deleteDebt(debtId)
      logAudit("DELETE", "DEBT", debtId, "Deleted debt record")
    }
  }

  /**
   * Debt business rules:
   * - Principal repayment is NOT ordinary expense/income (posted as DEBT_PRINCIPAL).
   * - Interest paid IS an expense; interest received IS income.
   */
  suspend fun recordDebtPayment(
    debtId: String,
    principalAmountMinor: Long,
    interestAmountMinor: Long,
    accountId: String?,
    note: String,
  ): Result<Unit> {
    if (principalAmountMinor <= 0L && interestAmountMinor <= 0L) {
      return Result.failure(IllegalArgumentException("Enter a principal or interest amount."))
    }
    return db.withTransaction {
      val debt = db.planningDao().getDebtById(debtId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Debt record not found."))
      val isPayable = debt.debtType == "PAYABLE"
      var linkedTxId: String? = null

      if (accountId != null) {
        val acc = db.accountDao().getById(accountId)
          ?: return@withTransaction Result.failure(IllegalArgumentException("Account not found."))
        val settings = db.settingsDao().getSettings() ?: AppSettingsEntity()
        val accCur = db.currencyDao().getById(acc.currencyId)
        val baseCur = db.currencyDao().getById(settings.baseCurrencyId)
        val rate = getRateToBase(acc.currencyId, settings.baseCurrencyId)
        val principalBaseMinor = if (accCur != null && baseCur != null && accCur.id != baseCur.id) {
          MoneyMath.convertMinorUnits(principalAmountMinor, accCur.decimalPlaces, baseCur.decimalPlaces, rate)
        } else principalAmountMinor
        val interestBaseMinor = if (accCur != null && baseCur != null && accCur.id != baseCur.id) {
          MoneyMath.convertMinorUnits(interestAmountMinor, accCur.decimalPlaces, baseCur.decimalPlaces, rate)
        } else interestAmountMinor
        if (principalAmountMinor > 0L) {
          val txId = newId()
          linkedTxId = txId
          db.transactionDao().upsert(
            TransactionEntity(
              id = txId,
              transactionType = TransactionType.DEBT_PRINCIPAL.name,
              amountMinor = principalAmountMinor,
              currencyId = acc.currencyId,
              exchangeRate = rate,
              baseAmountMinor = principalBaseMinor,
              accountId = accountId,
              transactionDate = System.currentTimeMillis(),
              description = if (isPayable) "Debt repayment: ${debt.counterpartyName}" else "Receivable collected: ${debt.counterpartyName}",
              notes = note.trim(),
            )
          )
          val signed = if (isPayable) -principalAmountMinor else principalAmountMinor
          db.transactionDao().insertLedgerEntries(
            listOf(
              LedgerEntryEntity(
                transactionId = txId,
                accountId = accountId,
                signedAmountMinor = signed,
                currencyId = acc.currencyId,
                entryType = if (signed >= 0) EntryType.CREDIT.name else EntryType.DEBIT.name,
                memo = "Debt principal",
              )
            )
          )
        }
        if (interestAmountMinor > 0L) {
          val intType = if (isPayable) TransactionType.EXPENSE else TransactionType.INCOME
          val intCat = if (isPayable) "cat_fees" else "cat_invest"
          val intTxId = newId()
          db.transactionDao().upsert(
            TransactionEntity(
              id = intTxId,
              transactionType = intType.name,
              amountMinor = interestAmountMinor,
              currencyId = acc.currencyId,
              exchangeRate = rate,
              baseAmountMinor = interestBaseMinor,
              accountId = accountId,
              categoryId = intCat,
              transactionDate = System.currentTimeMillis(),
              description = if (isPayable) "Interest paid: ${debt.counterpartyName}" else "Interest received: ${debt.counterpartyName}",
              notes = note.trim(),
            )
          )
          val signed = if (isPayable) -interestAmountMinor else interestAmountMinor
          db.transactionDao().insertLedgerEntries(
            listOf(
              LedgerEntryEntity(
                transactionId = intTxId,
                accountId = accountId,
                signedAmountMinor = signed,
                currencyId = acc.currencyId,
                entryType = if (signed >= 0) EntryType.CREDIT.name else EntryType.DEBIT.name,
                memo = "Debt interest",
              )
            )
          )
        }
      }

      val newPaid = (debt.paidMinor + principalAmountMinor).coerceAtMost(debt.principalMinor)
      db.planningDao().upsertDebtPayment(
        DebtPaymentEntity(
          debtId = debtId,
          principalAmountMinor = principalAmountMinor,
          interestAmountMinor = interestAmountMinor,
          accountId = accountId,
          linkedTransactionId = linkedTxId,
          note = note.trim(),
        )
      )
      db.planningDao().upsertDebt(
        debt.copy(
          paidMinor = newPaid,
          isSettled = newPaid >= debt.principalMinor,
          updatedAt = System.currentTimeMillis(),
        )
      )
      logAudit("DEBT_PAYMENT", "DEBT", debtId, "Paid principal=$principalAmountMinor interest=$interestAmountMinor")
      Result.success(Unit)
    }
  }

  // ---- Recurring Rules ----
  suspend fun saveRecurringRule(rule: RecurringRuleEntity) {
    db.withTransaction {
      db.planningDao().upsertRecurringRule(rule.copy(updatedAt = System.currentTimeMillis()))
      logAudit("UPSERT", "RECURRING", rule.id, "Saved recurring rule ${rule.title}")
    }
  }

  suspend fun deleteRecurringRule(ruleId: String) {
    db.withTransaction {
      db.planningDao().deleteRecurringRule(ruleId)
      logAudit("DELETE", "RECURRING", ruleId, "Deleted recurring rule")
    }
  }

  suspend fun postRecurringOccurrence(ruleId: String): Result<Unit> {
    return db.withTransaction {
      val rule = db.planningDao().getRecurringRuleById(ruleId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Rule not found."))
      val key = DateUtils.occurrenceKey(rule.id, rule.nextDueDate)
      if (db.planningDao().getOccurrenceByKey(key) != null) {
        return@withTransaction Result.failure(IllegalStateException("This occurrence has already been processed."))
      }
      val type = runCatching { TransactionType.valueOf(rule.transactionType) }.getOrDefault(TransactionType.EXPENSE)
      val txRes = saveTransaction(
        type = type,
        amountMinor = rule.amountMinor,
        accountId = rule.accountId,
        categoryId = rule.categoryId,
        subcategoryId = rule.subcategoryId,
        dateMillis = rule.nextDueDate,
        description = rule.title,
        notes = "Generated from recurring rule",
      )
      val tx = txRes.getOrElse { return@withTransaction Result.failure(it) }
      db.planningDao().insertOccurrence(
        RecurringOccurrenceEntity(
          ruleId = rule.id,
          occurrenceKey = key,
          scheduledDate = rule.nextDueDate,
          status = "POSTED",
          transactionId = tx.id,
        )
      )
      val recType = runCatching { RecurrenceType.valueOf(rule.recurrenceType) }.getOrDefault(RecurrenceType.MONTHLY)
      val nextDate = DateUtils.nextOccurrence(rule.nextDueDate, recType, rule.intervalDays)
      val active = rule.endDate == null || nextDate <= rule.endDate
      db.planningDao().upsertRecurringRule(rule.copy(nextDueDate = nextDate, isActive = active, updatedAt = System.currentTimeMillis()))
      Result.success(Unit)
    }
  }

  suspend fun skipRecurringOccurrence(ruleId: String): Result<Unit> {
    return db.withTransaction {
      val rule = db.planningDao().getRecurringRuleById(ruleId)
        ?: return@withTransaction Result.failure(IllegalArgumentException("Rule not found."))
      val key = DateUtils.occurrenceKey(rule.id, rule.nextDueDate)
      db.planningDao().insertOccurrence(
        RecurringOccurrenceEntity(
          ruleId = rule.id,
          occurrenceKey = key,
          scheduledDate = rule.nextDueDate,
          status = "SKIPPED",
        )
      )
      val recType = runCatching { RecurrenceType.valueOf(rule.recurrenceType) }.getOrDefault(RecurrenceType.MONTHLY)
      val nextDate = DateUtils.nextOccurrence(rule.nextDueDate, recType, rule.intervalDays)
      val active = rule.endDate == null || nextDate <= rule.endDate
      db.planningDao().upsertRecurringRule(rule.copy(nextDueDate = nextDate, isActive = active, updatedAt = System.currentTimeMillis()))
      logAudit("SKIP", "RECURRING", ruleId, "Skipped occurrence $key")
      Result.success(Unit)
    }
  }

  suspend fun logAudit(action: String, entityType: String, entityId: String, summary: String) {
    val now = System.currentTimeMillis()
    db.auditDao().insertLog(
      AuditLogEntity(
        action = action,
        entityType = entityType,
        entityId = entityId,
        summary = summary,
        createdAt = now,
      )
    )
    pruneAuditLogs(now)
  }

  suspend fun pruneAuditLogs(nowMillis: Long = System.currentTimeMillis()) {
    val cutoff = nowMillis - AUDIT_LOG_MAX_AGE_MS
    db.auditDao().deleteAuditLogsOlderThan(cutoff)
    db.auditDao().trimAuditLogsToLimit(AUDIT_LOG_MAX_COUNT)
  }

  companion object {
    const val AUDIT_LOG_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
    const val AUDIT_LOG_MAX_COUNT = 100
  }
}

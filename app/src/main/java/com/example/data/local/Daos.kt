package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
  @Query("SELECT * FROM app_settings WHERE id = 1")
  fun observeSettings(): Flow<AppSettingsEntity?>

  @Query("SELECT * FROM app_settings WHERE id = 1")
  suspend fun getSettings(): AppSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(settings: AppSettingsEntity)
}

@Dao
interface CurrencyDao {
  @Query("SELECT * FROM currencies ORDER BY is_base DESC, code ASC")
  fun observeAll(): Flow<List<CurrencyEntity>>

  @Query("SELECT * FROM currencies")
  suspend fun getAll(): List<CurrencyEntity>

  @Query("SELECT * FROM currencies WHERE id = :id")
  suspend fun getById(id: String): CurrencyEntity?

  @Upsert
  suspend fun upsert(currency: CurrencyEntity)

  @Upsert
  suspend fun upsertAll(currencies: List<CurrencyEntity>)

  @Query("UPDATE currencies SET is_base = (id = :baseId)")
  suspend fun setBaseCurrency(baseId: String)

  @Query("SELECT * FROM currency_rates ORDER BY effective_date DESC")
  fun observeRates(): Flow<List<CurrencyRateEntity>>

  @Query("SELECT * FROM currency_rates ORDER BY effective_date DESC")
  suspend fun getAllRates(): List<CurrencyRateEntity>

  @Query("SELECT * FROM currency_rates WHERE from_currency_id = :fromId AND to_currency_id = :toId ORDER BY effective_date DESC LIMIT 1")
  suspend fun getLatestRate(fromId: String, toId: String): CurrencyRateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRate(rate: CurrencyRateEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRates(rates: List<CurrencyRateEntity>)
}

@Dao
interface AccountDao {
  @Query("SELECT * FROM accounts ORDER BY is_active DESC, sort_order ASC, created_at DESC")
  fun observeAll(): Flow<List<AccountEntity>>

  @Query("SELECT * FROM accounts ORDER BY is_active DESC, sort_order ASC, created_at DESC")
  suspend fun getAll(): List<AccountEntity>

  @Query("SELECT * FROM accounts WHERE id = :id")
  suspend fun getById(id: String): AccountEntity?

  @Query("SELECT MIN(sort_order) FROM accounts WHERE is_active = 1")
  suspend fun getMinActiveSortOrder(): Int?

  @Upsert
  suspend fun upsert(account: AccountEntity)

  @Upsert
  suspend fun upsertAll(accounts: List<AccountEntity>)

  @Query("UPDATE accounts SET sort_order = :sortOrder, updated_at = :now WHERE id = :id")
  suspend fun updateSortOrder(id: String, sortOrder: Int, now: Long = System.currentTimeMillis())

  @Query("UPDATE accounts SET is_active = :active, updated_at = :now WHERE id = :id")
  suspend fun setActive(id: String, active: Boolean, now: Long = System.currentTimeMillis())

  @Query("SELECT COUNT(*) FROM transactions WHERE (account_id = :accountId OR destination_account_id = :accountId) AND deleted_at IS NULL")
  suspend fun countTransactionsForAccount(accountId: String): Int

  @Query("DELETE FROM accounts WHERE id = :accountId")
  suspend fun deleteById(accountId: String)
}

@Dao
interface CategoryDao {
  @Query("SELECT * FROM categories ORDER BY type ASC, parent_id IS NOT NULL ASC, sort_order ASC, name ASC")
  fun observeAll(): Flow<List<CategoryEntity>>

  @Query("SELECT * FROM categories")
  suspend fun getAll(): List<CategoryEntity>

  @Query("SELECT * FROM categories WHERE id = :id")
  suspend fun getById(id: String): CategoryEntity?

  @Upsert
  suspend fun upsert(category: CategoryEntity)

  @Upsert
  suspend fun upsertAll(categories: List<CategoryEntity>)

  @Query("SELECT COUNT(*) FROM transactions WHERE (category_id = :catId OR subcategory_id = :catId) AND deleted_at IS NULL")
  suspend fun countTransactionsUsingCategory(catId: String): Int

  @Query("SELECT COUNT(*) FROM categories WHERE parent_id = :parentId")
  suspend fun countChildren(parentId: String): Int

  @Query("DELETE FROM categories WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("UPDATE categories SET is_active = :active, updated_at = :now WHERE id = :id")
  suspend fun setActive(id: String, active: Boolean, now: Long = System.currentTimeMillis())

  @Query("UPDATE transactions SET category_id = :newCatId, subcategory_id = NULL WHERE category_id = :oldCatId")
  suspend fun reassignParentCategory(oldCatId: String, newCatId: String)

  @Query("UPDATE transactions SET subcategory_id = :newSubId WHERE subcategory_id = :oldSubId")
  suspend fun reassignSubcategory(oldSubId: String, newSubId: String?)
}

@Dao
interface TransactionDao {
  @Query("SELECT * FROM transactions WHERE deleted_at IS NULL ORDER BY transaction_date DESC, created_at DESC")
  fun observeActive(): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
  fun observeDeleted(): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions")
  suspend fun getAll(): List<TransactionEntity>

  @Query("SELECT * FROM transactions WHERE id = :id")
  suspend fun getById(id: String): TransactionEntity?

  @Upsert
  suspend fun upsert(tx: TransactionEntity)

  @Upsert
  suspend fun upsertAll(txs: List<TransactionEntity>)

  @Query("UPDATE transactions SET is_reversed = 1, updated_at = :now WHERE id = :id")
  suspend fun markReversed(id: String, now: Long = System.currentTimeMillis())

  @Query("UPDATE transactions SET deleted_at = :now, updated_at = :now WHERE id = :id")
  suspend fun softDelete(id: String, now: Long = System.currentTimeMillis())

  @Query("UPDATE transactions SET deleted_at = NULL, updated_at = :now WHERE id = :id")
  suspend fun restoreDeleted(id: String, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM transactions WHERE id = :id")
  suspend fun hardDelete(id: String)

  @Query("SELECT * FROM ledger_entries ORDER BY created_at DESC")
  fun observeAllLedger(): Flow<List<LedgerEntryEntity>>

  @Query("SELECT * FROM ledger_entries")
  suspend fun getAllLedger(): List<LedgerEntryEntity>

  @Query("SELECT * FROM ledger_entries WHERE transaction_id = :txId")
  suspend fun getLedgerForTransaction(txId: String): List<LedgerEntryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLedgerEntries(entries: List<LedgerEntryEntity>)

  @Query("DELETE FROM ledger_entries WHERE transaction_id = :txId")
  suspend fun deleteLedgerForTransaction(txId: String)

  @Query("SELECT * FROM transaction_attachments")
  fun observeAttachments(): Flow<List<TransactionAttachmentEntity>>

  @Query("SELECT * FROM transaction_attachments")
  suspend fun getAllAttachments(): List<TransactionAttachmentEntity>

  @Query("SELECT * FROM transaction_attachments WHERE transaction_id = :txId ORDER BY created_at ASC")
  suspend fun getAttachmentsForTransaction(txId: String): List<TransactionAttachmentEntity>

  @Query("SELECT * FROM transaction_attachments WHERE id = :attachmentId LIMIT 1")
  suspend fun getAttachmentById(attachmentId: String): TransactionAttachmentEntity?

  @Query("SELECT COUNT(*) FROM transaction_attachments WHERE file_path = :filePath")
  suspend fun countAttachmentsByFilePath(filePath: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAttachment(att: TransactionAttachmentEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAttachments(atts: List<TransactionAttachmentEntity>)

  @Query("DELETE FROM transaction_attachments WHERE id = :attachmentId")
  suspend fun deleteAttachmentById(attachmentId: String)

  @Query("DELETE FROM transaction_attachments WHERE transaction_id = :txId AND file_path NOT IN (:keepPaths)")
  suspend fun deleteAttachmentsNotIn(txId: String, keepPaths: List<String>)

  @Query("DELETE FROM transaction_attachments WHERE transaction_id = :txId")
  suspend fun deleteAllAttachmentsForTransaction(txId: String)

  @Query("SELECT * FROM tags ORDER BY name ASC")
  fun observeTags(): Flow<List<TagEntity>>

  @Query("SELECT * FROM tags")
  suspend fun getAllTags(): List<TagEntity>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTag(tag: TagEntity): Long

  @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
  suspend fun getTagByName(name: String): TagEntity?

  @Query("SELECT * FROM transaction_tags")
  fun observeTransactionTags(): Flow<List<TransactionTagEntity>>

  @Query("SELECT * FROM transaction_tags")
  suspend fun getAllTransactionTags(): List<TransactionTagEntity>

  @Query("DELETE FROM transaction_tags WHERE transaction_id = :txId")
  suspend fun clearTagsForTransaction(txId: String)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTransactionTag(tt: TransactionTagEntity)

  @Query("DELETE FROM tags WHERE id = :id")
  suspend fun deleteTagById(id: String)

  @Query("SELECT * FROM transaction_splits")
  fun observeAllSplits(): Flow<List<TransactionSplitEntity>>

  @Query("SELECT * FROM transaction_splits")
  suspend fun getAllSplits(): List<TransactionSplitEntity>

  @Query("SELECT * FROM transaction_splits WHERE transaction_id = :txId")
  suspend fun getSplitsForTransaction(txId: String): List<TransactionSplitEntity>

  @Query("DELETE FROM transaction_splits WHERE transaction_id = :txId")
  suspend fun deleteSplitsForTransaction(txId: String)

  @Upsert
  suspend fun insertSplits(splits: List<TransactionSplitEntity>)

  @Query("SELECT * FROM lookup_items ORDER BY type ASC, is_active DESC, sort_order ASC, name ASC")
  fun observeLookupItems(): Flow<List<LookupItemEntity>>

  @Query("SELECT * FROM lookup_items")
  suspend fun getAllLookupItems(): List<LookupItemEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLookupItem(item: LookupItemEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertLookupItems(items: List<LookupItemEntity>)

  @Query("DELETE FROM lookup_items WHERE id = :id")
  suspend fun deleteLookupItemById(id: String)
}

@Dao
interface PlanningDao {
  @Query("SELECT * FROM budgets ORDER BY is_active DESC, created_at DESC")
  fun observeBudgets(): Flow<List<BudgetEntity>>

  @Query("SELECT * FROM budgets")
  suspend fun getAllBudgets(): List<BudgetEntity>

  @Upsert
  suspend fun upsertBudget(budget: BudgetEntity)

  @Upsert
  suspend fun upsertBudgets(budgets: List<BudgetEntity>)

  @Query("DELETE FROM budgets WHERE id = :id")
  suspend fun deleteBudget(id: String)

  @Query("SELECT * FROM budget_categories")
  fun observeBudgetCategories(): Flow<List<BudgetCategoryEntity>>

  @Query("SELECT * FROM budget_categories")
  suspend fun getAllBudgetCategories(): List<BudgetCategoryEntity>

  @Query("DELETE FROM budget_categories WHERE budget_id = :budgetId")
  suspend fun clearCategoriesForBudget(budgetId: String)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBudgetCategory(bc: BudgetCategoryEntity)

  @Query("SELECT * FROM savings_goals ORDER BY is_archived ASC, is_completed ASC, created_at DESC")
  fun observeGoals(): Flow<List<SavingsGoalEntity>>

  @Query("SELECT * FROM savings_goals")
  suspend fun getAllGoals(): List<SavingsGoalEntity>

  @Query("SELECT * FROM savings_goals WHERE id = :id")
  suspend fun getGoalById(id: String): SavingsGoalEntity?

  @Upsert
  suspend fun upsertGoal(goal: SavingsGoalEntity)

  @Upsert
  suspend fun upsertGoals(goals: List<SavingsGoalEntity>)

  @Query("DELETE FROM savings_goals WHERE id = :id")
  suspend fun deleteGoal(id: String)

  @Query("SELECT * FROM savings_contributions ORDER BY contributed_at DESC")
  fun observeContributions(): Flow<List<SavingsContributionEntity>>

  @Query("SELECT * FROM savings_contributions")
  suspend fun getAllContributions(): List<SavingsContributionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContribution(c: SavingsContributionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContributions(cs: List<SavingsContributionEntity>)

  @Query("SELECT * FROM debts ORDER BY is_settled ASC, due_date IS NULL ASC, due_date ASC")
  fun observeDebts(): Flow<List<DebtEntity>>

  @Query("SELECT * FROM debts")
  suspend fun getAllDebts(): List<DebtEntity>

  @Query("SELECT * FROM debts WHERE id = :id")
  suspend fun getDebtById(id: String): DebtEntity?

  @Upsert
  suspend fun upsertDebt(debt: DebtEntity)

  @Upsert
  suspend fun upsertDebts(debts: List<DebtEntity>)

  @Query("DELETE FROM debts WHERE id = :id")
  suspend fun deleteDebt(id: String)

  @Query("SELECT * FROM debt_payments ORDER BY paid_at DESC")
  fun observeDebtPayments(): Flow<List<DebtPaymentEntity>>

  @Query("SELECT * FROM debt_payments")
  suspend fun getAllDebtPayments(): List<DebtPaymentEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDebtPayment(p: DebtPaymentEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDebtPayments(ps: List<DebtPaymentEntity>)

  @Query("SELECT * FROM recurring_rules ORDER BY is_active DESC, next_due_date ASC")
  fun observeRecurringRules(): Flow<List<RecurringRuleEntity>>

  @Query("SELECT * FROM recurring_rules")
  suspend fun getAllRecurringRules(): List<RecurringRuleEntity>

  @Query("SELECT * FROM recurring_rules WHERE id = :id")
  suspend fun getRecurringRuleById(id: String): RecurringRuleEntity?

  @Upsert
  suspend fun upsertRecurringRule(rule: RecurringRuleEntity)

  @Upsert
  suspend fun upsertRecurringRules(rules: List<RecurringRuleEntity>)

  @Query("DELETE FROM recurring_rules WHERE id = :id")
  suspend fun deleteRecurringRule(id: String)

  @Query("SELECT * FROM recurring_occurrences ORDER BY scheduled_date DESC")
  fun observeOccurrences(): Flow<List<RecurringOccurrenceEntity>>

  @Query("SELECT * FROM recurring_occurrences")
  suspend fun getAllOccurrences(): List<RecurringOccurrenceEntity>

  @Query("SELECT * FROM recurring_occurrences WHERE occurrence_key = :key LIMIT 1")
  suspend fun getOccurrenceByKey(key: String): RecurringOccurrenceEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertOccurrence(occ: RecurringOccurrenceEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertOccurrences(occs: List<RecurringOccurrenceEntity>)

  @Query("SELECT * FROM financial_events ORDER BY event_date ASC")
  fun observeFinancialEvents(): Flow<List<FinancialEventEntity>>

  @Query("SELECT * FROM financial_events")
  suspend fun getAllFinancialEvents(): List<FinancialEventEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFinancialEvent(ev: FinancialEventEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFinancialEvents(evs: List<FinancialEventEntity>)

  @Query("DELETE FROM financial_events WHERE id = :id")
  suspend fun deleteFinancialEvent(id: String)

  @Query("SELECT * FROM reminders ORDER BY remind_at ASC")
  fun observeReminders(): Flow<List<ReminderEntity>>

  @Query("SELECT * FROM reminders")
  suspend fun getAllReminders(): List<ReminderEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertReminder(r: ReminderEntity)

  @Query("DELETE FROM reminders WHERE id = :id")
  suspend fun deleteReminder(id: String)
}

@Dao
interface AuditDao {
  @Query("SELECT * FROM audit_logs ORDER BY created_at DESC, id DESC LIMIT 100")
  fun observeAuditLogs(): Flow<List<AuditLogEntity>>

  @Query("SELECT * FROM audit_logs ORDER BY created_at DESC, id DESC")
  suspend fun getAllAuditLogs(): List<AuditLogEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLog(log: AuditLogEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLogs(logs: List<AuditLogEntity>)

  @Query("DELETE FROM audit_logs WHERE created_at < :cutoffMillis")
  suspend fun deleteAuditLogsOlderThan(cutoffMillis: Long): Int

  @Query(
    """
    DELETE FROM audit_logs
    WHERE id NOT IN (
      SELECT id FROM audit_logs
      ORDER BY created_at DESC, id DESC
      LIMIT :maxCount
    )
    """
  )
  suspend fun trimAuditLogsToLimit(maxCount: Int): Int

  @Query("SELECT * FROM backup_history ORDER BY created_at DESC LIMIT 50")
  fun observeBackupHistory(): Flow<List<BackupHistoryEntity>>

  @Query("SELECT * FROM backup_history")
  suspend fun getAllBackupHistory(): List<BackupHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBackupHistory(entry: BackupHistoryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBackupHistory(entries: List<BackupHistoryEntity>)

  @Query("SELECT COUNT(*) FROM sync_outbox")
  suspend fun countOutbox(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOutbox(item: SyncOutboxEntity)
}

package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
  @PrimaryKey val id: Int = 1,
  @ColumnInfo(name = "onboarding_done") val onboardingDone: Boolean = false,
  val language: String = "en",
  @ColumnInfo(name = "use_bengali_digits") val useBengaliDigits: Boolean = false,
  @ColumnInfo(name = "theme_mode") val themeMode: String = "SYSTEM",
  @ColumnInfo(name = "base_currency_id") val baseCurrencyId: String = "curr_bdt",
  @ColumnInfo(name = "hide_balances") val hideBalances: Boolean = false,
  @ColumnInfo(name = "pin_enabled") val pinEnabled: Boolean = false,
  @ColumnInfo(name = "pin_hash") val pinHash: String? = null,
  @ColumnInfo(name = "pin_salt") val pinSalt: String? = null,
  @ColumnInfo(name = "biometric_enabled") val biometricEnabled: Boolean = false,
  @ColumnInfo(name = "auto_lock_seconds") val autoLockSeconds: Int = 60,
  @ColumnInfo(name = "screenshot_protection") val screenshotProtection: Boolean = false,
  @ColumnInfo(name = "budget_alert_threshold") val budgetAlertThreshold: Int = 80,
  @ColumnInfo(name = "primary_accent") val primaryAccent: String = "IOS_BLUE",
  @ColumnInfo(name = "widget_order") val widgetOrder: String = "HERO,QUICK,ACCOUNTS,BUDGETS,SAVINGS,TREND,BREAKDOWN,UPCOMING,RECENT",
  @ColumnInfo(name = "default_account_id") val defaultAccountId: String? = null,
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "currencies",
  indices = [Index(value = ["code"], unique = true)],
)
data class CurrencyEntity(
  @PrimaryKey val id: String = newId(),
  val code: String,
  val name: String,
  val symbol: String,
  @ColumnInfo(name = "decimal_places") val decimalPlaces: Int = 2,
  @ColumnInfo(name = "symbol_before") val symbolBefore: Boolean = true,
  @ColumnInfo(name = "thousand_separator") val thousandSeparator: String = ",",
  @ColumnInfo(name = "decimal_separator") val decimalSeparator: String = ".",
  @ColumnInfo(name = "is_base") val isBase: Boolean = false,
  @ColumnInfo(name = "is_custom") val isCustom: Boolean = false,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "currency_rates",
  foreignKeys = [
    ForeignKey(entity = CurrencyEntity::class, parentColumns = ["id"], childColumns = ["from_currency_id"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = CurrencyEntity::class, parentColumns = ["id"], childColumns = ["to_currency_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("from_currency_id"), Index("to_currency_id"), Index("effective_date")],
)
data class CurrencyRateEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "from_currency_id") val fromCurrencyId: String,
  @ColumnInfo(name = "to_currency_id") val toCurrencyId: String,
  val rate: String,
  @ColumnInfo(name = "effective_date") val effectiveDate: Long = System.currentTimeMillis(),
  val note: String? = null,
)

@Entity(
  tableName = "accounts",
  foreignKeys = [
    ForeignKey(entity = CurrencyEntity::class, parentColumns = ["id"], childColumns = ["currency_id"], onDelete = ForeignKey.RESTRICT),
  ],
  indices = [Index("currency_id"), Index("is_active")],
)
data class AccountEntity(
  @PrimaryKey val id: String = newId(),
  val name: String,
  @ColumnInfo(name = "account_type") val accountType: String,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  @ColumnInfo(name = "opening_balance_minor") val openingBalanceMinor: Long = 0L,
  val description: String = "",
  @ColumnInfo(name = "icon_key") val iconKey: String = "wallet",
  @ColumnInfo(name = "color_hex") val colorHex: Long = 0xFF059669,
  @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "sync_status") val syncStatus: String = "LOCAL",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "categories",
  foreignKeys = [
    ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parent_id"], onDelete = ForeignKey.RESTRICT),
  ],
  indices = [Index("parent_id"), Index("type"), Index("is_active")],
)
data class CategoryEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "parent_id") val parentId: String? = null,
  val name: String,
  @ColumnInfo(name = "name_bn") val nameBn: String = name,
  val type: String, // INCOME or EXPENSE
  @ColumnInfo(name = "icon_key") val iconKey: String = "category",
  @ColumnInfo(name = "color_hex") val colorHex: Long = 0xFF64748B,
  @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "transactions",
  foreignKeys = [
    ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = CurrencyEntity::class, parentColumns = ["id"], childColumns = ["currency_id"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["category_id"], onDelete = ForeignKey.SET_NULL),
    ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["subcategory_id"], onDelete = ForeignKey.SET_NULL),
  ],
  indices = [
    Index("account_id"),
    Index("destination_account_id"),
    Index("currency_id"),
    Index("category_id"),
    Index("subcategory_id"),
    Index("transaction_date"),
    Index("transaction_type"),
    Index("deleted_at"),
  ],
)
data class TransactionEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "transaction_type") val transactionType: String,
  @ColumnInfo(name = "amount_minor") val amountMinor: Long,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  @ColumnInfo(name = "exchange_rate") val exchangeRate: String = "1",
  @ColumnInfo(name = "base_amount_minor") val baseAmountMinor: Long,
  @ColumnInfo(name = "account_id") val accountId: String,
  @ColumnInfo(name = "destination_account_id") val destinationAccountId: String? = null,
  @ColumnInfo(name = "destination_amount_minor") val destinationAmountMinor: Long? = null,
  @ColumnInfo(name = "fee_minor") val feeMinor: Long = 0L,
  @ColumnInfo(name = "category_id") val categoryId: String? = null,
  @ColumnInfo(name = "subcategory_id") val subcategoryId: String? = null,
  @ColumnInfo(name = "transaction_date") val transactionDate: Long,
  val description: String = "",
  val notes: String = "",
  @ColumnInfo(name = "payment_method") val paymentMethod: String = "",
  val reference: String = "",
  val tags: String = "",
  val counterparty: String = "",
  val status: String = "Cleared",
  @ColumnInfo(name = "tax_minor") val taxMinor: Long = 0L,
  val quantity: String = "1",
  val unit: String = "PCS",
  @ColumnInfo(name = "related_transaction_id") val relatedTransactionId: String? = null,
  @ColumnInfo(name = "is_reversed") val isReversed: Boolean = false,
  @ColumnInfo(name = "sync_status") val syncStatus: String = "LOCAL",
  @ColumnInfo(name = "sync_version") val syncVersion: Int = 1,
  @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
  tableName = "ledger_entries",
  foreignKeys = [
    ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = CurrencyEntity::class, parentColumns = ["id"], childColumns = ["currency_id"], onDelete = ForeignKey.RESTRICT),
  ],
  indices = [Index("transaction_id"), Index("account_id"), Index("currency_id")],
)
data class LedgerEntryEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "transaction_id") val transactionId: String,
  @ColumnInfo(name = "account_id") val accountId: String,
  @ColumnInfo(name = "signed_amount_minor") val signedAmountMinor: Long,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  @ColumnInfo(name = "entry_type") val entryType: String,
  val memo: String = "",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "transaction_attachments",
  foreignKeys = [
    ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("transaction_id")],
)
data class TransactionAttachmentEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "transaction_id") val transactionId: String,
  @ColumnInfo(name = "file_path") val filePath: String,
  @ColumnInfo(name = "mime_type") val mimeType: String = "image/jpeg",
  @ColumnInfo(name = "merchant_name") val merchantName: String = "",
  @ColumnInfo(name = "receipt_total_minor") val receiptTotalMinor: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "tags",
  indices = [Index(value = ["name"], unique = true)],
)
data class TagEntity(
  @PrimaryKey val id: String = newId(),
  val name: String,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "transaction_tags",
  primaryKeys = ["transaction_id", "tag_id"],
  foreignKeys = [
    ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tag_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("tag_id")],
)
data class TransactionTagEntity(
  @ColumnInfo(name = "transaction_id") val transactionId: String,
  @ColumnInfo(name = "tag_id") val tagId: String,
)

@Entity(
  tableName = "transaction_splits",
  foreignKeys = [
    ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("transaction_id"), Index("category_id")],
)
data class TransactionSplitEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "transaction_id") val transactionId: String,
  @ColumnInfo(name = "category_id") val categoryId: String? = null,
  @ColumnInfo(name = "subcategory_id") val subcategoryId: String? = null,
  @ColumnInfo(name = "amount_minor") val amountMinor: Long,
  val note: String = "",
)

@Entity(
  tableName = "lookup_items",
  indices = [Index(value = ["type", "name"], unique = true), Index("type")],
)
data class LookupItemEntity(
  @PrimaryKey val id: String = newId(),
  val type: String, // PAYEE, PAYER, PAYMENT_METHOD, STATUS
  val name: String,
  @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "budgets",
  indices = [Index("category_id"), Index("is_active")],
)
data class BudgetEntity(
  @PrimaryKey val id: String = newId(),
  val name: String,
  @ColumnInfo(name = "limit_minor") val limitMinor: Long,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  val period: String = "MONTHLY",
  @ColumnInfo(name = "category_id") val categoryId: String? = null,
  @ColumnInfo(name = "subcategory_id") val subcategoryId: String? = null,
  @ColumnInfo(name = "start_date") val startDate: Long? = null,
  @ColumnInfo(name = "end_date") val endDate: Long? = null,
  @ColumnInfo(name = "warning_threshold") val warningThreshold: Int = 80,
  @ColumnInfo(name = "rollover_enabled") val rolloverEnabled: Boolean = false,
  @ColumnInfo(name = "rollover_carry_minor") val rolloverCarryMinor: Long = 0L,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "sync_status") val syncStatus: String = "LOCAL",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "budget_categories",
  primaryKeys = ["budget_id", "category_id"],
  foreignKeys = [
    ForeignKey(entity = BudgetEntity::class, parentColumns = ["id"], childColumns = ["budget_id"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["category_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("category_id")],
)
data class BudgetCategoryEntity(
  @ColumnInfo(name = "budget_id") val budgetId: String,
  @ColumnInfo(name = "category_id") val categoryId: String,
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
  @PrimaryKey val id: String = newId(),
  val name: String,
  @ColumnInfo(name = "target_minor") val targetMinor: Long,
  @ColumnInfo(name = "current_minor") val currentMinor: Long = 0L,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  @ColumnInfo(name = "target_date") val targetDate: Long? = null,
  val description: String = "",
  @ColumnInfo(name = "icon_key") val iconKey: String = "savings",
  @ColumnInfo(name = "color_hex") val colorHex: Long = 0xFF0D9488,
  @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
  @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
  @ColumnInfo(name = "sync_status") val syncStatus: String = "LOCAL",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "savings_contributions",
  foreignKeys = [
    ForeignKey(entity = SavingsGoalEntity::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("goal_id")],
)
data class SavingsContributionEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "goal_id") val goalId: String,
  @ColumnInfo(name = "signed_amount_minor") val signedAmountMinor: Long,
  val note: String = "",
  @ColumnInfo(name = "linked_transaction_id") val linkedTransactionId: String? = null,
  @ColumnInfo(name = "contributed_at") val contributedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "debts")
data class DebtEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "debt_type") val debtType: String,
  @ColumnInfo(name = "counterparty_name") val counterpartyName: String,
  @ColumnInfo(name = "principal_minor") val principalMinor: Long,
  @ColumnInfo(name = "paid_minor") val paidMinor: Long = 0L,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  @ColumnInfo(name = "interest_rate_text") val interestRateText: String = "",
  @ColumnInfo(name = "due_date") val dueDate: Long? = null,
  @ColumnInfo(name = "installment_count") val installmentCount: Int = 0,
  @ColumnInfo(name = "installment_interval_days") val installmentIntervalDays: Int = 30,
  val notes: String = "",
  @ColumnInfo(name = "reminder_enabled") val reminderEnabled: Boolean = false,
  @ColumnInfo(name = "is_settled") val isSettled: Boolean = false,
  @ColumnInfo(name = "sync_status") val syncStatus: String = "LOCAL",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "debt_payments",
  foreignKeys = [
    ForeignKey(entity = DebtEntity::class, parentColumns = ["id"], childColumns = ["debt_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("debt_id")],
)
data class DebtPaymentEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "debt_id") val debtId: String,
  @ColumnInfo(name = "principal_amount_minor") val principalAmountMinor: Long,
  @ColumnInfo(name = "interest_amount_minor") val interestAmountMinor: Long = 0L,
  @ColumnInfo(name = "account_id") val accountId: String? = null,
  @ColumnInfo(name = "linked_transaction_id") val linkedTransactionId: String? = null,
  val note: String = "",
  @ColumnInfo(name = "paid_at") val paidAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
  @PrimaryKey val id: String = newId(),
  val title: String,
  @ColumnInfo(name = "transaction_type") val transactionType: String,
  @ColumnInfo(name = "amount_minor") val amountMinor: Long,
  @ColumnInfo(name = "currency_id") val currencyId: String,
  @ColumnInfo(name = "account_id") val accountId: String,
  @ColumnInfo(name = "category_id") val categoryId: String? = null,
  @ColumnInfo(name = "subcategory_id") val subcategoryId: String? = null,
  @ColumnInfo(name = "recurrence_type") val recurrenceType: String = "MONTHLY",
  @ColumnInfo(name = "interval_days") val intervalDays: Int = 30,
  @ColumnInfo(name = "start_date") val startDate: Long,
  @ColumnInfo(name = "end_date") val endDate: Long? = null,
  @ColumnInfo(name = "next_due_date") val nextDueDate: Long,
  @ColumnInfo(name = "auto_create") val autoCreate: Boolean = false,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  val notes: String = "",
  @ColumnInfo(name = "sync_status") val syncStatus: String = "LOCAL",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "recurring_occurrences",
  foreignKeys = [
    ForeignKey(entity = RecurringRuleEntity::class, parentColumns = ["id"], childColumns = ["rule_id"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [
    Index("rule_id"),
    Index(value = ["occurrence_key"], unique = true),
  ],
)
data class RecurringOccurrenceEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "rule_id") val ruleId: String,
  @ColumnInfo(name = "occurrence_key") val occurrenceKey: String,
  @ColumnInfo(name = "scheduled_date") val scheduledDate: Long,
  val status: String,
  @ColumnInfo(name = "transaction_id") val transactionId: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "financial_events",
  indices = [Index("event_date")],
)
data class FinancialEventEntity(
  @PrimaryKey val id: String = newId(),
  val title: String,
  @ColumnInfo(name = "event_type") val eventType: String = "EVENT", // EVENT, BILL, MILESTONE, TAX
  @ColumnInfo(name = "event_date") val eventDate: Long,
  @ColumnInfo(name = "amount_minor") val amountMinor: Long? = null,
  val notes: String = "",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "reminders",
  indices = [Index("remind_at"), Index("is_enabled")],
)
data class ReminderEntity(
  @PrimaryKey val id: String = newId(),
  val title: String,
  val message: String,
  @ColumnInfo(name = "entity_type") val entityType: String, // BUDGET, DEBT, SAVINGS, RECURRING
  @ColumnInfo(name = "entity_id") val entityId: String,
  @ColumnInfo(name = "remind_at") val remindAt: Long,
  @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
  @ColumnInfo(name = "last_triggered_at") val lastTriggeredAt: Long? = null,
)

@Entity(
  tableName = "sync_outbox",
  indices = [Index("status"), Index("created_at")],
)
data class SyncOutboxEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: String,
  val operation: String, // UPSERT, DELETE
  val payload: String = "",
  val status: String = "DISABLED_OFFLINE",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "backup_history")
data class BackupHistoryEntity(
  @PrimaryKey val id: String = newId(),
  @ColumnInfo(name = "file_name") val fileName: String,
  val action: String,
  val encrypted: Boolean = true,
  @ColumnInfo(name = "record_count") val recordCount: Int = 0,
  @ColumnInfo(name = "schema_version") val schemaVersion: Int = 2,
  val status: String = "SUCCESS",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
  @PrimaryKey val id: String = newId(),
  val action: String,
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: String,
  val summary: String,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

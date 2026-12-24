package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    AppSettingsEntity::class,
    CurrencyEntity::class,
    CurrencyRateEntity::class,
    AccountEntity::class,
    CategoryEntity::class,
    TransactionEntity::class,
    LedgerEntryEntity::class,
    TransactionAttachmentEntity::class,
    TagEntity::class,
    TransactionTagEntity::class,
    TransactionSplitEntity::class,
    LookupItemEntity::class,
    BudgetEntity::class,
    BudgetCategoryEntity::class,
    SavingsGoalEntity::class,
    SavingsContributionEntity::class,
    DebtEntity::class,
    DebtPaymentEntity::class,
    RecurringRuleEntity::class,
    RecurringOccurrenceEntity::class,
    FinancialEventEntity::class,
    ReminderEntity::class,
    SyncOutboxEntity::class,
    BackupHistoryEntity::class,
    AuditLogEntity::class,
  ],
  version = 4,
  exportSchema = false,
)
abstract class ExpenseDatabase : RoomDatabase() {
  abstract fun settingsDao(): SettingsDao
  abstract fun currencyDao(): CurrencyDao
  abstract fun accountDao(): AccountDao
  abstract fun categoryDao(): CategoryDao
  abstract fun transactionDao(): TransactionDao
  abstract fun planningDao(): PlanningDao
  abstract fun auditDao(): AuditDao

  companion object {
    const val DB_NAME = "expense_manager_v1.db"
    const val SCHEMA_VERSION = 4

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE app_settings ADD COLUMN biometric_enabled INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE app_settings ADD COLUMN primary_accent TEXT NOT NULL DEFAULT 'EMERALD'")
        db.execSQL("ALTER TABLE app_settings ADD COLUMN widget_order TEXT NOT NULL DEFAULT 'HERO,QUICK,ACCOUNTS,BUDGETS,SAVINGS,TREND,BREAKDOWN,UPCOMING,RECENT'")

        db.execSQL("ALTER TABLE accounts ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'LOCAL'")

        db.execSQL("ALTER TABLE transactions ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'LOCAL'")
        db.execSQL("ALTER TABLE transactions ADD COLUMN sync_version INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE transactions ADD COLUMN last_synced_at INTEGER")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_deleted_at ON transactions(deleted_at)")

        db.execSQL("ALTER TABLE budgets ADD COLUMN rollover_carry_minor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE budgets ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'LOCAL'")

        db.execSQL("ALTER TABLE savings_goals ADD COLUMN icon_key TEXT NOT NULL DEFAULT 'savings'")
        db.execSQL("ALTER TABLE savings_goals ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'LOCAL'")

        db.execSQL("ALTER TABLE debts ADD COLUMN installment_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE debts ADD COLUMN installment_interval_days INTEGER NOT NULL DEFAULT 30")
        db.execSQL("ALTER TABLE debts ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'LOCAL'")

        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'LOCAL'")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS transaction_tags (
            transaction_id TEXT NOT NULL,
            tag_id TEXT NOT NULL,
            PRIMARY KEY(transaction_id, tag_id),
            FOREIGN KEY(transaction_id) REFERENCES transactions(id) ON DELETE CASCADE,
            FOREIGN KEY(tag_id) REFERENCES tags(id) ON DELETE CASCADE
          )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_tags_tag_id ON transaction_tags(tag_id)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS budget_categories (
            budget_id TEXT NOT NULL,
            category_id TEXT NOT NULL,
            PRIMARY KEY(budget_id, category_id),
            FOREIGN KEY(budget_id) REFERENCES budgets(id) ON DELETE CASCADE,
            FOREIGN KEY(category_id) REFERENCES categories(id) ON DELETE CASCADE
          )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_budget_categories_category_id ON budget_categories(category_id)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS financial_events (
            id TEXT NOT NULL PRIMARY KEY,
            title TEXT NOT NULL,
            event_type TEXT NOT NULL,
            event_date INTEGER NOT NULL,
            amount_minor INTEGER,
            notes TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_events_event_date ON financial_events(event_date)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS reminders (
            id TEXT NOT NULL PRIMARY KEY,
            title TEXT NOT NULL,
            message TEXT NOT NULL,
            entity_type TEXT NOT NULL,
            entity_id TEXT NOT NULL,
            remind_at INTEGER NOT NULL,
            is_enabled INTEGER NOT NULL,
            last_triggered_at INTEGER
          )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_reminders_remind_at ON reminders(remind_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_reminders_is_enabled ON reminders(is_enabled)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS sync_outbox (
            id TEXT NOT NULL PRIMARY KEY,
            entity_type TEXT NOT NULL,
            entity_id TEXT NOT NULL,
            operation TEXT NOT NULL,
            payload TEXT NOT NULL,
            status TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_status ON sync_outbox(status)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_created_at ON sync_outbox(created_at)")
      }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN counterparty TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN status TEXT NOT NULL DEFAULT 'Cleared'")
        db.execSQL("ALTER TABLE transactions ADD COLUMN tax_minor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE transactions ADD COLUMN quantity TEXT NOT NULL DEFAULT '1'")
        db.execSQL("ALTER TABLE transactions ADD COLUMN unit TEXT NOT NULL DEFAULT 'PCS'")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS transaction_splits (
            id TEXT NOT NULL PRIMARY KEY,
            transaction_id TEXT NOT NULL,
            category_id TEXT,
            subcategory_id TEXT,
            amount_minor INTEGER NOT NULL,
            note TEXT NOT NULL,
            FOREIGN KEY(transaction_id) REFERENCES transactions(id) ON DELETE CASCADE
          )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_splits_transaction_id ON transaction_splits(transaction_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_splits_category_id ON transaction_splits(category_id)")

        db.execSQL("""
          CREATE TABLE IF NOT EXISTS lookup_items (
            id TEXT NOT NULL PRIMARY KEY,
            type TEXT NOT NULL,
            name TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            is_active INTEGER NOT NULL,
            created_at INTEGER NOT NULL
          )
        """.trimIndent())
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_lookup_items_type_name ON lookup_items(type, name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lookup_items_type ON lookup_items(type)")
      }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE app_settings ADD COLUMN default_account_id TEXT")
        db.execSQL("ALTER TABLE accounts ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0")
      }
    }

    @Volatile private var instance: ExpenseDatabase? = null

    fun getInstance(context: Context): ExpenseDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          ExpenseDatabase::class.java,
          DB_NAME,
        )
          .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
          .addCallback(object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
              super.onOpen(db)
              db.execSQL("PRAGMA foreign_keys = ON;")
            }
          })
          .build()
          .also { instance = it }
      }
    }
  }
}

object DefaultSeeder {
  val defaultCurrencies = listOf(
    CurrencyEntity(id = "curr_bdt", code = "BDT", name = "Bangladeshi Taka", symbol = "৳", decimalPlaces = 2, isBase = true),
    CurrencyEntity(id = "curr_usd", code = "USD", name = "US Dollar", symbol = "$", decimalPlaces = 2),
    CurrencyEntity(id = "curr_eur", code = "EUR", name = "Euro", symbol = "€", decimalPlaces = 2),
    CurrencyEntity(id = "curr_gbp", code = "GBP", name = "British Pound", symbol = "£", decimalPlaces = 2),
    CurrencyEntity(id = "curr_inr", code = "INR", name = "Indian Rupee", symbol = "₹", decimalPlaces = 2),
  )

  val defaultCategories: List<CategoryEntity> = buildList {
    fun addExpParent(id: String, name: String, nameBn: String, icon: String, color: Long, order: Int, subs: List<Triple<String, String, String>>) {
      add(CategoryEntity(id = id, parentId = null, name = name, nameBn = nameBn, type = "EXPENSE", iconKey = icon, colorHex = color, sortOrder = order))
      subs.forEachIndexed { idx, (subId, sEn, sBn) ->
        add(CategoryEntity(id = subId, parentId = id, name = sEn, nameBn = sBn, type = "EXPENSE", iconKey = icon, colorHex = color, sortOrder = idx))
      }
    }
    addExpParent("cat_food", "Food", "খাবার", "restaurant", 0xFFEF4444, 1, listOf(
      Triple("sub_groceries", "Groceries", "বাজার"),
      Triple("sub_restaurant", "Restaurant", "রেস্টুরেন্ট"),
      Triple("sub_snacks", "Snacks & Tea", "নাস্তা ও চা"),
    ))
    addExpParent("cat_transport", "Transportation", "যাতায়াত", "directions_bus", 0xFF3B82F6, 2, listOf(
      Triple("sub_bus", "Bus / Rickshaw", "বাস / রিকশা"),
      Triple("sub_train", "Train / Ride", "ট্রেন / রাইড"),
      Triple("sub_fuel", "Fuel", "জ্বালানি"),
    ))
    addExpParent("cat_housing", "Housing", "বাসস্থান", "home", 0xFF8B5CF6, 3, listOf(
      Triple("sub_rent", "Rent", "বাড়ি ভাড়া"),
      Triple("sub_electric", "Electricity & Gas", "বিদ্যুৎ ও গ্যাস"),
      Triple("sub_maint", "Maintenance", "রক্ষণাবেক্ষণ"),
    ))
    addExpParent("cat_shopping", "Shopping", "কেনাকাটা", "shopping_bag", 0xFFEC4899, 4, listOf(
      Triple("sub_clothes", "Clothing", "পোশাক"),
      Triple("sub_electronics", "Electronics", "ইলেকট্রনিক্স"),
    ))
    addExpParent("cat_health", "Health", "স্বাস্থ্য", "medical_services", 0xFF14B8A6, 5, listOf(
      Triple("sub_medicine", "Medicine", "ওষুধ"),
      Triple("sub_doctor", "Doctor", "ডাক্তার"),
    ))
    addExpParent("cat_education", "Education", "শিক্ষা", "school", 0xFFF59E0B, 6, listOf(
      Triple("sub_books", "Books & Fees", "বই ও ফি"),
      Triple("sub_courses", "Courses", "কোর্স"),
    ))
    addExpParent("cat_utilities", "Utilities & Bills", "ইউটিলিটি ও বিল", "receipt_long", 0xFF6366F1, 7, listOf(
      Triple("sub_internet", "Internet & Phone", "ইন্টারনেট ও ফোন"),
      Triple("sub_subscriptions", "Subscriptions", "সাবস্ক্রিপশন"),
    ))
    addExpParent("cat_entertainment", "Entertainment", "বিনোদন", "movie", 0xFFF97316, 8, listOf(
      Triple("sub_outing", "Outings", "ভ্রমণ ও আড্ডা"),
    ))
    addExpParent("cat_fees", "Fees & Interest", "ফি ও সুদ", "percent", 0xFF64748B, 9, emptyList())
    addExpParent("cat_other_exp", "Other Expense", "অন্যান্য ব্যয়", "more_horiz", 0xFF475569, 10, emptyList())

    fun addIncParent(id: String, name: String, nameBn: String, icon: String, color: Long, order: Int, subs: List<Triple<String, String, String>>) {
      add(CategoryEntity(id = id, parentId = null, name = name, nameBn = nameBn, type = "INCOME", iconKey = icon, colorHex = color, sortOrder = order))
      subs.forEachIndexed { idx, (subId, sEn, sBn) ->
        add(CategoryEntity(id = subId, parentId = id, name = sEn, nameBn = sBn, type = "INCOME", iconKey = icon, colorHex = color, sortOrder = idx))
      }
    }
    addIncParent("cat_salary", "Salary", "বেতন", "payments", 0xFF10B981, 1, listOf(
      Triple("sub_monthly_sal", "Monthly Salary", "মাসিক বেতন"),
      Triple("sub_bonus", "Bonus", "বোনাস"),
    ))
    addIncParent("cat_business", "Business", "ব্যবসা", "storefront", 0xFF059669, 2, listOf(
      Triple("sub_sales", "Sales Profit", "বিক্রয় মুনাফা"),
    ))
    addIncParent("cat_freelance", "Freelance", "ফ্রিল্যান্স", "laptop", 0xFF0D9488, 3, listOf(
      Triple("sub_client", "Client Work", "ক্লায়েন্ট কাজ"),
    ))
    addIncParent("cat_invest", "Investment", "বিনিয়োগ", "trending_up", 0xFF0EA5E9, 4, listOf(
      Triple("sub_interest", "Interest / Dividend", "সুদ / লভ্যাংশ"),
    ))
    addIncParent("cat_gift", "Gift & Grants", "উপহার", "card_giftcard", 0xFF8B5CF6, 5, emptyList())
    addIncParent("cat_other_inc", "Other Income", "অন্যান্য আয়", "add_circle", 0xFF16A34A, 6, emptyList())
  }

  val defaultLookupItems: List<LookupItemEntity> = listOf(
    LookupItemEntity(id = "pm_cash", type = "PAYMENT_METHOD", name = "Cash", sortOrder = 1),
    LookupItemEntity(id = "pm_card", type = "PAYMENT_METHOD", name = "Card", sortOrder = 2),
    LookupItemEntity(id = "pm_bank", type = "PAYMENT_METHOD", name = "Bank Transfer", sortOrder = 3),
    LookupItemEntity(id = "pm_bkash", type = "PAYMENT_METHOD", name = "bKash", sortOrder = 4),
    LookupItemEntity(id = "pm_nagad", type = "PAYMENT_METHOD", name = "Nagad", sortOrder = 5),
    LookupItemEntity(id = "pm_rocket", type = "PAYMENT_METHOD", name = "Rocket", sortOrder = 6),
    LookupItemEntity(id = "pm_cheque", type = "PAYMENT_METHOD", name = "Cheque", sortOrder = 7),
    LookupItemEntity(id = "st_cleared", type = "STATUS", name = "Cleared", sortOrder = 1),
    LookupItemEntity(id = "st_pending", type = "STATUS", name = "Pending", sortOrder = 2),
    LookupItemEntity(id = "st_reconciled", type = "STATUS", name = "Reconciled", sortOrder = 3),
    LookupItemEntity(id = "st_unverified", type = "STATUS", name = "Unverified", sortOrder = 4),
  )
}

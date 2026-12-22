# Database Specification

- **Engine:** SQLite via Android Room (`expense_manager_v1.db`, `SCHEMA_VERSION = 3`, 25 entities)
- **Migrations:** Deterministic schema upgrades preserved via `MIGRATION_1_2` and `MIGRATION_2_3` (`ExpenseDatabase.kt`).
- **Integrity:** `PRAGMA foreign_keys = ON` enforced on every open, indexed foreign keys, UUID primary keys, soft-deletion (`deleted_at`) on transactions, unique `occurrence_key` on `recurring_occurrences`, and unique `(type, name)` index on `lookup_items`.

## Schema Evolution

- **Initial Schema (v1):** Core accounting, multi-currency, accounts, 2-level categories, transactions, double-entry ledger, receipts, tags, budgets, savings, debts, recurring rules, backup history, and audit logs.
- **`MIGRATION_1_2` (v1 -> v2):** Added biometric/accent/widget settings (`app_settings`), sync metadata fields, `budgets.rollover_carry_minor`, `debts` installment columns, and 5 new tables: `transaction_tags`, `budget_categories`, `financial_events`, `reminders`, `sync_outbox`.
- **`MIGRATION_2_3` (v2 -> v3):** Added rich transaction attributes (`counterparty`, `status`, `tax_minor`, `quantity`, `unit`) plus 2 new tables: `transaction_splits` and `lookup_items`.

## All 25 Tables

### Configuration, Currency & Directory Lookups (5)
- `app_settings` — onboarding flag, language (`EN`/`BN`), Bengali numerals toggle, theme (`LIGHT`/`DARK`), base currency, PBKDF2 PIN hash/salt, biometric lock, `FLAG_SECURE`, balance masking, widget ordering.
- `currencies` — supported & custom currencies with symbol and `decimal_places`.
- `currency_rates` — historical FX conversion rates between currency pairs.
- `categories` — self-referencing `parent_id -> categories.id`, max 2 levels (`INCOME`/`EXPENSE`).
- `lookup_items` — centralized directory (`type` + `name`, unique index) for Payment Methods, Payees/Payers, and Transaction Statuses.

### Accounts, Transactions & Double-Entry Ledger (7)
- `accounts` — Cash, Bank, MFS, Savings, Credit Card, Custom; opening balance in `Long` minor units, archive & total-balance inclusion flags.
- `transactions` — immutable original currency/amount/rate + `base_amount_minor`, `tax_minor`, `fee_minor`, `quantity`, `unit`, `counterparty`, `payment_method`, `status`, `reference`, `tags`, `is_reversed`, `related_transaction_id`, soft-delete `deleted_at`.
- `ledger_entries` — authoritative signed `CREDIT`/`DEBIT` postings used to compute account balances.
- `transaction_splits` — per-transaction multi-category split lines (`transaction_id` cascades on delete, `category_id`, `subcategory_id`, `amount_minor`, `note`).
- `transaction_attachments` — locally stored receipt photo metadata (`filesDir/receipts/`).
- `tags` — user-defined labels for filtering and organization.
- `transaction_tags` — many-to-many join between `transactions` and `tags`.

### Financial Planning, Calendar & Reminders (9)
- `budgets` — period limits, warning/exceeded thresholds, rollover flag, and `rollover_carry_minor`.
- `budget_categories` — many-to-many join enabling multi-category budgets.
- `savings_goals` — target amount, deadline, icon, and archival state.
- `savings_contributions` — individual allocations toward savings goals.
- `debts` — payable/receivable records with due dates and installment schedules (`installment_count`, `installment_interval_days`).
- `debt_payments` — principal and interest repayment history linked to transactions.
- `recurring_rules` — daily/weekly/monthly/yearly schedules with pause/resume state.
- `recurring_occurrences` — execution log keyed by unique deterministic `occurrence_key` (`ruleId_yyyyMMdd`).
- `financial_events` & `reminders` — calendar events and offline WorkManager reminder schedules.

### Sync Readiness, Backup & Audit (4)
- `sync_outbox` — local change log structure (`LOCAL` status; offline-only).
- `backup_history` — timestamps, scopes, encryption flags, and outcomes for backup/restore operations.
- `audit_logs` — chronological audit trail for critical actions (PIN setup, backups, reversals, bulk edits).

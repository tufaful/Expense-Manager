# Database Guide (Schema v4 — 25 Tables)

If you want to understand how **Expense Manager** stores your records on your phone—and how your data stays safe when updating the app—here is the complete map of the local SQLite database (`expense_manager_v1.db`, powered by Android Room).

- **Safety & Upgrades:** Foreign keys (`PRAGMA foreign_keys = ON`) stay enforced every time the database opens. Upgrading from older versions runs deterministic migrations (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`) so you never lose existing records.
- **Duplicate & Loss Protection:** Uses UUID primary keys, soft-deletion (`deleted_at`) so deleted entries go to your Trash first, unique occurrence keys (`ruleId_yyyyMMdd`) for recurring bills, and unique `(type, name)` indexing on your custom lookups.

## How the Schema Has Grown
- **v1:** Core accounts, multi-currency FX, 2-level categories, transactions, double-entry ledger, receipts, tags, budgets, savings goals, debts, recurring rules, backup history, and audit logs.
- **v2 (`MIGRATION_1_2`):** Added biometric/accent/widget settings, budget rollover carryovers, debt installment fields, and 5 tables (`transaction_tags`, `budget_categories`, `financial_events`, `reminders`, `sync_outbox`).
- **v3 (`MIGRATION_2_3`):** Added Payee/Payer, Status, Tax, Quantity, and Unit transaction fields plus `transaction_splits` and `lookup_items`.
- **v4 (`MIGRATION_3_4`):** Added `default_account_id` on `app_settings` and `sort_order` on `accounts` for default-account pre-selection and drag-to-reorder tabs.

## What Each of the 25 Tables Holds for You

### Settings, Currencies & Custom Lists (5)
- `app_settings` — Your language (`EN`/`BN`), Bengali numerals toggle, theme (`LIGHT`/`DARK`), base currency, `default_account_id`, PBKDF2 PIN hash/salt, biometric lock, `FLAG_SECURE`, balance hiding, and widget preferences.
- `currencies` — Built-in and custom currencies with symbols and decimal precision.
- `currency_rates` — Historical exchange rates between currency pairs.
- `categories` — Your 2-level Income/Expense categories (`parent_id → categories.id`).
- `lookup_items` — Your custom Payment Methods, Payees/Payers, and Statuses.

### Accounts, Transactions & Double-Entry Ledger (7)
- `accounts` — Cash, Bank, MFS, Savings, Credit Card, and Custom accounts with opening balances, `sort_order` for custom ordering, and archive settings.
- `transactions` — Your immutable original amount/currency/FX rate plus `base_amount_minor`, tax, fee, quantity, unit, counterparty, payment method, status, reference, tags, reversal links, and Trash timestamp.
- `ledger_entries` — Signed `CREDIT`/`DEBIT` postings that drive every authoritative account balance.
- `transaction_splits` — Per-transaction split lines across multiple categories/subcategories (cascades safely on delete).
- `transaction_attachments` — Metadata pointing to your private receipt photos (`filesDir/receipts/`).
- `tags` & `transaction_tags` — Custom labels and many-to-many links for filtering.

### Planning, Calendar & Reminders (10)
- `budgets` & `budget_categories` — Single- or multi-category budgets with warning thresholds and rollover carryovers.
- `savings_goals` & `savings_contributions` — Targets, deadlines, and non-income savings progress.
- `debts` & `debt_payments` — Payable/receivable loans, installment plans, and principal vs. interest payment logs.
- `recurring_rules` & `recurring_occurrences` — Schedules, pause/resume flags, and duplicate-proof occurrence logs.
- `financial_events` & `reminders` — Your calendar events and offline WorkManager reminder schedules.

### Logs, Backups & Local Structure (3)
- `sync_outbox` — Local change-log structure (`LOCAL` status only; no cloud sync runs).
- `backup_history` — Record of every backup and restore you perform (time, scope, encryption, outcome).
- `audit_logs` — Chronological log of important actions (PIN changes, backups, reversals, bulk edits), automatically pruned to keep at most 7 days or 100 entries.

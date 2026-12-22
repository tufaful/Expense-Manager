# Backup & Export Specification

## Backup Scopes (`BackupScope`)
- **FULL (`.emzip` / `.zip`):** Bundles `backup.json` (all 25 schema tables) + local `receipts/*` photo attachments inside a ZIP archive, optionally protected with AES-256-GCM encryption (`EXPENSE_MANAGER_ENC_V1`).
- **DATABASE_ONLY / SETTINGS_ONLY / CATEGORIES_ONLY (`.embackup` / `.json`):** Partial JSON exports covering core database tables, app preferences, or 2-level categories & lookups, with optional AES-256-GCM password encryption.

## Restore Flow (`BackupExportManager`)
1. User selects a backup file via Android Storage Access Framework (`OpenDocument`).
2. `parseAndPreviewBackupBytes()` extracts ZIP payloads / decrypts AES-256-GCM envelopes, verifies SHA-256 integrity checksums, and validates `app == "ExpenseManager"` and `schemaVersion in 1..ExpenseDatabase.SCHEMA_VERSION` (`1..3`).
3. A pre-restore preview sheet displays exact record counts across entities and bundled receipts before committing changes.
4. An atomic Room `withTransaction` restore merges or replaces using deterministic UUIDs (preventing duplicates), enforcing strict receipt filename allowlisting and canonical `filesDir/receipts/` confinement so restored receipts relink cleanly across devices and reject traversal paths.
5. All restore successes and failures (along with encryption status) are logged to `backup_history` and `audit_logs`.

## Unified 3-Section Report Exports (`ReportExportHelper`)
Every report export includes the filtered **Period Summary**, **Grouped Breakdown**, and **Complete Transactions (26 fields + Split Breakdowns)**:

### 1. CSV (`generateCsvFile`)
- RFC-4180 escaped output with spreadsheet formula-injection neutralization (`sanitizeSpreadsheetCell`).
- Sections: Period Summary KPIs, Grouped Breakdown rows, and complete 26-column Transaction table:
  `Transaction ID`, `Date & Time`, `Type`, `Amount`, `Tax`, `Fee`, `Exchange Rate`, `Base Amount`, `Currency`, `Account`, `Destination Account`, `Destination Amount`, `Category`, `Subcategory`, `Payee/Payer`, `Payment Method`, `Status`, `Ref/Cheque`, `Qty`, `Unit`, `Tags`, `Description`, `Notes`, `Splits`, `Related Tx ID`, `Reversed`.

### 2. Excel (`.xlsx`, `generateXlsxWorkbook`)
- Pure-Kotlin OpenXML workbook constructed via `ZipOutputStream` with 3 dedicated sheets:
  - **Sheet 1 — Summary:** Filter/period label, matching count, group-by dimension, Income, Net Expense, Refunds, Net Cash Flow, Avg Daily Spend, Savings Rate, and timestamp.
  - **Sheet 2 — Grouped Breakdown:** Group label, transaction count, Income, Expense, and Net totals.
  - **Sheet 3 — Transactions:** Full 26-column dataset matching all `TransactionEntity` attributes plus expanded `transaction_splits` summaries.

### 3. PDF & System Print (`generatePdfReport` & `printPdf`)
- Built-in Android `PdfDocument` engine with clean A4 pagination, page footers, Period Summary KPI strip, Category & Grouped Breakdown tables, and rich multi-line transaction rows displaying timestamps, statuses, categories, accounts, amounts, tags, notes, tax/fee, refs, and split items.
- Direct integration with Android `PrintManager` for wireless printing or "Save as PDF".

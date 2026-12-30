# Backup & Export Guide

Your financial records belong solely to you. Here is how to safely back up everything, move to a new phone, and export rich reports whenever you need them.

---

## Back Up & Restore Your Data

Choose the backup scope that fits what you want to save:

- **Full Backup (`.emzip` / `.zip`)** — *Recommended*: Packs your entire database (all 25 tables) **plus your receipt photos** into one archive. You can protect it with an **AES-256-GCM** password (`EXPENSE_MANAGER_ENC_V1`).
- **Database Only / Settings Only / Categories Only (`.embackup` / `.json`)**: Lightweight partial exports when you only want to copy your accounts/transactions, preferences, or 2-level categories & lookup lists—also optionally password-encrypted.

### What Happens When You Restore
1. Pick your backup file using Android's standard file picker (`OpenDocument`).
2. The app reads and decrypts it off the main thread (if password-protected), checks its SHA-256 integrity seal, verifies `app == "ExpenseManager"` and schema version compatibility (`1..4`), and rejects unsafe paths.
3. **Preview Before Anything Changes:** You see exact counts of accounts, transactions, categories, and bundled receipts before confirming the restore.
4. Your records are restored atomically inside a database transaction (`withTransaction`) with deterministic IDs to prevent duplicates. Restored receipt photos are checked strictly and relinked safely inside the app's private `filesDir/receipts/` folder—even when switching phones!
5. Every restore attempt (success or failure) is recorded in your **Backup History** and **Audit Log**.

---

## Export Complete Reports

Every report export reflects your **active filters**, adapts to your active **English / বাংলা** language (including categories, transaction types, and statuses), and includes three complete sections—your **Period Summary**, **Grouped Breakdown**, and **all matching Transactions (26 fields + Split Breakdowns)**:

### 1. CSV (Spreadsheet-Safe)
- RFC-4180 compliant with a UTF-8 BOM (so বাংলা text opens cleanly in Excel) and automatically sanitized against spreadsheet formula injection.
- Keeps numeric amount columns machine-parseable while localizing labels, categories, types, and statuses.
- Includes your Summary KPIs, Grouped Breakdown rows, and every transaction field:
  `Transaction ID`, `Date & Time`, `Type`, `Amount`, `Tax`, `Fee`, `Exchange Rate`, `Base Amount`, `Currency`, `Account`, `Destination Account`, `Destination Amount`, `Category`, `Subcategory`, `Payee/Payer`, `Payment Method`, `Status`, `Ref/Cheque`, `Qty`, `Unit`, `Tags`, `Description`, `Notes`, `Splits`, `Related Tx ID`, `Reversed`.

### 2. Excel Workbook (`.xlsx`)
- Ready to open in Microsoft Excel, LibreOffice Calc, or Google Sheets with **3 dedicated sheets**:
  - **Summary:** Period/filter label, matching count, Income, Net Expense, Refunds, Net Cash Flow, Avg Daily Spend, Savings Rate, and export time.
  - **Grouped Breakdown:** Group label, transaction count, Income, Expense, and Net totals.
  - **Transactions:** All 26 columns plus expanded split details for every row.

### 3. PDF & Direct Printing
- Generates a clean, paginated A4 PDF (rendering বাংলা cleanly via the bundled *Noto Sans Bengali* font and pixel-width text wrapping) with your Summary KPI strip, Category & Grouped Breakdown tables, and readable multi-line transaction entries (timestamps, statuses, accounts, amounts, tax/fee, tags, notes, refs, and splits).
- Connects directly to Android's **Print** menu so you can print wirelessly or choose **Save as PDF**.

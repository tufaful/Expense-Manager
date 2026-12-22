# PRD, SRS & Application Flow

## Platform & Design Identity
- **Platform:** Native Android application built with Kotlin, Jetpack Compose, Material Design 3, and Room SQLite (`minSdk = 24`, `targetSdk = 37`, `compileSdk = 37`).
- **Visual System:** Classic iOS Light (`#007AFF` accent, grouped insets `#F2F2F7` / `#FFFFFF`) and Pure OLED Dark (`#0A84FF` accent, `#000000` / `#1C1C1E`), adaptive bottom `NavigationBar` on phones and `NavigationRail` on tablets/foldables.
- **Privacy Posture:** 100% offline with zero `INTERNET` permission, zero ads, and full English / বাংলা localization.

## Core Modules

### 1. Overview Dashboard
- Total portfolio balance hero (with instant balance masking toggle), income, net expense, net cash flow, and savings rate KPIs.
- Period selector & custom date filters, Today's Expense, Net After Debt, accounts carousel, budget progress bars, savings goal cards, 6-month cash flow chart, category breakdown donut, upcoming recurring bills, and debt reminders.

### 2. Double-Entry Ledger
- **Default-Hidden Filter Panel:** Clean search bar + filter toggle button; search, type, account, category, and minimum-amount filters stay collapsed until tapped, showing an active filter badge when applied.
- **Context-Aware Progressive Running Balances:** Every row shows its true chronological post-transaction balance regardless of display sort order:
  - *Single Account Filter:* Exact native-currency passbook balance for that account.
  - *Attribute Filter (Category / Type / Search / Min Amount):* Chronological cumulative net total across matching records plus account balance note.
  - *All Accounts (Unfiltered):* Base-currency total portfolio net worth + per-account balance note (`Source → Destination` on transfers).
- **Bulk & Lifecycle Actions:** Sort controls, multi-select bulk soft-delete, Snackbar Undo, Trash recovery modal (restore or permanent delete), double-entry line inspection, refund creation, and compensating reversal adjustments.

### 3. Accounts, Categories & Lookup Manager
- Cash, Bank, MFS, Savings, Credit Card, and Custom accounts with opening balance, reconciliation adjustments, archived account restoration, and account transaction history.
- 2-level Parent → Subcategory hierarchy (`INCOME` / `EXPENSE`).
- **Lookup Manager:** Centralized management of Payees/Payers, Payment Methods, and Transaction Statuses.

### 4. Financial Planning & Calendar (`Plan`)
- **Budgets:** Multi-category junction budgets, threshold alerts, and period rollover carryovers.
- **Savings Goals:** Goal tracking, contribution history, archival, and non-income allocations.
- **Debts & Receivables:** Separate principal vs. interest accounting, installment schedules, overdue alerts, and payment logs.
- **Recurring Rules:** Pause/resume controls, catch-up execution for missed dates, deterministic occurrence keys (`ruleId_yyyyMMdd`), and occurrence logs.
- **Financial Calendar:** Unified daily view combining transactions, recurring schedules, debt due dates, and custom financial events.

### 5. Analytics, Interactive Drill-Downs & Exports (`Reports`)
- **Default-Hidden Step-by-Step Filters:** Filter panel starts collapsed behind a clean toggle pill (`Filters`); expanding reveals a 3-step segmented drawer (`1. Date` → `2. Account` → `3. More`) with removable active filter chips across 10 dimensions.
- **Interactive Drill-Downs:**
  - Tapping any of the 5 Summary KPI cards (*Income*, *Expense*, *Avg Daily Spend*, *Net Cash Flow*, *Highest Expense Day*) or any Group Breakdown row across all 9 grouping dimensions (*Category*, *Subcategory*, *Account*, *Day*, *Week*, *Month*, *Payee*, *Payment Method*, *Status*) switches directly to the **Transactions** tab with matching auto-filters applied.
  - Tapping any filtered transaction row opens the **Transaction Editor** directly for inspection or editing.
- **Unified Exports:** 3-section CSV, 3-sheet OpenXML `.xlsx` (26 columns + splits), and paginated `PdfDocument` + native `PrintManager`.

### 6. Smart Transaction Editor & System Services
- **Multi-Category Splits & Inline Calculator:** Split single transactions across categories; calculate expressions directly in the amount field (`CalculatorEvaluator`).
- **Voice & Offline Receipt OCR:** Bilingual EN/বাংলা voice parser (word-numbers, relative dates, account hints) and on-device ML Kit Latin OCR via Camera or `PickVisualMedia` Photo Picker with mandatory user verification.
- **Widgets, Background Jobs & About:** `BalanceSummaryWidget`, `BudgetProgressWidget`, `WorkManager` offline reminders (`ReminderWorker`), and a clean version-free bilingual **About** screen.

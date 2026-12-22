# System Architecture

- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3 with Classic iOS Light (`#007AFF`) and Pure OLED Dark (`#0A84FF`) semantic design tokens (`Theme.kt`, `IosComponents.kt`).
- **State Management:** MVVM via `MainViewModel`, `StateFlow<MainUiState>`, and lifecycle-aware `collectAsStateWithLifecycle()`.
- **Persistence:** Room SQLite (`ExpenseDatabase`, schema v3, 25 entities) with KSP code generation, `PRAGMA foreign_keys = ON`, incremental migrations (`MIGRATION_1_2`, `MIGRATION_2_3`), and atomic `withTransaction` writes.
- **Dependency Injection:** Manual constructor injection via `ExpenseManagerApp` (`Application` subclass).
- **Offline-First Guarantee:** Zero `INTERNET` permission in `AndroidManifest.xml`; no cloud APIs, telemetry, accounts, or ads.

## Layered Module Structure (`com.example`)

1. **Core Localization (`com.example.core.localization`):**
   - Full English (`EN`) and Bengali (`বাংলা`) localized string tables (`AppStrings`) with optional Bengali digit rendering (`১২৩`).
2. **Domain (`com.example.domain`):** Pure Kotlin business logic without Compose/UI dependencies:
   - `model/`: Enums and value types (`TransactionType`, `AccountType`, `ReportGroupBy`, `ReportPeriod`, `ReportFilterState`, `LedgerFilterState`).
   - `service/AnalyticsCalculator`: Period KPIs (`PeriodSummary`), highest-expense-day calculation, category & multi-dimension grouped breakdowns (`GroupedReportRow`), account balance history, and chronological context-aware progressive running balances (`computeLedgerRunningBalances`, `computeFilteredRunningBalance`, `TxRunningBalanceSnapshot`).
   - `service/ReportFilterEngine`: Shared filter engine powering both live Reports screens and drill-down transaction lists across 10 filter dimensions.
   - `util/`: `MoneyMath` (`Long` minor units + `BigDecimal` FX), `DateUtils`, `VoiceParser`, `ReceiptOcrParser`, and `CalculatorEvaluator` (in-editor arithmetic evaluator).
3. **Data (`com.example.data`):**
   - `local/`: Normalized Room entities (25 tables), reactive `Flow` DAOs, `ExpenseDatabase` (`SCHEMA_VERSION = 3`), and `DefaultSeeder` (currencies, 2-level categories, payment methods, and statuses — never fake transactions).
   - `preferences/`: DataStore user preferences (`UserPrefsStore`) for lifecycle auto-lock timestamps, reminders, and widget metadata.
   - `repository/`: `ExpenseRepository`, `BackupExportManager` (scoped `.emzip` / `.embackup`), and `ReportExportHelper` (unified 3-section 26-column CSV, 3-sheet OpenXML `.xlsx`, and paginated `PdfDocument` + `PrintManager`).
4. **Security (`com.example.security`):**
   - `SecurityManager`: PBKDF2WithHmacSHA256 salted PIN hashing (constant-time compare) and AES-256-GCM authenticated backup encryption/decryption with SHA-256 integrity checks.
   - `BiometricHelper`: AndroidX `BiometricPrompt` integration.
5. **Presentation & System (`com.example.ui`, `widget`, `worker`):**
   - Adaptive `NavigationBar` / `NavigationRail` shell (`MainActivity`), Overview Dashboard, Ledger (default-hidden filters, progressive running balances, multi-select, Trash/Undo), Plan Hub (Budgets, Savings, Debts, Recurring, Calendar), Reports (default-hidden 3-step segmented filters, clickable KPIs & 9-mode breakdowns drilling straight into direct Transaction Editor), Transaction Editor (splits, calculator keypad, voice, camera/gallery OCR), Lookups & Accounts/Categories managers, and More Hub.
   - Home screen widgets (`BalanceSummaryWidget`, `BudgetProgressWidget`) and `WorkManager` offline reminder scheduling (`ReminderWorker`).

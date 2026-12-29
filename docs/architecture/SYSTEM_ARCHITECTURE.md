# System Architecture

If you are curious how **Expense Manager** works under the hood—or you want to navigate the source code—here is how the app keeps your UI responsive, your accounting reliable, and your data completely offline:

- **Modern Native Android UI:** Built with Kotlin, Jetpack Compose, and authentic Material Design 3 using calm Sapphire Finance Light (`#0B57D0`) and Dark (`#A8C7FA`) semantic tokens (`Color.kt`, `Theme.kt`, `CommonComponents.kt`).
- **Predictable State Flow:** Uses MVVM (`MainViewModel`, `StateFlow<MainUiState>`, and lifecycle-aware `collectAsStateWithLifecycle()`) so every screen updates immediately when your data changes.
- **Safe On-Device Storage:** Uses Room SQLite (`ExpenseDatabase`, Schema v4, 25 entities) with KSP, `PRAGMA foreign_keys = ON`, incremental migrations (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`), and atomic `withTransaction` writes.
- **Clean Wiring:** Manual constructor injection inside `ExpenseManagerApp` keeps startup fast and dependencies transparent.
- **Zero-Network Privacy:** `AndroidManifest.xml` omits `INTERNET` permission—no cloud servers, no telemetry, no accounts, and no ads.

## How the Codebase Is Organized (`com.example`)

1. **Language & Localization (`com.example.core.localization`):**
   - Keeps English (`EN`) and Bengali (`বাংলা`) strings in sync (`AppStrings`), plus optional Bengali digit rendering (`১২৩`).
2. **Accounting & Business Logic (`com.example.domain`):** Pure Kotlin logic separated from UI so every calculation is easy to test:
   - `model/`: Core enums and filter state models (`TransactionType`, `AccountType`, `ReportGroupBy`, `ReportPeriod`, `ReportFilterState`, `LedgerFilterState`).
   - `service/AnalyticsCalculator`: Computes your KPIs (`PeriodSummary`), highest-expense day, category & grouped breakdowns (`GroupedReportRow`), account balances, multi-currency budgets, and chronological running balances (`computeLedgerRunningBalances`, `computeFilteredRunningBalance`).
   - `service/ReportFilterEngine`: Shared filter engine driving both your live Reports screen and drill-down transaction lists across 10 dimensions.
   - `util/`: `MoneyMath` (`Long` minor units + `BigDecimal` FX), `DateUtils`, `VoiceParser`, and `CalculatorEvaluator`.
3. **Storage, Backups & Exports (`com.example.data`):**
   - `local/`: 25 Room entities, reactive `Flow` DAOs, `ExpenseDatabase` (`SCHEMA_VERSION = 4`), automatic audit log retention pruning (**max 7 days OR max 100 entries**), and clean `DefaultSeeder` (only starter currencies, categories, payment methods, and statuses—zero demo data).
   - `preferences/`: DataStore preferences (`UserPrefsStore`) for auto-lock timers, reminders, and widget metadata.
   - `repository/`: `ExpenseRepository` (including multi-receipt attachment storage, safe removal, and orphan cleanup), `BackupExportManager` (scoped `.emzip` / `.embackup`), and `ReportExportHelper` (3-section 26-column CSV, 3-sheet OpenXML `.xlsx`, and paginated `PdfDocument` + `PrintManager`).
4. **Security (`com.example.security`):**
   - `SecurityManager`: Salted `PBKDF2WithHmacSHA256` PIN hashing (constant-time comparison + lockout protection) and AES-256-GCM backup encryption/decryption with SHA-256 checks.
   - `BiometricHelper`: Hardware-backed AndroidX `BiometricPrompt`.
5. **Screens, Widgets & Reminders (`com.example.ui`, `widget`, `worker`):**
   - Adaptive phone/tablet shell (`MainActivity`), Overview Dashboard, Ledger, Plan Hub, Reports with one-tap drill-downs, Transaction Editor with multi-receipt photo picker (`PickMultipleVisualMedia`, Camera `TakePicture`) and full-screen pinch-to-zoom `ReceiptViewerDialog`, Lookups/Accounts/Categories managers, More Hub, version-free **About** screen, home screen widgets (`BalanceSummaryWidget`, `BudgetProgressWidget`), and offline `WorkManager` reminders (`ReminderWorker`).

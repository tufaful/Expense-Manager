# Expense Manager (খরচ ব্যবস্থাপক)

**100% Offline-First Personal Finance Manager for Android** — engineered with native Kotlin, Jetpack Compose, Material 3 (Classic iOS Light & Pure OLED Dark themes), and Room SQLite for deterministic accounting, full data ownership, and strict on-device privacy.

> **Zero Cloud • Zero `INTERNET` Permission • Zero Ads • Zero Trackers**

---

## Key Capabilities

### Core Accounting & Ledger
- **Exact Minor-Unit Arithmetic**: Monetary amounts are stored as signed `Long` minor units (cents/paisa), using `BigDecimal` (`RoundingMode.HALF_EVEN`) strictly for multi-currency conversion.
- **Double-Entry Ledger Postings**: Every transaction generates authoritative `CREDIT` / `DEBIT` ledger entries; account balances are computed directly from `opening_balance_minor + SUM(signed_amount_minor)`.
- **Filter-Aware Progressive Running Balances**: Every row in the Ledger displays its true chronological post-transaction balance regardless of display sort order:
  - *Account filter active*: Exact passbook balance for the filtered account in its native currency.
  - *Category / Type / Search / Amount filter active*: Chronological cumulative running total across matching records plus account balance context.
  - *Unfiltered (All Accounts)*: Total portfolio net worth in base currency plus per-account balance notes (source → destination for transfers).
- **Safe Reversals, Refunds & Trash Recovery**: Compensating reversal adjustments neutralize ledger balances without altering historical records; soft-deleted entries move to Trash with Snackbar **Undo**, bulk delete, restore, or permanent delete.
- **2-Level Categories & Split Transactions**: Organize Income and Expense under parent categories and subcategories (max depth = 2) and split single receipts across multiple categories.
- **Multi-Currency & Lookup Manager**: Track multiple currencies with custom precision and historical FX rates, plus centralized management of Payees/Payers, Payment Methods, and Statuses.

### Planning, Reminders & Calendar
- **Multi-Category & Rollover Budgets**: Budget across multiple categories with customizable warning/exceeded thresholds and period rollover carryovers.
- **Savings Goals**: Allocate and track goal contributions without artificially inflating operating income.
- **Debts & Receivables**: Separate principal (`DEBT_PRINCIPAL`, excluded from income/expense) from interest (`EXPENSE` / `INCOME`), track installments, and monitor overdue due dates.
- **Recurring Rules & Events**: Daily, weekly, monthly, and yearly rules with deterministic occurrence keys (`ruleId_yyyyMMdd`) preventing duplicate generation, pause/resume controls, and catch-up scheduling.
- **Financial Calendar & WorkManager Reminders**: Integrated monthly view of transactions, recurring bills, debt due dates, and custom reminders with offline notifications.

### Analytics, Interactive Drill-Downs & Complete Exports
- **Classic iOS Step-by-Step Reporting**: Default-hidden 3-step segmented filter drawer (`1. Date` → `2. Account` → `3. More`) covering 10 filter dimensions plus active removable filter chips.
- **Interactive Summary & Group Drill-Downs**: Tapping any of the 5 Summary KPI cards (Income, Expense, Avg Daily Spend, Net Cash Flow, Highest Expense Day) or any Group Breakdown row across all 9 grouping modes (Category, Subcategory, Account, Day, Week, Month, Payee, Payment Method, Status) auto-filters the Reports **Transactions** tab; tapping any row opens the Transaction Editor directly.
- **Complete 3-Section Exports (CSV, Excel `.xlsx`, PDF & Print)**:
  - **CSV**: RFC-4180 compliant, formula-injection neutralized, containing Period Summary + Grouped Breakdown + all 26 transaction fields and split breakdowns.
  - **Excel (`.xlsx`)**: Pure-Kotlin OpenXML workbook with 3 sheets (*Summary*, *Grouped Breakdown*, and 26-column *Transactions*).
  - **PDF & System Print**: Paginated Android `PdfDocument` report including Summary KPIs, Category & Grouped breakdowns, multi-line rich transaction metadata + splits, and native `PrintManager` integration.

### Smart Input & Customization
- **On-Device Receipt OCR**: Attach photos via Camera or zero-permission Android Photo Picker (`PickVisualMedia`), parsed locally with Google ML Kit Text Recognition (interactive manual verification included).
- **Bilingual Voice Entry & Arithmetic Keypad**: Natural language parser supporting English & Bengali digits/multipliers (`হাজার`, `লাখ`), relative dates (`আজ`, `গতকাল`, `yesterday`), and account hints, alongside a built-in math evaluator in the amount editor.
- **Bilingual UI & Classic iOS Themes**: Full **English / বাংলা** localization with optional Bengali numerals (`১২৩`), Classic iOS Light and Pure OLED Dark themes (`#007AFF` / `#0A84FF`), and Home Screen Widgets (`BalanceSummaryWidget`, `BudgetProgressWidget`).

### Security & Backups
- **Zero-Network Guarantee**: Manifest declares no `INTERNET` permission; all ML Kit OCR, analytics, and exports run strictly on-device.
- **Authentication & Protection**: PBKDF2WithHmacSHA256 salted PIN hash with exponential lockout protection, AndroidX `BiometricPrompt`, DataStore lifecycle auto-lock timer, optional `FLAG_SECURE` screen protection, and OS auto-backup opt-out.
- **Encrypted Scoped Backups**: Export and restore `.emzip` (database + bundled receipts) or `.embackup` / `.json` scopes (`FULL`, `DATABASE_ONLY`, `SETTINGS_ONLY`, `CATEGORIES_ONLY`) protected with **AES-256-GCM** authenticated encryption and preview-before-restore validation.

---

## Tech Stack & Architecture

| Layer | Technologies |
| :--- | :--- |
| **UI** | Kotlin, Jetpack Compose, Material Design 3, Classic iOS Design System |
| **State Management** | MVVM (`MainViewModel`), `StateFlow`, `collectAsStateWithLifecycle` |
| **Persistence** | Room SQLite (Schema v3, 25 entities, KSP, `PRAGMA foreign_keys = ON`) |
| **Background & Widgets** | WorkManager (`ReminderWorker`), Glance / AppWidgetProvider |
| **Security & Crypto** | `PBKDF2WithHmacSHA256`, `AES/GCM/NoPadding`, `BiometricPrompt`, `FLAG_SECURE` |
| **On-Device Vision** | Google ML Kit Text Recognition, Android Photo Picker (`PickVisualMedia`) |
| **Exports** | OpenXML `.xlsx` (`ZipOutputStream`), `PdfDocument`, `PrintManager`, `FileProvider` |
| **Testing** | JUnit 4, Robolectric (Shadow `PdfDocument`, real Room / Security audit specs) |

---

## Project Structure

```text
app/src/main/java/com/example/
├── core/localization/   # Bilingual English & বাংলা string tables + Localization provider
├── data/
│   ├── local/           # Room entities (25 tables), DAOs, ExpenseDatabase (v3), Migrations
│   ├── preferences/     # DataStore user preferences (auto-lock, notifications, widget prefs)
│   └── repository/      # ExpenseRepository, BackupExportManager, ReportExportHelper, DefaultSeeder
├── domain/
│   ├── model/           # Core enums & period models
│   ├── service/         # AnalyticsCalculator (KPIs & running balances), ReportFilterEngine
│   └── util/            # MoneyMath, DateUtils, VoiceParser, ReceiptOcrParser, CalculatorEvaluator
├── security/            # SecurityManager (PBKDF2, AES-256-GCM), BiometricHelper
├── ui/
│   ├── components/      # Classic iOS grouped components, pickers, TransactionRow, Calculator keypad
│   ├── screens/         # Overview, Ledger, Plan, Reports, Editor, Accounts/Categories, Lookups, Settings
│   ├── state/           # MainViewModel & MainUiState
│   └── theme/           # Classic iOS Light & Pure OLED Dark color tokens & typography
├── widget/              # BalanceSummaryWidget, BudgetProgressWidget & WidgetUpdater
└── worker/              # WorkManager offline reminders
```

---

## Build & Verification

### Prerequisites & App Identity
- **Application ID**: `com.tufaful.expensemanager` (`namespace = "com.example"`)
- Android Gradle Plugin & JDK 17+ (preconfigured with Gradle wrapper `./gradlew`)
- Android SDK matching `compileSdk = 37`, `minSdk = 24`, `targetSdk = 37`

### Local Commands

```bash
# Assemble Debug APK
./gradlew assembleDebug

# Run all JVM Unit & Robolectric Tests
./gradlew :app:testDebugUnitTest
```

### GitHub Actions CI / CD
- **Android CI** (`.github/workflows/android-ci.yml`): Runs unit/Robolectric tests, debug APK assembly, and Android lint on every push/PR to `main`/`master`, uploading test reports and Debug APK artifacts.
- **Android Release** (`.github/workflows/android-release.yml`): Triggered on version tags (`v*`) or manual dispatch to run tests and build signed Release `.apk` & `.aab` bundles (set `SIGNING_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` in GitHub Repository Secrets for signed Play Store releases).

### Automated Test Suites
- **`FinancialEngineUnitTest`**: Precision arithmetic, FX conversions, double-entry balances, running passbook & filtered cumulative balances, 2-level categories, splits, OCR/voice parsers, calculator evaluator, and interactive report drill-downs across all 9 grouping dimensions.
- **`ReportExportRobolectricTest`**: Unified CSV, multi-sheet `.xlsx`, and paginated PDF exports with complete 26-column transaction fields and splits.
- **`SecurityAuditRobolectricTest`**: PBKDF2 constant-time verification, AES-256-GCM encryption/tamper resistance, CSV formula-injection neutralization, PIN lockout enforcement, and `DefaultSeeder` integrity.

---

## Documentation Index

Comprehensive specifications live in the [`docs/`](docs/README.md) directory:

- [Documentation Overview](docs/README.md)
- [System Architecture](docs/architecture/SYSTEM_ARCHITECTURE.md)
- [Database Specification (Schema v3 — 25 Tables)](docs/database/DATABASE_SPECIFICATION.md)
- [Financial Business Rules](docs/business-logic/FINANCIAL_BUSINESS_RULES.md)
- [Security & Privacy Specification](docs/security/SECURITY_AND_PRIVACY.md)
- [Backup & Export Specification](docs/backup/BACKUP_AND_EXPORT_SPEC.md)
- [Product Requirements (PRD & SRS)](docs/product/PRD_AND_SRS.md)
- [User Manual (EN / বাংলা)](docs/product/USER_MANUAL.md)
- [Release Readiness & Publishing Guide](docs/product/RELEASE_GUIDE.md)
- [Test Plan & Engineering Log](docs/product/TEST_BUILD_CHANGELOG.md)
- [Contributing Guidelines](CONTRIBUTING.md)
- [Security Policy](SECURITY.md)

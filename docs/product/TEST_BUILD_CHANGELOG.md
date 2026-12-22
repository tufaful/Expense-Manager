# Testing & Change Log

Here is how **Expense Manager** verifies accuracy before every release, along with what has been built and improved for you.

## How Every Build Is Checked
- **Build & Code Quality:** Checked with `compile_applet`, `./gradlew assembleDebug`, Lite OCR compilation (`-PocrMode=lite`), and `./gradlew :app:lintDebug` (zero Lint errors; R8 keep rules ready in `app/proguard-rules.pro` for release shrinking).
- **Automated Test Suite (`./gradlew :app:testDebugUnitTest` on JDK 21 / Robolectric SDK 36):**
  - **`AccountingIntegrityRobolectricTest`**: Verifies end-to-end double-entry accounting against a real in-memory Room database—multi-currency transfers, splits, refund offsets, excess-refund net cash flow, transfer fees, negative balance reconciliations, reversals, payable/receivable debt principal vs. interest, Trash delete/restore sign accuracy, savings rules, multi-currency budgets, recurring idempotency, and Summary/Group/Running-Balance parity.
  - **`FinancialEngineUnitTest`**: Tests exact minor-unit math, EN/BN digit parsing & formatting, FX conversions (`RoundingMode.HALF_EVEN`), running passbook/filtered/net-worth balances, rollover budgets, highest-expense-day KPI, 2-level categories, splits, inline calculator, EN/BN voice & OCR parsing, recurring keys, and interactive drill-down parity across all 9 groupings.
  - **`ReportExportRobolectricTest`**: Confirms 3-section CSV, 3-sheet OpenXML `.xlsx` (all 26 columns + splits), and paginated Android `PdfDocument` exports generate cleanly.
  - **`SecurityAuditRobolectricTest`**: Verifies PBKDF2 PIN hashing & lockout, AES-256-GCM encryption & tamper rejection, Zip-Slip and attachment path confinement, CSV formula-injection neutralization, and starter data integrity.
  - **`ExampleRobolectricTest` & `ExampleUnitTest`**: Confirms startup and core harness health.
- **Recommended Checks on a Real Phone:** Live camera receipt OCR lighting/focus, hardware fingerprint/face prompt, pinning home screen widgets, background reminder notifications, and wireless print preview.

## What Has Improved for You
- **Dual-Mode OCR & Smaller Releases:** You can now choose between **Full Offline** (bundled ML Kit model, including compact `arm64-v8a` / `armeabi-v7a` splits), **Lite Play Services** (smallest direct APK with on-demand OCR download and bilingual Retry banner, still zero app `INTERNET` permission), and the **Google Play Store `.aab`**, all built with release-only R8 & resource shrinking.
- **Complete Accounting Audit Fixes:** Fixed Trash restore sign handling for payable debt principal and negative reconciliations/reversals, cross-currency transfer auto-conversion, excess-refund net cash flow, multi-currency budget conversion & refund offsets, transfer fees inside Today's Expense & grouped reports, and multi-currency running balance rates.
- **Classic iOS Interface & Bilingual Experience:** Clean Light and Pure OLED Dark themes (`#007AFF` / `#0A84FF`), adaptive phone/tablet navigation, full English / বাংলা localization with optional Bengali numerals, and a clean version-free **About** screen.
- **Uncluttered Filters, Running Balances & Drill-Downs:** Filters stay hidden by default on both **Ledger** and **Reports** until you tap them. Every Ledger row shows its true chronological running balance, and tapping any Report KPI card or Group row jumps straight to matching transactions where tapping opens the editor directly.
- **Schema v3 & Everyday Safety:** Upgraded to 25 Room tables (`MIGRATION_1_2` & `MIGRATION_2_3`) adding splits, custom lookups, Payee/Status/Tax/Quantity fields, inline calculator, exponential PIN lockout, auto-lock timer, AES-256-GCM `.emzip` backups with receipts, home screen widgets, and offline reminders.
